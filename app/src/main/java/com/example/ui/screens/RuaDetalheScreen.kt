package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapHoriz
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CaixaEstoque
import com.example.data.model.RuaEstoque
import com.example.data.model.filtrarCaixasSkuPorBusca
import com.example.ui.components.CaixaEstoqueFormSheet
import com.example.ui.components.CaixaSkuAgrupadoCard
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.RuaFormSheet
import com.example.ui.components.formatCount
import com.example.ui.components.formatTimestampFull
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.TurnoLogViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuaDetalheScreen(
    ruaId: String,
    viewModel: TurnoLogViewModel,
    onNavigateBack: () -> Unit,
) {
    val detalheFlow = remember(ruaId) {
        viewModel.observeRuaDetalhe(ruaId)
    }
    val detalheState by detalheFlow.collectAsStateWithLifecycle()
    val ruasResumoState by viewModel.ruasResumoState.collectAsStateWithLifecycle()
    val catalogoProdutos by viewModel.produtosCatalogo.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncCompletedEvent by viewModel.syncCompletedEvent.collectAsStateWithLifecycle()
    val stockSyncMessage by viewModel.stockSyncMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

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

    var searchQuery by rememberSaveable(ruaId) { mutableStateOf("") }
    var showFormSheet by remember { mutableStateOf(false) }
    var caixaParaEditar by remember { mutableStateOf<CaixaEstoque?>(null) }
    var caixaParaVisualizar by remember { mutableStateOf<CaixaEstoque?>(null) }
    var caixaParaTransferir by remember { mutableStateOf<CaixaEstoque?>(null) }
    var caixaParaExcluir by remember { mutableStateOf<CaixaEstoque?>(null) }
    var showRuaMenu by remember { mutableStateOf(false) }
    var showEditarRuaSheet by remember { mutableStateOf(false) }
    var showExcluirRuaDialog by remember { mutableStateOf(false) }

    LaunchedEffect(
        actionError,
        showFormSheet,
        caixaParaEditar,
        showEditarRuaSheet,
    ) {
        val err = actionError
        if (err != null && !showFormSheet && caixaParaEditar == null && !showEditarRuaSheet) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearActionError()
        }
    }

    val successData = (detalheState as? UiState.Success)?.data

    if (caixaParaExcluir != null) {
        val target = caixaParaExcluir!!
        AlertDialog(
            onDismissRequest = { caixaParaExcluir = null },
            title = { Text("Excluir entrada de caixas?") },
            text = {
                val loteInfo = target.lote.trim().takeIf { it.isNotBlank() }?.let { "Lote $it" } ?: "Sem lote"
                Text(
                    "Remover SKU ${target.sku} • $loteInfo (${formatCount(target.quantidade)} un) desta rua?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.excluirCaixaDaRua(
                            ruaId = ruaId,
                            caixaId = target.id,
                        )
                        caixaParaExcluir = null
                    },
                    modifier = Modifier.testTag("confirmar_excluir_caixa_button"),
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { caixaParaExcluir = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (caixaParaVisualizar != null) {
        val item = caixaParaVisualizar!!
        AlertDialog(
            onDismissRequest = { caixaParaVisualizar = null },
            title = { Text("SKU ${item.sku}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.descricao.ifBlank { "Sem descrição" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "Quantidade: ${formatCount(item.quantidade)} un",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    )
                    val paletes = item.numeroPaletes.coerceAtLeast(1L)
                    Text(
                        text = "Paletes: $paletes",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    )
                    if (item.lote.isNotBlank()) {
                        Text(
                            text = "Lote: ${item.lote}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        )
                    }
                    if (item.observacao.isNotBlank()) {
                        Text(
                            text = "Observação: ${item.observacao}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val autor = item.autorDisplay.trim()
                    if (autor.isNotBlank() && autor != "Usuário") {
                        Text(
                            text = "Adicionado por: $autor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "Lançado em: ${formatTimestampFull(item.lancadoEm)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { caixaParaVisualizar = null }) {
                    Text("Fechar")
                }
            },
        )
    }

    if (caixaParaTransferir != null) {
        val target = caixaParaTransferir!!
        val outrasRuas = remember(ruasResumoState, ruaId) {
            (ruasResumoState as? UiState.Success)?.data
                .orEmpty()
                .filter { it.rua.id != ruaId }
        }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) caixaParaTransferir = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text("Transferir palete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SKU ${target.sku} • ${formatCount(target.quantidade)} un",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (outrasRuas.isEmpty()) {
                        Text(
                            text = "Cadastre outra rua na aba Caixas para poder transferir este palete.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Selecione a rua de destino:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        outrasRuas.forEach { destino ->
                            Surface(
                                onClick = {
                                    if (!isSubmitting) {
                                        viewModel.transferirCaixaEntreRuas(
                                            origemRuaId = ruaId,
                                            destinoRuaId = destino.rua.id,
                                            caixaId = target.id,
                                            onSuccess = {
                                                caixaParaTransferir = null
                                            },
                                        )
                                    }
                                },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("destino_transferencia_rua_${destino.rua.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = destino.rua.nome,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = "${formatCount(destino.totalPaletes)} pal.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { caixaParaTransferir = null },
                    enabled = !isSubmitting,
                ) {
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
                    Column {
                        Text(
                            text = successData?.rua?.nome ?: "Rua",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (successData != null) {
                            val palLabel = if (successData.totalPaletes == 1L) {
                                "1 palete"
                            } else {
                                "${formatCount(successData.totalPaletes)} paletes"
                            }
                            Text(
                                text = "${formatCount(successData.totalQuantidade)} un • $palLabel",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("voltar_detalhe_rua"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar para Caixas",
                        )
                    }
                },
                actions = {
                    if (successData != null) {
                        Box {
                            IconButton(
                                onClick = { showRuaMenu = true },
                                modifier = Modifier.testTag("detalhe_rua_menu"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Opções da rua",
                                )
                            }
                            DropdownMenu(
                                expanded = showRuaMenu,
                                onDismissRequest = { showRuaMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Editar rua") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                    onClick = {
                                        showRuaMenu = false
                                        viewModel.clearActionError()
                                        showEditarRuaSheet = true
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
                                        showRuaMenu = false
                                        showExcluirRuaDialog = true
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
            if (successData != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        viewModel.clearActionError()
                        caixaParaEditar = null
                        showFormSheet = true
                    },
                    icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                    text = {
                        Text(
                            text = "Adicionar Caixas",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("adicionar_caixas_fab"),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("rua_detalhe_screen"),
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
                                        text = "Rua não encontrada",
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Button(onClick = onNavigateBack) {
                                        Text("Voltar para Caixas")
                                    }
                                }
                            }
                        } else {
                            if (showExcluirRuaDialog) {
                                AlertDialog(
                                    onDismissRequest = { showExcluirRuaDialog = false },
                                    title = { Text("Excluir rua?") },
                                    text = {
                                        Text(
                                            "Remover \"${data.rua.nome}\" e todas as ${data.caixas.size} entrada(s) de caixas armazenadas nela?"
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(
                                            onClick = {
                                                viewModel.excluirRua(ruaId) {
                                                    showExcluirRuaDialog = false
                                                    onNavigateBack()
                                                }
                                            },
                                        ) {
                                            Text("Excluir", color = MaterialTheme.colorScheme.error)
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showExcluirRuaDialog = false }) {
                                            Text("Cancelar")
                                        }
                                    },
                                )
                            }

                            if (showEditarRuaSheet) {
                                RuaFormSheet(
                                    ruaParaEditar = data.rua,
                                    isSubmitting = isSubmitting,
                                    serverError = actionError,
                                    onDismiss = {
                                        viewModel.clearActionError()
                                        showEditarRuaSheet = false
                                    },
                                    onSubmit = { novoNome, novaObs ->
                                        viewModel.atualizarRua(
                                            ruaId = ruaId,
                                            novoNome = novoNome,
                                            novaObservacao = novaObs,
                                            onSuccess = { showEditarRuaSheet = false },
                                        )
                                    },
                                )
                            }

                            if (showFormSheet || caixaParaEditar != null) {
                                val editing = caixaParaEditar
                                CaixaEstoqueFormSheet(
                                    ruaFixaId = data.rua.id,
                                    ruaFixaNome = data.rua.nome,
                                    catalogoProdutos = catalogoProdutos,
                                    categoriasDisponiveis = categoriasDisponiveis,
                                    caixaParaEditar = editing,
                                    isSubmitting = isSubmitting,
                                    serverError = actionError,
                                    onDismiss = {
                                        viewModel.clearActionError()
                                        showFormSheet = false
                                        caixaParaEditar = null
                                    },
                                    onSubmit = { _, sku, desc, lote, qtd, paletes, produtoId, obs ->
                                        if (editing == null) {
                                            viewModel.adicionarCaixaNaRua(
                                                ruaId = ruaId,
                                                sku = sku,
                                                descricao = desc,
                                                lote = lote,
                                                quantidade = qtd,
                                                numeroPaletes = paletes,
                                                produtoId = produtoId,
                                                observacao = obs,
                                                onSuccess = {
                                                    showFormSheet = false
                                                    scope.launch {
                                                        val msg = if (paletes > 1L) {
                                                            "$paletes paletes duplicados adicionados: SKU $sku (${formatCount(qtd * paletes)} un no total)."
                                                        } else {
                                                            "Entrada adicionada: SKU $sku (${formatCount(qtd)} un • 1 palete)."
                                                        }
                                                        snackbarHostState.showSnackbar(msg)
                                                    }
                                                },
                                            )
                                        } else {
                                            viewModel.atualizarCaixaDaRua(
                                                ruaId = ruaId,
                                                caixaId = editing.id,
                                                sku = sku,
                                                descricao = desc,
                                                lote = lote,
                                                quantidade = qtd,
                                                numeroPaletes = paletes,
                                                produtoId = produtoId,
                                                observacao = obs,
                                                onSuccess = { caixaParaEditar = null },
                                            )
                                        }
                                    },
                                )
                            }

                            RuaDetalheHeaderCard(
                                rua = data.rua,
                                totalQuantidade = data.totalQuantidade,
                                totalPaletes = data.totalPaletes,
                                totalSkus = data.skusAgrupados.size,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )

                            val skusFiltrados = remember(data.skusAgrupados, searchQuery) {
                                filtrarCaixasSkuPorBusca(data.skusAgrupados, searchQuery)
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = 96.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (data.skusAgrupados.isNotEmpty()) {
                                    item(key = "rua_search_bar") {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = { Text("Buscar SKU, descrição ou lote") },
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
                                                .testTag("buscar_caixas_rua_input"),
                                        )
                                    }
                                }

                                if (data.skusAgrupados.isEmpty()) {
                                    item(key = "empty_rua_caixas") {
                                        EmptyRuaCaixasCard(
                                            ruaNome = data.rua.nome,
                                            onAdicionarClick = {
                                                viewModel.clearActionError()
                                                caixaParaEditar = null
                                                showFormSheet = true
                                            },
                                        )
                                    }
                                } else if (skusFiltrados.isEmpty()) {
                                    item(key = "empty_rua_search") {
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
                                        key = { it.skuKey },
                                    ) { skuGrupo ->
                                        CaixaSkuAgrupadoCard(
                                            skuGrupo = skuGrupo,
                                            onViewEntrada = { item -> caixaParaVisualizar = item },
                                            onTransferirEntrada = { item ->
                                                viewModel.clearActionError()
                                                caixaParaTransferir = item
                                            },
                                            onDuplicateEntrada = { item ->
                                                viewModel.clearActionError()
                                                viewModel.duplicarCaixaNaRua(
                                                    ruaId = ruaId,
                                                    caixa = item,
                                                    onSuccess = {
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar("Palete duplicado na rua.")
                                                        }
                                                    },
                                                )
                                            },
                                            onEditEntrada = { item ->
                                                viewModel.clearActionError()
                                                caixaParaEditar = item
                                            },
                                            onDeleteEntrada = { item ->
                                                caixaParaExcluir = item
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
}

@Composable
private fun RuaDetalheHeaderCard(
    rua: RuaEstoque,
    totalQuantidade: Long,
    totalPaletes: Long,
    totalSkus: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (rua.observacao.isNotBlank()) {
                Text(
                    text = rua.observacao,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total em Caixas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${formatCount(totalQuantidade)} un",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Paletes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatCount(totalPaletes),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(0.8f)) {
                    Text(
                        text = "SKUs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = totalSkus.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRuaCaixasCard(
    ruaNome: String,
    onAdicionarClick: () -> Unit,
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
                text = "Nenhuma caixa em $ruaNome",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Adicione entradas com SKU, descrição, quantidade e paletes. Se informar mais de 1 palete, o registro é duplicado automaticamente na rua.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onAdicionarClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("adicionar_primeira_caixa_rua_button"),
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Adicionar Caixas", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
