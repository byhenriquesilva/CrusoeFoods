package com.example.data.scanner

import com.example.data.model.PalletDetails
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.correspondeBuscaTexto
import com.example.data.model.normalizarTextoBusca
import com.example.data.model.normalizeSscc

private const val GS_CHAR = '\u001D'

data class ParsedGs1Barcode(
    val rawValue: String,
    val displayCode: String,
    val sscc: String = "",
    val referencia: String = "",
    val lote: String = "",
    val quantidade: Long = 0L,
    val dataFabricacao: String = "",
    val formatLabel: String = "",
    val isGs1Format: Boolean = false,
) {
    val hasSscc: Boolean get() = sscc.isNotBlank()
}

private val PARENTHESIZED_AI_REGEX = Regex("\\(([0-9]{2,4})\\)([^(]+)")
private val PLAIN_DATE_REGEX = Regex("\\b([0-3]?\\d)[./-]([01]?\\d)[./-](20\\d{2}|\\d{2})\\b")
private val PLAIN_TIME_REGEX = Regex("\\b([012]?\\d:[0-5]\\d(?::[0-5]\\d)?)\\b")
private val SSCC_IN_TEXT_REGEX = Regex("(?:\\(00\\)\\s*|SSCC[:\\s-]*)?([0-9][0-9\\s-]{16,24}[0-9])", RegexOption.IGNORE_CASE)
private val INLINE_REF_REGEX = Regex(
    "(?:REFERENCIA|REFERÊNCIA|REF\\.?|SKU)[ \\t]*[:.\\-#]?[ \\t]*([A-Z0-9][A-Z0-9\\-/]{2,24})",
    RegexOption.IGNORE_CASE,
)
private val INLINE_LOTE_REGEX = Regex(
    "\\b(?:LOTE|LOT)[ \\t]*[:.\\-#]?[ \\t]*([A-Z0-9][A-Z0-9\\-/]{1,24})",
    RegexOption.IGNORE_CASE,
)
private val INLINE_CANTIDAD_REGEX = Regex(
    "(?:CANTIDAD|QUANTIDADE|QTD\\.?|UNIDADES)[ \\t]*[:.\\-]?[ \\t]*(\\d{1,3}(?:[., ]\\d{3})+|\\d{1,8})(?:[ \\t]*(?:UN(?:ID)?|P[CZ]S?|KG|CX))?",
    RegexOption.IGNORE_CASE,
)
private val INLINE_ORDEN_REGEX = Regex(
    "(?:N[º°o.]*[ \\t]*)?(?:ORDEN|ORDEM)(?:[ \\t]*N[º°o.]*)?[ \\t]*[:.\\-#]?[ \\t]*([A-Z0-9][A-Z0-9\\-/]{0,19})",
    RegexOption.IGNORE_CASE,
)
private val INLINE_MP_REGEX = Regex(
    "(?:MATERIA[ \\t]*PRIMA|MATÉRIA[ \\t\\-]*PRIMA|\\bMP)[ \\t]*[:.\\-#]?[ \\t]*([A-Z0-9][A-Z0-9\\-/]{2,24})",
    RegexOption.IGNORE_CASE,
)
private val INLINE_PAL_MP_REGEX = Regex(
    "(?:PAL\\.?[ \\t]*MP|PAL[E]?TE[ \\t]*MP)[ \\t]*[:.\\-#]?[ \\t]*([A-Z0-9][A-Z0-9\\-/]{3,32})",
    RegexOption.IGNORE_CASE,
)

fun isValidGs1SsccCheckDigit(sscc18: String): Boolean {
    val digits = sscc18.filter { it.isDigit() }
    if (digits.length != 18) return false
    var sum = 0
    for (i in 0 until 17) {
        val digit = digits[i] - '0'
        // Starting from the rightmost payload digit (index 16), weights alternate 3, 1, 3, ...
        val weight = if ((16 - i) % 2 == 0) 3 else 1
        sum += digit * weight
    }
    val expectedCheck = (10 - (sum % 10)) % 10
    val actualCheck = digits[17] - '0'
    return expectedCheck == actualCheck
}

