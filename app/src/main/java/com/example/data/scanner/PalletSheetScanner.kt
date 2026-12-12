package com.example.data.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.model.Movimentacao
import com.example.data.model.PalletDetails
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogLimits
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "PalletSheetScanner"
private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL = "gemini-4-hydrogen"
private const val PRIMARY_TIMEOUT_MS = 12_000L
private const val FALLBACK_TIMEOUT_MS = 25_000L
private const val MAX_IMAGE_DIMENSION_PX = 1200

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ScannedPalletData(
    val referencia: String = "",
    val lote: String = "",
    val descricao: String = "",
    val quantidade: Long = 0L,
    val palletDetails: PalletDetails = PalletDetails(),
) {
    fun hasRequiredFields(): Boolean =
        referencia.isNotBlank() &&
            descricao.isNotBlank() &&
            quantidade in TurnoLogLimits.MIN_QUANTIDADE..TurnoLogLimits.MAX_QUANTIDADE

    fun toDraftMovimentacao(
        tipo: TipoMovimentacao,
        matchedProduto: ProdutoCatalogo? = null,
    ): Movimentacao = Movimentacao(
        tipo = tipo.code,
        sku = referencia,
        descricao = descricao.ifBlank { matchedProduto?.nomeItem.orEmpty() },
        lote = lote,
        quantidade = quantidade.coerceAtLeast(0L),
        numeroPaletes = 1L,
        produtoId = matchedProduto?.id.orEmpty(),
        materiaPrima = palletDetails.materiaPrima,
        numeroPrensa = palletDetails.numeroPrensa,
        numeroOrdem = palletDetails.numeroOrdem,
        dataFabricacao = palletDetails.dataFabricacao,
        horaCriacao = palletDetails.horaCriacao,
        paleteMp = palletDetails.paleteMp,
        sscc = palletDetails.sscc,
        codigoBarras = palletDetails.codigoBarras,
    )
}

data class ContinuousScanItem(
    val localId: String = java.util.UUID.randomUUID().toString(),
    val tipo: TipoMovimentacao,
    val sku: String = "",
    val descricao: String = "",
    val lote: String = "",
    val quantidade: Long = 0L,
    val numeroPaletes: Long = 1L,
    val produtoId: String = "",
    val palletDetails: PalletDetails = PalletDetails(),
    val matchedBySscc: Boolean = false,
) {
    val isValidForSave: Boolean
        get() = sku.isNotBlank() &&
            descricao.isNotBlank() &&
            quantidade in TurnoLogLimits.MIN_QUANTIDADE..TurnoLogLimits.MAX_QUANTIDADE

    fun toMovimentacao(): Movimentacao = Movimentacao(
        id = localId,
        tipo = tipo.code,
        sku = sku,
        descricao = descricao,
        lote = lote,
        quantidade = quantidade.coerceAtLeast(0L),
        numeroPaletes = numeroPaletes.coerceIn(
            TurnoLogLimits.MIN_PALETES,
            TurnoLogLimits.MAX_PALETES,
        ),
        produtoId = produtoId,
        materiaPrima = palletDetails.materiaPrima,
        numeroPrensa = palletDetails.numeroPrensa,
        numeroOrdem = palletDetails.numeroOrdem,
        dataFabricacao = palletDetails.dataFabricacao,
        horaCriacao = palletDetails.horaCriacao,
        paleteMp = palletDetails.paleteMp,
        sscc = palletDetails.sscc,
        codigoBarras = palletDetails.codigoBarras,
    )
}

interface PalletSheetAnalyzer {
    suspend fun analyzePalletSheet(bitmap: Bitmap): Result<ScannedPalletData>

    suspend fun analyzePalletSheet(
        bitmap: Bitmap,
        isOnline: Boolean,
        liveBarcode: ParsedGs1Barcode? = null,
        catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
    ): Result<ScannedPalletData> = analyzePalletSheet(bitmap).map { parsed ->
        mergeScannedPalletWithHints(
            base = parsed,
            barcode = liveBarcode,
            catalogoProdutos = catalogoProdutos,
        )
    }
}

object HybridPalletSheetAnalyzer : PalletSheetAnalyzer {

