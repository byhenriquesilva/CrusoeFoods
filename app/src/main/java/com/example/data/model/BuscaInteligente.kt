package com.example.data.model

import java.text.Normalizer
import java.util.Locale

private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val MULTI_SPACE_REGEX = Regex("\\s+")
private val WORD_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")

fun normalizarTextoBusca(texto: String): String {
    if (texto.isBlank()) return ""
    val decomposed = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
    val withoutMarks = COMBINING_MARKS_REGEX.replace(decomposed, "")
    return MULTI_SPACE_REGEX.replace(withoutMarks.lowercase(Locale.ROOT), " ").trim()
}

fun correspondeBuscaTexto(alvo: String, query: String): Boolean {
    val normQuery = normalizarTextoBusca(query)
    if (normQuery.isEmpty()) return true
    val normAlvo = normalizarTextoBusca(alvo)
    if (normAlvo.contains(normQuery)) return true

    val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }
    if (queryTokens.isEmpty()) return true
    val alvoWords = normAlvo.split(WORD_SPLIT_REGEX).filter { it.isNotBlank() }
    return queryTokens.all { token ->
        normAlvo.contains(token) || alvoWords.any { word -> tokenFuzzyMatchesWord(token, word) > 0 }
    }
}

fun calcularRelevanciaBuscaProduto(
    sku: String,
    nomeItem: String,
    query: String,
    porSku: Boolean,
): Int {
    val normQuery = normalizarTextoBusca(query)
    if (normQuery.isEmpty()) return 0

    val normNome = normalizarTextoBusca(nomeItem)
    val normSku = normalizarTextoBusca(sku)
    val primary = if (porSku) normSku else normNome
    val secondary = if (porSku) normNome else normSku

    if (primary == normQuery) return 1000
    if (primary.startsWith(normQuery)) return 900

    val primaryWords = primary.split(WORD_SPLIT_REGEX).filter { it.isNotBlank() }
    if (primaryWords.any { it.startsWith(normQuery) }) return 800
    if (primary.contains(normQuery)) return 700

    val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }
    if (queryTokens.size > 1 && queryTokens.all { primary.contains(it) }) return 600

    val combined = "$normNome $normSku"
    if (queryTokens.all { combined.contains(it) }) return 500

    if (secondary.startsWith(normQuery)) return 450
    if (secondary.contains(normQuery)) return 400

    if (!porSku && normQuery.length >= 3) {
        val nomeWords = normNome.split(WORD_SPLIT_REGEX).filter { it.isNotBlank() }
        if (nomeWords.isNotEmpty()) {
            var totalScore = 0
            var allMatched = true
            for (token in queryTokens) {
                val bestTokenScore = if (normNome.contains(token)) {
                    100
                } else {
                    nomeWords.maxOfOrNull { word -> tokenFuzzyMatchesWord(token, word) } ?: 0
                }
                if (bestTokenScore == 0) {
                    allMatched = false
                    break
                }
                totalScore += bestTokenScore
            }
            if (allMatched && totalScore > 0) {
                return 200 + (totalScore / queryTokens.size)
            }
        }
    }

    return 0
}

private fun tokenFuzzyMatchesWord(token: String, word: String): Int {
    if (token.isEmpty() || word.isEmpty()) return 0
    if (word.startsWith(token)) return 95
    if (word.contains(token)) return 85
    if (token.length < 3) return 0

    val maxEdits = when {
        token.length <= 3 -> 0
        token.length <= 6 -> 1
        else -> 2
    }
    if (maxEdits == 0) return 0

    // Full word fuzzy comparison (handles typos like "oloe" -> "oleo", "garafa" -> "garrafa")
    val fullDist = damerauLevenshteinDistance(token, word)
    if (fullDist <= maxEdits) {
        return (80 - fullDist * 20).coerceAtLeast(20)
    }

    // Prefix fuzzy comparison while user is still typing a longer word (e.g., "asuc" -> "acucar")
    if (word.length > token.length && token.length >= 4) {
        val sameOrSwappedStart = token[0] == word[0] ||
            (word.length >= 2 && token[0] == word[1] && token[1] == word[0])
        if (sameOrSwappedStart) {
            val prefixDist = damerauLevenshteinDistance(token, word.take(token.length))
            if (prefixDist <= 1) {
                return 50
            }
        }
    }

    return 0
}

fun damerauLevenshteinDistance(a: String, b: String): Int {
    val lenA = a.length
    val lenB = b.length
    if (lenA == 0) return lenB
    if (lenB == 0) return lenA

    val dp = Array(lenA + 1) { IntArray(lenB + 1) }
    for (i in 0..lenA) dp[i][0] = i
    for (j in 0..lenB) dp[0][j] = j

    for (i in 1..lenA) {
        for (j in 1..lenB) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var best = minOf(
                dp[i - 1][j] + 1,      // deletion
                dp[i][j - 1] + 1,      // insertion
                dp[i - 1][j - 1] + cost // substitution
            )
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                best = minOf(best, dp[i - 2][j - 2] + 1) // adjacent transposition
            }
            dp[i][j] = best
        }
    }
    return dp[lenA][lenB]
}
