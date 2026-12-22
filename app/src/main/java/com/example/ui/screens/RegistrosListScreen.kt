package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Domain
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AnoGrupo
import com.example.data.model.CategoriaItem
import com.example.data.model.MesGrupo
import com.example.data.model.MesNoAnoGrupo
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.SemanaGrupo
import com.example.data.model.SetorCadastrado
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.agruparPorAno
import com.example.data.model.agruparPorDia
import com.example.data.model.agruparPorMes
import com.example.data.model.agruparPorSemana
import com.example.data.model.filtrarRegistrosComResumo
import com.example.data.model.formatarNomesCategoriasPermitidas
import com.example.data.model.formatarTituloPeriodo
import com.example.data.model.resolverCategoriasPermitidasDoSetor
import com.example.data.export.ConsolidatedExportScope
import com.example.data.export.ReportExporter
import com.example.ui.components.ApkInstallLaunchResult
import com.example.ui.components.AssinaturaIncompativelDialog
import com.example.ui.components.AtualizacoesGitHubBottomSheet
import com.example.ui.components.ContaFiltroSelectorCard
import com.example.ui.components.EditarRegistroBottomSheet
import com.example.ui.components.ExcluirRegistroConfirmDialog
import com.example.ui.components.ExportarConsolidadoDialog
import com.example.ui.components.ExportarRelatorioDialog
import com.example.ui.components.FiltrosRegistrosBottomSheet
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.PeriodoSelectorBar
import com.example.ui.components.PermissaoInstalarApkDialog
import com.example.ui.components.RegistroResumoCard
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.components.abrirPermissaoFontesDesconhecidasIntent
import com.example.ui.components.formatIsoDateToBr
import com.example.ui.components.instalarApkLocal
import com.example.ui.components.isoDateToUtcMillis
import com.example.ui.components.todayIsoDate
import com.example.ui.components.utcMillisToIsoDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.TurnoLogViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrosListScreen(
    viewModel: TurnoLogViewModel,
    userEmail: String?,
    onNovoRegistroClick: () -> Unit,
    onAbrirRegistroClick: (ownerUserId: String, registroId: String) -> Unit,
    onAbrirProdutosClick: () -> Unit,
    onAbrirContasClick: () -> Unit = {},
    onSignOutClick: () -> Unit,
    bottomOverlayPadding: Dp = 0.dp,
    excludeBottomWindowInsetsForFloatingBar: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val registrosState by viewModel.registrosResumoState.collectAsStateWithLifecycle()
    val periodoSelecionado by viewModel.periodoSelecionado.collectAsStateWithLifecycle()
    val anchorDateIso by viewModel.anchorDateIso.collectAsStateWithLifecycle()
    val apenasPeriodoFocado by viewModel.apenasPeriodoFocado.collectAsStateWithLifecycle()
    val filtroAtual by viewModel.filtroRegistros.collectAsStateWithLifecycle()
    val setoresDisponiveis by viewModel.todosSetoresDisponiveis.collectAsStateWithLifecycle()
    val setoresCustomizados by viewModel.setoresCustomizados.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val setoresLoadError by viewModel.setoresLoadError.collectAsStateWithLifecycle()
    val ultimoRegistroExcluido by viewModel.ultimoRegistroExcluido.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val contasConectadas by viewModel.contasConectadas.collectAsStateWithLifecycle()
    val selectedContaUserId by viewModel.selectedContaUserId.collectAsStateWithLifecycle()
    val canManageOtherAccounts by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showUpdatePromptDialog by viewModel.showUpdatePromptDialog.collectAsStateWithLifecycle()
    val pendingApkInstall by viewModel.pendingApkInstall.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showFiltrosSheet by remember { mutableStateOf(false) }
    var showAtualizacoesSheet by remember { mutableStateOf(false) }
    var showPeriodoDatePicker by remember { mutableStateOf(false) }
    var showSetoresSheet by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var pendingBackupJson by remember { mutableStateOf<String?>(null) }
    var pendingInstallAfterPermission by remember { mutableStateOf<File?>(null) }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var mismatchInstallInfo by remember { mutableStateOf<ApkInstallLaunchResult.CertificateMismatch?>(null) }
    var pendingExportApkFile by remember { mutableStateOf<File?>(null) }

    val tentarInstalarApk: (File) -> Unit = { apkFile ->
        when (val result = instalarApkLocal(context, apkFile)) {
            ApkInstallLaunchResult.Launched -> Unit
            ApkInstallLaunchResult.NeedsUnknownSourcesPermission -> {
                pendingInstallAfterPermission = apkFile
                showInstallPermissionDialog = true
            }
            is ApkInstallLaunchResult.CertificateMismatch -> {
                mismatchInstallInfo = result
            }
            is ApkInstallLaunchResult.Error -> {
                scope.launch {
                    snackbarHostState.showSnackbar(result.message)
                }
            }
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        val file = pendingInstallAfterPermission
        pendingInstallAfterPermission = null
        if (file != null &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls())
        ) {
            tentarInstalarApk(file)
        }
    }

    LaunchedEffect(pendingApkInstall) {
        val apkFile = pendingApkInstall
        if (apkFile != null) {
            viewModel.consumirInstalacaoApk()
            if (showUpdatePromptDialog) {
                viewModel.dispensarDialogAtualizacao()
            }
            tentarInstalarApk(apkFile)
        }
    }

    var registroParaEditar by remember { mutableStateOf<RegistroDiarioResumo?>(null) }
    var abrirDataNoEditor by remember { mutableStateOf(false) }
    var registroParaExcluir by remember { mutableStateOf<RegistroDiarioResumo?>(null) }
    var registroParaExportar by remember { mutableStateOf<RegistroDiarioResumo?>(null) }
    var showConsolidadoDialog by rememberSaveable { mutableStateOf(false) }
    var consolidadoScopeCode by rememberSaveable { mutableStateOf(ConsolidatedExportScope.DIA.code) }
    var consolidadoAnchorIso by rememberSaveable { mutableStateOf(todayIsoDate()) }

    val abrirExportarConsolidado: (ConsolidatedExportScope, String) -> Unit = { scopeEscolhido, dataAncora ->
        viewModel.clearExportState()
        consolidadoScopeCode = scopeEscolhido.code
        consolidadoAnchorIso = dataAncora
        showConsolidadoDialog = true
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = pendingBackupJson
        pendingBackupJson = null
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Backup exportado com sucesso.") }
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar("Erro ao gravar arquivo: ${err.localizedMessage}") }
            }
        }
    }

    val saveMismatchApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
    ) { uri ->
        val sourceApk = pendingExportApkFile
        pendingExportApkFile = null
        if (uri != null && sourceApk != null) {
            scope.launch {
                val copyResult = withContext(Dispatchers.IO) {
                    runCatching {
                        if (!sourceApk.exists() || sourceApk.length() <= 0L) {
                            error("Arquivo APK temporário não encontrado.")
                        }
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("Não foi possível gravar no destino selecionado.")
                        output.use { outStream ->
                            sourceApk.inputStream().use { inStream ->
                                inStream.copyTo(outStream)
                            }
                        }
                    }
                }
                copyResult.onSuccess {
                    mismatchInstallInfo = null
                    snackbarHostState.showSnackbar(
                        message = "APK salvo! Agora desinstale a versão atual e abra o arquivo salvo para instalar.",
                        duration = SnackbarDuration.Long,
                    )
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(
                        "Erro ao salvar APK: ${err.localizedMessage ?: "falha de gravação."}"
                    )
                }
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (content.isNullOrBlank()) {
                scope.launch { snackbarHostState.showSnackbar("Arquivo de backup vazio ou inválido.") }
            } else {
                viewModel.restaurarBackup(content) { result ->
                    result.onSuccess { summary ->
                        scope.launch {
                            val caixasInfo = if (summary.ruasRestauradas > 0 || summary.caixasRestauradas > 0) {
                                ", ${summary.ruasRestauradas} ruas e ${summary.caixasRestauradas} caixas"
                            } else {
                                ""
                            }
                            snackbarHostState.showSnackbar(
                                "Restaurado: ${summary.registrosRestaurados} registros, ${summary.movimentacoesRestauradas} lançamentos, ${summary.produtosRestaurados} produtos$caixasInfo."
                            )
                        }
                    }.onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar("Erro na restauração: ${err.localizedMessage}")
                        }
                    }
                }
            }
        }
    }

    if (registroParaExcluir != null) {
        val target = registroParaExcluir!!
        ExcluirRegistroConfirmDialog(
            resumo = target,
            isSubmitting = isSubmitting,
            showCreator = canManageOtherAccounts,
            onDismiss = { registroParaExcluir = null },
            onConfirmDelete = {
                viewModel.excluirRegistroDiarioCompleto(
                    registroId = target.registro.id,
                    ownerUserId = target.registro.userId.ifBlank { viewModel.currentUserId },
                ) {
                    registroParaExcluir = null
                    scope.launch {
                        val res = snackbarHostState.showSnackbar(
                            message = "Registro excluído.",
                            actionLabel = "DESFAZER",
                            duration = SnackbarDuration.Long,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            viewModel.desfazerExclusaoRegistro {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Registro restaurado.")
                                }
                            }
                        }
                    }
                }
            },
        )
    }

    if (registroParaEditar != null) {
        val target = registroParaEditar!!
        EditarRegistroBottomSheet(
            resumo = target,
            setoresDisponiveis = setoresDisponiveis,
            isSubmitting = isSubmitting,
            serverError = actionError,
            onDismiss = {
                viewModel.clearActionError()
                abrirDataNoEditor = false
                registroParaEditar = null
            },
            onSubmit = { dataIso, turno, setor, salvarSeNovo ->
                val dataMudou = dataIso != target.registro.dataReferencia
                viewModel.atualizarRegistroDiario(
                    registroId = target.registro.id,
                    dataReferencia = dataIso,
                    turno = turno,
                    setor = setor,
                    salvarSetorSeNovo = salvarSeNovo,
                    ownerUserId = target.registro.userId.ifBlank { viewModel.currentUserId },
                    onSuccess = {
                        abrirDataNoEditor = false
                        registroParaEditar = null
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
            setoresCadastrados = setoresCustomizados,
            categoriasDisponiveis = categoriasDisponiveis,
            canManageSetores = canManageOtherAccounts,
            abrirDataAoAbrir = abrirDataNoEditor,
        )
    }

    if (registroParaExportar != null) {
        val target = registroParaExportar!!
        ExportarRelatorioDialog(
            resumo = target,
            exportState = exportState,
            onSelectFormat = { format ->
                viewModel.exportarRelatorioRegistroDiario(
                    context = context,
                    registro = target.registro,
                    format = format,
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
                registroParaExportar = null
            },
        )
    }

    if (showConsolidadoDialog) {
        val allRegistrosSnapshot = (registrosState as? UiState.Success)?.data.orEmpty()
        val initialScope = ConsolidatedExportScope.entries
            .firstOrNull { it.code == consolidadoScopeCode }
            ?: ConsolidatedExportScope.DIA
        ExportarConsolidadoDialog(
            initialScope = initialScope,
            initialAnchorDateIso = consolidadoAnchorIso,
            allRegistros = allRegistrosSnapshot,
            currentUserId = viewModel.currentUserId,
            canManageOtherAccounts = canManageOtherAccounts,
            selectedContaUserId = selectedContaUserId,
            contasConectadas = contasConectadas,
            exportState = exportState,
            onExportClick = { scopeEscolhido, dataAncora, registrosAlvo, contaEscopoLabel ->
                viewModel.exportarRelatorioConsolidadoExcel(
                    context = context,
                    scope = scopeEscolhido,
                    anchorDateIso = dataAncora,
                    registrosAlvo = registrosAlvo,
                    contaEscopoLabel = contaEscopoLabel,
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
                showConsolidadoDialog = false
            },
        )
    }

    if (showFiltrosSheet) {
        FiltrosRegistrosBottomSheet(
            filtroAtual = filtroAtual,
            setoresDisponiveis = setoresDisponiveis,
            onDismiss = { showFiltrosSheet = false },
            onAtualizarFiltro = { novo -> viewModel.atualizarFiltro { novo } },
            onLimparFiltros = { viewModel.limparFiltros() },
        )
    }

    val promptRelease = updateState.latestRelease
    if (showUpdatePromptDialog && promptRelease != null && promptRelease.isUpdateAvailable) {
        UpdateAvailableDialog(
            currentVersion = updateState.currentVersion,
            release = promptRelease,
            downloadState = updateState.downloadState,
            onBaixarAtualizacaoClick = { viewModel.baixarEInstalarAtualizacao() },
            onCancelarDownloadClick = { viewModel.cancelarDownloadAtualizacao() },
            onDismiss = { viewModel.dispensarDialogAtualizacao() },
        )
    }

    if (showInstallPermissionDialog) {
        PermissaoInstalarApkDialog(
            onPermitirClick = {
                showInstallPermissionDialog = false
                installPermissionLauncher.launch(abrirPermissaoFontesDesconhecidasIntent(context))
            },
            onDismiss = {
                showInstallPermissionDialog = false
                pendingInstallAfterPermission = null
            },
        )
    }

    mismatchInstallInfo?.let { mismatch ->
        AssinaturaIncompativelDialog(
            apkFileName = mismatch.apkFile.name,
            installedSha256 = mismatch.installedSha256,
            archiveSha256 = mismatch.archiveSha256,
            onSalvarApkClick = {
                pendingExportApkFile = mismatch.apkFile
                saveMismatchApkLauncher.launch(mismatch.apkFile.name.ifBlank { "CrusoeFoods-atualizacao.apk" })
            },
            onDismiss = { mismatchInstallInfo = null },
        )
    }

    if (showAtualizacoesSheet) {
        AtualizacoesGitHubBottomSheet(
            updateState = updateState,
            isAdmin = viewModel.isDev,
            onDismiss = { showAtualizacoesSheet = false },
            onVerificarAgora = { viewModel.verificarAtualizacoes(silent = false) },
            onBaixarAtualizacao = { viewModel.baixarEInstalarAtualizacao() },
            onCancelarDownload = { viewModel.cancelarDownloadAtualizacao() },
            onSalvarRepositorioGithub = { repo -> viewModel.salvarRepositorioGithub(repo) },
        )
    }

    if (showPeriodoDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = isoDateToUtcMillis(anchorDateIso)
        )
        DatePickerDialog(
            onDismissRequest = { showPeriodoDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.selecionarDataAncora(utcMillisToIsoDate(millis))
                        }
                        showPeriodoDatePicker = false
                    }
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (apenasPeriodoFocado) {
                        TextButton(
                            onClick = {
                                viewModel.alternarVerTodosPeriodos(true)
                                showPeriodoDatePicker = false
                            }
                        ) {
                            Text("Limpar")
                        }
                    }
                    TextButton(onClick = { showPeriodoDatePicker = false }) {
                        Text("Cancelar")
                    }
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Encerrar sessão") },
            text = { Text("Deseja sair da conta ${userEmail ?: "Google"}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOutClick()
                    }
                ) {
                    Text("Sair")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (showSetoresSheet && canManageOtherAccounts) {
        GerenciarSetoresBottomSheet(
            setoresCustomizados = setoresCustomizados,
            actionError = actionError,
            onDismiss = {
                viewModel.clearActionError()
                showSetoresSheet = false
            },
            onAdicionarSetor = { nome, onDone ->
                viewModel.cadastrarSetor(nome, emptyList(), onDone)
            },
            onEditarSetor = { id, novoNome, onDone ->
                viewModel.atualizarSetor(id, novoNome, null, onDone)
            },
            onExcluirSetor = { id ->
                viewModel.excluirSetor(id)
            },
            loadError = setoresLoadError,
            onRetryLoad = {
                viewModel.recarregarSetores()
            },
            onClearActionError = {
                viewModel.clearActionError()
            },
            categoriasDisponiveis = categoriasDisponiveis,
            onAdicionarSetorComCategorias = { nome, cats, onDone ->
                viewModel.cadastrarSetor(nome, cats, onDone)
            },
            onEditarSetorComCategorias = { id, novoNome, cats, onDone ->
                viewModel.atualizarSetor(id, novoNome, cats, onDone)
            },
        )
    }

    if (showBackupSheet) {
        BackupRestoreBottomSheet(
            onDismiss = { showBackupSheet = false },
            onExportar = {
                showBackupSheet = false
                viewModel.exportarBackup { result ->
                    result.onSuccess { json ->
                        pendingBackupJson = json
                        exportBackupLauncher.launch("almoxarifado_backup_${todayIsoDate()}.json")
                    }.onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar("Erro ao gerar backup: ${err.localizedMessage}")
                        }
                    }
                }
            },
            onRestaurar = {
                showBackupSheet = false
                restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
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
            SnackbarHost(hostState = snackbarHostState)
        },
        topBar = {
            val visualizandoOutraConta = canManageOtherAccounts && selectedContaUserId != viewModel.currentUserId
            TopAppBar(
                title = {
                    Text(
                        text = "REGISTROS",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (canManageOtherAccounts) {
                        IconButton(
                            onClick = onAbrirContasClick,
                            modifier = Modifier.testTag("menu_contas_icon_button"),
                        ) {
                            BadgedBox(
                                badge = {
                                    if (visualizandoOutraConta) {
                                        Badge()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ManageAccounts,
                                    contentDescription = "Escolher conta",
                                    tint = if (visualizandoOutraConta) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = onAbrirProdutosClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("menu_produtos_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Inventory2,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Produtos", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("menu_opcoes_button"),
                        ) {
                            BadgedBox(
                                badge = {
                                    if (updateState.hasUpdate) {
                                        Badge()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Mais opções",
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            if (ultimoRegistroExcluido != null) {
                                DropdownMenuItem(
                                    text = { Text("Desfazer última exclusão") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.desfazerExclusaoRegistro {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Registro restaurado.")
                                            }
                                        }
                                    },
                                )
                            }
                            if (canManageOtherAccounts) {
                                DropdownMenuItem(
                                    text = { Text("Contas conectadas") },
                                    leadingIcon = { Icon(Icons.Outlined.ManageAccounts, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onAbrirContasClick()
                                    },
                                    modifier = Modifier.testTag("menu_contas_conectadas"),
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (updateState.hasUpdate) {
                                            "Atualizações do app • Nova versão!"
                                        } else {
                                            "Atualizações do app"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.SystemUpdate,
                                        contentDescription = null,
                                        tint = if (updateState.hasUpdate) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showAtualizacoesSheet = true
                                },
                                modifier = Modifier.testTag("menu_atualizacoes_app"),
                            )
                            DropdownMenuItem(
                                text = { Text("Cadastro de Produtos") },
                                leadingIcon = { Icon(Icons.Outlined.Inventory2, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onAbrirProdutosClick()
                                },
                            )
                            if (canManageOtherAccounts) {
                                DropdownMenuItem(
                                    text = { Text("Gerenciar Setores") },
                                    leadingIcon = { Icon(Icons.Outlined.Domain, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.clearActionError()
                                        if (setoresLoadError != null) {
                                            viewModel.recarregarSetores()
                                        }
                                        showSetoresSheet = true
                                    },
                                    modifier = Modifier.testTag("menu_gerenciar_setores"),
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Exportar consolidado (.xlsx)") },
                                leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    abrirExportarConsolidado(
                                        ConsolidatedExportScope.fromPeriodo(periodoSelecionado),
                                        anchorDateIso,
                                    )
                                },
                                modifier = Modifier.testTag("menu_exportar_consolidado"),
                            )
                            DropdownMenuItem(
                                text = { Text("Backup e Restauração") },
                                leadingIcon = { Icon(Icons.Outlined.Backup, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showBackupSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sair da conta") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSignOutConfirm = true
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNovoRegistroClick,
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = { Text("Novo Registro", style = MaterialTheme.typography.labelLarge) },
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
                    .testTag("novo_registro_fab"),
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
                    .align(Alignment.TopCenter),
            ) {
                OfflineSyncBanner(
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncCount,
                    isSyncing = isSyncing,
                    onRetrySyncClick = { viewModel.forcarSincronizacao() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                UpdateAvailableBanner(
                    updateState = updateState,
                    onBaixarAtualizacaoClick = { viewModel.baixarEInstalarAtualizacao() },
                    onCancelarDownloadClick = { viewModel.cancelarDownloadAtualizacao() },
                    onVerDetalhesClick = { viewModel.abrirDialogAtualizacao() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                when (val state = registrosState) {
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
                        val allRegistros = state.data
                        val visualizandoOutraConta = canManageOtherAccounts && selectedContaUserId != viewModel.currentUserId
                        val registrosDaContaAtual = remember(allRegistros, selectedContaUserId) {
                            val targetUid = selectedContaUserId?.trim()?.takeIf { it.isNotBlank() }
                            if (targetUid == null) {
                                allRegistros
                            } else {
                                allRegistros.filter { it.registro.userId == targetUid }
                            }
                        }
                        val filtrados = remember(
                            allRegistros,
                            filtroAtual,
                            anchorDateIso,
                            periodoSelecionado,
                            apenasPeriodoFocado,
                            canManageOtherAccounts,
                            selectedContaUserId,
                        ) {
                            filtrarRegistrosComResumo(
                                registros = allRegistros,
                                filtro = filtroAtual,
                                anchorIso = anchorDateIso,
                                modo = periodoSelecionado,
                                apenasPeriodoFocado = apenasPeriodoFocado,
                                isAdmin = canManageOtherAccounts,
                                contaUserId = selectedContaUserId,
                            )
                        }

                        val diasAgrupados = remember(filtrados, periodoSelecionado) {
                            if (periodoSelecionado == PeriodoVisualizacao.DIA) agruparPorDia(filtrados) else emptyList()
                        }
                        val semanasAgrupadas = remember(filtrados, periodoSelecionado) {
                            if (periodoSelecionado == PeriodoVisualizacao.SEMANA) agruparPorSemana(filtrados) else emptyList()
                        }
                        val mesesAgrupados = remember(filtrados, periodoSelecionado) {
                            if (periodoSelecionado == PeriodoVisualizacao.MES) agruparPorMes(filtrados) else emptyList()
                        }
                        val anosAgrupados = remember(filtrados, periodoSelecionado) {
                            if (periodoSelecionado == PeriodoVisualizacao.ANO) {
                                agruparPorAno(filtrados, incluirMesesVazios = true)
                            } else {
                                emptyList()
                            }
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
                                end = 16.dp,
                                top = 6.dp,
                                bottom = listBottomPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (visualizandoOutraConta) {
                                item(key = "conta_filtro_selector") {
                                    ContaFiltroSelectorCard(
                                        contas = contasConectadas,
                                        selectedContaUserId = selectedContaUserId,
                                        totalRegistros = allRegistros.size,
                                        onLimparContaFiltro = { viewModel.voltarParaMeusRegistros() },
                                    )
                                }
                            }

                            item(key = "period_selector") {
                                PeriodoSelectorBar(
                                    periodoSelecionado = periodoSelecionado,
                                    onSelecionarPeriodo = { viewModel.selecionarPeriodo(it) },
                                )
                            }

                            item(key = "search_and_filter") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedTextField(
                                            value = filtroAtual.query,
                                            onValueChange = { q -> viewModel.atualizarFiltro { it.copy(query = q) } },
                                            placeholder = { Text("Buscar") },
                                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                            trailingIcon = {
                                                if (filtroAtual.query.isNotEmpty()) {
                                                    IconButton(onClick = { viewModel.atualizarFiltro { it.copy(query = "") } }) {
                                                        Icon(Icons.Filled.Close, contentDescription = "Limpar")
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("buscar_registros_input"),
                                        )

                                        Surface(
                                            color = if (apenasPeriodoFocado) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clickable { showPeriodoDatePicker = true }
                                                .testTag("selecionar_data_calendario_button"),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.DateRange,
                                                    contentDescription = "Selecionar data",
                                                    tint = if (apenasPeriodoFocado) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                )
                                            }
                                        }

                                        Surface(
                                            color = if (filtroAtual.activeCount > 0) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clickable { showFiltrosSheet = true }
                                                .testTag("abrir_filtros_button"),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                BadgedBox(
                                                    badge = {
                                                        if (filtroAtual.activeCount > 0) {
                                                            Badge { Text(filtroAtual.activeCount.toString()) }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.FilterList,
                                                        contentDescription = "Filtros complementares",
                                                        tint = if (filtroAtual.activeCount > 0) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (apenasPeriodoFocado) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            InputChip(
                                                selected = true,
                                                onClick = { showPeriodoDatePicker = true },
                                                label = {
                                                    Text(
                                                        text = formatarTituloPeriodo(anchorDateIso, periodoSelecionado),
                                                        style = MaterialTheme.typography.labelMedium,
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.DateRange,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "Limpar data selecionada",
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { viewModel.alternarVerTodosPeriodos(true) }
                                                            .testTag("limpar_data_calendario_chip"),
                                                    )
                                                },
                                                modifier = Modifier.testTag("data_selecionada_chip"),
                                            )
                                        }
                                    }
                                }
                            }

                            if (registrosDaContaAtual.isEmpty()) {
                                item(key = "empty_all") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                text = if (visualizandoOutraConta) {
                                                    "Nenhum registro nesta conta"
                                                } else {
                                                    "Nenhum registro diário"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                text = if (visualizandoOutraConta) {
                                                    "Esta conta ainda não possui registros lançados."
                                                } else {
                                                    "Crie um registro informando Data, Turno e Setor para lançar saídas e retornos."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (visualizandoOutraConta) {
                                                OutlinedButton(onClick = { viewModel.voltarParaMeusRegistros() }) {
                                                    Text("Voltar para meus registros")
                                                }
                                            } else {
                                                Button(
                                                    onClick = onNovoRegistroClick,
                                                    shape = RoundedCornerShape(10.dp),
                                                ) {
                                                    Text("Criar Novo Registro")
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (filtrados.isEmpty()) {
                                item(key = "empty_filtered") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = if (visualizandoOutraConta) {
                                                    "Nenhum registro encontrado para esta conta neste período ou filtro."
                                                } else {
                                                    "Nenhum registro encontrado neste período ou filtro."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (visualizandoOutraConta) {
                                                    OutlinedButton(onClick = { viewModel.voltarParaMeusRegistros() }) {
                                                        Text("Voltar para meus registros")
                                                    }
                                                }
                                                @OptIn(ExperimentalLayoutApi::class)
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    if (apenasPeriodoFocado) {
                                                        OutlinedButton(onClick = { viewModel.alternarVerTodosPeriodos(true) }) {
                                                            Text("Ver todos os períodos")
                                                        }
                                                    }
                                                    if (filtroAtual.activeCount > 0 || filtroAtual.query.isNotBlank()) {
                                                        TextButton(onClick = { viewModel.limparFiltros() }) {
                                                            Text("Limpar filtros")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                when (periodoSelecionado) {
                                    PeriodoVisualizacao.DIA -> {
                                        diasAgrupados.forEach { diaGrupo ->
                                            item(key = "dia_header_${diaGrupo.dataIso}") {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 6.dp, bottom = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = diaGrupo.tituloFormatado,
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            abrirExportarConsolidado(
                                                                ConsolidatedExportScope.DIA,
                                                                diaGrupo.dataIso,
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("exportar_dia_${diaGrupo.dataIso}"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.TableChart,
                                                            contentDescription = "Exportar Excel consolidado de ${diaGrupo.tituloFormatado}",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                            items(
                                                items = diaGrupo.registros,
                                                key = { "dia_${diaGrupo.dataIso}_${it.registro.userId}_${it.registro.id}" },
                                            ) { resumo ->
                                                RegistroResumoCard(
                                                    resumo = resumo,
                                                    showCreator = visualizandoOutraConta,
                                                    onAbrirClick = {
                                                        onAbrirRegistroClick(
                                                            resumo.registro.userId.ifBlank { viewModel.currentUserId },
                                                            resumo.registro.id,
                                                        )
                                                    },
                                                    onEditarClick = {
                                                        viewModel.clearActionError()
                                                        abrirDataNoEditor = false
                                                        registroParaEditar = resumo
                                                    },
                                                    onEditarDataClick = {
                                                        viewModel.clearActionError()
                                                        abrirDataNoEditor = true
                                                        registroParaEditar = resumo
                                                    },
                                                    onExportarClick = {
                                                        viewModel.clearExportState()
                                                        registroParaExportar = resumo
                                                    },
                                                    onExcluirClick = { registroParaExcluir = resumo },
                                                )
                                            }
                                        }
                                    }

                                    PeriodoVisualizacao.SEMANA -> {
                                        items(
                                            items = semanasAgrupadas,
                                            key = { "sem_${it.weekInfo.key}" },
                                        ) { semana ->
                                            SemanaExpandableCard(
                                                semana = semana,
                                                initiallyExpanded = semanasAgrupadas.firstOrNull()?.weekInfo?.key == semana.weekInfo.key,
                                                showCreator = visualizandoOutraConta,
                                                onExportarSemanaClick = {
                                                    abrirExportarConsolidado(
                                                        ConsolidatedExportScope.SEMANA,
                                                        semana.weekInfo.startIso,
                                                    )
                                                },
                                                onAbrirRegistro = onAbrirRegistroClick,
                                                onEditarRegistro = {
                                                    viewModel.clearActionError()
                                                    abrirDataNoEditor = false
                                                    registroParaEditar = it
                                                },
                                                onEditarDataRegistro = {
                                                    viewModel.clearActionError()
                                                    abrirDataNoEditor = true
                                                    registroParaEditar = it
                                                },
                                                onExportarRegistro = {
                                                    viewModel.clearExportState()
                                                    registroParaExportar = it
                                                },
                                                onExcluirRegistro = { registroParaExcluir = it },
                                            )
                                        }
                                    }

                                    PeriodoVisualizacao.MES -> {
                                        items(
                                            items = mesesAgrupados,
                                            key = { "mes_${it.key}" },
                                        ) { mes ->
                                            MesExpandableCard(
                                                mes = mes,
                                                initiallyExpanded = mesesAgrupados.firstOrNull()?.key == mes.key,
                                                showCreator = visualizandoOutraConta,
                                                onExportarMesClick = {
                                                    abrirExportarConsolidado(
                                                        ConsolidatedExportScope.MES,
                                                        "${mes.key}-01",
                                                    )
                                                },
                                                onAbrirRegistro = onAbrirRegistroClick,
                                                onEditarRegistro = {
                                                    viewModel.clearActionError()
                                                    abrirDataNoEditor = false
                                                    registroParaEditar = it
                                                },
                                                onEditarDataRegistro = {
                                                    viewModel.clearActionError()
                                                    abrirDataNoEditor = true
                                                    registroParaEditar = it
                                                },
                                                onExportarRegistro = {
                                                    viewModel.clearExportState()
                                                    registroParaExportar = it
                                                },
                                                onExcluirRegistro = { registroParaExcluir = it },
                                            )
                                        }
                                    }

                                    PeriodoVisualizacao.ANO -> {
                                        items(
                                            items = anosAgrupados,
                                            key = { "ano_${it.year}" },
                                        ) { ano ->
                                            AnoExpandableCard(
                                                ano = ano,
                                                initiallyExpanded = anosAgrupados.firstOrNull()?.year == ano.year,
                                                showCreator = visualizandoOutraConta,
                                                onFocarMesClick = { y, m -> viewModel.focarMesEspecifico(y, m) },
                                                onAbrirRegistro = onAbrirRegistroClick,
                                                onEditarRegistro = {
                                                    viewModel.clearActionError()
                                                    abrirDataNoEditor = false
                                                    registroParaEditar = it
                                                },
                                                onEditarDataRegistro = {
                                                    viewModel.clearActionError()
                                                    abrirDataNoEditor = true
                                                    registroParaEditar = it
                                                },
                                                onExportarRegistro = {
                                                    viewModel.clearExportState()
                                                    registroParaExportar = it
                                                },
                                                onExcluirRegistro = { registroParaExcluir = it },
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
}

@Composable
private fun SemanaExpandableCard(
    semana: SemanaGrupo,
    initiallyExpanded: Boolean,
    showCreator: Boolean,
    onExportarSemanaClick: () -> Unit,
    onAbrirRegistro: (String, String) -> Unit,
    onEditarRegistro: (RegistroDiarioResumo) -> Unit,
    onEditarDataRegistro: (RegistroDiarioResumo) -> Unit = {},
    onExportarRegistro: (RegistroDiarioResumo) -> Unit,
    onExcluirRegistro: (RegistroDiarioResumo) -> Unit,
) {
    var expanded by rememberSaveable("sem_${semana.weekInfo.key}") { mutableStateOf(initiallyExpanded) }
    val qtdLabel = if (semana.registros.size == 1) "1 registro" else "${semana.registros.size} registros"

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("semana_card_${semana.weekInfo.key}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${semana.titulo} • ${semana.intervalo}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = qtdLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onExportarSemanaClick,
                    modifier = Modifier.testTag("exportar_semana_${semana.weekInfo.key}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = "Exportar Excel consolidado da ${semana.titulo}",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Recolher semana" else "Expandir semana",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        semana.registros.forEach { resumo ->
                            RegistroResumoCard(
                                resumo = resumo,
                                showCreator = showCreator,
                                onAbrirClick = { onAbrirRegistro(resumo.registro.userId, resumo.registro.id) },
                                onEditarClick = { onEditarRegistro(resumo) },
                                onEditarDataClick = { onEditarDataRegistro(resumo) },
                                onExportarClick = { onExportarRegistro(resumo) },
                                onExcluirClick = { onExcluirRegistro(resumo) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MesExpandableCard(
    mes: MesGrupo,
    initiallyExpanded: Boolean,
    showCreator: Boolean,
    onExportarMesClick: () -> Unit,
    onAbrirRegistro: (String, String) -> Unit,
    onEditarRegistro: (RegistroDiarioResumo) -> Unit,
    onEditarDataRegistro: (RegistroDiarioResumo) -> Unit = {},
    onExportarRegistro: (RegistroDiarioResumo) -> Unit,
    onExcluirRegistro: (RegistroDiarioResumo) -> Unit,
) {
    var expanded by rememberSaveable("mes_${mes.key}") { mutableStateOf(initiallyExpanded) }
    val qtdLabel = if (mes.registros.size == 1) "1 registro" else "${mes.registros.size} registros"

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mes_card_${mes.key}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = mes.titulo,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = qtdLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onExportarMesClick,
                    modifier = Modifier.testTag("exportar_mes_${mes.key}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = "Exportar Excel consolidado de ${mes.titulo}",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Recolher mês" else "Expandir mês",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        mes.registros.forEach { resumo ->
                            RegistroResumoCard(
                                resumo = resumo,
                                showFullDate = false,
                                showCreator = showCreator,
                                onAbrirClick = { onAbrirRegistro(resumo.registro.userId, resumo.registro.id) },
                                onEditarClick = { onEditarRegistro(resumo) },
                                onEditarDataClick = { onEditarDataRegistro(resumo) },
                                onExportarClick = { onExportarRegistro(resumo) },
                                onExcluirClick = { onExcluirRegistro(resumo) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnoExpandableCard(
    ano: AnoGrupo,
    initiallyExpanded: Boolean,
    showCreator: Boolean,
    onFocarMesClick: (Int, Int) -> Unit,
    onAbrirRegistro: (String, String) -> Unit,
    onEditarRegistro: (RegistroDiarioResumo) -> Unit,
    onEditarDataRegistro: (RegistroDiarioResumo) -> Unit = {},
    onExportarRegistro: (RegistroDiarioResumo) -> Unit,
    onExcluirRegistro: (RegistroDiarioResumo) -> Unit,
) {
    var expanded by rememberSaveable("ano_${ano.year}") { mutableStateOf(initiallyExpanded) }
    val qtdLabel = if (ano.totalRegistros == 1) "1 registro" else "${ano.totalRegistros} registros"

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ano_card_${ano.year}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = ano.year.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = qtdLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Recolher ano" else "Expandir ano",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ano.meses.forEach { mesNoAno ->
                            MesNoAnoItem(
                                mes = mesNoAno,
                                showCreator = showCreator,
                                onFocarMesClick = { onFocarMesClick(mesNoAno.year, mesNoAno.month) },
                                onAbrirRegistro = onAbrirRegistro,
                                onEditarRegistro = onEditarRegistro,
                                onEditarDataRegistro = onEditarDataRegistro,
                                onExportarRegistro = onExportarRegistro,
                                onExcluirRegistro = onExcluirRegistro,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MesNoAnoItem(
    mes: MesNoAnoGrupo,
    showCreator: Boolean,
    onFocarMesClick: () -> Unit,
    onAbrirRegistro: (String, String) -> Unit,
    onEditarRegistro: (RegistroDiarioResumo) -> Unit,
    onEditarDataRegistro: (RegistroDiarioResumo) -> Unit = {},
    onExportarRegistro: (RegistroDiarioResumo) -> Unit,
    onExcluirRegistro: (RegistroDiarioResumo) -> Unit,
) {
    var mesExpanded by rememberSaveable("ano_mes_${mes.key}") { mutableStateOf(false) }
    val hasItems = mes.totalRegistros > 0

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (hasItems) 0.45f else 0.2f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ano_mes_item_${mes.key}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = hasItems) { mesExpanded = !mesExpanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mes.nomeMes,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (hasItems) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = if (hasItems) {
                            if (mes.totalRegistros == 1) "1 registro" else "${mes.totalRegistros} registros"
                        } else {
                            "Sem movimentações"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasItems) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                if (hasItems) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onFocarMesClick) {
                            Text("Abrir mês")
                        }
                        Icon(
                            imageVector = if (mesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (mesExpanded) "Recolher mês" else "Ver semanas",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = hasItems && mesExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    mes.semanas.forEach { semana ->
                        Text(
                            text = "${semana.titulo} (${semana.intervalo})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        semana.registros.forEach { resumo ->
                            RegistroResumoCard(
                                resumo = resumo,
                                showFullDate = false,
                                showCreator = showCreator,
                                onAbrirClick = { onAbrirRegistro(resumo.registro.userId, resumo.registro.id) },
                                onEditarClick = { onEditarRegistro(resumo) },
                                onEditarDataClick = { onEditarDataRegistro(resumo) },
                                onExportarClick = { onExportarRegistro(resumo) },
                                onExcluirClick = { onExcluirRegistro(resumo) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupRestoreBottomSheet(
    onDismiss: () -> Unit,
    onExportar: () -> Unit,
    onRestaurar: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Backup e Restauração",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Exporte seus registros, lançamentos, setores e catálogo de produtos para um arquivo JSON local ou restaure um backup anterior.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = onExportar,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Icon(Icons.Outlined.Backup, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Exportar Backup (.json)")
            }

            OutlinedButton(
                onClick = onRestaurar,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Icon(Icons.Outlined.Restore, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Restaurar de Arquivo (.json)")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GerenciarSetoresBottomSheet(
    setoresCustomizados: List<SetorCadastrado>,
    actionError: String?,
    onDismiss: () -> Unit,
    onAdicionarSetor: (String, () -> Unit) -> Unit,
    onEditarSetor: (String, String, () -> Unit) -> Unit = { _, _, _ -> },
    onExcluirSetor: (String) -> Unit,
    loadError: String? = null,
    onRetryLoad: () -> Unit = {},
    onClearActionError: () -> Unit = {},
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    onAdicionarSetorComCategorias: ((String, List<String>, () -> Unit) -> Unit)? = null,
    onEditarSetorComCategorias: ((String, String, List<String>, () -> Unit) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        GerenciarSetoresContent(
            setores = setoresCustomizados,
            actionError = actionError,
            onAdicionarSetor = onAdicionarSetor,
            onEditarSetor = onEditarSetor,
            onExcluirSetor = onExcluirSetor,
            loadError = loadError,
            onRetryLoad = onRetryLoad,
            onClearActionError = onClearActionError,
            categoriasDisponiveis = categoriasDisponiveis,
            onAdicionarSetorComCategorias = onAdicionarSetorComCategorias,
            onEditarSetorComCategorias = onEditarSetorComCategorias,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GerenciarSetoresContent(
    setores: List<SetorCadastrado>,
    actionError: String?,
    onAdicionarSetor: (String, () -> Unit) -> Unit,
    onEditarSetor: (String, String, () -> Unit) -> Unit,
    onExcluirSetor: (String) -> Unit,
    loadError: String? = null,
    onRetryLoad: () -> Unit = {},
    onClearActionError: () -> Unit = {},
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    onAdicionarSetorComCategorias: ((String, List<String>, () -> Unit) -> Unit)? = null,
    onEditarSetorComCategorias: ((String, String, List<String>, () -> Unit) -> Unit)? = null,
) {
    var novoSetorNome by remember { mutableStateOf("") }
    var novasCategoriasPermitidas by remember { mutableStateOf<List<String>>(emptyList()) }
    var setorParaEditar by remember { mutableStateOf<SetorCadastrado?>(null) }
    var editarSetorNome by remember { mutableStateOf("") }
    var editarCategoriasPermitidas by remember { mutableStateOf<List<String>>(emptyList()) }
    var setorParaExcluir by remember { mutableStateOf<SetorCadastrado?>(null) }

    if (setorParaEditar != null) {
        val target = setorParaEditar!!
        AlertDialog(
            onDismissRequest = { setorParaEditar = null },
            title = { Text("Editar setor") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = editarSetorNome,
                        onValueChange = {
                            editarSetorNome = it.take(TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH)
                        },
                        label = { Text("Nome do setor") },
                        supportingText = {
                            Text("${editarSetorNome.length}/${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH}")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editar_setor_input"),
                    )
                    if (categoriasDisponiveis.isNotEmpty()) {
                        Text(
                            text = "Categorias aceitas no registro (vazio = todas)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            categoriasDisponiveis.forEach { cat ->
                                val selected = cat.id in editarCategoriasPermitidas
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        editarCategoriasPermitidas = if (selected) {
                                            editarCategoriasPermitidas - cat.id
                                        } else {
                                            editarCategoriasPermitidas + cat.id
                                        }
                                    },
                                    label = { Text(cat.nome) },
                                    modifier = Modifier.testTag("editar_setor_categoria_${cat.id}"),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val onDone = { setorParaEditar = null }
                        if (onEditarSetorComCategorias != null) {
                            onEditarSetorComCategorias(target.id, editarSetorNome, editarCategoriasPermitidas, onDone)
                        } else {
                            onEditarSetor(target.id, editarSetorNome, onDone)
                        }
                    },
                    enabled = editarSetorNome.trim().length >= TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH,
                    modifier = Modifier.testTag("salvar_editar_setor_button"),
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { setorParaEditar = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (setorParaExcluir != null) {
        val target = setorParaExcluir!!
        AlertDialog(
            onDismissRequest = { setorParaExcluir = null },
            title = { Text("Excluir setor?") },
            text = {
                Text("Remover \"${target.nome}\" da lista de setores disponíveis? Registros antigos continuarão preservados.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onExcluirSetor(target.id)
                        setorParaExcluir = null
                    },
                    modifier = Modifier.testTag("confirmar_excluir_setor_button"),
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { setorParaExcluir = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("gerenciar_setores_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Setores Cadastrados",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Adicione, edite ou configure quais categorias cada setor aceita no registro diário.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackInput = maxWidth < 330.dp
            val setorInput: @Composable (Modifier) -> Unit = { inputModifier ->
                OutlinedTextField(
                    value = novoSetorNome,
                    onValueChange = {
                        novoSetorNome = it.take(TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH)
                        if (actionError != null) {
                            onClearActionError()
                        }
                    },
                    label = { Text("Novo setor") },
                    placeholder = { Text("Ex.: Paletização") },
                    supportingText = {
                        Text("${novoSetorNome.length}/${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH}")
                    },
                    singleLine = true,
                    modifier = inputModifier.testTag("novo_setor_input"),
                )
            }
            val addButton: @Composable (Modifier) -> Unit = { btnModifier ->
                OutlinedButton(
                    onClick = {
                        val onDone = {
                            novoSetorNome = ""
                            novasCategoriasPermitidas = emptyList()
                        }
                        if (onAdicionarSetorComCategorias != null) {
                            onAdicionarSetorComCategorias(novoSetorNome, novasCategoriasPermitidas, onDone)
                        } else {
                            onAdicionarSetor(novoSetorNome, onDone)
                        }
                    },
                    modifier = btnModifier
                        .heightIn(min = 52.dp)
                        .testTag("adicionar_setor_button"),
                ) {
                    Text("Adicionar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (stackInput) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    setorInput(Modifier.fillMaxWidth())
                    addButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    setorInput(Modifier.weight(1f))
                    addButton(Modifier)
                }
            }
        }

        if (categoriasDisponiveis.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Categorias permitidas neste setor (vazio = todas)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    categoriasDisponiveis.forEach { cat ->
                        val selected = cat.id in novasCategoriasPermitidas
                        FilterChip(
                            selected = selected,
                            onClick = {
                                novasCategoriasPermitidas = if (selected) {
                                    novasCategoriasPermitidas - cat.id
                                } else {
                                    novasCategoriasPermitidas + cat.id
                                }
                            },
                            label = { Text(cat.nome) },
                            modifier = Modifier.testTag("novo_setor_categoria_${cat.id}"),
                        )
                    }
                }
            }
        }

        if (actionError != null) {
            Text(
                text = actionError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("setores_error_text"),
            )
        }

        if (loadError != null && setores.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setores_load_error_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = loadError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(
                        onClick = onRetryLoad,
                        modifier = Modifier.testTag("recarregar_setores_button"),
                    ) {
                        Text("Tentar novamente")
                    }
                }
            }
        } else if (setores.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Nenhum setor cadastrado no momento.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                setores.forEach { setor ->
                    val permitidasResumo = formatarNomesCategoriasPermitidas(
                        resolverCategoriasPermitidasDoSetor(setor.nome, setores),
                        categoriasDisponiveis,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setor_item_${setor.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = setor.nome,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Aceita: $permitidasResumo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        editarSetorNome = setor.nome
                                        editarCategoriasPermitidas = resolverCategoriasPermitidasDoSetor(
                                            setor.nome,
                                            setores,
                                        )
                                        setorParaEditar = setor
                                    },
                                    modifier = Modifier.testTag("editar_setor_${setor.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar setor ${setor.nome}",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { setorParaExcluir = setor },
                                    modifier = Modifier.testTag("excluir_setor_${setor.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Remover setor ${setor.nome}",
                                        tint = MaterialTheme.colorScheme.error,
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