fun parseGs1Barcode(
    rawValue: String,
    formatLabel: String = "",
): ParsedGs1Barcode? {
    val stripped = rawValue
        .trim()
        .removePrefix("]C1")
        .removePrefix("]d2")
        .removePrefix("]Q3")
        .trimStart(GS_CHAR)
        .trim()
    if (stripped.isBlank()) return null

    // Case 1: Parenthesized GS1-128 e.g. "(00)378989431633758378(10)LO6-272(37)6300"
    val parenMatches = PARENTHESIZED_AI_REGEX.findAll(stripped).toList()
    if (parenMatches.isNotEmpty()) {
        var sscc = ""
        var referencia = ""
        var gtinFallback = ""
        var lote = ""
        var quantidade = 0L
        var dataFabricacao = ""

        parenMatches.forEach { match ->
            val ai = match.groupValues[1]
            val value = match.groupValues[2].replace(GS_CHAR.toString(), "").trim()
            when (ai) {
                "00" -> if (sscc.isBlank()) sscc = normalizeSscc(value)
                "01", "02" -> if (gtinFallback.isBlank()) gtinFallback = value.filter { it.isDigit() }
                "241", "240", "91" -> if (referencia.isBlank()) {
                    referencia = value.uppercase().take(TurnoLogLimits.MAX_SKU_LENGTH)
                }
                "10" -> if (lote.isBlank()) {
                    lote = value.uppercase().take(TurnoLogLimits.MAX_LOTE_LENGTH)
                }
                "37", "30" -> if (quantidade <= 0L) {
                    quantidade = value.filter { it.isDigit() }.toLongOrNull()
                        ?.coerceIn(0L, TurnoLogLimits.MAX_QUANTIDADE) ?: 0L
                }
                "11" -> if (dataFabricacao.isBlank()) {
                    dataFabricacao = parseYyMmDdToBrDate(value)
                }
            }
        }

        val resolvedRef = referencia.ifBlank { gtinFallback.take(TurnoLogLimits.MAX_SKU_LENGTH) }
        val display = if (sscc.isNotBlank() && parenMatches.size == 1 && parenMatches.first().groupValues[1] == "00") {
            "(00)$sscc"
        } else {
            stripped.replace(GS_CHAR.toString(), "").take(TurnoLogLimits.MAX_CODIGO_BARRAS_LENGTH)
        }
        return ParsedGs1Barcode(
            rawValue = rawValue.trim(),
            displayCode = display,
            sscc = sscc,
            referencia = resolvedRef,
            lote = lote,
            quantidade = quantidade,
            dataFabricacao = dataFabricacao,
            formatLabel = formatLabel,
            isGs1Format = true,
        )
    }

    // Case 2: Raw unparenthesized GS1-128 (with FNC1/GS \u001D separators or fixed-length AIs)
    if (stripped.contains(GS_CHAR) || (stripped.startsWith("00") && stripped.filter { it.isDigit() }.length >= 20)) {
        val parsedRaw = parseUnparenthesizedGs1(stripped, rawValue.trim(), formatLabel)
        if (parsedRaw != null && (parsedRaw.sscc.isNotBlank() || parsedRaw.referencia.isNotBlank() || parsedRaw.lote.isNotBlank())) {
            return parsedRaw
        }
    }

    // Case 3: Plain SSCC (18 digits or "00" + 18 digits) or standard 1D/2D pallet barcode
    val noSpaceOrHyphen = stripped.replace(GS_CHAR.toString(), "").replace(" ", "").replace("-", "")
    val digitsOnly = noSpaceOrHyphen.filter { it.isDigit() }
    if (digitsOnly.length == noSpaceOrHyphen.length) {
        if (digitsOnly.length == 20 && digitsOnly.startsWith("00")) {
            val sscc = digitsOnly.substring(2)
            return ParsedGs1Barcode(
                rawValue = rawValue.trim(),
                displayCode = "(00)$sscc",
                sscc = sscc,
                formatLabel = formatLabel,
                isGs1Format = true,
            )
        }
        if (digitsOnly.length == 18) {
            return ParsedGs1Barcode(
                rawValue = rawValue.trim(),
                displayCode = "(00)$digitsOnly",
                sscc = digitsOnly,
                formatLabel = formatLabel,
                isGs1Format = true,
            )
        }
    }

    val normalizedFallback = normalizeSscc(stripped)
    val cleanDisplay = stripped.replace(GS_CHAR.toString(), " ").trim()
        .take(TurnoLogLimits.MAX_CODIGO_BARRAS_LENGTH)
    if (cleanDisplay.length < 4) return null

    return ParsedGs1Barcode(
        rawValue = rawValue.trim(),
        displayCode = cleanDisplay,
        sscc = normalizedFallback,
        formatLabel = formatLabel,
        isGs1Format = false,
    )
}

