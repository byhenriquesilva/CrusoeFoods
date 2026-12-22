package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Warehouse
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AcaoAuditoria
import com.example.data.model.AuditoriaServidor
import com.example.data.model.ContaConectada
import com.example.data.model.EntidadeAuditoria
import com.example.data.model.ItemExcluidoUi
import com.example.data.model.RegistroAuditoria
import com.example.data.model.StatusAcessoConta
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.formatTimestampShort
import com.example.ui.viewmodel.TurnoLogViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevRecoveryScreen(
    viewModel: TurnoLogViewModel,
    bottomOverlayPadding: Dp = 0.dp,
    excludeBottomWindowInsetsForFloatingBar: Boolean = false,
) {
    val itensExcluidos by viewModel.itensExcluidosState.collectAsStateWithLifecycle()
    val historico by viewModel.historicoAuditoriaState.collectAsStateWithLifecycle()
    val auditoriaServidor by viewModel.auditoriaServidorState.collectAsStateWithLifecycle()
    val contasGerenciamento by viewModel.contasGerenciamentoDevState.collectAsStateWithLifecycle()
    val updatingCargoUserId by viewModel.updatingCargoUserId.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Lixeira, 1 = App, 2 = Servidor, 3 = Acessos
    var searchQuery by remember { mutableStateOf("") }
    var filtroEntidade by remember { mutableStateOf<EntidadeAuditoria?>(null) }
    var filtroAcao by remember { mutableStateOf<AcaoAuditoria?>(null) }

    var pendingRestoreItem by remember { mutableStateOf<ItemExcluidoUi?>(null) }
    var pendingRevertAudit by remember { mutableStateOf<RegistroAuditoria?>(null) }
    var pendingRevokeConta by remember { mutableStateOf<ContaConectada?>(null) }

    LaunchedEffect(actionError) {
        val msg = actionError
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionError()
        }
    }

    val navBarBottom = if (excludeBottomWindowInsetsForFloatingBar) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }
    val listBottomPadding = bottomOverlayPadding + navBarBottom + 24.dp

    val excluidosFiltrados = remember(itensExcluidos, filtroEntidade, searchQuery) {
        val q = searchQuery.trim().lowercase()
        itensExcluidos.filter { item ->
            val matchEnt = filtroEntidade == null || item.entidade == filtroEntidade
            val matchSearch = q.isEmpty() ||
                item.titulo.lowercase().contains(q) ||
                item.subtitulo.lowercase().contains(q) ||
                item.autorExclusaoDisplay.lowercase().contains(q) ||
                item.entidade.label.lowercase().contains(q)
            matchEnt && matchSearch
        }
    }

    val historicoFiltrado = remember(historico, filtroAcao, searchQuery) {
        val q = searchQuery.trim().lowercase()
        historico.filter { entry ->
            val matchAcao = filtroAcao == null || entry.acaoEnum == filtroAcao
            val matchSearch = q.isEmpty() ||
                entry.titulo.lowercase().contains(q) ||
                entry.resumo.lowercase().contains(q) ||
                entry.autorDisplay.lowercase().contains(q) ||
                entry.entidadeEnum.label.lowercase().contains(q)
            matchAcao && matchSearch
        }
    }

    val servidorFiltrado = remember(auditoriaServidor, searchQuery) {
        val q = searchQuery.trim().lowercase()
        auditoriaServidor.filter { entry ->
            q.isEmpty() ||
                entry.titulo.lowercase().contains(q) ||
                entry.resumo.lowercase().contains(q) ||
                entry.evento.lowercase().contains(q) ||
                entry.entidade.lowercase().contains(q) ||
                entry.autorDisplay.lowercase().contains(q)
        }
    }

    val contasFiltradas = remember(contasGerenciamento, searchQuery) {
        val q = searchQuery.trim().lowercase()
        contasGerenciamento.filter { conta ->
            q.isEmpty() ||
                conta.nome.lowercase().contains(q) ||
                conta.email.lowercase().contains(q) ||
                conta.resolvedStatusAcesso.label.lowercase().contains(q)
        }
    }
    val contasPendentes = remember(contasFiltradas) {
        contasFiltradas.filter { it.resolvedStatusAcesso == StatusAcessoConta.PENDENTE }
    }
    val contasAutorizadas = remember(contasFiltradas) {
        contasFiltradas.filter { it.resolvedStatusAcesso == StatusAcessoConta.AUTORIZADO }
    }
    val contasRestritas = remember(contasFiltradas) {
        contasFiltradas.filter {
            it.resolvedStatusAcesso == StatusAcessoConta.RECUSADO ||
                it.resolvedStatusAcesso == StatusAcessoConta.REVOGADO
        }
    }
    val totalPendentesGeral = remember(contasGerenciamento) {
        contasGerenciamento.count { it.resolvedStatusAcesso == StatusAcessoConta.PENDENTE }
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
                modifier = Modifier.padding(bottom = listBottomPadding),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = "Painel DEV",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "PAINEL DEV",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Lixeira segura e histórico de alterações",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        modifier = Modifier.testTag("dev_recovery_screen"),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = listBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    OfflineSyncBanner(
                        isOnline = isOnline,
                        pendingSyncCount = pendingSyncCount,
                        isSyncing = isSyncing,
                        onRetrySyncClick = { viewModel.forcarSincronizacao() },
                    )
                }

                if (totalPendentesGeral > 0 && selectedMode != 3) {
                    item {
                        DevPendingRequestsBanner(
                            pendingCount = totalPendentesGeral,
                            onOpenAcessos = { selectedMode = 3 },
                        )
                    }
                }

                // Summary cards
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DevSummaryCard(
                            label = "Ocultos (Lixeira)",
                            count = itensExcluidos.size,
                            icon = Icons.Outlined.RestoreFromTrash,
                            isHighlighted = selectedMode == 0,
                            onClick = { selectedMode = 0 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dev_summary_excluidos"),
                        )
                        DevSummaryCard(
                            label = "Pendentes",
                            count = totalPendentesGeral,
                            icon = DevManageAccountsIcon,
                            isHighlighted = selectedMode == 3,
                            onClick = { selectedMode = 3 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dev_summary_acessos"),
                        )
                    }
                }

                // Scrollable mode tabs
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedMode == 0,
                            onClick = { selectedMode = 0 },
                            label = { Text("Lixeira (${itensExcluidos.size})", maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dev_tab_excluidos"),
                        )
                        FilterChip(
                            selected = selectedMode == 3,
                            onClick = { selectedMode = 3 },
                            label = {
                                Text(
                                    if (totalPendentesGeral > 0) {
                                        "Acessos ($totalPendentesGeral!)"
                                    } else {
                                        "Acessos (${contasGerenciamento.size})"
                                    },
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dev_tab_acessos"),
                        )
                        FilterChip(
                            selected = selectedMode == 1,
                            onClick = { selectedMode = 1 },
                            label = { Text("App (${historico.size})", maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dev_tab_alteracoes"),
                        )
                        FilterChip(
                            selected = selectedMode == 2,
                            onClick = { selectedMode = 2 },
                            label = { Text("Servidor (${auditoriaServidor.size})", maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dev_tab_servidor"),
                        )
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                when (selectedMode) {
                                    0 -> "Buscar item, rua, SKU ou responsável..."
                                    1 -> "Buscar alteração, autor ou resumo..."
                                    2 -> "Buscar evento do servidor, SKU ou autor..."
                                    else -> "Buscar conta por nome, e-mail ou status..."
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Limpar busca",
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_search_input"),
                    )
                }

                // Filter chips row
                if (selectedMode == 0 || selectedMode == 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (selectedMode == 0) {
                                FilterChip(
                                    selected = filtroEntidade == null,
                                    onClick = { filtroEntidade = null },
                                    label = { Text("Todos") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                EntidadeAuditoria.entries
                                    .filter { it != EntidadeAuditoria.VAGA_WMS && it != EntidadeAuditoria.CONTA }
                                    .forEach { ent ->
                                        FilterChip(
                                            selected = filtroEntidade == ent,
                                            onClick = {
                                                filtroEntidade = if (filtroEntidade == ent) null else ent
                                            },
                                            label = { Text(ent.label) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                            } else {
                                FilterChip(
                                    selected = filtroAcao == null,
                                    onClick = { filtroAcao = null },
                                    label = { Text("Todas") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                AcaoAuditoria.entries.forEach { acao ->
                                    FilterChip(
                                        selected = filtroAcao == acao,
                                        onClick = {
                                            filtroAcao = if (filtroAcao == acao) null else acao
                                        },
                                        label = { Text(acao.label) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                when (selectedMode) {
                    0 -> {
                        if (excluidosFiltrados.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = Icons.Outlined.RestoreFromTrash,
                                    title = if (itensExcluidos.isEmpty()) "Nenhum item excluído" else "Nenhum resultado encontrado",
                                    subtitle = if (itensExcluidos.isEmpty()) {
                                        "Quando alguém apagar um registro, rua, palete, produto, categoria ou setor, ele ficará guardado aqui com segurança."
                                    } else {
                                        "Tente limpar a busca ou escolher outro filtro."
                                    },
                                )
                            }
                        } else {
                            items(
                                items = excluidosFiltrados,
                                key = { it.idUnico },
                            ) { item ->
                                ItemExcluidoCard(
                                    item = item,
                                    onRestaurarClick = { pendingRestoreItem = item },
                                )
                            }
                        }
                    }
                    1 -> {
                        if (historicoFiltrado.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = Icons.Outlined.History,
                                    title = if (historico.isEmpty()) "Sem alterações registradas" else "Nenhum resultado encontrado",
                                    subtitle = if (historico.isEmpty()) {
                                        "Toda edição, exclusão segura e restauração realizada no aplicativo aparecerá aqui."
                                    } else {
                                        "Tente limpar a busca ou escolher outro tipo de ação."
                                    },
                                )
                            }
                        } else {
                            items(
                                items = historicoFiltrado,
                                key = { it.id.ifBlank { "${it.docPath}_${it.criadoEm?.seconds}" } },
                            ) { entry ->
                                AuditoriaCard(
                                    entry = entry,
                                    onReverterClick = { pendingRevertAudit = entry },
                                )
                            }
                        }
                    }
                    2 -> {
                        if (servidorFiltrado.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = Icons.Outlined.VerifiedUser,
                                    title = if (auditoriaServidor.isEmpty()) "Sem logs do servidor ainda" else "Nenhum resultado encontrado",
                                    subtitle = if (auditoriaServidor.isEmpty()) {
                                        "Esta trilha é gravada exclusivamente pelo servidor (Cloud Functions) e bloqueada contra alteração pelo app. Publique a pasta functions/ no Firebase para ativá-la."
                                    } else {
                                        "Tente limpar o campo de busca."
                                    },
                                )
                            }
                        } else {
                            items(
                                items = servidorFiltrado,
                                key = { it.id.ifBlank { "${it.docPath}_${it.criadoEm?.seconds}" } },
                            ) { entry ->
                                ServerAuditCard(entry = entry)
                            }
                        }
                    }
                    else -> {
                        if (contasFiltradas.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = DevManageAccountsIcon,
                                    title = if (contasGerenciamento.isEmpty()) "Nenhuma conta registrada" else "Nenhuma conta encontrada",
                                    subtitle = "Solicitações de novas contas Google e permissões das contas conectadas aparecem aqui.",
                                )
                            }
                        } else {
                            if (contasPendentes.isNotEmpty()) {
                                item {
                                    DevAccessSectionHeader(
                                        title = "Solicitações pendentes",
                                        count = contasPendentes.size,
                                    )
                                }
                                items(
                                    items = contasPendentes,
                                    key = { "pend_${it.resolvedUid}" },
                                ) { conta ->
                                    DevContaAcessoCard(
                                        conta = conta,
                                        isUpdating = updatingCargoUserId == conta.resolvedUid,
                                        onAprovarClick = {
                                            viewModel.atualizarStatusAcessoConta(
                                                targetUserId = conta.resolvedUid,
                                                novoStatus = StatusAcessoConta.AUTORIZADO,
                                                fallbackNome = conta.nome,
                                                fallbackEmail = conta.email,
                                            ) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                        },
                                        onRecusarClick = {
                                            viewModel.atualizarStatusAcessoConta(
                                                targetUserId = conta.resolvedUid,
                                                novoStatus = StatusAcessoConta.RECUSADO,
                                                fallbackNome = conta.nome,
                                                fallbackEmail = conta.email,
                                            ) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                        },
                                        onRevogarClick = { pendingRevokeConta = conta },
                                        onRestaurarClick = {},
                                    )
                                }
                            }
                            if (contasAutorizadas.isNotEmpty()) {
                                item {
                                    DevAccessSectionHeader(
                                        title = "Contas autorizadas",
                                        count = contasAutorizadas.size,
                                    )
                                }
                                items(
                                    items = contasAutorizadas,
                                    key = { "aut_${it.resolvedUid}" },
                                ) { conta ->
                                    DevContaAcessoCard(
                                        conta = conta,
                                        isUpdating = updatingCargoUserId == conta.resolvedUid,
                                        onAprovarClick = {},
                                        onRecusarClick = {},
                                        onRevogarClick = { pendingRevokeConta = conta },
                                        onRestaurarClick = {},
                                    )
                                }
                            }
                            if (contasRestritas.isNotEmpty()) {
                                item {
                                    DevAccessSectionHeader(
                                        title = "Recusadas e restringidas",
                                        count = contasRestritas.size,
                                    )
                                }
                                items(
                                    items = contasRestritas,
                                    key = { "res_${it.resolvedUid}" },
                                ) { conta ->
                                    DevContaAcessoCard(
                                        conta = conta,
                                        isUpdating = updatingCargoUserId == conta.resolvedUid,
                                        onAprovarClick = {},
                                        onRecusarClick = {},
                                        onRevogarClick = {},
                                        onRestaurarClick = {
                                            viewModel.atualizarStatusAcessoConta(
                                                targetUserId = conta.resolvedUid,
                                                novoStatus = StatusAcessoConta.AUTORIZADO,
                                                fallbackNome = conta.nome,
                                                fallbackEmail = conta.email,
                                            ) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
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

    pendingRestoreItem?.let { item ->
        val podeReaplicarEstoque = item.entidade == EntidadeAuditoria.REGISTRO ||
            item.entidade == EntidadeAuditoria.MOVIMENTACAO
        var reaplicarEstoque by remember(item.idUnico) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { pendingRestoreItem = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Restore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text("Restaurar ${item.entidade.label}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = item.titulo,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "Este item voltará a ficar visível imediatamente para as contas autorizadas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (podeReaplicarEstoque) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { reaplicarEstoque = !reaplicarEstoque }
                                .testTag("restore_reapply_stock_toggle"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Checkbox(
                                    checked = reaplicarEstoque,
                                    onCheckedChange = { reaplicarEstoque = it },
                                    modifier = Modifier.testTag("restore_reapply_stock_checkbox"),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Reaplicar no estoque de caixas",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    )
                                    Text(
                                        text = "Refaz as baixas e retornos que foram estornados na exclusão.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = item
                        val shouldReapply = podeReaplicarEstoque && reaplicarEstoque
                        pendingRestoreItem = null
                        viewModel.restaurarItemExcluido(
                            item = target,
                            reaplicarEstoque = shouldReapply,
                        ) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    modifier = Modifier.testTag("confirm_restore_item_button"),
                ) {
                    Text("Restaurar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreItem = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    pendingRevertAudit?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRevertAudit = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text("Reverter alteração?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = entry.titulo,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "O item voltará para os valores anteriores a esta modificação:\n${entry.resumo}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = entry
                        pendingRevertAudit = null
                        viewModel.reverterAlteracaoAuditoria(target) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    modifier = Modifier.testTag("confirm_revert_audit_button"),
                ) {
                    Text("Reverter")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevertAudit = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
    pendingRevokeConta?.let { conta ->
        val nomeConta = conta.nome.trim().ifBlank { conta.email.trim() }.ifBlank { "esta conta" }
        AlertDialog(
            onDismissRequest = { pendingRevokeConta = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Revogar acesso?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = nomeConta,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "O acesso desta conta será restringido imediatamente e ela verá uma tela informando a restrição. Nenhum dado ou registro será apagado e você poderá restaurar o acesso aqui a qualquer momento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = conta
                        pendingRevokeConta = null
                        viewModel.atualizarStatusAcessoConta(
                            targetUserId = target.resolvedUid,
                            novoStatus = StatusAcessoConta.REVOGADO,
                            fallbackNome = target.nome,
                            fallbackEmail = target.email,
                        ) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    modifier = Modifier.testTag("confirm_revoke_account_button"),
                ) {
                    Text("Revogar acesso")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevokeConta = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun DevSummaryCard(
    label: String,
    count: Int,
    icon: ImageVector,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isHighlighted) 1.5.dp else 1.dp,
            color = if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = modifier.heightIn(min = 84.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isHighlighted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isHighlighted) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isHighlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@Composable
private fun ItemExcluidoCard(
    item: ItemExcluidoUi,
    onRestaurarClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dev_deleted_card_${item.docId}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    shape = CircleShape,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = entidadeIcon(item.entidade),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = item.entidade.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Text(
                    text = item.excluidoEm?.let(::formatTimestampShort).orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = item.titulo,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (item.subtitulo.isNotBlank()) {
                Text(
                    text = item.subtitulo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Ocultado por: ${item.autorExclusaoDisplay}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                FilledTonalButton(
                    onClick = onRestaurarClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dev_restore_btn_${item.docId}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Restaurar")
                }
            }
        }
    }
}

@Composable
private fun AuditoriaCard(
    entry: RegistroAuditoria,
    onReverterClick: () -> Unit,
) {
    val badgeBg = when (entry.acaoEnum) {
        AcaoAuditoria.EXCLUSAO, AcaoAuditoria.BLOQUEIO -> MaterialTheme.colorScheme.errorContainer
        AcaoAuditoria.EDICAO -> MaterialTheme.colorScheme.tertiaryContainer
        AcaoAuditoria.RESTAURACAO, AcaoAuditoria.CRIACAO -> MaterialTheme.colorScheme.primaryContainer
        AcaoAuditoria.DUPLICACAO, AcaoAuditoria.TRANSFERENCIA, AcaoAuditoria.MOVIMENTACAO ->
            MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeFg = when (entry.acaoEnum) {
        AcaoAuditoria.EXCLUSAO, AcaoAuditoria.BLOQUEIO -> MaterialTheme.colorScheme.onErrorContainer
        AcaoAuditoria.EDICAO -> MaterialTheme.colorScheme.onTertiaryContainer
        AcaoAuditoria.RESTAURACAO, AcaoAuditoria.CRIACAO -> MaterialTheme.colorScheme.onPrimaryContainer
        AcaoAuditoria.DUPLICACAO, AcaoAuditoria.TRANSFERENCIA, AcaoAuditoria.MOVIMENTACAO ->
            MaterialTheme.colorScheme.onSecondaryContainer
    }
    val actionIcon = when (entry.acaoEnum) {
        AcaoAuditoria.CRIACAO -> Icons.Outlined.AddCircleOutline
        AcaoAuditoria.EXCLUSAO -> Icons.Outlined.DeleteOutline
        AcaoAuditoria.EDICAO -> Icons.Outlined.Edit
        AcaoAuditoria.RESTAURACAO -> Icons.Outlined.Restore
        AcaoAuditoria.DUPLICACAO -> Icons.Outlined.ContentCopy
        AcaoAuditoria.TRANSFERENCIA, AcaoAuditoria.MOVIMENTACAO -> Icons.Outlined.SwapHoriz
        AcaoAuditoria.BLOQUEIO -> Icons.Outlined.Block
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dev_audit_card_${entry.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(color = badgeBg, shape = CircleShape) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = actionIcon,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = entry.acaoEnum.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = badgeFg,
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = entry.entidadeEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    text = entry.criadoEm?.let(::formatTimestampShort).orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = entry.titulo,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (entry.resumo.isNotBlank()) {
                Text(
                    text = entry.resumo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Por: ${entry.autorDisplay}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                if (entry.podeReverterEdicao) {
                    FilledTonalButton(
                        onClick = onReverterClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dev_revert_btn_${entry.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Reverter")
                    }
                }
            }
        }
    }
}

@Composable
private fun DevEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ServerAuditCard(entry: AuditoriaServidor) {
    val isWarningEvent = entry.evento == "EXCLUSAO_FISICA" || entry.evento == "EXCLUSAO_LOGICA"
    val badgeBg = if (isWarningEvent) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeFg = if (isWarningEvent) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(color = badgeBg, shape = CircleShape) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = "Log imutável do servidor",
                                tint = badgeFg,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = entry.evento.replace('_', ' '),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = badgeFg,
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = entry.entidade,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    text = entry.criadoEm?.let(::formatTimestampShort).orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = entry.titulo,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (entry.resumo.isNotBlank()) {
                Text(
                    text = entry.resumo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "Origem: ${entry.autorDisplay}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun entidadeIcon(entidade: EntidadeAuditoria): ImageVector = when (entidade) {
    EntidadeAuditoria.REGISTRO -> Icons.Outlined.Description
    EntidadeAuditoria.MOVIMENTACAO -> Icons.Outlined.SwapHoriz
    EntidadeAuditoria.RUA -> Icons.Outlined.Workspaces
    EntidadeAuditoria.CAIXA -> Icons.Outlined.Inventory2
    EntidadeAuditoria.PORTA_PALETE -> Icons.Outlined.Warehouse
    EntidadeAuditoria.VAGA_WMS -> Icons.Outlined.Warehouse
    EntidadeAuditoria.PRODUTO -> Icons.Outlined.Inventory2
    EntidadeAuditoria.CATEGORIA -> Icons.Outlined.Category
    EntidadeAuditoria.SETOR -> Icons.Outlined.Workspaces
    EntidadeAuditoria.CONTA -> Icons.Outlined.ManageAccounts
}
