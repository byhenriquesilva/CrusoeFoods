package com.example.data.model

import androidx.annotation.Keep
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

data class PalletDetails(
    val materiaPrima: String = "",
    val numeroPrensa: String = "",
    val numeroOrdem: String = "",
    val dataFabricacao: String = "",
    val horaCriacao: String = "",
    val paleteMp: String = "",
    val sscc: String = "",
    val codigoBarras: String = "",
) {
    val isEmpty: Boolean
        get() = materiaPrima.isBlank() &&
            numeroPrensa.isBlank() &&
            numeroOrdem.isBlank() &&
            dataFabricacao.isBlank() &&
            horaCriacao.isBlank() &&
            paleteMp.isBlank() &&
            sscc.isBlank() &&
            codigoBarras.isBlank()

    fun normalized(): PalletDetails = PalletDetails(
        materiaPrima = materiaPrima.trim().take(TurnoLogLimits.MAX_MATERIA_PRIMA_LENGTH),
        numeroPrensa = numeroPrensa.trim().take(TurnoLogLimits.MAX_NUMERO_PRENSA_LENGTH),
        numeroOrdem = numeroOrdem.trim().take(TurnoLogLimits.MAX_NUMERO_ORDEM_LENGTH),
        dataFabricacao = dataFabricacao.trim().take(TurnoLogLimits.MAX_DATA_FABRICACAO_LENGTH),
        horaCriacao = horaCriacao.trim().take(TurnoLogLimits.MAX_HORA_CRIACAO_LENGTH),
        paleteMp = paleteMp.trim().take(TurnoLogLimits.MAX_PALETE_MP_LENGTH),
        sscc = sscc.trim().take(TurnoLogLimits.MAX_SSCC_LENGTH),
        codigoBarras = codigoBarras.trim().take(TurnoLogLimits.MAX_CODIGO_BARRAS_LENGTH),
    )
}

@Keep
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
    val materiaPrima: String = "",
    val numeroPrensa: String = "",
    val numeroOrdem: String = "",
    val dataFabricacao: String = "",
    val horaCriacao: String = "",
    val paleteMp: String = "",
    val sscc: String = "",
    val codigoBarras: String = "",
    @ServerTimestamp val lancadoEm: Timestamp? = null,
) {
    val palletDetails: PalletDetails
        get() = PalletDetails(
            materiaPrima = materiaPrima,
            numeroPrensa = numeroPrensa,
            numeroOrdem = numeroOrdem,
            dataFabricacao = dataFabricacao,
            horaCriacao = horaCriacao,
            paleteMp = paleteMp,
            sscc = sscc,
            codigoBarras = codigoBarras,
        )

    val hasPalletDetails: Boolean
        get() = !palletDetails.isEmpty
}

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

fun isSamePalletUniqueKey(
    movimentacao: Movimentacao,
    descricao: String,
    lote: String,
    numeroOrdem: String,
): Boolean {
    val targetDesc = normalizarTextoBusca(descricao)
    val targetLote = normalizarTextoBusca(lote)
    val targetOrdem = normalizarTextoBusca(numeroOrdem)
    if (targetDesc.isBlank() || targetLote.isBlank() || targetOrdem.isBlank()) return false

    return normalizarTextoBusca(movimentacao.descricao) == targetDesc &&
        normalizarTextoBusca(movimentacao.lote) == targetLote &&
        normalizarTextoBusca(movimentacao.numeroOrdem) == targetOrdem
}

fun encontrarMovimentacaoDuplicadaPorChavePalete(
    existentes: List<Movimentacao>,
    descricao: String,
    lote: String,
    numeroOrdem: String,
): Movimentacao? = existentes.firstOrNull {
    isSamePalletUniqueKey(
        movimentacao = it,
        descricao = descricao,
        lote = lote,
        numeroOrdem = numeroOrdem,
    )
}

