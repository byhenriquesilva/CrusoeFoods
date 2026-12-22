package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.CaixaEstoque
import com.example.data.model.CargoPermissao
import com.example.data.model.CategoriaItem
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.Movimentacao
import com.example.data.model.PalletDetails
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.RuaEstoque
import com.example.data.model.SetorCadastrado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.agruparCaixasPorSku
import com.example.data.model.construirRuaEstoqueResumo
import com.example.data.repository.TurnoLogRepository
import com.example.data.scanner.ParsedGs1Barcode
import com.example.data.scanner.decodeBitmapResultFromUri
import com.example.data.scanner.parseScannedPalletJson
import com.example.data.update.AndroidApkDownloader
import com.example.data.update.ApkDownloader
import com.example.data.update.GitHubReleaseFetcher
import com.example.data.update.GitHubReleaseInfo
import com.example.data.update.UpdateCheckUiState
import com.example.data.update.UpdateDownloadState
import com.example.data.update.parseGitHubReleaseJson
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import androidx.compose.ui.graphics.Color
import com.crusoefoods.R
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.scanner.ContinuousScanItem
import com.example.data.scanner.ScanQueueStatus
import com.example.ui.components.ApkInstallLaunchResult
import com.example.ui.components.ApkSignatureCheckResult
import com.example.ui.components.AssinaturaIncompativelDialog
import com.example.ui.components.AtualizacoesGitHubBottomSheet
import com.example.ui.components.ContaFiltroSelectorCard
import com.example.ui.components.ContasConectadasBottomSheet
import com.example.ui.components.ContinuousScanReviewDialog
import com.example.ui.components.ExcluirRegistroConfirmDialog
import com.example.ui.components.MovimentacaoDetalheDialog
import com.example.ui.components.MovimentacaoFormBody
import com.example.ui.components.MovimentacaoFormSheet
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.PalletScannerDialog
import com.example.ui.components.PeriodoSelectorBar
import com.example.ui.components.RegistroResumoCard
import com.example.ui.components.SkuAgrupadoCard
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.components.diagnosticarAssinaturaApk
import com.example.ui.components.instalarApkLocal
import com.example.ui.components.verificaAssinaturaApk
import com.example.ui.screens.ContasConectadasContent
import com.example.ui.screens.GerenciarCategoriasContent
import com.example.ui.screens.GerenciarSetoresContent
import com.example.ui.screens.ProdutoDetalheSheet
import com.example.ui.screens.ProdutoFormSheet
import com.example.ui.theme.TurnoLogTheme
import com.example.ui.viewmodel.TurnoLogViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun readStringFromContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Crusoé Foods", appName)
    }

    @Test
    fun periodoSelecionado_persisteAoFecharEReabrirAplicativo() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.turnolog.vxrpkq")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val app = FirebaseApp.getInstance()
        val db = FirebaseFirestore.getInstance(app, context.getString(R.string.firestore_database_id))
        val auth = FirebaseAuth.getInstance(app)
        val prefs = context.getSharedPreferences("test_ui_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val vm1 = TurnoLogViewModel(TurnoLogRepository(db, auth), "uid_persist_test", prefs)
        assertEquals(PeriodoVisualizacao.DIA, vm1.periodoSelecionado.value)
        vm1.selecionarPeriodo(PeriodoVisualizacao.SEMANA)

        // Recreate ViewModel simulating app restart
        val vm2 = TurnoLogViewModel(TurnoLogRepository(db, auth), "uid_persist_test", prefs)
        assertEquals(PeriodoVisualizacao.SEMANA, vm2.periodoSelecionado.value)

        // Calendar date selection focuses period and can be cleared
        assertEquals(false, vm2.apenasPeriodoFocado.value)
        vm2.selecionarDataAncora("2026-11-15")
        assertEquals("2026-11-15", vm2.anchorDateIso.value)
        assertEquals(true, vm2.apenasPeriodoFocado.value)
        vm2.alternarVerTodosPeriodos(true)
        assertEquals(false, vm2.apenasPeriodoFocado.value)
    }

    @Test
    fun periodoSelectorBar_alternaModosSemGradeDeTodosOuHoje() {
        var modoAtual = PeriodoVisualizacao.DIA

        composeTestRule.setContent {
            TurnoLogTheme {
                PeriodoSelectorBar(
                    periodoSelecionado = modoAtual,
                    onSelecionarPeriodo = { modoAtual = it },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Visualizar por dia").assertIsDisplayed()
        composeTestRule.onNodeWithText("DIA").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ir para hoje").assertDoesNotExist()
        composeTestRule.onNodeWithText("Todos").assertDoesNotExist()

        composeTestRule.onNodeWithTag("periodo_tab_semana").performClick()
        assertEquals(PeriodoVisualizacao.SEMANA, modoAtual)

        composeTestRule.onNodeWithTag("periodo_tab_mes").performClick()
        assertEquals(PeriodoVisualizacao.MES, modoAtual)

        composeTestRule.onNodeWithTag("periodo_tab_ano").performClick()
        assertEquals(PeriodoVisualizacao.ANO, modoAtual)

        composeTestRule.onNodeWithTag("periodo_tab_dia").performClick()
        assertEquals(PeriodoVisualizacao.DIA, modoAtual)
    }

    @Test
    fun excluirRegistroConfirmDialog_exibeDetalhesEConfirmaOuCancela() {
        var confirmed = false
        var dismissed = false
        val resumo = RegistroDiarioResumo(
            registro = RegistroDiario(
                id = "reg_1",
                dataReferencia = "2026-11-15",
                turno = "1º Turno",
                setor = "Despaletização",
            ),
            saidasCount = 4,
            retornosCount = 2,
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ExcluirRegistroConfirmDialog(
                    resumo = resumo,
                    isSubmitting = false,
                    onDismiss = { dismissed = true },
                    onConfirmDelete = { confirmed = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("15/11/2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("1º Turno").assertIsDisplayed()
        composeTestRule.onNodeWithText("Despaletização").assertIsDisplayed()
        composeTestRule.onNodeWithText("4").assertIsDisplayed()
        composeTestRule.onNodeWithText("2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("cancelar_exclusao_registro").performClick()
        assertTrue(dismissed)

        composeTestRule.onNodeWithTag("confirmar_exclusao_registro").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun movimentacaoFormSheet_removeCampoPaletesERegistraUmPaletePorLancamento() {
        var submittedPaletes: Long? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, paletes, _, _ ->
                        submittedPaletes = paletes
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_paletes").assertDoesNotExist()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("12345")
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("Item Um Palete")
        composeTestRule.onNodeWithTag("input_lote").performTextInput("L-100")
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("50")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        assertEquals(1L, submittedPaletes)
    }

    @Test
    fun movimentacaoFormSheet_digitarOleoSemAcentoSugereEPopulaOleoDeSoja() {
        var submittedSku: String? = null
        var submittedDescricao: String? = null
        var submittedProdutoId: String? = null

        val catalogo = listOf(
            ProdutoCatalogo(id = "p_oleo", sku = "45678", nomeItem = "Óleo de Soja 900ml"),
            ProdutoCatalogo(id = "p_acucar", sku = "98765", nomeItem = "Açúcar Cristal 1kg"),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = catalogo,
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { sku, descricao, _, _, _, produtoId, _ ->
                        submittedSku = sku
                        submittedDescricao = descricao
                        submittedProdutoId = produtoId
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("oleo")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sugestoes_catalogo_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("Óleo de Soja 900ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sugestao_produto_45678").performClick()

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_lote").performTextInput("L-900")
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("12")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        assertEquals("45678", submittedSku)
        assertEquals("Óleo de Soja 900ml", submittedDescricao)
        assertEquals("p_oleo", submittedProdutoId)
    }

    @Test
    fun movimentacaoFormSheet_permiteSalvarSemPreencherLote() {
        var submittedLote: String? = null
        var submittedSku: String? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.RETORNO,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { sku, _, lote, _, _, _, _ ->
                        submittedSku = sku
                        submittedLote = lote
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("77777")
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("Filme Stretch")
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("8")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        assertEquals("77777", submittedSku)
        assertEquals("", submittedLote)
    }

    @Test
    fun offlineSyncBanner_exibeStatusOfflineESincronizandoEOCultaQuandoSincronizado() {
        var online by mutableStateOf(false)
        var pending by mutableIntStateOf(2)
        var syncing by mutableStateOf(false)

        composeTestRule.setContent {
            TurnoLogTheme {
                OfflineSyncBanner(
                    isOnline = online,
                    pendingSyncCount = pending,
                    isSyncing = syncing,
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("offline_sync_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Offline • 2 pendentes")
            .assertIsDisplayed()

        // Conexão retorna: mostra status de envio
        online = true
        syncing = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Enviando 2...")
            .assertIsDisplayed()

        // Envio concluído: exibe status discreto sincronizado
        pending = 0
        syncing = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sincronizado")
            .assertIsDisplayed()
    }

    @Test
    fun produtoCatalogo_autorDisplayFormataNomeEEmailDiscretamente() {
        assertEquals(
            "Maria Silva (maria@crusoe.com)",
            ProdutoCatalogo(criadoPorNome = "Maria Silva", criadoPorEmail = "maria@crusoe.com").autorDisplay,
        )
        assertEquals(
            "joao@crusoe.com",
            ProdutoCatalogo(criadoPorEmail = "joao@crusoe.com").autorDisplay,
        )
        assertEquals(
            "Carlos",
            ProdutoCatalogo(criadoPorNome = "Carlos").autorDisplay,
        )
        assertEquals(
            "Usuário não identificado",
            ProdutoCatalogo().autorDisplay,
        )
    }

    @Test
    fun produtoDetalheSheet_adminVeQuemAdicionouEAcoes() {
        var edited = false
        var deleted = false
        val produto = ProdutoCatalogo(
            id = "p_1",
            sku = "45678",
            nomeItem = "Óleo de Soja 900ml",
            criadoPorNome = "Maria Silva",
            criadoPorEmail = "maria@crusoe.com",
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ProdutoDetalheSheet(
                    produto = produto,
                    isAdmin = true,
                    onDismiss = {},
                    onEditar = { edited = true },
                    onExcluir = { deleted = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("produto_detalhe_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("SKU 45678").assertIsDisplayed()
        composeTestRule.onNodeWithText("Óleo de Soja 900ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("produto_autor_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Adicionado por Maria Silva (maria@crusoe.com)").assertIsDisplayed()

        composeTestRule.onNodeWithTag("detalhe_editar_produto_button").performClick()
        assertTrue(edited)

        composeTestRule.onNodeWithTag("detalhe_excluir_produto_button").performClick()
        assertTrue(deleted)
    }

    @Test
    fun produtoDetalheSheet_naoAdminNaoVeQuemAdicionou() {
        val produto = ProdutoCatalogo(
            id = "p_1",
            sku = "45678",
            nomeItem = "Óleo de Soja 900ml",
            criadoPorNome = "Maria Silva",
            criadoPorEmail = "maria@crusoe.com",
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ProdutoDetalheSheet(
                    produto = produto,
                    isAdmin = false,
                    onDismiss = {},
                    onEditar = {},
                    onExcluir = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("produto_detalhe_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Óleo de Soja 900ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("produto_autor_text").assertDoesNotExist()
        composeTestRule.onNodeWithText("Adicionado por Maria Silva (maria@crusoe.com)").assertDoesNotExist()
    }

    @Test
    fun setoresPadrao_incluiCozinhaEAdminEmailValidaCorretamente() {
        assertTrue(TurnoLogDefaults.setoresPadrao.contains("Cozinha"))
        assertTrue(TurnoLogDefaults.isAdminEmail("henrysilva1707@gmail.com"))
        assertTrue(TurnoLogDefaults.isAdminEmail("  HENRYsilva1707@GMAIL.com "))
        assertEquals(false, TurnoLogDefaults.isAdminEmail("outro@gmail.com"))
        assertEquals(false, TurnoLogDefaults.isAdminEmail(null))
    }

    @Test
    fun contasConectadasBottomSheet_listaContasESelecionaParaFiltrar() {
        var selectedUid: String? = "nao_definido"
        var dismissed = false
        val contas = listOf(
            ContaConectadaResumo(
                userId = "uid_admin",
                nome = "Henry Silva",
                email = "henrysilva1707@gmail.com",
                registrosCount = 3,
                cargo = CargoPermissao.DEV,
                isCurrentUser = true,
            ),
            ContaConectadaResumo(
                userId = "uid_alice",
                nome = "Alice Pereira",
                email = "alice@crusoe.com",
                registrosCount = 2,
                cargo = CargoPermissao.USUARIO,
                isCurrentUser = false,
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ContasConectadasBottomSheet(
                    contas = contas,
                    selectedContaUserId = null,
                    totalRegistros = 5,
                    onDismiss = { dismissed = true },
                    onSelecionarConta = { selectedUid = it },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contas_conectadas_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Meus registros").assertIsDisplayed()
        composeTestRule.onNodeWithText("Henry Silva", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Alice Pereira").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 registros").assertIsDisplayed()

        composeTestRule.onNodeWithTag("contas_conectadas_list")
            .performScrollToNode(hasTestTag("conta_opcao_todas"))
        composeTestRule.onNodeWithTag("conta_opcao_todas").assertIsDisplayed()

        composeTestRule.onNodeWithTag("contas_conectadas_list")
            .performScrollToNode(hasTestTag("conta_opcao_uid_alice"))
        composeTestRule.onNodeWithTag("conta_opcao_uid_alice").performClick()
        assertEquals("uid_alice", selectedUid)
        assertTrue(dismissed)
    }

    @Test
    fun contasConectadasContent_selecionaContaDeOutroUsuarioEVolta() {
        var selectedUid: String? = "uid_admin"
        var backClicked = false
        val contas = listOf(
            ContaConectadaResumo(
                userId = "uid_admin",
                nome = "Henry Silva",
                email = "henrysilva1707@gmail.com",
                registrosCount = 3,
                cargo = CargoPermissao.DEV,
                isCurrentUser = true,
            ),
            ContaConectadaResumo(
                userId = "uid_alice",
                nome = "Alice Pereira",
                email = "alice@crusoe.com",
                registrosCount = 2,
                cargo = CargoPermissao.ADMIN,
                isCurrentUser = false,
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ContasConectadasContent(
                    contas = contas,
                    selectedContaUserId = "uid_admin",
                    totalRegistros = 5,
                    onNavigateBack = { backClicked = true },
                    onSelecionarConta = { selectedUid = it },
                    onVoltarParaMeusRegistros = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contas_conectadas_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Meus registros").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alice Pereira").assertIsDisplayed()

        composeTestRule.onNodeWithTag("conta_opcao_uid_alice").performClick()
        assertEquals("uid_alice", selectedUid)

        composeTestRule.onNodeWithTag("voltar_contas_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun viewModel_iniciaFiltrandoApenasPropriaContaEViaMenuAlternaEntreContas() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.turnolog.vxrpkq")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val app = FirebaseApp.getInstance()
        val db = FirebaseFirestore.getInstance(app, context.getString(R.string.firestore_database_id))
        val auth = FirebaseAuth.getInstance(app)
        val prefs = context.getSharedPreferences("test_default_conta_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val vm = TurnoLogViewModel(
            repository = TurnoLogRepository(db, auth),
            currentUserId = "uid_admin",
            prefs = prefs,
            currentUserEmail = "henrysilva1707@gmail.com",
        )

        assertEquals("uid_admin", vm.selectedContaUserId.value)

        vm.selecionarContaFiltro("uid_alice")
        assertEquals("uid_alice", vm.selectedContaUserId.value)

        vm.voltarParaMeusRegistros()
        assertEquals("uid_admin", vm.selectedContaUserId.value)
    }

    @Test
    fun contaFiltroSelectorCard_naoAbreContasAoTocarESomenteBotaoFecharLimpaFiltro() {
        var clearClicked = false
        val contas = listOf(
            ContaConectadaResumo(
                userId = "uid_alice",
                nome = "Alice Pereira",
                email = "alice@crusoe.com",
                registrosCount = 2,
                cargo = CargoPermissao.USUARIO,
                isCurrentUser = false,
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ContaFiltroSelectorCard(
                    contas = contas,
                    selectedContaUserId = "uid_alice",
                    totalRegistros = 5,
                    onLimparContaFiltro = { clearClicked = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("conta_filtro_selector")
            .assertIsDisplayed()
            .assertHasNoClickAction()
        composeTestRule.onNodeWithText("Alice Pereira").assertIsDisplayed()
        composeTestRule.onNodeWithText("alice@crusoe.com").assertIsDisplayed()

        composeTestRule.onNodeWithTag("limpar_conta_filtro_button").performClick()
        assertTrue(clearClicked)
    }

    @Test
    fun parseGitHubReleaseJson_identificaNovaVersaoEApkAsset() {
        val json = """
            {
              "tag_name": "v1.2.0",
              "name": "Crusoé Foods v1.2.0",
              "body": "Melhorias no controle de almoxarifado.",
              "html_url": "https://github.com/henry/crusoe/releases/tag/v1.2.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "crusoe-foods-1.2.0.apk",
                  "browser_download_url": "https://github.com/henry/crusoe/releases/download/v1.2.0/crusoe-foods-1.2.0.apk",
                  "size": 10485760
                }
              ]
            }
        """.trimIndent()

        val parsedNewer = parseGitHubReleaseJson(json, currentVersion = "1.0")
        assertEquals("1.2.0", parsedNewer?.versionLabel)
        assertEquals(true, parsedNewer?.isUpdateAvailable)
        assertEquals(
            "https://github.com/henry/crusoe/releases/download/v1.2.0/crusoe-foods-1.2.0.apk",
            parsedNewer?.downloadUrl,
        )

        val parsedSame = parseGitHubReleaseJson(json, currentVersion = "1.2.0")
        assertEquals(false, parsedSame?.isUpdateAvailable)
    }

    @Test
    fun updateAvailableBanner_exibeAvisoEAcionaBaixar() {
        val release = GitHubReleaseInfo(
            tagName = "v1.3.0",
            versionLabel = "1.3.0",
            title = "Versão 1.3.0",
            releaseNotes = "Novo suporte a atualizações automáticas.",
            htmlUrl = "https://github.com/henry/crusoe/releases/tag/v1.3.0",
            apkDownloadUrl = "https://github.com/henry/crusoe/releases/download/v1.3.0/app.apk",
            apkFileName = "app.apk",
            apkSizeBytes = 5_242_880L,
            isUpdateAvailable = true,
        )
        var bannerDownloadClicked = false

        composeTestRule.setContent {
            TurnoLogTheme {
                UpdateAvailableBanner(
                    updateState = UpdateCheckUiState(
                        repoSlug = "henry/crusoe",
                        currentVersion = "1.0",
                        latestRelease = release,
                    ),
                    onBaixarAtualizacaoClick = { bannerDownloadClicked = true },
                    onCancelarDownloadClick = {},
                    onVerDetalhesClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("update_available_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Atualização disponível: v1.3.0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("baixar_atualizacao_banner_button").performClick()
        assertTrue(bannerDownloadClicked)
    }

    @Test
    fun updateAvailableBanner_exibeProgressoECancelaDuranteDownloadEmSegundoPlano() {
        val release = GitHubReleaseInfo(
            tagName = "v1.3.0",
            versionLabel = "1.3.0",
            title = "Versão 1.3.0",
            releaseNotes = "Notas",
            htmlUrl = "https://github.com/henry/crusoe/releases/tag/v1.3.0",
            apkDownloadUrl = "https://github.com/henry/crusoe/releases/download/v1.3.0/app.apk",
            apkFileName = "app.apk",
            apkSizeBytes = 1000L,
            isUpdateAvailable = true,
        )
        var downloadState by mutableStateOf<UpdateDownloadState>(
            UpdateDownloadState.Downloading(bytesDownloaded = 450L, totalBytes = 1000L)
        )
        var cancelClicked = false
        var installClicked = false

        composeTestRule.setContent {
            TurnoLogTheme {
                UpdateAvailableBanner(
                    updateState = UpdateCheckUiState(
                        repoSlug = "henry/crusoe",
                        currentVersion = "1.0",
                        latestRelease = release,
                        downloadState = downloadState,
                    ),
                    onBaixarAtualizacaoClick = { installClicked = true },
                    onCancelarDownloadClick = { cancelClicked = true },
                    onVerDetalhesClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("download_progress_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancelar_download_banner_button").performClick()
        assertTrue(cancelClicked)

        downloadState = UpdateDownloadState.ReadyToInstall(
            filePath = "/tmp/app.apk",
            fileName = "app.apk",
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("instalar_atualizacao_banner_button").performClick()
        assertTrue(installClicked)
    }

    @Test
    fun updateAvailableDialog_exibeNotasEAcionaBaixarOuDispensar() {
        val release = GitHubReleaseInfo(
            tagName = "v1.3.0",
            versionLabel = "1.3.0",
            title = "Versão 1.3.0",
            releaseNotes = "Novo suporte a atualizações automáticas.",
            htmlUrl = "https://github.com/henry/crusoe/releases/tag/v1.3.0",
            apkDownloadUrl = "https://github.com/henry/crusoe/releases/download/v1.3.0/app.apk",
            apkFileName = "app.apk",
            apkSizeBytes = 5_242_880L,
            isUpdateAvailable = true,
        )
        var dialogDownloadClicked = false
        var dialogDismissed = false

        composeTestRule.setContent {
            TurnoLogTheme {
                UpdateAvailableDialog(
                    currentVersion = "1.0",
                    release = release,
                    onBaixarAtualizacaoClick = { dialogDownloadClicked = true },
                    onCancelarDownloadClick = {},
                    onDismiss = { dialogDismissed = true },
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("atualizacao_disponivel_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("baixar_atualizacao_dialog_button").performClick()
        assertTrue(dialogDownloadClicked)
        composeTestRule.onNodeWithTag("dispensar_atualizacao_dialog_button").performClick()
        assertTrue(dialogDismissed)
    }

    @Test
    fun atualizacoesGitHubBottomSheet_ocultaConfiguracaoDeRepositorioParaTodos() {
        var checkedNow = false

        composeTestRule.setContent {
            TurnoLogTheme {
                AtualizacoesGitHubBottomSheet(
                    updateState = UpdateCheckUiState(
                        repoSlug = "byhenriquesilva/CrusoeFoods",
                        currentVersion = "1.1.9",
                    ),
                    isAdmin = true,
                    onDismiss = {},
                    onVerificarAgora = { checkedNow = true },
                    onBaixarAtualizacao = {},
                    onCancelarDownload = {},
                    onSalvarRepositorioGithub = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("atualizacoes_github_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("github_repo_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("salvar_github_repo_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Repositório de Releases (GitHub)").assertDoesNotExist()
        composeTestRule.onNodeWithTag("verificar_atualizacao_button").assertIsDisplayed().performClick()
        assertTrue(checkedNow)
    }

    @Test
    fun androidApkDownloader_segueRedirecionamentoEValidaCabecalhoApk() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempCache = File(context.cacheDir, "apk_dl_test_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        val fakeApkBytes = ByteArray(256) { index -> index.toByte() }.apply {
            this[0] = 0x50 // 'P'
            this[1] = 0x4B // 'K'
            this[2] = 0x03
            this[3] = 0x04
        }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        server.createContext("/release/redirect") { exchange ->
            exchange.responseHeaders.add("Location", "http://127.0.0.1:$port/cdn/app.apk")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/cdn/app.apk") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/vnd.android.package-archive")
            exchange.sendResponseHeaders(200, fakeApkBytes.size.toLong())
            exchange.responseBody.use { it.write(fakeApkBytes) }
        }
        server.createContext("/cdn/invalido.html") { exchange ->
            val html = "<html>not an apk</html>".toByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.start()

        try {
            val downloader = AndroidApkDownloader(tempCache)
            var lastProgressBytes = -1L
            val okResult = downloader.downloadApk(
                downloadUrl = "http://127.0.0.1:$port/release/redirect",
                fileName = "crusoe-1.5.0.apk",
                expectedSizeBytes = fakeApkBytes.size.toLong(),
                onProgress = { downloaded, _ -> lastProgressBytes = downloaded },
            )
            assertTrue(okResult.isSuccess)
            val downloadedFile = okResult.getOrThrow()
            assertTrue(downloadedFile.exists())
            assertEquals(fakeApkBytes.size.toLong(), downloadedFile.length())
            assertEquals(fakeApkBytes.size.toLong(), lastProgressBytes)

            val invalidResult = downloader.downloadApk(
                downloadUrl = "http://127.0.0.1:$port/cdn/invalido.html",
                fileName = "broken.apk",
                expectedSizeBytes = null,
                onProgress = { _, _ -> },
            )
            assertTrue(invalidResult.isFailure)
        } finally {
            server.stop(0)
            tempCache.deleteRecursively()
        }
    }

    @Test
    fun viewModel_verificaAtualizacaoNoGithubEBaixaApkEmSegundoPlano() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.turnolog.vxrpkq")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val app = FirebaseApp.getInstance()
        val db = FirebaseFirestore.getInstance(app, context.getString(R.string.firestore_database_id))
        val auth = FirebaseAuth.getInstance(app)
        val prefs = context.getSharedPreferences("test_update_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().putString("github_update_repo_global", "henry/crusoe").commit()

        val downloadedFile = File(context.cacheDir, "vm_test_update.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }

        val fakeFetcher = object : GitHubReleaseFetcher {
            override suspend fun fetchLatestRelease(
                repoSlug: String,
                currentVersion: String,
            ): Result<GitHubReleaseInfo> = Result.success(
                GitHubReleaseInfo(
                    tagName = "v1.5.0",
                    versionLabel = "1.5.0",
                    title = "v1.5.0",
                    releaseNotes = "Correções gerais",
                    htmlUrl = "https://github.com/$repoSlug/releases/tag/v1.5.0",
                    apkDownloadUrl = "https://github.com/$repoSlug/releases/download/v1.5.0/app.apk",
                    apkFileName = "app.apk",
                    apkSizeBytes = 4L,
                    isUpdateAvailable = true,
                )
            )
        }

        val fakeDownloader = object : ApkDownloader {
            override suspend fun downloadApk(
                downloadUrl: String,
                fileName: String,
                expectedSizeBytes: Long?,
                onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
            ): Result<File> {
                onProgress(2L, 4L)
                onProgress(4L, 4L)
                return Result.success(downloadedFile)
            }
        }

        try {
            val vm = TurnoLogViewModel(
                repository = TurnoLogRepository(db, auth),
                currentUserId = "uid_update_test",
                prefs = prefs,
                currentAppVersion = "1.0",
                gitHubReleaseFetcher = fakeFetcher,
                apkDownloader = fakeDownloader,
            )
            vm.verificarAtualizacoes(silent = false)

            val checkDeadline = System.currentTimeMillis() + 3000L
            while (!vm.updateState.value.hasUpdate && System.currentTimeMillis() < checkDeadline) {
                Thread.sleep(20)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            }

            assertTrue(vm.updateState.value.hasUpdate)
            assertTrue(vm.showUpdatePromptDialog.value)

            vm.baixarEInstalarAtualizacao()
            val dlDeadline = System.currentTimeMillis() + 3000L
            while (vm.updateState.value.downloadState !is UpdateDownloadState.ReadyToInstall &&
                System.currentTimeMillis() < dlDeadline
            ) {
                Thread.sleep(20)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            }

            val ready = vm.updateState.value.downloadState as UpdateDownloadState.ReadyToInstall
            assertEquals(downloadedFile.absolutePath, ready.filePath)
            assertEquals(downloadedFile.absolutePath, vm.pendingApkInstall.value?.absolutePath)

            vm.consumirInstalacaoApk()
            assertEquals(null, vm.pendingApkInstall.value)
        } finally {
            downloadedFile.delete()
        }
    }

    @Test
    fun viewModel_retornaErroQuandoReleaseNaoTemApkAnexado() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.turnolog.vxrpkq")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val app = FirebaseApp.getInstance()
        val db = FirebaseFirestore.getInstance(app, context.getString(R.string.firestore_database_id))
        val auth = FirebaseAuth.getInstance(app)
        val prefs = context.getSharedPreferences("test_update_no_apk_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().putString("github_update_repo_global", "henry/crusoe").commit()

        val noApkFetcher = object : GitHubReleaseFetcher {
            override suspend fun fetchLatestRelease(
                repoSlug: String,
                currentVersion: String,
            ): Result<GitHubReleaseInfo> = Result.success(
                GitHubReleaseInfo(
                    tagName = "v1.6.0",
                    versionLabel = "1.6.0",
                    title = "v1.6.0",
                    releaseNotes = "Sem APK",
                    htmlUrl = "https://github.com/$repoSlug/releases/tag/v1.6.0",
                    apkDownloadUrl = null,
                    isUpdateAvailable = true,
                )
            )
        }

        val vm = TurnoLogViewModel(
            repository = TurnoLogRepository(db, auth),
            currentUserId = "uid_update_no_apk",
            prefs = prefs,
            currentAppVersion = "1.0",
            gitHubReleaseFetcher = noApkFetcher,
        )
        vm.verificarAtualizacoes(silent = false)

        val deadline = System.currentTimeMillis() + 3000L
        while (!vm.updateState.value.hasUpdate && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }

        vm.baixarEInstalarAtualizacao()
        assertTrue(vm.updateState.value.downloadState is UpdateDownloadState.Error)
        assertEquals(null, vm.pendingApkInstall.value)
    }

    @Test
    fun movimentacaoFormSheet_aoEditarEDigitarOutroItem_limpaProdutoIdAntigo() {
        var submittedSku: String? = null
        var submittedDesc: String? = null
        var submittedProdutoId: String? = "nao_enviado"

        val movExistente = Movimentacao(
            id = "m_edit_1",
            registroDiarioId = "r_1",
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "12345",
            descricao = "Óleo Original",
            lote = "L-01",
            quantidade = 10L,
            numeroPaletes = 1L,
            produtoId = "prod_antigo_123",
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    movimentacaoParaEditar = movExistente,
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { sku, desc, _, _, _, produtoId, _ ->
                        submittedSku = sku
                        submittedDesc = desc
                        submittedProdutoId = produtoId
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_descricao").performTextInput(" Alterado")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        assertEquals("12345", submittedSku)
        assertTrue(submittedDesc?.contains("Alterado") == true)
        assertEquals("", submittedProdutoId)
    }

    @Test
    fun movimentacaoFormSheet_respeitaLimitesDeTextoEQuantidade() {
        var submittedCount = 0

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, _ -> submittedCount++ },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("1".repeat(80))
        composeTestRule.onNodeWithText("${TurnoLogLimits.MAX_SKU_LENGTH}/${TurnoLogLimits.MAX_SKU_LENGTH}")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("Item válido")
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("10000001")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        assertEquals(0, submittedCount)
        composeTestRule.onNodeWithText("A quantidade máxima permitida é 10.000.000.").assertIsDisplayed()
    }

    @Test
    fun androidApkDownloader_rejeitaUrlHttpExternaMasPermiteLocalhost() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val downloader = AndroidApkDownloader(context.cacheDir)
        val res = downloader.downloadApk(
            downloadUrl = "http://example.com/evil.apk",
            fileName = "evil.apk",
            expectedSizeBytes = null,
            onProgress = { _, _ -> },
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun viewModel_atualizarProdutoSemIdDefineErroSemFecharApp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.turnolog.vxrpkq")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val app = FirebaseApp.getInstance()
        val db = FirebaseFirestore.getInstance(app, context.getString(R.string.firestore_database_id))
        val auth = FirebaseAuth.getInstance(app)
        val prefs = context.getSharedPreferences("test_blank_prod_id_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val vm = TurnoLogViewModel(
            repository = TurnoLogRepository(db, auth),
            currentUserId = "uid_prod_test",
            prefs = prefs,
        )

        var successCalled = false
        vm.atualizarProduto(
            produto = ProdutoCatalogo(id = "", sku = "111", nomeItem = "Sem ID"),
            novoSku = "111",
            novoNomeItem = "Novo Nome",
            onSuccess = { successCalled = true },
        )

        assertEquals(false, successCalled)
        assertEquals("ID do produto inválido para edição.", vm.actionError.value)
    }

    @Test
    fun registroResumoCard_naoExibeOpcaoDuplicarNoMenu() {
        val resumo = RegistroDiarioResumo(
            registro = RegistroDiario(
                id = "reg_dup_1",
                dataReferencia = "2026-11-15",
                turno = "1º Turno",
                setor = "Cozinha",
            ),
            saidasCount = 3,
            retornosCount = 1,
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                RegistroResumoCard(
                    resumo = resumo,
                    onAbrirClick = {},
                    onEditarClick = {},
                    onExcluirClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("registro_menu_reg_dup_1").performClick()
        composeTestRule.onNodeWithTag("registro_duplicar_reg_dup_1").assertDoesNotExist()
    }

    @Test
    fun skuAgrupadoCard_exibeBotaoDuplicarEmCadaItemEAcionaCallback() {
        val mov = Movimentacao(
            id = "mov_1",
            sku = "12345",
            descricao = "Óleo de Algodão",
            lote = "L-1",
            quantidade = 100L,
            numeroPaletes = 2L,
            tipo = TipoMovimentacao.SAIDA.code,
            produtoId = "prod_1",
        )
        val skuGrupo = agruparMovimentacoesPorSkuELote(listOf(mov)).single()
        var duplicatedMov: Movimentacao? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                SkuAgrupadoCard(
                    skuGrupo = skuGrupo,
                    accentColor = Color(0xFF006D77),
                    onDuplicateMovimentacao = { duplicatedMov = it },
                    onEditMovimentacao = {},
                    onDeleteMovimentacao = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sku_card_12345").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lote_card_12345_L-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("duplicar_lancamento_mov_1").assertIsDisplayed().performClick()

        assertEquals("mov_1", duplicatedMov?.id)
        assertEquals("prod_1", duplicatedMov?.produtoId)
    }

    @Test
    fun skuAgrupadoCard_exibeBasicoEOrdemInlineEAoClicarAbreTelaSomenteVisualizacao() {
        val mov = Movimentacao(
            id = "mov_pal_1",
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            tipo = TipoMovimentacao.SAIDA.code,
            materiaPrima = "LI607221",
            numeroPrensa = "01",
            numeroOrdem = "18",
            dataFabricacao = "29.09.2026",
            horaCriacao = "18:38:10",
            paleteMp = "2603380-2642546-003",
            sscc = "378989431633758378",
            codigoBarras = "(00)378989431633758378",
        )
        val skuGrupo = agruparMovimentacoesPorSkuELote(listOf(mov)).single()

        composeTestRule.setContent {
            var viewingMov by androidx.compose.runtime.remember {
                mutableStateOf<Movimentacao?>(null)
            }
            TurnoLogTheme {
                Column(modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
                    SkuAgrupadoCard(
                        skuGrupo = skuGrupo,
                        accentColor = Color(0xFF006D77),
                        onViewMovimentacao = { viewingMov = it },
                        onEditMovimentacao = {},
                        onDeleteMovimentacao = {},
                    )
                }
                if (viewingMov != null) {
                    MovimentacaoDetalheDialog(
                        movimentacao = viewingMov!!,
                        onDismiss = { viewingMov = null },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sku_card_2600040").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lote_card_2600040_LO6-272").performClick()
        composeTestRule.waitForIdle()

        // Na lista individual: quantidade, número de paletes, lote, nº de ordem e data/hora (sem repetir SKU e descrição)
        composeTestRule.onNodeWithText("6.300 un • 1 palete").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lote LO6-272").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ordem 18").assertIsDisplayed()
        composeTestRule.onNodeWithText("SKU 2600040 • Lote LO6-272").assertDoesNotExist()
        composeTestRule.onNodeWithText("CP RO-170 AT SOLIDO OLEO").assertDoesNotExist()
        composeTestRule.onNodeWithText("LI607221").assertDoesNotExist()
        composeTestRule.onNodeWithText("2603380-2642546-003").assertDoesNotExist()
        composeTestRule.onNodeWithText("378989431633758378").assertDoesNotExist()

        // Ao clicar no palete, abre a tela somente visualização com todos os dados
        composeTestRule.onNodeWithTag("lancamento_item_mov_pal_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("movimentacao_detalhe_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Somente visualização").assertIsDisplayed()
        composeTestRule.onNodeWithText("2600040").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("CP RO-170 AT SOLIDO OLEO").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("LI607221").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("01").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("18").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("29.09.2026").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("18:38:10").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("2603380-2642546-003").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("378989431633758378").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("(00)378989431633758378").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("fechar_detalhe_movimentacao_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("movimentacao_detalhe_screen").assertDoesNotExist()
    }

    @Test
    fun movimentacaoFormSheet_expandeCamposDaFolhaEEnviaPalletDetails() {
        var submittedDetails: PalletDetails? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, details ->
                        submittedDetails = details
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("2600040")
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("CP RO-170 AT SOLIDO OLEO")
        composeTestRule.onNodeWithTag("input_lote").performTextInput("LO6-272")
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("6300")

        composeTestRule.onNodeWithTag("toggle_dados_palete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("input_materia_prima").performScrollTo().performTextInput("li607221")
        composeTestRule.onNodeWithTag("input_numero_prensa").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_numero_prensa").performScrollTo().performTextInput("01")
        composeTestRule.onNodeWithTag("input_numero_ordem").performScrollTo().performTextInput("18")
        composeTestRule.onNodeWithTag("input_data_fabricacao").performScrollTo().performTextInput("29.09.2026")
        composeTestRule.onNodeWithTag("input_hora_criacao").performScrollTo().performTextInput("18:38:10")
        composeTestRule.onNodeWithTag("input_palete_mp").performScrollTo().performTextInput("2603380-2642546-003")
        composeTestRule.onNodeWithTag("input_sscc").performScrollTo().performTextInput("378989431633758378")
        composeTestRule.onNodeWithTag("input_codigo_barras").performScrollTo().performTextInput("(00)378989431633758378")

        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("LI607221", submittedDetails?.materiaPrima)
        assertEquals("01", submittedDetails?.numeroPrensa)
        assertEquals("18", submittedDetails?.numeroOrdem)
        assertEquals("29.09.2026", submittedDetails?.dataFabricacao)
        assertEquals("18:38:10", submittedDetails?.horaCriacao)
        assertEquals("2603380-2642546-003", submittedDetails?.paleteMp)
        assertEquals("378989431633758378", submittedDetails?.sscc)
        assertEquals("(00)378989431633758378", submittedDetails?.codigoBarras)
    }

    @Test
    fun movimentacaoFormSheet_numeroOrdemNoFormularioPrincipalEOpcional() {
        var lastSubmittedDetails: PalletDetails? = null
        var submitCount = 0

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormSheet(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, details ->
                        submitCount++
                        lastSubmittedDetails = details
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        // Campo de Nº de Ordem disponível diretamente sem expandir dados extras do palete
        composeTestRule.onNodeWithTag("input_materia_prima").assertDoesNotExist()
        composeTestRule.onNodeWithTag("input_numero_ordem").performScrollTo().assertIsDisplayed()

        // Envio sem preencher Nº de Ordem (não obrigatório)
        composeTestRule.onNodeWithTag("input_sku").performScrollTo().performTextInput("2600040")
        composeTestRule.onNodeWithTag("input_descricao").performScrollTo().performTextInput("CP RO-170")
        composeTestRule.onNodeWithTag("input_quantidade").performScrollTo().performTextInput("500")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, submitCount)
        assertEquals("", lastSubmittedDetails?.numeroOrdem)

        // Preenche Nº de Ordem no campo principal sem expandir os dados extras (aceita apenas dígitos)
        composeTestRule.onNodeWithTag("input_numero_ordem").performScrollTo().performTextInput("4a2b")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, submitCount)
        assertEquals("42", lastSubmittedDetails?.numeroOrdem)
    }

    @Test
    fun parseScannedPalletJson_extraiTodosOsCamposDaFolhaDePalete() {
        val json = """
            {
              "referencia": "2600040",
              "lote": "LO6-272",
              "descricao": "CP RO-170 AT SOLIDO OLEO",
              "quantidade": 6300,
              "materiaPrima": "li607221",
              "numeroPrensa": "01",
              "numeroOrdem": "18",
              "dataFabricacao": "29.09.2026",
              "horaCriacao": "18:38:10",
              "paleteMp": "2603380-2642546-003",
              "sscc": "378989431633758378",
              "codigoBarras": "(00)378989431633758378"
            }
        """.trimIndent()

        val parsed = parseScannedPalletJson(json)
        assertEquals("2600040", parsed.referencia)
        assertEquals("LO6-272", parsed.lote)
        assertEquals("CP RO-170 AT SOLIDO OLEO", parsed.descricao)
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
    fun parseScannedPalletJson_derivaSsccQuandoSomenteCodigoBarrasPresente() {
        val json = """
            {
              "referencia": "2600040",
              "lote": "LO6-272",
              "descricao": "CP RO-170 AT SOLIDO OLEO",
              "quantidade": "6.300",
              "sscc": "",
              "codigoBarras": "(00)378989431633758378"
            }
        """.trimIndent()

        val parsed = parseScannedPalletJson(json)
        assertEquals(6300L, parsed.quantidade)
        assertEquals("378989431633758378", parsed.palletDetails.sscc)
        assertEquals("(00)378989431633758378", parsed.palletDetails.codigoBarras)

        val jsonWithMpBleed = """
            {
              "referencia": "2600181",
              "lote": "L06-337",
              "descricao": "CP RO-170 AT SOL SOJA L. GLUTEN",
              "quantidade": 5880,
              "materiaPrima": "LI611302",
              "numeroPrensa": "01",
              "numeroOrdem": "LI611302",
              "sscc": "378989431633910769",
              "codigoBarras": "(00)378989431633910769"
            }
        """.trimIndent()
        val parsedNoBleed = parseScannedPalletJson(jsonWithMpBleed)
        assertEquals("LI611302", parsedNoBleed.palletDetails.materiaPrima)
        assertEquals("", parsedNoBleed.palletDetails.numeroOrdem)
    }

    @Test
    fun palletScannerDialog_exibeConfirmacaoDeLeituraEDesabilitaBotaoDuranteProcessamento() {
        composeTestRule.mainClock.autoAdvance = false
        var scanningState by mutableStateOf(false)

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.PalletScannerDialog(
                    selectedTab = TipoMovimentacao.SAIDA,
                    onSelectTab = {},
                    isScanning = scanningState,
                    scanError = null,
                    onClearError = {},
                    onBitmapCaptured = { _, _ -> },
                    onDismiss = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("capturar_folha_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("scanner_analisando_overlay").assertDoesNotExist()

        composeTestRule.runOnUiThread {
            scanningState = true
        }
        composeTestRule.mainClock.advanceTimeBy(100)

        composeTestRule.onNodeWithTag("scanner_analisando_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Identificando dados da folha...").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capturar_folha_button").assertIsNotEnabled()
    }

    @Test
    fun registroResumoCard_exibeOpcaoExportarNoMenuEAcionaCallback() {
        val resumo = RegistroDiarioResumo(
            registro = RegistroDiario(
                id = "reg_exp_1",
                dataReferencia = "2026-12-10",
                turno = "1º Turno",
                setor = "Cozinha",
            ),
            saidasCount = 3,
            retornosCount = 1,
        )
        var exportedClicked = false

        composeTestRule.setContent {
            TurnoLogTheme {
                RegistroResumoCard(
                    resumo = resumo,
                    onAbrirClick = {},
                    onEditarClick = {},
                    onExportarClick = { exportedClicked = true },
                    onExcluirClick = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("registro_menu_reg_exp_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("registro_exportar_reg_exp_1").assertIsDisplayed().performClick()

        assertTrue(exportedClicked)
    }

    @Test
    fun reportExporter_salvaArquivoECriaIntentDeCompartilhamentoValido() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reg = RegistroDiario(
            id = "reg_exp_2",
            dataReferencia = "2026-12-10",
            turno = "1º Turno",
            setor = "Extrusão",
        )
        val movs = listOf(
            Movimentacao(
                id = "m1",
                tipo = TipoMovimentacao.SAIDA.code,
                sku = "2600040",
                descricao = "CP RO-170",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
            )
        )

        val result = runBlocking {
            com.example.data.export.ReportExporter.exportRegistroReportToDevice(
                context = context,
                registro = reg,
                movimentacoes = movs,
                format = com.example.data.export.ExportFormat.EXCEL,
            )
        }
        assertTrue(result.isSuccess)
        val exported = result.getOrThrow()
        assertTrue(exported.shareFile.exists())
        assertTrue(exported.shareFile.length() > 500L)
        assertTrue(exported.fileName.endsWith(".xlsx"))

        val shareIntent = com.example.data.export.ReportExporter.buildShareIntent(context, exported)
        assertEquals(android.content.Intent.ACTION_CHOOSER, shareIntent.action)
        val innerIntent = shareIntent.getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)
        assertEquals(android.content.Intent.ACTION_SEND, innerIntent?.action)
        assertEquals(com.example.data.export.ExportFormat.EXCEL.mimeType, innerIntent?.type)
        val streamUri = innerIntent?.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
        assertTrue(streamUri != null && streamUri.toString().contains("fileprovider"))
    }

    @Test
    fun exportarRelatorioDialog_permiteEscolherFormatoEExibeBotaoCompartilhar() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reg = RegistroDiario(
            id = "reg_exp_3",
            dataReferencia = "2026-12-10",
            turno = "2º Turno",
            setor = "Cozinha",
        )
        val resumo = RegistroDiarioResumo(
            registro = reg,
            saidasCount = 1,
            retornosCount = 0,
        )
        var exportState by mutableStateOf<com.example.ui.viewmodel.ExportUiState>(
            com.example.ui.viewmodel.ExportUiState.Idle
        )
        var shareTriggered = false

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.ExportarRelatorioDialog(
                    resumo = resumo,
                    exportState = exportState,
                    onSelectFormat = { fmt ->
                        val exported = runBlocking {
                            com.example.data.export.ReportExporter.exportRegistroReportToDevice(
                                context = context,
                                registro = reg,
                                movimentacoes = emptyList(),
                                format = fmt,
                            ).getOrThrow()
                        }
                        exportState = com.example.ui.viewmodel.ExportUiState.Success(exported)
                    },
                    onShareClick = { shareTriggered = true },
                    onOpenFileClick = {},
                    onRetryReset = {},
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("exportar_word_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("exportar_excel_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Relatório salvo no celular!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Compartilhar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("compartilhar_relatorio_button").assertIsDisplayed().performClick()
        assertTrue(shareTriggered)
    }

    @Test
    fun configureAppCheck_usaRecaptchaSemTokenDeHarnessEPersisteQuandoTokenPresente() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:107969794634:android:c8b704b51ed8c997f24cb3")
                    .setProjectId("gen-lang-client-0388656898")
                    .setApiKey("fake-api-key")
                    .build()
            )!!
        } else {
            FirebaseApp.getInstance()
        }
        val persistenceKey = app.persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences("turnolog_app_check_meta", Context.MODE_PRIVATE)
        debugPrefs.edit().clear().commit()
        metaPrefs.edit().clear().commit()

        // Sem token de harness (ex.: APK debug instalado direto no celular físico) -> usa reCAPTCHA Enterprise
        val withoutToken = com.example.auth.configureAppCheck(context, null)
        assertEquals(com.example.auth.AppCheckInstalledProvider.RECAPTCHA, withoutToken)
        assertEquals(null, debugPrefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))

        // Com token no Intent (emulador / suite de testes) -> salva sincronamente e instala DebugAppCheckProviderFactory
        val harnessIntent = android.content.Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "harness-secret-uuid")
        val withToken = com.example.auth.configureAppCheck(context, harnessIntent)
        assertEquals(com.example.auth.AppCheckInstalledProvider.DEBUG_HARNESS, withToken)
        assertEquals("harness-secret-uuid", debugPrefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))

        // Reabertura subsequente preserva o token verificado de harness
        val subsequent = com.example.auth.configureAppCheck(context, null)
        assertEquals(com.example.auth.AppCheckInstalledProvider.DEBUG_HARNESS, subsequent)
    }

    @Test
    fun contasConectadasContent_somenteDevAlteraTagsDePermissao() {
        var canEditRoles by mutableStateOf(true)
        var alteredTargetUid: String? = null
        var alteredCargo: CargoPermissao? = null
        val contas = listOf(
            ContaConectadaResumo(
                userId = "uid_dev",
                nome = "Henry Silva",
                email = "henrysilva1707@gmail.com",
                registrosCount = 4,
                cargo = CargoPermissao.DEV,
                isCurrentUser = true,
            ),
            ContaConectadaResumo(
                userId = "uid_bob",
                nome = "Bob Souza",
                email = "bob@crusoe.com",
                registrosCount = 1,
                cargo = CargoPermissao.USUARIO,
                isCurrentUser = false,
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ContasConectadasContent(
                    contas = contas,
                    selectedContaUserId = "uid_dev",
                    totalRegistros = 5,
                    canEditRoles = canEditRoles,
                    onNavigateBack = {},
                    onSelecionarConta = {},
                    onAlterarCargo = { conta, cargo ->
                        alteredTargetUid = conta.userId
                        alteredCargo = cargo
                    },
                    onVoltarParaMeusRegistros = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("role_legend_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEV").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editar_cargo_uid_dev").assertDoesNotExist()
        composeTestRule.onNodeWithTag("contas_conectadas_screen_list")
            .performScrollToNode(hasTestTag("conta_opcao_uid_bob"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("USUÁRIO").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editar_cargo_uid_bob").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gerenciar_cargo_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cargo_option_admin_uid_bob").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirmar_cargo_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals("uid_bob", alteredTargetUid)
        assertEquals(CargoPermissao.ADMIN, alteredCargo)

        // Quando não é DEV (ex.: ADMIN), botão de editar tags e banner não aparecem
        canEditRoles = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editar_cargo_uid_bob").assertDoesNotExist()
        composeTestRule.onNodeWithTag("role_legend_banner").assertDoesNotExist()
    }

    @Test
    fun gerenciarSetoresContent_permiteAdicionarEditarEExcluirSetores() {
        var addedNome: String? = null
        var editedPair: Pair<String, String>? = null
        var deletedId: String? = null
        val setores = listOf(
            SetorCadastrado(id = "s_coz", userId = "uid_1", nome = "Cozinha"),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                GerenciarSetoresContent(
                    setores = setores,
                    actionError = null,
                    onAdicionarSetor = { nome, onDone ->
                        addedNome = nome
                        onDone()
                    },
                    onEditarSetor = { id, novoNome, onDone ->
                        editedPair = id to novoNome
                        onDone()
                    },
                    onExcluirSetor = { id -> deletedId = id },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("novo_setor_input").performTextInput("Expedição")
        composeTestRule.onNodeWithTag("adicionar_setor_button").performClick()
        assertEquals("Expedição", addedNome)

        composeTestRule.onNodeWithTag("editar_setor_s_coz").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editar_setor_input").performTextClearance()
        composeTestRule.onNodeWithTag("editar_setor_input").performTextInput("Cozinha Industrial")
        composeTestRule.onNodeWithTag("salvar_editar_setor_button").performClick()
        assertEquals("s_coz" to "Cozinha Industrial", editedPair)

        composeTestRule.onNodeWithTag("excluir_setor_s_coz").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirmar_excluir_setor_button").performClick()
        assertEquals("s_coz", deletedId)
    }

    @Test
    fun gerenciarSetoresContent_exibeErroDeCarregamentoComBotaoTentarNovamente() {
        var retried = false
        composeTestRule.setContent {
            TurnoLogTheme {
                GerenciarSetoresContent(
                    setores = emptyList(),
                    actionError = null,
                    loadError = "Sem permissão para carregar os setores no Firebase.",
                    onAdicionarSetor = { _, _ -> },
                    onEditarSetor = { _, _, _ -> },
                    onExcluirSetor = {},
                    onRetryLoad = { retried = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("setores_load_error_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("recarregar_setores_button").performScrollTo().performClick()
        assertTrue(retried)
    }

    @Test
    fun palletScannerDialog_exibeAlertaDeSsccDuplicadoNoMesmoTipo() {
        val existingSaida = Movimentacao(
            id = "m_dup",
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            sscc = "378989431633758378",
        )
        val detected = ParsedGs1Barcode(
            rawValue = "(00)378989431633758378",
            displayCode = "(00)378989431633758378",
            sscc = "378989431633758378",
            formatLabel = "GS1-128",
            isGs1Format = true,
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                PalletScannerDialog(
                    selectedTab = TipoMovimentacao.SAIDA,
                    onSelectTab = {},
                    isScanning = false,
                    scanError = null,
                    movimentacoesMesmoTipo = listOf(existingSaida),
                    movimentacoesConhecidas = listOf(existingSaida),
                    isOnline = false,
                    initialDetectedBarcode = detected,
                    onClearError = {},
                    onBitmapCaptured = { _, _ -> },
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scanner_offline_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scanner_sscc_duplicado_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("SSCC já lançado em SAÍDAS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scanner_sscc_match_card").assertDoesNotExist()
    }

    @Test
    fun palletScannerDialog_exibeMatchDeRetornoOfflineEPermiteSalvarEmUmToque() {
        var quickSavedSscc: String? = null
        var matchedId: String? = null
        val shippedSaida = Movimentacao(
            id = "m_saida_origem",
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            sscc = "378989431633758378",
        )
        val detected = ParsedGs1Barcode(
            rawValue = "(00)378989431633758378",
            displayCode = "(00)378989431633758378",
            sscc = "378989431633758378",
            formatLabel = "GS1-128",
            isGs1Format = true,
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                PalletScannerDialog(
                    selectedTab = TipoMovimentacao.RETORNO,
                    onSelectTab = {},
                    isScanning = false,
                    scanError = null,
                    movimentacoesMesmoTipo = emptyList(),
                    movimentacoesConhecidas = listOf(shippedSaida),
                    isOnline = false,
                    initialDetectedBarcode = detected,
                    onClearError = {},
                    onBitmapCaptured = { _, _ -> },
                    onQuickSaveFromBarcode = { barcode, matched ->
                        quickSavedSscc = barcode.sscc
                        matchedId = matched?.id
                    },
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scanner_sscc_match_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Palete encontrado • Retorno rápido offline").assertIsDisplayed()
        composeTestRule.onNodeWithTag("usar_palete_sscc_button").assertIsDisplayed().performClick()

        assertEquals("378989431633758378", quickSavedSscc)
        assertEquals("m_saida_origem", matchedId)
    }

    @Test
    fun palletScannerDialog_semBotaoModoContinuoExibeFilaERevisaoSempreAtivos() {
        var reviewOpened = false
        val shippedSaida = Movimentacao(
            id = "m_saida_cont",
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            sscc = "378989431633758378",
        )
        val detected = ParsedGs1Barcode(
            rawValue = "(00)378989431633758378",
            displayCode = "(00)378989431633758378",
            sscc = "378989431633758378",
            formatLabel = "GS1-128",
            isGs1Format = true,
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                PalletScannerDialog(
                    selectedTab = TipoMovimentacao.RETORNO,
                    onSelectTab = {},
                    isScanning = false,
                    scanError = null,
                    movimentacoesMesmoTipo = emptyList(),
                    movimentacoesConhecidas = listOf(shippedSaida),
                    continuousQueueCount = 2,
                    lastContinuousFeedback = "Adicionado à fila: SKU 2600040",
                    onOpenContinuousReview = { reviewOpened = true },
                    initialDetectedBarcode = detected,
                    onClearError = {},
                    onBitmapCaptured = { _, _ -> },
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Escanear").assertIsDisplayed()
        composeTestRule.onNodeWithText("Escanear Folha de Palete").assertDoesNotExist()
        composeTestRule.onNodeWithText("Modo Escaneamento Contínuo").assertDoesNotExist()
        composeTestRule.onNodeWithTag("scanner_galeria_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capturar_folha_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scanner_camera_sistema_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("scanner_modo_continuo_switch").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Modo contínuo desativado").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Modo contínuo ativado").assertDoesNotExist()

        composeTestRule.onNodeWithTag("scanner_continuo_feedback_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("revisar_palete_sscc_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Revisar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("usar_palete_sscc_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Adicionar à fila").assertIsDisplayed()
        composeTestRule.onNodeWithTag("concluir_escaneamento_continuo_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()

        assertTrue(reviewOpened)
    }

    @Test
    fun continuousScanReviewDialog_permiteEditarExcluirEConfirmarAposCompletar() {
        var queue by mutableStateOf(
            listOf(
                ContinuousScanItem(
                    localId = "item_1",
                    tipo = TipoMovimentacao.SAIDA,
                    sku = "2600040",
                    descricao = "CP RO-170 AT SOLIDO OLEO",
                    lote = "LO6-272",
                    quantidade = 6300L,
                    numeroPaletes = 1L,
                    matchedBySscc = true,
                ),
                ContinuousScanItem(
                    localId = "item_2",
                    tipo = TipoMovimentacao.SAIDA,
                    sku = "2600099",
                    descricao = "",
                    lote = "LO6-300",
                    quantidade = 0L,
                    numeroPaletes = 1L,
                ),
            )
        )
        var confirmed = false

        composeTestRule.setContent {
            TurnoLogTheme {
                ContinuousScanReviewDialog(
                    items = queue,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = listOf("LO6-272", "LO6-300"),
                    isSubmitting = false,
                    actionError = null,
                    onNavigateBackToScanner = {},
                    onEditItem = { localId, sku, desc, lote, qtd, paletes, produtoId, details ->
                        queue = queue.map {
                            if (it.localId == localId) {
                                it.copy(
                                    sku = sku,
                                    descricao = desc,
                                    lote = lote,
                                    quantidade = qtd,
                                    numeroPaletes = paletes,
                                    produtoId = produtoId,
                                    palletDetails = details,
                                )
                            } else {
                                it
                            }
                        }
                    },
                    onDeleteItem = { localId ->
                        queue = queue.filterNot { it.localId == localId }
                    },
                    onConfirmAll = { confirmed = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        // Como item_2 está incompleto, botão de confirmar deve ficar desabilitado
        composeTestRule.onNodeWithTag("revisao_continua_incompletos_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirmar_todas_leituras_button").assertIsNotEnabled()

        // Rolar até o botão editar do item_1 e abrir o formulário de edição local
        composeTestRule.onNodeWithTag("editar_continuo_item_item_1").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Excluir item_2 incompleto desbloqueia confirmação em lote
        composeTestRule.onNodeWithTag("continuo_review_list")
            .performScrollToNode(hasTestTag("continuo_item_card_item_2"))
        composeTestRule.onNodeWithTag("excluir_continuo_item_item_2").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("revisao_continua_incompletos_banner").assertDoesNotExist()
        composeTestRule.onNodeWithTag("confirmar_todas_leituras_button")
            .assertIsEnabled()
            .performClick()

        assertTrue(confirmed)
    }

    @Test
    fun decodeBitmapResultFromUri_decodificaImagemValidaERetornaErroParaArquivoInvalido() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "gallery_test").apply { mkdirs() }
        val validFile = File(tempDir, "valid_sheet.png")
        val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        validFile.outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        val validResult = decodeBitmapResultFromUri(context, Uri.fromFile(validFile))
        assertTrue(validResult.isSuccess)
        val decoded = validResult.getOrThrow()
        assertEquals(400, decoded.width)
        assertEquals(Bitmap.Config.ARGB_8888, decoded.config)
        decoded.recycle()
        validFile.delete()

        val missingFile = File(tempDir, "missing_sheet.jpg")
        val invalidResult = decodeBitmapResultFromUri(context, Uri.fromFile(missingFile))
        assertTrue(invalidResult.isFailure)
    }

    @Test
    fun palletScannerDialog_galeriaDisparaLeituraComSucessoEExibeErroQuandoImagemFalha() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "gallery_ui_test").apply { mkdirs() }
        val validFile = File(tempDir, "pallet_valid.png")
        val bmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        validFile.outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        val missingFile = File(tempDir, "pallet_missing.png").apply { delete() }

        var nextUriToReturn: Uri? = Uri.fromFile(missingFile)
        var capturedCount = 0
        var lastCapturedHadLiveBarcode: ParsedGs1Barcode? = ParsedGs1Barcode(
            rawValue = "stale",
            displayCode = "stale",
            sscc = "stale",
        )

        val fakeRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                val result: Any? = when (contract) {
                    is androidx.activity.result.contract.ActivityResultContracts.RequestPermission -> false
                    else -> nextUriToReturn
                }
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, result as O)
            }
        }
        val fakeOwner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = fakeRegistry
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides fakeOwner) {
                TurnoLogTheme {
                    PalletScannerDialog(
                        selectedTab = TipoMovimentacao.SAIDA,
                        onSelectTab = {},
                        isScanning = false,
                        scanError = null,
                        initialDetectedBarcode = ParsedGs1Barcode(
                            rawValue = "(00)378989431633758378",
                            displayCode = "(00)378989431633758378",
                            sscc = "378989431633758378",
                            formatLabel = "GS1-128",
                            isGs1Format = true,
                        ),
                        onClearError = {},
                        onBitmapCaptured = { _, liveBarcode ->
                            capturedCount++
                            lastCapturedHadLiveBarcode = liveBarcode
                        },
                        onDismiss = {},
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // 1) Caso arquivo corrompido: deve exibir banner de erro explícito ao usuário
        composeTestRule.onNodeWithTag("scanner_galeria_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodes(hasTestTag("scanner_error_banner")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("scanner_error_banner").assertIsDisplayed()
        assertEquals(0, capturedCount)

        // 2) Caso imagem válida: deve limpar erro anterior e disparar leitura sem herdar barcode antigo da câmera
        nextUriToReturn = Uri.fromFile(validFile)
        composeTestRule.onNodeWithTag("scanner_galeria_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            capturedCount == 1
        }
        assertEquals(1, capturedCount)
        assertEquals(null, lastCapturedHadLiveBarcode)
        composeTestRule.onNodeWithTag("scanner_error_banner").assertDoesNotExist()

        validFile.delete()
    }

    @Test
    fun exportarConsolidadoDialog_alternaDiaSemanaMesEExportaPlanilhaUnica() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val registros = listOf(
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "reg_c1",
                    userId = "u1",
                    dataReferencia = "2026-12-10",
                    turno = "1º Turno",
                    setor = "Cozinha",
                    criadoPorNome = "Ana",
                ),
                saidasCount = 2,
                retornosCount = 0,
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "reg_c2",
                    userId = "u2",
                    dataReferencia = "2026-12-10",
                    turno = "2º Turno",
                    setor = "Embalagem",
                    criadoPorNome = "Carlos",
                ),
                saidasCount = 1,
                retornosCount = 1,
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "reg_c3",
                    userId = "u1",
                    dataReferencia = "2026-12-08",
                    turno = "1º Turno",
                    setor = "Estufa",
                    criadoPorNome = "Ana",
                ),
                saidasCount = 3,
                retornosCount = 0,
            ),
            RegistroDiarioResumo(
                registro = RegistroDiario(
                    id = "reg_c4",
                    userId = "u1",
                    dataReferencia = "2026-12-20",
                    turno = "1º Turno",
                    setor = "Autoclave",
                    criadoPorNome = "Ana",
                ),
                saidasCount = 1,
                retornosCount = 0,
            ),
        )

        var exportState by mutableStateOf<com.example.ui.viewmodel.ExportUiState>(
            com.example.ui.viewmodel.ExportUiState.Idle
        )
        var capturedScope: com.example.data.export.ConsolidatedExportScope? = null
        var capturedCount = 0
        var shareTriggered = false

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.ExportarConsolidadoDialog(
                    initialScope = com.example.data.export.ConsolidatedExportScope.DIA,
                    initialAnchorDateIso = "2026-12-10",
                    allRegistros = registros,
                    currentUserId = "u1",
                    canManageOtherAccounts = true,
                    selectedContaUserId = null,
                    contasConectadas = emptyList(),
                    exportState = exportState,
                    onExportClick = { scopeEscolhido, dataAncora, registrosAlvo, contaEscopoLabel ->
                        capturedScope = scopeEscolhido
                        capturedCount = registrosAlvo.size
                        val entries = registrosAlvo.map {
                            com.example.data.export.ConsolidatedRegistroEntry(
                                registro = it.registro,
                                movimentacoes = listOf(
                                    Movimentacao(
                                        id = "m_${it.registro.id}",
                                        tipo = TipoMovimentacao.SAIDA.code,
                                        sku = "2600040",
                                        descricao = "CP RO-170 AT SOLIDO OLEO",
                                        lote = "LO6-272",
                                        quantidade = 1000L,
                                        numeroPaletes = 1L,
                                    )
                                ),
                            )
                        }
                        val exported = runBlocking {
                            com.example.data.export.ReportExporter.exportConsolidatedExcelToDevice(
                                context = context,
                                scope = scopeEscolhido,
                                anchorDateIso = dataAncora,
                                entries = entries,
                                contaEscopoLabel = contaEscopoLabel,
                            ).getOrThrow()
                        }
                        exportState = com.example.ui.viewmodel.ExportUiState.Success(exported)
                    },
                    onShareClick = { shareTriggered = true },
                    onOpenFileClick = {},
                    onRetryReset = {},
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        // Dia 10/12/2026 possui 2 registros (Cozinha + Embalagem)
        composeTestRule.onNodeWithTag("resumo_consolidado_preview").performScrollTo()
        composeTestRule.onNodeWithText("2 registros • 2 setores • 2 turnos", substring = true).assertIsDisplayed()

        // Alternar para Somente minha conta -> filtra para 1 registro de u1
        composeTestRule.onNodeWithTag("escopo_conta_atual").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("resumo_consolidado_preview").performScrollTo()
        composeTestRule.onNodeWithText("1 registro • 1 setor • 1 turno", substring = true).assertIsDisplayed()

        // Voltar para Todas as contas
        composeTestRule.onNodeWithTag("escopo_conta_todas").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Alternar para Semana -> 3 registros (08/12 + 10/12x2)
        composeTestRule.onNodeWithTag("escopo_consolidado_semana").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("resumo_consolidado_preview").performScrollTo()
        composeTestRule.onNodeWithText("3 registros • 3 setores • 2 turnos", substring = true).assertIsDisplayed()

        // Alternar para Mês -> 4 registros (todo dezembro)
        composeTestRule.onNodeWithTag("escopo_consolidado_mes").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("resumo_consolidado_preview").performScrollTo()
        composeTestRule.onNodeWithText("4 registros • 4 setores • 2 turnos", substring = true).assertIsDisplayed()

        // Avançar para Janeiro/2027 (vazio) -> botão deve ficar desabilitado
        composeTestRule.onNodeWithTag("consolidado_periodo_proximo_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gerar_excel_consolidado_button").assertIsNotEnabled()

        // Voltar para Dezembro/2026 e gerar Excel consolidado
        composeTestRule.onNodeWithTag("consolidado_periodo_anterior_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gerar_excel_consolidado_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals(com.example.data.export.ConsolidatedExportScope.MES, capturedScope)
        assertEquals(4, capturedCount)
        composeTestRule.onNodeWithText("Planilha consolidada salva!").assertIsDisplayed()
        composeTestRule.onNodeWithTag("compartilhar_consolidado_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(shareTriggered)
    }

    @Test
    fun movimentacaoDetalheDialog_confirmacaoPosScan_exibeBotaoOkERetornaAoRegistro() {
        var dismissed = false
        val mov = Movimentacao(
            id = "pal_sscc_SAIDA_378989431633758378",
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            numeroOrdem = "18",
            sscc = "378989431633758378",
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoDetalheDialog(
                    movimentacao = mov,
                    isNewlySavedConfirmation = true,
                    onDismiss = { dismissed = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Palete Escaneado").assertIsDisplayed()
        composeTestRule.onNodeWithText("Salvo no registro").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirmar_palete_ok_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(dismissed)
    }

    @Test
    fun movimentacaoFormBody_quandoJaSalvo_ocultaErroExibeAvisoSuaveEBotaoOk() {
        var dismissed = false
        var submitted = false
        val draft = Movimentacao(
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            numeroOrdem = "18",
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormBody(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    scannedDraft = draft,
                    isAlreadySaved = true,
                    isSubmitting = false,
                    serverError = "Timeout aguardando confirmação do servidor",
                    onDismiss = { dismissed = true },
                    onSubmit = { _, _, _, _, _, _, _ -> submitted = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Este palete já está salvo neste registro.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Timeout aguardando confirmação do servidor").assertDoesNotExist()
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("ok_movimentacao_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(dismissed)
        assertEquals(false, submitted)
    }

    @Test
    fun palletScannerDialog_telaCompactaEFonteAmpliada_mantemBotaoDeCapturaTotalmenteVisivel() {
        RuntimeEnvironment.setQualifiers("w320dp-h520dp")
        val barcode = ParsedGs1Barcode(
            rawValue = "00378989431633758378",
            displayCode = "(00)378989431633758378",
            sscc = "378989431633758378",
            referencia = "2600040",
            lote = "LO6-272",
            quantidade = 6300L,
        )

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.4f),
            ) {
                TurnoLogTheme {
                    PalletScannerDialog(
                        selectedTab = TipoMovimentacao.SAIDA,
                        onSelectTab = {},
                        isScanning = false,
                        scanError = "Falha temporária de rede ao enviar a folha para análise.",
                        continuousQueueCount = 2,
                        lastContinuousFeedback = "Adicionado à fila: SKU 2600040 (6.300 un)",
                        onOpenContinuousReview = {},
                        initialDetectedBarcode = barcode,
                        onClearError = {},
                        onBitmapCaptured = { _, _ -> },
                        onDismiss = {},
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val rootBounds = composeTestRule.onNodeWithTag("pallet_scanner_dialog")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val captureBounds = composeTestRule.onNodeWithTag("capturar_folha_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot
        val galleryBounds = composeTestRule.onNodeWithTag("scanner_galeria_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot
        val reviewBounds = composeTestRule.onNodeWithTag("concluir_escaneamento_continuo_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(captureBounds.top >= rootBounds.top - 1f)
        assertTrue(captureBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(captureBounds.height >= 48f)
        assertTrue(galleryBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(galleryBounds.right <= captureBounds.left + 1f)
        assertTrue(reviewBounds.bottom <= rootBounds.bottom + 1f)
    }

    @Test
    fun palletScannerDialog_modoPaisagemUltraCompacto_mantemControlesSemCorteOuSobreposicao() {
        RuntimeEnvironment.setQualifiers("w640dp-h360dp-land")

        composeTestRule.setContent {
            TurnoLogTheme {
                PalletScannerDialog(
                    selectedTab = TipoMovimentacao.RETORNO,
                    onSelectTab = {},
                    isScanning = false,
                    scanError = "Erro ao processar folha capturada.",
                    continuousQueueCount = 3,
                    lastContinuousFeedback = "Adicionado à fila: SKU 2600040",
                    onOpenContinuousReview = {},
                    onClearError = {},
                    onBitmapCaptured = { _, _ -> },
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        val rootBounds = composeTestRule.onNodeWithTag("pallet_scanner_dialog")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val leftPaneBounds = composeTestRule.onNodeWithTag("scanner_landscape_left_pane")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val rightPaneBounds = composeTestRule.onNodeWithTag("scanner_landscape_right_pane")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val captureBounds = composeTestRule.onNodeWithTag("capturar_folha_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot
        val galleryBounds = composeTestRule.onNodeWithTag("scanner_galeria_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot
        val reviewBounds = composeTestRule.onNodeWithTag("concluir_escaneamento_continuo_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot

        // Quadrado/visão na esquerda, painel de controles na direita
        assertTrue(leftPaneBounds.right <= rightPaneBounds.left + 1f)
        // Galeria em modo paisagem vira apenas ícone (sem texto "Galeria")
        composeTestRule.onNodeWithText("Galeria").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Selecionar foto da galeria").assertIsDisplayed()

        // Botões ficam no painel da direita, dentro da tela e sem sobreposição
        assertTrue(galleryBounds.left >= rightPaneBounds.left - 1f)
        assertTrue(captureBounds.left >= rightPaneBounds.left - 1f)
        assertTrue(reviewBounds.left >= rightPaneBounds.left - 1f)
        assertTrue(galleryBounds.right <= captureBounds.left + 1f)
        assertTrue(captureBounds.bottom <= reviewBounds.top + 1f)
        assertTrue(captureBounds.top >= rootBounds.top - 1f)
        assertTrue(captureBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(galleryBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(reviewBounds.bottom <= rootBounds.bottom + 1f)
    }

    @Test
    fun movimentacaoFormBody_larguraEstreitaComDetalhes_empilhaCamposESalvarFicaAcessivel() {
        val draft = Movimentacao(
            tipo = TipoMovimentacao.SAIDA.code,
            sku = "2600040",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            lote = "LO6-272",
            quantidade = 6300L,
            numeroPaletes = 1L,
            numeroOrdem = "18",
            dataFabricacao = "10/12/2026",
            horaCriacao = "08:30",
            materiaPrima = "ATUM",
            numeroPrensa = "P-02",
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier
                        .width(300.dp)
                        .height(540.dp),
                ) {
                    MovimentacaoFormBody(
                        tipo = TipoMovimentacao.SAIDA,
                        catalogoProdutos = emptyList(),
                        lotesExistentes = emptyList(),
                        scannedDraft = draft,
                        isSubmitting = false,
                        serverError = null,
                        onDismiss = {},
                        onSubmit = { _, _, _, _, _, _, _ -> },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_hora_criacao")
            .performScrollTo()
            .assertIsDisplayed()
        val dataBounds = composeTestRule.onNodeWithTag("input_data_fabricacao")
            .fetchSemanticsNode()
            .boundsInRoot
        val horaBounds = composeTestRule.onNodeWithTag("input_hora_criacao")
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(horaBounds.top >= dataBounds.bottom - 1f)
        composeTestRule.onNodeWithTag("salvar_movimentacao_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    @Test
    fun instalarApkLocal_retornaResultadoEspecificoParaAssinaturaDiferenteOutroPacoteOuArquivoInvalido() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempApk = File(context.cacheDir, "test_update_check.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }

        try {
            // Arquivo inválido real sem assinatura -> false sem lançar exceção
            assertEquals(false, verificaAssinaturaApk(context, tempApk))

            val mismatchResult = instalarApkLocal(
                context = context,
                apkFile = tempApk,
                signatureChecker = { _, _ ->
                    ApkSignatureCheckResult.CertificateMismatch(
                        installedSha256 = "AA:BB:CC:11",
                        archiveSha256 = "DD:EE:FF:22",
                    )
                },
            )
            assertTrue(mismatchResult is ApkInstallLaunchResult.CertificateMismatch)
            val certMismatch = mismatchResult as ApkInstallLaunchResult.CertificateMismatch
            assertEquals("AA:BB:CC:11", certMismatch.installedSha256)
            assertEquals("DD:EE:FF:22", certMismatch.archiveSha256)
            assertEquals(tempApk.absolutePath, certMismatch.apkFile.absolutePath)

            val packageMismatch = instalarApkLocal(
                context = context,
                apkFile = tempApk,
                signatureChecker = { _, _ -> ApkSignatureCheckResult.PackageMismatch("com.outro.app") },
            )
            assertTrue(packageMismatch is ApkInstallLaunchResult.Error)
            assertTrue((packageMismatch as ApkInstallLaunchResult.Error).message.contains("com.outro.app"))

            val unreadableArchive = instalarApkLocal(
                context = context,
                apkFile = tempApk,
                signatureChecker = { _, _ -> ApkSignatureCheckResult.UnreadableArchive },
            )
            assertTrue(unreadableArchive is ApkInstallLaunchResult.Error)
            assertTrue((unreadableArchive as ApkInstallLaunchResult.Error).message.contains("corrompido"))

            val matched = instalarApkLocal(
                context = context,
                apkFile = tempApk,
                signatureChecker = { _, _ -> ApkSignatureCheckResult.Matched },
            )
            assertTrue(
                matched is ApkInstallLaunchResult.NeedsUnknownSourcesPermission ||
                    matched is ApkInstallLaunchResult.Launched
            )
        } finally {
            tempApk.delete()
        }
    }

    @Test
    fun assinaturaIncompativelDialog_exibeCertificadosEAcionaSalvarOuFechar() {
        var salvarClicked = false
        var dismissClicked = false

        composeTestRule.setContent {
            TurnoLogTheme {
                AssinaturaIncompativelDialog(
                    apkFileName = "CrusoeFoods-1.2.2-release.apk",
                    installedSha256 = "11:22:33:44:55:66",
                    archiveSha256 = "AA:BB:CC:DD:EE:FF",
                    onSalvarApkClick = { salvarClicked = true },
                    onDismiss = { dismissClicked = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("assinatura_incompativel_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Assinatura do APK diferente").assertIsDisplayed()
        composeTestRule.onNodeWithTag("certificado_instalado_sha256")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("certificado_baixado_sha256")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("11:22:33:44:55:66").assertIsDisplayed()
        composeTestRule.onNodeWithText("AA:BB:CC:DD:EE:FF").assertIsDisplayed()

        composeTestRule.onNodeWithTag("salvar_apk_incompativel_button").performClick()
        assertTrue(salvarClicked)

        composeTestRule.onNodeWithTag("fechar_assinatura_incompativel_button").performClick()
        assertTrue(dismissClicked)
    }

    @Test
    fun movimentacaoFormBody_preencheNumeroPrensaFixo01EPermiteEdicao() {
        var submittedDetails: PalletDetails? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormBody(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, details ->
                        submittedDetails = details
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_sku").performScrollTo().performTextInput("2600040")
        composeTestRule.onNodeWithTag("input_descricao").performScrollTo().performTextInput("CP RO-170 AT")
        composeTestRule.onNodeWithTag("input_lote").performScrollTo().performTextInput("LO6-272")
        composeTestRule.onNodeWithTag("input_quantidade").performScrollTo().performTextInput("6300")

        // Envia mantendo o padrão automático "01" sem abrir detalhes extras
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("01", submittedDetails?.numeroPrensa)

        // Expande dados do palete e edita Nº Prensa durante a revisão
        composeTestRule.onNodeWithTag("toggle_dados_palete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_numero_prensa").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_numero_prensa").performTextClearance()
        composeTestRule.onNodeWithTag("input_numero_prensa").performTextInput("03")

        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("03", submittedDetails?.numeroPrensa)
    }

    @Test
    fun continuousScanReviewDialog_exibeAnaliseEmSegundoPlanoEReanalisarQuandoFalha() {
        var retriedLocalId: String? = null
        val queue = listOf(
            ContinuousScanItem(
                localId = "bg_analyzing",
                tipo = TipoMovimentacao.SAIDA,
                status = ScanQueueStatus.ANALYZING,
            ),
            ContinuousScanItem(
                localId = "bg_error",
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600040",
                descricao = "",
                quantidade = 0L,
                status = ScanQueueStatus.ERROR,
                analysisError = "Timeout ao ler a folha.",
            ),
            ContinuousScanItem(
                localId = "bg_ready",
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                palletDetails = PalletDetails(
                    numeroPrensa = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA,
                    numeroOrdem = "18",
                ),
                status = ScanQueueStatus.READY,
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.ContinuousScanReviewDialog(
                    items = queue,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = listOf("LO6-272"),
                    isSubmitting = false,
                    actionError = null,
                    onNavigateBackToScanner = {},
                    onEditItem = { _, _, _, _, _, _, _, _ -> },
                    onDeleteItem = {},
                    onConfirmAll = {},
                    onRetryItem = { id -> retriedLocalId = id },
                    useWindowDialog = false,
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("revisao_continua_analisando_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirmar_todas_leituras_button").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("continuo_review_list")
            .performScrollToNode(hasTestTag("continuo_item_card_bg_error"))
        composeTestRule.onNodeWithTag("tentar_novamente_continuo_item_bg_error")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals("bg_error", retriedLocalId)

        composeTestRule.onNodeWithTag("continuo_review_list")
            .performScrollToNode(hasTestTag("continuo_item_card_bg_ready"))
        composeTestRule.onNodeWithText("Ordem: 18").performScrollTo().assertIsDisplayed()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasText("Prensa: 01") and
                androidx.compose.ui.test.hasAnyAncestor(hasTestTag("continuo_item_card_bg_ready"))
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun palletScannerDialog_segundoPlanoSemBloqueioEMantemBotoesNaTela() {
        RuntimeEnvironment.setQualifiers("w360dp-h640dp")

        composeTestRule.setContent {
            TurnoLogTheme {
                PalletScannerDialog(
                    selectedTab = TipoMovimentacao.SAIDA,
                    onSelectTab = {},
                    isScanning = false,
                    scanError = null,
                    continuousQueueCount = 2,
                    backgroundAnalyzingCount = 2,
                    allowCloseWithPendingQueue = true,
                    useWindowDialog = false,
                    onOpenContinuousReview = {},
                    onClearError = {},
                    onBitmapCaptured = { _, _ -> },
                    onDismiss = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scanner_segundo_plano_status_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scanner_analisando_overlay").assertDoesNotExist()

        val rootBounds = composeTestRule.onNodeWithTag("pallet_scanner_dialog")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val captureBounds = composeTestRule.onNodeWithTag("capturar_folha_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot
        val galleryBounds = composeTestRule.onNodeWithTag("scanner_galeria_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot
        val reviewBounds = composeTestRule.onNodeWithTag("concluir_escaneamento_continuo_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(captureBounds.top >= rootBounds.top - 1f)
        assertTrue(captureBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(galleryBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(reviewBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(captureBounds.height >= 48f)
    }

    @Test
    fun adaptiveMainNavigationShell_telaCompactaExibeFloatingPillENavegaParaTelasEmConstrucao() {
        RuntimeEnvironment.setQualifiers("w390dp-h844dp")
        var selectedTab by mutableStateOf(com.example.ui.components.AppNavTab.REGISTROS)
        var capturedBottomPadding = 0.dp
        var capturedRailFlag = true

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.AdaptiveMainNavigationShell(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                ) { useNavigationRail, bottomOverlayPadding ->
                    capturedRailFlag = useNavigationRail
                    capturedBottomPadding = bottomOverlayPadding
                    when (selectedTab) {
                        com.example.ui.components.AppNavTab.REGISTROS -> {
                            androidx.compose.foundation.layout.Box(
                                modifier = androidx.compose.ui.Modifier.testTag("conteudo_registros_mock"),
                            ) {
                                androidx.compose.material3.Text("Conteúdo Registros")
                            }
                        }

                        com.example.ui.components.AppNavTab.CAIXAS,
                        com.example.ui.components.AppNavTab.ROTULOS,
                        com.example.ui.components.AppNavTab.INSUMOS,
                        com.example.ui.components.AppNavTab.DEV -> {
                            com.example.ui.screens.EmConstrucaoScreen(
                                tab = selectedTab,
                                bottomOverlayPadding = bottomOverlayPadding,
                                excludeBottomWindowInsets = !useNavigationRail,
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(false, capturedRailFlag)
        assertEquals(com.example.ui.components.FLOATING_PILL_LIST_BOTTOM_PADDING, capturedBottomPadding)

        composeTestRule.onNodeWithTag("floating_pill_navigation_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("adaptive_navigation_rail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("conteudo_registros_mock").assertIsDisplayed()

        // Os 4 itens na pílula exibem apenas ícones (sem texto visível) e respeitam >= 48.dp de toque
        composeTestRule.onNodeWithText("Registros").assertDoesNotExist()
        composeTestRule.onNodeWithText("Caixas").assertDoesNotExist()
        composeTestRule.onNodeWithText("Rótulos").assertDoesNotExist()
        composeTestRule.onNodeWithText("Insumos").assertDoesNotExist()

        composeTestRule.onNodeWithTag("nav_pill_item_registros")
            .assertIsDisplayed()
            .assertIsSelected()
        composeTestRule.onNodeWithTag("nav_pill_item_caixas")
            .assertIsDisplayed()
            .assertIsNotSelected()
        composeTestRule.onNodeWithTag("nav_pill_item_rotulos").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_pill_item_insumos").assertIsDisplayed()

        val caixasBounds = composeTestRule.onNodeWithTag("nav_pill_item_caixas")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(caixasBounds.width >= 48f)
        assertTrue(caixasBounds.height >= 48f)

        // Navega para Caixas via contentDescription acessível
        composeTestRule.onNodeWithContentDescription("Caixas").performClick()
        composeTestRule.waitForIdle()

        assertEquals(com.example.ui.components.AppNavTab.CAIXAS, selectedTab)
        composeTestRule.onNodeWithTag("nav_pill_item_caixas").assertIsSelected()
        composeTestRule.onNodeWithTag("nav_pill_item_registros").assertIsNotSelected()
        composeTestRule.onNodeWithTag("em_construcao_screen_caixas").assertIsDisplayed()
        composeTestRule.onNodeWithText("Em construção").assertIsDisplayed()

        // Navega para Rótulos e Insumos
        composeTestRule.onNodeWithContentDescription("Rótulos").performClick()
        composeTestRule.waitForIdle()
        assertEquals(com.example.ui.components.AppNavTab.ROTULOS, selectedTab)
        composeTestRule.onNodeWithTag("em_construcao_screen_rotulos").assertIsDisplayed()
        composeTestRule.onNodeWithText("Em construção").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Insumos").performClick()
        composeTestRule.waitForIdle()
        assertEquals(com.example.ui.components.AppNavTab.INSUMOS, selectedTab)
        composeTestRule.onNodeWithTag("em_construcao_screen_insumos").assertIsDisplayed()
        composeTestRule.onNodeWithText("Em construção").assertIsDisplayed()
    }

    @Test
    fun adaptiveMainNavigationShell_telaLargaUsaNavigationRailLateralSemBarraInferior() {
        RuntimeEnvironment.setQualifiers("w840dp-h800dp")
        var selectedTab by mutableStateOf(com.example.ui.components.AppNavTab.REGISTROS)
        var capturedBottomPadding = 999.dp
        var capturedRailFlag = false

        composeTestRule.setContent {
            TurnoLogTheme(darkTheme = true) {
                com.example.ui.components.AdaptiveMainNavigationShell(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                ) { useNavigationRail, bottomOverlayPadding ->
                    capturedRailFlag = useNavigationRail
                    capturedBottomPadding = bottomOverlayPadding
                    if (selectedTab != com.example.ui.components.AppNavTab.REGISTROS) {
                        com.example.ui.screens.EmConstrucaoScreen(
                            tab = selectedTab,
                            bottomOverlayPadding = bottomOverlayPadding,
                            excludeBottomWindowInsets = !useNavigationRail,
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertTrue(capturedRailFlag)
        assertEquals(0.dp, capturedBottomPadding)
        composeTestRule.onNodeWithTag("adaptive_navigation_rail").assertIsDisplayed()
        composeTestRule.onNodeWithTag("floating_pill_navigation_bar").assertDoesNotExist()

        composeTestRule.onNodeWithTag("nav_rail_item_caixas").performClick()
        composeTestRule.waitForIdle()
        assertEquals(com.example.ui.components.AppNavTab.CAIXAS, selectedTab)
        composeTestRule.onNodeWithTag("em_construcao_screen_caixas").assertIsDisplayed()
        composeTestRule.onNodeWithText("Em construção").assertIsDisplayed()
    }

    @Test
    fun smoothTabTransitionHost_preservaComposicaoEEstadoDeRegistrosAoAlternarAbas() {
        RuntimeEnvironment.setQualifiers("w390dp-h844dp")
        var selectedTab by mutableStateOf(com.example.ui.components.AppNavTab.REGISTROS)
        var registrosInitCount = 0

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.AdaptiveMainNavigationShell(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                ) { useNavigationRail, bottomOverlayPadding ->
                    com.example.ui.components.SmoothTabTransitionHost(
                        selectedTab = selectedTab,
                        registrosContent = {
                            val contadorPreservado = androidx.compose.runtime.remember {
                                registrosInitCount += 1
                                mutableIntStateOf(42)
                            }
                            androidx.compose.foundation.layout.Box(
                                modifier = androidx.compose.ui.Modifier.testTag("registros_keep_alive_box"),
                            ) {
                                androidx.compose.material3.Button(
                                    onClick = { contadorPreservado.intValue += 1 },
                                ) {
                                    androidx.compose.material3.Text("Contador ${contadorPreservado.intValue}")
                                }
                            }
                        },
                        placeholderContent = { tab ->
                            com.example.ui.screens.EmConstrucaoScreen(
                                tab = tab,
                                bottomOverlayPadding = bottomOverlayPadding,
                                excludeBottomWindowInsets = !useNavigationRail,
                            )
                        },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(1, registrosInitCount)
        composeTestRule.onNodeWithText("Contador 42").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Contador 43").assertIsDisplayed()

        // Alterna para Caixas e Rótulos
        composeTestRule.onNodeWithContentDescription("Caixas").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("em_construcao_screen_caixas").assertIsDisplayed()
        composeTestRule.onNodeWithText("Contador 43").assertIsNotDisplayed()

        composeTestRule.onNodeWithContentDescription("Rótulos").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("em_construcao_screen_rotulos").assertIsDisplayed()

        // Volta para Registros -> não recria composição e mantém exatamente o mesmo estado (43)
        composeTestRule.onNodeWithContentDescription("Registros").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, registrosInitCount)
        composeTestRule.onNodeWithText("Contador 43").assertIsDisplayed()
    }

    @Test
    fun caixaSkuAgrupadoCard_expandePaletesEAcionaAcoesComAlvoAcessivel() {
        var viewedId: String? = null
        var duplicatedId: String? = null
        var editedId: String? = null
        var deletedId: String? = null

        val entradas = listOf(
            CaixaEstoque(
                id = "cx_1",
                ruaId = "rua_1",
                sku = "2600040",
                descricao = "Caixa Papelão 170g",
                lote = "L06-100",
                quantidade = 600L,
                numeroPaletes = 1L,
            ),
        )
        val grupo = agruparCaixasPorSku(entradas).first()

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.CaixaSkuAgrupadoCard(
                    skuGrupo = grupo,
                    onViewEntrada = { viewedId = it.id },
                    onDuplicateEntrada = { duplicatedId = it.id },
                    onEditEntrada = { editedId = it.id },
                    onDeleteEntrada = { deletedId = it.id },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("caixa_sku_card_2600040").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        val dupTouchBounds = composeTestRule.onNodeWithTag("duplicar_caixa_cx_1").assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
        assertTrue(dupTouchBounds.width >= 48f)
        assertTrue(dupTouchBounds.height >= 48f)

        composeTestRule.onNodeWithTag("duplicar_caixa_cx_1").performClick()
        assertEquals("cx_1", duplicatedId)

        composeTestRule.onNodeWithTag("editar_caixa_cx_1").performClick()
        assertEquals("cx_1", editedId)

        composeTestRule.onNodeWithTag("excluir_caixa_cx_1").performClick()
        assertEquals("cx_1", deletedId)

        composeTestRule.onNodeWithTag("caixa_entrada_cx_1").performClick()
        assertEquals("cx_1", viewedId)
    }

    @Test
    fun caixaEstoqueFormBody_e_ruaFormBody_validamEEnviamUmPaletePorEntrada() {
        var submittedRuaNome: String? = null
        var submittedCaixaArgs: Triple<String, String, Long>? = null
        var submittedPaletes: Long? = null

        val rua1 = construirRuaEstoqueResumo(
            RuaEstoque(id = "rua_1", nome = "Rua A"),
            emptyList(),
        )
        val rua2 = construirRuaEstoqueResumo(
            RuaEstoque(id = "rua_2", nome = "Rua B"),
            emptyList(),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                Column {
                    com.example.ui.components.RuaFormBody(
                        isSubmitting = false,
                        serverError = null,
                        onSubmit = { nome, _ -> submittedRuaNome = nome },
                    )
                    com.example.ui.components.CaixaEstoqueFormBody(
                        ruasDisponiveis = listOf(rua1, rua2),
                        catalogoProdutos = listOf(
                            ProdutoCatalogo(
                                id = "p1",
                                sku = "2600040",
                                nomeItem = "Caixa Papelão 170g",
                                categoriaId = com.example.data.model.TurnoLogDefaults.CAT_CAIXAS_ID,
                                categoriaNome = "Caixas",
                            )
                        ),
                        isSubmitting = false,
                        serverError = null,
                        onSubmit = { ruaId, sku, _, _, qtd, paletes, _, _ ->
                            submittedCaixaArgs = Triple(ruaId, sku, qtd)
                            submittedPaletes = paletes
                        },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_rua_nome").performScrollTo().performTextInput("Rua Norte")
        composeTestRule.onNodeWithTag("salvar_rua_button").performScrollTo().performClick()
        assertEquals("Rua Norte", submittedRuaNome)

        composeTestRule.onNodeWithTag("chip_rua_rua_2").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("input_caixa_sku").performScrollTo().performTextInput("2600040")
        composeTestRule.onNodeWithTag("sugestao_produto_2600040").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("input_caixa_quantidade").performScrollTo().performTextInput("450")
        composeTestRule.onNodeWithTag("salvar_caixa_button").performScrollTo().performClick()

        assertEquals(Triple("rua_2", "2600040", 450L), submittedCaixaArgs)
        assertEquals(1L, submittedPaletes)
    }

    @Test
    fun movimentacaoFormBody_saidaExibeEstoqueDeCaixasERuaParaBaixa() {
        var selectedRua: String? = null
        val ruaResumo = construirRuaEstoqueResumo(
            rua = RuaEstoque(id = "rua_a", nome = "Rua A"),
            caixas = listOf(
                CaixaEstoque(
                    id = "c1",
                    ruaId = "rua_a",
                    sku = "2600040",
                    descricao = "Caixa Papelão 170g",
                    quantidade = 900L,
                    numeroPaletes = 1L,
                )
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormBody(
                    tipo = TipoMovimentacao.SAIDA,
                    catalogoProdutos = emptyList(),
                    lotesExistentes = emptyList(),
                    estoqueCaixasPorSku = mapOf("2600040" to 900L),
                    ruasDisponiveis = listOf(ruaResumo),
                    preferredRuaId = selectedRua,
                    onPreferredRuaIdChange = { selectedRua = it },
                    isSubmitting = false,
                    serverError = null,
                    onSubmit = { _, _, _, _, _, _, _ -> },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("2600040")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("estoque_caixas_info_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("chip_rua_baixa_rua_a").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("rua_a", selectedRua)
    }

    @Test
    fun smoothTabTransitionHost_mantemRegistrosECaixasVivosAoAlternarAbas() {
        RuntimeEnvironment.setQualifiers("w390dp-h844dp")
        var selectedTab by mutableStateOf(com.example.ui.components.AppNavTab.REGISTROS)
        var caixasInitCount = 0

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.AdaptiveMainNavigationShell(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                ) { useNavigationRail, bottomOverlayPadding ->
                    com.example.ui.components.SmoothTabTransitionHost(
                        selectedTab = selectedTab,
                        registrosContent = {
                            androidx.compose.foundation.layout.Box(
                                modifier = androidx.compose.ui.Modifier.testTag("slot_registros_dedicado"),
                            ) {
                                androidx.compose.material3.Text("Tela Registros")
                            }
                        },
                        caixasContent = {
                            val contadorCaixas = androidx.compose.runtime.remember {
                                caixasInitCount += 1
                                mutableIntStateOf(7)
                            }
                            androidx.compose.foundation.layout.Box(
                                modifier = androidx.compose.ui.Modifier.testTag("slot_caixas_dedicado"),
                            ) {
                                androidx.compose.material3.Button(
                                    onClick = { contadorCaixas.intValue += 1 },
                                ) {
                                    androidx.compose.material3.Text("Caixas ${contadorCaixas.intValue}")
                                }
                            }
                        },
                        placeholderContent = { tab ->
                            com.example.ui.screens.EmConstrucaoScreen(
                                tab = tab,
                                bottomOverlayPadding = bottomOverlayPadding,
                                excludeBottomWindowInsets = !useNavigationRail,
                            )
                        },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Caixas").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, caixasInitCount)
        composeTestRule.onNodeWithText("Caixas 7").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Caixas 8").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Registros").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tela Registros").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Caixas").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, caixasInitCount)
        composeTestRule.onNodeWithText("Caixas 8").assertIsDisplayed()
    }

    @Test
    fun caixaEstoqueFormBody_quantidadeDePaletesDuplicaEnvioEAtualizaPrevia() {
        var submittedPaletes: Long? = null
        var submittedQuantidade: Long? = null
        val rua1 = construirRuaEstoqueResumo(
            RuaEstoque(id = "rua_1", nome = "Rua A"),
            emptyList(),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                com.example.ui.components.CaixaEstoqueFormBody(
                    ruaFixaId = "rua_1",
                    ruaFixaNome = "Rua A",
                    ruasDisponiveis = listOf(rua1),
                    catalogoProdutos = emptyList(),
                    isSubmitting = false,
                    serverError = null,
                    onSubmit = { _, _, _, _, qtd, paletes, _, _ ->
                        submittedQuantidade = qtd
                        submittedPaletes = paletes
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        val minusTouchBounds = composeTestRule.onNodeWithTag("diminuir_paletes_button").performScrollTo().fetchSemanticsNode().touchBoundsInRoot
        assertTrue(minusTouchBounds.width >= 48f && minusTouchBounds.height >= 48f)
        val plusTouchBounds = composeTestRule.onNodeWithTag("aumentar_paletes_button").performScrollTo().fetchSemanticsNode().touchBoundsInRoot
        assertTrue(plusTouchBounds.width >= 48f && plusTouchBounds.height >= 48f)

        composeTestRule.onNodeWithTag("input_caixa_sku").performScrollTo().performTextInput("2600040")
        composeTestRule.onNodeWithTag("input_caixa_descricao").performScrollTo().performTextInput("Caixa Papelão 170g")
        composeTestRule.onNodeWithTag("input_caixa_quantidade").performScrollTo().performTextInput("500")
        composeTestRule.onNodeWithTag("aumentar_paletes_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("caixa_paletes_preview").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Serão registrados 2 paletes duplicados na rua (500 un × 2 = 1.000 un).").assertIsDisplayed()
        composeTestRule.onNodeWithTag("salvar_caixa_button").performScrollTo().performClick()

        assertEquals(500L, submittedQuantidade)
        assertEquals(2L, submittedPaletes)
    }

    @Test
    fun produtoFormSheet_exibeCategoriaApenasParaAdminEDev() {
        var adminMode by mutableStateOf(true)
        var capturedCatId: String? = null
        var capturedCatNome: String? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                ProdutoFormSheet(
                    produtoExistente = null,
                    categoriasDisponiveis = TurnoLogDefaults.categoriasPadrao,
                    isAdmin = adminMode,
                    isSubmitting = false,
                    serverError = null,
                    onDismiss = {},
                    onSubmit = { _, _, catId, catNome ->
                        capturedCatId = catId
                        capturedCatNome = catNome
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("produto_categoria_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("produto_categoria_chip_${TurnoLogDefaults.CAT_CAIXAS_ID}")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("produto_sku_input").performScrollTo().performTextInput("2600040")
        composeTestRule.onNodeWithTag("produto_nome_input").performScrollTo().performTextInput("Caixa Sardinha")
        composeTestRule.onNodeWithTag("salvar_produto_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(TurnoLogDefaults.CAT_CAIXAS_ID, capturedCatId)
        assertEquals("Caixas", capturedCatNome)

        adminMode = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("produto_categoria_section").assertDoesNotExist()
    }

    @Test
    fun gerenciarCategoriasContent_permiteCriarEditarEExcluirCategorias() {
        var addedName: String? = null
        var addedContaCaixa: Boolean? = null
        var editedId: String? = null
        var editedName: String? = null
        var editedContaCaixa: Boolean? = null
        var deletedId: String? = null

        val categorias = listOf(
            CategoriaItem(id = "cat_embalagem", nome = "Embalagens", contaEstoqueCaixas = true),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                GerenciarCategoriasContent(
                    categorias = categorias,
                    actionError = null,
                    onAdicionarCategoria = { nome, contaCaixas, onDone ->
                        addedName = nome
                        addedContaCaixa = contaCaixas
                        onDone()
                    },
                    onEditarCategoria = { id, novoNome, contaCaixas, onDone ->
                        editedId = id
                        editedName = novoNome
                        editedContaCaixa = contaCaixas
                        onDone()
                    },
                    onExcluirCategoria = { id ->
                        deletedId = id
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nova_categoria_input").performScrollTo().performTextInput("Bandejas")
        composeTestRule.onNodeWithTag("nova_categoria_caixas_switch").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("adicionar_categoria_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Bandejas", addedName)
        assertEquals(true, addedContaCaixa)

        composeTestRule.onNodeWithTag("editar_categoria_cat_embalagem").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editar_categoria_input").performTextClearance()
        composeTestRule.onNodeWithTag("editar_categoria_input").performTextInput("Caixas Mestre")
        composeTestRule.onNodeWithTag("editar_categoria_caixas_switch").performClick()
        composeTestRule.onNodeWithTag("salvar_editar_categoria_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("cat_embalagem", editedId)
        assertEquals("Caixas Mestre", editedName)
        assertEquals(false, editedContaCaixa)

        composeTestRule.onNodeWithTag("excluir_categoria_cat_embalagem").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirmar_excluir_categoria_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("cat_embalagem", deletedId)
    }

    @Test
    fun gerenciarSetoresContent_selecionaCategoriasPermitidasAoCriarSetor() {
        var addedSetorNome: String? = null
        var addedCategoriasPermitidas: List<String>? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                GerenciarSetoresContent(
                    setores = emptyList(),
                    actionError = null,
                    onAdicionarSetor = { _, _ -> },
                    onEditarSetor = { _, _, _ -> },
                    onExcluirSetor = {},
                    categoriasDisponiveis = TurnoLogDefaults.categoriasPadrao,
                    onAdicionarSetorComCategorias = { nome, cats, onDone ->
                        addedSetorNome = nome
                        addedCategoriasPermitidas = cats
                        onDone()
                    },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("novo_setor_input").performScrollTo().performTextInput("Prensa Sul")
        composeTestRule.onNodeWithTag("novo_setor_categoria_${TurnoLogDefaults.CAT_LATAS_ID}")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("novo_setor_categoria_${TurnoLogDefaults.CAT_TAMPAS_ID}")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("adicionar_setor_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Prensa Sul", addedSetorNome)
        assertEquals(
            listOf(TurnoLogDefaults.CAT_LATAS_ID, TurnoLogDefaults.CAT_TAMPAS_ID),
            addedCategoriasPermitidas,
        )
    }

    @Test
    fun movimentacaoFormBody_bloqueiaSetorIncompativel_confirmaSaidaSemEstoque_eEscolheRuaNoRetorno() {
        val catalogo = listOf(
            ProdutoCatalogo(
                id = "p_caixa",
                sku = "2001",
                nomeItem = "Caixa Sardinha 170g",
                categoriaId = TurnoLogDefaults.CAT_CAIXAS_ID,
                categoriaNome = "Caixas",
            ),
            ProdutoCatalogo(
                id = "p_lata",
                sku = "1001",
                nomeItem = "Lata 170g",
                categoriaId = TurnoLogDefaults.CAT_LATAS_ID,
                categoriaNome = "Latas",
            ),
        )
        val ruaA = construirRuaEstoqueResumo(RuaEstoque(id = "rua_a", nome = "Rua A"), emptyList())
        var setorAtual by mutableStateOf("Despaletização")
        var tipoAtual by mutableStateOf(TipoMovimentacao.SAIDA)
        var preferredRua by mutableStateOf<String?>(null)
        var submittedCount = 0

        composeTestRule.setContent {
            TurnoLogTheme {
                MovimentacaoFormBody(
                    tipo = tipoAtual,
                    catalogoProdutos = catalogo,
                    lotesExistentes = emptyList(),
                    estoqueCaixasPorSku = emptyMap(),
                    ruasDisponiveis = listOf(ruaA),
                    preferredRuaId = preferredRua,
                    onPreferredRuaIdChange = { preferredRua = it },
                    isSubmitting = false,
                    serverError = null,
                    onSubmit = { _, _, _, _, _, _, _ -> submittedCount += 1 },
                    setorDoRegistro = setorAtual,
                    setoresCadastrados = emptyList(),
                    categoriasDisponiveis = TurnoLogDefaults.categoriasPadrao,
                )
            }
        }

        composeTestRule.waitForIdle()
        // 1. Setor Despaletização exibe banner e bloqueia item de Caixas
        composeTestRule.onNodeWithTag("setor_categorias_permitidas_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("2001")
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("Caixa Sardinha 170g")
        composeTestRule.onNodeWithTag("input_quantidade").performTextInput("10")
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, submittedCount)
        composeTestRule.onNodeWithText(
            "O setor \"Despaletização\" aceita apenas: Latas, Tampas. O item pertence à categoria \"Caixas\".",
        ).performScrollTo().assertIsDisplayed()

        // 2. Item de Latas em Despaletização NÃO mostra card de estoque de Caixas
        composeTestRule.onNodeWithTag("input_sku").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("1001")
        composeTestRule.onNodeWithTag("input_descricao").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("Lata 170g")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("estoque_caixas_info_card").assertDoesNotExist()

        // 3. Encaixotamento + Caixa com 0 estoque exibe aviso e pede confirmação antes de salvar
        setorAtual = "Encaixotamento"
        composeTestRule.onNodeWithTag("input_sku").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_sku").performTextInput("2001")
        composeTestRule.onNodeWithTag("input_descricao").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_descricao").performTextInput("Caixa Sardinha 170g")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("estoque_caixas_info_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("salvar_movimentacao_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirmar_saida_sem_estoque_dialog").assertIsDisplayed()
        assertEquals(0, submittedCount)
        composeTestRule.onNodeWithTag("confirmar_lancar_sem_estoque_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, submittedCount)

        // 4. Modo RETORNO exibe seletor de rua de destino para caixas
        tipoAtual = TipoMovimentacao.RETORNO
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("retorno_caixas_rua_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("chip_rua_retorno_rua_a").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("rua_a", preferredRua)
    }
}