    override suspend fun analyzePalletSheet(bitmap: Bitmap): Result<ScannedPalletData> =
        analyzePalletSheet(bitmap = bitmap, isOnline = true)

    override suspend fun analyzePalletSheet(
        bitmap: Bitmap,
        isOnline: Boolean,
        liveBarcode: ParsedGs1Barcode?,
        catalogoProdutos: List<ProdutoCatalogo>,
    ): Result<ScannedPalletData> {
        val scaledBitmap = withContext(Dispatchers.Default) {
            prepareBitmapForAnalysis(bitmap)
        }
        return try {
            val bitmapBarcode = OfflineMlKitScanner.scanBarcodesFromBitmap(scaledBitmap)
            val bestBarcode = OfflineMlKitScanner.mergeBarcodeCandidates(liveBarcode, bitmapBarcode)

            if (!isOnline) {
                return OfflineMlKitScanner.analyzePalletSheetOffline(
                    bitmap = scaledBitmap,
                    liveBarcode = bestBarcode,
                    catalogoProdutos = catalogoProdutos,
                )
            }

            val cloudResult = FirebasePalletSheetAnalyzer.analyzePalletSheet(scaledBitmap)
            if (cloudResult.isSuccess) {
                val merged = mergeScannedPalletWithHints(
                    base = cloudResult.getOrThrow(),
                    barcode = bestBarcode,
                    catalogoProdutos = catalogoProdutos,
                )
                return Result.success(merged)
            }

            // Fallback cleanly to on-device OCR + barcode when cloud AI fails (e.g. unstable signal)
            val offlineResult = OfflineMlKitScanner.analyzePalletSheetOffline(
                bitmap = scaledBitmap,
                liveBarcode = bestBarcode,
                catalogoProdutos = catalogoProdutos,
            )
            if (offlineResult.isSuccess) {
                offlineResult
            } else {
                cloudResult
            }
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }
}

object FirebasePalletSheetAnalyzer : PalletSheetAnalyzer {

    private val palletSheetSchema = Schema.obj(
        properties = mapOf(
            "referencia" to Schema.string(
                description = "Código REFERENCIA / SKU do produto (ex.: 2600040). String vazia se ausente."
            ),
            "lote" to Schema.string(
                description = "Código LOTE do palete (ex.: LO6-272). String vazia se ausente."
            ),
            "descricao" to Schema.string(
                description = "Nome ou descrição do produto impresso na folha (ex.: CP RO-170 AT SOLIDO OLEO). String vazia se ausente."
            ),
            "quantidade" to Schema.integer(
                description = "Quantidade numérica inteira de CANTIDAD / quantidade (ex.: 6300). Retorne 0 se não estiver visível.",
                nullable = true,
            ),
            "materiaPrima" to Schema.string(
                description = "Código após MP: (ex.: LI607221). String vazia se ausente."
            ),
            "numeroPrensa" to Schema.string(
                description = "Valor após Nº PRENSA: (ex.: 01). String vazia se ausente."
            ),
            "numeroOrdem" to Schema.string(
                description = "Valor após Nº ORDEN: (ex.: 18). String vazia se ausente."
            ),
            "dataFabricacao" to Schema.string(
                description = "Data após FECHA DE FABRICACION: (ex.: 29.09.2026). String vazia se ausente."
            ),
            "horaCriacao" to Schema.string(
                description = "Horário após HORA DE CREACIÓN: (ex.: 18:38:10). String vazia se ausente."
            ),
            "paleteMp" to Schema.string(
                description = "Código após PAL. MP: (ex.: 2603380-2642546-003). String vazia se ausente."
            ),
            "sscc" to Schema.string(
                description = "Número após SSCC: (ex.: 378989431633758378). String vazia se ausente."
            ),
            "codigoBarras" to Schema.string(
                description = "Texto completo abaixo do código de barras (ex.: (00)378989431633758378). String vazia se ausente."
            ),
        ),
        optionalProperties = listOf(
            "quantidade",
            "materiaPrima",
            "numeroPrensa",
            "numeroOrdem",
            "dataFabricacao",
            "horaCriacao",
            "paleteMp",
            "sscc",
            "codigoBarras",
        ),
    )

