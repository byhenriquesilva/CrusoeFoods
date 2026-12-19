package com.example

import com.example.data.model.CaixaEstoque
import com.example.data.model.CargoPermissao
import com.example.data.model.CategoriaItem
import com.example.data.model.ContaConectada
import com.example.data.model.FiltroExistencia
import com.example.data.model.FiltroRegistros
import com.example.data.model.Movimentacao
import com.example.data.model.PalletDetails
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.RuaEstoque
import com.example.data.model.SetorCadastrado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.agruparCaixasPorSku
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.model.agruparPorAno
import com.example.data.model.agruparPorDia
import com.example.data.model.agruparPorMes
import com.example.data.model.agruparPorSemana
import com.example.data.model.buildDefaultSetorDocumentId
import com.example.data.model.buildMovimentacaoReadableBaseId
import com.example.data.model.buildPalletUniqueDocumentId
import com.example.data.model.buildProdutoBaseDocumentId
import com.example.data.model.buildRegistroBaseDocumentId
import com.example.data.model.buildSetorBaseDocumentId
import com.example.data.model.calcularEstoqueCaixasPorSku
import com.example.data.model.calcularIsoWeek
import com.example.data.model.calcularPlanoBaixaEstoqueCaixas
import com.example.data.model.construirResumoContasConectadas
import com.example.data.model.construirRuaEstoqueResumo
import com.example.data.model.correspondeBuscaTexto
import com.example.data.model.deslocarDataPorPeriodo
import com.example.data.model.encontrarMovimentacaoDuplicadaParaLancamento
import com.example.data.model.encontrarMovimentacaoDuplicadaPorChavePalete
import com.example.data.model.encontrarPaleteConhecidoPorSscc
import com.example.data.model.filtrarCaixasSkuPorBusca
import com.example.data.model.filtrarRegistrosComResumo
import com.example.data.model.filtrarRuasEstoque
import com.example.data.model.filtrarSugestoesProdutos
import com.example.data.model.isItemCategoriaCaixa
import com.example.data.model.isReadableMovimentacaoDocumentId
import com.example.data.model.isReadableProdutoDocumentId
import com.example.data.model.isReadableRegistroDocumentId
import com.example.data.model.isReadableSetorDocumentId
import com.example.data.model.isValidIsoDate
import com.example.data.model.mesclarCategoriasDisponiveis
import com.example.data.model.normalizarTextoBusca
import com.example.data.model.normalizeSscc
import com.example.data.model.parseIsoDateParts
import com.example.data.model.resolveNextUniqueDocId
import com.example.data.model.resolverCategoriasPermitidasDoSetor
import com.example.data.model.sanitizeDocIdSlug
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.validarProdutoNoSetor
import com.example.data.scanner.ContinuousScanItem
import com.example.data.scanner.ScanQueueStatus
import com.example.data.scanner.ScannedPalletData
import com.example.data.scanner.mergeScannedPalletSources
import com.example.data.scanner.parseGs1Barcode
import com.example.data.scanner.parsePalletSheetFromOcrText
import com.example.data.export.ConsolidatedExportScope
import com.example.data.export.ConsolidatedRegistroEntry
import com.example.data.export.ExcelReportWriter
import com.example.data.export.ExportFormat
import com.example.data.export.WordReportWriter
import com.example.data.export.buildConsolidatedExportFileName
import com.example.data.export.buildExportFileName
import com.example.data.export.filtrarRegistrosParaConsolidado
import com.example.data.update.compareSemanticVersions
import com.example.data.update.formatFileSizePtBr
import com.example.data.update.isTrustedDownloadUrl
import com.example.data.update.parseGitHubRepoSlug
import com.example.ui.components.calcularDimensoesEnquadramentoScanner
import com.example.ui.components.calcularDimensoesEnquadramentoScanner
import com.example.ui.components.formatIsoDateToBr
import com.example.ui.components.utcMillisToIsoDate
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExampleUnitTest {

    private fun sampleResumos(): List<RegistroDiarioResumo> = listOf(
        RegistroDiarioResumo(
            registro = RegistroDiario(id = "r1", dataReferencia = "2026-11-15", turno = "1º Turno", setor = "Despaletização"),
            saidasCount = 2,
            retornosCount = 0,
        ),
        RegistroDiarioResumo(
            registro = RegistroDiario(id = "r2", dataReferencia = "2026-11-15", turno = "2º Turno", setor = "Encaixotamento"),
            saidasCount = 1,
            retornosCount = 1,
        ),
        RegistroDiarioResumo(
            registro = RegistroDiario(id = "r3", dataReferencia = "2026-11-16", turno = "1º Turno", setor = "Despaletização"),
            saidasCount = 0,
            retornosCount = 2,
        ),
        RegistroDiarioResumo(
            registro = RegistroDiario(id = "r4", dataReferencia = "2026-12-01", turno = "1º Turno", setor = "Encaixotamento"),
            saidasCount = 0,
            retornosCount = 0,
        ),
        RegistroDiarioResumo(
            registro = RegistroDiario(id = "r5", dataReferencia = "2025-11-10", turno = "2º Turno", setor = "Despaletização"),
            saidasCount = 3,
            retornosCount = 0,
        ),
    )

    @Test
    fun visualizarPorDia_ordenaCronologicamenteMaisRecentePrimeiro() {
        val dias = agruparPorDia(sampleResumos())
        assertEquals(listOf("2026-12-01", "2026-11-16", "2026-11-15", "2025-11-10"), dias.map { it.dataIso })
        val dia15 = dias.first { it.dataIso == "2026-11-15" }
        assertEquals("15 DE NOVEMBRO DE 2026", dia15.tituloFormatado)
        assertEquals(2, dia15.registros.size)
    }

    @Test
    fun visualizarPorSemana_iniciaNoDomingoETerminaNoSabado() {
        // 2026-11-12 is Thursday -> Week 46 (2026-11-08 Sun to 2026-11-14 Sat)
        val w46 = calcularIsoWeek("2026-11-12")
        assertEquals(46, w46.weekNumber)
        assertEquals("2026-11-08", w46.startIso)
        assertEquals("2026-11-14", w46.endIso)

        // 2026-11-15 is Sunday and 2026-11-16 is Monday -> both in Week 47 (2026-11-15 Sun to 2026-11-21 Sat)
        val w47Sun = calcularIsoWeek("2026-11-15")
        val w47Mon = calcularIsoWeek("2026-11-16")
        val w47Sat = calcularIsoWeek("2026-11-21")
        assertEquals(47, w47Sun.weekNumber)
        assertEquals("2026-11-15", w47Sun.startIso)
        assertEquals("2026-11-21", w47Sun.endIso)
        assertEquals(w47Sun, w47Mon)
        assertEquals(w47Sun, w47Sat)

        // Cross-year week consistency: 2025-12-28 (Sun) to 2026-01-03 (Sat)
        val w1Start = calcularIsoWeek("2025-12-28")
        val w1End = calcularIsoWeek("2026-01-03")
        assertEquals(w1Start, w1End)
        assertEquals("2025-12-28", w1Start.startIso)
        assertEquals("2026-01-03", w1Start.endIso)

        val semanas = agruparPorSemana(sampleResumos())
        assertTrue(semanas.any { it.weekInfo.weekNumber == 47 && it.intervalo == "15/11/2026 a 21/11/2026" })
    }

    @Test
    fun visualizarPorMesEAno_agrupamCorretamente() {
        val meses = agruparPorMes(sampleResumos())
        assertEquals(listOf("2026-12", "2026-11", "2025-11"), meses.map { it.key })
        assertEquals("NOVEMBRO DE 2026", meses[1].titulo)
        assertEquals(3, meses[1].registros.size)

        val anos = agruparPorAno(sampleResumos(), incluirMesesVazios = true)
        assertEquals(listOf(2026, 2025), anos.map { it.year })
        val ano2026 = anos.first { it.year == 2026 }
        assertEquals(12, ano2026.meses.size)
        val nov2026 = ano2026.meses.first { it.month == 11 }
        assertEquals(3, nov2026.totalRegistros)
        assertEquals(1, nov2026.semanas.size) // 2026-11-15 (Sun) and 2026-11-16 (Mon) share Week 47 (Sun-Sat)
        assertEquals(0, ano2026.meses.first { it.month == 1 }.totalRegistros)
    }

    @Test
    fun navegarEntrePeriodosECombinarFiltros_funcionaEmTodosOsModos() {
        val base = "2026-11-15"
        assertEquals("2026-11-14", deslocarDataPorPeriodo(base, PeriodoVisualizacao.DIA, -1))
        assertEquals("2026-11-22", deslocarDataPorPeriodo(base, PeriodoVisualizacao.SEMANA, 1))
        assertEquals("2026-12-15", deslocarDataPorPeriodo(base, PeriodoVisualizacao.MES, 1))
        assertEquals("2025-11-15", deslocarDataPorPeriodo(base, PeriodoVisualizacao.ANO, -1))

        val resumos = sampleResumos()
        // Filter: MÊS 2026-11 + Setor Encaixotamento + 2º Turno + Com retornos
        val filtrados = filtrarRegistrosComResumo(
            registros = resumos,
            filtro = FiltroRegistros(
                turno = "2º Turno",
                setor = "Encaixotamento",
                saidas = FiltroExistencia.COM,
                retornos = FiltroExistencia.COM,
            ),
            anchorIso = "2026-11-01",
            modo = PeriodoVisualizacao.MES,
            apenasPeriodoFocado = true,
        )
        assertEquals(listOf("r2"), filtrados.map { it.registro.id })

        // Filter: Specific date 2026-11-16 + Sem saídas + Com retornos
        val apenasDia16 = filtrarRegistrosComResumo(
            registros = resumos,
            filtro = FiltroRegistros(
                dataEspecificaIso = "2026-11-16",
                saidas = FiltroExistencia.SEM,
                retornos = FiltroExistencia.COM,
            ),
            anchorIso = "2026-11-01",
            modo = PeriodoVisualizacao.MES,
            apenasPeriodoFocado = true,
        )
        assertEquals(listOf("r3"), apenasDia16.map { it.registro.id })
    }

    @Test
    fun agruparMovimentacoesPorSkuELote_separaSkusEAgrupaLotesIguais() {
        val list = listOf(
            Movimentacao(
                id = "m1",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "12345",
                descricao = "Produto A",
                lote = "LO6-311",
                quantidade = 4500L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(1000L, 0),
            ),
            Movimentacao(
                id = "m2",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = " 12345 ",
                descricao = "Produto A",
                lote = "lo6-311",
                quantidade = 500L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(2000L, 0),
            ),
            Movimentacao(
                id = "m3",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "12345",
                descricao = "Produto A",
                lote = "LO6-312",
                quantidade = 3000L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(1500L, 0),
            ),
            Movimentacao(
                id = "m4",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "67890",
                descricao = "Produto B",
                lote = "LO6-311",
                quantidade = 2000L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(2500L, 0),
            ),
        )

        val grupos = agruparMovimentacoesPorSkuELote(list)
        assertEquals(2, grupos.size)

        val skuB = grupos.first { it.skuKey == "67890" }
        assertEquals(2000L, skuB.totalQuantidade)
        assertEquals(1L, skuB.totalPaletes)

        val skuA = grupos.first { it.skuKey == "12345" }
        assertEquals(8000L, skuA.totalQuantidade)
        assertEquals(3L, skuA.totalPaletes)
        assertEquals(2, skuA.lotes.size)
    }

    @Test
    fun filtrarSugestoesProdutos_buscaParcialPorSkuENomeOffline() {
        val catalogo = listOf(
            ProdutoCatalogo(id = "p1", sku = "12345", nomeItem = "Garrafa PET 500ml"),
            ProdutoCatalogo(id = "p2", sku = "67890", nomeItem = "Tampa Azul 28mm"),
            ProdutoCatalogo(id = "p3", sku = "12399", nomeItem = "Rótulo Adesivo"),
        )

        val porSku = filtrarSugestoesProdutos(catalogo, "123", porSku = true)
        assertEquals(listOf("12345", "12399"), porSku.map { it.sku })

        val porNome = filtrarSugestoesProdutos(catalogo, "tampa", porSku = false)
        assertEquals(listOf("67890"), porNome.map { it.sku })
    }

    @Test
    fun buscaInteligente_entendeSemAcentoMultipalavraEErrosDeDigitacao() {
        val catalogo = listOf(
            ProdutoCatalogo(id = "p1", sku = "10001", nomeItem = "Óleo de Soja 900ml"),
            ProdutoCatalogo(id = "p2", sku = "10002", nomeItem = "Óleo de Girassol 900ml"),
            ProdutoCatalogo(id = "p3", sku = "10003", nomeItem = "Açúcar Cristal 1kg"),
            ProdutoCatalogo(id = "p4", sku = "10004", nomeItem = "Feijão Carioca 1kg"),
        )

        assertEquals("oleo de soja 900ml", normalizarTextoBusca("Óleo de Soja  900ml"))

        // Sem acento: "oleo" -> "Óleo de Soja 900ml", "Óleo de Girassol 900ml"
        val semAcento = filtrarSugestoesProdutos(catalogo, "oleo", porSku = false)
        assertEquals(listOf("10002", "10001"), semAcento.map { it.sku })

        // Multi-palavra fora de sequência completa: "oleo soja" -> "Óleo de Soja 900ml"
        val multiPalavra = filtrarSugestoesProdutos(catalogo, "oleo soja", porSku = false)
        assertEquals(listOf("10001"), multiPalavra.map { it.sku })

        // Cedilha + acento: "acucar" -> "Açúcar Cristal 1kg"
        val cedilha = filtrarSugestoesProdutos(catalogo, "acucar", porSku = false)
        assertEquals(listOf("10003"), cedilha.map { it.sku })

        // Erro de digitação (transposição): "oloe" -> "Óleo ..."
        val erroTransposicao = filtrarSugestoesProdutos(catalogo, "oloe", porSku = false)
        assertTrue(erroTransposicao.any { it.sku == "10001" })

        // Erro de digitação (troca de letra): "asucar" -> "Açúcar Cristal 1kg"
        val erroLetra = filtrarSugestoesProdutos(catalogo, "asucar", porSku = false)
        assertEquals(listOf("10003"), erroLetra.map { it.sku })

        assertTrue(correspondeBuscaTexto("Câmara Fria", "camara"))
        assertTrue(correspondeBuscaTexto("Despaletização", "despaletizacao"))
    }

    @Test
    fun agruparMovimentacoesPorSkuELote_aceitaLoteOpcionalVazio() {
        val list = listOf(
            Movimentacao(
                id = "m1",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "99999",
                descricao = "Filme Stretch",
                lote = "",
                quantidade = 10L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(1000L, 0),
            ),
            Movimentacao(
                id = "m2",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "99999",
                descricao = "Filme Stretch",
                lote = "   ",
                quantidade = 15L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(2000L, 0),
            ),
            Movimentacao(
                id = "m3",
                registroDiarioId = "r1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "99999",
                descricao = "Filme Stretch",
                lote = "L-50",
                quantidade = 5L,
                numeroPaletes = 1L,
                lancadoEm = Timestamp(1500L, 0),
            ),
        )

        val grupos = agruparMovimentacoesPorSkuELote(list)
        assertEquals(1, grupos.size)
        val sku = grupos.first()
        assertEquals(30L, sku.totalQuantidade)
        assertEquals(3L, sku.totalPaletes)
        assertEquals(2, sku.lotes.size)

        val semLote = sku.lotes.first { it.semLote }
        assertEquals("", semLote.loteKey)
        assertEquals("Sem lote", semLote.loteDisplay)
        assertEquals(25L, semLote.totalQuantidade)
        assertEquals(2L, semLote.totalPaletes)
    }

    @Test
    fun filtrarPorContaEConstruirResumoContasConectadas_funcionaCorretamente() {
        val resumos = listOf(
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "r_alice_1",
                    userId = "uid_alice",
                    dataReferencia = "2026-11-15",
                    turno = "1º Turno",
                    setor = "Cozinha",
                    criadoPorNome = "Alice",
                    criadoPorEmail = "alice@crusoe.com",
                ),
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "r_bob_1",
                    userId = "uid_bob",
                    dataReferencia = "2026-11-16",
                    turno = "2º Turno",
                    setor = "Despaletização",
                ),
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "r_admin_1",
                    userId = "uid_admin",
                    dataReferencia = "2026-11-17",
                    turno = "1º Turno",
                    setor = "Encaixotamento",
                    criadoPorEmail = "henrysilva1707@gmail.com",
                ),
            ),
        )

        val apenasBob = filtrarRegistrosComResumo(
            registros = resumos,
            filtro = FiltroRegistros(),
            anchorIso = "2026-11-16",
            modo = PeriodoVisualizacao.DIA,
            apenasPeriodoFocado = false,
            isAdmin = true,
            contaUserId = "uid_bob",
        )
        assertEquals(listOf("r_bob_1"), apenasBob.map { it.registro.id })

        val todas = filtrarRegistrosComResumo(
            registros = resumos,
            filtro = FiltroRegistros(),
            anchorIso = "2026-11-16",
            modo = PeriodoVisualizacao.DIA,
            apenasPeriodoFocado = false,
            isAdmin = true,
            contaUserId = null,
        )
        assertEquals(3, todas.size)

        val contasDocs = listOf(
            ContaConectada(
                id = "uid_bob",
                userId = "uid_bob",
                nome = "Bob Oliveira",
                email = "bob@crusoe.com",
                cargo = CargoPermissao.USUARIO.code,
            ),
            ContaConectada(
                id = "uid_sem_reg",
                userId = "uid_sem_reg",
                nome = "Carla",
                email = "carla@crusoe.com",
                cargo = CargoPermissao.ADMIN.code,
            ),
        )
        val resumoContas = construirResumoContasConectadas(
            contas = contasDocs,
            registros = resumos,
            currentUserId = "uid_admin",
        )
        assertEquals(4, resumoContas.size)
        // Current user vem primeiro (henrysilva1707@gmail.com = DEV)
        assertEquals("uid_admin", resumoContas.first().userId)
        assertEquals(CargoPermissao.DEV, resumoContas.first().cargo)
        assertTrue(resumoContas.first().isDev)
        assertTrue(resumoContas.first().canManageOtherAccounts)
        assertTrue(resumoContas.first().isCurrentUser)
        // Bob aproveita metadados de ContaConectada e conta 1 registro
        val bob = resumoContas.first { it.userId == "uid_bob" }
        assertEquals("Bob Oliveira", bob.tituloDisplay)
        assertEquals("bob@crusoe.com", bob.subtituloDisplay)
        assertEquals(1, bob.registrosCount)
        assertEquals(CargoPermissao.USUARIO, bob.cargo)
        assertEquals("BO", bob.iniciais)
        // Carla aparece mesmo com 0 registros e com tag ADMIN atribuída
        val carla = resumoContas.first { it.userId == "uid_sem_reg" }
        assertEquals(0, carla.registrosCount)
        assertEquals(CargoPermissao.ADMIN, carla.cargo)
        assertTrue(carla.isAdmin)
        assertTrue(carla.canManageOtherAccounts)
    }

    @Test
    fun githubUpdateHelpers_normalizamSlugEComparamVersoesSemanticas() {
        assertEquals("henry/crusoe-foods", parseGitHubRepoSlug("henry/crusoe-foods"))
        assertEquals("henry/crusoe-foods", parseGitHubRepoSlug("https://github.com/henry/crusoe-foods"))
        assertEquals("henry/crusoe-foods", parseGitHubRepoSlug("https://github.com/henry/crusoe-foods.git"))
        assertEquals("henry/crusoe-foods", parseGitHubRepoSlug("https://github.com/henry/crusoe-foods/releases/latest"))
        assertEquals(null, parseGitHubRepoSlug("apenas-um-nome"))
        assertEquals(null, parseGitHubRepoSlug(""))

        assertTrue(compareSemanticVersions("1.0", "v1.0.1") < 0)
        assertTrue(compareSemanticVersions("1.2", "v1.10.0") < 0)
        assertEquals(0, compareSemanticVersions("1.2.0", "v1.2"))
        assertTrue(compareSemanticVersions("2.0", "v1.9.9") > 0)
        assertTrue(compareSemanticVersions("1.1.0-beta", "1.1.0") < 0)

        assertTrue(isTrustedDownloadUrl("https://github.com/henry/repo/releases/download/v1.1/app.apk"))
        assertTrue(isTrustedDownloadUrl("http://127.0.0.1:8080/app.apk"))
        assertTrue(isTrustedDownloadUrl("http://localhost:8080/app.apk"))
        assertEquals(false, isTrustedDownloadUrl("http://example.com/app.apk"))
        assertEquals(false, isTrustedDownloadUrl("javascript:alert(1)"))
        assertEquals("18,5 MB", formatFileSizePtBr((18.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun dateValidation_rejeitaDatasImpossiveisSemLancarExcecao() {
        assertEquals(false, isValidIsoDate("2026-02-31"))
        assertEquals(false, isValidIsoDate("2025-02-29"))
        assertEquals(false, isValidIsoDate("2026-13-01"))
        assertEquals(false, isValidIsoDate("2026-04-31"))
        assertEquals(null, parseIsoDateParts("2026-02-31"))

        assertTrue(isValidIsoDate("2024-02-29"))
        assertTrue(isValidIsoDate("2026-11-15"))

        // Fallback seguro ao passar data impossível para helpers de período
        val fallbackWeek = calcularIsoWeek("2026-02-31")
        assertTrue(fallbackWeek.isoYear in 1900..2999)
        assertEquals("2026-02-31", deslocarDataPorPeriodo("2026-02-31", PeriodoVisualizacao.DIA, 1))
    }

    @Test
    fun dateFormatting_convertsIsoAndUtcMillisCorrectly() {
        assertEquals("15/11/2026", formatIsoDateToBr("2026-11-15"))
        assertEquals("2026-11-15", utcMillisToIsoDate(1794700800000L))
    }

    @Test
    fun chaveUnicaPalete_soBloqueiaQuandoDescricaoLoteENumeroOrdemForemTodosIguais() {
        val existente = Movimentacao(
            id = "m_orig",
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            numeroOrdem = "18",
            quantidade = 6300L,
            numeroPaletes = 1L,
        )
        val lista = listOf(existente)

        // Os 3 campos iguais (mesmo variando caixa/acento/espaço) -> encontra duplicado
        val duplicado = encontrarMovimentacaoDuplicadaPorChavePalete(
            existentes = lista,
            descricao = "  cp ro-170  at sólido óleo ",
            lote = "lo6-272",
            numeroOrdem = " 18 ",
        )
        assertEquals("m_orig", duplicado?.id)

        // Apenas nº de ordem diferente -> permitido
        assertEquals(
            null,
            encontrarMovimentacaoDuplicadaPorChavePalete(
                existentes = lista,
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                numeroOrdem = "19",
            )
        )

        // Apenas lote diferente -> permitido
        assertEquals(
            null,
            encontrarMovimentacaoDuplicadaPorChavePalete(
                existentes = lista,
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-999",
                numeroOrdem = "18",
            )
        )

        // Apenas descrição diferente -> permitido
        assertEquals(
            null,
            encontrarMovimentacaoDuplicadaPorChavePalete(
                existentes = lista,
                descricao = "CP RO-170 AT NATURAL",
                lote = "LO6-272",
                numeroOrdem = "18",
            )
        )

        // Nº de ordem vazio não bloqueia falsamente lançamentos manuais
        assertEquals(
            null,
            encontrarMovimentacaoDuplicadaPorChavePalete(
                existentes = lista,
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                numeroOrdem = "",
            )
        )
    }

    @Test
    fun excelReportWriter_geraPlanilhaOoxmlValidaEFormatada() {
        val reg = RegistroDiario(
            id = "reg_1",
            dataReferencia = "2026-12-10",
            turno = "1º Turno",
            setor = "Extrusão & Corte",
            criadoPorNome = "Henry Silva",
        )
        val movs = listOf(
            Movimentacao(
                id = "m1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
                materiaPrima = "LI607221",
                numeroPrensa = "01",
                numeroOrdem = "18",
                dataFabricacao = "29.09.2026",
                horaCriacao = "18:38:10",
                paleteMp = "2603380-2642546-003",
                sscc = "378989431633758378",
            ),
            Movimentacao(
                id = "m1b",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 3700L,
                numeroPaletes = 1L,
                numeroOrdem = "19",
            ),
            Movimentacao(
                id = "m2",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-273",
                quantidade = 5000L,
                numeroPaletes = 1L,
                numeroOrdem = "20",
            ),
            Movimentacao(
                id = "m3",
                tipo = TipoMovimentacao.RETORNO.code,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 300L,
                numeroPaletes = 1L,
            ),
        )

        val bytes = ExcelReportWriter.generate(reg, movs)
        val entries = unzipXmlEntries(bytes)

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet3.xml"))

        entries.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }.forEach { (_, xml) ->
            assertValidXml(xml)
        }

        val workbook = entries.getValue("xl/workbook.xml")
        assertTrue(workbook.contains("Relatório Geral"))
        assertTrue(workbook.contains("Resumo por SKU e Lote"))
        assertTrue(workbook.contains("Totais por Produto"))

        val sheet1 = entries.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet1.contains("CRUSOÉ FOODS"))
        assertTrue(sheet1.contains("2600040"))
        assertTrue(sheet1.contains("CP RO-170 AT SOLIDO OLEO"))
        assertTrue(sheet1.contains("378989431633758378"))
        assertTrue(sheet1.contains("SUMIF(A8:A11,&quot;SAÍDA&quot;,F8:F11)"))
        assertTrue(sheet1.contains("TOTAL DE SAÍDAS"))
        assertTrue(sheet1.contains("TOTAL DE RETORNOS"))
        assertTrue(!sheet1.contains("SALDO LÍQUIDO"))
        assertTrue(sheet1.contains("<autoFilter"))

        val sheet2 = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(sheet2.contains("LO6-272"))
        assertTrue(sheet2.contains("LO6-273"))
        assertTrue(sheet2.contains("<v>10000</v>")) // Total do lote LO6-272 nas saídas (6300 + 3700)
        assertTrue(sheet2.contains("<v>5000</v>"))  // Total do lote LO6-273 nas saídas
        assertTrue(sheet2.contains("SUBTOTAL SKU 2600040"))
        assertTrue(sheet2.contains("<v>15000</v>")) // Total SKU 2600040 saídas
        assertTrue(sheet2.contains("TOTAL DE SAÍDAS"))
        assertTrue(sheet2.contains("TOTAL DE RETORNOS"))
        assertTrue(!sheet2.contains(">Lançamentos<"))
        assertTrue(!sheet2.contains("SALDO LÍQUIDO"))

        val sheet3 = entries.getValue("xl/worksheets/sheet3.xml")
        assertTrue(sheet3.contains("TOTAIS POR PRODUTO (SKU)"))
        assertTrue(sheet3.contains("<v>15000</v>")) // Total saídas SKU 2600040
        assertTrue(sheet3.contains("<v>300</v>"))   // Total retornos SKU 2600040
        assertTrue(sheet3.contains("LO6-272, LO6-273"))
        assertTrue(sheet3.contains("TOTAL GERAL (1 produto(s))"))
        assertTrue(!sheet3.contains("Saldo Líquido"))
    }

    @Test
    fun wordReportWriter_geraDocumentoDocxValidoComTodasAsSecoes() {
        val reg = RegistroDiario(
            id = "reg_1",
            dataReferencia = "2026-12-10",
            turno = "2º Turno",
            setor = "Cozinha",
            criadoPorNome = "Henry Silva",
        )
        val movs = listOf(
            Movimentacao(
                id = "m1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
                numeroOrdem = "18",
            ),
            Movimentacao(
                id = "m2",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-273",
                quantidade = 2700L,
                numeroPaletes = 1L,
                numeroOrdem = "19",
            ),
        )

        val bytes = WordReportWriter.generate(reg, movs)
        val entries = unzipXmlEntries(bytes)

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("word/_rels/document.xml.rels"))
        assertTrue(entries.containsKey("word/styles.xml"))
        assertTrue(entries.containsKey("word/document.xml"))

        entries.forEach { (_, xml) -> assertValidXml(xml) }

        val doc = entries.getValue("word/document.xml")
        assertTrue(doc.contains("CRUSOÉ FOODS"))
        assertTrue(doc.contains("TOTAIS POR PRODUTO (SKU)"))
        assertTrue(doc.contains("RESUMO POR PRODUTO (SKU) E LOTE — SAÍDAS"))
        assertTrue(doc.contains("SUBTOTAL SKU 2600040"))
        assertTrue(doc.contains("9.000 un"))
        assertTrue(doc.contains("6.300 un"))
        assertTrue(doc.contains("2.700 un"))
        assertTrue(doc.contains("SAÍDAS REGISTRADAS"))
        assertTrue(doc.contains("RETORNOS REGISTRADOS"))
        assertTrue(doc.contains("Nenhum retorno registrado neste dia."))
        assertTrue(doc.contains("2600040"))
        assertTrue(!doc.contains("Saldo Líquido"))
        assertTrue(!doc.contains(">Lançamentos<"))
    }

    @Test
    fun buildExportFileName_sanitizaCaracteresEspeciaisEExtensao() {
        val reg = RegistroDiario(
            id = "r1",
            dataReferencia = "2026-12-10",
            turno = "1º Turno",
            setor = "Despaletização / Área 2",
        )
        assertEquals(
            "Relatorio_2026-12-10_1o_Turno_Despaletizacao_Area_2.xlsx",
            buildExportFileName(reg, ExportFormat.EXCEL),
        )
        assertEquals(
            "Relatorio_2026-12-10_1o_Turno_Despaletizacao_Area_2.docx",
            buildExportFileName(reg, ExportFormat.WORD),
        )
    }

    private fun unzipXmlEntries(bytes: ByteArray): Map<String, String> {
        val map = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                map[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
            }
        }
        return map
    }

    private fun assertValidXml(xml: String) {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun parseGs1Barcode_extraiSsccEGs1ComESemParenteses() {
        val simples = parseGs1Barcode("(00)378989431633758378", "GS1-128")
        assertEquals("378989431633758378", simples?.sscc)
        assertEquals("(00)378989431633758378", simples?.displayCode)
        assertTrue(simples?.isGs1Format == true)

        val completoParen = parseGs1Barcode(
            "(241)2600040(10)LO6-272(37)6300(00)378989431633758378(11)260929",
            "GS1-128",
        )
        assertEquals("378989431633758378", completoParen?.sscc)
        assertEquals("2600040", completoParen?.referencia)
        assertEquals("LO6-272", completoParen?.lote)
        assertEquals(6300L, completoParen?.quantidade)
        assertEquals("29.09.2026", completoParen?.dataFabricacao)

        val rawFnc1 = parseGs1Barcode(
            "]C10037898943163375837810LO6-272\u001D376300",
            "GS1-128",
        )
        assertEquals("378989431633758378", rawFnc1?.sscc)
        assertEquals("LO6-272", rawFnc1?.lote)
        assertEquals(6300L, rawFnc1?.quantidade)

        val plain20 = parseGs1Barcode("00378989431633758378", "GS1-128")
        assertEquals("378989431633758378", plain20?.sscc)
        assertEquals("(00)378989431633758378", plain20?.displayCode)
    }

    @Test
    fun parsePalletSheetFromOcrText_extraiCamposOfflineECompletaComCatalogoEBarcode() {
        val ocrTexto = """
            REFERENCIA
            2600040
            LOTE: LO6-272
            CANTIDAD: 6.300 UN
            MP: LI607221
            Nº PRENSA: 01
            Nº ORDEN: 18
            FECHA DE FABRICACION: 29.09.2026
            HORA DE CREACIÓN: 18:38:10
            PAL. MP: 2603380-2642546-003
        """.trimIndent()

        val catalogo = listOf(
            ProdutoCatalogo(id = "prod_1", sku = "2600040", nomeItem = "CP RO-170 AT SOLIDO OLEO")
        )
        val barcode = parseGs1Barcode("(00)378989431633758378", "GS1-128")

        val parsed = parsePalletSheetFromOcrText(
            rawText = ocrTexto,
            preDetectedBarcode = barcode,
            catalogoProdutos = catalogo,
        )

        assertEquals("2600040", parsed.referencia)
        assertEquals("CP RO-170 AT SOLIDO OLEO", parsed.descricao)
        assertEquals("LO6-272", parsed.lote)
        assertEquals(6300L, parsed.quantidade)
        assertEquals("LI607221", parsed.palletDetails.materiaPrima)
        assertEquals("01", parsed.palletDetails.numeroPrensa)
        assertEquals("18", parsed.palletDetails.numeroOrdem)
        assertEquals("29.09.2026", parsed.palletDetails.dataFabricacao)
        assertEquals("18:38:10", parsed.palletDetails.horaCriacao)
        assertEquals("2603380-2642546-003", parsed.palletDetails.paleteMp)
        assertEquals("378989431633758378", parsed.palletDetails.sscc)
        assertEquals("(00)378989431633758378", parsed.palletDetails.codigoBarras)
        assertTrue(parsed.hasRequiredFields())
    }

    @Test
    fun ssccDuplicadoERetorno_bloqueiaMesmoTipoEPermiteRetornoComAutoPreenchimento() {
        assertEquals("378989431633758378", normalizeSscc("(00) 378989431633758378"))
        assertEquals("378989431633758378", normalizeSscc("00378989431633758378"))

        val saidaExistente = Movimentacao(
            id = "m_saida_1",
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            numeroOrdem = "18",
            sscc = "378989431633758378",
        )
        val existentes = listOf(saidaExistente)

        // Mesma aba (SAIDA) + mesmo SSCC -> bloqueia duplicado
        val dupSaida = encontrarMovimentacaoDuplicadaParaLancamento(
            existentes = existentes,
            tipo = TipoMovimentacao.SAIDA,
            descricao = "",
            lote = "",
            numeroOrdem = "",
            sscc = "(00)378989431633758378",
        )
        assertEquals("m_saida_1", dupSaida?.id)

        // Aba RETORNO + mesmo SSCC que já saiu -> NÃO é duplicado (permite retorno)
        val dupRetorno = encontrarMovimentacaoDuplicadaParaLancamento(
            existentes = existentes,
            tipo = TipoMovimentacao.RETORNO,
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            numeroOrdem = "18",
            sscc = "378989431633758378",
        )
        assertEquals(null, dupRetorno)

        // Busca de palete conhecido para auto-preencher retorno offline
        val encontradoParaRetorno = encontrarPaleteConhecidoPorSscc(
            existentes = existentes,
            sscc = "(00)378989431633758378",
            preferenciaTipoOpostoDe = TipoMovimentacao.RETORNO,
        )
        assertEquals("m_saida_1", encontradoParaRetorno?.id)
    }

    @Test
    fun continuousScanItem_validaCamposObrigatoriosEConverteParaMovimentacao() {
        val incompleto = ContinuousScanItem(
            localId = "tmp_1",
            tipo = TipoMovimentacao.SAIDA,
            sku = "2600040",
            descricao = "",
            quantidade = 0L,
        )
        assertEquals(false, incompleto.isValidForSave)

        val completo = ContinuousScanItem(
            localId = "tmp_2",
            tipo = TipoMovimentacao.RETORNO,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            produtoId = "prod_1",
            palletDetails = com.example.data.model.PalletDetails(
                numeroOrdem = "18",
                sscc = "378989431633758378",
            ),
            matchedBySscc = true,
        )
        assertTrue(completo.isValidForSave)
        val mov = completo.toMovimentacao()
        assertEquals("tmp_2", mov.id)
        assertEquals(TipoMovimentacao.RETORNO.code, mov.tipo)
        assertEquals("2600040", mov.sku)
        assertEquals("378989431633758378", mov.sscc)
    }

    @Test
    fun excelReportWriter_consolidado_geraQuatroAbasComSetoresTurnosETotais() {
        val reg1 = RegistroDiario(
            id = "r_dia_1",
            userId = "u1",
            dataReferencia = "2026-12-10",
            turno = "1º Turno",
            setor = "Cozinha",
            criadoPorNome = "Ana",
        )
        val reg2 = RegistroDiario(
            id = "r_dia_2",
            userId = "u2",
            dataReferencia = "2026-12-11",
            turno = "2º Turno",
            setor = "Embalagem",
            criadoPorNome = "Carlos",
        )
        val entries = listOf(
            ConsolidatedRegistroEntry(
                registro = reg1,
                movimentacoes = listOf(
                    Movimentacao(
                        id = "m1",
                        tipo = TipoMovimentacao.SAIDA.code,
                        sku = "2600040",
                        descricao = "CP RO-170 AT SOLIDO OLEO",
                        lote = "LO6-272",
                        quantidade = 6000L,
                        numeroPaletes = 2L,
                    ),
                ),
            ),
            ConsolidatedRegistroEntry(
                registro = reg2,
                movimentacoes = listOf(
                    Movimentacao(
                        id = "m2",
                        tipo = TipoMovimentacao.SAIDA.code,
                        sku = "2600040",
                        descricao = "CP RO-170 AT SOLIDO OLEO",
                        lote = "LO6-272",
                        quantidade = 4000L,
                        numeroPaletes = 1L,
                    ),
                    Movimentacao(
                        id = "m3",
                        tipo = TipoMovimentacao.RETORNO.code,
                        sku = "2600055",
                        descricao = "ATUM RALADO OLEO",
                        lote = "LR6-010",
                        quantidade = 500L,
                        numeroPaletes = 1L,
                    ),
                ),
            ),
        )

        val bytes = ExcelReportWriter.generateConsolidated(
            scope = ConsolidatedExportScope.SEMANA,
            anchorDateIso = "2026-12-10",
            entries = entries,
            contaEscopoLabel = "Todas as contas",
        )
        val entriesMap = unzipXmlEntries(bytes)

        assertTrue(entriesMap.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entriesMap.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entriesMap.containsKey("xl/worksheets/sheet3.xml"))
        assertTrue(entriesMap.containsKey("xl/worksheets/sheet4.xml"))
        entriesMap.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }.forEach { (_, xml) ->
            assertValidXml(xml)
        }

        val contentTypes = entriesMap.getValue("[Content_Types].xml")
        assertTrue(contentTypes.contains("/xl/worksheets/sheet4.xml"))

        val workbook = entriesMap.getValue("xl/workbook.xml")
        assertTrue(workbook.contains("Relatório Geral"))
        assertTrue(workbook.contains("Resumo por Setor e Turno"))
        assertTrue(workbook.contains("Resumo por SKU e Lote"))
        assertTrue(workbook.contains("Totais por Produto"))

        val sheet1 = entriesMap.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet1.contains("RELATÓRIO CONSOLIDADO DA SEMANA"))
        assertTrue(sheet1.contains("Cozinha"))
        assertTrue(sheet1.contains("Embalagem"))
        assertTrue(sheet1.contains("SUMIF(A8:A10,&quot;SAÍDA&quot;,I8:I10)"))
        assertTrue(sheet1.contains("<v>10000</v>"))
        assertTrue(sheet1.contains("<v>500</v>"))

        val sheet2 = entriesMap.getValue("xl/worksheets/sheet2.xml")
        assertTrue(sheet2.contains("RESUMO POR SETOR E TURNO"))
        assertTrue(sheet2.contains("TOTAL GERAL (2 registro(s))"))
        assertTrue(sheet2.contains("SUM(F5:F6)"))

        val sheet3 = entriesMap.getValue("xl/worksheets/sheet3.xml")
        assertTrue(sheet3.contains("SUBTOTAL SKU 2600040"))
        assertTrue(sheet3.contains("<v>10000</v>"))

        val sheet4 = entriesMap.getValue("xl/worksheets/sheet4.xml")
        assertTrue(sheet4.contains("TOTAL GERAL (2 produto(s))"))
    }

    @Test
    fun consolidatedExportScope_filtraPorDiaSemanaMesENomeiaArquivos() {
        val list = listOf(
            RegistroDiarioResumo(
                registro = RegistroDiario(id = "r_dia_1", userId = "u1", dataReferencia = "2026-11-15", turno = "1º Turno", setor = "Cozinha"),
                saidasCount = 2,
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(id = "r_dia_2", userId = "u2", dataReferencia = "2026-11-15", turno = "2º Turno", setor = "Embalagem"),
                saidasCount = 1,
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(id = "r_sem", userId = "u1", dataReferencia = "2026-11-12", turno = "1º Turno", setor = "Estufa"),
                saidasCount = 1,
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(id = "r_mes", userId = "u1", dataReferencia = "2026-11-20", turno = "1º Turno", setor = "Autoclave"),
                saidasCount = 1,
            ),
        )

        val diaTodos = filtrarRegistrosParaConsolidado(list, ConsolidatedExportScope.DIA, "2026-11-15", null)
        assertEquals(listOf("r_dia_1", "r_dia_2"), diaTodos.map { it.registro.id })

        val diaSoU1 = filtrarRegistrosParaConsolidado(list, ConsolidatedExportScope.DIA, "2026-11-15", "u1")
        assertEquals(listOf("r_dia_1"), diaSoU1.map { it.registro.id })

        val semanaTodos = filtrarRegistrosParaConsolidado(list, ConsolidatedExportScope.SEMANA, "2026-11-15", null)
        // Semana de 2026-11-15 (Dom) a 2026-11-21 (Sab) inclui r_dia_1, r_dia_2 (15/11) e r_mes (20/11); exclui r_sem (12/11)
        assertEquals(listOf("r_dia_1", "r_dia_2", "r_mes"), semanaTodos.map { it.registro.id })

        val mesTodos = filtrarRegistrosParaConsolidado(list, ConsolidatedExportScope.MES, "2026-11-15", null)
        assertEquals(listOf("r_sem", "r_dia_1", "r_dia_2", "r_mes"), mesTodos.map { it.registro.id })

        assertEquals(
            "Consolidado_Dia_2026-11-15.xlsx",
            buildConsolidatedExportFileName(ConsolidatedExportScope.DIA, "2026-11-15"),
        )
        assertEquals(
            "Consolidado_2026-W47.xlsx",
            buildConsolidatedExportFileName(ConsolidatedExportScope.SEMANA, "2026-11-15"),
        )
        assertEquals(
            "Consolidado_Mes_2026-11.xlsx",
            buildConsolidatedExportFileName(ConsolidatedExportScope.MES, "2026-11-15"),
        )
    }

    @Test
    fun buildPalletUniqueDocumentId_geraIdDeterministicoESeguroParaSsccEChavePalete() {
        val idSsccA = buildPalletUniqueDocumentId(
            tipo = TipoMovimentacao.SAIDA,
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            palletDetails = PalletDetails(sscc = "(00) 378989431633758378", numeroOrdem = "18"),
        )
        val idSsccB = buildPalletUniqueDocumentId(
            tipo = TipoMovimentacao.SAIDA,
            descricao = "Outro",
            lote = "Outro",
            palletDetails = PalletDetails(codigoBarras = "00378989431633758378"),
        )
        assertEquals("pal_sscc_SAIDA_378989431633758378", idSsccA)
        assertEquals(idSsccA, idSsccB)

        val idRetorno = buildPalletUniqueDocumentId(
            tipo = TipoMovimentacao.RETORNO,
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            palletDetails = PalletDetails(sscc = "378989431633758378"),
        )
        assertEquals("pal_sscc_RETORNO_378989431633758378", idRetorno)
        assertTrue(idSsccA != idRetorno)

        val idChave1 = buildPalletUniqueDocumentId(
            tipo = TipoMovimentacao.SAIDA,
            descricao = "  cp ro-170  at sólido óleo ",
            lote = "lo6-272",
            palletDetails = PalletDetails(numeroOrdem = " 18 "),
        )
        val idChave2 = buildPalletUniqueDocumentId(
            tipo = TipoMovimentacao.SAIDA,
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            palletDetails = PalletDetails(numeroOrdem = "18"),
        )
        assertTrue(idChave1 != null && idChave1.startsWith("pal_key_SAIDA_"))
        assertEquals(idChave1, idChave2)
        assertTrue(idChave1!!.matches(Regex("^[a-zA-Z0-9_\\-]+$")))

        val idSemOrdem = buildPalletUniqueDocumentId(
            tipo = TipoMovimentacao.SAIDA,
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            palletDetails = PalletDetails(),
        )
        assertEquals(null, idSemOrdem)
    }

    @Test
    fun firestoreDocIds_geraIdsLegiveisPorTipoESanitizaAcentos() {
        assertEquals(
            "cozinha_1-turno_2026-12-13",
            buildRegistroBaseDocumentId("Cozinha", "1º Turno", "2026-12-13"),
        )
        assertEquals(
            "despaletizacao-area-2_2-turno_2026-12-14",
            buildRegistroBaseDocumentId("Despaletização / Área 2", "2º Turno", "2026-12-14"),
        )
        assertEquals(
            "sku_2600040_cp-ro-170-at-solido-oleo",
            buildProdutoBaseDocumentId("2600040", "CP RO-170 AT Sólido Óleo"),
        )
        assertEquals(
            "setor_expedicao-norte",
            buildSetorBaseDocumentId("Expedição Norte"),
        )
        assertEquals(
            "padrao_despaletizacao",
            buildDefaultSetorDocumentId("Despaletização"),
        )
        assertEquals(
            "saida_sku-2600040_lo6-272",
            buildMovimentacaoReadableBaseId(TipoMovimentacao.SAIDA, "2600040", "LO6-272"),
        )
        assertEquals(
            "retorno_sku-2600055_sem-lote",
            buildMovimentacaoReadableBaseId(TipoMovimentacao.RETORNO, "2600055", ""),
        )
        assertEquals("item", sanitizeDocIdSlug("   @@@   "))
    }

    @Test
    fun firestoreDocIds_resolveColisoesComSufixoNumericoEDetectaLegado() {
        val used = mutableSetOf("cozinha_1-turno_2026-12-13")
        val second = resolveNextUniqueDocId("cozinha_1-turno_2026-12-13", used)
        val third = resolveNextUniqueDocId("cozinha_1-turno_2026-12-13", used)
        assertEquals("cozinha_1-turno_2026-12-13_2", second)
        assertEquals("cozinha_1-turno_2026-12-13_3", third)

        assertTrue(isReadableRegistroDocumentId("cozinha_1-turno_2026-12-13"))
        assertTrue(isReadableRegistroDocumentId("cozinha_1-turno_2026-12-13_2"))
        assertTrue(!isReadableRegistroDocumentId("x9KzP2mQaL8vN1wR4tYb"))

        assertTrue(isReadableProdutoDocumentId("sku_2600040_cp-ro-170"))
        assertTrue(!isReadableProdutoDocumentId("AbCdEfGhIjKlMnOpQrSt"))

        assertTrue(isReadableSetorDocumentId("setor_expedicao"))
        assertTrue(isReadableSetorDocumentId("padrao_cozinha"))
        assertTrue(!isReadableSetorDocumentId("ZxCvBnM1234567890"))

        assertTrue(isReadableMovimentacaoDocumentId("saida_sku-2600040_lo6-272"))
        assertTrue(isReadableMovimentacaoDocumentId("pal_sscc_SAIDA_378989431633758378"))
        assertTrue(isReadableMovimentacaoDocumentId("pal_key_SAIDA_cp-ro-170_lo6-272_ord-18_0123456789abcdef"))
        assertTrue(!isReadableMovimentacaoDocumentId("pal_key_SAIDA_0123456789abcdef0123456789abcdef"))
        assertTrue(!isReadableMovimentacaoDocumentId("fG7hJ8kL9mN0pQ1rS2tU"))
    }

    @Test
    fun calcularDimensoesEnquadramentoScanner_emPaisagemMantemQuadradoSemDeformacao() {
        val (wLand, hLand) = calcularDimensoesEnquadramentoScanner(
            widthPx = 1150f,
            heightPx = 720f,
            isLandscape = true,
            maxPortraitWidthPx = 1040f,
            minPortraitHeightPx = 176f,
        )
        assertEquals(wLand, hLand, 0.01f)
        assertEquals(720f * 0.86f, wLand, 0.01f)

        val (wNarrowLand, hNarrowLand) = calcularDimensoesEnquadramentoScanner(
            widthPx = 600f,
            heightPx = 900f,
            isLandscape = true,
            maxPortraitWidthPx = 1040f,
            minPortraitHeightPx = 176f,
        )
        assertEquals(wNarrowLand, hNarrowLand, 0.01f)
        assertEquals(600f * 0.86f, wNarrowLand, 0.01f)
    }

    @Test
    fun parsePalletSheetFromOcrText_multicolunaExtraiReferenciaLoteQuantidadeEOrdem() {
        val multiColumnOcr = """
            CRUSOE FOODS LTDA
            REFERENCIA: 2600040   LOTE: LO6-311
            CANTIDAD: 6.300 UN    Nº ORDEN: 24
            DESCRIPCION: CP RO-170 AT SOLIDO OLEO
            MP: LI607221   PAL. MP: 2603380-2642546-003
            Nº PRENSA: 03
            FECHA DE FABRICACION: 29.09.2026   HORA DE CREACION: 18:38:10
        """.trimIndent()

        val parsed = parsePalletSheetFromOcrText(multiColumnOcr)
        assertEquals("2600040", parsed.referencia)
        assertEquals("LO6-311", parsed.lote)
        assertEquals(6300L, parsed.quantidade)
        assertEquals("24", parsed.palletDetails.numeroOrdem)
        assertEquals("LI607221", parsed.palletDetails.materiaPrima)
        assertEquals("2603380-2642546-003", parsed.palletDetails.paleteMp)
        assertEquals("29.09.2026", parsed.palletDetails.dataFabricacao)
        assertEquals("18:38:10", parsed.palletDetails.horaCriacao)
        assertTrue(parsed.hasRequiredFields())
    }

    @Test
    fun mergeScannedPalletSources_fundeIaOcrGs1CatalogoEPadronizaPrensa01() {
        val aiPartial = ScannedPalletData(
            referencia = "2600040",
            lote = "",
            descricao = "",
            quantidade = 0L,
            palletDetails = PalletDetails(
                numeroPrensa = "02",
                numeroOrdem = "",
            ),
        )
        val ocrSecondary = ScannedPalletData(
            referencia = "2600040",
            lote = "LO6-272",
            descricao = "",
            quantidade = 6300L,
            palletDetails = PalletDetails(
                materiaPrima = "LI607221",
                numeroPrensa = "03",
                numeroOrdem = "18",
            ),
        )
        val gs1 = parseGs1Barcode("(00)378989431633758378", "GS1-128")
        val catalogo = listOf(
            ProdutoCatalogo(id = "prod_1", sku = "2600040", nomeItem = "CP RO-170 AT SOLIDO OLEO")
        )

        val merged = mergeScannedPalletSources(
            primary = aiPartial,
            secondary = ocrSecondary,
            barcode = gs1,
            catalogoProdutos = catalogo,
            defaultNumeroPrensa = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA,
        )

        assertEquals("2600040", merged.referencia)
        assertEquals("CP RO-170 AT SOLIDO OLEO", merged.descricao)
        assertEquals("LO6-272", merged.lote)
        assertEquals(6300L, merged.quantidade)
        assertEquals("18", merged.palletDetails.numeroOrdem)
        assertEquals("LI607221", merged.palletDetails.materiaPrima)
        assertEquals("01", merged.palletDetails.numeroPrensa)
        assertEquals("378989431633758378", merged.palletDetails.sscc)
    }

    @Test
    fun continuousScanItem_bloqueiaConfirmacaoEnquantoEstiverEmAnaliseOuComErro() {
        val analyzing = ContinuousScanItem(
            localId = "bg_1",
            tipo = TipoMovimentacao.SAIDA,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            status = ScanQueueStatus.ANALYZING,
        )
        assertTrue(analyzing.isAnalyzing)
        assertEquals(false, analyzing.isValidForSave)
        assertEquals("01", analyzing.palletDetails.numeroPrensa)

        val errored = analyzing.copy(
            status = ScanQueueStatus.ERROR,
            analysisError = "Falha de leitura",
        )
        assertEquals(false, errored.isAnalyzing)
        assertEquals(false, errored.isValidForSave)

        val ready = analyzing.copy(status = ScanQueueStatus.READY)
        assertEquals(false, ready.isAnalyzing)
        assertTrue(ready.isValidForSave)
    }

    @Test
    fun extracaoOrdemEMp_naoCopiaMateriaPrimaParaNumeroOrdemQuandoOrdenEstiverEmBranco() {
        val ocrMesmaLinha = """
            REFERENCIA: 2600181
            DESCRIPCION: CP RO-170 AT SOL SOJA L. GLUTEN
            LOTE: L06-337
            CANTIDAD: 5.880 UN
            MP: LI611302   Nº ORDEN:
            FECHA DE FABRICACION: 29.09.2026
        """.trimIndent()

        val parsedMesmaLinha = parsePalletSheetFromOcrText(ocrMesmaLinha)
        assertEquals("LI611302", parsedMesmaLinha.palletDetails.materiaPrima)
        assertEquals("", parsedMesmaLinha.palletDetails.numeroOrdem)

        val ocrOrdemVaziaAcimaDeMp = """
            REFERENCIA: 2600181
            LOTE: L06-337
            CANTIDAD: 5.880 UN
            Nº ORDEN:
            MP: LI611302
        """.trimIndent()

        val parsedOrdemAcima = parsePalletSheetFromOcrText(ocrOrdemVaziaAcimaDeMp)
        assertEquals("LI611302", parsedOrdemAcima.palletDetails.materiaPrima)
        assertEquals("", parsedOrdemAcima.palletDetails.numeroOrdem)

        val merged = mergeScannedPalletSources(
            primary = ScannedPalletData(
                referencia = "2600181",
                lote = "L06-337",
                quantidade = 5880L,
                palletDetails = PalletDetails(
                    materiaPrima = "LI611302",
                    numeroOrdem = "li611302",
                ),
            ),
            secondary = ScannedPalletData(
                palletDetails = PalletDetails(
                    materiaPrima = "LI611302",
                    numeroOrdem = "LI611302",
                ),
            ),
        )
        assertEquals("LI611302", merged.palletDetails.materiaPrima)
        assertEquals("", merged.palletDetails.numeroOrdem)
    }

    @Test
    fun estoqueCaixas_agrupaPorSkuCalculaTotaisEPlanoDeBaixaFifoERuaPreferida() {
        val ruaA = RuaEstoque(id = "rua_a", nome = "Rua A")
        val ruaB = RuaEstoque(id = "rua_b", nome = "Rua B")

        val cxA1 = CaixaEstoque(
            id = "c1",
            ruaId = "rua_a",
            sku = "2600040",
            descricao = "Caixa 170g",
            lote = "L01",
            quantidade = 500L,
            numeroPaletes = 1L,
            lancadoEm = Timestamp(1000L, 0),
        )
        val cxA2 = CaixaEstoque(
            id = "c2",
            ruaId = "rua_a",
            sku = "2600040",
            descricao = "Caixa 170g",
            lote = "L02",
            quantidade = 300L,
            numeroPaletes = 1L,
            lancadoEm = Timestamp(2000L, 0),
        )
        val cxB1 = CaixaEstoque(
            id = "c3",
            ruaId = "rua_b",
            sku = "2600040",
            descricao = "Caixa 170g",
            lote = "L03",
            quantidade = 400L,
            numeroPaletes = 1L,
            lancadoEm = Timestamp(1500L, 0),
        )
        val cxB2 = CaixaEstoque(
            id = "c4",
            ruaId = "rua_b",
            sku = "9999999",
            descricao = "Caixa Especial",
            quantidade = 250L,
            numeroPaletes = 1L,
            lancadoEm = Timestamp(1800L, 0),
        )

        val resumoA = construirRuaEstoqueResumo(ruaA, listOf(cxA1, cxA2))
        val resumoB = construirRuaEstoqueResumo(ruaB, listOf(cxB1, cxB2))

        assertEquals(800L, resumoA.totalQuantidade)
        assertEquals(2L, resumoA.totalPaletes)
        assertEquals(1, resumoA.totalSkusDistintos)

        val estoquePorSku = calcularEstoqueCaixasPorSku(listOf(resumoA, resumoB))
        assertEquals(1200L, estoquePorSku["2600040"])
        assertEquals(250L, estoquePorSku["9999999"])

        assertEquals(listOf("rua_b"), filtrarRuasEstoque(listOf(resumoA, resumoB), "9999999").map { it.rua.id })
        assertEquals(1, filtrarCaixasSkuPorBusca(resumoB.skusAgrupados, "L03").size)

        // Baixa FIFO automática (c1 @1000 = 500, c3 @1500 = 200 -> total 700)
        val planoFifo = calcularPlanoBaixaEstoqueCaixas(
            ruas = listOf(resumoA, resumoB),
            sku = "2600040",
            quantidadeSolicitada = 700L,
        )
        assertEquals(700L, planoFifo.totalAbatido)
        assertEquals("rua_a", planoFifo.primaryRuaId)
        assertEquals(2, planoFifo.operacoes.size)
        assertEquals("c1", planoFifo.operacoes[0].caixa.id)
        assertTrue(planoFifo.operacoes[0].removerDocumento)
        assertEquals("c3", planoFifo.operacoes[1].caixa.id)
        assertEquals(200L, planoFifo.operacoes[1].quantidadeAbatida)
        assertEquals(200L, planoFifo.operacoes[1].novaQuantidade)
        assertEquals(false, planoFifo.operacoes[1].removerDocumento)

        // Baixa priorizando Rua B primeiro (c3 = 400), depois restante em Rua A (c1 = 150)
        val planoPreferido = calcularPlanoBaixaEstoqueCaixas(
            ruas = listOf(resumoA, resumoB),
            sku = "2600040",
            quantidadeSolicitada = 550L,
            preferredRuaId = "rua_b",
        )
        assertEquals(550L, planoPreferido.totalAbatido)
        assertEquals("rua_b", planoPreferido.primaryRuaId)
        assertEquals(listOf("Rua B", "Rua A"), planoPreferido.ruasAfetadas)
        assertEquals("c3", planoPreferido.operacoes[0].caixa.id)
        assertTrue(planoPreferido.operacoes[0].removerDocumento)
        assertEquals("c1", planoPreferido.operacoes[1].caixa.id)
        assertEquals(150L, planoPreferido.operacoes[1].quantidadeAbatida)
        assertEquals(350L, planoPreferido.operacoes[1].novaQuantidade)
    }

    @Test
    fun categoriasMesclagem_e_regrasPorSetorECaixaFuncionamCorretamente() {
        val customCats = listOf(
            CategoriaItem(id = "cat_custom", nome = "Filme Stretch", contaEstoqueCaixas = false),
        )
        // Sem seed concluído, mescla categorias padrão com personalizadas
        val merged = mesclarCategoriasDisponiveis(customCats, seedConcluido = false)
        assertTrue(merged.any { it.id == TurnoLogDefaults.CAT_CAIXAS_ID && it.contaEstoqueCaixas })
        assertTrue(merged.any { it.id == "cat_custom" })

        // Com seed concluído, respeita exatamente a lista do Firestore (permitindo exclusão de padrão)
        val seeded = mesclarCategoriasDisponiveis(customCats, seedConcluido = true)
        assertEquals(listOf("cat_custom"), seeded.map { it.id })

        val catalogo = listOf(
            ProdutoCatalogo(
                id = "p_lata",
                sku = "1001",
                nomeItem = "Lata 170g",
                categoriaId = TurnoLogDefaults.CAT_LATAS_ID,
                categoriaNome = "Latas",
            ),
            ProdutoCatalogo(
                id = "p_tampa",
                sku = "1002",
                nomeItem = "Tampa 170g",
                categoriaId = TurnoLogDefaults.CAT_TAMPAS_ID,
                categoriaNome = "Tampas",
            ),
            ProdutoCatalogo(
                id = "p_caixa",
                sku = "2001",
                nomeItem = "Caixa Sardinha 170g",
                categoriaId = TurnoLogDefaults.CAT_CAIXAS_ID,
                categoriaNome = "Caixas",
            ),
            ProdutoCatalogo(
                id = "p_rotulo",
                sku = "3001",
                nomeItem = "Rótulo Tomate",
                categoriaId = TurnoLogDefaults.CAT_ROTULOS_ID,
                categoriaNome = "Rótulos",
            ),
            ProdutoCatalogo(
                id = "p_outros",
                sku = "4001",
                nomeItem = "Separador Papelão",
                categoriaId = TurnoLogDefaults.CAT_OUTROS_ID,
                categoriaNome = "Outros",
            ),
            ProdutoCatalogo(
                id = "p_insumo",
                sku = "5001",
                nomeItem = "Óleo de Soja",
                categoriaId = TurnoLogDefaults.CAT_INSUMOS_ID,
                categoriaNome = "Insumos",
            ),
            ProdutoCatalogo(
                id = "p_sem_cat",
                sku = "6001",
                nomeItem = "Caixa Legada",
                categoriaId = "",
                categoriaNome = "",
            ),
        )

        val setoresCustom = listOf(
            SetorCadastrado(
                id = "setor_prensa",
                nome = "Prensa Sul",
                categoriasPermitidas = listOf(TurnoLogDefaults.CAT_LATAS_ID, TurnoLogDefaults.CAT_TAMPAS_ID),
            ),
            SetorCadastrado(
                id = "setor_livre",
                nome = "Expedição Geral",
                categoriasPermitidas = emptyList(),
            ),
        )

        // Despaletização: somente Latas e Tampas
        assertEquals(
            listOf(TurnoLogDefaults.CAT_LATAS_ID, TurnoLogDefaults.CAT_TAMPAS_ID),
            resolverCategoriasPermitidasDoSetor("Despaletização", setoresCustom),
        )
        assertEquals(null, validarProdutoNoSetor("Despaletização", "1001", "p_lata", setoresCustom, catalogo, merged))
        assertEquals(null, validarProdutoNoSetor("Despaletização", "1002", "p_tampa", setoresCustom, catalogo, merged))
        assertTrue(validarProdutoNoSetor("Despaletização", "2001", "p_caixa", setoresCustom, catalogo, merged) != null)
        assertTrue(validarProdutoNoSetor("Despaletização", "3001", "p_rotulo", setoresCustom, catalogo, merged) != null)
        assertTrue(validarProdutoNoSetor("Despaletização", "5001", "p_insumo", setoresCustom, catalogo, merged) != null)

        // Encaixotamento: somente Caixas, Rótulos e Outros
        assertEquals(null, validarProdutoNoSetor("Encaixotamento", "2001", "p_caixa", setoresCustom, catalogo, merged))
        assertEquals(null, validarProdutoNoSetor("Encaixotamento", "3001", "p_rotulo", setoresCustom, catalogo, merged))
        assertEquals(null, validarProdutoNoSetor("Encaixotamento", "4001", "p_outros", setoresCustom, catalogo, merged))
        assertTrue(validarProdutoNoSetor("Encaixotamento", "1001", "p_lata", setoresCustom, catalogo, merged) != null)
        assertTrue(validarProdutoNoSetor("Encaixotamento", "1002", "p_tampa", setoresCustom, catalogo, merged) != null)
        assertTrue(validarProdutoNoSetor("Encaixotamento", "5001", "p_insumo", setoresCustom, catalogo, merged) != null)

        // Cozinha: somente Insumos
        assertEquals(null, validarProdutoNoSetor("Cozinha", "5001", "p_insumo", setoresCustom, catalogo, merged))
        assertTrue(validarProdutoNoSetor("Cozinha", "2001", "p_caixa", setoresCustom, catalogo, merged) != null)
        assertTrue(validarProdutoNoSetor("Cozinha", "1001", "p_lata", setoresCustom, catalogo, merged) != null)

        // Setores customizados configuráveis (vazio = aceita tudo)
        assertEquals(null, validarProdutoNoSetor("Prensa Sul", "1001", "p_lata", setoresCustom, catalogo, merged))
        assertTrue(validarProdutoNoSetor("Prensa Sul", "2001", "p_caixa", setoresCustom, catalogo, merged) != null)
        assertEquals(null, validarProdutoNoSetor("Expedição Geral", "2001", "p_caixa", setoresCustom, catalogo, merged))
        assertEquals(null, validarProdutoNoSetor("Expedição Geral", "5001", "p_insumo", setoresCustom, catalogo, merged))

        // Identificação de caixa para sincronização com estoque de Caixas
        assertTrue(
            isItemCategoriaCaixa(
                sku = "2001",
                produtoId = "p_caixa",
                catalogoProdutos = catalogo,
                categorias = merged,
                estoqueCaixasPorSku = emptyMap(),
            ),
        )
        assertEquals(
            false,
            isItemCategoriaCaixa(
                sku = "1001",
                produtoId = "p_lata",
                catalogoProdutos = catalogo,
                categorias = merged,
                estoqueCaixasPorSku = mapOf("1001" to 50L),
            ),
        )
        assertTrue(
            isItemCategoriaCaixa(
                sku = "6001",
                produtoId = "p_sem_cat",
                catalogoProdutos = catalogo,
                categorias = merged,
                estoqueCaixasPorSku = mapOf("6001" to 100L),
            ),
        )
    }
}



