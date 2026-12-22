package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.export.ConsolidatedExportScope
import com.example.data.export.ConsolidatedRegistroEntry
import com.example.data.export.ExcelReportWriter
import com.example.data.export.buildConsolidatedReportMetrics
import com.example.data.export.buildEstoqueCaixasReportMetrics
import com.example.data.export.buildReportSummaryMetrics
import com.example.data.export.filtrarMovimentacoesCaixasVisiveis
import com.example.data.export.filtrarRegistrosParaConsolidado
import com.example.data.model.AcaoAuditoria
import com.example.data.model.CaixaEstoque
import com.example.data.model.CategoriaItem
import com.example.data.model.EntidadeAuditoria
import com.example.data.model.DestinoSaida
import com.example.data.model.EstadoAcessoConta
import com.example.data.model.EstadoPosicaoWms
import com.example.data.model.FiltroStatusVaga
import com.example.data.model.ModoDensidadeWms
import com.example.data.model.ModuloWms
import com.example.data.model.Movimentacao
import com.example.data.model.MovimentacaoCaixa
import com.example.data.model.MovimentacaoWms
import com.example.data.model.PalletDetails
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.ResumoOcupacaoWms
import com.example.data.model.RuaEstoque
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.StatusVagaWms
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TipoMovimentacaoCaixa
import com.example.data.model.TipoMovimentacaoWms
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.VagaPortaPalete
import com.example.data.model.buildPortaPaleteDocId
import com.example.data.model.calcularEstadoPosicao
import com.example.data.model.calcularResumoOcupacao
import com.example.data.model.classificarMatchBuscaWms
import com.example.data.model.detectarVagasImpedindoReducao
import com.example.data.model.filtrarProdutosPermitidosWms
import com.example.data.model.formatEnderecoCompleto
import com.example.data.model.formatVagaLabel
import com.example.data.model.isProdutoPermitidoNoModuloWms
import com.example.data.model.normalizeHexColor
import com.example.data.scanner.ContinuousScanItem
import com.example.ui.components.AdaptiveMainNavigationShell
import com.example.ui.components.AppNavTab
import com.example.ui.components.ContinuousScanReviewDialog
import com.example.ui.components.EditarRegistroBottomSheet
import com.example.ui.components.RegistroResumoCard
import com.example.ui.screens.AccessGateScreen
import com.example.ui.theme.TurnoLogTheme
import com.example.ui.wms.PortaPaleteElevationGrid
import com.example.ui.wms.PortaPaleteFullscreenMapDialog
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WmsAndSecurityReviewTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun wms_enderecamentoEPaletasNormalizamCorretamente() {
        assertEquals("A", formatVagaLabel(0))
        assertEquals("B", formatVagaLabel(1))
        assertEquals("Z", formatVagaLabel(25))
        assertEquals("AA", formatVagaLabel(26))
        assertEquals("2-01-1-A", formatEnderecoCompleto(2, 1, 1, "A"))
        assertEquals("2-12-3-B", formatEnderecoCompleto(2, 12, 3, "B"))
        assertEquals("#1E40AF", normalizeHexColor("1e40af", "#000000"))
        assertEquals("#123456", normalizeHexColor("invalido", "#123456"))
    }

    @Test
    fun wms_calcularEstadoPosicaoECalcularResumoOcupacao() {
        val vLivre = VagaPortaPalete(id = "v1", status = StatusVagaWms.LIVRE.code, colunaY = 1, nivelZ = 1, vagaCodigo = "A")
        val vOcupada = VagaPortaPalete(id = "v2", status = StatusVagaWms.OCUPADA.code, colunaY = 1, nivelZ = 1, vagaCodigo = "B")
        val vBloqueada = VagaPortaPalete(id = "v3", status = StatusVagaWms.BLOQUEADA.code, colunaY = 1, nivelZ = 1, vagaCodigo = "C")

        assertEquals(EstadoPosicaoWms.LIVRE, calcularEstadoPosicao(listOf(vLivre)))
        assertEquals(EstadoPosicaoWms.PARCIAL, calcularEstadoPosicao(listOf(vOcupada, vLivre)))
        assertEquals(EstadoPosicaoWms.OCUPADA, calcularEstadoPosicao(listOf(vOcupada, vOcupada)))
        assertEquals(EstadoPosicaoWms.OCUPADA, calcularEstadoPosicao(listOf(vOcupada, vBloqueada)))
        assertEquals(EstadoPosicaoWms.BLOQUEADA, calcularEstadoPosicao(listOf(vBloqueada)))
        assertEquals(EstadoPosicaoWms.LIVRE, calcularEstadoPosicao(listOf(vLivre, vBloqueada)))

        val pp = PortaPaleteEstrutura(id = "pp_2", numero = 2, quantidadeColunas = 2, quantidadeNiveis = 2, vagasPorPosicao = 1)
        val vagas = listOf(vLivre, vOcupada, vBloqueada, vLivre.copy(id = "v4"))
        val resumo = calcularResumoOcupacao(pp, vagas)
        assertEquals(4, resumo.capacidadeTotal)
        assertEquals(1, resumo.ocupados)
        assertEquals(2, resumo.disponiveis)
        assertEquals(1, resumo.bloqueados)
        assertEquals(25.0, resumo.percentualOcupacao, 0.001)
    }

    @Test
    fun wms_detectarVagasImpedindoReducaoProtegeOcupadasEBloqueadas() {
        val vagas = listOf(
            VagaPortaPalete(id = "1", numeroPP = 1, colunaY = 1, nivelZ = 1, vagaCodigo = "A", enderecoCompleto = "1-01-1-A", status = StatusVagaWms.OCUPADA.code),
            VagaPortaPalete(id = "2", numeroPP = 1, colunaY = 4, nivelZ = 1, vagaCodigo = "A", enderecoCompleto = "1-04-1-A", status = StatusVagaWms.OCUPADA.code),
            VagaPortaPalete(id = "3", numeroPP = 1, colunaY = 2, nivelZ = 5, vagaCodigo = "A", enderecoCompleto = "1-02-5-A", status = StatusVagaWms.BLOQUEADA.code),
            VagaPortaPalete(id = "4", numeroPP = 1, colunaY = 2, nivelZ = 2, vagaCodigo = "C", enderecoCompleto = "1-02-2-C", status = StatusVagaWms.OCUPADA.code),
            VagaPortaPalete(id = "5", numeroPP = 1, colunaY = 4, nivelZ = 5, vagaCodigo = "C", enderecoCompleto = "1-04-5-C", status = StatusVagaWms.LIVRE.code),
        )
        val bloqueios = detectarVagasImpedindoReducao(
            vagasAtuais = vagas,
            novasColunasY = 3,
            novosNiveisZ = 4,
            novasVagasPorPosicao = 2,
        )
        assertEquals(
            listOf("1-02-2-C", "1-02-5-A", "1-04-1-A"),
            bloqueios.map { it.resolvedEnderecoCompleto },
        )
    }

    @Test
    fun wms_classificarMatchBuscaEncontraEnderecoSkuProdutoELote() {
        val vaga = VagaPortaPalete(
            numeroPP = 2,
            colunaY = 12,
            nivelZ = 3,
            vagaCodigo = "A",
            enderecoCompleto = "2-12-3-A",
            status = StatusVagaWms.OCUPADA.code,
            sku = "2600040",
            produtoNome = "Caixa Papelão Reforçada",
            lote = "LO6-272",
        )
        assertEquals("Endereço", classificarMatchBuscaWms(vaga, "2-12-3-A"))
        assertEquals("Endereço", classificarMatchBuscaWms(vaga, "2123a"))
        assertEquals("SKU", classificarMatchBuscaWms(vaga, "2600040"))
        assertEquals("Produto", classificarMatchBuscaWms(vaga, "papelao"))
        assertEquals("Lote", classificarMatchBuscaWms(vaga, "lo6-272"))
        assertNull(classificarMatchBuscaWms(vaga, "inexistente"))
    }

    @Test
    fun wms_elevationGridRenderizaVagasEAcionaCliqueComAlvoMinimo48dp() {
        val pp = PortaPaleteEstrutura(id = "pp_2", numero = 2, nome = "Corredor B", quantidadeColunas = 2, quantidadeNiveis = 2, vagasPorPosicao = 2)
        val vagas = listOf(
            VagaPortaPalete(id = "v1", numeroPP = 2, colunaY = 1, nivelZ = 1, vagaCodigo = "A", enderecoCompleto = "2-01-1-A", status = StatusVagaWms.LIVRE.code),
            VagaPortaPalete(id = "v2", numeroPP = 2, colunaY = 1, nivelZ = 1, vagaCodigo = "B", enderecoCompleto = "2-01-1-B", status = StatusVagaWms.OCUPADA.code),
            VagaPortaPalete(id = "v3", numeroPP = 2, colunaY = 1, nivelZ = 2, vagaCodigo = "A", enderecoCompleto = "2-01-2-A", status = StatusVagaWms.BLOQUEADA.code),
            VagaPortaPalete(id = "v4", numeroPP = 2, colunaY = 1, nivelZ = 2, vagaCodigo = "B", enderecoCompleto = "2-01-2-B", status = StatusVagaWms.LIVRE.code),
        )
        var clicada: String? = null

        var modo by mutableStateOf(ModoDensidadeWms.COMPACTO)
        var zoomedCol: Int? = null
        val vOcupadaDetalhe = VagaPortaPalete(
            id = "v2",
            numeroPP = 2,
            colunaY = 1,
            nivelZ = 1,
            vagaCodigo = "B",
            enderecoCompleto = "2-01-1-B",
            status = StatusVagaWms.OCUPADA.code,
            sku = "2101478",
            produtoNome = "Caixa Sardinha",
            quantidade = 1200.0,
            unidade = "UN",
        )
        val vagasComSku = listOf(vagas[0], vOcupadaDetalhe, vagas[2], vagas[3])

        composeTestRule.setContent {
            TurnoLogTheme {
                PortaPaleteElevationGrid(
                    estrutura = pp,
                    vagas = vagasComSku,
                    filtroStatus = FiltroStatusVaga.TODOS,
                    modoDensidade = modo,
                    selectedVagaEndereco = "2-01-1-B",
                    pendingScrollColumnY = null,
                    onScrollColumnConsumed = {},
                    onVagaClick = { clicada = it.resolvedEnderecoCompleto },
                    onFocusColumnInDetailed = { zoomedCol = it },
                )
            }
        }
        composeTestRule.waitForIdle()
        val node = composeTestRule.onNodeWithTag("wms_vaga_2-01-1-A").assertIsDisplayed()
        val bounds = node.fetchSemanticsNode().touchBoundsInRoot
        assertTrue(bounds.height >= 48f)
        node.performClick()
        assertEquals("2-01-1-A", clicada)
        // Lista numérica deve aparecer também no modo Compacto
        composeTestRule.onNodeWithTag("wms_minimap_numeric_list").assertExists()

        // Detalhado mostra SKU e quantidade diretamente na vaga ocupada + lista numérica
        modo = ModoDensidadeWms.DETALHADO
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2101478").assertIsDisplayed()
        composeTestRule.onNodeWithText("1.200 UN").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wms_minimap_numeric_list").assertExists()

        // Minimapa permite inspecionar baia e abrir vaga / ampliar coluna confortavelmente
        modo = ModoDensidadeWms.MINIMAPA
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wms_minimap_pos_2-01-1").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wms_minimap_open_2-01-1-A").assertIsDisplayed().performClick()
        assertEquals("2-01-1-A", clicada)
        composeTestRule.onNodeWithTag("wms_minimap_zoom_detailed").assertIsDisplayed().performClick()
        assertEquals(1, zoomedCol)

        // Lista numérica abaixo do minimapa mostra endereços empilhados (2-01-1, 2-02-1, ...)
        composeTestRule.onNodeWithTag("wms_minimap_numeric_list").assertExists()
        composeTestRule.onNodeWithTag("wms_num_pos_2-01-1").assertExists()
        composeTestRule.onNodeWithTag("wms_num_pos_2-02-1").assertExists()
        composeTestRule.onNodeWithTag("wms_num_level_2").assertExists().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wms_num_pos_2-01-2").assertExists().performClick()
        composeTestRule.onNodeWithTag("wms_num_pos_2-02-2").assertExists()
    }

    @Test
    fun accessGateScreen_exibeFluxosPendenteRecusadoERevogado() {
        var estado by mutableStateOf(EstadoAcessoConta.PENDENTE)
        var verificarClicks = 0
        var retryClicks = 0
        var signOutClicks = 0

        composeTestRule.setContent {
            TurnoLogTheme {
                AccessGateScreen(
                    estado = estado,
                    userName = "Operador Teste",
                    userEmail = "operador@crusoe.com",
                    onVerificarClick = { verificarClicks++ },
                    onSolicitarNovamenteClick = { retryClicks++ },
                    onSignOutClick = { signOutClicks++ },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Aguardando autorização").assertIsDisplayed()
        composeTestRule.onNodeWithTag("access_gate_refresh_button").performClick()
        assertEquals(1, verificarClicks)

        estado = EstadoAcessoConta.RECUSADO
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Solicitação recusada").assertIsDisplayed()
        composeTestRule.onNodeWithTag("access_gate_retry_button").performClick()
        assertEquals(1, retryClicks)

        estado = EstadoAcessoConta.REVOGADO
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Acesso restringido").assertIsDisplayed()
        composeTestRule.onNodeWithTag("access_gate_signout_button").performClick()
        assertEquals(1, signOutClicks)
    }

    @Test
    fun registroResumoCard_e_editarRegistroSheet_exibemOpcaoAlterarData() {
        val reg = RegistroDiario(
            id = "reg_99",
            dataReferencia = "2026-12-20",
            turno = "1º Turno",
            setor = "Despaletização",
            criadoEm = Timestamp(1766246400, 0),
        )
        val resumo = RegistroDiarioResumo(registro = reg, saidasCount = 1, retornosCount = 0)
        var alterarDataAcionado = false

        composeTestRule.setContent {
            TurnoLogTheme {
                RegistroResumoCard(
                    resumo = resumo,
                    onAbrirClick = {},
                    onEditarClick = {},
                    onEditarDataClick = { alterarDataAcionado = true },
                    onExcluirClick = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("registro_menu_reg_99").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("registro_alterar_data_reg_99").assertIsDisplayed().performClick()
        assertTrue(alterarDataAcionado)
    }

    @Test
    fun editarRegistroBottomSheet_exibeCampoDataECarimboOriginal() {
        val reg = RegistroDiario(
            id = "reg_100",
            dataReferencia = "2026-12-20",
            turno = "2º Turno",
            setor = "Cozinha",
            criadoEm = Timestamp(1766246400, 0),
        )
        val resumo = RegistroDiarioResumo(registro = reg)

        composeTestRule.setContent {
            TurnoLogTheme {
                EditarRegistroBottomSheet(
                    resumo = resumo,
                    setoresDisponiveis = listOf("Despaletização", "Cozinha"),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, _, _ -> },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Data de criação / referência").assertIsDisplayed()
        assertNotNull(composeTestRule.onNodeWithTag("editar_registro_data_button").assertIsDisplayed())
        composeTestRule.onNodeWithText("20/12/2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Altera a data exibida nas listas, filtros e relatórios.").assertIsDisplayed()
    }

    @Test
    fun moduloWms_docIdsSaoIsoladosPorModulo() {
        assertEquals("pp_01", buildPortaPaleteDocId(1, ModuloWms.ROTULOS))
        assertEquals("ins_pp_01", buildPortaPaleteDocId(1, ModuloWms.INSUMOS))
        assertEquals("ins_pp_12", buildPortaPaleteDocId(12, ModuloWms.INSUMOS))
        assertEquals(ModuloWms.ROTULOS, ModuloWms.fromCode(null))
        assertEquals(ModuloWms.INSUMOS, ModuloWms.fromCode("INSUMOS"))
    }

    @Test
    fun moduloWms_insumosAceitaApenasCategoriasInsumosEOutros() {
        val categorias = listOf(
            CategoriaItem(id = TurnoLogDefaults.CAT_INSUMOS_ID, nome = "Insumos"),
            CategoriaItem(id = TurnoLogDefaults.CAT_OUTROS_ID, nome = "Outros"),
            CategoriaItem(id = TurnoLogDefaults.CAT_CAIXAS_ID, nome = "Caixas"),
            CategoriaItem(id = TurnoLogDefaults.CAT_ROTULOS_ID, nome = "Rótulos"),
            CategoriaItem(id = TurnoLogDefaults.CAT_LATAS_ID, nome = "Latas"),
            CategoriaItem(id = "cat_custom_insumo", nome = "Insumos Cozinha"),
            CategoriaItem(id = "cat_custom_outros", nome = "Outros Materiais"),
        )
        val pInsumo = ProdutoCatalogo(id = "p1", nomeItem = "Óleo", sku = "100", categoriaId = TurnoLogDefaults.CAT_INSUMOS_ID)
        val pOutro = ProdutoCatalogo(id = "p2", nomeItem = "Luva", sku = "101", categoriaId = TurnoLogDefaults.CAT_OUTROS_ID)
        val pCustomInsumo = ProdutoCatalogo(id = "p3", nomeItem = "Tempero", sku = "102", categoriaId = "cat_custom_insumo")
        val pCustomOutro = ProdutoCatalogo(id = "p4", nomeItem = "Fita", sku = "103", categoriaId = "cat_custom_outros")
        val pCaixa = ProdutoCatalogo(id = "p5", nomeItem = "Caixa 24x", sku = "200", categoriaId = TurnoLogDefaults.CAT_CAIXAS_ID)
        val pRotulo = ProdutoCatalogo(id = "p6", nomeItem = "Rótulo X", sku = "201", categoriaId = TurnoLogDefaults.CAT_ROTULOS_ID)
        val pLata = ProdutoCatalogo(id = "p7", nomeItem = "Lata 170g", sku = "202", categoriaId = TurnoLogDefaults.CAT_LATAS_ID)
        val pSemCat = ProdutoCatalogo(id = "p8", nomeItem = "Sem Categoria", sku = "203", categoriaId = "", categoriaNome = "")

        val todos = listOf(pInsumo, pOutro, pCustomInsumo, pCustomOutro, pCaixa, pRotulo, pLata, pSemCat)

        assertTrue(isProdutoPermitidoNoModuloWms(pInsumo, categorias, ModuloWms.INSUMOS))
        assertTrue(isProdutoPermitidoNoModuloWms(pOutro, categorias, ModuloWms.INSUMOS))
        assertTrue(isProdutoPermitidoNoModuloWms(pCustomInsumo, categorias, ModuloWms.INSUMOS))
        assertTrue(isProdutoPermitidoNoModuloWms(pCustomOutro, categorias, ModuloWms.INSUMOS))
        assertFalse(isProdutoPermitidoNoModuloWms(pCaixa, categorias, ModuloWms.INSUMOS))
        assertFalse(isProdutoPermitidoNoModuloWms(pRotulo, categorias, ModuloWms.INSUMOS))
        assertFalse(isProdutoPermitidoNoModuloWms(pLata, categorias, ModuloWms.INSUMOS))
        assertFalse(isProdutoPermitidoNoModuloWms(pSemCat, categorias, ModuloWms.INSUMOS))

        val filtradosInsumos = filtrarProdutosPermitidosWms(todos, categorias, ModuloWms.INSUMOS)
        assertEquals(listOf("p1", "p2", "p3", "p4"), filtradosInsumos.map { it.id })

        val filtradosRotulos = filtrarProdutosPermitidosWms(todos, categorias, ModuloWms.ROTULOS)
        assertEquals(todos.size, filtradosRotulos.size)
    }

    @Test
    fun auditoriaEnums_mapeiamNovasEntidadesEAcoesCorretamente() {
        assertEquals(EntidadeAuditoria.PORTA_PALETE, EntidadeAuditoria.fromCode("PORTA_PALETE"))
        assertEquals(EntidadeAuditoria.VAGA_WMS, EntidadeAuditoria.fromCode("VAGA_WMS"))
        assertEquals(AcaoAuditoria.CRIACAO, AcaoAuditoria.fromCode("CRIACAO"))
        assertEquals(AcaoAuditoria.DUPLICACAO, AcaoAuditoria.fromCode("DUPLICACAO"))
        assertEquals(AcaoAuditoria.TRANSFERENCIA, AcaoAuditoria.fromCode("TRANSFERENCIA"))
        assertEquals(AcaoAuditoria.MOVIMENTACAO, AcaoAuditoria.fromCode("MOVIMENTACAO"))
        assertEquals(AcaoAuditoria.BLOQUEIO, AcaoAuditoria.fromCode("BLOQUEIO"))
    }

    @Test
    fun excelReportWriter_generateWmsReportRetornaZipValido() {
        val pp = PortaPaleteEstrutura(
            id = "ins_pp_01",
            modulo = ModuloWms.INSUMOS.code,
            numero = 1,
            nome = "Insumos Cozinha",
            quantidadeColunas = 2,
            quantidadeNiveis = 2,
            vagasPorPosicao = 2,
            vagasOcupadasCount = 1,
        )
        val vagas = listOf(
            VagaPortaPalete(
                id = "pos_01_1_a",
                portaPaleteId = pp.id,
                numeroPP = 1,
                colunaY = 1,
                nivelZ = 1,
                vagaCodigo = "A",
                enderecoCompleto = "1-01-1-A",
                status = StatusVagaWms.OCUPADA.code,
                sku = "INS-01",
                produtoNome = "Óleo de Soja",
                quantidade = 12.0,
                unidade = "UN",
                lote = "L-2026",
            ),
        )
        val movs = listOf(
            MovimentacaoWms(
                id = "mov_1",
                modulo = ModuloWms.INSUMOS.code,
                tipo = TipoMovimentacaoWms.ENTRADA.code,
                enderecoDestino = "1-01-1-A",
                sku = "INS-01",
                produtoNome = "Óleo de Soja",
                quantidade = 12.0,
                unidade = "UN",
                usuarioNome = "Operador",
                observacao = "Entrada inicial",
            ),
        )
        val bytes = ExcelReportWriter.generateWmsReport(
            modulo = ModuloWms.INSUMOS,
            portaPaletes = listOf(pp),
            vagasDoRackAtual = vagas,
            rackAtual = pp,
            movimentacoes = movs,
        )
        assertTrue("Relatório Excel WMS deve ter conteúdo", bytes.isNotEmpty())
        assertEquals(0x50.toByte(), bytes[0]) // 'P'
        assertEquals(0x4B.toByte(), bytes[1]) // 'K'
    }

    @Test
    fun exportarEstoqueCaixas_ocultaItensDeRuasRegistrosEMovimentacoesExcluidas() {
        val t1 = Timestamp(1766136000, 0)
        val t2 = Timestamp(1766136100, 0)
        val movEntradaRuaExcluida = MovimentacaoCaixa(
            id = "m_entrada_del_rua",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.ENTRADA.code,
            sku = "2101478",
            descricao = "Caixa Sardinha",
            quantidade = 1000L,
            ruaDestinoId = "rua_apagada",
            criadoEm = t1,
        )
        val movSaidaRegExcluido = MovimentacaoCaixa(
            id = "m_saida_del_reg",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.SAIDA_PRODUCAO.code,
            sku = "2101478",
            descricao = "Caixa Sardinha",
            quantidade = 500L,
            registroDiarioId = "reg_apagado",
            movimentacaoRegistroId = "mov_1",
            ruaOrigemId = "rua_ativa",
            criadoEm = t1,
        )
        val movRetornoMovExcluida = MovimentacaoCaixa(
            id = "m_retorno_del_mov",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.RETORNO.code,
            sku = "2101478",
            descricao = "Caixa Sardinha",
            quantidade = 200L,
            registroDiarioId = "reg_ativo",
            movimentacaoRegistroId = "mov_apagada",
            ruaDestinoId = "rua_ativa",
            criadoEm = t1,
        )
        val movEntradaCancelada = MovimentacaoCaixa(
            id = "m_entrada_teste",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.ENTRADA.code,
            sku = "2102264",
            descricao = "Caixa Teste",
            lote = "L1",
            quantidade = 300L,
            ruaDestinoId = "rua_ativa",
            criadoEm = t1,
        )
        val movExclusaoCancelamento = MovimentacaoCaixa(
            id = "m_exc_teste",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.EXCLUSAO.code,
            sku = "2102264",
            descricao = "Caixa Teste",
            lote = "L1",
            quantidade = 300L,
            ruaOrigemId = "rua_ativa",
            criadoEm = t2,
        )
        val movEntradaAtiva = MovimentacaoCaixa(
            id = "m_entrada_ok",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.ENTRADA.code,
            sku = "2109999",
            descricao = "Caixa Real",
            quantidade = 800L,
            ruaDestinoId = "rua_ativa",
            criadoEm = t1,
        )
        val movSaidaAtiva = MovimentacaoCaixa(
            id = "m_saida_ok",
            userId = "u1",
            tipo = TipoMovimentacaoCaixa.SAIDA_PRODUCAO.code,
            sku = "2109999",
            descricao = "Caixa Real",
            quantidade = 100L,
            registroDiarioId = "reg_ativo",
            movimentacaoRegistroId = "mov_ok",
            ruaOrigemId = "rua_ativa",
            criadoEm = t2,
        )
        val movOutroUsuario = MovimentacaoCaixa(
            id = "m_outro_user",
            userId = "u2",
            tipo = TipoMovimentacaoCaixa.SAIDA_PRODUCAO.code,
            sku = "2109999",
            descricao = "Caixa Outro",
            quantidade = 50L,
            registroDiarioId = "reg_outro",
            movimentacaoRegistroId = "mov_outro",
            ruaOrigemId = "rua_ativa",
            criadoEm = t2,
        )

        val todos = listOf(
            movSaidaAtiva,
            movExclusaoCancelamento,
            movOutroUsuario,
            movEntradaRuaExcluida,
            movSaidaRegExcluido,
            movRetornoMovExcluida,
            movEntradaCancelada,
            movEntradaAtiva,
        )

        // Cenário 1: usuário apagou tudo (sem ruas e sem registros ativos)
        val tudoLimpo = filtrarMovimentacoesCaixasVisiveis(
            movimentacoes = todos,
            activeRuaIds = emptySet(),
            activeRegistroIds = emptySet(),
            activeMovimentacaoKeys = emptySet(),
            currentUserId = "u1",
            registrosIncluemTodasContas = true,
        )
        assertTrue(tudoLimpo.isEmpty())

        // Cenário 2: Admin/DEV vê apenas o que está ativo em ruas/registros visíveis
        val visiveisAdmin = filtrarMovimentacoesCaixasVisiveis(
            movimentacoes = todos,
            activeRuaIds = setOf("rua_ativa"),
            activeRegistroIds = setOf("reg_ativo"),
            activeMovimentacaoKeys = setOf("reg_ativo|mov_ok"),
            currentUserId = "u1",
            registrosIncluemTodasContas = true,
        )
        assertEquals(listOf("m_saida_ok", "m_entrada_ok"), visiveisAdmin.map { it.id })

        // Cenário 3: usuário comum não perde movimentação ativa de outro usuário
        val visiveisComum = filtrarMovimentacoesCaixasVisiveis(
            movimentacoes = todos,
            activeRuaIds = setOf("rua_ativa"),
            activeRegistroIds = setOf("reg_ativo"),
            activeMovimentacaoKeys = setOf("reg_ativo|mov_ok"),
            currentUserId = "u1",
            registrosIncluemTodasContas = false,
        )
        assertEquals(listOf("m_saida_ok", "m_outro_user", "m_entrada_ok"), visiveisComum.map { it.id })

        // Métricas também ignoram rua/caixa excluídas e tipo EXCLUSAO
        val metrics = buildEstoqueCaixasReportMetrics(
            ruasResumo = listOf(
                RuaEstoqueResumo(
                    rua = RuaEstoque(id = "rua_apagada", nome = "Rua Apagada", excluido = true),
                    caixas = listOf(CaixaEstoque(id = "c1", sku = "1", quantidade = 999L)),
                    totalQuantidade = 999L,
                    totalPaletes = 1L,
                ),
                RuaEstoqueResumo(
                    rua = RuaEstoque(id = "rua_ativa", nome = "Rua Ativa", excluido = false),
                    caixas = listOf(
                        CaixaEstoque(id = "c2", sku = "2109999", quantidade = 700L),
                        CaixaEstoque(id = "c3", sku = "2109999", quantidade = 300L, excluido = true),
                    ),
                    totalQuantidade = 1000L,
                    totalPaletes = 2L,
                ),
            ),
            movimentacoesFiltradas = listOf(movExclusaoCancelamento, movEntradaAtiva),
        )
        assertEquals(1, metrics.ruasResumo.size)
        assertEquals(700L, metrics.totalEstoqueAtualQtd)
        assertEquals(1, metrics.movimentacoesFiltradas.size)
        assertEquals("m_entrada_ok", metrics.movimentacoesFiltradas.first().id)
    }

    @Test
    fun exportarRelatoriosDiariosConsolidadoEWms_ignoramItensExcluidos() {
        val regAtivo = RegistroDiario(id = "r1", userId = "u1", dataReferencia = "2026-12-19", turno = "1º Turno", setor = "Cozinha", excluido = false)
        val regExcluido = RegistroDiario(id = "r2", userId = "u1", dataReferencia = "2026-12-19", turno = "2º Turno", setor = "Cozinha", excluido = true)
        val movAtiva = Movimentacao(id = "mv1", tipo = TipoMovimentacao.SAIDA.code, sku = "100", quantidade = 50L, numeroPaletes = 1L, excluido = false)
        val movExcluida = Movimentacao(id = "mv2", tipo = TipoMovimentacao.SAIDA.code, sku = "100", quantidade = 999L, numeroPaletes = 1L, excluido = true)

        val summary = buildReportSummaryMetrics(listOf(movAtiva, movExcluida))
        assertEquals(1, summary.totalLancamentos)
        assertEquals(50L, summary.totalSaidaQtd)

        val filtrados = filtrarRegistrosParaConsolidado(
            registros = listOf(RegistroDiarioResumo(regAtivo), RegistroDiarioResumo(regExcluido)),
            scope = ConsolidatedExportScope.DIA,
            anchorIso = "2026-12-19",
        )
        assertEquals(listOf("r1"), filtrados.map { it.registro.id })

        val consolidado = buildConsolidatedReportMetrics(
            listOf(
                ConsolidatedRegistroEntry(regAtivo, listOf(movAtiva, movExcluida)),
                ConsolidatedRegistroEntry(regExcluido, listOf(movAtiva)),
            ),
        )
        assertEquals(1, consolidado.entriesOrdered.size)
        assertEquals(50L, consolidado.summary.totalSaidaQtd)

        val ppAtivo = PortaPaleteEstrutura(id = "pp_01", numero = 1, nome = "Ativo", excluido = false)
        val ppExcluido = PortaPaleteEstrutura(id = "pp_02", numero = 2, nome = "Apagado", excluido = true)
        val movWmsAtiva = MovimentacaoWms(id = "mw1", portaPaleteDestinoId = "pp_01", produtoNome = "Rótulo Visível")
        val movWmsApagada = MovimentacaoWms(id = "mw2", portaPaleteDestinoId = "pp_02", produtoNome = "Rótulo Fantasma")
        val bytes = ExcelReportWriter.generateWmsReport(
            modulo = ModuloWms.ROTULOS,
            portaPaletes = listOf(ppAtivo, ppExcluido),
            vagasDoRackAtual = listOf(VagaPortaPalete(id = "v_ghost", produtoNome = "Vaga Fantasma")),
            rackAtual = ppExcluido,
            movimentacoes = listOf(movWmsAtiva, movWmsApagada),
        )
        val xmlContent = java.util.zip.ZipInputStream(bytes.inputStream()).use { zis ->
            buildString {
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name.startsWith("xl/worksheets/")) {
                        append(zis.bufferedReader().readText())
                    }
                    entry = zis.nextEntry
                }
            }
        }
        assertTrue(xmlContent.contains("Rótulo Visível"))
        assertFalse(xmlContent.contains("Rótulo Fantasma"))
        assertFalse(xmlContent.contains("Vaga Fantasma"))
        assertFalse(xmlContent.contains("PP 02 — Apagado"))
    }

    @Test
    fun continuousScanReviewDialog_edicaoDeQuantidadePersisteNaLista() {
        val queueFlow = MutableStateFlow(
            listOf(
                ContinuousScanItem(
                    localId = "scan_1",
                    tipo = TipoMovimentacao.RETORNO,
                    sku = "2101478",
                    descricao = "Caixa Sardinha",
                    lote = "L-01",
                    quantidade = 8177L,
                    numeroPaletes = 1L,
                    retornoRuaId = "rua_a",
                    destinoSaida = DestinoSaida.PRODUCAO,
                    observacao = "Obs inicial",
                    palletDetails = PalletDetails(numeroPrensa = "01"),
                ),
            ),
        )
        var uiQueue by mutableStateOf(queueFlow.value)

        composeTestRule.setContent {
            TurnoLogTheme {
                ContinuousScanReviewDialog(
                    items = uiQueue,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    actionError = null,
                    useWindowDialog = false,
                    onNavigateBackToScanner = {},
                    onEditItem = { localId, sku, desc, lote, qtd, paletes, produtoId, palletDetails ->
                        queueFlow.update { list ->
                            list.map { item ->
                                if (item.localId == localId) {
                                    item.copy(
                                        sku = sku.trim().uppercase(),
                                        descricao = desc.trim(),
                                        lote = lote.trim().uppercase(),
                                        quantidade = qtd,
                                        numeroPaletes = paletes,
                                        produtoId = produtoId,
                                        palletDetails = palletDetails,
                                    )
                                } else item
                            }
                        }
                        uiQueue = queueFlow.value
                    },
                    onUpdateRetornoRua = { localId, ruaId ->
                        queueFlow.update { list ->
                            list.map { if (it.localId == localId) it.copy(retornoRuaId = ruaId) else it }
                        }
                        uiQueue = queueFlow.value
                    },
                    onUpdateDestinoSaida = { localId, destino ->
                        queueFlow.update { list ->
                            list.map { if (it.localId == localId) it.copy(destinoSaida = destino) else it }
                        }
                        uiQueue = queueFlow.value
                    },
                    onUpdateObservacao = { localId, obs ->
                        queueFlow.update { list ->
                            list.map { if (it.localId == localId) it.copy(observacao = obs) else it }
                        }
                        uiQueue = queueFlow.value
                    },
                    onDeleteItem = {},
                    onConfirmAll = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("8.177 un").assertCountEquals(2)
        composeTestRule.onNodeWithTag("editar_continuo_item_scan_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("input_quantidade").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("5000")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(5000L, queueFlow.value.single().quantidade)
        assertEquals("rua_a", queueFlow.value.single().retornoRuaId)
        composeTestRule.onAllNodesWithText("8.177 un").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("5.000 un").assertCountEquals(2)
    }

    @Test
    fun wms_telaCheiaPaisagemAbreEmQualquerModoEAlternaDensidade() {
        val pp = PortaPaleteEstrutura(
            id = "pp_3",
            numero = 3,
            nome = "Corredor C",
            quantidadeColunas = 2,
            quantidadeNiveis = 2,
            vagasPorPosicao = 2,
        )
        val vagas = listOf(
            VagaPortaPalete(id = "v1", numeroPP = 3, colunaY = 1, nivelZ = 1, vagaCodigo = "A", enderecoCompleto = "3-01-1-A", status = StatusVagaWms.LIVRE.code),
            VagaPortaPalete(id = "v2", numeroPP = 3, colunaY = 1, nivelZ = 1, vagaCodigo = "B", enderecoCompleto = "3-01-1-B", status = StatusVagaWms.OCUPADA.code, sku = "3001", quantidade = 50.0, unidade = "UN"),
        )
        val resumo = ResumoOcupacaoWms(capacidadeTotal = 2, ocupados = 1, disponiveis = 1, bloqueados = 0)
        var modo by mutableStateOf(ModoDensidadeWms.MINIMAPA)
        var fullscreenOpen by mutableStateOf(false)
        var clicada: String? = null
        var openCalls = 0
        var closedCalls = 0
        var hostActivity: Activity? = null

        composeTestRule.setContent {
            val ctx = LocalContext.current
            var cur: Context? = ctx
            while (cur is ContextWrapper) {
                if (cur is Activity) {
                    hostActivity = cur
                    break
                }
                cur = cur.baseContext
            }
            TurnoLogTheme {
                AdaptiveMainNavigationShell(
                    selectedTab = AppNavTab.ROTULOS,
                    onSelectTab = {},
                    hideNavigationChrome = fullscreenOpen,
                ) { _, _ ->
                    if (!fullscreenOpen) {
                        PortaPaleteElevationGrid(
                            estrutura = pp,
                            vagas = vagas,
                            filtroStatus = FiltroStatusVaga.TODOS,
                            modoDensidade = modo,
                            selectedVagaEndereco = null,
                            pendingScrollColumnY = null,
                            onScrollColumnConsumed = {},
                            onVagaClick = { clicada = it.resolvedEnderecoCompleto },
                            onOpenFullscreen = {
                                openCalls++
                                fullscreenOpen = true
                            },
                        )
                    } else {
                        PortaPaleteFullscreenMapDialog(
                            estrutura = pp,
                            vagas = vagas,
                            resumo = resumo,
                            filtroStatus = FiltroStatusVaga.TODOS,
                            modoDensidade = modo,
                            selectedVagaEndereco = null,
                            pendingScrollColumnY = null,
                            previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                            onFiltroStatusChange = {},
                            onModoDensidadeChange = { modo = it },
                            onScrollColumnConsumed = {},
                            onVagaClick = { clicada = it.resolvedEnderecoCompleto },
                            onFocusColumnInDetailed = {},
                            onDismiss = {
                                closedCalls++
                                fullscreenOpen = false
                            },
                            useWindowDialog = false,
                        )
                    }
                }
            }
        }

        // Botão de tela cheia disponível no mapa
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wms_fullscreen_map_button").assertIsDisplayed().performClick()
        assertEquals(1, openCalls)
        composeTestRule.waitForIdle()

        // Tela cheia exibe apenas o mapa (sem barra superior, filtros, legenda ou lista numérica)
        composeTestRule.onNodeWithTag("wms_fullscreen_map_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wms_visible_range_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("wms_minimap_numeric_list").assertDoesNotExist()
        composeTestRule.onNodeWithTag("wms_fullscreen_density_compacto").assertDoesNotExist()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            hostActivity?.requestedOrientation,
        )

        // Clicar na baia com múltiplas vagas no minimapa abre seletor e aciona onVagaClick
        composeTestRule.onNodeWithTag("wms_minimap_pos_3-01-1").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wms_fullscreen_slot_pick_3-01-1-B").assertIsDisplayed().performClick()
        assertEquals("3-01-1-B", clicada)

        // Botão flutuante fecha a tela cheia e força orientação vertical (portrait)
        composeTestRule.onNodeWithTag("wms_fullscreen_close_button").assertIsDisplayed().performClick()
        assertEquals(1, closedCalls)
        composeTestRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            hostActivity?.requestedOrientation,
        )
        composeTestRule.onNodeWithTag("wms_fullscreen_map_button").assertIsDisplayed()
    }
}