private fun parseUnparenthesizedGs1(
    input: String,
    rawValue: String,
    formatLabel: String,
): ParsedGs1Barcode? {
    var i = 0
    var sscc = ""
    var referencia = ""
    var gtinFallback = ""
    var lote = ""
    var quantidade = 0L
    var dataFabricacao = ""
    var matchedAnyAi = false

    fun readUntilGs(start: Int): Pair<String, Int> {
        val gsIdx = input.indexOf(GS_CHAR, start)
        return if (gsIdx >= 0) {
            input.substring(start, gsIdx) to (gsIdx + 1)
        } else {
            input.substring(start) to input.length
        }
    }

    while (i < input.length) {
        if (input[i] == GS_CHAR) {
            i++
            continue
        }
        val rem = input.length - i
        val ai2 = if (rem >= 2) input.substring(i, i + 2) else ""
        val ai3 = if (rem >= 3) input.substring(i, i + 3) else ""

        when {
            ai2 == "00" && rem >= 20 && input.substring(i + 2, i + 20).all { it.isDigit() } -> {
                matchedAnyAi = true
                if (sscc.isBlank()) sscc = input.substring(i + 2, i + 20)
                i += 20
            }

            (ai2 == "01" || ai2 == "02") && rem >= 16 && input.substring(i + 2, i + 16).all { it.isDigit() } -> {
                matchedAnyAi = true
                if (gtinFallback.isBlank()) gtinFallback = input.substring(i + 2, i + 16)
                i += 16
            }

            (ai2 == "11" || ai2 == "15" || ai2 == "17") && rem >= 8 && input.substring(i + 2, i + 8).all { it.isDigit() } -> {
                matchedAnyAi = true
                if (ai2 == "11" && dataFabricacao.isBlank()) {
                    dataFabricacao = parseYyMmDdToBrDate(input.substring(i + 2, i + 8))
                }
                i += 8
            }

            ai3 == "241" || ai3 == "240" -> {
                matchedAnyAi = true
                val (value, next) = readUntilGs(i + 3)
                if (referencia.isBlank()) {
                    referencia = value.trim().uppercase().take(TurnoLogLimits.MAX_SKU_LENGTH)
                }
                i = next
            }

            ai2 == "10" -> {
                matchedAnyAi = true
                val (value, next) = readUntilGs(i + 2)
                if (lote.isBlank()) {
                    lote = value.trim().uppercase().take(TurnoLogLimits.MAX_LOTE_LENGTH)
                }
                i = next
            }

            ai2 == "37" || ai2 == "30" -> {
                matchedAnyAi = true
                val (segment, next) = readUntilGs(i + 2)
                val digits = segment.takeWhile { it.isDigit() }
                if (quantidade <= 0L && digits.isNotEmpty()) {
                    quantidade = digits.toLongOrNull()?.coerceIn(0L, TurnoLogLimits.MAX_QUANTIDADE) ?: 0L
                }
                i = if (digits.length < segment.length && segment.length > 0 && !input.contains(GS_CHAR)) {
                    i + 2 + digits.length
                } else {
                    next
                }
            }

            else -> {
                if (!matchedAnyAi) return null
                val (_, next) = readUntilGs(i)
                i = next.coerceAtLeast(i + 1)
            }
        }
    }

    if (!matchedAnyAi) return null
    val resolvedRef = referencia.ifBlank { gtinFallback.take(TurnoLogLimits.MAX_SKU_LENGTH) }
    val display = if (sscc.isNotBlank() && resolvedRef.isBlank() && lote.isBlank() && quantidade == 0L) {
        "(00)$sscc"
    } else {
        input.replace(GS_CHAR.toString(), "").trim().take(TurnoLogLimits.MAX_CODIGO_BARRAS_LENGTH)
    }
    return ParsedGs1Barcode(
        rawValue = rawValue,
        displayCode = display,
        sscc = sscc,
        referencia = resolvedRef,
        lote = lote,
        quantidade = quantidade,
        dataFabricacao = dataFabricacao,
        formatLabel = formatLabel,
        isGs1Format = true,
    )
}

