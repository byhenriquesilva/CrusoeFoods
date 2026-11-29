package com.example

import com.example.data.model.ContaConectada
import com.example.data.model.FiltroExistencia
import com.example.data.model.FiltroRegistros
import com.example.data.model.Movimentacao
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.TipoMovimentacao
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.model.agruparPorAno
import com.example.data.model.agruparPorDia
import com.example.data.model.agruparPorMes
import com.example.data.model.agruparPorSemana
import com.example.data.model.calcularIsoWeek
import com.example.data.model.construirResumoContasConectadas
import com.example.data.model.correspondeBuscaTexto
import com.example.data.model.deslocarDataPorPeriodo
import com.example.data.model.filtrarRegistrosComResumo
import com.example.data.model.filtrarSugestoesProdutos
import com.example.data.model.normalizarTextoBusca
import com.example.data.update.compareSemanticVersions
import com.example.data.update.formatFileSizePtBr
import com.example.data.update.isTrustedDownloadUrl
import com.example.data.update.parseGitHubRepoSlug
import com.example.ui.components.formatIsoDateToBr
import com.example.ui.components.utcMillisToIsoDate
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun visualizarPorSemana_usaPadraoIso8601InicioSegundaFeira() {
        // 2026-11-15 is Sunday -> ISO Week 46 (2026-11-09 Mon to 2026-11-15 Sun)
        val w46 = calcularIsoWeek("2026-11-15")
        assertEquals(46, w46.weekNumber)
        assertEquals("2026-11-09", w46.startIso)
        assertEquals("2026-11-15", w46.endIso)

        // 2026-11-16 is Monday -> ISO Week 47 (2026-11-16 Mon to 2026-11-22 Sun)
        val w47 = calcularIsoWeek("2026-11-16")
        assertEquals(47, w47.weekNumber)
        assertEquals("2026-11-16", w47.startIso)
        assertEquals("2026-11-22", w47.endIso)

        val semanas = agruparPorSemana(sampleResumos())
        assertTrue(semanas.any { it.weekInfo.weekNumber == 46 && it.intervalo == "09/11/2026 a 15/11/2026" })
        assertTrue(semanas.any { it.weekInfo.weekNumber == 47 && it.intervalo == "16/11/2026 a 22/11/2026" })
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
        assertEquals(2, nov2026.semanas.size) // Week 47 and Week 46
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
            ContaConectada(id = "uid_bob", userId = "uid_bob", nome = "Bob Oliveira", email = "bob@crusoe.com"),
            ContaConectada(id = "uid_sem_reg", userId = "uid_sem_reg", nome = "Carla", email = "carla@crusoe.com"),
        )
        val resumoContas = construirResumoContasConectadas(
            contas = contasDocs,
            registros = resumos,
            currentUserId = "uid_admin",
        )
        assertEquals(4, resumoContas.size)
        // Current user vem primeiro
        assertEquals("uid_admin", resumoContas.first().userId)
        assertTrue(resumoContas.first().isAdmin)
        assertTrue(resumoContas.first().isCurrentUser)
        // Bob aproveita metadados de ContaConectada e conta 1 registro
        val bob = resumoContas.first { it.userId == "uid_bob" }
        assertEquals("Bob Oliveira", bob.tituloDisplay)
        assertEquals("bob@crusoe.com", bob.subtituloDisplay)
        assertEquals(1, bob.registrosCount)
        assertEquals("BO", bob.iniciais)
        // Carla aparece mesmo com 0 registros
        val carla = resumoContas.first { it.userId == "uid_sem_reg" }
        assertEquals(0, carla.registrosCount)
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
        assertEquals(false, isTrustedDownloadUrl("javascript:alert(1)"))
        assertEquals("18,5 MB", formatFileSizePtBr((18.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun dateFormatting_convertsIsoAndUtcMillisCorrectly() {
        assertEquals("15/11/2026", formatIsoDateToBr("2026-11-15"))
        assertEquals("2026-11-15", utcMillisToIsoDate(1794700800000L))
    }
}
