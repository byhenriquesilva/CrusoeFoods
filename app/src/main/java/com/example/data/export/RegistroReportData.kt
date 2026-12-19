package com.example.data.export

import com.example.data.model.Movimentacao
import com.example.data.model.RegistroDiario
import com.example.data.model.TipoMovimentacao
import com.google.firebase.Timestamp
import java.io.File
import java.text.NumberFormat
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class ExportFormat(
    val label: String,
    val description: String,
    val extension: String,
    val mimeType: String,
) {
    EXCEL(
        label = "Planilha Excel (.xlsx)",
        description = "Totais gerais, por SKU e por lote, fórmulas automáticas e filtros.",
        extension = "xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    ),
}

data class ExportedReportFile(
    val fileName: String,
    val savedLocationLabel: String,
    val shareFile: File,
    val format: ExportFormat,
)

data class ProductConsolidatedRow(
    val skuKey: String,
    val skuDisplay: String,
    val descricao: String,
    val lotesDistintos: Int,
    val lotesResumo: String,
    val saidaQtd: Long,
    val saidaPaletes: Long,
    val retornoQtd: Long,
    val retornoPaletes: Long,
) {
    val saldoQtd: Long get() = saidaQtd - retornoQtd
    val saldoPaletes: Long get() = saidaPaletes - retornoPaletes
}

data class ReportSummaryMetrics(
    val saidas: List<Movimentacao>,
    val retornos: List<Movimentacao>,
    val saidasPorSku: List<com.example.data.model.SkuAgrupado>,
    val retornosPorSku: List<com.example.data.model.SkuAgrupado>,
    val totaisPorProduto: List<ProductConsolidatedRow>,
    val totalSaidaQtd: Long,
    val totalSaidaPaletes: Long,
    val totalRetornoQtd: Long,
    val totalRetornoPaletes: Long,
    val totalLancamentos: Int,
    val skusDistintos: Int,
    val lotesDistintos: Int,
) {
    val saldoLiquidoQtd: Long get() = totalSaidaQtd - totalRetornoQtd
    val saldoLiquidoPaletes: Long get() = totalSaidaPaletes - totalRetornoPaletes
}

private fun sortSkuGroupsForReport(
    movimentacoes: List<Movimentacao>,
): List<com.example.data.model.SkuAgrupado> {
    return com.example.data.model.agruparMovimentacoesPorSkuELote(movimentacoes)
        .map { grp ->
            val sortedLotes = grp.lotes.sortedWith(
                compareBy<com.example.data.model.LoteNoSku> { it.semLote }
                    .thenBy { it.loteDisplay.uppercase() }
            )
            grp.copy(lotes = sortedLotes)
        }
        .sortedBy { it.skuDisplay.uppercase() }
}

private fun buildProductConsolidatedRows(
    movimentacoes: List<Movimentacao>,
): List<ProductConsolidatedRow> {
    if (movimentacoes.isEmpty()) return emptyList()
    return movimentacoes
        .groupBy { it.sku.trim().uppercase() }
        .map { (skuKey, items) ->
            val saidas = items.filter { it.tipo == TipoMovimentacao.SAIDA.code }
            val retornos = items.filter { it.tipo == TipoMovimentacao.RETORNO.code }
            val skuDisplay = items.firstOrNull { it.sku.isNotBlank() }?.sku?.trim().orEmpty().ifBlank { skuKey }
            val descricao = items.map { it.descricao.trim() }.filter { it.isNotBlank() }.distinct()
                .joinToString(" • ")
                .ifBlank { "-" }
            val lotesLabels = items.map { it.lote.trim().ifBlank { "Sem lote" } }
                .distinctBy { it.uppercase() }
                .sortedWith(compareBy<String> { it.equals("Sem lote", ignoreCase = true) }.thenBy { it.uppercase() })
            ProductConsolidatedRow(
                skuKey = skuKey,
                skuDisplay = skuDisplay,
                descricao = descricao,
                lotesDistintos = lotesLabels.size,
                lotesResumo = lotesLabels.joinToString(", "),
                saidaQtd = saidas.sumOf { it.quantidade },
                saidaPaletes = saidas.sumOf { it.numeroPaletes },
                retornoQtd = retornos.sumOf { it.quantidade },
                retornoPaletes = retornos.sumOf { it.numeroPaletes },
            )
        }
        .sortedBy { it.skuDisplay.uppercase() }
}

fun buildReportSummaryMetrics(movimentacoes: List<Movimentacao>): ReportSummaryMetrics {
    val sorted = movimentacoes.sortedWith(
        compareBy<Movimentacao> { if (it.tipo == TipoMovimentacao.SAIDA.code) 0 else 1 }
            .thenBy { it.sku.trim().uppercase() }
            .thenBy { it.lote.trim().uppercase() }
            .thenBy { it.lancadoEm?.seconds ?: 0L }
    )
    val saidas = sorted.filter { it.tipo == TipoMovimentacao.SAIDA.code }
    val retornos = sorted.filter { it.tipo == TipoMovimentacao.RETORNO.code }
    val distinctLotes = sorted.map {
        it.sku.trim().uppercase() to it.lote.trim().uppercase()
    }.distinct().size
    return ReportSummaryMetrics(
        saidas = saidas,
        retornos = retornos,
        saidasPorSku = sortSkuGroupsForReport(saidas),
        retornosPorSku = sortSkuGroupsForReport(retornos),
        totaisPorProduto = buildProductConsolidatedRows(sorted),
        totalSaidaQtd = saidas.sumOf { it.quantidade },
        totalSaidaPaletes = saidas.sumOf { it.numeroPaletes },
        totalRetornoQtd = retornos.sumOf { it.quantidade },
        totalRetornoPaletes = retornos.sumOf { it.numeroPaletes },
        totalLancamentos = sorted.size,
        skusDistintos = sorted.map { it.sku.trim().uppercase() }.filter { it.isNotBlank() }.distinct().size,
        lotesDistintos = distinctLotes,
    )
}

enum class ConsolidatedExportScope(
    val code: String,
    val label: String,
    val tituloRelatorio: String,
) {
    DIA(
        code = "dia",
        label = "Dia Completo",
        tituloRelatorio = "RELATÓRIO CONSOLIDADO DO DIA",
    ),
    SEMANA(
        code = "semana",
        label = "Semana",
        tituloRelatorio = "RELATÓRIO CONSOLIDADO DA SEMANA",
    ),
    MES(
        code = "mes",
        label = "Mês",
        tituloRelatorio = "RELATÓRIO CONSOLIDADO DO MÊS",
    );

    fun toPeriodoVisualizacao(): com.example.data.model.PeriodoVisualizacao = when (this) {
        DIA -> com.example.data.model.PeriodoVisualizacao.DIA
        SEMANA -> com.example.data.model.PeriodoVisualizacao.SEMANA
        MES -> com.example.data.model.PeriodoVisualizacao.MES
    }

    companion object {
        fun fromPeriodo(periodo: com.example.data.model.PeriodoVisualizacao): ConsolidatedExportScope = when (periodo) {
            com.example.data.model.PeriodoVisualizacao.DIA -> DIA
            com.example.data.model.PeriodoVisualizacao.SEMANA -> SEMANA
            com.example.data.model.PeriodoVisualizacao.MES -> MES
            com.example.data.model.PeriodoVisualizacao.ANO -> MES
        }
    }
}

data class ConsolidatedRegistroEntry(
    val registro: RegistroDiario,
    val movimentacoes: List<Movimentacao>,
)

data class ConsolidatedMovimentacaoRow(
    val registro: RegistroDiario,
    val movimentacao: Movimentacao,
)

data class SectorShiftSummaryRow(
    val dataReferencia: String,
    val turno: String,
    val setor: String,
    val responsavel: String,
    val saidasLancamentos: Int,
    val saidaQtd: Long,
    val saidaPaletes: Long,
    val retornosLancamentos: Int,
    val retornoQtd: Long,
    val retornoPaletes: Long,
)

data class ConsolidatedReportMetrics(
    val entriesOrdered: List<ConsolidatedRegistroEntry>,
    val rowsOrdered: List<ConsolidatedMovimentacaoRow>,
    val sectorShiftRows: List<SectorShiftSummaryRow>,
    val summary: ReportSummaryMetrics,
    val setoresDistintos: Int,
    val turnosDistintos: Int,
)

fun buildConsolidatedReportMetrics(
    entries: List<ConsolidatedRegistroEntry>,
): ConsolidatedReportMetrics {
    val entriesOrdered = entries.sortedWith(
        compareBy<ConsolidatedRegistroEntry> { it.registro.dataReferencia }
            .thenBy { it.registro.turno }
            .thenBy { it.registro.setor.trim().lowercase() }
            .thenBy { it.registro.id }
    )
    val allMovs = entriesOrdered.flatMap { it.movimentacoes }
    val summary = buildReportSummaryMetrics(allMovs)

    val rowsOrdered = entriesOrdered
        .flatMap { entry ->
            entry.movimentacoes.map { mov ->
                ConsolidatedMovimentacaoRow(registro = entry.registro, movimentacao = mov)
            }
        }
        .sortedWith(
            compareBy<ConsolidatedMovimentacaoRow> { if (it.movimentacao.tipo == TipoMovimentacao.SAIDA.code) 0 else 1 }
                .thenBy { it.registro.dataReferencia }
                .thenBy { it.registro.turno }
                .thenBy { it.registro.setor.trim().lowercase() }
                .thenBy { it.movimentacao.sku.trim().uppercase() }
                .thenBy { it.movimentacao.lote.trim().uppercase() }
                .thenBy { it.movimentacao.lancadoEm?.seconds ?: 0L }
        )

    val sectorShiftRows = entriesOrdered.map { entry ->
        val saidas = entry.movimentacoes.filter { it.tipo == TipoMovimentacao.SAIDA.code }
        val retornos = entry.movimentacoes.filter { it.tipo == TipoMovimentacao.RETORNO.code }
        SectorShiftSummaryRow(
            dataReferencia = entry.registro.dataReferencia,
            turno = entry.registro.turno,
            setor = entry.registro.setor,
            responsavel = entry.registro.autorDisplay,
            saidasLancamentos = saidas.size,
            saidaQtd = saidas.sumOf { it.quantidade },
            saidaPaletes = saidas.sumOf { it.numeroPaletes },
            retornosLancamentos = retornos.size,
            retornoQtd = retornos.sumOf { it.quantidade },
            retornoPaletes = retornos.sumOf { it.numeroPaletes },
        )
    }

    val setoresDistintos = entriesOrdered.map { it.registro.setor.trim().lowercase() }
        .filter { it.isNotBlank() }
        .distinct()
        .size
    val turnosDistintos = entriesOrdered.map { it.registro.turno.trim().lowercase() }
        .filter { it.isNotBlank() }
        .distinct()
        .size

    return ConsolidatedReportMetrics(
        entriesOrdered = entriesOrdered,
        rowsOrdered = rowsOrdered,
        sectorShiftRows = sectorShiftRows,
        summary = summary,
        setoresDistintos = setoresDistintos,
        turnosDistintos = turnosDistintos,
    )
}

fun filtrarRegistrosParaConsolidado(
    registros: List<com.example.data.model.RegistroDiarioResumo>,
    scope: ConsolidatedExportScope,
    anchorIso: String,
    targetContaUserId: String? = null,
): List<com.example.data.model.RegistroDiarioResumo> {
    val contaFilter = targetContaUserId?.trim()?.takeIf { it.isNotBlank() }
    val modo = scope.toPeriodoVisualizacao()
    return registros
        .filter { item ->
            val matchesConta = contaFilter == null || item.registro.userId == contaFilter
            val matchesPeriodo = com.example.data.model.pertenceAoPeriodo(
                dataIso = item.registro.dataReferencia,
                anchorIso = anchorIso,
                modo = modo,
            )
            matchesConta && matchesPeriodo
        }
        .sortedWith(
            compareBy<com.example.data.model.RegistroDiarioResumo> { it.registro.dataReferencia }
                .thenBy { it.registro.turno }
                .thenBy { it.registro.setor.trim().lowercase() }
        )
}

fun formatConsolidatedScopeSubtitle(
    scope: ConsolidatedExportScope,
    anchorDateIso: String,
): String {
    return when (scope) {
        ConsolidatedExportScope.DIA -> "Dia ${formatReportIsoDateToBr(anchorDateIso)}"
        ConsolidatedExportScope.SEMANA -> {
            val w = com.example.data.model.calcularIsoWeek(anchorDateIso)
            val weekNum = w.weekNumber.toString().padStart(2, '0')
            "Semana $weekNum (${formatReportIsoDateToBr(w.startIso)} a ${formatReportIsoDateToBr(w.endIso)})"
        }
        ConsolidatedExportScope.MES -> {
            val parts = com.example.data.model.parseIsoDateParts(anchorDateIso)
            if (parts != null) {
                "${com.example.data.model.nomeMesCapitalizado(parts.second)} de ${parts.first}"
            } else {
                anchorDateIso
            }
        }
    }
}

fun buildExportFileName(registro: RegistroDiario, format: ExportFormat): String {
    val datePart = registro.dataReferencia.trim().ifBlank { "sem_data" }
        .replace(Regex("[^0-9A-Za-z_-]"), "-")
    val turnoPart = sanitizeFileSegment(registro.turno.ifBlank { "Turno" })
    val setorPart = sanitizeFileSegment(registro.setor.ifBlank { "Setor" }).take(28)
    return "Relatorio_${datePart}_${turnoPart}_${setorPart}.${format.extension}"
}

fun buildConsolidatedExportFileName(
    scope: ConsolidatedExportScope,
    anchorDateIso: String,
): String {
    val safeDate = anchorDateIso.trim().ifBlank { "sem_data" }
        .replace(Regex("[^0-9A-Za-z_-]"), "-")
    return when (scope) {
        ConsolidatedExportScope.DIA -> "Consolidado_Dia_$safeDate.xlsx"
        ConsolidatedExportScope.SEMANA -> {
            val w = com.example.data.model.calcularIsoWeek(anchorDateIso)
            "Consolidado_${w.key}.xlsx"
        }
        ConsolidatedExportScope.MES -> {
            val parts = com.example.data.model.parseIsoDateParts(anchorDateIso)
            val ym = if (parts != null) {
                "%04d-%02d".format(Locale.US, parts.first, parts.second)
            } else {
                safeDate
            }
            "Consolidado_Mes_$ym.xlsx"
        }
    }
}

private fun sanitizeFileSegment(input: String): String {
    val decomposed = Normalizer.normalize(input.trim(), Normalizer.Form.NFKD)
    val ascii = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    return ascii
        .replace(Regex("[^A-Za-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "Item" }
}

internal fun formatReportIsoDateToBr(isoDate: String): String {
    val parts = isoDate.trim().split("-")
    return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else isoDate
}

internal fun formatReportCount(value: Long): String {
    return NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(value)
}

internal fun formatReportTimestamp(timestamp: Timestamp?): String {
    if (timestamp == null) return "-"
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")).apply {
        timeZone = TimeZone.getDefault()
    }
    return sdf.format(timestamp.toDate())
}

internal fun formatReportGeneratedAtNow(): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")).apply {
        timeZone = TimeZone.getDefault()
    }
    return sdf.format(Date())
}