private fun parseYyMmDdToBrDate(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    if (digits.length != 6) return ""
    val yy = digits.substring(0, 2).toIntOrNull() ?: return ""
    val mm = digits.substring(2, 4).toIntOrNull() ?: return ""
    val dd = digits.substring(4, 6).toIntOrNull() ?: return ""
    if (mm !in 1..12 || dd !in 1..31) return ""
    val year = 2000 + yy
    return "%02d.%02d.%04d".format(dd, mm, year)
}

fun mergeScannedPalletSources(
    primary: ScannedPalletData,
    secondary: ScannedPalletData? = null,
    barcode: ParsedGs1Barcode? = null,
    catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
    defaultNumeroPrensa: String = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA,
): ScannedPalletData {
    val sanitizedPrimaryDetails = sanitizeOrdemAgainstMateriaPrima(primary.palletDetails)
    val sanitizedSecondaryDetails = secondary?.palletDetails?.let(::sanitizeOrdemAgainstMateriaPrima)
    val combined = ScannedPalletData(
        referencia = primary.referencia.trim().ifBlank { secondary?.referencia?.trim().orEmpty() },
        lote = primary.lote.trim().ifBlank { secondary?.lote?.trim().orEmpty() },
        descricao = primary.descricao.trim().ifBlank { secondary?.descricao?.trim().orEmpty() },
        quantidade = if (primary.quantidade > 0L) primary.quantidade else (secondary?.quantidade ?: 0L),
        palletDetails = PalletDetails(
            materiaPrima = sanitizedPrimaryDetails.materiaPrima.trim()
                .ifBlank { sanitizedSecondaryDetails?.materiaPrima?.trim().orEmpty() },
            numeroPrensa = defaultNumeroPrensa.ifBlank {
                sanitizedPrimaryDetails.numeroPrensa.trim()
                    .ifBlank { sanitizedSecondaryDetails?.numeroPrensa?.trim().orEmpty() }
            },
            numeroOrdem = sanitizedPrimaryDetails.numeroOrdem.trim()
                .ifBlank { sanitizedSecondaryDetails?.numeroOrdem?.trim().orEmpty() },
            dataFabricacao = sanitizedPrimaryDetails.dataFabricacao.trim()
                .ifBlank { sanitizedSecondaryDetails?.dataFabricacao?.trim().orEmpty() },
            horaCriacao = sanitizedPrimaryDetails.horaCriacao.trim()
                .ifBlank { sanitizedSecondaryDetails?.horaCriacao?.trim().orEmpty() },
            paleteMp = sanitizedPrimaryDetails.paleteMp.trim()
                .ifBlank { sanitizedSecondaryDetails?.paleteMp?.trim().orEmpty() },
            sscc = sanitizedPrimaryDetails.sscc.trim()
                .ifBlank { sanitizedSecondaryDetails?.sscc?.trim().orEmpty() },
            codigoBarras = sanitizedPrimaryDetails.codigoBarras.trim()
                .ifBlank { sanitizedSecondaryDetails?.codigoBarras?.trim().orEmpty() },
        ),
    )
    return mergeScannedPalletWithHints(
        base = combined,
        barcode = barcode,
        catalogoProdutos = catalogoProdutos,
        defaultNumeroPrensa = defaultNumeroPrensa,
    )
}

