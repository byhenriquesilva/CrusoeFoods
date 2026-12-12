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
    WORD(
        label = "Documento Word (.docx)",
        description = "Relatório completo com totais por SKU e lote e tabelas detalhadas.",
        extension = "docx",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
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