internal fun escapeXml(raw: String): String {
    if (raw.isEmpty()) return ""
    val sb = StringBuilder(raw.length + 16)
    for (ch in raw) {
        when {
            ch == '&' -> sb.append("&amp;")
            ch == '<' -> sb.append("&lt;")
            ch == '>' -> sb.append("&gt;")
            ch == '"' -> sb.append("&quot;")
            ch == '\'' -> sb.append("&apos;")
            ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20 -> sb.append(ch)
        }
    }
    return sb.toString()
}

data class EstoqueMovimentacaoResumoUsuario(
    val userId: String,
    val usuarioNome: String,
    val usuarioEmail: String,
    val entradasQtd: Long,
    val entradasPaletes: Long,
    val saidasProducaoQtd: Long,
    val saidasProducaoPaletes: Long,
    val saidasCdQtd: Long,
    val saidasCdPaletes: Long,
    val retornosQtd: Long,
    val retornosPaletes: Long,
    val transferenciasCount: Int,
    val ajustesCount: Int,
    val exclusoesCount: Int,
) {
    val usuarioDisplay: String
        get() = usuarioNome.trim().ifBlank { usuarioEmail.trim() }.ifBlank { "Usuário" }
    val totalSaidasQtd: Long get() = saidasProducaoQtd + saidasCdQtd
    val totalSaidasPaletes: Long get() = saidasProducaoPaletes + saidasCdPaletes
}