fun mergeScannedPalletWithHints(
    base: ScannedPalletData,
    barcode: ParsedGs1Barcode? = null,
    catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
    defaultNumeroPrensa: String = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA,
): ScannedPalletData {
    var referencia = base.referencia.trim().uppercase()
    var lote = base.lote.trim().uppercase()
    var descricao = base.descricao.trim()
    var quantidade = base.quantidade

    val resolvedDetails = sanitizeOrdemAgainstMateriaPrima(
        base.palletDetails.copy(
            numeroPrensa = base.palletDetails.numeroPrensa.trim().ifBlank { defaultNumeroPrensa },
            dataFabricacao = base.palletDetails.dataFabricacao.ifBlank {
                barcode?.dataFabricacao.orEmpty()
            },
            sscc = barcode?.sscc?.takeIf { it.isNotBlank() }
                ?: base.palletDetails.sscc,
            codigoBarras = barcode?.displayCode?.takeIf { it.isNotBlank() }
                ?: base.palletDetails.codigoBarras,
        ).normalized()
    )

    if (referencia.isBlank() && barcode?.referencia?.isNotBlank() == true) {
        referencia = barcode.referencia
    }
    if (lote.isBlank() && barcode?.lote?.isNotBlank() == true) {
        lote = barcode.lote
    }
    if (quantidade <= 0L && barcode != null && barcode.quantidade > 0L) {
        quantidade = barcode.quantidade
    }

    var matchedCatalog = catalogoProdutos.firstOrNull {
        referencia.isNotBlank() && it.sku.trim().equals(referencia, ignoreCase = true)
    }
    if (matchedCatalog == null && descricao.isNotBlank()) {
        val descNorm = normalizarTextoBusca(descricao)
        val candidates = catalogoProdutos.filter {
            normalizarTextoBusca(it.nomeItem) == descNorm ||
                correspondeBuscaTexto(it.nomeItem, descricao)
        }
        if (candidates.size == 1) {
            matchedCatalog = candidates.first()
        }
    }

    if (matchedCatalog != null) {
        if (referencia.isBlank()) {
            referencia = matchedCatalog.sku.trim().uppercase()
        }
        if (descricao.isBlank()) {
            descricao = matchedCatalog.nomeItem.trim()
        }
    }

    return ScannedPalletData(
        referencia = referencia.take(TurnoLogLimits.MAX_SKU_LENGTH),
        lote = lote.take(TurnoLogLimits.MAX_LOTE_LENGTH),
        descricao = descricao.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH),
        quantidade = quantidade.coerceIn(0L, TurnoLogLimits.MAX_QUANTIDADE),
        palletDetails = resolvedDetails,
    )
}

