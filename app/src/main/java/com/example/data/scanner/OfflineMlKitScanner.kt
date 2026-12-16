package com.example.data.scanner

import android.graphics.Bitmap
import com.example.data.model.ProdutoCatalogo
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object OfflineMlKitScanner {

    private val barcodeOptions: BarcodeScannerOptions by lazy {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_PDF417,
            )
            .build()
    }

    private val sharedBarcodeScanner: BarcodeScanner by lazy {
        BarcodeScanning.getClient(barcodeOptions)
    }

    private val sharedTextRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    fun createLiveBarcodeScanner(): BarcodeScanner =
        BarcodeScanning.getClient(barcodeOptions)

    fun selectBestGs1Barcode(barcodes: List<Barcode>): ParsedGs1Barcode? {
        if (barcodes.isEmpty()) return null
        val parsedList = barcodes.mapNotNull { barcode ->
            val raw = barcode.rawValue ?: barcode.displayValue ?: return@mapNotNull null
            parseGs1Barcode(rawValue = raw, formatLabel = formatLabel(barcode.format))
        }
        return parsedList.maxByOrNull { scoreBarcodePriority(it) }
    }

    suspend fun scanBarcodesFromBitmap(bitmap: Bitmap): ParsedGs1Barcode? = runCatching {
        val image = InputImage.fromBitmap(bitmap, 0)
        val barcodes = sharedBarcodeScanner.process(image).awaitTask()
        selectBestGs1Barcode(barcodes)
    }.getOrNull()

    data class OfflineAnalysisSnapshot(
        val bestBarcode: ParsedGs1Barcode?,
        val recognizedText: String,
        val parsedOcr: ScannedPalletData,
    )

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = runCatching {
        val image = InputImage.fromBitmap(bitmap, 0)
        sharedTextRecognizer.process(image).awaitTask().text
    }.getOrDefault("")

    suspend fun analyzeBarcodeAndText(
        bitmap: Bitmap,
        liveBarcode: ParsedGs1Barcode? = null,
        catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
    ): OfflineAnalysisSnapshot {
        val image = InputImage.fromBitmap(bitmap, 0)
        val bitmapBarcode = runCatching {
            val barcodes = sharedBarcodeScanner.process(image).awaitTask()
            selectBestGs1Barcode(barcodes)
        }.getOrNull()

        val bestBarcode = mergeBarcodeCandidates(liveBarcode, bitmapBarcode)

        val recognizedText = runCatching {
            sharedTextRecognizer.process(image).awaitTask().text
        }.getOrDefault("")

        val parsed = parsePalletSheetFromOcrText(
            rawText = recognizedText,
            preDetectedBarcode = bestBarcode,
            catalogoProdutos = catalogoProdutos,
        )
        return OfflineAnalysisSnapshot(
            bestBarcode = bestBarcode,
            recognizedText = recognizedText,
            parsedOcr = parsed,
        )
    }

    suspend fun analyzePalletSheetOffline(
        bitmap: Bitmap,
        liveBarcode: ParsedGs1Barcode? = null,
        catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
    ): Result<ScannedPalletData> {
        return runCatching {
            val snapshot = analyzeBarcodeAndText(
                bitmap = bitmap,
                liveBarcode = liveBarcode,
                catalogoProdutos = catalogoProdutos,
            )
            val parsed = snapshot.parsedOcr

            if (parsed.referencia.isBlank() &&
                parsed.descricao.isBlank() &&
                parsed.lote.isBlank() &&
                parsed.quantidade <= 0L &&
                parsed.palletDetails.isEmpty
            ) {
                throw IllegalStateException(
                    "Modo offline: aponte para o código de barras SSCC ou fotografe a folha com boa iluminação."
                )
            }
            parsed
        }
    }

    fun mergeBarcodeCandidates(
        primary: ParsedGs1Barcode?,
        secondary: ParsedGs1Barcode?,
    ): ParsedGs1Barcode? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        return if (scoreBarcodePriority(secondary) > scoreBarcodePriority(primary)) {
            secondary.copy(
                sscc = secondary.sscc.ifBlank { primary.sscc },
                referencia = secondary.referencia.ifBlank { primary.referencia },
                lote = secondary.lote.ifBlank { primary.lote },
                quantidade = if (secondary.quantidade > 0L) secondary.quantidade else primary.quantidade,
                dataFabricacao = secondary.dataFabricacao.ifBlank { primary.dataFabricacao },
            )
        } else {
            primary.copy(
                sscc = primary.sscc.ifBlank { secondary.sscc },
                referencia = primary.referencia.ifBlank { secondary.referencia },
                lote = primary.lote.ifBlank { secondary.lote },
                quantidade = if (primary.quantidade > 0L) primary.quantidade else secondary.quantidade,
                dataFabricacao = primary.dataFabricacao.ifBlank { secondary.dataFabricacao },
            )
        }
    }

    private fun scoreBarcodePriority(parsed: ParsedGs1Barcode): Int {
        var score = 0
        if (parsed.sscc.length == 18) score += 100
        if (parsed.sscc.isNotBlank()) score += 40
        if (parsed.isGs1Format) score += 25
        if (parsed.referencia.isNotBlank()) score += 15
        if (parsed.lote.isNotBlank()) score += 15
        if (parsed.quantidade > 0L) score += 15
        if (isValidGs1SsccCheckDigit(parsed.sscc)) score += 10
        return score
    }

    private fun formatLabel(format: Int): String = when (format) {
        Barcode.FORMAT_CODE_128 -> "GS1-128"
        Barcode.FORMAT_QR_CODE -> "QR Code"
        Barcode.FORMAT_DATA_MATRIX -> "DataMatrix"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_ITF -> "ITF-14"
        Barcode.FORMAT_CODE_39 -> "Code 39"
        else -> "Código de Barras"
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}
