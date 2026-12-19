package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ProdutoCatalogo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sku: String = "",
    val nomeItem: String = "",
    val categoriaId: String = "",
    val categoriaNome: String = "",
    val criadoPorNome: String = "",
    val criadoPorEmail: String = "",
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
) {
    val autorDisplay: String
        get() {
            val nome = criadoPorNome.trim()
            val email = criadoPorEmail.trim()
            return when {
                nome.isNotBlank() && email.isNotBlank() -> "$nome ($email)"
                nome.isNotBlank() -> nome
                email.isNotBlank() -> email
                else -> "Usuário não identificado"
            }
        }
}

fun filtrarSugestoesProdutos(
    catalogo: List<ProdutoCatalogo>,
    query: String,
    porSku: Boolean,
    limit: Int = 6,
): List<ProdutoCatalogo> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()

    return catalogo
        .mapNotNull { produto ->
            val score = calcularRelevanciaBuscaProduto(
                sku = produto.sku,
                nomeItem = produto.nomeItem,
                query = q,
                porSku = porSku,
            )
            if (score > 0) produto to score else null
        }
        .sortedWith(
            compareByDescending<Pair<ProdutoCatalogo, Int>> { it.second }
                .thenBy { it.first.nomeItem.lowercase() }
        )
        .take(limit)
        .map { it.first }
}
