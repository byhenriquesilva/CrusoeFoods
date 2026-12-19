package com.example.data.model

import java.text.Normalizer
import java.util.Locale

private val DOC_ID_COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val DOC_ID_INVALID_CHARS_REGEX = Regex("[^a-z0-9]+")
val SAFE_FIRESTORE_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

private val READABLE_REGISTRO_ID_REGEX = Regex(
    "^[a-z0-9\\-]+_(?:1-turno|2-turno|[a-z0-9\\-]+)_[0-9]{4}-[0-9]{2}-[0-9]{2}(?:_[0-9]+)?$"
)
private val LEGACY_OPAQUE_PAL_KEY_REGEX = Regex("^pal_key_(?:SAIDA|RETORNO)_[0-9a-f]{32}$")

fun sanitizeDocIdSlug(
    raw: String,
    maxLength: Int = 48,
    fallback: String = "item",
): String {
    val safeFallback = fallback.ifBlank { "item" }.take(maxLength)
    if (raw.isBlank()) return safeFallback
    val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    val withoutMarks = DOC_ID_COMBINING_MARKS_REGEX.replace(decomposed, "")
    val cleaned = DOC_ID_INVALID_CHARS_REGEX.replace(withoutMarks, "-").trim('-')
    val clamped = cleaned.take(maxLength).trim('-')
    return clamped.ifBlank { safeFallback }
}

fun turnoToDocIdSlug(turno: String): String = when (turno.trim()) {
    "1º Turno" -> "1-turno"
    "2º Turno" -> "2-turno"
    else -> sanitizeDocIdSlug(turno, maxLength = 20, fallback = "turno")
}

fun buildRegistroBaseDocumentId(
    setor: String,
    turno: String,
    dataReferencia: String,
): String {
    val setorSlug = sanitizeDocIdSlug(setor, maxLength = 42, fallback = "setor")
    val turnoSlug = turnoToDocIdSlug(turno)
    val dataSlug = dataReferencia.trim().take(10).takeIf { isValidIsoDate(it) }
        ?: sanitizeDocIdSlug(dataReferencia, maxLength = 16, fallback = "data")
    return "${setorSlug}_${turnoSlug}_${dataSlug}"
}

fun isReadableRegistroDocumentId(id: String): Boolean =
    id.length in 1..TurnoLogLimits.MAX_PRODUTO_ID_LENGTH &&
        id.matches(SAFE_FIRESTORE_DOC_ID_REGEX) &&
        id.matches(READABLE_REGISTRO_ID_REGEX)

fun buildProdutoBaseDocumentId(
    sku: String,
    nomeItem: String,
): String {
    val skuSlug = sanitizeDocIdSlug(sku, maxLength = 32, fallback = "sem-sku")
    val nomeSlug = sanitizeDocIdSlug(nomeItem, maxLength = 48, fallback = "produto")
    return "sku_${skuSlug}_${nomeSlug}"
}

fun isReadableProdutoDocumentId(id: String): Boolean =
    id.startsWith("sku_") &&
        id.length in 5..TurnoLogLimits.MAX_PRODUTO_ID_LENGTH &&
        id.matches(SAFE_FIRESTORE_DOC_ID_REGEX)

fun buildSetorBaseDocumentId(nome: String): String {
    val nomeSlug = sanitizeDocIdSlug(nome, maxLength = 52, fallback = "setor")
    return "setor_${nomeSlug}"
}

fun buildDefaultSetorDocumentId(nome: String): String {
    val slug = sanitizeDocIdSlug(nome, maxLength = 48, fallback = "setor").replace('-', '_')
    return "padrao_${slug}"
}

fun isReadableSetorDocumentId(id: String): Boolean =
    (id.startsWith("setor_") || id.startsWith("padrao_")) &&
        id.length in 7..TurnoLogLimits.MAX_PRODUTO_ID_LENGTH &&
        id.matches(SAFE_FIRESTORE_DOC_ID_REGEX)

fun buildCategoriaBaseDocumentId(nome: String): String {
    val nomeSlug = sanitizeDocIdSlug(nome, maxLength = 48, fallback = "categoria").replace('-', '_')
    return "cat_${nomeSlug}"
}

fun isReadableCategoriaDocumentId(id: String): Boolean =
    id.startsWith("cat_") &&
        id.length in 5..TurnoLogLimits.MAX_PRODUTO_ID_LENGTH &&
        id.matches(SAFE_FIRESTORE_DOC_ID_REGEX)

fun buildMovimentacaoReadableBaseId(
    tipo: TipoMovimentacao,
    sku: String,
    lote: String,
): String {
    val tipoSlug = if (tipo == TipoMovimentacao.SAIDA) "saida" else "retorno"
    val skuSlug = sanitizeDocIdSlug(sku, maxLength = 28, fallback = "sem-sku")
    val loteSlug = sanitizeDocIdSlug(lote, maxLength = 28, fallback = "sem-lote")
    return "${tipoSlug}_sku-${skuSlug}_${loteSlug}"
}

fun isReadableMovimentacaoDocumentId(id: String): Boolean {
    if (id.isBlank() || id.length > TurnoLogLimits.MAX_PRODUTO_ID_LENGTH || !id.matches(SAFE_FIRESTORE_DOC_ID_REGEX)) {
        return false
    }
    if (id.startsWith("pal_sscc_")) return true
    if (id.startsWith("pal_key_")) return !id.matches(LEGACY_OPAQUE_PAL_KEY_REGEX)
    return id.startsWith("saida_sku-") || id.startsWith("retorno_sku-")
}

fun buildRuaBaseDocumentId(nome: String): String {
    val nomeSlug = sanitizeDocIdSlug(nome, maxLength = 52, fallback = "rua")
    return "rua_${nomeSlug}"
}

fun buildCaixaBaseDocumentId(
    sku: String,
    lote: String,
): String {
    val skuSlug = sanitizeDocIdSlug(sku, maxLength = 32, fallback = "sem-sku")
    val loteSlug = sanitizeDocIdSlug(lote, maxLength = 28, fallback = "sem-lote")
    return "caixa_sku-${skuSlug}_${loteSlug}"
}

fun resolveNextUniqueDocId(
    baseId: String,
    existingOrReservedIds: MutableSet<String>,
): String {
    val safeBase = baseId
        .take(112)
        .trimEnd('-', '_')
        .ifBlank { "doc" }
    if (existingOrReservedIds.add(safeBase)) {
        return safeBase
    }
    for (index in 2..10_000) {
        val candidate = "${safeBase}_$index"
        if (candidate.length <= TurnoLogLimits.MAX_PRODUTO_ID_LENGTH && existingOrReservedIds.add(candidate)) {
            return candidate
        }
    }
    val fallback = "${safeBase.take(96)}_${System.currentTimeMillis()}"
    existingOrReservedIds.add(fallback)
    return fallback
}