fun parsePalletSheetFromOcrText(
    rawText: String,
    preDetectedBarcode: ParsedGs1Barcode? = null,
    catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
): ScannedPalletData {
    val lines = rawText
        .lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }

    var referencia = ""
    var lote = ""
    var descricao = ""
    var quantidade = 0L
    var materiaPrima = ""
    var numeroPrensa = ""
    var numeroOrdem = ""
    var dataFabricacao = ""
    var horaCriacao = ""
    var paleteMp = ""
    var sscc = ""
    var codigoBarras = ""

    fun valueAtOrNextLine(lineIndex: Int, inlineValue: String): String {
        val cleaned = inlineValue.trim(':', '-', ' ', '\t', '#')
        if (cleaned.isNotBlank() && !looksLikePalletHeader(cleaned)) return cleaned
        val next = lines.getOrNull(lineIndex + 1)?.trim().orEmpty()
        return if (next.isNotBlank() && !looksLikePalletHeader(next)) next else ""
    }

    // Pass 1: Line-by-line prefix & label extraction
    lines.forEachIndexed { idx, line ->
        val norm = normalizarTextoBusca(line)

        if (referencia.isBlank() && matchesLabelPrefix(norm, listOf("referencia", "ref", "sku"))) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val token = extractFirstToken(candidate).uppercase()
            if (token.isNotBlank() && !looksLikePalletHeader(token)) {
                referencia = token
            }
        }

        if (lote.isBlank() && matchesLabelPrefix(norm, listOf("lote", "lot"))) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val token = extractFirstToken(candidate).uppercase()
            if (token.isNotBlank() && !looksLikePalletHeader(token)) {
                lote = token
            }
        }

        if (descricao.isBlank() && matchesLabelPrefix(
                norm,
                listOf("descripcion", "descricao", "producto", "produto", "item")
            )
        ) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            if (candidate.isNotBlank()) descricao = candidate
        }

        if (quantidade <= 0L && matchesLabelPrefix(
                norm,
                listOf("cantidad", "quantidade", "qtd", "unidades")
            )
        ) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val parsedQtd = extractQuantityFromText(candidate)
            if (parsedQtd > 0L) quantidade = parsedQtd
        }

        if (paleteMp.isBlank() && (norm.startsWith("pal. mp") || norm.startsWith("pal mp") || norm.startsWith("palete mp") || norm.startsWith("pallet mp"))) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val token = extractFirstToken(candidate).uppercase()
            if (token.isNotBlank() && !looksLikePalletHeader(token)) {
                paleteMp = token
            }
        }

        if (materiaPrima.isBlank() && (norm == "mp" || norm.startsWith("mp:") || norm.startsWith("mp ") || norm.startsWith("materia prima"))) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val token = extractFirstToken(candidate).uppercase()
            if (token.isNotBlank() && !looksLikePalletHeader(token)) {
                materiaPrima = token
            }
        }

        if (numeroPrensa.isBlank() && norm.contains("prensa")) {
            val candidate = valueAtOrNextLine(idx, stripLabelAfterKeyword(line, "prensa"))
            val token = extractFirstToken(candidate)
            if (token.isNotBlank() && !looksLikePalletHeader(token)) {
                numeroPrensa = token
            }
        }

        if (numeroOrdem.isBlank() && (norm.contains("orden") || norm.contains("ordem"))) {
            val inlineMatch = INLINE_ORDEN_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val candidate = inlineMatch.ifBlank {
                valueAtOrNextLine(idx, stripLabelAfterKeyword(line, "orde"))
            }
            val token = extractFirstToken(candidate)
            if (token.isNotBlank() && !looksLikePalletHeader(token)) {
                numeroOrdem = token
            }
        }

        if (dataFabricacao.isBlank() && (norm.contains("fabricac") || norm.startsWith("fecha") || norm.startsWith("data"))) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val dateMatch = PLAIN_DATE_REGEX.find(candidate) ?: PLAIN_DATE_REGEX.find(line)
            if (dateMatch != null) {
                dataFabricacao = dateMatch.value
            }
        }

        if (horaCriacao.isBlank() && norm.contains("hora")) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val timeMatch = PLAIN_TIME_REGEX.find(candidate) ?: PLAIN_TIME_REGEX.find(line)
            if (timeMatch != null) {
                horaCriacao = timeMatch.value
            }
        }

        if (sscc.isBlank() && (norm.startsWith("sscc") || line.startsWith("(00)"))) {
            val candidate = valueAtOrNextLine(idx, stripLabelPrefix(line))
            val normalized = normalizeSscc(candidate.ifBlank { line })
            if (normalized.isNotBlank()) {
                sscc = normalized
                if (codigoBarras.isBlank()) {
                    codigoBarras = "(00)$normalized"
                }
            }
        }
    }

    // Pass 2: Inline multi-column regex sweep across full OCR text (handles columns merged on one line)
    if (referencia.isBlank()) {
        INLINE_REF_REGEX.findAll(rawText)
            .map { it.groupValues[1].trim().uppercase() }
            .firstOrNull { !looksLikePalletHeader(it) }
            ?.let { referencia = it }
    }
    if (lote.isBlank()) {
        INLINE_LOTE_REGEX.findAll(rawText)
            .map { it.groupValues[1].trim().uppercase() }
            .firstOrNull { !looksLikePalletHeader(it) }
            ?.let { lote = it }
    }
    if (quantidade <= 0L) {
        INLINE_CANTIDAD_REGEX.findAll(rawText)
            .map { extractQuantityFromText(it.groupValues[1]) }
            .firstOrNull { it > 0L }
            ?.let { quantidade = it }
    }
    if (numeroOrdem.isBlank()) {
        INLINE_ORDEN_REGEX.findAll(rawText)
            .map { it.groupValues[1].trim().uppercase() }
            .firstOrNull { !looksLikePalletHeader(it) && it.any { ch -> ch.isDigit() } }
            ?.let { numeroOrdem = it }
    }
    if (paleteMp.isBlank()) {
        INLINE_PAL_MP_REGEX.findAll(rawText)
            .map { it.groupValues[1].trim().uppercase() }
            .firstOrNull { !looksLikePalletHeader(it) }
            ?.let { paleteMp = it }
    }
    if (materiaPrima.isBlank()) {
        INLINE_MP_REGEX.findAll(rawText)
            .map { it.groupValues[1].trim().uppercase() }
            .firstOrNull { !looksLikePalletHeader(it) && it != "MP" }
            ?.let { materiaPrima = it }
    }

    // Pass 3: SSCC / date / time / catalog SKU fallback across full text
    if (sscc.isBlank()) {
        val textSsccMatch = SSCC_IN_TEXT_REGEX.findAll(rawText)
            .map { normalizeSscc(it.groupValues[1]) }
            .firstOrNull { it.length >= 18 }
        if (!textSsccMatch.isNullOrBlank()) {
            sscc = textSsccMatch
            if (codigoBarras.isBlank()) {
                codigoBarras = "(00)$textSsccMatch"
            }
        }
    }
    if (dataFabricacao.isBlank()) {
        PLAIN_DATE_REGEX.find(rawText)?.let { dataFabricacao = it.value }
    }
    if (horaCriacao.isBlank()) {
        PLAIN_TIME_REGEX.find(rawText)?.let { horaCriacao = it.value }
    }
    if (referencia.isBlank() && catalogoProdutos.isNotEmpty()) {
        val normText = normalizarTextoBusca(rawText)
        val matchingProduct = catalogoProdutos.firstOrNull { prod ->
            val sku = prod.sku.trim()
            sku.length >= 4 && Regex("\\b${Regex.escape(sku.lowercase())}\\b").containsMatchIn(normText)
        }
        if (matchingProduct != null) {
            referencia = matchingProduct.sku.trim().uppercase()
            if (descricao.isBlank()) {
                descricao = matchingProduct.nomeItem.trim()
            }
        }
    }

    if (materiaPrima.isNotBlank() && numeroOrdem.equals(materiaPrima, ignoreCase = true)) {
        numeroOrdem = ""
    }

    val rawResult = ScannedPalletData(
        referencia = referencia,
        lote = lote,
        descricao = descricao,
        quantidade = quantidade,
        palletDetails = sanitizeOrdemAgainstMateriaPrima(
            PalletDetails(
                materiaPrima = materiaPrima,
                numeroPrensa = numeroPrensa.ifBlank { TurnoLogDefaults.DEFAULT_NUMERO_PRENSA },
                numeroOrdem = numeroOrdem,
                dataFabricacao = dataFabricacao,
                horaCriacao = horaCriacao,
                paleteMp = paleteMp,
                sscc = sscc,
                codigoBarras = codigoBarras,
            )
        ),
    )

    return mergeScannedPalletWithHints(
        base = rawResult,
        barcode = preDetectedBarcode,
        catalogoProdutos = catalogoProdutos,
    )
}

