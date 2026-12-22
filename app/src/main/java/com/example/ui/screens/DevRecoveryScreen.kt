package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AcaoAuditoria
import com.example.data.model.ContaConectada
import com.example.data.model.EntidadeAuditoria
import com.example.data.model.ItemExcluidoUi
import com.example.data.model.RegistroAuditoria
import com.example.data.model.StatusAcessoConta
import com.example.ui.components.OfflineSyncBanner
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

    var selectedTab by rememberSaveable { mutableStateOf(DevTab.LIXEIRA) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filtroEntidade by remember { mutableStateOf<EntidadeAuditoria?>(null) }
    var filtroAcao by remember { mutableStateOf<AcaoAuditoria?>(null) }
    var filtroAcesso by rememberSaveable { mutableStateOf(DevAccessFilter.TODAS) }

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

    val contasFiltradas = remember(contasGerenciamento, filtroAcesso, searchQuery) {
        val q = searchQuery.trim().lowercase()
        contasGerenciamento.filter { conta ->
            val status = conta.resolvedStatusAcesso
            val matchStatus = when (filtroAcesso) {
                DevAccessFilter.TODAS -> true
                DevAccessFilter.PENDENTES -> status == StatusAcessoConta.PENDENTE
                DevAccessFilter.AUTORIZADAS -> status == StatusAcessoConta.AUTORIZADO
                DevAccessFilter.RESTRITAS -> status == StatusAcessoConta.RECUSADO || status == StatusAcessoConta.REVOGADO
            }
            val matchSearch = q.isEmpty() ||
                conta.nome.lowercase().contains(q) ||
                conta.email.lowercase().contains(q) ||
                status.label.lowercase().contains(q)
            matchStatus && matchSearch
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

    val hasActiveFilters = when (selectedTab) {
        DevTab.LIXEIRA -> searchQuery.isNotBlank() || filtroEntidade != null
        DevTab.APP -> searchQuery.isNotBlank() || filtroAcao != null
        DevTab.SERVIDOR -> searchQuery.isNotBlank()
        DevTab.ACESSOS -> searchQuery.isNotBlank() || filtroAcesso != DevAccessFilter.TODAS
    }
    val clearCurrentFilters: () -> Unit = {
        searchQuery = ""
        when (selectedTab) {
            DevTab.LIXEIRA -> filtroEntidade = null
            DevTab.APP -> filtroAcao = null
            DevTab.ACESSOS -> filtroAcesso = DevAccessFilter.TODAS
            DevTab.SERVIDOR -> Unit
        }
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = "Painel Dev",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Painel Dev",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Recuperação, auditoria e acessos",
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
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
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

                // Compact 4-pillar overview strip
                item {
                    DevOverviewStrip(
                        excluidosCount = itensExcluidos.size,
                        pendentesCount = totalPendentesGeral,
                        appLogsCount = historico.size,
                        serverLogsCount = auditoriaServidor.size,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                    )
                }

                // Slim pending-requests callout when viewing another section
                if (totalPendentesGeral > 0 && selectedTab != DevTab.ACESSOS) {
                    item(key = "dev_pending_banner") {
                        DevPendingRequestsBanner(
                            pendingCount = totalPendentesGeral,
                            onOpenAcessos = {
                                selectedTab = DevTab.ACESSOS
                                filtroAcesso = DevAccessFilter.PENDENTES
                            },
                        )
                    }
                }

                // Unified 4-tab segmented switcher (all visible at once)
                item {
                    DevSegmentedTabs(
                        selectedTab = selectedTab,
                        pendentesCount = totalPendentesGeral,
                        onSelectTab = { selectedTab = it },
                    )
                }

                // Contextual search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                when (selectedTab) {
                                    DevTab.LIXEIRA -> "Buscar item, rua, SKU ou responsável..."
                                    DevTab.APP -> "Buscar alteração, autor ou resumo..."
                                    DevTab.SERVIDOR -> "Buscar evento do servidor, SKU ou autor..."
                                    DevTab.ACESSOS -> "Buscar conta por nome, e-mail ou status..."
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_search_input"),
                    )
                }

                // Contextual filter chips per section
                when (selectedTab) {
                    DevTab.LIXEIRA -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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
                            }
                        }
                    }
                    DevTab.APP -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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
                    DevTab.ACESSOS -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DevAccessFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = filtroAcesso == filter,
                                        onClick = { filtroAcesso = filter },
                                        label = { Text(filter.label) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                    }
                    DevTab.SERVIDOR -> {
                        if (auditoriaServidor.isNotEmpty()) {
                            item {
                                DevServerInfoNote()
                            }
                        }
                    }
                }

                // Active section content
                when (selectedTab) {
                    DevTab.LIXEIRA -> {
                        item {
                            DevSectionHeader(
                                title = "Itens na lixeira",
                                count = excluidosFiltrados.size,
                                subtitle = "Ocultados de forma segura e prontos para restauração",
                                hasActiveFilters = hasActiveFilters,
                                onClearFilters = clearCurrentFilters,
                            )
                        }
                        if (excluidosFiltrados.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = Icons.Outlined.RestoreFromTrash,
                                    title = if (itensExcluidos.isEmpty()) "Nenhum item excluído" else "Nenhum resultado encontrado",
                                    subtitle = if (itensExcluidos.isEmpty()) {
                                        "Quando alguém apagar um registro, rua, palete, produto, categoria ou setor, ele ficará guardado aqui com segurança."
                                    } else {
                                        "Nenhum item corresponde à busca ou ao filtro selecionado."
                                    },
                                    actionLabel = if (hasActiveFilters) "Limpar filtros" else null,
                                    onActionClick = if (hasActiveFilters) clearCurrentFilters else null,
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

                    DevTab.APP -> {
                        item {
                            DevSectionHeader(
                                title = "Histórico do aplicativo",
                                count = historicoFiltrado.size,
                                subtitle = "Edições, exclusões seguras e restaurações feitas no app",
                                hasActiveFilters = hasActiveFilters,
                                onClearFilters = clearCurrentFilters,
                            )
                        }
                        if (historicoFiltrado.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = Icons.Outlined.History,
                                    title = if (historico.isEmpty()) "Sem alterações registradas" else "Nenhum resultado encontrado",
                                    subtitle = if (historico.isEmpty()) {
                                        "Toda edição, exclusão segura e restauração realizada no aplicativo aparecerá aqui."
                                    } else {
                                        "Nenhuma alteração corresponde à busca ou ao filtro selecionado."
                                    },
                                    actionLabel = if (hasActiveFilters) "Limpar filtros" else null,
                                    onActionClick = if (hasActiveFilters) clearCurrentFilters else null,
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

                    DevTab.SERVIDOR -> {
                        item {
                            DevSectionHeader(
                                title = "Auditoria do servidor",
                                count = servidorFiltrado.size,
                                subtitle = "Trilha imutável gravada automaticamente pelo Firebase",
                                hasActiveFilters = hasActiveFilters,
                                onClearFilters = clearCurrentFilters,
                            )
                        }
                        if (servidorFiltrado.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = Icons.Outlined.VerifiedUser,
                                    title = if (auditoriaServidor.isEmpty()) "Sem logs do servidor ainda" else "Nenhum resultado encontrado",
                                    subtitle = if (auditoriaServidor.isEmpty()) {
                                        "Esta trilha é gravada exclusivamente pelo servidor (Cloud Functions) e bloqueada contra alteração pelo app. Publique a pasta functions/ no Firebase para ativá-la."
                                    } else {
                                        "Nenhum evento corresponde ao termo buscado."
                                    },
                                    actionLabel = if (hasActiveFilters) "Limpar busca" else null,
                                    onActionClick = if (hasActiveFilters) clearCurrentFilters else null,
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

                    DevTab.ACESSOS -> {
                        item {
                            DevSectionHeader(
                                title = "Contas e permissões",
                                count = contasFiltradas.size,
                                subtitle = "Aprove solicitações e gerencie quem pode acessar o app",
                                hasActiveFilters = hasActiveFilters,
                                onClearFilters = clearCurrentFilters,
                            )
                        }
                        if (contasFiltradas.isEmpty()) {
                            item {
                                DevEmptyState(
                                    icon = DevManageAccountsIcon,
                                    title = if (contasGerenciamento.isEmpty()) "Nenhuma conta registrada" else "Nenhuma conta encontrada",
                                    subtitle = "Solicitações de novas contas Google e permissões das contas conectadas aparecem aqui.",
                                    actionLabel = if (hasActiveFilters) "Limpar filtros" else null,
                                    onActionClick = if (hasActiveFilters) clearCurrentFilters else null,
                                )
                            }
                        } else {
                            if (contasPendentes.isNotEmpty()) {
                                item {
                                    DevAccessSectionHeader(
                                        title = "Solicitações pendentes",
                                        count = contasPendentes.size,
                                        accentColor = MaterialTheme.colorScheme.primary,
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
                                        accentColor = MaterialTheme.colorScheme.tertiary,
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
                                        accentColor = MaterialTheme.colorScheme.error,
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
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