data class EstoqueSkuConsolidadoRow(
    val skuKey: String,
    val skuDisplay: String,
    val descricao: String,
    val ruasResumo: String,
    val quantidadeAtual: Long,
    val paletesAtuais: Long,
    val entradasPeriodoQtd: Long,
    val saidasProducaoPeriodoQtd: Long,
    val saidasCdPeriodoQtd: Long,
    val retornosPeriodoQtd: Long,
)

data class EstoqueCaixasReportMetrics(
    val ruasResumo: List<com.example.data.model.RuaEstoqueResumo>,
    val movimentacoesFiltradas: List<com.example.data.model.MovimentacaoCaixa>,
    val resumoPorUsuario: List<EstoqueMovimentacaoResumoUsuario>,
    val resumoPorSku: List<EstoqueSkuConsolidadoRow>,
    val totalEstoqueAtualQtd: Long,
    val totalEstoqueAtualPaletes: Long,
    val totalEntradasQtd: Long,
    val totalEntradasPaletes: Long,
    val totalSaidasProducaoQtd: Long,
    val totalSaidasProducaoPaletes: Long,
    val totalSaidasCdQtd: Long,
    val totalSaidasCdPaletes: Long,
    val totalRetornosQtd: Long,
    val totalRetornosPaletes: Long,
    val totalTransferencias: Int,
)