private fun sanitizeOrdemAgainstMateriaPrima(details: PalletDetails): PalletDetails =
    if (details.materiaPrima.isNotBlank() &&
        details.numeroOrdem.isNotBlank() &&
        details.numeroOrdem.equals(details.materiaPrima, ignoreCase = true)
    ) {
        details.copy(numeroOrdem = "")
    } else {
        details
    }

private fun matchesLabelPrefix(normLine: String, prefixes: List<String>): Boolean =
    prefixes.any { prefix ->
        normLine == prefix ||
            normLine.startsWith("$prefix:") ||
            normLine.startsWith("$prefix.") ||
            normLine.startsWith("$prefix ")
    }

private fun looksLikePalletHeader(line: String): Boolean {
    val norm = normalizarTextoBusca(line)
        .replace('º', 'o')
        .replace('°', 'o')
        .trimEnd(':', '.', '-')
    val headers = listOf(
        "referencia", "ref", "sku", "lote", "lot", "descripcion", "descricao", "producto",
        "produto", "cantidad", "quantidade", "qtd", "unidades", "pal. mp", "pal mp",
        "palete mp", "pallet mp", "materia prima", "mp", "prensa", "no prensa", "n prensa",
        "orden", "ordem", "no orden", "n orden", "no ordem", "n ordem",
        "fecha", "fecha de fabricacion", "data",
        "hora", "hora de creacion", "sscc"
    )
    return headers.any {
        norm == it ||
            norm.startsWith("$it:") ||
            norm.startsWith("$it ") ||
            norm.startsWith("$it.")
    }
}

