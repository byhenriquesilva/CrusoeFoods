package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class RuaEstoque(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nome: String = "",
    val observacao: String = "",
    val criadoPorNome: String = "",
    val criadoPorEmail: String = "",
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
)

enum class TipoMovimentacaoCaixa(val code: String, val label: String) {
    ENTRADA("ENTRADA", "Entrada no estoque"),
    SAIDA_PRODUCAO("SAIDA_PRODUCAO", "Saída para Produção"),
    SAIDA_CD("SAIDA_CD", "Saída para CD"),
    RETORNO("RETORNO", "Retorno para estoque"),
    TRANSFERENCIA("TRANSFERENCIA", "Transferência entre ruas"),
    AJUSTE("AJUSTE", "Ajuste manual"),
    EXCLUSAO("EXCLUSAO", "Exclusão do estoque");

    companion object {
        fun fromCode(code: String): TipoMovimentacaoCaixa =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: ENTRADA
    }
}

@Keep
@IgnoreExtraProperties
data class MovimentacaoCaixa(
    @DocumentId val id: String = "",
    val userId: String = "",
    val usuarioNome: String = "",
    val usuarioEmail: String = "",
    val tipo: String = TipoMovimentacaoCaixa.ENTRADA.code,
    val sku: String = "",
    val descricao: String = "",
    val lote: String = "",
    val quantidade: Long = 0L,
    val numeroPaletes: Long = 1L,
    val produtoId: String = "",
    val ruaOrigemId: String = "",
    val ruaOrigemNome: String = "",
    val ruaDestinoId: String = "",
    val ruaDestinoNome: String = "",
    val registroDiarioId: String = "",
    val movimentacaoRegistroId: String = "",
    val setor: String = "",
    val turno: String = "",
    val observacao: String = "",
    val dataReferencia: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
) {
    val tipoEnum: TipoMovimentacaoCaixa
        get() = TipoMovimentacaoCaixa.fromCode(tipo)

    val autorDisplay: String
        get() = usuarioNome.trim().ifBlank { usuarioEmail.trim() }.ifBlank { "Usuário" }
}

enum class StatusCaixa(val code: String, val label: String) {
    ATIVO("ATIVO", "Ativo"),
    ESGOTADO("ESGOTADO", "Esgotado"),
    TRANSFERIDO("TRANSFERIDO", "Transferido"),
    EXCLUIDO("EXCLUIDO", "Excluído");

    companion object {
        fun fromCode(code: String?): StatusCaixa =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: ATIVO
    }
}

@Keep
@IgnoreExtraProperties
data class CaixaEstoque(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ruaId: String = "",
    val sku: String = "",
    val descricao: String = "",
    val lote: String = "",
    val quantidade: Long = 0L,
    val numeroPaletes: Long = 1L,
    val produtoId: String = "",
    val observacao: String = "",
    val criadoPorNome: String = "",
    val criadoPorEmail: String = "",
    val status: String = StatusCaixa.ATIVO.code,
    val encerradoEm: Timestamp? = null,
    val encerradoPorUid: String = "",
    val encerradoPorNome: String = "",
    val encerradoPorEmail: String = "",
    val ruaDestinoId: String = "",
    val ruaDestinoNome: String = "",
    val caixaDestinoId: String = "",
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val lancadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
) {
    val autorDisplay: String
        get() = criadoPorNome.trim().ifBlank { criadoPorEmail.trim() }

    val statusEnum: StatusCaixa
        get() = StatusCaixa.fromCode(status)

    fun estaAtivo(): Boolean =
        !excluido && quantidade > 0L && statusEnum == StatusCaixa.ATIVO
}

data class CaixaSkuResumo(
    val skuKey: String,
    val skuDisplay: String,
    val descricoes: List<String>,
    val totalQuantidade: Long,
    val totalPaletes: Long,
    val entradas: List<CaixaEstoque>,
)

data class RuaEstoqueResumo(
    val rua: RuaEstoque,
    val caixas: List<CaixaEstoque> = emptyList(),
    val skusAgrupados: List<CaixaSkuResumo> = emptyList(),
    val totalQuantidade: Long = 0L,
    val totalPaletes: Long = 0L,
) {
    val totalSkusDistintos: Int get() = skusAgrupados.size
}