    private val scannerInstruction = content {
        text(
            "Leitor de folha de palete industrial (REFERENCIA, LOTE, descrição, MP, Nº PRENSA, " +
                "Nº ORDEN, FECHA DE FABRICACION, HORA DE CREACIÓN, PAL. MP, SSCC, CANTIDAD e código de barras). " +
                "Extraia exatamente o texto impresso, sem inventar valores. Use string vazia quando ausente."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = palletSheetSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = scannerInstruction,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = scannerInstruction,
        )
    }

    override suspend fun analyzePalletSheet(bitmap: Bitmap): Result<ScannedPalletData> {
        val scaledBitmap = withContext(Dispatchers.Default) {
            prepareBitmapForAnalysis(bitmap)
        }
        return try {
            val prompt = content {
                image(scaledBitmap)
                text("Extraia os campos da folha de palete em JSON.")
            }
            val parsed = runFastThenAccurate(prompt)

            if (parsed.referencia.isBlank() &&
                parsed.descricao.isBlank() &&
                parsed.lote.isBlank() &&
                parsed.quantidade <= 0L &&
                parsed.palletDetails.isEmpty
            ) {
                Result.failure(
                    IllegalStateException("Nenhuma informação de palete foi identificada na foto. Tente novamente com boa iluminação.")
                )
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Pallet sheet scan timed out", e)
            Result.failure(IllegalStateException("Tempo esgotado ao analisar a folha. Tente novamente."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to scan pallet sheet", e)
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: "Não foi possível identificar os dados da folha."
                )
            )
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    private suspend fun streamJson(model: GenerativeModel, prompt: com.google.firebase.ai.type.Content): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private suspend fun runFastThenAccurate(
        prompt: com.google.firebase.ai.type.Content,
    ): ScannedPalletData {
        var usedPrimarySuccessfully = false
        var primaryParsed: ScannedPalletData? = null
        try {
            val rawPrimary = withTimeout(PRIMARY_TIMEOUT_MS) { streamJson(primaryModel, prompt) }
            if (rawPrimary.isNotBlank()) {
                val candidate = parseScannedPalletJson(rawPrimary)
                primaryParsed = candidate
                usedPrimarySuccessfully = true
                if (candidate.hasRequiredFields()) {
                    return candidate
                }
                val detectedSomething = candidate.referencia.isNotBlank() ||
                    candidate.descricao.isNotBlank() ||
                    candidate.lote.isNotBlank() ||
                    !candidate.palletDetails.isEmpty
                if (!detectedSomething) {
                    return candidate
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Fast primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Fast primary model hit transient failure; falling back", e)
        }

        val fallbackRaw = try {
            withTimeout(FALLBACK_TIMEOUT_MS) { streamJson(fallbackModel, prompt) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (usedPrimarySuccessfully && primaryParsed != null) {
                return primaryParsed
            }
            throw e
        }
        if (fallbackRaw.isBlank()) {
            return primaryParsed
                ?: throw IllegalStateException("Não foi possível ler os dados da folha. Tente aproximar a câmera.")
        }
        val fallbackParsed = parseScannedPalletJson(fallbackRaw)
        return if (primaryParsed != null && !fallbackParsed.hasRequiredFields() && primaryParsed.hasRequiredFields()) {
            primaryParsed
        } else {
            fallbackParsed
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }
}

fun parseScannedPalletJson(jsonString: String): ScannedPalletData {
    val obj = JSONObject(jsonString.trim())
    val referencia = obj.optString("referencia").trim().uppercase().take(TurnoLogLimits.MAX_SKU_LENGTH)
    val lote = obj.optString("lote").trim().uppercase().take(TurnoLogLimits.MAX_LOTE_LENGTH)
    val descricao = obj.optString("descricao").trim().take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)

    val quantidade = when {
        obj.isNull("quantidade") -> 0L
        else -> {
            val raw = obj.opt("quantidade")
            when (raw) {
                is Number -> raw.toLong()
                is String -> raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
                else -> obj.optLong("quantidade", 0L)
            }
        }
    }.coerceIn(0L, TurnoLogLimits.MAX_QUANTIDADE)

    var sscc = obj.optString("sscc").trim().take(TurnoLogLimits.MAX_SSCC_LENGTH)
    val codigoBarras = obj.optString("codigoBarras").trim().take(TurnoLogLimits.MAX_CODIGO_BARRAS_LENGTH)
    if (sscc.isBlank() && codigoBarras.isNotBlank()) {
        val cleaned = codigoBarras.removePrefix("(00)").filter { it.isDigit() }
        if (cleaned.length >= 10) {
            sscc = cleaned.take(TurnoLogLimits.MAX_SSCC_LENGTH)
        }
    }

    val details = PalletDetails(
        materiaPrima = obj.optString("materiaPrima").trim().uppercase(),
        numeroPrensa = obj.optString("numeroPrensa").trim(),
        numeroOrdem = obj.optString("numeroOrdem").trim(),
        dataFabricacao = obj.optString("dataFabricacao").trim(),
        horaCriacao = obj.optString("horaCriacao").trim(),
        paleteMp = obj.optString("paleteMp").trim().uppercase(),
        sscc = sscc,
        codigoBarras = codigoBarras,
    ).normalized()

    return ScannedPalletData(
        referencia = referencia,
        lote = lote,
        descricao = descricao,
        quantidade = quantidade,
        palletDetails = details,
    )
}

fun prepareBitmapForAnalysis(bitmap: Bitmap): Bitmap {
    val maxDim = max(bitmap.width, bitmap.height)
    if (maxDim <= MAX_IMAGE_DIMENSION_PX || maxDim <= 0) {
        return bitmap
    }
    val scale = MAX_IMAGE_DIMENSION_PX.toFloat() / maxDim.toFloat()
    val targetWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val targetHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
}

fun decodeBitmapSafelyFromUri(context: Context, uri: Uri): Bitmap? =
    decodeBitmapResultFromUri(context, uri).getOrNull()

fun decodeBitmapResultFromUri(context: Context, uri: Uri): Result<Bitmap> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val imageDecoderResult = runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                val maxDim = max(width, height)
                if (maxDim > 1280 && maxDim > 0) {
                    val scale = 1280f / maxDim.toFloat()
                    decoder.setTargetSize(
                        (width * scale).roundToInt().coerceAtLeast(1),
                        (height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        }
        val decoded = imageDecoderResult.getOrNull()
        if (decoded != null && !decoded.isRecycled && decoded.width > 0 && decoded.height > 0) {
            return Result.success(ensureSoftwareArgb8888Bitmap(decoded))
        }
    }

    return runCatching {
        val decoded = decodeViaBitmapFactory(context, uri)
            ?: throw IllegalStateException(
                "Não foi possível abrir a foto selecionada. Tente outra imagem ou use a câmera."
            )
        ensureSoftwareArgb8888Bitmap(decoded)
    }
}

private fun decodeViaBitmapFactory(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val streamOpened = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
            true
        } ?: false
    }.getOrDefault(false)

    val decoded = if (streamOpened && bounds.outWidth > 0 && bounds.outHeight > 0) {
        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > 1280) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    } else {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val fdBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, fdBounds)
            if (fdBounds.outWidth <= 0 || fdBounds.outHeight <= 0) {
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor)
            } else {
                var sampleSize = 1
                while (max(fdBounds.outWidth / sampleSize, fdBounds.outHeight / sampleSize) > 1280) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decodeOpts)
            }
        }
    } ?: return null

    val rotationDegrees = runCatching {
        context.contentResolver.openInputStream(uri)?.use { exifStream ->
            when (
                ExifInterface(exifStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)

    return rotateBitmapIfNeeded(decoded, rotationDegrees)
}

private fun ensureSoftwareArgb8888Bitmap(bitmap: Bitmap): Bitmap {
    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        bitmap.config == Bitmap.Config.HARDWARE
    if (!isHardware && bitmap.config == Bitmap.Config.ARGB_8888) {
        return bitmap
    }
    val converted = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return bitmap
    if (converted !== bitmap && !bitmap.isRecycled) {
        bitmap.recycle()
    }
    return converted
}

fun rotateBitmapIfNeeded(bitmap: Bitmap, rotationDegrees: Float): Bitmap {
    if (rotationDegrees == 0f) return bitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees) }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap && !bitmap.isRecycled) {
        bitmap.recycle()
    }
    return rotated
}