private fun stripLabelPrefix(line: String): String {
    val colonIdx = line.indexOf(':')
    if (colonIdx in 1..28) {
        return line.substring(colonIdx + 1).trim()
    }
    val spaceIdx = line.indexOf(' ')
    if (spaceIdx in 1..20) {
        return line.substring(spaceIdx + 1).trim()
    }
    return ""
}

private fun stripLabelAfterKeyword(line: String, keywordFragment: String): String {
    val keywordMatch = Regex("\\b[a-zA-Z]*${Regex.escape(keywordFragment)}[a-zA-Z]*", RegexOption.IGNORE_CASE)
        .find(line)
    val startIdx = if (keywordMatch != null) {
        var pos = keywordMatch.range.last + 1
        val trailingSuffix = Regex("^[ \\t]*(?:n[º°o.]*)?[ \\t]*[:.\\-#]?[ \\t]*", RegexOption.IGNORE_CASE)
            .find(line.substring(pos))
        if (trailingSuffix != null) {
            pos += trailingSuffix.value.length
        }
        pos
    } else {
        val colonIdx = line.indexOf(':')
        if (colonIdx in 1..30) colonIdx + 1 else return ""
    }
    val after = line.substring(startIdx.coerceAtMost(line.length)).trim()
    if (after.isBlank() || looksLikePalletHeader(after)) return ""
    return after
}

private fun extractFirstToken(candidate: String): String =
    candidate.trim().split(Regex("\\s+")).firstOrNull()?.trim(',', ';', ':').orEmpty()

private fun extractQuantityFromText(candidate: String): Long {
    val numericMatch = Regex("\\d{1,3}(?:[.,\\s]\\d{3})+|\\d+").find(candidate)?.value ?: return 0L
    val digits = numericMatch.filter { it.isDigit() }
    return digits.toLongOrNull()?.coerceIn(0L, TurnoLogLimits.MAX_QUANTIDADE) ?: 0L
}