data class RuaDetalheData(
    val rua: RuaEstoque,
    val caixas: List<CaixaEstoque>,
    val skusAgrupados: List<CaixaSkuResumo>,
    val totalQuantidade: Long,
    val totalPaletes: Long,
)

data class SaidaEstoqueResultado(
    val movimentacaoId: String,
    val quantidadeBaixada: Long = 0L,
    val paletesRemovidos: Int = 0,
    val paletesAtualizados: Int = 0,
    val primaryRuaId: String = "",
    val ruasAfetadas: List<String> = emptyList(),
    val isCaixaItem: Boolean = false,
    val quantidadeSolicitada: Long = 0L,
    val estoqueDisponivelAntes: Long = 0L,
    val quantidadeRetornada: Long = 0L,
    val retornoRuaId: String = "",
    val retornoRuaNome: String = "",
    val retornoCaixaId: String = "",
)

data class BaixaEstoqueItemPlano(
    val ruaId: String,
    val ruaNome: String,
    val caixa: CaixaEstoque,
    val quantidadeAbatida: Long,
    val novaQuantidade: Long,
    val removerDocumento: Boolean,
)

data class PlanoBaixaEstoque(
    val operacoes: List<BaixaEstoqueItemPlano>,
    val totalAbatido: Long,
    val primaryRuaId: String,
    val ruasAfetadas: List<String>,
)

fun agruparCaixasPorSku(caixas: List<CaixaEstoque>): List<CaixaSkuResumo> {
    if (caixas.isEmpty()) return emptyList()

    return caixas
        .groupBy { it.sku.trim().uppercase() }
        .map { (skuKey, items) ->
            val sortedItems = items.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
            CaixaSkuResumo(
                skuKey = skuKey,
                skuDisplay = sortedItems.firstOrNull()?.sku?.trim().orEmpty().ifBlank { skuKey },
                descricoes = sortedItems.map { it.descricao.trim() }.filter { it.isNotBlank() }.distinct(),
                totalQuantidade = sortedItems.sumOf { it.quantidade },
                totalPaletes = sortedItems.sumOf { it.numeroPaletes.coerceAtLeast(1L) },
                entradas = sortedItems,
            )
        }
        .sortedByDescending { group ->
            group.entradas.firstOrNull()?.lancadoEm ?: Timestamp(0, 0)
        }
}

fun construirRuaEstoqueResumo(
    rua: RuaEstoque,
    caixas: List<CaixaEstoque>,
): RuaEstoqueResumo {
    val sorted = caixas.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
    val grouped = agruparCaixasPorSku(sorted)
    return RuaEstoqueResumo(
        rua = rua,
        caixas = sorted,
        skusAgrupados = grouped,
        totalQuantidade = sorted.sumOf { it.quantidade },
        totalPaletes = sorted.sumOf { it.numeroPaletes.coerceAtLeast(1L) },
    )
}

fun calcularEstoqueCaixasPorSku(ruas: List<RuaEstoqueResumo>): Map<String, Long> {
    if (ruas.isEmpty()) return emptyMap()
    val totals = mutableMapOf<String, Long>()
    for (rua in ruas) {
        for (caixa in rua.caixas) {
            val key = caixa.sku.trim().uppercase()
            if (key.isNotBlank() && caixa.estaAtivo()) {
                totals[key] = (totals[key] ?: 0L) + caixa.quantidade
            }
        }
    }
    return totals
}

fun filtrarRuasEstoque(
    ruas: List<RuaEstoqueResumo>,
    query: String,
): List<RuaEstoqueResumo> {
    val normQuery = normalizarTextoBusca(query)
    if (normQuery.isEmpty()) return ruas
    return ruas.filter { resumo ->
        correspondeBuscaTexto(resumo.rua.nome, normQuery) ||
            correspondeBuscaTexto(resumo.rua.observacao, normQuery) ||
            resumo.caixas.any { caixa ->
                correspondeBuscaTexto(caixa.sku, normQuery) ||
                    correspondeBuscaTexto(caixa.descricao, normQuery) ||
                    correspondeBuscaTexto(caixa.lote, normQuery)
            }
    }
}

