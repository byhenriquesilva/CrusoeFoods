package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crusoefoods.R
import com.example.data.export.ReportExporter
import com.example.data.model.DestinoSaida
import com.example.data.model.Movimentacao
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.SkuAgrupado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.correspondeBuscaTexto
import com.example.data.model.encontrarMovimentacaoDuplicadaParaLancamento
import com.example.data.model.normalizarTextoBusca
import com.example.ui.components.ContinuousScanReviewDialog
import com.example.ui.components.EditarRegistroBottomSheet
import com.example.ui.components.ExcluirRegistroConfirmDialog
import com.example.ui.components.ExportarRelatorioDialog
import com.example.ui.components.MovimentacaoDetalheDialog
import com.example.ui.components.MovimentacaoFormSheet
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.PalletScannerDialog
import com.example.ui.components.SkuAgrupadoCard
import com.example.ui.components.formatCount
import com.example.ui.components.formatIsoDateToBr
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.TurnoLogViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistroDetalheScreen(
    registroId: String,
    ownerUserId: String = "",
    viewModel: TurnoLogViewModel,
    onNavigateBack: () -> Unit,
) {
    val resolvedOwnerArg = ownerUserId.ifBlank { viewModel.currentUserId }
    val detalheFlow = remember(registroId, resolvedOwnerArg) {
        viewModel.observeRegistroDetalhe(registroId, resolvedOwnerArg)
    }
    val detalheState by detalheFlow.collectAsStateWithLifecycle()
    val catalogoProdutos by viewModel.produtosCatalogo.collectAsStateWithLifecycle()
    val setoresDisponiveis by viewModel.todosSetoresDisponiveis.collectAsStateWithLifecycle()
    val setoresCadastrados by viewModel.setoresCustomizados.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val isScanningPallet by viewModel.isScanningPallet.collectAsStateWithLifecycle()
    val scanError by viewModel.scanError.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val canManageOtherAccounts by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()
    val continuousScanQueue by viewModel.continuousScanQueue.collectAsStateWithLifecycle()
    val ruasResumoState by viewModel.ruasResumoState.collectAsStateWithLifecycle()
    val estoqueCaixasPorSku by viewModel.estoqueCaixasPorSku.collectAsStateWithLifecycle()
    val stockSyncMessage by viewModel.stockSyncMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    LaunchedEffect(stockSyncMessage) {
        val msg = stockSyncMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStockSyncMessage()
        }
    }

    var selectedTab by rememberSaveable(registroId) { mutableStateOf(TipoMovimentacao.SAIDA) }
    var searchQuery by rememberSaveable(registroId) { mutableStateOf("") }
    var showFormSheet by remember { mutableStateOf(false) }
    var scannedDraftParaRevisar by remember { mutableStateOf<Movimentacao?>(null) }
    var scannedSalvoParaConfirmar by remember { mutableStateOf<Movimentacao?>(null) }
    var showScannerDialog by rememberSaveable(registroId) { mutableStateOf(false) }
    var showContinuousReviewDialog by rememberSaveable(registroId) { mutableStateOf(false) }
    var lastContinuousFeedback by remember { mutableStateOf<String?>(null) }
    var historicoMovsLocais by remember { mutableStateOf<List<Movimentacao>>(emptyList()) }
    var movimentacaoParaVisualizar by remember { mutableStateOf<Movimentacao?>(null) }
    var preferredRuaIdParaBaixa by remember { mutableStateOf<String?>(null) }
    var formDestinoSaida by remember { mutableStateOf(DestinoSaida.PRODUCAO) }
    var formObservacao by remember { mutableStateOf("") }

    DisposableEffect(registroId) {
        viewModel.setActiveRegistroId(registroId)
        onDispose {
            viewModel.setActiveRegistroId(null)
            viewModel.limparFilaEscaneamentoContinuo()
        }
    }

    LaunchedEffect(showScannerDialog, registroId) {
        if (showScannerDialog) {
            historicoMovsLocais = viewModel.carregarHistoricoMovimentacoesLocais(excludeRegistroId = registroId)
        }
    }
    var movimentacaoParaEditar by remember { mutableStateOf<Movimentacao?>(null) }
    var movimentacaoParaExcluir by remember { mutableStateOf<Movimentacao?>(null) }
    var showRegistroMenu by remember { mutableStateOf(false) }
    var showEditarRegistroSheet by remember { mutableStateOf(false) }
    var abrirDataNoEditor by remember { mutableStateOf(false) }
    var showExportarDialog by remember { mutableStateOf(false) }
    var showExcluirRegistroDialog by remember { mutableStateOf(false) }

    LaunchedEffect(
        actionError,
        showFormSheet,
        scannedDraftParaRevisar,
        scannedSalvoParaConfirmar,
        movimentacaoParaVisualizar,
        movimentacaoParaEditar,
        showEditarRegistroSheet,
        showScannerDialog,
        showContinuousReviewDialog,
    ) {
        val err = actionError
        if (err != null &&
            !showFormSheet &&
            scannedDraftParaRevisar == null &&
            scannedSalvoParaConfirmar == null &&
            movimentacaoParaVisualizar == null &&
            movimentacaoParaEditar == null &&
            !showEditarRegistroSheet &&
            !showScannerDialog &&
            !showContinuousReviewDialog
        ) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearActionError()
        }
    }

    val semantic = LocalSemanticColors.current
    val activeAccent = if (selectedTab == TipoMovimentacao.SAIDA) {
        semantic.saidaAccent
    } else {
        semantic.retornoAccent
    }

    val successData = (detalheState as? UiState.Success)?.data
    val activeOwnerUid = successData?.registro?.userId?.ifBlank { resolvedOwnerArg }
        ?: resolvedOwnerArg
    val analyzingQueueCount = remember(continuousScanQueue) {
        continuousScanQueue.count { it.isAnalyzing }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    if (movimentacaoParaExcluir != null) {
        val target = movimentacaoParaExcluir!!
        AlertDialog(
            onDismissRequest = { movimentacaoParaExcluir = null },
            title = { Text("Excluir lançamento?") },
            text = {
                val loteInfo = target.lote.trim().takeIf { it.isNotBlank() }?.let { "Lote $it" } ?: "Sem lote"
                Text(
                    "Remover lançamento do SKU ${target.sku} • $loteInfo (${formatCount(target.quantidade)} un)?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.excluirMovimentacao(
                            registroDiarioId = registroId,
                            movimentacaoId = target.id,
                            ownerUserId = activeOwnerUid,
                        )
                        movimentacaoParaExcluir = null
                    }
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { movimentacaoParaExcluir = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Movimentações",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("voltar_detalhe_registro"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar aos registros",
                        )
                    }
                },
                actions = {
                    val registroAtualHeader = (detalheState as? UiState.Success)?.data
                    if (registroAtualHeader != null) {
                        val isSetorDespaletizacao =
                            normalizarTextoBusca(registroAtualHeader.registro.setor) == "despaletizacao"
                        if (isSetorDespaletizacao) {
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    viewModel.clearScanError()
                                    viewModel.clearActionError()
                                    showScannerDialog = true
                                },
                                modifier = Modifier.testTag("escanear_folha_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DocumentScanner,
                                    contentDescription = "Escanear folha de palete",
                                    tint = activeAccent,
                                )
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { showRegistroMenu = true },
                                modifier = Modifier.testTag("detalhe_registro_menu"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Opções do registro",
                                )
                            }
                            DropdownMenu(
                                expanded = showRegistroMenu,
                                onDismissRequest = { showRegistroMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Editar registro") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                    onClick = {
                                        showRegistroMenu = false
                                        viewModel.clearActionError()
                                        abrirDataNoEditor = false
                                        showEditarRegistroSheet = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Alterar data") },
                                    leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                                    onClick = {
                                        showRegistroMenu = false
                                        viewModel.clearActionError()
                                        abrirDataNoEditor = true
                                        showEditarRegistroSheet = true
                                    },
                                    modifier = Modifier.testTag("detalhe_registro_alterar_data"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Exportar") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    onClick = {
                                        showRegistroMenu = false
                                        viewModel.clearExportState()
                                        showExportarDialog = true
                                    },
                                    modifier = Modifier.testTag("detalhe_registro_exportar"),
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Excluir registro",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showRegistroMenu = false
                                        showExcluirRegistroDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            if (detalheState is UiState.Success && (detalheState as UiState.Success).data != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        viewModel.clearActionError()
                        movimentacaoParaEditar = null
                        preferredRuaIdParaBaixa = null
                        formDestinoSaida = DestinoSaida.PRODUCAO
                        formObservacao = ""
                        showFormSheet = true
                    },
                    icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                    text = {
                        Text(
                            text = if (selectedTab == TipoMovimentacao.SAIDA) {
                                "Lançar Saída"
                            } else {
                                "Lançar Retorno"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    containerColor = activeAccent,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("adicionar_movimentacao_button"),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter),
            ) {
                OfflineSyncBanner(
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncCount,
                    isSyncing = isSyncing,
                    onRetrySyncClick = { viewModel.forcarSincronizacao() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (continuousScanQueue.isNotEmpty() && !showScannerDialog && !showContinuousReviewDialog) {
                    BackgroundScanQueueBanner(
                        queueSize = continuousScanQueue.size,
                        analyzingCount = analyzingQueueCount,
                        readyCount = continuousScanQueue.count { !it.isAnalyzing && it.isValidForSave },
                        attentionCount = continuousScanQueue.count { !it.isAnalyzing && !it.isValidForSave },
                        onOpenReview = {
                            viewModel.clearActionError()
                            showContinuousReviewDialog = true
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                when (val state = detalheState) {
                    UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        val data = state.data
                        if (data == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = "Registro não encontrado",
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Button(onClick = onNavigateBack) {
                                        Text("Voltar para lista")
                                    }
                                }
                            }
                        } else {
                            val resumoAtual = remember(data) {
                                RegistroDiarioResumo(
                                    registro = data.registro,
                                    saidasCount = data.saidas.size,
                                    retornosCount = data.retornos.size,
                                )
                            }

                            if (showExcluirRegistroDialog) {
                                ExcluirRegistroConfirmDialog(
                                    resumo = resumoAtual,
                                    isSubmitting = isSubmitting,
                                    showCreator = canManageOtherAccounts,
                                    onDismiss = { showExcluirRegistroDialog = false },
                                    onConfirmDelete = {
                                        viewModel.excluirRegistroDiarioCompleto(
                                            registroId = registroId,
                                            ownerUserId = activeOwnerUid,
                                        ) {
                                            showExcluirRegistroDialog = false
                                            onNavigateBack()
                                        }
                                    },
                                )
                            }

                            if (showEditarRegistroSheet) {
                                EditarRegistroBottomSheet(
                                    resumo = resumoAtual,
                                    setoresDisponiveis = setoresDisponiveis,
                                    isSubmitting = isSubmitting,
                                    serverError = actionError,
                                    onDismiss = {
                                        viewModel.clearActionError()
                                        abrirDataNoEditor = false
                                        showEditarRegistroSheet = false
                                    },
                                    onSubmit = { dataIso, turno, setor, salvarSeNovo ->
                                        val dataMudou = dataIso != data.registro.dataReferencia
                                        viewModel.atualizarRegistroDiario(
                                            registroId = registroId,
                                            dataReferencia = dataIso,
                                            turno = turno,
                                            setor = setor,
                                            salvarSetorSeNovo = salvarSeNovo,
                                            ownerUserId = activeOwnerUid,
                                            onSuccess = {
                                                abrirDataNoEditor = false
                                                showEditarRegistroSheet = false
                                                if (dataMudou) {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            "Data do registro atualizada para ${formatIsoDateToBr(dataIso)}."
                                                        )
                                                    }
                                                }
                                            },
                                        )
                                    },
                                    setoresCadastrados = setoresCadastrados,
                                    categoriasDisponiveis = categoriasDisponiveis,
                                    canManageSetores = canManageOtherAccounts,
                                    abrirDataAoAbrir = abrirDataNoEditor,
                                )
                            }

                            if (showExportarDialog) {
                                ExportarRelatorioDialog(
                                    resumo = resumoAtual,
                                    exportState = exportState,
                                    onSelectFormat = { format ->
                                        viewModel.exportarRelatorioRegistroDiario(
                                            context = context,
                                            registro = data.registro,
                                            format = format,
                                            movimentacoesCarregadas = data.saidas + data.retornos,
                                        )
                                    },
                                    onShareClick = { exported ->
                                        runCatching {
                                            context.startActivity(ReportExporter.buildShareIntent(context, exported))
                                        }.onFailure {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Nenhum aplicativo disponível para compartilhar.")
                                            }
                                        }
                                    },
                                    onOpenFileClick = { exported ->
                                        runCatching {
                                            context.startActivity(ReportExporter.buildViewIntent(context, exported))
                                        }.onFailure {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Nenhum aplicativo instalado para abrir arquivos .${exported.format.extension}.")
                                            }
                                        }
                                    },
                                    onRetryReset = { viewModel.clearExportState() },
                                    onDismiss = {
                                        viewModel.clearExportState()
                                        showExportarDialog = false
                                    },
                                )
                            }

                            val skusAtivos = if (selectedTab == TipoMovimentacao.SAIDA) {
                                data.skusSaida
                            } else {
                                data.skusRetorno
                            }

                            val lotesExistentes = remember(skusAtivos) {
                                skusAtivos
                                    .flatMap { it.lotes }
                                    .filter { !it.semLote }
                                    .map { it.loteDisplay }
                                    .distinct()
                            }

                            if (scannedSalvoParaConfirmar != null) {
                                MovimentacaoDetalheDialog(
                                    movimentacao = scannedSalvoParaConfirmar!!,
                                    isNewlySavedConfirmation = true,
                                    onDismiss = {
                                        viewModel.clearActionError()
                                        scannedSalvoParaConfirmar = null
                                    },
                                )
                            }

                            if (movimentacaoParaVisualizar != null) {
                                val movView = movimentacaoParaVisualizar!!
                                val ruaNomeView = (ruasResumoState as? UiState.Success)?.data
                                    ?.firstOrNull { it.rua.id == movView.estoqueRuaId }
                                    ?.rua?.nome
                                MovimentacaoDetalheDialog(
                                    movimentacao = movView,
                                    ruaNomeDisplay = ruaNomeView,
                                    onDismiss = { movimentacaoParaVisualizar = null },
                                )
                            }

                            if (showFormSheet || movimentacaoParaEditar != null || scannedDraftParaRevisar != null) {
                                val isDraftAlreadySaved = remember(
                                    scannedDraftParaRevisar,
                                    movimentacaoParaEditar,
                                    data.saidas,
                                    data.retornos,
                                    selectedTab,
                                ) {
                                    val draft = scannedDraftParaRevisar
                                    if (movimentacaoParaEditar != null || draft == null) {
                                        false
                                    } else {
                                        encontrarMovimentacaoDuplicadaParaLancamento(
                                            existentes = data.saidas + data.retornos,
                                            tipo = selectedTab,
                                            descricao = draft.descricao,
                                            lote = draft.lote,
                                            numeroOrdem = draft.numeroOrdem,
                                            sscc = draft.sscc,
                                            codigoBarras = draft.codigoBarras,
                                        ) != null
                                    }
                                }
                                val ruasDisponiveis = (ruasResumoState as? UiState.Success)?.data.orEmpty()
                                MovimentacaoFormSheet(
                                    tipo = selectedTab,
                                    catalogoProdutos = catalogoProdutos,
                                    lotesExistentes = lotesExistentes,
                                    movimentacaoParaEditar = movimentacaoParaEditar,
                                    scannedDraft = scannedDraftParaRevisar,
                                    isAlreadySaved = isDraftAlreadySaved,
                                    estoqueCaixasPorSku = estoqueCaixasPorSku,
                                    ruasDisponiveis = ruasDisponiveis,
                                    preferredRuaId = preferredRuaIdParaBaixa,
                                    onPreferredRuaIdChange = { preferredRuaIdParaBaixa = it },
                                    isSubmitting = isSubmitting,
                                    serverError = actionError,
                                    onDismiss = {
                                        viewModel.clearActionError()
                                        showFormSheet = false
                                        movimentacaoParaEditar = null
                                        scannedDraftParaRevisar = null
                                        preferredRuaIdParaBaixa = null
                                        formDestinoSaida = DestinoSaida.PRODUCAO
                                        formObservacao = ""
                                    },
                                    onSubmit = { sku, desc, lote, qtd, paletes, produtoId, palletDetails ->
                                        val editing = movimentacaoParaEditar
                                        val ruaSelecionada = preferredRuaIdParaBaixa
                                        val destinoSelecionado = formDestinoSaida
                                        val obsParaSalvar = if (selectedTab == TipoMovimentacao.RETORNO && ruaSelecionada.isNullOrBlank()) {
                                            formObservacao
                                        } else {
                                            ""
                                        }
                                        if (editing == null) {
                                            val isScannedReview = scannedDraftParaRevisar != null
                                            viewModel.adicionarMovimentacao(
                                                registroDiarioId = registroId,
                                                tipo = selectedTab,
                                                sku = sku,
                                                descricao = desc,
                                                lote = lote,
                                                quantidade = qtd,
                                                numeroPaletes = paletes,
                                                produtoId = produtoId,
                                                palletDetails = palletDetails,
                                                ownerUserId = activeOwnerUid,
                                                checkDuplicatePallet = isScannedReview,
                                                movimentacoesExistentes = if (isScannedReview) {
                                                    data.saidas + data.retornos
                                                } else {
                                                    null
                                                },
                                                preferredRuaId = ruaSelecionada,
                                                destinoSaida = destinoSelecionado,
                                                observacao = obsParaSalvar,
                                                onSuccess = {
                                                    showFormSheet = false
                                                    scannedDraftParaRevisar = null
                                                    preferredRuaIdParaBaixa = null
                                                    formDestinoSaida = DestinoSaida.PRODUCAO
                                                    formObservacao = ""
                                                },
                                            )
                                        } else {
                                            viewModel.atualizarMovimentacao(
                                                registroDiarioId = registroId,
                                                movimentacaoId = editing.id,
                                                sku = sku,
                                                descricao = desc,
                                                lote = lote,
                                                quantidade = qtd,
                                                numeroPaletes = paletes,
                                                produtoId = produtoId,
                                                palletDetails = palletDetails,
                                                ownerUserId = activeOwnerUid,
                                                preferredRuaId = ruaSelecionada,
                                                destinoSaida = destinoSelecionado,
                                                observacao = obsParaSalvar,
                                                 onSuccess = {
                                                     movimentacaoParaEditar = null
                                                     preferredRuaIdParaBaixa = null
                                                     formDestinoSaida = DestinoSaida.PRODUCAO
                                                     formObservacao = ""
                                                 },
                                             )
                                         }
                                     },
                                     setorDoRegistro = data.registro.setor,
                                     setoresCadastrados = setoresCadastrados,
                                     categoriasDisponiveis = categoriasDisponiveis,
                                     destinoSaida = formDestinoSaida,
                                     onDestinoSaidaChange = { formDestinoSaida = it },
                                     observacao = formObservacao,
                                     onObservacaoChange = { formObservacao = it },
                                 )
                             }

                            // Compact minimalist header: Data, Turno, Setor (+ Conta for Admin)
                            MinimalRegistroHeader(
                                registro = data.registro,
                                showCreator = canManageOtherAccounts,
                                onEditarDataClick = {
                                    viewModel.clearActionError()
                                    abrirDataNoEditor = true
                                    showEditarRegistroSheet = true
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )

                            // Two independent tabs inside the same RegistroDiario
                            val selectedIndex = if (selectedTab == TipoMovimentacao.SAIDA) 0 else 1
                            PrimaryTabRow(
                                selectedTabIndex = selectedIndex,
                                containerColor = MaterialTheme.colorScheme.background,
                                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline) },
                                indicator = {
                                    TabRowDefaults.PrimaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(selectedIndex),
                                        width = Dp.Unspecified,
                                        color = activeAccent,
                                        height = 2.5.dp,
                                    )
                                },
                            ) {
                                Tab(
                                    selected = selectedTab == TipoMovimentacao.SAIDA,
                                    onClick = { selectedTab = TipoMovimentacao.SAIDA },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.CallMade,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(id = R.string.tab_saidas),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    selectedContentColor = semantic.saidaAccent,
                                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("tab_saidas"),
                                )
                                Tab(
                                    selected = selectedTab == TipoMovimentacao.RETORNO,
                                    onClick = { selectedTab = TipoMovimentacao.RETORNO },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.CallReceived,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(id = R.string.tab_retornos),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    selectedContentColor = semantic.retornoAccent,
                                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("tab_retornos"),
                                )
                            }

                            val skusFiltrados = remember(skusAtivos, searchQuery) {
                                filtrarSkusPorBusca(skusAtivos, searchQuery)
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 12.dp,
                                    bottom = 96.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (skusAtivos.isNotEmpty()) {
                                    item(key = "search_bar") {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = { Text("Buscar") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Search,
                                                    contentDescription = null,
                                                )
                                            },
                                            trailingIcon = {
                                                if (searchQuery.isNotEmpty()) {
                                                    IconButton(onClick = { searchQuery = "" }) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Close,
                                                            contentDescription = "Limpar busca",
                                                        )
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("buscar_movimentacoes_input"),
                                        )
                                    }
                                }

                                if (skusAtivos.isEmpty()) {
                                    item(key = "empty_tab") {
                                        EmptyTabMinimalCard(
                                            tipo = selectedTab,
                                            accentColor = activeAccent,
                                            onRegistrarClick = {
                                                viewModel.clearActionError()
                                                movimentacaoParaEditar = null
                                                showFormSheet = true
                                            },
                                        )
                                    }
                                } else if (skusFiltrados.isEmpty()) {
                                    item(key = "empty_search") {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = "Nenhum SKU ou lote corresponde a \"$searchQuery\".",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(20.dp),
                                            )
                                        }
                                    }
                                } else {
                                    items(
                                        items = skusFiltrados,
                                        key = { "${selectedTab.code}_${it.skuKey}" },
                                    ) { skuGrupo ->
                                        SkuAgrupadoCard(
                                            skuGrupo = skuGrupo,
                                            accentColor = activeAccent,
                                            onViewMovimentacao = { mov ->
                                                movimentacaoParaVisualizar = mov
                                            },
                                            onDuplicateMovimentacao = { mov ->
                                                viewModel.clearActionError()
                                                viewModel.duplicarMovimentacao(
                                                    registroDiarioId = registroId,
                                                    movimentacao = mov,
                                                    ownerUserId = activeOwnerUid,
                                                    onSuccess = {
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar("Item duplicado com sucesso.")
                                                        }
                                                    },
                                                )
                                            },
                                            onEditMovimentacao = { mov ->
                                                viewModel.clearActionError()
                                                preferredRuaIdParaBaixa = mov.estoqueRuaId.ifBlank { null }
                                                formDestinoSaida = mov.resolvedDestinoSaida()
                                                formObservacao = mov.observacao
                                                movimentacaoParaEditar = mov
                                            },
                                            onDeleteMovimentacao = { mov ->
                                                movimentacaoParaExcluir = mov
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (successData != null && showScannerDialog) {
        val movsDoDia = remember(successData.saidas, successData.retornos) {
            successData.saidas + successData.retornos
        }
        val movsMesmoTipo = remember(
            selectedTab,
            successData.saidas,
            successData.retornos,
            continuousScanQueue,
        ) {
            val dbList = if (selectedTab == TipoMovimentacao.SAIDA) {
                successData.saidas
            } else {
                successData.retornos
            }
            dbList + continuousScanQueue
                .filter { it.tipo == selectedTab }
                .map { it.toMovimentacao() }
        }
        val movsConhecidas = remember(movsDoDia, historicoMovsLocais, continuousScanQueue) {
            movsDoDia + historicoMovsLocais + continuousScanQueue.map { it.toMovimentacao() }
        }

        PalletScannerDialog(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            isScanning = false,
            scanError = scanError,
            movimentacoesMesmoTipo = movsMesmoTipo,
            movimentacoesConhecidas = movsConhecidas,
            catalogoProdutos = catalogoProdutos,
            isOnline = isOnline,
            continuousQueueCount = continuousScanQueue.size,
            backgroundAnalyzingCount = analyzingQueueCount,
            allowCloseWithPendingQueue = true,
            useWindowDialog = false,
            lastContinuousFeedback = lastContinuousFeedback,
            onOpenContinuousReview = {
                viewModel.clearScanError()
                viewModel.clearActionError()
                showScannerDialog = false
                showContinuousReviewDialog = true
            },
            onClearError = { viewModel.clearScanError() },
            onBitmapCaptured = { bitmap, liveBarcode ->
                lastContinuousFeedback = null
                viewModel.enfileirarAnaliseSegundoPlano(
                    registroDiarioId = registroId,
                    tipo = selectedTab,
                    bitmap = bitmap,
                    ownerUserId = activeOwnerUid,
                    movimentacoesExistentes = movsDoDia,
                    liveBarcode = liveBarcode,
                    onQueued = {
                        lastContinuousFeedback = "Folha na fila • analisando em 2º plano..."
                    },
                    onFinished = { item ->
                        lastContinuousFeedback = when {
                            item.analysisError != null -> item.analysisError
                            item.isValidForSave ->
                                "Pronto para revisar: SKU ${item.sku} (${formatCount(item.quantidade)} un)"
                            else -> "Análise concluída — complete na revisão antes de salvar"
                        }
                    },
                )
            },
            onQuickSaveFromBarcode = { barcode, matched ->
                lastContinuousFeedback = null
                viewModel.adicionarBarcodeNaFilaContinua(
                    registroDiarioId = registroId,
                    tipo = selectedTab,
                    barcode = barcode,
                    matchedKnownMovimentacao = matched,
                    ownerUserId = activeOwnerUid,
                    movimentacoesExistentes = movsDoDia,
                    onAdded = { item ->
                        lastContinuousFeedback = if (item.isValidForSave) {
                            "Adicionado para revisão via SSCC: SKU ${item.sku} (${formatCount(item.quantidade)} un)"
                        } else {
                            "Adicionado para revisão via SSCC (completar dados)"
                        }
                    },
                )
            },
            onReviewFromBarcode = { barcode, matched ->
                lastContinuousFeedback = null
                viewModel.adicionarBarcodeNaFilaContinua(
                    registroDiarioId = registroId,
                    tipo = selectedTab,
                    barcode = barcode,
                    matchedKnownMovimentacao = matched,
                    ownerUserId = activeOwnerUid,
                    movimentacoesExistentes = movsDoDia,
                    onAdded = {
                        showScannerDialog = false
                        showContinuousReviewDialog = true
                    },
                )
            },
            onDismiss = {
                viewModel.clearScanError()
                showScannerDialog = false
            },
        )
    }

    if (successData != null && showContinuousReviewDialog) {
        val movsDoDia = remember(successData.saidas, successData.retornos) {
            successData.saidas + successData.retornos
        }
        val skusAtivosReview = if (selectedTab == TipoMovimentacao.SAIDA) {
            successData.skusSaida
        } else {
            successData.skusRetorno
        }
        val lotesExistentesReview = remember(skusAtivosReview) {
            skusAtivosReview
                .flatMap { it.lotes }
                .filter { !it.semLote }
                .map { it.loteDisplay }
                .distinct()
        }
        val ruasDisponiveisReview = (ruasResumoState as? UiState.Success)?.data.orEmpty()
        ContinuousScanReviewDialog(
            items = continuousScanQueue,
            catalogoProdutos = catalogoProdutos,
            lotesExistentes = lotesExistentesReview,
            isSubmitting = isSubmitting,
            actionError = actionError,
            onNavigateBackToScanner = {
                viewModel.clearActionError()
                viewModel.clearScanError()
                showContinuousReviewDialog = false
                showScannerDialog = true
            },
            onEditItem = { localId, sku, desc, lote, qtd, paletes, produtoId, palletDetails ->
                viewModel.clearActionError()
                viewModel.atualizarItemEscaneamentoContinuo(
                    localId = localId,
                    sku = sku,
                    descricao = desc,
                    lote = lote,
                    quantidade = qtd,
                    numeroPaletes = paletes,
                    produtoId = produtoId,
                    palletDetails = palletDetails,
                )
            },
            onDeleteItem = { localId ->
                viewModel.clearActionError()
                viewModel.removerItemEscaneamentoContinuo(localId)
            },
            onConfirmAll = {
                viewModel.confirmarLoteEscaneamentoContinuo(
                    registroDiarioId = registroId,
                    ownerUserId = activeOwnerUid,
                    movimentacoesExistentes = movsDoDia,
                    onSuccess = { totalSalvos ->
                        lastContinuousFeedback = null
                        showContinuousReviewDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "$totalSalvos palete(s) adicionado(s) ao registro."
                            )
                        }
                    },
                )
            },
            onRetryItem = { localId ->
                viewModel.clearActionError()
                viewModel.tentarNovamenteItemNaFila(
                    localId = localId,
                    movimentacoesExistentes = movsDoDia,
                )
            },
            useWindowDialog = false,
            setorDoRegistro = successData.registro.setor,
            setoresCadastrados = setoresCadastrados,
            categoriasDisponiveis = categoriasDisponiveis,
            ruasDisponiveis = ruasDisponiveisReview,
            estoqueCaixasPorSku = estoqueCaixasPorSku,
            onUpdateRetornoRua = { localId, ruaId ->
                viewModel.atualizarRetornoRuaItemContinuo(localId, ruaId)
            },
            onUpdateDestinoSaida = { localId, destino ->
                viewModel.atualizarDestinoSaidaItemContinuo(localId, destino)
            },
            onUpdateObservacao = { localId, obs ->
                viewModel.atualizarObservacaoItemContinuo(localId, obs)
            },
        )
    }
    }
}

private fun filtrarSkusPorBusca(
    skus: List<SkuAgrupado>,
    query: String,
): List<SkuAgrupado> {
    val q = normalizarTextoBusca(query)
    if (q.isEmpty()) return skus

    return skus.mapNotNull { skuGrupo ->
        val matchesSkuOrDesc = correspondeBuscaTexto(skuGrupo.skuDisplay, q) ||
            skuGrupo.descricoes.any { correspondeBuscaTexto(it, q) }

        if (matchesSkuOrDesc) {
            skuGrupo
        } else {
            val matchingLotes = skuGrupo.lotes.filter { lote ->
                correspondeBuscaTexto(lote.loteDisplay, q) ||
                    lote.lancamentos.any { mov ->
                        correspondeBuscaTexto(mov.materiaPrima, q) ||
                            correspondeBuscaTexto(mov.paleteMp, q) ||
                            correspondeBuscaTexto(mov.sscc, q) ||
                            correspondeBuscaTexto(mov.codigoBarras, q) ||
                            correspondeBuscaTexto(mov.numeroOrdem, q)
                    }
            }
            if (matchingLotes.isEmpty()) {
                null
            } else {
                skuGrupo.copy(
                    lotes = matchingLotes,
                    totalQuantidade = matchingLotes.sumOf { it.totalQuantidade },
                    totalPaletes = matchingLotes.sumOf { it.totalPaletes },
                )
            }
        }
    }
}

@Composable
private fun MinimalRegistroHeader(
    registro: RegistroDiario,
    showCreator: Boolean = false,
    onEditarDataClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(
                            onClickLabel = "Alterar data do registro",
                            onClick = onEditarDataClick,
                        )
                        .testTag("detalhe_registro_data_button"),
                ) {
                    Text(
                        text = "${formatIsoDateToBr(registro.dataReferencia)} • ${registro.turno}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = "Alterar data do registro",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = registro.setor,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showCreator && (registro.criadoPorEmail.isNotBlank() || registro.criadoPorNome.isNotBlank() || registro.userId.isNotBlank())) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Conta: ${registro.autorDisplay}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTabMinimalCard(
    tipo: TipoMovimentacao,
    accentColor: Color,
    onRegistrarClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (tipo == TipoMovimentacao.SAIDA) {
                    "Nenhuma saída registrada"
                } else {
                    "Nenhum retorno registrado"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Os lançamentos serão agrupados automaticamente por SKU e depois por lote.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onRegistrarClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (tipo == TipoMovimentacao.SAIDA) {
                        "Adicionar Saída"
                    } else {
                        "Adicionar Retorno"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun BackgroundScanQueueBanner(
    queueSize: Int,
    analyzingCount: Int,
    readyCount: Int,
    attentionCount: Int,
    onOpenReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasAnalyzing = analyzingCount > 0
    val hasAttention = attentionCount > 0 && analyzingCount == 0
    val containerColor = when {
        hasAnalyzing -> MaterialTheme.colorScheme.secondaryContainer
        hasAttention -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        hasAnalyzing -> MaterialTheme.colorScheme.onSecondaryContainer
        hasAttention -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val borderColor = when {
        hasAnalyzing -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
        hasAttention -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    }

    val titleText = if (hasAnalyzing) {
        "Analisando $analyzingCount de $queueSize folha(s) em 2º plano..."
    } else if (attentionCount > 0) {
        "$queueSize leitura(s) na fila • $attentionCount precisa(m) revisão"
    } else {
        "$readyCount leitura(s) pronta(s) para revisar e salvar"
    }

    val subtitleText = buildString {
        if (readyCount > 0) append("$readyCount pronta(s)")
        if (attentionCount > 0) {
            if (isNotEmpty()) append(" • ")
            append("$attentionCount pendente(s)")
        }
        if (isEmpty()) {
            append("Você pode continuar usando o app enquanto lê")
        }
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("fila_analise_segundo_plano_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (hasAnalyzing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.DocumentScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Button(
                onClick = onOpenReview,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("abrir_revisao_segundo_plano_button"),
            ) {
                Text(
                    text = "Revisar e Salvar",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

