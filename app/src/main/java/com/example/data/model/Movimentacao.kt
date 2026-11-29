package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TipoMovimentacao(val code: String, val tabLabel: String) {
    SAIDA("SAIDA", "SAÍDAS"),
    RETORNO("RETORNO", "RETORNOS");

    companion object {
        fun fromCode(code: String): TipoMovimentacao =
            entries.firstOrNull { it.code == code } ?: SAIDA
    }
}

@IgnoreExtraProperties
data class Movimentacao(
    @DocumentId val id: String = "",
    val userId: String = "",
    val registroDiarioId: String = "",
    val tipo: String = TipoMovimentacao.SAIDA.code,
    val sku: String = "",
    val descricao: String = "",
    val lote: String = "",
    val quantidade: Long = 0L,
    val numeroPaletes: Long = 0L,
    val produtoId: String = "",
    @ServerTimestamp val lancadoEm: Timestamp? = null,
)

data class LoteNoSku(
    val loteKey: String,
    val loteDisplay: String,
    val totalQuantidade: Long,
    val totalPaletes: Long,
    val lancamentos: List<Movimentacao>,
) {
    val semLote: Boolean get() = loteKey.isBlank()
}

data class SkuAgrupado(
    val skuKey: String,
    val skuDisplay: String,
    val descricoes: List<String>,
    val totalQuantidade: Long,
    val totalPaletes: Long,
    val lotes: List<LoteNoSku>,
)

fun agruparMovimentacoesPorSkuELote(movimentacoes: List<Movimentacao>): List<SkuAgrupado> {
    if (movimentacoes.isEmpty()) return emptyList()

    return movimentacoes
        .groupBy { it.sku.trim().uppercase() }
        .map { (skuKey, skuItems) ->
            val sortedSkuItems = skuItems.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
            val lotesAgrupados = sortedSkuItems
                .groupBy { it.lote.trim().uppercase() }
                .map { (loteKey, loteItems) ->
                    val sortedLoteItems = loteItems.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
                    LoteNoSku(
                        loteKey = loteKey,
                        loteDisplay = sortedLoteItems.firstOrNull()?.lote?.trim().orEmpty().ifBlank { "Sem lote" },
                        totalQuantidade = sortedLoteItems.sumOf { it.quantidade },
                        totalPaletes = sortedLoteItems.sumOf { it.numeroPaletes },
                        lancamentos = sortedLoteItems,
                    )
                }
                .sortedByDescending { lote ->
                    lote.lancamentos.firstOrNull()?.lancadoEm ?: Timestamp(0, 0)
                }

            SkuAgrupado(
                skuKey = skuKey,
                skuDisplay = sortedSkuItems.firstOrNull()?.sku?.trim().orEmpty().ifBlank { skuKey },
                descricoes = sortedSkuItems.map { it.descricao.trim() }.filter { it.isNotBlank() }.distinct(),
                totalQuantidade = sortedSkuItems.sumOf { it.quantidade },
                totalPaletes = sortedSkuItems.sumOf { it.numeroPaletes },
                lotes = lotesAgrupados,
            )
        }
        .sortedByDescending { skuGroup ->
            skuGroup.lotes.firstOrNull()?.lancamentos?.firstOrNull()?.lancadoEm ?: Timestamp(0, 0)
        }
}
