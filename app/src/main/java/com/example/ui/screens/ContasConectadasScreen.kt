package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CargoPermissao
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.correspondeBuscaTexto
import com.example.data.model.normalizarTextoBusca
import com.example.ui.components.ContaSelectorItemCard
import com.example.ui.components.GerenciarCargoBottomSheet
import com.example.ui.components.RoleTierLegendBanner
import com.example.ui.components.TodasContasOptionCard
import com.example.ui.viewmodel.TurnoLogViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

@Composable
fun ContasConectadasScreen(
    viewModel: TurnoLogViewModel,
    onNavigateBack: () -> Unit,
) {
    val contas by viewModel.contasConectadas.collectAsStateWithLifecycle()
    val selectedContaUserId by viewModel.selectedContaUserId.collectAsStateWithLifecycle()
    val registrosState by viewModel.registrosResumoState.collectAsStateWithLifecycle()
    val currentCargo by viewModel.currentCargo.collectAsStateWithLifecycle()
    val canManageOtherAccounts by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()
    val updatingCargoUserId by viewModel.updatingCargoUserId.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val totalRegistros = (registrosState as? UiState.Success)?.data?.size ?: 0
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(canManageOtherAccounts) {
        if (!canManageOtherAccounts) {
            onNavigateBack()
        }
    }

    LaunchedEffect(actionError) {
        val err = actionError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearActionError()
        }
    }

    ContasConectadasContent(
        contas = contas,
        selectedContaUserId = selectedContaUserId,
        totalRegistros = totalRegistros,
        canEditRoles = currentCargo.canEditRoleTags,
        updatingCargoUserId = updatingCargoUserId,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onSelecionarConta = { uid ->
            viewModel.selecionarContaFiltro(uid)
            onNavigateBack()
        },
        onAlterarCargo = { conta, novoCargo ->
            viewModel.atualizarCargoConta(
                targetUserId = conta.userId,
                novoCargo = novoCargo,
                fallbackNome = conta.nome,
                fallbackEmail = conta.email,
                onSuccess = {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "Permissão de ${conta.tituloDisplay} alterada para ${novoCargo.label}."
                        )
                    }
                },
            )
        },
        onVoltarParaMeusRegistros = {
            viewModel.voltarParaMeusRegistros()
            onNavigateBack()
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContasConectadasContent(
    contas: List<ContaConectadaResumo>,
    selectedContaUserId: String?,
    totalRegistros: Int,
    canEditRoles: Boolean = false,
    updatingCargoUserId: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateBack: () -> Unit,
    onSelecionarConta: (String?) -> Unit,
    onAlterarCargo: (ContaConectadaResumo, CargoPermissao) -> Unit = { _, _ -> },
    onVoltarParaMeusRegistros: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var contaParaEditarCargo by remember { mutableStateOf<ContaConectadaResumo?>(null) }

    val contasFiltradas = remember(contas, query) {
        val q = normalizarTextoBusca(query)
        if (q.isEmpty()) {
            contas
        } else {
            contas.filter {
                correspondeBuscaTexto(it.tituloDisplay, q) ||
                    correspondeBuscaTexto(it.email, q) ||
                    correspondeBuscaTexto(it.userId, q) ||
                    (it.isCurrentUser && correspondeBuscaTexto("Meus registros", q))
            }
        }
    }

    val minhaConta = remember(contasFiltradas) {
        contasFiltradas.firstOrNull { it.isCurrentUser }
    }
    val outrasContas = remember(contasFiltradas) {
        contasFiltradas.filter { !it.isCurrentUser }
    }
    val totalAdmins = remember(contas) {
        contas.count { !it.isCurrentUser && it.cargo == CargoPermissao.ADMIN }
    }
    val totalUsuarios = remember(contas) {
        contas.count { !it.isCurrentUser && it.cargo == CargoPermissao.USUARIO }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Contas Conectadas",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (canEditRoles) {
                                "Visualize registros ou gerencie tags de permissão"
                            } else {
                                "Escolha qual conta visualizar"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("voltar_contas_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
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
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp)
                    .testTag("contas_conectadas_screen"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (contas.size > 3) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Buscar por nome ou e-mail") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Limpar")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("buscar_conta_input"),
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("contas_conectadas_screen_list"),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (canEditRoles && contas.any { !it.isCurrentUser && !it.isDev }) {
                        item(key = "role_legend_banner") {
                            RoleTierLegendBanner(
                                totalAdmins = totalAdmins,
                                totalUsuarios = totalUsuarios,
                            )
                        }
                    }

                    if (minhaConta != null) {
                        item(key = "section_minha_conta") {
                            Text(
                                text = "TELA INICIAL (PADRÃO)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        item(key = "conta_${minhaConta.userId}") {
                            ContaSelectorItemCard(
                                conta = minhaConta,
                                isSelected = selectedContaUserId == minhaConta.userId,
                                canEditRole = false,
                                onClick = { onSelecionarConta(minhaConta.userId) },
                            )
                        }
                    }

                    if (outrasContas.isNotEmpty()) {
                        item(key = "section_outras_contas") {
                            Text(
                                text = "OUTRAS CONTAS (${outrasContas.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        items(
                            items = outrasContas,
                            key = { it.userId },
                        ) { conta ->
                            ContaSelectorItemCard(
                                conta = conta,
                                isSelected = selectedContaUserId == conta.userId,
                                canEditRole = canEditRoles,
                                isUpdatingCargo = updatingCargoUserId == conta.userId,
                                onAbrirEditorCargo = { contaParaEditarCargo = conta },
                                onClick = { onSelecionarConta(conta.userId) },
                            )
                        }
                    }

                    if (contas.isNotEmpty()) {
                        item(key = "divider_todas_contas") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                        item(key = "todas_contas_card") {
                            TodasContasOptionCard(
                                contasCount = contas.size,
                                totalRegistros = totalRegistros,
                                isSelected = selectedContaUserId == null,
                                onClick = { onSelecionarConta(null) },
                            )
                        }
                    }

                    if (contas.isEmpty()) {
                        item(key = "empty_contas_conectadas") {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Nenhuma outra conta conectada ainda.",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Quando outros usuários acessarem o aplicativo com suas contas, elas aparecerão aqui para você escolher.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    OutlinedButton(
                                        onClick = onVoltarParaMeusRegistros,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Voltar para meus registros")
                                    }
                                }
                            }
                        }
                    } else if (contasFiltradas.isEmpty()) {
                        item(key = "empty_busca_contas") {
                            Text(
                                text = "Nenhuma conta corresponde à busca \"$query\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    val editingAccount = contaParaEditarCargo
    if (editingAccount != null && canEditRoles) {
        GerenciarCargoBottomSheet(
            conta = editingAccount,
            isUpdating = updatingCargoUserId == editingAccount.userId,
            onDismiss = { contaParaEditarCargo = null },
            onConfirmarCargo = { novoCargo ->
                onAlterarCargo(editingAccount, novoCargo)
                contaParaEditarCargo = null
            },
        )
    }
}
