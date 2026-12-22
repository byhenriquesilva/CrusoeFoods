package com.example.data.export

import com.example.data.model.ModuloWms
import com.example.data.model.Movimentacao
import com.example.data.model.MovimentacaoCaixa
import com.example.data.model.MovimentacaoWms
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.RegistroDiario
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.SkuAgrupado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TipoMovimentacaoCaixa
import com.example.data.model.VagaPortaPalete
import com.example.data.model.formatPercentPtBr
import com.example.data.model.formatQuantidadeWms
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelReportWriter {

    private const val STYLE_BANNER = 1
    private const val STYLE_META = 2
    private const val STYLE_KPI_HEADER = 3
    private const val STYLE_KPI_NUM_NEUTRAL = 4
    private const val STYLE_KPI_NUM_SAIDA = 5
    private const val STYLE_KPI_NUM_RETORNO = 6
    private const val STYLE_TBL_HEADER = 7
    private const val STYLE_ROW_TEXT_EVEN = 8
    private const val STYLE_ROW_TEXT_ODD = 9
    private const val STYLE_ROW_CENTER_EVEN = 10
    private const val STYLE_ROW_CENTER_ODD = 11
    private const val STYLE_ROW_NUM_EVEN = 12
    private const val STYLE_ROW_NUM_ODD = 13
    private const val STYLE_BADGE_SAIDA = 14
    private const val STYLE_BADGE_RETORNO = 15
    private const val STYLE_TOTAL_LABEL = 16
    private const val STYLE_TOTAL_NUM = 17
    private const val STYLE_EMPTY_MSG = 18
    private const val STYLE_SUBTOTAL_LABEL = 19
    private const val STYLE_SUBTOTAL_NUM = 20
    private const val STYLE_TOTAL_SAIDA_LABEL = 21
    private const val STYLE_TOTAL_SAIDA_NUM = 22
    private const val STYLE_TOTAL_RETORNO_LABEL = 23
    private const val STYLE_TOTAL_RETORNO_NUM = 24

    fun generate(registro: RegistroDiario, movimentacoes: List<Movimentacao>): ByteArray {
        val metrics = buildReportSummaryMetrics(movimentacoes)
        val dataBr = formatReportIsoDateToBr(registro.dataReferencia)
        val sheetNames = listOf(
            "Relatório Geral",
            "Resumo por SKU e Lote",
            "Totais por Produto",
        )
        val out = ByteArrayOutputStream(40 * 1024)
        ZipOutputStream(out).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml(sheetNames.size))
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml(sheetNames))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(sheetNames.size))
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildDetailedSheetXml(registro, metrics))
            writeZipEntry(
                zip,
                "xl/worksheets/sheet2.xml",
                buildSummaryBySkuAndLoteSheetXml(
                    bannerTitle = "RESUMO POR PRODUTO (SKU) E LOTE — $dataBr (${registro.turno})",
                    metaText = "Setor: ${registro.setor}   |   Responsável: ${registro.autorDisplay}   |   SKUs: ${metrics.skusDistintos}   |   Lotes: ${metrics.lotesDistintos}",
                    emptyMessage = "Nenhum SKU ou lote registrado neste dia.",
                    metrics = metrics,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet3.xml",
                buildProductTotalsSheetXml(
                    bannerTitle = "TOTAIS POR PRODUTO (SKU) — $dataBr (${registro.turno})",
                    metaText = "Setor: ${registro.setor}   |   Responsável: ${registro.autorDisplay}",
                    emptyMessage = "Nenhum produto registrado neste dia.",
                    metrics = metrics,
                ),
            )
        }
        return out.toByteArray()
    }

    fun generateConsolidated(
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        entries: List<ConsolidatedRegistroEntry>,
        contaEscopoLabel: String? = null,
    ): ByteArray {
        val consolidated = buildConsolidatedReportMetrics(entries)
        val scopeSubtitle = formatConsolidatedScopeSubtitle(scope, anchorDateIso)
        val scopeConta = contaEscopoLabel?.takeIf { it.isNotBlank() } ?: "Todas as contas"
        val sheetNames = listOf(
            "Relatório Geral",
            "Resumo por Setor e Turno",
            "Resumo por SKU e Lote",
            "Totais por Produto",
        )
        val out = ByteArrayOutputStream(64 * 1024)
        ZipOutputStream(out).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml(sheetNames.size))
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml(sheetNames))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(sheetNames.size))
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(
                zip,
                "xl/worksheets/sheet1.xml",
                buildConsolidatedDetailedSheetXml(
                    scope = scope,
                    scopeSubtitle = scopeSubtitle,
                    contaEscopo = scopeConta,
                    consolidated = consolidated,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet2.xml",
                buildSectorAndShiftSummarySheetXml(
                    scope = scope,
                    scopeSubtitle = scopeSubtitle,
                    contaEscopo = scopeConta,
                    consolidated = consolidated,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet3.xml",
                buildSummaryBySkuAndLoteSheetXml(
                    bannerTitle = "RESUMO POR PRODUTO (SKU) E LOTE — $scopeSubtitle",
                    metaText = "Registros: ${consolidated.entriesOrdered.size}   |   Setores: ${consolidated.setoresDistintos}   |   Turnos: ${consolidated.turnosDistintos}   |   SKUs: ${consolidated.summary.skusDistintos}   |   Lotes: ${consolidated.summary.lotesDistintos}",
                    emptyMessage = "Nenhum SKU ou lote registrado neste período.",
                    metrics = consolidated.summary,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet4.xml",
                buildProductTotalsSheetXml(
                    bannerTitle = "TOTAIS POR PRODUTO (SKU) — $scopeSubtitle",
                    metaText = "Registros: ${consolidated.entriesOrdered.size}   |   Setores: ${consolidated.setoresDistintos}   |   Escopo: $scopeConta",
                    emptyMessage = "Nenhum produto registrado neste período.",
                    metrics = consolidated.summary,
                ),
            )
        }
        return out.toByteArray()
    }

    fun generateEstoqueCaixas(
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        ruasResumo: List<RuaEstoqueResumo>,
        movimentacoes: List<MovimentacaoCaixa>,
        contaEscopoLabel: String? = null,
    ): ByteArray {
        val metrics = buildEstoqueCaixasReportMetrics(
            ruasResumo = ruasResumo,
            movimentacoesFiltradas = movimentacoes,
        )
        val scopeSubtitle = formatConsolidatedScopeSubtitle(scope, anchorDateIso)
        val scopeConta = contaEscopoLabel?.takeIf { it.isNotBlank() } ?: "Todas as contas"
        val sheetNames = listOf(
            "Estoque Atual",
            "Movimentações",
            "Resumo por Conta",
            "Resumo por SKU",
        )
        val out = ByteArrayOutputStream(64 * 1024)
        ZipOutputStream(out).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml(sheetNames.size))
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml(sheetNames))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(sheetNames.size))
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(
                zip,
                "xl/worksheets/sheet1.xml",
                buildEstoqueAtualSheetXml(
                    scopeSubtitle = scopeSubtitle,
                    contaEscopo = scopeConta,
                    metrics = metrics,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet2.xml",
                buildEstoqueMovimentacoesSheetXml(
                    scopeSubtitle = scopeSubtitle,
                    contaEscopo = scopeConta,
                    metrics = metrics,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet3.xml",
                buildEstoqueResumoPorContaSheetXml(
                    scopeSubtitle = scopeSubtitle,
                    contaEscopo = scopeConta,
                    metrics = metrics,
                ),
            )
            writeZipEntry(
                zip,
                "xl/worksheets/sheet4.xml",
                buildEstoqueResumoPorSkuSheetXml(
                    scopeSubtitle = scopeSubtitle,
                    contaEscopo = scopeConta,
                    metrics = metrics,
                ),
            )
        }
        return out.toByteArray()
    }

    private fun buildEstoqueAtualSheetXml(
        scopeSubtitle: String,
        contaEscopo: String,
        metrics: EstoqueCaixasReportMetrics,
    ): String {
        val widths = listOf(18, 16, 36, 16, 14, 12, 24, 14, 10, 24)
        val colCount = widths.size
        val lastCol = cellRef(1, colCount - 1).replace(Regex("[0-9]+"), "")
        val merges = mutableListOf("A1:${lastCol}1", "A2:${lastCol}2", "A4:${lastCol}4")
        val sb = StringBuilder(16 * 1024)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        widths.forEachIndexed { idx, w -> sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""") }
        sb.append("</cols><sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "ESTOQUE ATUAL DE CAIXAS POR RUA — $scopeSubtitle", STYLE_BANNER)
        sb.append("</row>")

        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(
            sb,
            2,
            colCount,
            "Escopo: $contaEscopo   |   Ruas: ${metrics.ruasResumo.size}   |   Caixas em estoque: ${formatReportCount(metrics.totalEstoqueAtualQtd)}   |   Paletes: ${formatReportCount(metrics.totalEstoqueAtualPaletes)}   |   Gerado em: ${formatReportGeneratedAtNow()}",
            STYLE_META,
        )
        sb.append("</row>")
        sb.append("""<row r="3" ht="8" customHeight="1"/>""")
        sb.append("""<row r="4" ht="18" customHeight="1">""")
        appendMergedRowString(sb, 4, colCount, "Cada linha representa 1 palete/entrada armazenado atualmente no estoque de caixas.", STYLE_EMPTY_MSG)
        sb.append("</row>")

        val headers = listOf("Rua", "SKU", "Descrição", "Lote", "Qtd. Caixas", "Paletes", "Adicionado por", "Data Entrada", "Hora", "Observação")
        val headerRow = 5
        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { c, title -> appendStringCell(sb, headerRow, c, title, STYLE_TBL_HEADER) }
        sb.append("</row>")

        val entries = metrics.ruasResumo.flatMap { r -> r.caixas.map { c -> r.rua.nome to c } }
        val firstDataRow = headerRow + 1
        if (entries.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, colCount, "Nenhuma caixa armazenada no estoque atualmente.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:${lastCol}$firstDataRow")
        } else {
            entries.forEachIndexed { idx, (ruaNome, caixa) ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val tStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val cStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val nStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN
                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, ruaNome, cStyle)
                appendStringCell(sb, r, 1, caixa.sku, cStyle)
                appendStringCell(sb, r, 2, caixa.descricao, tStyle)
                appendStringCell(sb, r, 3, caixa.lote.ifBlank { "-" }, cStyle)
                appendNumberCell(sb, r, 4, caixa.quantidade, nStyle)
                appendNumberCell(sb, r, 5, caixa.numeroPaletes.coerceAtLeast(1L), nStyle)
                appendStringCell(sb, r, 6, caixa.autorDisplay.ifBlank { "-" }, tStyle)
                appendStringCell(sb, r, 7, formatReportDateOnly(caixa.lancadoEm), cStyle)
                appendStringCell(sb, r, 8, formatReportTimeOnly(caixa.lancadoEm), cStyle)
                appendStringCell(sb, r, 9, caixa.observacao.ifBlank { "-" }, tStyle)
                sb.append("</row>")
            }
            val lastDataRow = firstDataRow + entries.size - 1
            val totalRow = lastDataRow + 1
            sb.append("""<row r="$totalRow" ht="25" customHeight="1">""")
            appendStringCell(sb, totalRow, 0, "TOTAL EM ESTOQUE (${entries.size} entrada(s))", STYLE_TOTAL_LABEL)
            for (c in 1..3) appendStringCell(sb, totalRow, c, "", STYLE_TOTAL_LABEL)
            appendFormulaNumberCell(sb, totalRow, 4, "SUM(E$firstDataRow:E$lastDataRow)", metrics.totalEstoqueAtualQtd, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 5, "SUM(F$firstDataRow:F$lastDataRow)", metrics.totalEstoqueAtualPaletes, STYLE_TOTAL_NUM)
            for (c in 6 until colCount) appendStringCell(sb, totalRow, c, "", STYLE_TOTAL_LABEL)
            sb.append("</row>")
            merges.add("A$totalRow:D$totalRow")
            merges.add("G$totalRow:${lastCol}$totalRow")
        }
        sb.append("</sheetData>")
        if (entries.isNotEmpty()) {
            val lastDataRow = firstDataRow + entries.size - 1
            sb.append("""<autoFilter ref="A$headerRow:${lastCol}$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }

    private fun buildEstoqueMovimentacoesSheetXml(
        scopeSubtitle: String,
        contaEscopo: String,
        metrics: EstoqueCaixasReportMetrics,
    ): String {
        val widths = listOf(12, 16, 8, 22, 14, 34, 14, 13, 10, 18, 18, 22, 22, 26, 30)
        val colCount = widths.size
        val lastCol = cellRef(1, colCount - 1).replace(Regex("[0-9]+"), "")
        val merges = mutableListOf("A1:${lastCol}1", "A2:${lastCol}2", "A4:${lastCol}4")
        val sb = StringBuilder(24 * 1024)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        widths.forEachIndexed { idx, w -> sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""") }
        sb.append("</cols><sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "MOVIMENTAÇÕES DO ESTOQUE DE CAIXAS — $scopeSubtitle", STYLE_BANNER)
        sb.append("</row>")
        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(
            sb,
            2,
            colCount,
            "Escopo: $contaEscopo   |   Entradas: ${formatReportCount(metrics.totalEntradasQtd)}   |   Saídas Produção: ${formatReportCount(metrics.totalSaidasProducaoQtd)}   |   Saídas CD: ${formatReportCount(metrics.totalSaidasCdQtd)}   |   Retornos: ${formatReportCount(metrics.totalRetornosQtd)}   |   Transferências: ${metrics.totalTransferencias}",
            STYLE_META,
        )
        sb.append("</row>")
        sb.append("""<row r="3" ht="8" customHeight="1"/>""")
        sb.append("""<row r="4" ht="18" customHeight="1">""")
        appendMergedRowString(sb, 4, colCount, "Histórico completo de entradas, saídas (Produção / CD), retornos da produção, transferências entre ruas e ajustes.", STYLE_EMPTY_MSG)
        sb.append("</row>")

        val headers = listOf(
            "Data", "Dia da Semana", "Hora", "Tipo de Movimento", "SKU", "Descrição",
            "Lote", "Qtd. Caixas", "Paletes", "Origem", "Destino / Rua", "Setor / Turno",
            "Usuário", "E-mail", "Observação",
        )
        val headerRow = 5
        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { c, title -> appendStringCell(sb, headerRow, c, title, STYLE_TBL_HEADER) }
        sb.append("</row>")

        val movs = metrics.movimentacoesFiltradas
        val firstDataRow = headerRow + 1
        if (movs.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, colCount, "Nenhuma movimentação registrada neste período.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:${lastCol}$firstDataRow")
        } else {
            movs.forEachIndexed { idx, mov ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val tStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val cStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val nStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN
                val badgeStyle = when (mov.tipoEnum) {
                    TipoMovimentacaoCaixa.SAIDA_PRODUCAO, TipoMovimentacaoCaixa.SAIDA_CD, TipoMovimentacaoCaixa.EXCLUSAO -> STYLE_BADGE_SAIDA
                    TipoMovimentacaoCaixa.ENTRADA, TipoMovimentacaoCaixa.RETORNO -> STYLE_BADGE_RETORNO
                    else -> cStyle
                }
                val origemLabel = when (mov.tipoEnum) {
                    TipoMovimentacaoCaixa.ENTRADA -> "Fornecedor / Manual"
                    TipoMovimentacaoCaixa.RETORNO -> "Produção"
                    else -> mov.ruaOrigemNome.ifBlank { "-" }
                }
                val destinoLabel = when (mov.tipoEnum) {
                    TipoMovimentacaoCaixa.SAIDA_PRODUCAO -> "Produção"
                    TipoMovimentacaoCaixa.SAIDA_CD -> "CD"
                    TipoMovimentacaoCaixa.EXCLUSAO -> "Removido"
                    else -> mov.ruaDestinoNome.ifBlank { "-" }
                }
                val setorTurno = listOf(mov.setor.trim(), mov.turno.trim()).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "-" }
                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, formatReportDateOnly(mov.criadoEm), cStyle)
                appendStringCell(sb, r, 1, formatReportWeekdayPtBr(mov.criadoEm), cStyle)
                appendStringCell(sb, r, 2, formatReportTimeOnly(mov.criadoEm), cStyle)
                appendStringCell(sb, r, 3, mov.tipoEnum.label, badgeStyle)
                appendStringCell(sb, r, 4, mov.sku, cStyle)
                appendStringCell(sb, r, 5, mov.descricao, tStyle)
                appendStringCell(sb, r, 6, mov.lote.ifBlank { "-" }, cStyle)
                appendNumberCell(sb, r, 7, mov.quantidade, nStyle)
                appendNumberCell(sb, r, 8, mov.numeroPaletes, nStyle)
                appendStringCell(sb, r, 9, origemLabel, tStyle)
                appendStringCell(sb, r, 10, destinoLabel, tStyle)
                appendStringCell(sb, r, 11, setorTurno, cStyle)
                appendStringCell(sb, r, 12, mov.autorDisplay, tStyle)
                appendStringCell(sb, r, 13, mov.usuarioEmail.ifBlank { "-" }, tStyle)
                appendStringCell(sb, r, 14, mov.observacao.ifBlank { "-" }, tStyle)
                sb.append("</row>")
            }
            val lastDataRow = firstDataRow + movs.size - 1
            val totalRow = lastDataRow + 1
            sb.append("""<row r="$totalRow" ht="25" customHeight="1">""")
            appendStringCell(sb, totalRow, 0, "TOTAL MOVIMENTAÇÕES (${movs.size} registro(s))", STYLE_TOTAL_LABEL)
            for (c in 1..6) appendStringCell(sb, totalRow, c, "", STYLE_TOTAL_LABEL)
            appendFormulaNumberCell(sb, totalRow, 7, "SUM(H$firstDataRow:H$lastDataRow)", movs.sumOf { it.quantidade }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 8, "SUM(I$firstDataRow:I$lastDataRow)", movs.sumOf { it.numeroPaletes }, STYLE_TOTAL_NUM)
            for (c in 9 until colCount) appendStringCell(sb, totalRow, c, "", STYLE_TOTAL_LABEL)
            sb.append("</row>")
            merges.add("A$totalRow:G$totalRow")
            merges.add("J$totalRow:${lastCol}$totalRow")
        }
        sb.append("</sheetData>")
        if (movs.isNotEmpty()) {
            val lastDataRow = firstDataRow + movs.size - 1
            sb.append("""<autoFilter ref="A$headerRow:${lastCol}$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }

    private fun buildEstoqueResumoPorContaSheetXml(
        scopeSubtitle: String,
        contaEscopo: String,
        metrics: EstoqueCaixasReportMetrics,
    ): String {
        val widths = listOf(24, 28, 14, 11, 16, 11, 14, 11, 14, 11, 13, 10, 10)
        val colCount = widths.size
        val lastCol = cellRef(1, colCount - 1).replace(Regex("[0-9]+"), "")
        val merges = mutableListOf("A1:${lastCol}1", "A2:${lastCol}2")
        val sb = StringBuilder(12 * 1024)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        widths.forEachIndexed { idx, w -> sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""") }
        sb.append("</cols><sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "RESUMO DE MOVIMENTAÇÕES POR CONTA — $scopeSubtitle", STYLE_BANNER)
        sb.append("</row>")
        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(sb, 2, colCount, "Escopo: $contaEscopo   |   Contas com movimento: ${metrics.resumoPorUsuario.size}   |   Gerado em: ${formatReportGeneratedAtNow()}", STYLE_META)
        sb.append("</row>")
        sb.append("""<row r="3" ht="8" customHeight="1"/>""")

        val headers = listOf(
            "Usuário", "E-mail", "Entradas (Qtd)", "Entr. (Pal.)",
            "Saída Prod. (Qtd)", "Prod. (Pal.)", "Saída CD (Qtd)", "CD (Pal.)",
            "Retornos (Qtd)", "Ret. (Pal.)", "Transferências", "Ajustes", "Exclusões",
        )
        val headerRow = 4
        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { c, title -> appendStringCell(sb, headerRow, c, title, STYLE_TBL_HEADER) }
        sb.append("</row>")

        val users = metrics.resumoPorUsuario
        val firstDataRow = headerRow + 1
        if (users.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, colCount, "Nenhuma movimentação por conta neste período.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:${lastCol}$firstDataRow")
        } else {
            users.forEachIndexed { idx, u ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val tStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val nStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN
                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, u.usuarioDisplay, tStyle)
                appendStringCell(sb, r, 1, u.usuarioEmail.ifBlank { "-" }, tStyle)
                appendNumberCell(sb, r, 2, u.entradasQtd, nStyle)
                appendNumberCell(sb, r, 3, u.entradasPaletes, nStyle)
                appendNumberCell(sb, r, 4, u.saidasProducaoQtd, nStyle)
                appendNumberCell(sb, r, 5, u.saidasProducaoPaletes, nStyle)
                appendNumberCell(sb, r, 6, u.saidasCdQtd, nStyle)
                appendNumberCell(sb, r, 7, u.saidasCdPaletes, nStyle)
                appendNumberCell(sb, r, 8, u.retornosQtd, nStyle)
                appendNumberCell(sb, r, 9, u.retornosPaletes, nStyle)
                appendNumberCell(sb, r, 10, u.transferenciasCount.toLong(), nStyle)
                appendNumberCell(sb, r, 11, u.ajustesCount.toLong(), nStyle)
                appendNumberCell(sb, r, 12, u.exclusoesCount.toLong(), nStyle)
                sb.append("</row>")
            }
            val lastDataRow = firstDataRow + users.size - 1
            val totalRow = lastDataRow + 1
            sb.append("""<row r="$totalRow" ht="25" customHeight="1">""")
            appendStringCell(sb, totalRow, 0, "TOTAL GERAL (${users.size} conta(s))", STYLE_TOTAL_LABEL)
            appendStringCell(sb, totalRow, 1, "", STYLE_TOTAL_LABEL)
            appendFormulaNumberCell(sb, totalRow, 2, "SUM(C$firstDataRow:C$lastDataRow)", users.sumOf { it.entradasQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 3, "SUM(D$firstDataRow:D$lastDataRow)", users.sumOf { it.entradasPaletes }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 4, "SUM(E$firstDataRow:E$lastDataRow)", users.sumOf { it.saidasProducaoQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 5, "SUM(F$firstDataRow:F$lastDataRow)", users.sumOf { it.saidasProducaoPaletes }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 6, "SUM(G$firstDataRow:G$lastDataRow)", users.sumOf { it.saidasCdQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 7, "SUM(H$firstDataRow:H$lastDataRow)", users.sumOf { it.saidasCdPaletes }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 8, "SUM(I$firstDataRow:I$lastDataRow)", users.sumOf { it.retornosQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 9, "SUM(J$firstDataRow:J$lastDataRow)", users.sumOf { it.retornosPaletes }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 10, "SUM(K$firstDataRow:K$lastDataRow)", users.sumOf { it.transferenciasCount.toLong() }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 11, "SUM(L$firstDataRow:L$lastDataRow)", users.sumOf { it.ajustesCount.toLong() }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 12, "SUM(M$firstDataRow:M$lastDataRow)", users.sumOf { it.exclusoesCount.toLong() }, STYLE_TOTAL_NUM)
            sb.append("</row>")
            merges.add("A$totalRow:B$totalRow")
        }
        sb.append("</sheetData>")
        if (users.isNotEmpty()) {
            val lastDataRow = firstDataRow + users.size - 1
            sb.append("""<autoFilter ref="A$headerRow:${lastCol}$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }

    private fun buildEstoqueResumoPorSkuSheetXml(
        scopeSubtitle: String,
        contaEscopo: String,
        metrics: EstoqueCaixasReportMetrics,
    ): String {
        val widths = listOf(16, 36, 26, 14, 11, 14, 16, 14, 14)
        val colCount = widths.size
        val lastCol = cellRef(1, colCount - 1).replace(Regex("[0-9]+"), "")
        val merges = mutableListOf("A1:${lastCol}1", "A2:${lastCol}2")
        val sb = StringBuilder(12 * 1024)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        widths.forEachIndexed { idx, w -> sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""") }
        sb.append("</cols><sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "RESUMO POR SKU (ESTOQUE ATUAL E MOVIMENTAÇÕES) — $scopeSubtitle", STYLE_BANNER)
        sb.append("</row>")
        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(sb, 2, colCount, "Escopo: $contaEscopo   |   SKUs listados: ${metrics.resumoPorSku.size}   |   Gerado em: ${formatReportGeneratedAtNow()}", STYLE_META)
        sb.append("</row>")
        sb.append("""<row r="3" ht="8" customHeight="1"/>""")

        val headers = listOf(
            "SKU", "Descrição", "Ruas Atuais", "Estoque Atual", "Paletes",
            "Entradas Per.", "Saídas Prod.", "Saídas CD", "Retornos Per.",
        )
        val headerRow = 4
        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { c, title -> appendStringCell(sb, headerRow, c, title, STYLE_TBL_HEADER) }
        sb.append("</row>")

        val rows = metrics.resumoPorSku
        val firstDataRow = headerRow + 1
        if (rows.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, colCount, "Nenhum SKU encontrado no estoque ou nas movimentações do período.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:${lastCol}$firstDataRow")
        } else {
            rows.forEachIndexed { idx, item ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val tStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val cStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val nStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN
                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, item.skuDisplay, cStyle)
                appendStringCell(sb, r, 1, item.descricao, tStyle)
                appendStringCell(sb, r, 2, item.ruasResumo, tStyle)
                appendNumberCell(sb, r, 3, item.quantidadeAtual, nStyle)
                appendNumberCell(sb, r, 4, item.paletesAtuais, nStyle)
                appendNumberCell(sb, r, 5, item.entradasPeriodoQtd, nStyle)
                appendNumberCell(sb, r, 6, item.saidasProducaoPeriodoQtd, nStyle)
                appendNumberCell(sb, r, 7, item.saidasCdPeriodoQtd, nStyle)
                appendNumberCell(sb, r, 8, item.retornosPeriodoQtd, nStyle)
                sb.append("</row>")
            }
            val lastDataRow = firstDataRow + rows.size - 1
            val totalRow = lastDataRow + 1
            sb.append("""<row r="$totalRow" ht="25" customHeight="1">""")
            appendStringCell(sb, totalRow, 0, "TOTAL GERAL (${rows.size} SKU(s))", STYLE_TOTAL_LABEL)
            appendStringCell(sb, totalRow, 1, "", STYLE_TOTAL_LABEL)
            appendStringCell(sb, totalRow, 2, "", STYLE_TOTAL_LABEL)
            appendFormulaNumberCell(sb, totalRow, 3, "SUM(D$firstDataRow:D$lastDataRow)", rows.sumOf { it.quantidadeAtual }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 4, "SUM(E$firstDataRow:E$lastDataRow)", rows.sumOf { it.paletesAtuais }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 5, "SUM(F$firstDataRow:F$lastDataRow)", rows.sumOf { it.entradasPeriodoQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 6, "SUM(G$firstDataRow:G$lastDataRow)", rows.sumOf { it.saidasProducaoPeriodoQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 7, "SUM(H$firstDataRow:H$lastDataRow)", rows.sumOf { it.saidasCdPeriodoQtd }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 8, "SUM(I$firstDataRow:I$lastDataRow)", rows.sumOf { it.retornosPeriodoQtd }, STYLE_TOTAL_NUM)
            sb.append("</row>")
            merges.add("A$totalRow:C$totalRow")
        }
        sb.append("</sheetData>")
        if (rows.isNotEmpty()) {
            val lastDataRow = firstDataRow + rows.size - 1
            sb.append("""<autoFilter ref="A$headerRow:${lastCol}$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypesXml(sheetCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        appendLine("""  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>""")
        appendLine("""  <Default Extension="xml" ContentType="application/xml"/>""")
        appendLine("""  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..sheetCount) {
            appendLine("""  <Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        appendLine("""  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        append("""</Types>""")
    }

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(sheetNames: List<String>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        appendLine("""  <sheets>""")
        sheetNames.forEachIndexed { idx, name ->
            val sheetNum = idx + 1
            appendLine("""    <sheet name="${escapeXml(name)}" sheetId="$sheetNum" r:id="rId$sheetNum"/>""")
        }
        appendLine("""  </sheets>""")
        append("""</workbook>""")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            appendLine("""  <Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        appendLine("""  <Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""</Relationships>""")
    }

    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <numFmts count="1">
            <numFmt numFmtId="164" formatCode="#,##0"/>
          </numFmts>
          <fonts count="9">
            <font><sz val="11"/><color rgb="FF1E293B"/><name val="Calibri"/></font>
            <font><b/><sz val="14"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
            <font><b/><sz val="10"/><color rgb="FF0F4C5C"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FF1E293B"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FF9A3412"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FF065F46"/><name val="Calibri"/></font>
            <font><i/><sz val="11"/><color rgb="FF475569"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FF0F4C5C"/><name val="Calibri"/></font>
          </fonts>
          <fills count="12">
            <fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF006D77"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFEDF6F9"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF0F4C5C"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFFFFFF"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFE2E8F0"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFFEDD5"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFD1FAE5"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFF1F5F9"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFDCEEF2"/></patternFill></fill>
          </fills>
          <borders count="4">
            <border><left/><right/><top/><bottom/><diagonal/></border>
            <border>
              <left style="thin"><color rgb="FFCBD5E1"/></left>
              <right style="thin"><color rgb="FFCBD5E1"/></right>
              <top style="thin"><color rgb="FFCBD5E1"/></top>
              <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
              <diagonal/>
            </border>
            <border>
              <left style="thin"><color rgb="FFCBD5E1"/></left>
              <right style="thin"><color rgb="FFCBD5E1"/></right>
              <top style="medium"><color rgb="FF0F4C5C"/></top>
              <bottom style="double"><color rgb="FF0F4C5C"/></bottom>
              <diagonal/>
            </border>
            <border>
              <left style="thin"><color rgb="FFCBD5E1"/></left>
              <right style="thin"><color rgb="FFCBD5E1"/></right>
              <top style="thin"><color rgb="FF0F4C5C"/></top>
              <bottom style="thin"><color rgb="FF0F4C5C"/></bottom>
              <diagonal/>
            </border>
          </borders>
          <cellStyleXfs count="1">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
          </cellStyleXfs>
          <cellXfs count="25">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
            <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
            <xf numFmtId="0" fontId="2" fillId="10" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
            <xf numFmtId="164" fontId="4" fillId="7" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="164" fontId="5" fillId="8" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="164" fontId="6" fillId="9" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
            <xf numFmtId="0" fontId="0" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
            <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
            <xf numFmtId="0" fontId="0" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="164" fontId="4" fillId="6" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
            <xf numFmtId="164" fontId="4" fillId="5" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
            <xf numFmtId="0" fontId="5" fillId="8" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="6" fillId="9" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="4" fillId="7" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
            <xf numFmtId="164" fontId="4" fillId="7" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
            <xf numFmtId="0" fontId="7" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="8" fillId="11" borderId="3" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
            <xf numFmtId="164" fontId="8" fillId="11" borderId="3" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
            <xf numFmtId="0" fontId="5" fillId="8" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
            <xf numFmtId="164" fontId="5" fillId="8" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
            <xf numFmtId="0" fontId="6" fillId="9" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
            <xf numFmtId="164" fontId="6" fillId="9" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
          </cellXfs>
          <cellStyles count="1">
            <cellStyle name="Normal" xfId="0" builtinId="0"/>
          </cellStyles>
          <dxfs count="0"/>
          <tableStyles count="0" defaultTableStyle="TableStyleMedium9" defaultPivotStyle="PivotStyleLight16"/>
        </styleSheet>
    """.trimIndent()

    private fun buildDetailedSheetXml(registro: RegistroDiario, metrics: ReportSummaryMetrics): String {
        val sb = StringBuilder(20 * 1024)
        val colWidths = listOf(12.0, 15.0, 34.0, 16.0, 12.0, 15.0, 11.0, 14.0, 12.0, 14.0, 14.0, 24.0, 22.0, 20.0)
        val headers = listOf(
            "Tipo",
            "SKU",
            "Descrição",
            "Lote",
            "Nº Ordem",
            "Quantidade",
            "Paletes",
            "MP",
            "Nº Prensa",
            "Data Fab.",
            "Hora Criação",
            "PAL. MP",
            "SSCC",
            "Lançamento",
        )
        val allMovs = metrics.saidas + metrics.retornos
        val headerRow = 7
        val firstDataRow = 8
        val lastDataRow = if (allMovs.isEmpty()) firstDataRow else firstDataRow + allMovs.size - 1
        val totalSaidaRow = lastDataRow + 1
        val totalRetornoRow = lastDataRow + 2

        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"><pane ySplit="7" topLeftCell="A8" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="20"/>""")
        sb.append("<cols>")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")

        // Row 1: Title Banner
        sb.append("""<row r="1" ht="32" customHeight="1">""")
        appendMergedRowString(sb, 1, 14, "CRUSOÉ FOODS — RELATÓRIO DE MOVIMENTAÇÃO DIÁRIA", STYLE_BANNER)
        sb.append("</row>")

        // Row 2: Metadata Bar
        val dataBr = formatReportIsoDateToBr(registro.dataReferencia)
        val metaText = "Data: $dataBr   |   Turno: ${registro.turno}   |   Setor: ${registro.setor}   |   Responsável: ${registro.autorDisplay}   |   Gerado em: ${formatReportGeneratedAtNow()}"
        sb.append("""<row r="2" ht="24" customHeight="1">""")
        appendMergedRowString(sb, 2, 14, metaText, STYLE_META)
        sb.append("</row>")

        // Row 3: Blank spacer
        sb.append("""<row r="3" ht="10" customHeight="1"/>""")

        // Row 4 & 5: KPI Summary Strip (Saídas e Retornos separados)
        sb.append("""<row r="4" ht="24" customHeight="1">""")
        appendStringCell(sb, 4, 0, "Total Saídas (un)", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 1, "Paletes Saída", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 2, "Total Retornos (un)", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 3, "Paletes Retorno", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 4, "SKUs Distintos", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 5, "Lotes Distintos", STYLE_KPI_HEADER)
        sb.append("</row>")

        sb.append("""<row r="5" ht="24" customHeight="1">""")
        appendNumberCell(sb, 5, 0, metrics.totalSaidaQtd, STYLE_KPI_NUM_SAIDA)
        appendNumberCell(sb, 5, 1, metrics.totalSaidaPaletes, STYLE_KPI_NUM_SAIDA)
        appendNumberCell(sb, 5, 2, metrics.totalRetornoQtd, STYLE_KPI_NUM_RETORNO)
        appendNumberCell(sb, 5, 3, metrics.totalRetornoPaletes, STYLE_KPI_NUM_RETORNO)
        appendNumberCell(sb, 5, 4, metrics.skusDistintos.toLong(), STYLE_KPI_NUM_NEUTRAL)
        appendNumberCell(sb, 5, 5, metrics.lotesDistintos.toLong(), STYLE_KPI_NUM_NEUTRAL)
        sb.append("</row>")

        // Row 6: Blank spacer
        sb.append("""<row r="6" ht="10" customHeight="1"/>""")

        // Row 7: Table Header
        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { col, title ->
            appendStringCell(sb, headerRow, col, title, STYLE_TBL_HEADER)
        }
        sb.append("</row>")

        val merges = mutableListOf("A1:N1", "A2:N2")

        if (allMovs.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, 14, "Nenhum lançamento registrado neste dia.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:N$firstDataRow")
        } else {
            allMovs.forEachIndexed { idx, mov ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val textStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val centerStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val numStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN
                val isSaida = mov.tipo == TipoMovimentacao.SAIDA.code
                val tipoLabel = if (isSaida) "SAÍDA" else "RETORNO"
                val tipoStyle = if (isSaida) STYLE_BADGE_SAIDA else STYLE_BADGE_RETORNO

                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, tipoLabel, tipoStyle)
                appendStringCell(sb, r, 1, mov.sku, centerStyle)
                appendStringCell(sb, r, 2, mov.descricao, textStyle)
                appendStringCell(sb, r, 3, mov.lote.ifBlank { "Sem lote" }, centerStyle)
                appendStringCell(sb, r, 4, mov.numeroOrdem.ifBlank { "-" }, centerStyle)
                appendNumberCell(sb, r, 5, mov.quantidade, numStyle)
                appendNumberCell(sb, r, 6, mov.numeroPaletes, numStyle)
                appendStringCell(sb, r, 7, mov.materiaPrima.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 8, mov.numeroPrensa.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 9, mov.dataFabricacao.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 10, mov.horaCriacao.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 11, mov.paleteMp.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 12, mov.sscc.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 13, formatReportTimestamp(mov.lancadoEm), centerStyle)
                sb.append("</row>")
            }

            // Total Saídas Row
            sb.append("""<row r="$totalSaidaRow" ht="24" customHeight="1">""")
            appendStringCell(sb, totalSaidaRow, 0, "TOTAL DE SAÍDAS", STYLE_TOTAL_SAIDA_LABEL)
            for (c in 1..4) appendStringCell(sb, totalSaidaRow, c, "", STYLE_TOTAL_SAIDA_LABEL)
            appendFormulaNumberCell(sb, totalSaidaRow, 5, """SUMIF(A$firstDataRow:A$lastDataRow,"SAÍDA",F$firstDataRow:F$lastDataRow)""", metrics.totalSaidaQtd, STYLE_TOTAL_SAIDA_NUM)
            appendFormulaNumberCell(sb, totalSaidaRow, 6, """SUMIF(A$firstDataRow:A$lastDataRow,"SAÍDA",G$firstDataRow:G$lastDataRow)""", metrics.totalSaidaPaletes, STYLE_TOTAL_SAIDA_NUM)
            for (c in 7..13) appendStringCell(sb, totalSaidaRow, c, "", STYLE_TOTAL_SAIDA_LABEL)
            sb.append("</row>")
            merges.add("A$totalSaidaRow:E$totalSaidaRow")
            merges.add("H$totalSaidaRow:N$totalSaidaRow")

            // Total Retornos Row
            sb.append("""<row r="$totalRetornoRow" ht="24" customHeight="1">""")
            appendStringCell(sb, totalRetornoRow, 0, "TOTAL DE RETORNOS", STYLE_TOTAL_RETORNO_LABEL)
            for (c in 1..4) appendStringCell(sb, totalRetornoRow, c, "", STYLE_TOTAL_RETORNO_LABEL)
            appendFormulaNumberCell(sb, totalRetornoRow, 5, """SUMIF(A$firstDataRow:A$lastDataRow,"RETORNO",F$firstDataRow:F$lastDataRow)""", metrics.totalRetornoQtd, STYLE_TOTAL_RETORNO_NUM)
            appendFormulaNumberCell(sb, totalRetornoRow, 6, """SUMIF(A$firstDataRow:A$lastDataRow,"RETORNO",G$firstDataRow:G$lastDataRow)""", metrics.totalRetornoPaletes, STYLE_TOTAL_RETORNO_NUM)
            for (c in 7..13) appendStringCell(sb, totalRetornoRow, c, "", STYLE_TOTAL_RETORNO_LABEL)
            sb.append("</row>")
            merges.add("A$totalRetornoRow:E$totalRetornoRow")
            merges.add("H$totalRetornoRow:N$totalRetornoRow")
        }

        sb.append("</sheetData>")
        if (allMovs.isNotEmpty()) {
            sb.append("""<autoFilter ref="A$headerRow:N$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { ref -> sb.append("""<mergeCell ref="$ref"/>""") }
        sb.append("</mergeCells>")
        sb.append("""<pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildConsolidatedDetailedSheetXml(
        scope: ConsolidatedExportScope,
        scopeSubtitle: String,
        contaEscopo: String,
        consolidated: ConsolidatedReportMetrics,
    ): String {
        val metrics = consolidated.summary
        val rows = consolidated.rowsOrdered
        val sb = StringBuilder(28 * 1024)
        val colWidths = listOf(
            12.0, 13.0, 13.0, 20.0, 15.0, 34.0, 16.0, 12.0, 15.0,
            11.0, 14.0, 12.0, 14.0, 14.0, 24.0, 22.0, 24.0,
        )
        val headers = listOf(
            "Tipo",
            "Data",
            "Turno",
            "Setor",
            "SKU",
            "Descrição",
            "Lote",
            "Nº Ordem",
            "Quantidade",
            "Paletes",
            "MP",
            "Nº Prensa",
            "Data Fab.",
            "Hora Criação",
            "PAL. MP",
            "SSCC",
            "Responsável",
        )
        val colCount = headers.size
        val headerRow = 7
        val firstDataRow = 8
        val lastDataRow = if (rows.isEmpty()) firstDataRow else firstDataRow + rows.size - 1
        val totalSaidaRow = lastDataRow + 1
        val totalRetornoRow = lastDataRow + 2

        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"><pane ySplit="7" topLeftCell="A8" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="20"/>""")
        sb.append("<cols>")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")

        sb.append("""<row r="1" ht="32" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "CRUSOÉ FOODS — ${scope.tituloRelatorio}", STYLE_BANNER)
        sb.append("</row>")

        val metaText = "Período: $scopeSubtitle   |   Registros: ${consolidated.entriesOrdered.size}   |   Setores: ${consolidated.setoresDistintos}   |   Turnos: ${consolidated.turnosDistintos}   |   Escopo: $contaEscopo   |   Gerado em: ${formatReportGeneratedAtNow()}"
        sb.append("""<row r="2" ht="24" customHeight="1">""")
        appendMergedRowString(sb, 2, colCount, metaText, STYLE_META)
        sb.append("</row>")

        sb.append("""<row r="3" ht="10" customHeight="1"/>""")

        sb.append("""<row r="4" ht="24" customHeight="1">""")
        appendStringCell(sb, 4, 0, "Total Saídas (un)", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 1, "Paletes Saída", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 2, "Total Retornos (un)", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 3, "Paletes Retorno", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 4, "SKUs Distintos", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 5, "Lotes Distintos", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 6, "Registros", STYLE_KPI_HEADER)
        appendStringCell(sb, 4, 7, "Setores", STYLE_KPI_HEADER)
        sb.append("</row>")

        sb.append("""<row r="5" ht="24" customHeight="1">""")
        appendNumberCell(sb, 5, 0, metrics.totalSaidaQtd, STYLE_KPI_NUM_SAIDA)
        appendNumberCell(sb, 5, 1, metrics.totalSaidaPaletes, STYLE_KPI_NUM_SAIDA)
        appendNumberCell(sb, 5, 2, metrics.totalRetornoQtd, STYLE_KPI_NUM_RETORNO)
        appendNumberCell(sb, 5, 3, metrics.totalRetornoPaletes, STYLE_KPI_NUM_RETORNO)
        appendNumberCell(sb, 5, 4, metrics.skusDistintos.toLong(), STYLE_KPI_NUM_NEUTRAL)
        appendNumberCell(sb, 5, 5, metrics.lotesDistintos.toLong(), STYLE_KPI_NUM_NEUTRAL)
        appendNumberCell(sb, 5, 6, consolidated.entriesOrdered.size.toLong(), STYLE_KPI_NUM_NEUTRAL)
        appendNumberCell(sb, 5, 7, consolidated.setoresDistintos.toLong(), STYLE_KPI_NUM_NEUTRAL)
        sb.append("</row>")

        sb.append("""<row r="6" ht="10" customHeight="1"/>""")

        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { col, title ->
            appendStringCell(sb, headerRow, col, title, STYLE_TBL_HEADER)
        }
        sb.append("</row>")

        val merges = mutableListOf("A1:Q1", "A2:Q2")

        if (rows.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, colCount, "Nenhum lançamento registrado neste período.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:Q$firstDataRow")
        } else {
            rows.forEachIndexed { idx, item ->
                val reg = item.registro
                val mov = item.movimentacao
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val textStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val centerStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val numStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN
                val isSaida = mov.tipo == TipoMovimentacao.SAIDA.code
                val tipoLabel = if (isSaida) "SAÍDA" else "RETORNO"
                val tipoStyle = if (isSaida) STYLE_BADGE_SAIDA else STYLE_BADGE_RETORNO

                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, tipoLabel, tipoStyle)
                appendStringCell(sb, r, 1, formatReportIsoDateToBr(reg.dataReferencia), centerStyle)
                appendStringCell(sb, r, 2, reg.turno.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 3, reg.setor.ifBlank { "-" }, textStyle)
                appendStringCell(sb, r, 4, mov.sku, centerStyle)
                appendStringCell(sb, r, 5, mov.descricao, textStyle)
                appendStringCell(sb, r, 6, mov.lote.ifBlank { "Sem lote" }, centerStyle)
                appendStringCell(sb, r, 7, mov.numeroOrdem.ifBlank { "-" }, centerStyle)
                appendNumberCell(sb, r, 8, mov.quantidade, numStyle)
                appendNumberCell(sb, r, 9, mov.numeroPaletes, numStyle)
                appendStringCell(sb, r, 10, mov.materiaPrima.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 11, mov.numeroPrensa.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 12, mov.dataFabricacao.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 13, mov.horaCriacao.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 14, mov.paleteMp.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 15, mov.sscc.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 16, reg.autorDisplay, textStyle)
                sb.append("</row>")
            }

            sb.append("""<row r="$totalSaidaRow" ht="24" customHeight="1">""")
            appendStringCell(sb, totalSaidaRow, 0, "TOTAL DE SAÍDAS", STYLE_TOTAL_SAIDA_LABEL)
            for (c in 1..7) appendStringCell(sb, totalSaidaRow, c, "", STYLE_TOTAL_SAIDA_LABEL)
            appendFormulaNumberCell(sb, totalSaidaRow, 8, """SUMIF(A$firstDataRow:A$lastDataRow,"SAÍDA",I$firstDataRow:I$lastDataRow)""", metrics.totalSaidaQtd, STYLE_TOTAL_SAIDA_NUM)
            appendFormulaNumberCell(sb, totalSaidaRow, 9, """SUMIF(A$firstDataRow:A$lastDataRow,"SAÍDA",J$firstDataRow:J$lastDataRow)""", metrics.totalSaidaPaletes, STYLE_TOTAL_SAIDA_NUM)
            for (c in 10..16) appendStringCell(sb, totalSaidaRow, c, "", STYLE_TOTAL_SAIDA_LABEL)
            sb.append("</row>")
            merges.add("A$totalSaidaRow:H$totalSaidaRow")
            merges.add("K$totalSaidaRow:Q$totalSaidaRow")

            sb.append("""<row r="$totalRetornoRow" ht="24" customHeight="1">""")
            appendStringCell(sb, totalRetornoRow, 0, "TOTAL DE RETORNOS", STYLE_TOTAL_RETORNO_LABEL)
            for (c in 1..7) appendStringCell(sb, totalRetornoRow, c, "", STYLE_TOTAL_RETORNO_LABEL)
            appendFormulaNumberCell(sb, totalRetornoRow, 8, """SUMIF(A$firstDataRow:A$lastDataRow,"RETORNO",I$firstDataRow:I$lastDataRow)""", metrics.totalRetornoQtd, STYLE_TOTAL_RETORNO_NUM)
            appendFormulaNumberCell(sb, totalRetornoRow, 9, """SUMIF(A$firstDataRow:A$lastDataRow,"RETORNO",J$firstDataRow:J$lastDataRow)""", metrics.totalRetornoPaletes, STYLE_TOTAL_RETORNO_NUM)
            for (c in 10..16) appendStringCell(sb, totalRetornoRow, c, "", STYLE_TOTAL_RETORNO_LABEL)
            sb.append("</row>")
            merges.add("A$totalRetornoRow:H$totalRetornoRow")
            merges.add("K$totalRetornoRow:Q$totalRetornoRow")
        }

        sb.append("</sheetData>")
        if (rows.isNotEmpty()) {
            sb.append("""<autoFilter ref="A$headerRow:Q$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { ref -> sb.append("""<mergeCell ref="$ref"/>""") }
        sb.append("</mergeCells>")
        sb.append("""<pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildSectorAndShiftSummarySheetXml(
        scope: ConsolidatedExportScope,
        scopeSubtitle: String,
        contaEscopo: String,
        consolidated: ConsolidatedReportMetrics,
    ): String {
        val sb = StringBuilder(14 * 1024)
        val rows = consolidated.sectorShiftRows
        val summary = consolidated.summary
        val colWidths = listOf(13.0, 14.0, 22.0, 24.0, 14.0, 16.0, 15.0, 14.0, 16.0, 15.0)
        val headers = listOf(
            "Data",
            "Turno",
            "Setor",
            "Responsável",
            "Lanç. Saída",
            "Saídas (Qtd)",
            "Saídas (Pal.)",
            "Lanç. Retorno",
            "Retornos (Qtd)",
            "Retornos (Pal.)",
        )
        val colCount = headers.size
        val headerRow = 4
        val firstDataRow = 5
        val lastDataRow = if (rows.isEmpty()) firstDataRow else firstDataRow + rows.size - 1
        val totalRow = lastDataRow + 1
        val merges = mutableListOf("A1:J1", "A2:J2")

        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="20"/>""")
        sb.append("<cols>")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "RESUMO POR SETOR E TURNO — ${scope.label.uppercase()} ($scopeSubtitle)", STYLE_BANNER)
        sb.append("</row>")

        sb.append("""<row r="2" ht="22" customHeight="1">""")
        appendMergedRowString(
            sb,
            2,
            colCount,
            "Registros: ${rows.size}   |   Setores: ${consolidated.setoresDistintos}   |   Turnos: ${consolidated.turnosDistintos}   |   Escopo: $contaEscopo",
            STYLE_META,
        )
        sb.append("</row>")

        sb.append("""<row r="3" ht="10" customHeight="1"/>""")

        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { col, title ->
            appendStringCell(sb, headerRow, col, title, STYLE_TBL_HEADER)
        }
        sb.append("</row>")

        if (rows.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, colCount, "Nenhum registro encontrado neste período.", STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:J$firstDataRow")
        } else {
            rows.forEachIndexed { idx, item ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val textStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val centerStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val numStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN

                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, formatReportIsoDateToBr(item.dataReferencia), centerStyle)
                appendStringCell(sb, r, 1, item.turno.ifBlank { "-" }, centerStyle)
                appendStringCell(sb, r, 2, item.setor.ifBlank { "-" }, textStyle)
                appendStringCell(sb, r, 3, item.responsavel, textStyle)
                appendNumberCell(sb, r, 4, item.saidasLancamentos.toLong(), numStyle)
                appendNumberCell(sb, r, 5, item.saidaQtd, numStyle)
                appendNumberCell(sb, r, 6, item.saidaPaletes, numStyle)
                appendNumberCell(sb, r, 7, item.retornosLancamentos.toLong(), numStyle)
                appendNumberCell(sb, r, 8, item.retornoQtd, numStyle)
                appendNumberCell(sb, r, 9, item.retornoPaletes, numStyle)
                sb.append("</row>")
            }

            sb.append("""<row r="$totalRow" ht="25" customHeight="1">""")
            appendStringCell(sb, totalRow, 0, "TOTAL GERAL (${rows.size} registro(s))", STYLE_TOTAL_LABEL)
            for (c in 1..3) appendStringCell(sb, totalRow, c, "", STYLE_TOTAL_LABEL)
            appendFormulaNumberCell(sb, totalRow, 4, "SUM(E$firstDataRow:E$lastDataRow)", rows.sumOf { it.saidasLancamentos.toLong() }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 5, "SUM(F$firstDataRow:F$lastDataRow)", summary.totalSaidaQtd, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 6, "SUM(G$firstDataRow:G$lastDataRow)", summary.totalSaidaPaletes, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 7, "SUM(H$firstDataRow:H$lastDataRow)", rows.sumOf { it.retornosLancamentos.toLong() }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 8, "SUM(I$firstDataRow:I$lastDataRow)", summary.totalRetornoQtd, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 9, "SUM(J$firstDataRow:J$lastDataRow)", summary.totalRetornoPaletes, STYLE_TOTAL_NUM)
            sb.append("</row>")
            merges.add("A$totalRow:D$totalRow")
        }

        sb.append("</sheetData>")
        if (rows.isNotEmpty()) {
            sb.append("""<autoFilter ref="A$headerRow:J$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { ref -> sb.append("""<mergeCell ref="$ref"/>""") }
        sb.append("</mergeCells>")
        sb.append("""<pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildSummaryBySkuAndLoteSheetXml(
        bannerTitle: String,
        metaText: String,
        emptyMessage: String,
        metrics: ReportSummaryMetrics,
    ): String {
        val sb = StringBuilder(16 * 1024)
        val colWidths = listOf(12.0, 15.0, 40.0, 20.0, 18.0, 15.0)
        val headers = listOf("Tipo", "SKU", "Descrição", "Lote", "Quantidade", "Paletes")

        val headerRow = 4
        val firstDataRow = 5
        val merges = mutableListOf("A1:F1", "A2:F2")

        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="20"/>""")
        sb.append("<cols>")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, 6, bannerTitle, STYLE_BANNER)
        sb.append("</row>")

        sb.append("""<row r="2" ht="22" customHeight="1">""")
        appendMergedRowString(sb, 2, 6, metaText, STYLE_META)
        sb.append("</row>")

        sb.append("""<row r="3" ht="10" customHeight="1"/>""")

        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { col, title ->
            appendStringCell(sb, headerRow, col, title, STYLE_TBL_HEADER)
        }
        sb.append("</row>")

        val hasData = metrics.saidasPorSku.isNotEmpty() || metrics.retornosPorSku.isNotEmpty()
        if (!hasData) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, 6, emptyMessage, STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:F$firstDataRow")
        } else {
            var currentRow = firstDataRow
            var visualRowIdx = 0

            fun writeSkuGroupsForTipo(
                groups: List<SkuAgrupado>,
                tipoLabel: String,
                tipoBadgeStyle: Int,
            ): List<Int> {
                val subtotalRows = mutableListOf<Int>()
                groups.forEach { grp ->
                    val descricao = grp.descricoes.joinToString(" • ").ifBlank { "-" }
                    val skuFirstLotRow = currentRow

                    grp.lotes.forEach { lote ->
                        val isOdd = visualRowIdx % 2 == 1
                        val textStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                        val centerStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                        val numStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN

                        sb.append("""<row r="$currentRow" ht="22" customHeight="1">""")
                        appendStringCell(sb, currentRow, 0, tipoLabel, tipoBadgeStyle)
                        appendStringCell(sb, currentRow, 1, grp.skuDisplay, centerStyle)
                        appendStringCell(sb, currentRow, 2, descricao, textStyle)
                        appendStringCell(sb, currentRow, 3, lote.loteDisplay, centerStyle)
                        appendNumberCell(sb, currentRow, 4, lote.totalQuantidade, numStyle)
                        appendNumberCell(sb, currentRow, 5, lote.totalPaletes, numStyle)
                        sb.append("</row>")

                        currentRow++
                        visualRowIdx++
                    }

                    val skuLastLotRow = currentRow - 1
                    val subtotalLabel = "SUBTOTAL SKU ${grp.skuDisplay} — $descricao (${grp.lotes.size} lote(s))"

                    sb.append("""<row r="$currentRow" ht="23" customHeight="1">""")
                    appendStringCell(sb, currentRow, 0, subtotalLabel, STYLE_SUBTOTAL_LABEL)
                    for (c in 1..3) appendStringCell(sb, currentRow, c, "", STYLE_SUBTOTAL_LABEL)
                    appendFormulaNumberCell(sb, currentRow, 4, "SUM(E$skuFirstLotRow:E$skuLastLotRow)", grp.totalQuantidade, STYLE_SUBTOTAL_NUM)
                    appendFormulaNumberCell(sb, currentRow, 5, "SUM(F$skuFirstLotRow:F$skuLastLotRow)", grp.totalPaletes, STYLE_SUBTOTAL_NUM)
                    sb.append("</row>")
                    merges.add("A$currentRow:D$currentRow")

                    subtotalRows.add(currentRow)
                    currentRow++
                }
                return subtotalRows
            }

            if (metrics.saidasPorSku.isNotEmpty()) {
                val saidaSubtotals = writeSkuGroupsForTipo(
                    groups = metrics.saidasPorSku,
                    tipoLabel = "SAÍDA",
                    tipoBadgeStyle = STYLE_BADGE_SAIDA,
                )
                sb.append("""<row r="$currentRow" ht="24" customHeight="1">""")
                appendStringCell(sb, currentRow, 0, "TOTAL DE SAÍDAS (${metrics.saidasPorSku.size} SKU(s))", STYLE_TOTAL_SAIDA_LABEL)
                for (c in 1..3) appendStringCell(sb, currentRow, c, "", STYLE_TOTAL_SAIDA_LABEL)
                appendFormulaNumberCell(sb, currentRow, 4, sumFormulaForRows('E', saidaSubtotals), metrics.totalSaidaQtd, STYLE_TOTAL_SAIDA_NUM)
                appendFormulaNumberCell(sb, currentRow, 5, sumFormulaForRows('F', saidaSubtotals), metrics.totalSaidaPaletes, STYLE_TOTAL_SAIDA_NUM)
                sb.append("</row>")
                merges.add("A$currentRow:D$currentRow")
                currentRow++
            }

            if (metrics.retornosPorSku.isNotEmpty()) {
                val retornoSubtotals = writeSkuGroupsForTipo(
                    groups = metrics.retornosPorSku,
                    tipoLabel = "RETORNO",
                    tipoBadgeStyle = STYLE_BADGE_RETORNO,
                )
                sb.append("""<row r="$currentRow" ht="24" customHeight="1">""")
                appendStringCell(sb, currentRow, 0, "TOTAL DE RETORNOS (${metrics.retornosPorSku.size} SKU(s))", STYLE_TOTAL_RETORNO_LABEL)
                for (c in 1..3) appendStringCell(sb, currentRow, c, "", STYLE_TOTAL_RETORNO_LABEL)
                appendFormulaNumberCell(sb, currentRow, 4, sumFormulaForRows('E', retornoSubtotals), metrics.totalRetornoQtd, STYLE_TOTAL_RETORNO_NUM)
                appendFormulaNumberCell(sb, currentRow, 5, sumFormulaForRows('F', retornoSubtotals), metrics.totalRetornoPaletes, STYLE_TOTAL_RETORNO_NUM)
                sb.append("</row>")
                merges.add("A$currentRow:D$currentRow")
            }
        }

        sb.append("</sheetData>")
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { ref -> sb.append("""<mergeCell ref="$ref"/>""") }
        sb.append("</mergeCells>")
        sb.append("""<pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildProductTotalsSheetXml(
        bannerTitle: String,
        metaText: String,
        emptyMessage: String,
        metrics: ReportSummaryMetrics,
    ): String {
        val sb = StringBuilder(10 * 1024)
        val colWidths = listOf(15.0, 40.0, 12.0, 16.0, 15.0, 16.0, 15.0, 34.0)
        val headers = listOf(
            "SKU",
            "Descrição",
            "Qtd. Lotes",
            "Saídas (Qtd)",
            "Saídas (Pal.)",
            "Retornos (Qtd)",
            "Retornos (Pal.)",
            "Lotes Movimentados",
        )
        val products = metrics.totaisPorProduto
        val headerRow = 4
        val firstDataRow = 5
        val lastDataRow = if (products.isEmpty()) firstDataRow else firstDataRow + products.size - 1
        val totalRow = lastDataRow + 1
        val merges = mutableListOf("A1:H1", "A2:H2")

        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="20"/>""")
        sb.append("<cols>")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")

        sb.append("""<row r="1" ht="30" customHeight="1">""")
        appendMergedRowString(sb, 1, 8, bannerTitle, STYLE_BANNER)
        sb.append("</row>")

        sb.append("""<row r="2" ht="22" customHeight="1">""")
        appendMergedRowString(sb, 2, 8, metaText, STYLE_META)
        sb.append("</row>")

        sb.append("""<row r="3" ht="10" customHeight="1"/>""")

        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        headers.forEachIndexed { col, title ->
            appendStringCell(sb, headerRow, col, title, STYLE_TBL_HEADER)
        }
        sb.append("</row>")

        if (products.isEmpty()) {
            sb.append("""<row r="$firstDataRow" ht="28" customHeight="1">""")
            appendMergedRowString(sb, firstDataRow, 8, emptyMessage, STYLE_EMPTY_MSG)
            sb.append("</row>")
            merges.add("A$firstDataRow:H$firstDataRow")
        } else {
            products.forEachIndexed { idx, prod ->
                val r = firstDataRow + idx
                val isOdd = idx % 2 == 1
                val textStyle = if (isOdd) STYLE_ROW_TEXT_ODD else STYLE_ROW_TEXT_EVEN
                val centerStyle = if (isOdd) STYLE_ROW_CENTER_ODD else STYLE_ROW_CENTER_EVEN
                val numStyle = if (isOdd) STYLE_ROW_NUM_ODD else STYLE_ROW_NUM_EVEN

                sb.append("""<row r="$r" ht="22" customHeight="1">""")
                appendStringCell(sb, r, 0, prod.skuDisplay, centerStyle)
                appendStringCell(sb, r, 1, prod.descricao, textStyle)
                appendNumberCell(sb, r, 2, prod.lotesDistintos.toLong(), numStyle)
                appendNumberCell(sb, r, 3, prod.saidaQtd, numStyle)
                appendNumberCell(sb, r, 4, prod.saidaPaletes, numStyle)
                appendNumberCell(sb, r, 5, prod.retornoQtd, numStyle)
                appendNumberCell(sb, r, 6, prod.retornoPaletes, numStyle)
                appendStringCell(sb, r, 7, prod.lotesResumo, textStyle)
                sb.append("</row>")
            }

            sb.append("""<row r="$totalRow" ht="25" customHeight="1">""")
            appendStringCell(sb, totalRow, 0, "TOTAL GERAL (${products.size} produto(s))", STYLE_TOTAL_LABEL)
            appendStringCell(sb, totalRow, 1, "", STYLE_TOTAL_LABEL)
            appendFormulaNumberCell(sb, totalRow, 2, "SUM(C$firstDataRow:C$lastDataRow)", products.sumOf { it.lotesDistintos.toLong() }, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 3, "SUM(D$firstDataRow:D$lastDataRow)", metrics.totalSaidaQtd, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 4, "SUM(E$firstDataRow:E$lastDataRow)", metrics.totalSaidaPaletes, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 5, "SUM(F$firstDataRow:F$lastDataRow)", metrics.totalRetornoQtd, STYLE_TOTAL_NUM)
            appendFormulaNumberCell(sb, totalRow, 6, "SUM(G$firstDataRow:G$lastDataRow)", metrics.totalRetornoPaletes, STYLE_TOTAL_NUM)
            appendStringCell(sb, totalRow, 7, "", STYLE_TOTAL_LABEL)
            sb.append("</row>")
            merges.add("A$totalRow:B$totalRow")
        }

        sb.append("</sheetData>")
        if (products.isNotEmpty()) {
            sb.append("""<autoFilter ref="A$headerRow:H$lastDataRow"/>""")
        }
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { ref -> sb.append("""<mergeCell ref="$ref"/>""") }
        sb.append("</mergeCells>")
        sb.append("""<pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun sumFormulaForRows(colLetter: Char, rows: List<Int>): String {
        return rows.joinToString(prefix = "SUM(", postfix = ")", separator = ",") { "$colLetter$it" }
    }

    private fun appendMergedRowString(
        sb: StringBuilder,
        row: Int,
        colCount: Int,
        text: String,
        styleIndex: Int,
    ) {
        appendStringCell(sb, row, 0, text, styleIndex)
        for (c in 1 until colCount) {
            appendStringCell(sb, row, c, "", styleIndex)
        }
    }

    private fun appendStringCell(
        sb: StringBuilder,
        row: Int,
        col: Int,
        value: String,
        styleIndex: Int,
    ) {
        val ref = cellRef(row, col)
        sb.append("""<c r="$ref" t="inlineStr" s="$styleIndex"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>""")
    }

    private fun appendNumberCell(
        sb: StringBuilder,
        row: Int,
        col: Int,
        value: Long,
        styleIndex: Int,
    ) {
        val ref = cellRef(row, col)
        sb.append("""<c r="$ref" s="$styleIndex"><v>$value</v></c>""")
    }

    private fun appendFormulaNumberCell(
        sb: StringBuilder,
        row: Int,
        col: Int,
        formula: String,
        cachedValue: Long,
        styleIndex: Int,
    ) {
        val ref = cellRef(row, col)
        sb.append("""<c r="$ref" s="$styleIndex"><f>${escapeXml(formula)}</f><v>$cachedValue</v></c>""")
    }

    private fun cellRef(row: Int, col: Int): String {
        var c = col
        val letters = StringBuilder()
        while (c >= 0) {
            letters.insert(0, ('A' + (c % 26)))
            c = (c / 26) - 1
        }
        return "$letters$row"
    }

    fun generateWmsReport(
        modulo: ModuloWms,
        portaPaletes: List<PortaPaleteEstrutura>,
        vagasDoRackAtual: List<VagaPortaPalete>,
        rackAtual: PortaPaleteEstrutura?,
        movimentacoes: List<MovimentacaoWms>,
    ): ByteArray {
        val racksVisiveis = portaPaletes.filter { !it.excluido }
        val activeRackIds = racksVisiveis.map { it.id }.toSet()
        val rackAtualVisivel = rackAtual?.takeIf { !it.excluido }
        val vagasVisiveis = if (rackAtualVisivel != null) vagasDoRackAtual else emptyList()
        val movsVisiveis = movimentacoes.filter { mov ->
            val orig = mov.portaPaleteOrigemId.trim()
            val dest = mov.portaPaleteDestinoId.trim()
            when {
                orig.isNotBlank() && dest.isNotBlank() -> orig in activeRackIds || dest in activeRackIds
                dest.isNotBlank() -> dest in activeRackIds
                orig.isNotBlank() -> orig in activeRackIds
                else -> activeRackIds.isNotEmpty()
            }
        }
        val sheetNames = listOf(
            "Porta-Paletes",
            "Vagas Selecionado",
            "Movimentações",
        )
        val out = ByteArrayOutputStream(48 * 1024)
        ZipOutputStream(out).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml(sheetNames.size))
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml(sheetNames))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(sheetNames.size))
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildWmsRacksSheetXml(modulo, racksVisiveis))
            writeZipEntry(zip, "xl/worksheets/sheet2.xml", buildWmsVagasSheetXml(modulo, rackAtualVisivel, vagasVisiveis))
            writeZipEntry(zip, "xl/worksheets/sheet3.xml", buildWmsMovsSheetXml(modulo, movsVisiveis))
        }
        return out.toByteArray()
    }

    private fun buildWmsRacksSheetXml(
        modulo: ModuloWms,
        portaPaletes: List<PortaPaleteEstrutura>,
    ): String {
        val colCount = 8
        val sb = StringBuilder(8192)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        listOf(10, 32, 12, 12, 12, 14, 14, 14).forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        val merges = mutableListOf("A1:H1", "A2:H2")
        sb.append("""<row r="1" ht="28" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "OCUPAÇÃO WMS — ${modulo.label.uppercase(Locale.ROOT)}", STYLE_BANNER)
        sb.append("</row>")
        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(sb, 2, colCount, "Total de estruturas: ${portaPaletes.size}", STYLE_META)
        sb.append("</row>")
        val headers = listOf("PP", "Nome / Descrição", "Colunas (Y)", "Níveis (Z)", "Vagas/Pos", "Capacidade", "Ocupadas", "Ocupação %")
        sb.append("""<row r="3" ht="22" customHeight="1">""")
        headers.forEachIndexed { idx, h -> appendStringCell(sb, 3, idx, h, STYLE_TBL_HEADER) }
        sb.append("</row>")
        var rowIdx = 4
        if (portaPaletes.isEmpty()) {
            merges.add("A4:H4")
            sb.append("""<row r="4">""")
            appendMergedRowString(sb, 4, colCount, "Nenhum porta-palete cadastrado neste módulo.", STYLE_EMPTY_MSG)
            sb.append("</row>")
        } else {
            portaPaletes.forEachIndexed { i, pp ->
                val textStyle = if (i % 2 == 0) STYLE_ROW_TEXT_EVEN else STYLE_ROW_TEXT_ODD
                val numStyle = if (i % 2 == 0) STYLE_ROW_NUM_EVEN else STYLE_ROW_NUM_ODD
                val centerStyle = if (i % 2 == 0) STYLE_ROW_CENTER_EVEN else STYLE_ROW_CENTER_ODD
                sb.append("""<row r="$rowIdx">""")
                appendStringCell(sb, rowIdx, 0, pp.displayCurto, centerStyle)
                appendStringCell(sb, rowIdx, 1, pp.nome.ifBlank { pp.displayCurto }, textStyle)
                appendNumberCell(sb, rowIdx, 2, pp.quantidadeColunas.toLong(), numStyle)
                appendNumberCell(sb, rowIdx, 3, pp.quantidadeNiveis.toLong(), numStyle)
                appendNumberCell(sb, rowIdx, 4, pp.vagasPorPosicao.toLong(), numStyle)
                appendNumberCell(sb, rowIdx, 5, pp.totalVagas.toLong(), numStyle)
                appendNumberCell(sb, rowIdx, 6, pp.vagasOcupadasCount.toLong(), numStyle)
                appendStringCell(sb, rowIdx, 7, formatPercentPtBr(pp.percentualOcupacaoEstimado), centerStyle)
                sb.append("</row>")
                rowIdx++
            }
        }
        sb.append("</sheetData><mergeCells count=\"${merges.size}\">")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }

    private fun buildWmsVagasSheetXml(
        modulo: ModuloWms,
        rackAtual: PortaPaleteEstrutura?,
        vagas: List<VagaPortaPalete>,
    ): String {
        val colCount = 8
        val sb = StringBuilder(16384)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        listOf(16, 14, 16, 30, 14, 10, 16, 14).forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        val merges = mutableListOf("A1:H1", "A2:H2")
        val titulo = if (rackAtual != null) "MAPA DE VAGAS — ${rackAtual.displayTitulo}" else "MAPA DE VAGAS — ${modulo.label.uppercase(Locale.ROOT)}"
        sb.append("""<row r="1" ht="28" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, titulo, STYLE_BANNER)
        sb.append("</row>")
        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(sb, 2, colCount, "Endereços listados: ${vagas.size}", STYLE_META)
        sb.append("</row>")
        val headers = listOf("Endereço", "Status", "SKU", "Produto", "Quantidade", "Unidade", "Lote", "Validade")
        sb.append("""<row r="3" ht="22" customHeight="1">""")
        headers.forEachIndexed { idx, h -> appendStringCell(sb, 3, idx, h, STYLE_TBL_HEADER) }
        sb.append("</row>")
        var rowIdx = 4
        if (vagas.isEmpty()) {
            merges.add("A4:H4")
            sb.append("""<row r="4">""")
            appendMergedRowString(sb, 4, colCount, "Nenhuma vaga carregada para o porta-palete selecionado.", STYLE_EMPTY_MSG)
            sb.append("</row>")
        } else {
            vagas.forEachIndexed { i, v ->
                val textStyle = if (i % 2 == 0) STYLE_ROW_TEXT_EVEN else STYLE_ROW_TEXT_ODD
                val centerStyle = if (i % 2 == 0) STYLE_ROW_CENTER_EVEN else STYLE_ROW_CENTER_ODD
                sb.append("""<row r="$rowIdx">""")
                appendStringCell(sb, rowIdx, 0, v.resolvedEnderecoCompleto, centerStyle)
                appendStringCell(sb, rowIdx, 1, v.statusEnum.label, centerStyle)
                appendStringCell(sb, rowIdx, 2, v.sku, centerStyle)
                appendStringCell(sb, rowIdx, 3, v.produtoNome, textStyle)
                appendStringCell(sb, rowIdx, 4, if (v.isOcupada) formatQuantidadeWms(v.quantidade) else "0", centerStyle)
                appendStringCell(sb, rowIdx, 5, if (v.isOcupada) v.unidade else "", centerStyle)
                appendStringCell(sb, rowIdx, 6, v.lote, centerStyle)
                appendStringCell(sb, rowIdx, 7, v.validade, centerStyle)
                sb.append("</row>")
                rowIdx++
            }
        }
        sb.append("</sheetData><mergeCells count=\"${merges.size}\">")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }

    private fun buildWmsMovsSheetXml(
        modulo: ModuloWms,
        movimentacoes: List<MovimentacaoWms>,
    ): String {
        val colCount = 9
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR"))
        val sb = StringBuilder(16384)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        listOf(18, 16, 15, 15, 14, 28, 14, 20, 26).forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        val merges = mutableListOf("A1:I1", "A2:I2")
        sb.append("""<row r="1" ht="28" customHeight="1">""")
        appendMergedRowString(sb, 1, colCount, "HISTÓRICO DE MOVIMENTAÇÕES WMS — ${modulo.label.uppercase(Locale.ROOT)}", STYLE_BANNER)
        sb.append("</row>")
        sb.append("""<row r="2" ht="20" customHeight="1">""")
        appendMergedRowString(sb, 2, colCount, "Total de movimentações: ${movimentacoes.size}", STYLE_META)
        sb.append("</row>")
        val headers = listOf("Data / Hora", "Tipo", "Origem", "Destino", "SKU", "Produto", "Quantidade", "Responsável", "Observação")
        sb.append("""<row r="3" ht="22" customHeight="1">""")
        headers.forEachIndexed { idx, h -> appendStringCell(sb, 3, idx, h, STYLE_TBL_HEADER) }
        sb.append("</row>")
        var rowIdx = 4
        if (movimentacoes.isEmpty()) {
            merges.add("A4:I4")
            sb.append("""<row r="4">""")
            appendMergedRowString(sb, 4, colCount, "Nenhuma movimentação registrada neste módulo.", STYLE_EMPTY_MSG)
            sb.append("</row>")
        } else {
            movimentacoes.forEachIndexed { i, mov ->
                val textStyle = if (i % 2 == 0) STYLE_ROW_TEXT_EVEN else STYLE_ROW_TEXT_ODD
                val centerStyle = if (i % 2 == 0) STYLE_ROW_CENTER_EVEN else STYLE_ROW_CENTER_ODD
                val dataStr = mov.criadoEm?.toDate()?.let(sdf::format).orEmpty().ifBlank { "—" }
                val autor = mov.usuarioNome.ifBlank { mov.usuarioEmail }.ifBlank { "—" }
                sb.append("""<row r="$rowIdx">""")
                appendStringCell(sb, rowIdx, 0, dataStr, centerStyle)
                appendStringCell(sb, rowIdx, 1, mov.tipoEnum.label, centerStyle)
                appendStringCell(sb, rowIdx, 2, mov.enderecoOrigem.ifBlank { "—" }, centerStyle)
                appendStringCell(sb, rowIdx, 3, mov.enderecoDestino.ifBlank { "—" }, centerStyle)
                appendStringCell(sb, rowIdx, 4, mov.sku.ifBlank { "—" }, centerStyle)
                appendStringCell(sb, rowIdx, 5, mov.produtoNome.ifBlank { "—" }, textStyle)
                appendStringCell(sb, rowIdx, 6, "${formatQuantidadeWms(mov.quantidade)} ${mov.unidade}", centerStyle)
                appendStringCell(sb, rowIdx, 7, autor, textStyle)
                appendStringCell(sb, rowIdx, 8, mov.observacao, textStyle)
                sb.append("</row>")
                rowIdx++
            }
        }
        sb.append("</sheetData><mergeCells count=\"${merges.size}\">")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("""</mergeCells><pageSetup orientation="landscape" paperSize="9" fitToWidth="1" fitToHeight="0"/></worksheet>""")
        return sb.toString()
    }
}