fun filtrarCaixasSkuPorBusca(
    grupos: List<CaixaSkuResumo>,
    query: String,
): List<CaixaSkuResumo> {
    val normQuery = normalizarTextoBusca(query)
    if (normQuery.isEmpty()) return grupos
    return grupos.mapNotNull { grupo ->
        val skuMatches = correspondeBuscaTexto(grupo.skuDisplay, normQuery) ||
            grupo.descricoes.any { correspondeBuscaTexto(it, normQuery) }
        if (skuMatches) {
            grupo
        } else {
            val entradasFiltradas = grupo.entradas.filter { entrada ->
                correspondeBuscaTexto(entrada.lote, normQuery) ||
                    correspondeBuscaTexto(entrada.observacao, normQuery) ||
                    correspondeBuscaTexto(entrada.descricao, normQuery)
            }
            if (entradasFiltradas.isEmpty()) {
                null
            } else {
                grupo.copy(
                    totalQuantidade = entradasFiltradas.sumOf { it.quantidade },
                    totalPaletes = entradasFiltradas.sumOf { it.numeroPaletes.coerceAtLeast(1L) },
                    entradas = entradasFiltradas,
                )
            }
        }
    }
}

fun calcularPlanoBaixaEstoqueCaixas(
    ruas: List<RuaEstoqueResumo>,
    sku: String,
    quantidadeSolicitada: Long,
    preferredRuaId: String? = null,
): PlanoBaixaEstoque {
    val targetSkuKey = sku.trim().uppercase()
    if (targetSkuKey.isBlank() || quantidadeSolicitada <= 0L || ruas.isEmpty()) {
        return PlanoBaixaEstoque(
            operacoes = emptyList(),
            totalAbatido = 0L,
            primaryRuaId = "",
            ruasAfetadas = emptyList(),
        )
    }

    data class Candidato(
        val ruaId: String,
        val ruaNome: String,
        val isPreferred: Boolean,
        val caixa: CaixaEstoque,
    )

    val prefId = preferredRuaId?.trim().orEmpty()
    val candidatos = ruas
        .flatMap { resumo ->
            resumo.caixas
                .filter { it.estaAtivo() && it.sku.trim().uppercase() == targetSkuKey }
                .map { caixa ->
                    Candidato(
                        ruaId = resumo.rua.id,
                        ruaNome = resumo.rua.nome,
                        isPreferred = prefId.isNotBlank() && resumo.rua.id == prefId,
                        caixa = caixa,
                    )
                }
        }
        .sortedWith(
            compareByDescending<Candidato> { it.isPreferred }
                .thenBy { it.caixa.lancadoEm ?: Timestamp(Long.MAX_VALUE, 0) }
                .thenBy { it.ruaNome.lowercase() }
                .thenBy { it.caixa.id }
        )

    var restante = quantidadeSolicitada
    val ops = mutableListOf<BaixaEstoqueItemPlano>()
    val ruasAfetadas = linkedSetOf<String>()
    var primaryRuaId = ""

    for (cand in candidatos) {
        if (restante <= 0L) break
        val disponivel = cand.caixa.quantidade
        if (disponivel <= 0L) continue
        val abatido = minOf(disponivel, restante)
        val novaQtd = (disponivel - abatido).coerceAtLeast(0L)
        if (primaryRuaId.isEmpty()) {
            primaryRuaId = cand.ruaId
        }
        if (cand.ruaNome.isNotBlank()) {
            ruasAfetadas.add(cand.ruaNome)
        }
        ops.add(
            BaixaEstoqueItemPlano(
                ruaId = cand.ruaId,
                ruaNome = cand.ruaNome,
                caixa = cand.caixa,
                quantidadeAbatida = abatido,
                novaQuantidade = novaQtd,
                removerDocumento = novaQtd <= 0L,
            )
        )
        restante -= abatido
    }

    return PlanoBaixaEstoque(
        operacoes = ops,
        totalAbatido = ops.sumOf { it.quantidadeAbatida },
        primaryRuaId = primaryRuaId,
        ruasAfetadas = ruasAfetadas.toList(),
    )
}
