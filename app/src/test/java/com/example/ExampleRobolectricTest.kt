package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.data.repository.TurnoLogRepository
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
import com.example.ui.components.AtualizacoesGitHubBottomSheet
import com.example.ui.components.ContaFiltroSelectorCard
import com.example.ui.components.ContasConectadasBottomSheet
import com.example.ui.components.ExcluirRegistroConfirmDialog
import com.example.ui.components.MovimentacaoFormSheet
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.PeriodoSelectorBar
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.screens.ContasConectadasContent
import com.example.ui.screens.ProdutoDetalheSheet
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
                    onSubmit = { _, _, _, _, paletes, _ ->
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
                    onSubmit = { sku, descricao, _, _, _, produtoId ->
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
                    onSubmit = { sku, _, lote, _, _, _ ->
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
        composeTestRule.onNodeWithText("Sem internet • 2 itens salvos localmente aguardando conexão")
            .assertIsDisplayed()

        // Conexão retorna: mostra status de envio
        online = true
        syncing = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Conectado • Enviando 2 itens para o banco...")
            .assertIsDisplayed()

        // Envio concluído: banner some
        pending = 0
        syncing = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("offline_sync_banner").assertDoesNotExist()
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
                isAdmin = true,
                isCurrentUser = true,
            ),
            ContaConectadaResumo(
                userId = "uid_alice",
                nome = "Alice Pereira",
                email = "alice@crusoe.com",
                registrosCount = 2,
                isAdmin = false,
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
        composeTestRule.onNodeWithTag("conta_opcao_todas").assertIsDisplayed()
        composeTestRule.onNodeWithText("Meus registros").assertIsDisplayed()
        composeTestRule.onNodeWithText("Henry Silva", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Alice Pereira").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 registros").assertIsDisplayed()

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
                isAdmin = true,
                isCurrentUser = true,
            ),
            ContaConectadaResumo(
                userId = "uid_alice",
                nome = "Alice Pereira",
                email = "alice@crusoe.com",
                registrosCount = 2,
                isAdmin = false,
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
    fun contaFiltroSelectorCard_exibeContaSelecionadaELimpaFiltro() {
        var openClicked = false
        var clearClicked = false
        val contas = listOf(
            ContaConectadaResumo(
                userId = "uid_alice",
                nome = "Alice Pereira",
                email = "alice@crusoe.com",
                registrosCount = 2,
                isAdmin = false,
                isCurrentUser = false,
            ),
        )

        composeTestRule.setContent {
            TurnoLogTheme {
                ContaFiltroSelectorCard(
                    contas = contas,
                    selectedContaUserId = "uid_alice",
                    totalRegistros = 5,
                    onAbrirMenuContas = { openClicked = true },
                    onLimparContaFiltro = { clearClicked = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("conta_filtro_selector").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alice Pereira").assertIsDisplayed()
        composeTestRule.onNodeWithText("alice@crusoe.com").assertIsDisplayed()

        composeTestRule.onNodeWithTag("limpar_conta_filtro_button").performClick()
        assertTrue(clearClicked)

        composeTestRule.onNodeWithTag("conta_filtro_selector").performClick()
        assertTrue(openClicked)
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
    fun atualizacoesGitHubBottomSheet_adminSalvaRepositorioGithub() {
        var savedRepoInput: String? = null

        composeTestRule.setContent {
            TurnoLogTheme {
                AtualizacoesGitHubBottomSheet(
                    updateState = UpdateCheckUiState(
                        repoSlug = "",
                        currentVersion = "1.0",
                    ),
                    isAdmin = true,
                    onDismiss = {},
                    onVerificarAgora = {},
                    onBaixarAtualizacao = {},
                    onCancelarDownload = {},
                    onSalvarRepositorioGithub = { savedRepoInput = it },
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("atualizacoes_github_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("github_repo_input").performTextInput("https://github.com/henry/crusoe")
        composeTestRule.onNodeWithTag("salvar_github_repo_button").performScrollTo().performClick()
        assertEquals("https://github.com/henry/crusoe", savedRepoInput)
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
}
