package com.example.data.export

import com.example.data.model.Movimentacao
import com.example.data.model.RegistroDiario
import com.example.data.model.SkuAgrupado
import com.example.data.model.TipoMovimentacao
import java.io.ByteArrayOutputStream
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
}
