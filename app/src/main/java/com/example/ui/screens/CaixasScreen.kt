package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.ReportExporter
import com.example.data.model.RuaEstoque
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.filtrarRuasEstoque
import com.example.ui.components.CaixaEstoqueFormSheet
import com.example.ui.components.ExportarRelatorioEstoqueDialog
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.RuaFormSheet
import com.example.ui.components.formatCount
import com.example.ui.components.todayIsoDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.TurnoLogViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaixasScreen(
    viewModel: TurnoLogViewModel,
    onAbrirRuaClick: (ruaId: String) -> Unit,
    bottomOverlayPadding: Dp = 0.dp,
    excludeBottomWindowInsetsForFloatingBar: Boolean = false,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val ruasState by viewModel.ruasResumoState.collectAsStateWithLifecycle()
    val catalogoProdutos by viewModel.produtosCatalogo.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val movimentacoesCaixas by viewModel.movimentacoesCaixas.collectAsStateWithLifecycle()
    val contasConectadas by viewModel.contasConectadas.collectAsStateWithLifecycle()
    val isAdminOrDev by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()
    val estoqueCaixasExportState by viewModel.estoqueCaixasExportState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncCompletedEvent by viewModel.syncCompletedEvent.collectAsStateWithLifecycle()
    val stockSyncMessage by viewModel.stockSyncMessage.collectAsStateWithLifecycle()

    LaunchedEffect(syncCompletedEvent) {
        if (syncCompletedEvent > 0L) {
            snackbarHostState.showSnackbar("Dados sincronizados com o banco de dados.")
        }
    }

    LaunchedEffect(stockSyncMessage) {
        val msg = stockSyncMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStockSyncMessage()
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showNovaRuaSheet by remember { mutableStateOf(false) }
    var ruaParaEditar by remember { mutableStateOf<RuaEstoque?>(null) }
    var ruaParaExcluir by remember { mutableStateOf<RuaEstoqueResumo?>(null) }
    var showEntradaCaixaSheet by remember { mutableStateOf(false) }
    var entradaRuaFixa by remember { mutableStateOf<RuaEstoque?>(null) }
    var showExportarEstoqueDialog by remember { mutableStateOf(false) }

    LaunchedEffect(actionError, showNovaRuaSheet, ruaParaEditar, showEntradaCaixaSheet) {
        val err = actionError
        if (err != null && !showNovaRuaSheet && ruaParaEditar == null && !showEntradaCaixaSheet) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearActionError()
        }
    }

    if (showNovaRuaSheet || ruaParaEditar != null) {
        val editing = ruaParaEditar
        RuaFormSheet(
            ruaParaEditar = editing,
            isSubmitting = isSubmitting,
            serverError = actionError,
            onDismiss = {
                viewModel.clearActionError()
                showNovaRuaSheet = false
                ruaParaEditar = null
            },
            onSubmit = { nome, observacao ->
                if (editing == null) {
                    viewModel.criarRua(
                        nome = nome,
                        observacao = observacao,
                        onSuccess = {
                            showNovaRuaSheet = false
                            scope.launch {
                                snackbarHostState.showSnackbar("Rua \"$nome\" criada.")
                            }
                        },
                    )
                } else {
                    viewModel.atualizarRua(
                        ruaId = editing.id,
                        novoNome = nome,
                        novaObservacao = observacao,
                        onSuccess = {
                            ruaParaEditar = null
                            scope.launch {
                                snackbarHostState.showSnackbar("Rua atualizada.")
                            }
                        },
                    )
                }
            },
        )
    }

    if (showEntradaCaixaSheet) {
        val ruasDisponiveis = (ruasState as? UiState.Success)?.data.orEmpty()
        CaixaEstoqueFormSheet(
            ruaFixaId = entradaRuaFixa?.id,
            ruaFixaNome = entradaRuaFixa?.nome,
            ruasDisponiveis = ruasDisponiveis,
            catalogoProdutos = catalogoProdutos,
            categoriasDisponiveis = categoriasDisponiveis,
            isSubmitting = isSubmitting,
            serverError = actionError,
            onSolicitarCriarRua = {
                viewModel.clearActionError()
                showEntradaCaixaSheet = false
                entradaRuaFixa = null
                showNovaRuaSheet = true
            },
            onDismiss = {
                viewModel.clearActionError()
                showEntradaCaixaSheet = false
                entradaRuaFixa = null
            },
            onSubmit = { ruaId, sku, desc, lote, qtd, paletes, produtoId, observacao ->
                viewModel.adicionarCaixaNaRua(
                    ruaId = ruaId,
                    sku = sku,
                    descricao = desc,
                    lote = lote,
                    quantidade = qtd,
                    numeroPaletes = paletes,
                    produtoId = produtoId,
                    observacao = observacao,
                    onSuccess = {
                        showEntradaCaixaSheet = false
                        entradaRuaFixa = null
                        scope.launch {
                            val msg = if (paletes > 1L) {
                                "$paletes paletes duplicados registrados: SKU $sku (${formatCount(qtd)} un cada • total ${formatCount(qtd * paletes)} un)."
                            } else {
                                "Entrada registrada: SKU $sku (${formatCount(qtd)} un • 1 palete)."
                            }
                            snackbarHostState.showSnackbar(msg)
                        }
                    },
                )
            },
        )
    }

    if (showExportarEstoqueDialog) {
        val ruasResumoList = (ruasState as? UiState.Success)?.data.orEmpty()
        ExportarRelatorioEstoqueDialog(
            ruasResumo = ruasResumoList,
            movimentacoes = movimentacoesCaixas,
            contasConectadas = contasConectadas,
            isAdminOrDev = isAdminOrDev,
            currentUserId = viewModel.currentUserId,
            initialAnchorDateIso = todayIsoDate(),
            exportState = estoqueCaixasExportState,
            onExportExcel = { exportScope, anchorIso, targetContaUid, contaLabel ->
                viewModel.exportarRelatorioEstoqueCaixasExcel(
                    context = context,
                    scope = exportScope,
                    anchorDateIso = anchorIso,
                    targetContaUserId = targetContaUid,
                    contaEscopoLabel = contaLabel,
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
                        snackbarHostState.showSnackbar("Nenhum aplicativo instalado para abrir arquivos .xlsx.")
                    }
                }
            },
            onRetryReset = { viewModel.clearEstoqueCaixasExportState() },
            onDismiss = {
                viewModel.clearEstoqueCaixasExportState()
                showExportarEstoqueDialog = false
            },
        )
    }

    if (ruaParaExcluir != null) {
        val target = ruaParaExcluir!!
        AlertDialog(
            onDismissRequest = { ruaParaExcluir = null },
            title = { Text("Excluir rua?") },
            text = {
                val detalhe = if (target.totalPaletes > 0L) {
                    " Esta rua possui ${formatCount(target.totalPaletes)} palete(s) (${formatCount(target.totalQuantidade)} un), que também serão removidos."
                } else {
                    ""
                }
                Text("Remover \"${target.rua.nome}\" do estoque de caixas?$detalhe")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.excluirRua(target.rua.id) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Rua removida do estoque.")
                            }
                        }
                        ruaParaExcluir = null
                    },
                    modifier = Modifier.testTag("confirmar_excluir_rua_button"),
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { ruaParaExcluir = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    val navBarBottomPadding = if (excludeBottomWindowInsetsForFloatingBar) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }

    Scaffold(
        contentWindowInsets = if (excludeBottomWindowInsetsForFloatingBar) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        } else {
            WindowInsets.safeDrawing
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .then(
                        if (excludeBottomWindowInsetsForFloatingBar) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        }
                    )
                    .padding(bottom = bottomOverlayPadding),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "CAIXAS",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.clearEstoqueCaixasExportState()
                            showExportarEstoqueDialog = true
                        },
                        modifier = Modifier.testTag("relatorio_estoque_caixas_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TableChart,
                            contentDescription = "Relatório Excel do estoque de caixas",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    TextButton(
                        onClick = {
                            viewModel.clearActionError()
                            entradaRuaFixa = null
                            showEntradaCaixaSheet = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("entrada_caixas_rapida_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddBox,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Entrada", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    viewModel.clearActionError()
                    ruaParaEditar = null
                    showNovaRuaSheet = true
                },
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nova Rua", style = MaterialTheme.typography.labelLarge) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .then(
                        if (excludeBottomWindowInsetsForFloatingBar) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        }
                    )
                    .padding(bottom = if (bottomOverlayPadding > 0.dp) 80.dp else 0.dp)
                    .testTag("nova_rua_fab"),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("caixas_screen"),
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

                when (val state = ruasState) {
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
                        val todasRuas = state.data
                        val filtradas = remember(todasRuas, searchQuery) {
                            filtrarRuasEstoque(todasRuas, searchQuery)
                        }
                        val totalPaletesGeral = remember(todasRuas) {
                            todasRuas.sumOf { it.totalPaletes }
                        }
                        val totalUnidadesGeral = remember(todasRuas) {
                            todasRuas.sumOf { it.totalQuantidade }
                        }
                        val listBottomPadding = if (bottomOverlayPadding > 0.dp) {
                            bottomOverlayPadding + 64.dp + navBarBottomPadding
                        } else {
                            96.dp
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                top = 8.dp,
                                end = 16.dp,
                                bottom = listBottomPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item(key = "caixas_summary_card") {
                                EstoqueCaixasResumoCard(
                                    totalRuas = todasRuas.size,
                                    totalPaletes = totalPaletesGeral,
                                    totalQuantidade = totalUnidadesGeral,
                                )
                            }

                            if (todasRuas.isNotEmpty()) {
                                item(key = "caixas_search_bar") {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Buscar rua, SKU, descrição ou lote") },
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
                                            .testTag("buscar_caixas_input"),
                                    )
                                }
                            }

                            if (todasRuas.isEmpty()) {
                                item(key = "empty_ruas") {
                                    EmptyRuasCard(
                                        onCriarRuaClick = {
                                            viewModel.clearActionError()
                                            ruaParaEditar = null
                                            showNovaRuaSheet = true
                                        },
                                    )
                                }
                            } else if (filtradas.isEmpty()) {
                                item(key = "empty_search_ruas") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "Nenhuma rua ou caixa corresponde a \"$searchQuery\".",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(20.dp),
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = filtradas,
                                    key = { it.rua.id },
                                ) { resumo ->
                                    RuaEstoqueResumoCard(
                                        resumo = resumo,
                                        onAbrirClick = { onAbrirRuaClick(resumo.rua.id) },
                                        onAdicionarCaixaClick = {
                                            viewModel.clearActionError()
                                            entradaRuaFixa = resumo.rua
                                            showEntradaCaixaSheet = true
                                        },
                                        onEditarRuaClick = {
                                            viewModel.clearActionError()
                                            ruaParaEditar = resumo.rua
                                        },
                                        onExcluirRuaClick = {
                                            ruaParaExcluir = resumo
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

@Composable
private fun EstoqueCaixasResumoCard(
    totalRuas: Int,
    totalPaletes: Long,
    totalQuantidade: Long,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caixas_resumo_geral_card"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            val compact = maxWidth < 310.dp
            if (compact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBlock("Ruas", totalRuas.toString())
                    MetricBlock("Paletes", formatCount(totalPaletes))
                    MetricBlock("Caixas (un)", formatCount(totalQuantidade), highlight = true)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetricBlock("Ruas", totalRuas.toString(), modifier = Modifier.weight(1f))
                    MetricBlock("Paletes", formatCount(totalPaletes), modifier = Modifier.weight(1f))
                    MetricBlock(
                        "Caixas (un)",
                        formatCount(totalQuantidade),
                        highlight = true,
                        modifier = Modifier.weight(1.2f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBlock(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = if (highlight) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuaEstoqueResumoCard(
    resumo: RuaEstoqueResumo,
    onAbrirClick: () -> Unit,
    onAdicionarCaixaClick: () -> Unit,
    onEditarRuaClick: () -> Unit,
    onExcluirRuaClick: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onAbrirClick,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rua_card_${resumo.rua.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = resumo.rua.nome,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (resumo.rua.observacao.isNotBlank()) {
                        Text(
                            text = resumo.rua.observacao,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("rua_menu_${resumo.rua.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Opções da rua ${resumo.rua.nome}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Entrada de caixas") },
                            leadingIcon = { Icon(Icons.Outlined.AddBox, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onAdicionarCaixaClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Editar rua") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditarRuaClick()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Excluir rua",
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
                                menuExpanded = false
                                onExcluirRuaClick()
                            },
                        )
                    }
                }
            }

            val palLabel = if (resumo.totalPaletes == 1L) {
                "1 palete"
            } else {
                "${formatCount(resumo.totalPaletes)} paletes"
            }
            val skuLabel = if (resumo.totalSkusDistintos == 1) {
                "1 SKU"
            } else {
                "${resumo.totalSkusDistintos} SKUs"
            }
            Text(
                text = if (resumo.totalPaletes == 0L) {
                    "Rua vazia • toque para adicionar caixas"
                } else {
                    "${formatCount(resumo.totalQuantidade)} un • $palLabel • $skuLabel"
                },
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                ),
                color = if (resumo.totalPaletes == 0L) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )

            if (resumo.skusAgrupados.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    resumo.skusAgrupados.take(3).forEach { sku ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = "SKU ${sku.skuDisplay} • ${formatCount(sku.totalQuantidade)} un",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (resumo.skusAgrupados.size > 3) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "+${resumo.skusAgrupados.size - 3} SKU(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyRuasCard(
    onCriarRuaClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_ruas_card"),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Inventory2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = "Nenhuma rua cadastrada",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "Crie ruas para organizar os paletes de caixas em estoque. Cada saída lançada no Registro Diário dará baixa automática nas caixas correspondentes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onCriarRuaClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("criar_primeira_rua_button"),
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Criar Primeira Rua", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