internal fun timestampToIsoDate(timestamp: Timestamp?): String {
    if (timestamp == null) return ""
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getDefault()
    }
    return sdf.format(timestamp.toDate())
}

internal fun formatReportDateOnly(timestamp: Timestamp?): String {
    if (timestamp == null) return "-"
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).apply {
        timeZone = TimeZone.getDefault()
    }
    return sdf.format(timestamp.toDate())
}

internal fun formatReportTimeOnly(timestamp: Timestamp?): String {
    if (timestamp == null) return "-"
    val sdf = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).apply {
        timeZone = TimeZone.getDefault()
    }
    return sdf.format(timestamp.toDate())
}

internal fun formatReportWeekdayPtBr(timestamp: Timestamp?): String {
    if (timestamp == null) return "-"
    val sdf = SimpleDateFormat("EEEE", Locale.forLanguageTag("pt-BR")).apply {
        timeZone = TimeZone.getDefault()
    }
    val raw = sdf.format(timestamp.toDate())
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("pt-BR")) else it.toString() }
}

fun filtrarMovimentacoesCaixas(
    movimentacoes: List<com.example.data.model.MovimentacaoCaixa>,
    scope: ConsolidatedExportScope,
    anchorIso: String,
    targetContaUserId: String? = null,
): List<com.example.data.model.MovimentacaoCaixa> {
    val contaFilter = targetContaUserId?.trim()?.takeIf { it.isNotBlank() }
    val modo = scope.toPeriodoVisualizacao()
    return movimentacoes
        .filter { mov ->
            val matchesConta = contaFilter == null || mov.userId == contaFilter
            val refIso = mov.dataReferencia.trim().takeIf { com.example.data.model.isValidIsoDate(it) }
                ?: timestampToIsoDate(mov.criadoEm)
            val matchesPeriodo = refIso.isNotBlank() && com.example.data.model.pertenceAoPeriodo(
                dataIso = refIso,
                anchorIso = anchorIso,
                modo = modo,
            )
            matchesConta && matchesPeriodo
        }
        .sortedByDescending { it.criadoEm?.seconds ?: 0L }
}

