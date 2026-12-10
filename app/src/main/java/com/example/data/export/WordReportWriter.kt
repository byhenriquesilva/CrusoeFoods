package com.example.data.export

import com.example.data.model.Movimentacao
import com.example.data.model.RegistroDiario
import com.example.data.model.SkuAgrupado
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object WordReportWriter {

    private const val PAGE_CONTENT_WIDTH_TWIPS = 14400

    fun generate(registro: RegistroDiario, movimentacoes: List<Movimentacao>): ByteArray {
        val metrics = buildReportSummaryMetrics(movimentacoes)
        val out = ByteArrayOutputStream(32 * 1024)
        ZipOutputStream(out).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "word/_rels/document.xml.rels", documentRelsXml())
            writeZipEntry(zip, "word/styles.xml", stylesXml())
            writeZipEntry(zip, "word/document.xml", buildDocumentXml(registro, metrics))
        }
        return out.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
          <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
        </Types>
    """.trimIndent()

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
        </Relationships>
    """.trimIndent()

    private fun documentRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        </Relationships>
    """.trimIndent()

    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:docDefaults>
            <w:rPrDefault>
              <w:rPr>
                <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>
                <w:sz w:val="20"/>
                <w:szCs w:val="20"/>
                <w:color w:val="1E293B"/>
              </w:rPr>
            </w:rPrDefault>
            <w:pPrDefault>
              <w:pPr>
                <w:spacing w:after="60" w:line="240" w:lineRule="auto"/>
              </w:pPr>
            </w:pPrDefault>
          </w:docDefaults>
          <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
            <w:name w:val="Normal"/>
          </w:style>
        </w:styles>
    """.trimIndent()

    private fun buildDocumentXml(registro: RegistroDiario, metrics: ReportSummaryMetrics): String {
        val sb = StringBuilder(28 * 1024)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
        sb.append("<w:body>")

        // 1. Branded Header Banner
        sb.append(
            """
            <w:tbl>
              <w:tblPr>
                <w:tblW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>
                <w:tblBorders>
                  <w:top w:val="none"/><w:left w:val="none"/><w:bottom w:val="none"/><w:right w:val="none"/>
                </w:tblBorders>
              </w:tblPr>
              <w:tblGrid><w:gridCol w:w="$PAGE_CONTENT_WIDTH_TWIPS"/></w:tblGrid>
              <w:tr>
                <w:tc>
                  <w:tcPr>
                    <w:tcW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>
                    <w:shd w:val="clear" w:color="auto" w:fill="006D77"/>
                    <w:tcMar>
                      <w:top w:w="180" w:type="dxa"/><w:bottom w:w="180" w:type="dxa"/>
                      <w:left w:w="220" w:type="dxa"/><w:right w:w="220" w:type="dxa"/>
                    </w:tcMar>
                  </w:tcPr>
                  <w:p>
                    <w:pPr><w:spacing w:after="40"/></w:pPr>
                    <w:r><w:rPr><w:b/><w:color w:val="FFFFFF"/><w:sz w:val="32"/></w:rPr><w:t>CRUSOÉ FOODS</w:t></w:r>
                  </w:p>
                  <w:p>
                    <w:pPr><w:spacing w:after="0"/></w:pPr>
                    <w:r><w:rPr><w:color w:val="E2F1F3"/><w:sz w:val="22"/></w:rPr><w:t>Relatório Diário de Movimentações de Paletes</w:t></w:r>
                  </w:p>
                </w:tc>
              </w:tr>
            </w:tbl>
            """.trimIndent()
        )
        appendSpacerParagraph(sb, 120)

        // 2. Metadata Card Table
        val dataBr = formatReportIsoDateToBr(registro.dataReferencia)
        val generatedAt = formatReportGeneratedAtNow()
        appendMetadataGrid(
            sb = sb,
            rows = listOf(
                ("Data de Referência" to dataBr) to ("Turno" to registro.turno),
                ("Setor" to registro.setor) to ("Responsável" to registro.autorDisplay),
                ("Total de Lançamentos" to "${metrics.totalLancamentos} (${metrics.skusDistintos} SKUs • ${metrics.lotesDistintos} lotes)") to ("Gerado em" to generatedAt),
            ),
        )
        appendSpacerParagraph(sb, 120)

        // 3. KPI Strip Table (Total Geral)
        appendKpiStrip(sb, metrics)
        appendSpacerParagraph(sb, 160)

        // 4. Consolidated Totals per Product (SKU)
        appendSectionHeading(sb, "TOTAIS POR PRODUTO (SKU)", "0F4C5C")
        appendProductTotalsTable(sb, metrics)
        appendSpacerParagraph(sb, 160)

        // 5. Breakdown by SKU & Lote (Saídas and Retornos)
        appendSectionHeading(sb, "RESUMO POR PRODUTO (SKU) E LOTE — SAÍDAS", "C2410C")
        appendSkuAndLoteSummaryTable(
            sb = sb,
            groups = metrics.saidasPorSku,
            headerColorHex = "C2410C",
            zebraFillHex = "FFF7ED",
            emptyMessage = "Nenhuma saída registrada para agrupar por SKU e lote.",
            totalLabel = "TOTAL GERAL SAÍDAS (${metrics.saidasPorSku.size} SKU(s))",
            totalLancamentos = metrics.saidas.size,
            totalQtd = metrics.totalSaidaQtd,
            totalPaletes = metrics.totalSaidaPaletes,
        )
        appendSpacerParagraph(sb, 140)

        if (metrics.retornosPorSku.isNotEmpty()) {
            appendSectionHeading(sb, "RESUMO POR PRODUTO (SKU) E LOTE — RETORNOS", "047857")
            appendSkuAndLoteSummaryTable(
                sb = sb,
                groups = metrics.retornosPorSku,
                headerColorHex = "047857",
                zebraFillHex = "ECFDF5",
                emptyMessage = "Nenhum retorno registrado.",
                totalLabel = "TOTAL GERAL RETORNOS (${metrics.retornosPorSku.size} SKU(s))",
                totalLancamentos = metrics.retornos.size,
                totalQtd = metrics.totalRetornoQtd,
                totalPaletes = metrics.totalRetornoPaletes,
            )
            appendSpacerParagraph(sb, 160)
        }

        // 6. Detailed Saídas Section
        appendSectionHeading(sb, "SAÍDAS REGISTRADAS", "C2410C")
        appendMovementsSectionTable(
            sb = sb,
            movimentacoes = metrics.saidas,
            headerColorHex = "C2410C",
            zebraFillHex = "FFF7ED",
            emptyMessage = "Nenhuma saída registrada neste dia.",
            totalQtd = metrics.totalSaidaQtd,
            totalPaletes = metrics.totalSaidaPaletes,
        )
        appendSpacerParagraph(sb, 180)

        // 7. Detailed Retornos Section
        appendSectionHeading(sb, "RETORNOS REGISTRADOS", "047857")
        appendMovementsSectionTable(
            sb = sb,
            movimentacoes = metrics.retornos,
            headerColorHex = "047857",
            zebraFillHex = "ECFDF5",
            emptyMessage = "Nenhum retorno registrado neste dia.",
            totalQtd = metrics.totalRetornoQtd,
            totalPaletes = metrics.totalRetornoPaletes,
        )

        // Page Setup (Landscape US Letter, clean margins)
        sb.append(
            """
            <w:sectPr>
              <w:pgSz w:w="15840" w:h="12240" w:orient="landscape"/>
              <w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720" w:header="360" w:footer="360" w:gutter="0"/>
            </w:sectPr>
            """.trimIndent()
        )
        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun appendSpacerParagraph(sb: StringBuilder, afterTwips: Int) {
        sb.append("""<w:p><w:pPr><w:spacing w:before="0" w:after="$afterTwips"/></w:pPr></w:p>""")
    }

    private fun appendSectionHeading(sb: StringBuilder, title: String, colorHex: String) {
        sb.append(
            """
            <w:p>
              <w:pPr>
                <w:spacing w:before="40" w:after="80"/>
                <w:pBdr>
                  <w:bottom w:val="single" w:sz="12" w:space="4" w:color="$colorHex"/>
                </w:pBdr>
              </w:pPr>
              <w:r>
                <w:rPr><w:b/><w:color w:val="$colorHex"/><w:sz w:val="24"/></w:rPr>
                <w:t>${escapeXml(title)}</w:t>
              </w:r>
            </w:p>
            """.trimIndent()
        )
    }

    private fun appendMetadataGrid(
        sb: StringBuilder,
        rows: List<Pair<Pair<String, String>, Pair<String, String>>>,
    ) {
        val halfW = PAGE_CONTENT_WIDTH_TWIPS / 2
        sb.append("""<w:tbl><w:tblPr><w:tblW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        sb.append(tableBordersXml("CBD5E1"))
        sb.append("""</w:tblPr><w:tblGrid><w:gridCol w:w="$halfW"/><w:gridCol w:w="$halfW"/></w:tblGrid>""")
        rows.forEach { (left, right) ->
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            appendLabelValueCell(sb, halfW, left.first, left.second, "EDF6F9")
            appendLabelValueCell(sb, halfW, right.first, right.second, "EDF6F9")
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl>")
    }

    private fun appendLabelValueCell(
        sb: StringBuilder,
        width: Int,
        label: String,
        value: String,
        fillHex: String,
    ) {
        sb.append(
            """
            <w:tc>
              <w:tcPr>
                <w:tcW w:w="$width" w:type="dxa"/>
                <w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/>
                <w:tcMar><w:top w:w="90" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="140" w:type="dxa"/><w:right w:w="140" w:type="dxa"/></w:tcMar>
              </w:tcPr>
              <w:p>
                <w:pPr><w:spacing w:after="0"/></w:pPr>
                <w:r><w:rPr><w:b/><w:color w:val="0F4C5C"/><w:sz w:val="18"/></w:rPr><w:t xml:space="preserve">${escapeXml(label)}: </w:t></w:r>
                <w:r><w:rPr><w:color w:val="1E293B"/><w:sz w:val="19"/></w:rPr><w:t>${escapeXml(value)}</w:t></w:r>
              </w:p>
            </w:tc>
            """.trimIndent()
        )
    }

    private data class KpiCard(
        val label: String,
        val value: String,
        val subValue: String,
        val fillHex: String,
        val textColorHex: String,
    )

    private fun appendKpiStrip(sb: StringBuilder, metrics: ReportSummaryMetrics) {
        val colW = PAGE_CONTENT_WIDTH_TWIPS / 4
        val cards = listOf(
            KpiCard(
                label = "Total Enviado (Saídas)",
                value = "${formatReportCount(metrics.totalSaidaQtd)} un",
                subValue = "${formatReportCount(metrics.totalSaidaPaletes)} palete(s)",
                fillHex = "FFEDD5",
                textColorHex = "9A3412",
            ),
            KpiCard(
                label = "Total Retornado",
                value = "${formatReportCount(metrics.totalRetornoQtd)} un",
                subValue = "${formatReportCount(metrics.totalRetornoPaletes)} palete(s)",
                fillHex = "D1FAE5",
                textColorHex = "065F46",
            ),
            KpiCard(
                label = "Produtos (SKUs)",
                value = "${metrics.skusDistintos}",
                subValue = "SKUs distintos no dia",
                fillHex = "E0F2FE",
                textColorHex = "006D77",
            ),
            KpiCard(
                label = "Lotes Distintos",
                value = "${metrics.lotesDistintos}",
                subValue = "lote(s) registrado(s)",
                fillHex = "F1F5F9",
                textColorHex = "0F4C5C",
            ),
        )
        sb.append("""<w:tbl><w:tblPr><w:tblW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        sb.append(tableBordersXml("CBD5E1"))
        sb.append("""</w:tblPr><w:tblGrid>""")
        repeat(4) { sb.append("""<w:gridCol w:w="$colW"/>""") }
        sb.append("</w:tblGrid><w:tr><w:trPr><w:cantSplit/></w:trPr>")
        cards.forEach { card ->
            sb.append(
                """
                <w:tc>
                  <w:tcPr>
                    <w:tcW w:w="$colW" w:type="dxa"/>
                    <w:shd w:val="clear" w:color="auto" w:fill="${card.fillHex}"/>
                    <w:tcMar><w:top w:w="90" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="120" w:type="dxa"/><w:right w:w="120" w:type="dxa"/></w:tcMar>
                  </w:tcPr>
                  <w:p>
                    <w:pPr><w:jc w:val="center"/><w:spacing w:after="20"/></w:pPr>
                    <w:r><w:rPr><w:color w:val="475569"/><w:sz w:val="17"/></w:rPr><w:t>${escapeXml(card.label)}</w:t></w:r>
                  </w:p>
                  <w:p>
                    <w:pPr><w:jc w:val="center"/><w:spacing w:after="20"/></w:pPr>
                    <w:r><w:rPr><w:b/><w:color w:val="${card.textColorHex}"/><w:sz w:val="26"/></w:rPr><w:t>${escapeXml(card.value)}</w:t></w:r>
                  </w:p>
                  <w:p>
                    <w:pPr><w:jc w:val="center"/><w:spacing w:after="0"/></w:pPr>
                    <w:r><w:rPr><w:color w:val="475569"/><w:sz w:val="16"/></w:rPr><w:t>${escapeXml(card.subValue)}</w:t></w:r>
                  </w:p>
                </w:tc>
                """.trimIndent()
            )
        }
        sb.append("</w:tr></w:tbl>")
    }

    private fun appendProductTotalsTable(sb: StringBuilder, metrics: ReportSummaryMetrics) {
        val products = metrics.totaisPorProduto
        if (products.isEmpty()) {
            sb.append(
                """
                <w:p>
                  <w:pPr><w:spacing w:after="80"/></w:pPr>
                  <w:r><w:rPr><w:i/><w:color w:val="64748B"/><w:sz w:val="19"/></w:rPr><w:t>Nenhum produto registrado neste dia.</w:t></w:r>
                </w:p>
                """.trimIndent()
            )
            return
        }

        val colWidths = listOf(1500, 4500, 3800, 2300, 2300)
        val headers = listOf("SKU", "Descrição", "Lotes", "Saídas", "Retornos")

        sb.append("""<w:tbl><w:tblPr><w:tblW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        sb.append(tableBordersXml("CBD5E1"))
        sb.append("</w:tblPr><w:tblGrid>")
        colWidths.forEach { w -> sb.append("""<w:gridCol w:w="$w"/>""") }
        sb.append("</w:tblGrid>")

        sb.append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
        headers.forEachIndexed { idx, title ->
            appendStyledCell(
                sb = sb,
                width = colWidths[idx],
                lines = listOf(title),
                fillHex = "0F4C5C",
                textColorHex = "FFFFFF",
                bold = true,
                fontSizeHalfPt = 18,
                align = if (idx >= 3) "right" else "left",
            )
        }
        sb.append("</w:tr>")

        products.forEachIndexed { idx, prod ->
            val fill = if (idx % 2 == 1) "F8FAFC" else "FFFFFF"
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            appendStyledCell(sb, colWidths[0], listOf(prod.skuDisplay), fill, "1E293B", bold = true, fontSizeHalfPt = 18)
            appendStyledCell(sb, colWidths[1], listOf(prod.descricao), fill, "1E293B", bold = false, fontSizeHalfPt = 18)
            appendStyledCell(sb, colWidths[2], listOf("${prod.lotesDistintos} lote(s): ${prod.lotesResumo}"), fill, "334155", bold = false, fontSizeHalfPt = 16)
            appendStyledCell(
                sb,
                colWidths[3],
                listOf("${formatReportCount(prod.saidaQtd)} un", "${formatReportCount(prod.saidaPaletes)} pal."),
                fill,
                "9A3412",
                bold = true,
                fontSizeHalfPt = 18,
                align = "right",
            )
            appendStyledCell(
                sb,
                colWidths[4],
                listOf("${formatReportCount(prod.retornoQtd)} un", "${formatReportCount(prod.retornoPaletes)} pal."),
                fill,
                "065F46",
                bold = true,
                fontSizeHalfPt = 18,
                align = "right",
            )
            sb.append("</w:tr>")
        }

        // Grand total row
        sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
        appendStyledCell(
            sb = sb,
            width = colWidths[0] + colWidths[1] + colWidths[2],
            lines = listOf("TOTAL GERAL (${products.size} produto(s) • ${metrics.lotesDistintos} lote(s))"),
            fillHex = "E2E8F0",
            textColorHex = "0F172A",
            bold = true,
            fontSizeHalfPt = 18,
            gridSpan = 3,
        )
        appendStyledCell(
            sb,
            colWidths[3],
            listOf("${formatReportCount(metrics.totalSaidaQtd)} un", "${formatReportCount(metrics.totalSaidaPaletes)} pal."),
            "FFEDD5",
            "9A3412",
            bold = true,
            fontSizeHalfPt = 18,
            align = "right",
        )
        appendStyledCell(
            sb,
            colWidths[4],
            listOf("${formatReportCount(metrics.totalRetornoQtd)} un", "${formatReportCount(metrics.totalRetornoPaletes)} pal."),
            "D1FAE5",
            "065F46",
            bold = true,
            fontSizeHalfPt = 18,
            align = "right",
        )
        sb.append("</w:tr>")
        sb.append("</w:tbl>")
    }

    private fun appendSkuAndLoteSummaryTable(
        sb: StringBuilder,
        groups: List<SkuAgrupado>,
        headerColorHex: String,
        zebraFillHex: String,
        emptyMessage: String,
        totalLabel: String,
        @Suppress("UNUSED_PARAMETER") totalLancamentos: Int,
        totalQtd: Long,
        totalPaletes: Long,
    ) {
        if (groups.isEmpty()) {
            sb.append(
                """
                <w:p>
                  <w:pPr><w:spacing w:after="80"/></w:pPr>
                  <w:r><w:rPr><w:i/><w:color w:val="64748B"/><w:sz w:val="19"/></w:rPr><w:t>${escapeXml(emptyMessage)}</w:t></w:r>
                </w:p>
                """.trimIndent()
            )
            return
        }

        val colWidths = listOf(1600, 5600, 2800, 2400, 2000)
        val headers = listOf("SKU", "Descrição do Produto", "Lote", "Total Quantidade", "Total Paletes")

        sb.append("""<w:tbl><w:tblPr><w:tblW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        sb.append(tableBordersXml("CBD5E1"))
        sb.append("</w:tblPr><w:tblGrid>")
        colWidths.forEach { w -> sb.append("""<w:gridCol w:w="$w"/>""") }
        sb.append("</w:tblGrid>")

        sb.append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
        headers.forEachIndexed { idx, title ->
            appendStyledCell(
                sb = sb,
                width = colWidths[idx],
                lines = listOf(title),
                fillHex = headerColorHex,
                textColorHex = "FFFFFF",
                bold = true,
                fontSizeHalfPt = 18,
                align = if (idx >= 3) "right" else "left",
            )
        }
        sb.append("</w:tr>")

        var rowIdx = 0
        groups.forEach { grp ->
            val desc = grp.descricoes.joinToString(" • ").ifBlank { "-" }
            grp.lotes.forEach { lote ->
                val fill = if (rowIdx % 2 == 1) zebraFillHex else "FFFFFF"
                sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                appendStyledCell(sb, colWidths[0], listOf(grp.skuDisplay), fill, "1E293B", bold = true, fontSizeHalfPt = 18)
                appendStyledCell(sb, colWidths[1], listOf(desc), fill, "1E293B", bold = false, fontSizeHalfPt = 18)
                appendStyledCell(sb, colWidths[2], listOf(lote.loteDisplay), fill, "0F172A", bold = true, fontSizeHalfPt = 18)
                appendStyledCell(sb, colWidths[3], listOf("${formatReportCount(lote.totalQuantidade)} un"), fill, "0F172A", bold = true, fontSizeHalfPt = 18, align = "right")
                appendStyledCell(sb, colWidths[4], listOf("${formatReportCount(lote.totalPaletes)} pal."), fill, "334155", bold = false, fontSizeHalfPt = 18, align = "right")
                sb.append("</w:tr>")
                rowIdx++
            }

            // Subtotal row for this SKU
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            appendStyledCell(
                sb = sb,
                width = colWidths[0] + colWidths[1] + colWidths[2],
                lines = listOf("SUBTOTAL SKU ${grp.skuDisplay} — $desc (${grp.lotes.size} lote(s))"),
                fillHex = "DCEEF2",
                textColorHex = "0F4C5C",
                bold = true,
                fontSizeHalfPt = 18,
                gridSpan = 3,
            )
            appendStyledCell(sb, colWidths[3], listOf("${formatReportCount(grp.totalQuantidade)} un"), "DCEEF2", "0F4C5C", bold = true, fontSizeHalfPt = 18, align = "right")
            appendStyledCell(sb, colWidths[4], listOf("${formatReportCount(grp.totalPaletes)} pal."), "DCEEF2", "0F4C5C", bold = true, fontSizeHalfPt = 18, align = "right")
            sb.append("</w:tr>")
        }

        // Grand Total row for this section
        sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
        appendStyledCell(
            sb = sb,
            width = colWidths[0] + colWidths[1] + colWidths[2],
            lines = listOf(totalLabel),
            fillHex = "E2E8F0",
            textColorHex = "0F172A",
            bold = true,
            fontSizeHalfPt = 18,
            gridSpan = 3,
        )
        appendStyledCell(sb, colWidths[3], listOf("${formatReportCount(totalQtd)} un"), "E2E8F0", "0F172A", bold = true, fontSizeHalfPt = 18, align = "right")
        appendStyledCell(sb, colWidths[4], listOf("${formatReportCount(totalPaletes)} pal."), "E2E8F0", "0F172A", bold = true, fontSizeHalfPt = 18, align = "right")
        sb.append("</w:tr>")
        sb.append("</w:tbl>")
    }

    private fun appendMovementsSectionTable(
        sb: StringBuilder,
        movimentacoes: List<Movimentacao>,
        headerColorHex: String,
        zebraFillHex: String,
        emptyMessage: String,
        totalQtd: Long,
        totalPaletes: Long,
    ) {
        if (movimentacoes.isEmpty()) {
            sb.append(
                """
                <w:p>
                  <w:pPr><w:spacing w:after="80"/></w:pPr>
                  <w:r><w:rPr><w:i/><w:color w:val="64748B"/><w:sz w:val="19"/></w:rPr><w:t>${escapeXml(emptyMessage)}</w:t></w:r>
                </w:p>
                """.trimIndent()
            )
            return
        }

        val colWidths = listOf(1200, 2900, 1400, 1000, 1500, 1700, 1700, 3000)
        val headers = listOf(
            "SKU",
            "Descrição",
            "Lote",
            "Ordem",
            "Qtd. / Pal.",
            "MP / Prensa",
            "Fab. / Hora",
            "PAL. MP / SSCC / Lanç.",
        )

        sb.append("""<w:tbl><w:tblPr><w:tblW w:w="$PAGE_CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        sb.append(tableBordersXml("CBD5E1"))
        sb.append("</w:tblPr><w:tblGrid>")
        colWidths.forEach { w -> sb.append("""<w:gridCol w:w="$w"/>""") }
        sb.append("</w:tblGrid>")

        // Header Row
        sb.append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
        headers.forEachIndexed { idx, title ->
            appendStyledCell(
                sb = sb,
                width = colWidths[idx],
                lines = listOf(title),
                fillHex = headerColorHex,
                textColorHex = "FFFFFF",
                bold = true,
                fontSizeHalfPt = 18,
                align = if (idx == 4) "right" else "left",
            )
        }
        sb.append("</w:tr>")

        // Data Rows
        movimentacoes.forEachIndexed { idx, mov ->
            val fill = if (idx % 2 == 1) zebraFillHex else "FFFFFF"
            val palLabel = if (mov.numeroPaletes == 1L) "1 palete" else "${formatReportCount(mov.numeroPaletes)} pal."
            val mpPrensa = buildList {
                if (mov.materiaPrima.isNotBlank()) add("MP: ${mov.materiaPrima}")
                if (mov.numeroPrensa.isNotBlank()) add("Prensa: ${mov.numeroPrensa}")
            }.ifEmpty { listOf("-") }
            val fabHora = buildList {
                if (mov.dataFabricacao.isNotBlank()) add(mov.dataFabricacao)
                if (mov.horaCriacao.isNotBlank()) add(mov.horaCriacao)
            }.ifEmpty { listOf("-") }
            val folhaExtra = buildList {
                if (mov.paleteMp.isNotBlank()) add("PAL: ${mov.paleteMp}")
                if (mov.sscc.isNotBlank()) add("SSCC: ${mov.sscc}")
                add("Reg.: ${formatReportTimestamp(mov.lancadoEm)}")
            }

            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            appendStyledCell(sb, colWidths[0], listOf(mov.sku), fill, "1E293B", bold = true, fontSizeHalfPt = 18)
            appendStyledCell(sb, colWidths[1], listOf(mov.descricao.ifBlank { "-" }), fill, "1E293B", bold = false, fontSizeHalfPt = 18)
            appendStyledCell(sb, colWidths[2], listOf(mov.lote.ifBlank { "Sem lote" }), fill, "334155", bold = false, fontSizeHalfPt = 18)
            appendStyledCell(sb, colWidths[3], listOf(mov.numeroOrdem.ifBlank { "-" }), fill, "334155", bold = false, fontSizeHalfPt = 18)
            appendStyledCell(
                sb = sb,
                width = colWidths[4],
                lines = listOf("${formatReportCount(mov.quantidade)} un", palLabel),
                fillHex = fill,
                textColorHex = "0F172A",
                bold = true,
                fontSizeHalfPt = 18,
                align = "right",
            )
            appendStyledCell(sb, colWidths[5], mpPrensa, fill, "475569", bold = false, fontSizeHalfPt = 16)
            appendStyledCell(sb, colWidths[6], fabHora, fill, "475569", bold = false, fontSizeHalfPt = 16)
            appendStyledCell(sb, colWidths[7], folhaExtra, fill, "475569", bold = false, fontSizeHalfPt = 16)
            sb.append("</w:tr>")
        }

        // Subtotal Row
        val leftMergeW = colWidths[0] + colWidths[1] + colWidths[2] + colWidths[3]
        val rightMergeW = colWidths[5] + colWidths[6] + colWidths[7]
        sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
        appendStyledCell(
            sb = sb,
            width = leftMergeW,
            lines = listOf("SUBTOTAL (${movimentacoes.size} lançamentos)"),
            fillHex = "E2E8F0",
            textColorHex = "0F172A",
            bold = true,
            fontSizeHalfPt = 18,
            gridSpan = 4,
        )
        appendStyledCell(
            sb = sb,
            width = colWidths[4],
            lines = listOf("${formatReportCount(totalQtd)} un", "${formatReportCount(totalPaletes)} pal."),
            fillHex = "E2E8F0",
            textColorHex = "0F172A",
            bold = true,
            fontSizeHalfPt = 18,
            align = "right",
        )
        appendStyledCell(
            sb = sb,
            width = rightMergeW,
            lines = listOf(""),
            fillHex = "E2E8F0",
            textColorHex = "0F172A",
            bold = false,
            fontSizeHalfPt = 18,
            gridSpan = 3,
        )
        sb.append("</w:tr>")
        sb.append("</w:tbl>")
    }

    private fun appendStyledCell(
        sb: StringBuilder,
        width: Int,
        lines: List<String>,
        fillHex: String,
        textColorHex: String,
        bold: Boolean,
        fontSizeHalfPt: Int,
        align: String = "left",
        gridSpan: Int = 1,
    ) {
        sb.append("<w:tc><w:tcPr>")
        if (gridSpan > 1) {
            sb.append("""<w:gridSpan w:val="$gridSpan"/>""")
        }
        sb.append("""<w:tcW w:w="$width" w:type="dxa"/>""")
        sb.append("""<w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/>""")
        sb.append("""<w:vAlign w:val="center"/>""")
        sb.append("""<w:tcMar><w:top w:w="80" w:type="dxa"/><w:bottom w:w="80" w:type="dxa"/><w:left w:w="100" w:type="dxa"/><w:right w:w="100" w:type="dxa"/></w:tcMar>""")
        sb.append("</w:tcPr>")
        lines.forEachIndexed { idx, line ->
            val after = if (idx == lines.lastIndex) 0 else 20
            sb.append("""<w:p><w:pPr><w:jc w:val="$align"/><w:spacing w:after="$after"/></w:pPr>""")
            sb.append("<w:r><w:rPr>")
            if (bold) sb.append("<w:b/>")
            sb.append("""<w:color w:val="$textColorHex"/><w:sz w:val="$fontSizeHalfPt"/>""")
            sb.append("</w:rPr><w:t>${escapeXml(line)}</w:t></w:r></w:p>")
        }
        if (lines.isEmpty()) {
            sb.append("<w:p/>")
        }
        sb.append("</w:tc>")
    }

    private fun tableBordersXml(colorHex: String): String = """
        <w:tblBorders>
          <w:top w:val="single" w:sz="4" w:space="0" w:color="$colorHex"/>
          <w:left w:val="single" w:sz="4" w:space="0" w:color="$colorHex"/>
          <w:bottom w:val="single" w:sz="4" w:space="0" w:color="$colorHex"/>
          <w:right w:val="single" w:sz="4" w:space="0" w:color="$colorHex"/>
          <w:insideH w:val="single" w:sz="4" w:space="0" w:color="$colorHex"/>
          <w:insideV w:val="single" w:sz="4" w:space="0" w:color="$colorHex"/>
        </w:tblBorders>
    """.trimIndent()
}