fun buildEstoqueCaixasReportMetrics(
    ruasResumo: List<com.example.data.model.RuaEstoqueResumo>,
    movimentacoesFiltradas: List<com.example.data.model.MovimentacaoCaixa>,
): EstoqueCaixasReportMetrics {
    val totalAtualQtd = ruasResumo.sumOf { it.totalQuantidade }
    val totalAtualPaletes = ruasResumo.sumOf { it.totalPaletes }

    val entradas = movimentacoesFiltradas.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.ENTRADA }
    val saidasProd = movimentacoesFiltradas.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.SAIDA_PRODUCAO }
    val saidasCd = movimentacoesFiltradas.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.SAIDA_CD }
    val retornos = movimentacoesFiltradas.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.RETORNO }
    val transferencias = movimentacoesFiltradas.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.TRANSFERENCIA }

    val resumoPorUsuario = movimentacoesFiltradas
        .groupBy { mov ->
            val uid = mov.userId.trim()
            val email = mov.usuarioEmail.trim().lowercase()
            if (uid.isNotBlank()) uid else email.ifBlank { "desconhecido" }
        }
        .map { (key, items) ->
            val nome = items.firstOrNull { it.usuarioNome.isNotBlank() }?.usuarioNome.orEmpty()
            val email = items.firstOrNull { it.usuarioEmail.isNotBlank() }?.usuarioEmail.orEmpty()
            val uEntradas = items.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.ENTRADA }
            val uSaidasProd = items.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.SAIDA_PRODUCAO }
            val uSaidasCd = items.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.SAIDA_CD }
            val uRetornos = items.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.RETORNO }
            EstoqueMovimentacaoResumoUsuario(
                userId = key,
                usuarioNome = nome,
                usuarioEmail = email,
                entradasQtd = uEntradas.sumOf { it.quantidade },
                entradasPaletes = uEntradas.sumOf { it.numeroPaletes },
                saidasProducaoQtd = uSaidasProd.sumOf { it.quantidade },
                saidasProducaoPaletes = uSaidasProd.sumOf { it.numeroPaletes },
                saidasCdQtd = uSaidasCd.sumOf { it.quantidade },
                saidasCdPaletes = uSaidasCd.sumOf { it.numeroPaletes },
                retornosQtd = uRetornos.sumOf { it.quantidade },
                retornosPaletes = uRetornos.sumOf { it.numeroPaletes },
                transferenciasCount = items.count { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.TRANSFERENCIA },
                ajustesCount = items.count { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.AJUSTE },
                exclusoesCount = items.count { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.EXCLUSAO },
            )
        }
        .sortedBy { it.usuarioDisplay.lowercase() }

    val estoquePorSkuEntries = ruasResumo.flatMap { r ->
        r.caixas.map { c -> r.rua.nome to c }
    }
    val allSkuKeys = (
        estoquePorSkuEntries.map { it.second.sku.trim().uppercase() } +
            movimentacoesFiltradas.map { it.sku.trim().uppercase() }
        ).filter { it.isNotBlank() }.distinct().sorted()

    val resumoPorSku = allSkuKeys.map { skuKey ->
        val caixasSku = estoquePorSkuEntries.filter { it.second.sku.trim().uppercase() == skuKey }
        val movsSku = movimentacoesFiltradas.filter { it.sku.trim().uppercase() == skuKey }
        val skuDisplay = caixasSku.firstOrNull()?.second?.sku?.trim().orEmpty()
            .ifBlank { movsSku.firstOrNull()?.sku?.trim().orEmpty() }
            .ifBlank { skuKey }
        val descricao = (caixasSku.map { it.second.descricao.trim() } + movsSku.map { it.descricao.trim() })
            .firstOrNull { it.isNotBlank() }.orEmpty().ifBlank { "-" }
        val ruasNomes = caixasSku.map { it.first.trim() }.filter { it.isNotBlank() }.distinct().sorted()
        EstoqueSkuConsolidadoRow(
            skuKey = skuKey,
            skuDisplay = skuDisplay,
            descricao = descricao,
            ruasResumo = if (ruasNomes.isEmpty()) "-" else ruasNomes.joinToString(", "),
            quantidadeAtual = caixasSku.sumOf { it.second.quantidade },
            paletesAtuais = caixasSku.sumOf { it.second.numeroPaletes.coerceAtLeast(1L) },
            entradasPeriodoQtd = movsSku.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.ENTRADA }.sumOf { it.quantidade },
            saidasProducaoPeriodoQtd = movsSku.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.SAIDA_PRODUCAO }.sumOf { it.quantidade },
            saidasCdPeriodoQtd = movsSku.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.SAIDA_CD }.sumOf { it.quantidade },
            retornosPeriodoQtd = movsSku.filter { it.tipoEnum == com.example.data.model.TipoMovimentacaoCaixa.RETORNO }.sumOf { it.quantidade },
        )
    }

    return EstoqueCaixasReportMetrics(
        ruasResumo = ruasResumo.sortedBy { it.rua.nome.lowercase() },
        movimentacoesFiltradas = movimentacoesFiltradas,
        resumoPorUsuario = resumoPorUsuario,
        resumoPorSku = resumoPorSku,
        totalEstoqueAtualQtd = totalAtualQtd,
        totalEstoqueAtualPaletes = totalAtualPaletes,
        totalEntradasQtd = entradas.sumOf { it.quantidade },
        totalEntradasPaletes = entradas.sumOf { it.numeroPaletes },
        totalSaidasProducaoQtd = saidasProd.sumOf { it.quantidade },
        totalSaidasProducaoPaletes = saidasProd.sumOf { it.numeroPaletes },
        totalSaidasCdQtd = saidasCd.sumOf { it.quantidade },
        totalSaidasCdPaletes = saidasCd.sumOf { it.numeroPaletes },
        totalRetornosQtd = retornos.sumOf { it.quantidade },
        totalRetornosPaletes = retornos.sumOf { it.numeroPaletes },
        totalTransferencias = transferencias.size,
    )
}

fun buildEstoqueCaixasExportFileName(
    scope: ConsolidatedExportScope,
    anchorDateIso: String,
): String {
    val safeDate = anchorDateIso.trim().ifBlank { "sem_data" }
        .replace(Regex("[^0-9A-Za-z_-]"), "-")
    return when (scope) {
        ConsolidatedExportScope.DIA -> "Estoque_Caixas_Dia_$safeDate.xlsx"
        ConsolidatedExportScope.SEMANA -> {
            val w = com.example.data.model.calcularIsoWeek(anchorDateIso)
            "Estoque_Caixas_${w.key}.xlsx"
        }
        ConsolidatedExportScope.MES -> {
            val parts = com.example.data.model.parseIsoDateParts(anchorDateIso)
            val ym = if (parts != null) {
                "%04d-%02d".format(Locale.US, parts.first, parts.second)
            } else {
                safeDate
            }
            "Estoque_Caixas_Mes_$ym.xlsx"
        }
    }
}
