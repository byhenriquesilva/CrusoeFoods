package com.example.ui.viewmodel

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.graphics.Bitmap
import com.example.data.export.ConsolidatedExportScope
import com.example.data.export.ConsolidatedRegistroEntry
import com.example.data.export.ExportFormat
import com.example.data.export.ExportedReportFile
import com.example.data.export.ReportExporter
import com.example.data.export.filtrarMovimentacoesCaixas
import com.example.data.export.filtrarMovimentacoesCaixasVisiveis
import com.example.data.model.ContaConectada
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.DeletedRegistroSnapshot
import com.example.data.model.DestinoSaida
import com.example.data.model.FiltroRegistros
import com.example.data.model.ItemExcluidoUi
import com.example.data.model.Movimentacao
import com.example.data.model.MovimentacaoCaixa
import com.example.data.model.PalletDetails
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroAuditoria
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.SetorCadastrado
import com.example.data.model.SkuAgrupado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.crusoefoods.BuildConfig
import com.example.data.model.EstadoAcessoConta
import com.example.data.model.StatusAcessoConta
import com.example.data.model.AuditoriaServidor
import com.example.data.model.CaixaEstoque
import com.example.data.model.CargoPermissao
import com.example.data.model.CategoriaItem
import com.example.data.model.RuaDetalheData
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.SaidaEstoqueResultado
import com.example.data.model.agruparCaixasPorSku
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.model.calcularEstoqueCaixasPorSku
import com.example.data.model.construirResumoContasConectadas
import com.example.data.model.deslocarDataPorPeriodo
import com.example.data.model.encontrarMovimentacaoDuplicadaParaLancamento
import com.example.data.model.encontrarPaleteConhecidoPorSscc
import com.example.data.model.mesclarCategoriasDisponiveis
import com.example.data.model.normalizarTextoBusca
import com.example.data.model.validarProdutoNoSetor
import com.example.data.repository.BackupRestoreSummary
import com.example.data.repository.TurnoLogRepository
import com.example.data.scanner.ContinuousScanItem
import com.example.data.scanner.HybridPalletSheetAnalyzer
import com.example.data.scanner.PalletSheetAnalyzer
import com.example.data.scanner.ParsedGs1Barcode
import com.example.data.scanner.ScanQueueStatus
import com.example.data.scanner.ScannedPalletData
import com.example.data.scanner.mergeScannedPalletWithHints
import com.example.data.update.ApkDownloader
import com.example.data.update.DefaultGitHubReleaseFetcher
import com.example.data.update.GitHubReleaseFetcher
import com.example.data.update.UpdateCheckUiState
import com.example.data.update.UpdateDownloadState
import com.example.data.update.parseGitHubRepoSlug
import com.example.ui.components.todayIsoDate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data object Exporting : ExportUiState
    data class Success(val exportedFile: ExportedReportFile) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

data class RegistroDetalheData(
    val registro: RegistroDiario,
    val saidas: List<Movimentacao>,
    val retornos: List<Movimentacao>,
    val skusSaida: List<SkuAgrupado>,
    val skusRetorno: List<SkuAgrupado>,
)

class TurnoLogViewModel(
    private val repository: TurnoLogRepository,
    val currentUserId: String,
    private val prefs: SharedPreferences? = null,
    isOnlineFlow: Flow<Boolean> = flowOf(true),
    val currentUserEmail: String? = null,
    private val currentAppVersion: String = BuildConfig.VERSION_NAME,
    private val gitHubReleaseFetcher: GitHubReleaseFetcher = DefaultGitHubReleaseFetcher,
    private val apkDownloader: ApkDownloader? = null,
    private val palletSheetAnalyzer: PalletSheetAnalyzer = HybridPalletSheetAnalyzer,
) : ViewModel() {

    val isDev: Boolean = TurnoLogDefaults.isDevEmail(currentUserEmail)

    private val periodoPrefKey = "periodo_visualizacao_$currentUserId"
    private val githubRepoPrefKey = "github_update_repo_global"
    private val dismissedUpdateTagPrefKey = "dismissed_update_tag_$currentUserId"

    private val _contaCheckDone = MutableStateFlow(isDev)
    private val _isAccessActionInProgress = MutableStateFlow(false)
    val isAccessActionInProgress: StateFlow<Boolean> = _isAccessActionInProgress.asStateFlow()

    private val minhaContaDoc: StateFlow<ContaConectada?> =
        if (isDev) {
            MutableStateFlow(null)
        } else {
            repository.observeMinhaContaConectada(currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing minha conta conectada", root)
                    emit(null)
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = null,
                )
        }

    val estadoAcessoConta: StateFlow<EstadoAcessoConta> =
        if (isDev) {
            MutableStateFlow(EstadoAcessoConta.AUTORIZADO)
        } else {
            combine(minhaContaDoc, _contaCheckDone) { conta, checkDone ->
                when {
                    conta != null -> when (conta.resolvedStatusAcesso) {
                        StatusAcessoConta.AUTORIZADO -> EstadoAcessoConta.AUTORIZADO
                        StatusAcessoConta.PENDENTE -> EstadoAcessoConta.PENDENTE
                        StatusAcessoConta.RECUSADO -> EstadoAcessoConta.RECUSADO
                        StatusAcessoConta.REVOGADO -> EstadoAcessoConta.REVOGADO
                    }
                    !checkDone -> EstadoAcessoConta.CARREGANDO
                    else -> EstadoAcessoConta.PENDENTE
                }
            }
                .distinctUntilChanged()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = EstadoAcessoConta.CARREGANDO,
                )
        }

    val currentCargo: StateFlow<CargoPermissao> =
        if (isDev) {
            MutableStateFlow(CargoPermissao.DEV)
        } else {
            minhaContaDoc
                .map { conta -> conta?.resolvedCargo ?: CargoPermissao.USUARIO }
                .distinctUntilChanged()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = CargoPermissao.USUARIO,
                )
        }

    val canManageOtherAccounts: StateFlow<Boolean> =
        if (isDev) {
            MutableStateFlow(true)
        } else {
            combine(currentCargo, estadoAcessoConta) { cargo, estado ->
                cargo.canManageOtherAccounts && estado == EstadoAcessoConta.AUTORIZADO
            }
                .distinctUntilChanged()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = false,
                )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val contasConectadasDocs: StateFlow<List<ContaConectada>> =
        canManageOtherAccounts
            .flatMapLatest { canManage ->
                if (canManage) {
                    repository.observeContasConectadas()
                        .catch { error ->
                            val root = unwrapFirestoreError(error)
                            Log.w(TAG, "Error observing contas conectadas", root)
                            emit(emptyList())
                        }
                } else {
                    flowOf(emptyList())
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val contasGerenciamentoDevState: StateFlow<List<ContaConectada>> = contasConectadasDocs

    val itensExcluidosState: StateFlow<List<ItemExcluidoUi>> =
        if (isDev) {
            repository.observeItensExcluidos()
                .catch { error ->
                    Log.w(TAG, "Error observing itens excluidos", unwrapFirestoreError(error))
                    emit(emptyList())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList(),
                )
        } else {
            MutableStateFlow(emptyList())
        }

    val historicoAuditoriaState: StateFlow<List<RegistroAuditoria>> =
        if (isDev) {
            repository.observeHistoricoAuditoria()
                .catch { error ->
                    Log.w(TAG, "Error observing historico auditoria", unwrapFirestoreError(error))
                    emit(emptyList())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList(),
                )
        } else {
            MutableStateFlow(emptyList())
        }

    val auditoriaServidorState: StateFlow<List<AuditoriaServidor>> =
        if (isDev) {
            repository.observeAuditoriaServidor()
                .catch { error ->
                    Log.w(TAG, "Error observing auditoria servidor", unwrapFirestoreError(error))
                    emit(emptyList())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList(),
                )
        } else {
            MutableStateFlow(emptyList())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val registrosResumoState: StateFlow<UiState<List<RegistroDiarioResumo>>> =
        canManageOtherAccounts
            .flatMapLatest { canManage ->
                combine(
                    repository.observeRegistrosComResumo(currentUserId, includeAllAccounts = canManage),
                    contasConectadasDocs,
                ) { resumos, contas ->
                    val resolved: List<RegistroDiarioResumo> = if (!canManage || contas.isEmpty()) {
                        resumos
                    } else {
                        val contasByUid = contas.associateBy { it.resolvedUid }
                        resumos.map { item ->
                            val reg = item.registro
                            if (reg.criadoPorNome.isBlank() && reg.criadoPorEmail.isBlank()) {
                                val conta = contasByUid[reg.userId]
                                if (conta != null && (conta.nome.isNotBlank() || conta.email.isNotBlank())) {
                                    item.copy(
                                        registro = reg.copy(
                                            criadoPorNome = conta.nome,
                                            criadoPorEmail = conta.email,
                                        )
                                    )
                                } else {
                                    item
                                }
                            } else {
                                item
                            }
                        }
                    }
                    UiState.Success(resolved) as UiState<List<RegistroDiarioResumo>>
                }
            }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing registros diarios com resumo", root)
                emit(UiState.Error(root.message ?: "Erro ao carregar registros diários."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val contasConectadas: StateFlow<List<ContaConectadaResumo>> =
        combine(canManageOtherAccounts, contasConectadasDocs, registrosResumoState) { canManage, contas, state ->
            if (!canManage) {
                emptyList()
            } else {
                val resumos = (state as? UiState.Success)?.data.orEmpty()
                construirResumoContasConectadas(
                    contas = contas,
                    registros = resumos,
                    currentUserId = currentUserId,
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    val produtosCatalogo: StateFlow<List<ProdutoCatalogo>> =
        combine(
            canManageOtherAccounts,
            repository.observeProdutos(currentUserId),
            contasConectadasDocs,
        ) { canManage, produtos, contas ->
            if (!canManage || contas.isEmpty()) {
                produtos
            } else {
                val contasByUid = contas.associateBy { it.resolvedUid }
                produtos.map { prod ->
                    if (prod.criadoPorNome.isBlank() && prod.criadoPorEmail.isBlank()) {
                        val conta = contasByUid[prod.userId]
                        if (conta != null && (conta.nome.isNotBlank() || conta.email.isNotBlank())) {
                            prod.copy(criadoPorNome = conta.nome, criadoPorEmail = conta.email)
                        } else {
                            prod
                        }
                    } else {
                        prod
                    }
                }
            }
        }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing produtos catalogo", root)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val isOnline: StateFlow<Boolean> = isOnlineFlow
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true,
        )

    private val _setoresSeedConcluido = MutableStateFlow(false)
    private val _setoresRetryTrigger = MutableStateFlow(0L)
    private val _setoresLoadError = MutableStateFlow<String?>(null)
    val setoresLoadError: StateFlow<String?> = _setoresLoadError.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val setoresCustomizados: StateFlow<List<SetorCadastrado>> =
        combine(isOnline, _setoresRetryTrigger) { online, trigger -> online to trigger }
            .flatMapLatest {
                repository.observeSetores(currentUserId)
                    .onEach { _setoresLoadError.value = null }
                    .retryWhen { cause, attempt ->
                        val root = unwrapFirestoreError(cause)
                        if (root is CancellationException || attempt >= 2) {
                            false
                        } else {
                            Log.w(TAG, "Retrying setores observation (attempt=${attempt + 1})", root)
                            delay(800L * (attempt + 1))
                            true
                        }
                    }
                    .catch { error ->
                        val root = unwrapFirestoreError(error)
                        Log.w(TAG, "Error observing setores", root)
                        val firestoreErr = root as? FirebaseFirestoreException
                        _setoresLoadError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            "Sem permissão para carregar os setores no Firebase. Verifique sua conexão e tente novamente."
                        } else {
                            "Não foi possível carregar os setores salvos. Tente novamente."
                        }
                        emit(emptyList())
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val todosSetoresDisponiveis: StateFlow<List<String>> =
        combine(setoresCustomizados, _setoresSeedConcluido, _setoresLoadError) { setores, seedConcluido, loadError ->
            when {
                setores.isNotEmpty() -> setores.map { it.nome }.distinctBy { it.trim().lowercase() }
                loadError != null -> TurnoLogDefaults.setoresPadrao
                seedConcluido -> emptyList()
                else -> TurnoLogDefaults.setoresPadrao
            }
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = TurnoLogDefaults.setoresPadrao,
            )

    private val _categoriasSeedConcluido = MutableStateFlow(false)
    private val _categoriasRetryTrigger = MutableStateFlow(0L)
    private val _categoriasLoadError = MutableStateFlow<String?>(null)
    val categoriasLoadError: StateFlow<String?> = _categoriasLoadError.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val categoriasFirestore: StateFlow<List<CategoriaItem>> =
        combine(isOnline, _categoriasRetryTrigger) { online, trigger -> online to trigger }
            .flatMapLatest {
                repository.observeCategorias()
                    .onEach { _categoriasLoadError.value = null }
                    .retryWhen { cause, attempt ->
                        val root = unwrapFirestoreError(cause)
                        if (root is CancellationException || attempt >= 2) {
                            false
                        } else {
                            Log.w(TAG, "Retrying categorias observation (attempt=${attempt + 1})", root)
                            delay(800L * (attempt + 1))
                            true
                        }
                    }
                    .catch { error ->
                        val root = unwrapFirestoreError(error)
                        Log.w(TAG, "Error observing categorias", root)
                        _categoriasLoadError.value = "Não foi possível carregar as categorias salvas."
                        emit(emptyList())
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val categoriasDisponiveis: StateFlow<List<CategoriaItem>> =
        combine(categoriasFirestore, _categoriasSeedConcluido) { categorias, seedConcluido ->
            mesclarCategoriasDisponiveis(
                categoriasFirestore = categorias,
                seedConcluido = seedConcluido,
            )
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = TurnoLogDefaults.categoriasPadrao,
            )

    private val _periodoSelecionado = MutableStateFlow(
        PeriodoVisualizacao.fromCode(prefs?.getString(periodoPrefKey, null))
    )
    val periodoSelecionado: StateFlow<PeriodoVisualizacao> = _periodoSelecionado.asStateFlow()

    private val _anchorDateIso = MutableStateFlow(todayIsoDate())
    val anchorDateIso: StateFlow<String> = _anchorDateIso.asStateFlow()

    private val _apenasPeriodoFocado = MutableStateFlow(false)
    val apenasPeriodoFocado: StateFlow<Boolean> = _apenasPeriodoFocado.asStateFlow()

    private val _filtroRegistros = MutableStateFlow(FiltroRegistros())
    val filtroRegistros: StateFlow<FiltroRegistros> = _filtroRegistros.asStateFlow()

    private val _selectedContaUserId = MutableStateFlow<String?>(currentUserId)
    val selectedContaUserId: StateFlow<String?> = _selectedContaUserId.asStateFlow()

    private val _ultimoRegistroExcluido = MutableStateFlow<DeletedRegistroSnapshot?>(null)
    val ultimoRegistroExcluido: StateFlow<DeletedRegistroSnapshot?> = _ultimoRegistroExcluido.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _stockSyncMessage = MutableStateFlow<String?>(null)
    val stockSyncMessage: StateFlow<String?> = _stockSyncMessage.asStateFlow()

    val ruasResumoState: StateFlow<UiState<List<RuaEstoqueResumo>>> =
        repository.observeRuasComResumo()
            .map { ruas -> UiState.Success(ruas) as UiState<List<RuaEstoqueResumo>> }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing ruas estoque", root)
                emit(UiState.Error(root.message ?: "Erro ao carregar estoque de caixas."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val estoqueCaixasPorSku: StateFlow<Map<String, Long>> =
        ruasResumoState
            .map { state ->
                val ruas = (state as? UiState.Success)?.data.orEmpty()
                calcularEstoqueCaixasPorSku(ruas)
            }
            .distinctUntilChanged()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap(),
            )

    val movimentacoesCaixas: StateFlow<List<MovimentacaoCaixa>> =
        repository.observeMovimentacoesCaixas()
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing movimentacoes_caixas", root)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val movimentacoesCaixasVisiveis: StateFlow<List<MovimentacaoCaixa>> =
        combine(
            movimentacoesCaixas,
            ruasResumoState,
            registrosResumoState,
            canManageOtherAccounts,
        ) { movs, ruasUi, regsUi, canManage ->
            val ruasAtivas = (ruasUi as? UiState.Success)?.data ?: return@combine emptyList()
            val regsAtivos = (regsUi as? UiState.Success)?.data ?: return@combine emptyList()
            val activeRuaIds = ruasAtivas.filter { !it.rua.excluido }.map { it.rua.id }.toSet()
            val activeRegIds = regsAtivos.filter { !it.registro.excluido }.map { it.registro.id }.toSet()
            val activeMovKeys = regsAtivos
                .filter { !it.registro.excluido }
                .flatMap { resumo -> resumo.activeMovimentacaoIds.map { "${resumo.registro.id}|$it" } }
                .toSet()
            filtrarMovimentacoesCaixasVisiveis(
                movimentacoes = movs,
                activeRuaIds = activeRuaIds,
                activeRegistroIds = activeRegIds,
                activeMovimentacaoKeys = activeMovKeys,
                currentUserId = currentUserId,
                registrosIncluemTodasContas = canManage,
            )
        }
            .distinctUntilChanged()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    private val _estoqueCaixasExportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val estoqueCaixasExportState: StateFlow<ExportUiState> = _estoqueCaixasExportState.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _isScanningPallet = MutableStateFlow(false)
    val isScanningPallet: StateFlow<Boolean> = _isScanningPallet.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val _continuousScanQueue = MutableStateFlow<List<ContinuousScanItem>>(emptyList())
    val continuousScanQueue: StateFlow<List<ContinuousScanItem>> = _continuousScanQueue.asStateFlow()

    private data class PendingBackgroundScan(
        val localId: String,
        val registroDiarioId: String,
        val tipo: TipoMovimentacao,
        val bitmap: Bitmap,
        val ownsBitmapCopy: Boolean,
        val ownerUserId: String,
        val liveBarcode: ParsedGs1Barcode?,
    )

    private val backgroundScanSemaphore = Semaphore(2)
    private val backgroundScanJobs = mutableMapOf<String, Job>()
    private val pendingBackgroundScans = mutableMapOf<String, PendingBackgroundScan>()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _updatingCargoUserId = MutableStateFlow<String?>(null)
    val updatingCargoUserId: StateFlow<String?> = _updatingCargoUserId.asStateFlow()

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 0,
        )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncCompletedEvent = MutableStateFlow(0L)
    val syncCompletedEvent: StateFlow<Long> = _syncCompletedEvent.asStateFlow()

    private val _updateState = MutableStateFlow(
        UpdateCheckUiState(
            repoSlug = prefs?.getString(githubRepoPrefKey, null)?.takeIf { it.isNotBlank() }
                ?: TurnoLogDefaults.DEFAULT_GITHUB_REPO,
            currentVersion = currentAppVersion,
        )
    )
    val updateState: StateFlow<UpdateCheckUiState> = _updateState.asStateFlow()

    private val _showUpdatePromptDialog = MutableStateFlow(false)
    val showUpdatePromptDialog: StateFlow<Boolean> = _showUpdatePromptDialog.asStateFlow()

    private val _pendingApkInstall = MutableStateFlow<File?>(null)
    val pendingApkInstall: StateFlow<File?> = _pendingApkInstall.asStateFlow()

    private var apkDownloadJob: Job? = null
    private val startupMigrationMutex = Mutex()
    private var legacyMigrationCompletedInSession = false
    private var readableMigrationCompletedInSession = false
    private var readableAdminMigrationCompletedInSession = false
    @Volatile
    private var activeRegistroId: String? = null

    fun setActiveRegistroId(registroId: String?) {
        activeRegistroId = registroId
    }

    init {
        viewModelScope.launch {
            repository.registrarContaConectada()
            _contaCheckDone.value = true
        }
        viewModelScope.launch {
            combine(isOnline, canManageOtherAccounts, estadoAcessoConta) { online, canManage, estado ->
                Triple(online, canManage, estado)
            }
                .distinctUntilChanged()
                .collect { (online, canManage, estado) ->
                    if (!online || estado != EstadoAcessoConta.AUTORIZADO) return@collect
                    startupMigrationMutex.withLock {
                        val legacyKey = "migration_legacy_to_global_v1_done_$currentUserId"
                        val alreadyLegacyMigrated = legacyMigrationCompletedInSession ||
                            (prefs?.getBoolean(legacyKey, false) ?: false)
                        val legacyOk = if (!alreadyLegacyMigrated) {
                            val prodResult = repository.migrarProdutosLocaisParaGlobal()
                            if (prodResult.isSuccess) {
                                legacyMigrationCompletedInSession = true
                                prefs?.edit()?.putBoolean(legacyKey, true)?.apply()
                                true
                            } else {
                                false
                            }
                        } else {
                            legacyMigrationCompletedInSession = true
                            true
                        }

                        if (!legacyOk) return@withLock

                        if (canManage) {
                            val adminSeedKey = "migration_admin_seed_v2_done_$currentUserId"
                            val adminSeedDone = prefs?.getBoolean(adminSeedKey, false) ?: false
                            if (!adminSeedDone) {
                                val setorResult = repository.migrarSetoresLocaisEPadroesParaGlobal()
                                val catResult = repository.migrarCategoriasPadrao()
                                if (setorResult.isSuccess && catResult.isSuccess) {
                                    _setoresSeedConcluido.value = true
                                    _categoriasSeedConcluido.value = true
                                    prefs?.edit()?.putBoolean(adminSeedKey, true)?.apply()
                                }
                            } else {
                                _setoresSeedConcluido.value = true
                                _categoriasSeedConcluido.value = true
                            }
                        }

                        val readableUserKey = "migration_readable_doc_ids_v1_done_$currentUserId"
                        val readableAdminKey = "migration_readable_doc_ids_v1_admin_done_$currentUserId"
                        val userMigrated = readableMigrationCompletedInSession ||
                            (prefs?.getBoolean(readableUserKey, false) ?: false)
                        val adminMigrated = !canManage ||
                            readableAdminMigrationCompletedInSession ||
                            (prefs?.getBoolean(readableAdminKey, false) ?: false)

                        if (!userMigrated || !adminMigrated) {
                            val excluded = setOfNotNull(activeRegistroId)
                            val readableResult = repository.migrarIdsLegiveisNoFirebase(
                                excludeRegistroIds = excluded,
                            )
                            if (readableResult.isSuccess && excluded.isEmpty()) {
                                readableMigrationCompletedInSession = true
                                prefs?.edit()?.putBoolean(readableUserKey, true)?.apply()
                                if (canManage) {
                                    readableAdminMigrationCompletedInSession = true
                                    prefs?.edit()?.putBoolean(readableAdminKey, true)?.apply()
                                }
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            canManageOtherAccounts.collect { canManage ->
                if (!canManage && _selectedContaUserId.value != currentUserId) {
                    _selectedContaUserId.value = currentUserId
                }
            }
        }
        viewModelScope.launch {
            var sawPending = false
            combine(isOnline, pendingSyncCount) { online, pending -> online to pending }
                .distinctUntilChanged()
                .collect { (online, pending) ->
                    if (pending > 0) {
                        sawPending = true
                        if (online) {
                            forcarSincronizacao()
                        }
                    } else if (online && sawPending) {
                        sawPending = false
                        _syncCompletedEvent.update { it + 1L }
                    }
                }
        }
        viewModelScope.launch {
            repository.observeAtualizacoesConfig()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing atualizacoes config", root)
                }
                .collect { config ->
                    if (config != null) {
                        val remoteSlug = parseGitHubRepoSlug(config.githubRepo).orEmpty()
                            .ifBlank { TurnoLogDefaults.DEFAULT_GITHUB_REPO }
                        val previousSlug = _updateState.value.repoSlug
                        if (remoteSlug != previousSlug) {
                            apkDownloadJob?.cancel()
                            apkDownloadJob = null
                            prefs?.edit()?.putString(githubRepoPrefKey, remoteSlug)?.apply()
                            prefs?.edit()?.remove(dismissedUpdateTagPrefKey)?.apply()
                            _pendingApkInstall.value = null
                            _showUpdatePromptDialog.value = false
                            _updateState.update {
                                it.copy(
                                    repoSlug = remoteSlug,
                                    latestRelease = null,
                                    errorMessage = null,
                                    lastCheckedAtMillis = null,
                                    downloadState = UpdateDownloadState.Idle,
                                )
                            }
                            if (remoteSlug.isNotBlank() && isOnline.value) {
                                verificarAtualizacoes(silent = true)
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            isOnline
                .collect { online ->
                    val slug = _updateState.value.repoSlug
                    if (online && slug.isNotBlank() && _updateState.value.lastCheckedAtMillis == null) {
                        verificarAtualizacoes(silent = true)
                    }
                }
        }
    }

    fun forcarSincronizacao() {
        if (!isOnline.value || _isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                repository.sincronizarPendencias()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun selecionarPeriodo(modo: PeriodoVisualizacao) {
        _periodoSelecionado.value = modo
        prefs?.edit()?.putString(periodoPrefKey, modo.code)?.apply()
    }

    fun navegarPeriodo(delta: Int) {
        _anchorDateIso.value = deslocarDataPorPeriodo(
            anchorIso = _anchorDateIso.value,
            modo = _periodoSelecionado.value,
            delta = delta,
        )
        _apenasPeriodoFocado.value = true
    }

    fun irParaHoje() {
        _anchorDateIso.value = todayIsoDate()
        _apenasPeriodoFocado.value = true
    }

    fun selecionarDataAncora(dataIso: String) {
        _anchorDateIso.value = dataIso
        _apenasPeriodoFocado.value = true
    }

    fun alternarVerTodosPeriodos(verTodos: Boolean) {
        _apenasPeriodoFocado.value = !verTodos
    }

    fun focarMesEspecifico(year: Int, month: Int) {
        _anchorDateIso.value = "%04d-%02d-01".format(Locale.US, year, month)
        selecionarPeriodo(PeriodoVisualizacao.MES)
        _apenasPeriodoFocado.value = true
    }

    fun atualizarFiltro(transform: (FiltroRegistros) -> FiltroRegistros) {
        _filtroRegistros.update(transform)
    }

    fun selecionarContaFiltro(userId: String?) {
        _selectedContaUserId.value = userId?.trim()?.takeIf { it.isNotBlank() }
    }

    fun voltarParaMeusRegistros() {
        _selectedContaUserId.value = currentUserId
    }

    fun limparFiltros() {
        _filtroRegistros.value = FiltroRegistros()
    }

    fun observeRegistroDetalhe(
        registroId: String,
        ownerUserId: String = currentUserId,
    ): StateFlow<UiState<RegistroDetalheData?>> {
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        val combinedFlow: Flow<UiState<RegistroDetalheData?>> = combine(
            repository.observeRegistroDiario(resolvedOwner, registroId),
            repository.observeMovimentacoes(resolvedOwner, registroId),
        ) { registro, movimentacoes ->
            if (registro == null) {
                UiState.Success(null)
            } else {
                val saidas = movimentacoes.filter { it.tipo == TipoMovimentacao.SAIDA.code }
                val retornos = movimentacoes.filter { it.tipo == TipoMovimentacao.RETORNO.code }
                UiState.Success(
                    RegistroDetalheData(
                        registro = registro,
                        saidas = saidas,
                        retornos = retornos,
                        skusSaida = agruparMovimentacoesPorSkuELote(saidas),
                        skusRetorno = agruparMovimentacoesPorSkuELote(retornos),
                    )
                )
            }
        }
        return combinedFlow
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing registro detalhe", root)
                emit(UiState.Error(root.message ?: "Erro ao carregar movimentações do registro."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )
    }

    fun observeRuaDetalhe(ruaId: String): StateFlow<UiState<RuaDetalheData?>> {
        val combinedFlow: Flow<UiState<RuaDetalheData?>> = combine(
            repository.observeRua(ruaId),
            repository.observeCaixasDaRua(ruaId),
        ) { rua, caixas ->
            if (rua == null) {
                UiState.Success(null)
            } else {
                val sortedCaixas = caixas.sortedByDescending { it.lancadoEm ?: com.google.firebase.Timestamp(0, 0) }
                UiState.Success(
                    RuaDetalheData(
                        rua = rua,
                        caixas = sortedCaixas,
                        skusAgrupados = agruparCaixasPorSku(sortedCaixas),
                        totalQuantidade = sortedCaixas.sumOf { it.quantidade },
                        totalPaletes = sortedCaixas.sumOf { it.numeroPaletes.coerceAtLeast(1L) },
                    )
                )
            }
        }
        return combinedFlow
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing rua detalhe", root)
                emit(UiState.Error(root.message ?: "Erro ao carregar caixas da rua."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )
    }

    fun criarRua(
        nome: String,
        observacao: String = "",
        onSuccess: (String) -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        val trimmedNome = nome.trim()
        val trimmedObs = observacao.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_RUA_NOME_LENGTH..TurnoLogLimits.MAX_RUA_NOME_LENGTH) {
            _actionError.value = "O nome da rua deve ter entre 1 e ${TurnoLogLimits.MAX_RUA_NOME_LENGTH} caracteres."
            return
        }
        if (trimmedObs.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH) {
            _actionError.value = "A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.criarRua(trimmedNome, trimmedObs)
                    .onSuccess { newId -> onSuccess(newId) }
                    .onFailure { err ->
                        _actionError.value = friendlyActionError(err, "Não foi possível criar a rua.")
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun atualizarRua(
        ruaId: String,
        novoNome: String,
        novaObservacao: String = "",
        onSuccess: () -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        val trimmedNome = novoNome.trim()
        val trimmedObs = novaObservacao.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_RUA_NOME_LENGTH..TurnoLogLimits.MAX_RUA_NOME_LENGTH) {
            _actionError.value = "O nome da rua deve ter entre 1 e ${TurnoLogLimits.MAX_RUA_NOME_LENGTH} caracteres."
            return
        }
        if (trimmedObs.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH) {
            _actionError.value = "A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.atualizarRua(ruaId, trimmedNome, trimmedObs)
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        _actionError.value = friendlyActionError(err, "Não foi possível atualizar a rua.")
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun excluirRua(
        ruaId: String,
        onSuccess: () -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.excluirRua(ruaId)
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        _actionError.value = friendlyActionError(err, "Não foi possível excluir a rua.")
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun adicionarCaixaNaRua(
        ruaId: String,
        sku: String,
        descricao: String,
        lote: String = "",
        quantidade: Long,
        numeroPaletes: Long = 1L,
        produtoId: String = "",
        observacao: String = "",
        onSuccess: () -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        val paletesCount = numeroPaletes.toInt()
            .coerceIn(1, com.example.data.model.TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS)
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.adicionarMultiplasCaixasNaRua(
                    ruaId = ruaId,
                    sku = sku,
                    descricao = descricao,
                    lote = lote,
                    quantidade = quantidade,
                    quantidadePaletesLote = paletesCount,
                    produtoId = produtoId,
                    observacao = observacao,
                )
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        _actionError.value = friendlyActionError(err, "Não foi possível adicionar caixas na rua.")
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun duplicarCaixaNaRua(
        ruaId: String,
        caixa: CaixaEstoque,
        onSuccess: (String) -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.adicionarCaixaNaRua(
                    ruaId = ruaId,
                    sku = caixa.sku,
                    descricao = caixa.descricao,
                    lote = caixa.lote,
                    quantidade = caixa.quantidade,
                    numeroPaletes = 1L,
                    produtoId = caixa.produtoId,
                    observacao = caixa.observacao,
                )
                    .onSuccess { newId -> onSuccess(newId) }
                    .onFailure { err ->
                        _actionError.value = friendlyActionError(err, "Não foi possível duplicar o palete de caixas.")
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun atualizarCaixaDaRua(
        ruaId: String,
        caixaId: String,
        sku: String,
        descricao: String,
        lote: String = "",
        quantidade: Long,
        numeroPaletes: Long = 1L,
        produtoId: String = "",
        observacao: String = "",
        onSuccess: () -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.atualizarCaixaDaRua(
                    ruaId = ruaId,
                    caixaId = caixaId,
                    sku = sku,
                    descricao = descricao,
                    lote = lote,
                    quantidade = quantidade,
                    numeroPaletes = numeroPaletes,
                    produtoId = produtoId,
                    observacao = observacao,
                )
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        _actionError.value = friendlyActionError(err, "Não foi possível atualizar a entrada de caixas.")
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun excluirCaixaDaRua(
        ruaId: String,
        caixaId: String,
    ) {
        viewModelScope.launch {
            _actionError.value = null
            repository.excluirCaixaDaRua(ruaId, caixaId)
                .onFailure { err ->
                    _actionError.value = friendlyActionError(err, "Não foi possível excluir a entrada de caixas.")
                }
        }
    }

    fun criarRegistroDiario(
        dataReferencia: String,
        turno: String,
        setor: String,
        salvarSetorSeNovo: Boolean,
        categoriasPermitidasNovoSetor: List<String> = emptyList(),
        onCreated: (String) -> Unit,
    ) {
        if (_isSubmitting.value) return
        val trimmedSetor = setor.trim()
        if (trimmedSetor.isBlank() || trimmedSetor.length > TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH) {
            _actionError.value = "O setor deve ter entre 1 e ${TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH} caracteres."
            return
        }
        val canSaveNewSetor = salvarSetorSeNovo && canManageOtherAccounts.value
        if (canSaveNewSetor && trimmedSetor.length > TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            _actionError.value =
                "Para salvar na lista de setores, o nome deve ter no máximo ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                if (canSaveNewSetor && trimmedSetor.length >= TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH) {
                    val alreadyExists = setoresCustomizados.value.any {
                        it.nome.trim().equals(trimmedSetor, ignoreCase = true)
                    }
                    if (!alreadyExists) {
                        repository.cadastrarSetor(trimmedSetor, categoriasPermitidasNovoSetor)
                            .onSuccess { recarregarSetores() }
                    }
                }
                val result = repository.criarRegistroDiario(
                    dataReferencia = dataReferencia,
                    turno = turno,
                    setor = trimmedSetor,
                )
                result.onSuccess { newId ->
                    onCreated(newId)
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível criar o registro."
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun atualizarRegistroDiario(
        registroId: String,
        dataReferencia: String,
        turno: String,
        setor: String,
        salvarSetorSeNovo: Boolean = false,
        categoriasPermitidasNovoSetor: List<String> = emptyList(),
        ownerUserId: String = currentUserId,
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        val trimmedSetor = setor.trim()
        if (trimmedSetor.isBlank() || trimmedSetor.length > TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH) {
            _actionError.value = "O setor deve ter entre 1 e ${TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH} caracteres."
            return
        }
        val canSaveNewSetor = salvarSetorSeNovo && canManageOtherAccounts.value
        if (canSaveNewSetor && trimmedSetor.length > TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            _actionError.value =
                "Para salvar na lista de setores, o nome deve ter no máximo ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                if (canSaveNewSetor && trimmedSetor.length >= TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH) {
                    val alreadyExists = setoresCustomizados.value.any {
                        it.nome.trim().equals(trimmedSetor, ignoreCase = true)
                    }
                    if (!alreadyExists) {
                        repository.cadastrarSetor(trimmedSetor, categoriasPermitidasNovoSetor)
                            .onSuccess { recarregarSetores() }
                    }
                }
                repository.atualizarRegistroDiario(
                    registroId = registroId,
                    dataReferencia = dataReferencia,
                    turno = turno,
                    setor = trimmedSetor,
                    ownerUserId = ownerUserId.ifBlank { currentUserId },
                ).onSuccess {
                    onSuccess()
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível atualizar o registro."
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun excluirRegistroDiarioCompleto(
        registroId: String,
        ownerUserId: String = currentUserId,
        onDeleted: (DeletedRegistroSnapshot) -> Unit,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.excluirRegistroDiarioCompleto(
                    registroId = registroId,
                    ownerUserId = ownerUserId.ifBlank { currentUserId },
                )
                    .onSuccess { snapshot ->
                        _ultimoRegistroExcluido.value = snapshot
                        onDeleted(snapshot)
                    }
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível excluir o registro diário."
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun desfazerExclusaoRegistro(onRestored: () -> Unit = {}) {
        val snapshot = _ultimoRegistroExcluido.value ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.restaurarRegistroExcluido(snapshot)
                    .onSuccess {
                        _ultimoRegistroExcluido.value = null
                        onRestored()
                    }
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível restaurar o registro."
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun clearScanError() {
        _scanError.value = null
    }

    suspend fun carregarHistoricoMovimentacoesLocais(
        excludeRegistroId: String,
        maxRegistros: Int = 20,
    ): List<Movimentacao> {
        val resumos = (registrosResumoState.value as? UiState.Success)?.data.orEmpty()
        if (resumos.isEmpty()) return emptyList()
        return resumos
            .asSequence()
            .map { it.registro }
            .filter { it.id != excludeRegistroId && it.id.isNotBlank() }
            .take(maxRegistros)
            .toList()
            .flatMap { reg ->
                repository.getMovimentacoesFromLocalCache(
                    registroDiarioId = reg.id,
                    ownerUserId = reg.userId.ifBlank { currentUserId },
                )
            }
    }

    fun escanearESalvarFolhaPalete(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        bitmap: Bitmap,
        ownerUserId: String = currentUserId,
        movimentacoesExistentes: List<Movimentacao>? = null,
        liveBarcode: ParsedGs1Barcode? = null,
        onAutoSaved: (sku: String, quantidade: Long) -> Unit,
        onNeedsReview: (Movimentacao) -> Unit,
        onAutoSavedMovimentacao: (Movimentacao) -> Unit = {},
    ) {
        if (_isScanningPallet.value || _isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        _isScanningPallet.value = true
        _scanError.value = null
        _actionError.value = null
        viewModelScope.launch {
            try {
                val scanResult = palletSheetAnalyzer.analyzePalletSheet(
                    bitmap = bitmap,
                    isOnline = isOnline.value,
                    liveBarcode = liveBarcode,
                    catalogoProdutos = produtosCatalogo.value,
                )
                scanResult.onFailure { err ->
                    _scanError.value = friendlyActionError(
                        err,
                        "Não foi possível ler os dados da folha. Tente enquadrar melhor.",
                    )
                }.onSuccess { scanned ->
                    val matchedProduto = produtosCatalogo.value.firstOrNull {
                        it.sku.trim().equals(scanned.referencia, ignoreCase = true)
                    }
                    val resolvedDesc = scanned.descricao.ifBlank {
                        matchedProduto?.nomeItem.orEmpty()
                    }
                    val existentes = movimentacoesExistentes
                        ?: repository.getMovimentacoes(registroDiarioId, ownerUserId = resolvedOwner)
                            .getOrDefault(emptyList())
                    val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                        existentes = existentes,
                        tipo = tipo,
                        descricao = resolvedDesc,
                        lote = scanned.lote,
                        numeroOrdem = scanned.palletDetails.numeroOrdem,
                        sscc = scanned.palletDetails.sscc,
                        codigoBarras = scanned.palletDetails.codigoBarras,
                    )
                    if (duplicada != null) {
                        _scanError.value = DUPLICATE_PALLET_MESSAGE
                        return@onSuccess
                    }

                    val resolvedDetails = scanned.palletDetails.copy(
                        numeroPrensa = scanned.palletDetails.numeroPrensa
                            .ifBlank { TurnoLogDefaults.DEFAULT_NUMERO_PRENSA },
                    )
                    val resolvedScanned = scanned.copy(palletDetails = resolvedDetails)

                    val canAutoSave = resolvedScanned.referencia.isNotBlank() &&
                        resolvedDesc.isNotBlank() &&
                        resolvedScanned.quantidade in TurnoLogLimits.MIN_QUANTIDADE..TurnoLogLimits.MAX_QUANTIDADE

                    val sectorError = validarItemNoSetorDoRegistro(
                        registroDiarioId = registroDiarioId,
                        sku = resolvedScanned.referencia,
                        produtoId = matchedProduto?.id.orEmpty(),
                        ownerUserId = resolvedOwner,
                    )
                    if (sectorError != null) {
                        _scanError.value = sectorError
                        return@onSuccess
                    }

                    if (canAutoSave) {
                        val saveResult = repository.adicionarMovimentacao(
                            registroDiarioId = registroDiarioId,
                            tipo = tipo,
                            sku = resolvedScanned.referencia,
                            descricao = resolvedDesc,
                            lote = resolvedScanned.lote,
                            quantidade = resolvedScanned.quantidade,
                            numeroPaletes = 1L,
                            produtoId = matchedProduto?.id.orEmpty(),
                            palletDetails = resolvedScanned.palletDetails,
                            ownerUserId = resolvedOwner,
                            preventDuplicatePallet = true,
                        )
                        saveResult.onSuccess { savedId ->
                            val savedMov = resolvedScanned.toDraftMovimentacao(tipo, matchedProduto).copy(
                                id = savedId,
                                userId = resolvedOwner,
                                registroDiarioId = registroDiarioId,
                                descricao = resolvedDesc,
                                lancadoEm = com.google.firebase.Timestamp.now(),
                            )
                            onAutoSaved(resolvedScanned.referencia, resolvedScanned.quantidade)
                            onAutoSavedMovimentacao(savedMov)
                        }.onFailure { err ->
                            if (err is com.example.data.repository.DuplicatePalletException) {
                                _scanError.value = err.localizedMessage ?: DUPLICATE_PALLET_MESSAGE
                            } else {
                                _actionError.value = friendlyActionError(
                                    err,
                                    "Confira os dados abaixo antes de salvar.",
                                )
                                onNeedsReview(resolvedScanned.toDraftMovimentacao(tipo, matchedProduto))
                            }
                        }
                    } else {
                        _actionError.value = null
                        onNeedsReview(resolvedScanned.toDraftMovimentacao(tipo, matchedProduto))
                    }
                }
            } finally {
                _isScanningPallet.value = false
            }
        }
    }

    fun registrarPaletePorCodigoBarras(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        barcode: ParsedGs1Barcode,
        matchedKnownMovimentacao: Movimentacao? = null,
        ownerUserId: String = currentUserId,
        movimentacoesExistentes: List<Movimentacao>? = null,
        forceReviewOnly: Boolean = false,
        onAutoSaved: (sku: String, quantidade: Long) -> Unit,
        onNeedsReview: (Movimentacao) -> Unit,
        onAutoSavedMovimentacao: (Movimentacao) -> Unit = {},
    ) {
        if (_isScanningPallet.value || _isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        _isScanningPallet.value = true
        _scanError.value = null
        _actionError.value = null
        viewModelScope.launch {
            try {
                val existentes = movimentacoesExistentes
                    ?: repository.getMovimentacoes(registroDiarioId, ownerUserId = resolvedOwner)
                        .getOrDefault(emptyList())

                val known = matchedKnownMovimentacao ?: encontrarPaleteConhecidoPorSscc(
                    existentes = existentes,
                    sscc = barcode.sscc,
                    codigoBarras = barcode.displayCode,
                    preferenciaTipoOpostoDe = tipo,
                )

                val baseScanned = if (known != null) {
                    ScannedPalletData(
                        referencia = known.sku,
                        lote = known.lote,
                        descricao = known.descricao,
                        quantidade = known.quantidade,
                        palletDetails = known.palletDetails,
                    )
                } else {
                    ScannedPalletData()
                }
                val merged = mergeScannedPalletWithHints(
                    base = baseScanned,
                    barcode = barcode,
                    catalogoProdutos = produtosCatalogo.value,
                )
                val matchedProduto = produtosCatalogo.value.firstOrNull {
                    it.sku.trim().equals(merged.referencia, ignoreCase = true)
                }
                val resolvedDesc = merged.descricao.ifBlank { matchedProduto?.nomeItem.orEmpty() }

                val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                    existentes = existentes,
                    tipo = tipo,
                    descricao = resolvedDesc,
                    lote = merged.lote,
                    numeroOrdem = merged.palletDetails.numeroOrdem,
                    sscc = merged.palletDetails.sscc,
                    codigoBarras = merged.palletDetails.codigoBarras,
                )
                if (duplicada != null) {
                    _scanError.value = DUPLICATE_PALLET_MESSAGE
                    return@launch
                }

                val sectorError = validarItemNoSetorDoRegistro(
                    registroDiarioId = registroDiarioId,
                    sku = merged.referencia,
                    produtoId = matchedProduto?.id ?: known?.produtoId.orEmpty(),
                    ownerUserId = resolvedOwner,
                )
                if (sectorError != null) {
                    _scanError.value = sectorError
                    return@launch
                }

                val canAutoSave = !forceReviewOnly &&
                    merged.referencia.isNotBlank() &&
                    resolvedDesc.isNotBlank() &&
                    merged.quantidade in TurnoLogLimits.MIN_QUANTIDADE..TurnoLogLimits.MAX_QUANTIDADE

                if (canAutoSave) {
                    val saveResult = repository.adicionarMovimentacao(
                        registroDiarioId = registroDiarioId,
                        tipo = tipo,
                        sku = merged.referencia,
                        descricao = resolvedDesc,
                        lote = merged.lote,
                        quantidade = merged.quantidade,
                        numeroPaletes = 1L,
                        produtoId = matchedProduto?.id ?: known?.produtoId.orEmpty(),
                        palletDetails = merged.palletDetails,
                        ownerUserId = resolvedOwner,
                        preventDuplicatePallet = true,
                    )
                    saveResult.onSuccess { savedId ->
                        val savedMov = merged.toDraftMovimentacao(tipo, matchedProduto).copy(
                            id = savedId,
                            userId = resolvedOwner,
                            registroDiarioId = registroDiarioId,
                            descricao = resolvedDesc,
                            lancadoEm = com.google.firebase.Timestamp.now(),
                        )
                        onAutoSaved(merged.referencia, merged.quantidade)
                        onAutoSavedMovimentacao(savedMov)
                    }.onFailure { err ->
                        if (err is com.example.data.repository.DuplicatePalletException) {
                            _scanError.value = err.localizedMessage ?: DUPLICATE_PALLET_MESSAGE
                        } else {
                            _actionError.value = friendlyActionError(
                                err,
                                "Confira os dados abaixo antes de salvar.",
                            )
                            onNeedsReview(merged.toDraftMovimentacao(tipo, matchedProduto))
                        }
                    }
                } else {
                    onNeedsReview(merged.toDraftMovimentacao(tipo, matchedProduto))
                }
            } finally {
                _isScanningPallet.value = false
            }
        }
    }

    private fun releasePendingBackgroundScan(localId: String) {
        backgroundScanJobs.remove(localId)?.cancel()
        pendingBackgroundScans.remove(localId)?.let { pending ->
            if (pending.ownsBitmapCopy && !pending.bitmap.isRecycled) {
                pending.bitmap.recycle()
            }
        }
    }

    fun limparFilaEscaneamentoContinuo() {
        backgroundScanJobs.values.forEach { it.cancel() }
        backgroundScanJobs.clear()
        pendingBackgroundScans.values.forEach { pending ->
            if (pending.ownsBitmapCopy && !pending.bitmap.isRecycled) {
                pending.bitmap.recycle()
            }
        }
        pendingBackgroundScans.clear()
        _continuousScanQueue.value = emptyList()
    }

    fun removerItemEscaneamentoContinuo(localId: String) {
        releasePendingBackgroundScan(localId)
        _continuousScanQueue.update { list -> list.filterNot { it.localId == localId } }
    }

    fun atualizarItemEscaneamentoContinuo(
        localId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long = 1L,
        produtoId: String = "",
        palletDetails: PalletDetails = PalletDetails(),
        retornoRuaId: String? = null,
        destinoSaida: DestinoSaida? = null,
        observacao: String? = null,
    ) {
        releasePendingBackgroundScan(localId)
        val normalizedDetails = palletDetails.copy(
            numeroPrensa = palletDetails.numeroPrensa.ifBlank { TurnoLogDefaults.DEFAULT_NUMERO_PRENSA },
        ).normalized()
        _continuousScanQueue.update { list ->
            list.map { item ->
                if (item.localId == localId) {
                    item.copy(
                        sku = sku.trim().uppercase(),
                        descricao = descricao.trim(),
                        lote = lote.trim().uppercase(),
                        quantidade = quantidade,
                        numeroPaletes = numeroPaletes.coerceIn(
                            TurnoLogLimits.MIN_PALETES,
                            TurnoLogLimits.MAX_PALETES,
                        ),
                        produtoId = produtoId,
                        palletDetails = normalizedDetails,
                        retornoRuaId = retornoRuaId?.trim() ?: item.retornoRuaId,
                        destinoSaida = destinoSaida ?: item.destinoSaida,
                        observacao = observacao?.trim()?.take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH) ?: item.observacao,
                        status = ScanQueueStatus.READY,
                        analysisError = null,
                    )
                } else {
                    item
                }
            }
        }
    }

    fun atualizarRetornoRuaItemContinuo(
        localId: String,
        retornoRuaId: String,
    ) {
        val cleaned = retornoRuaId.trim()
        _continuousScanQueue.update { list ->
            list.map { item ->
                if (item.localId == localId) {
                    item.copy(retornoRuaId = cleaned)
                } else {
                    item
                }
            }
        }
    }

    fun atualizarDestinoSaidaItemContinuo(
        localId: String,
        destinoSaida: DestinoSaida,
    ) {
        _continuousScanQueue.update { list ->
            list.map { item ->
                if (item.localId == localId) {
                    item.copy(destinoSaida = destinoSaida)
                } else {
                    item
                }
            }
        }
    }

    fun atualizarObservacaoItemContinuo(
        localId: String,
        observacao: String,
    ) {
        val cleaned = observacao.trim().take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
        _continuousScanQueue.update { list ->
            list.map { item ->
                if (item.localId == localId) {
                    item.copy(observacao = cleaned)
                } else {
                    item
                }
            }
        }
    }

    fun enfileirarAnaliseSegundoPlano(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        bitmap: Bitmap,
        ownerUserId: String = currentUserId,
        movimentacoesExistentes: List<Movimentacao>? = null,
        liveBarcode: ParsedGs1Barcode? = null,
        onQueued: (ContinuousScanItem) -> Unit = {},
        onFinished: (ContinuousScanItem) -> Unit = {},
    ): String {
        val localId = java.util.UUID.randomUUID().toString()
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        val copied = if (!bitmap.isRecycled) {
            runCatching { bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) }.getOrNull()
        } else {
            null
        }
        val safeBitmap = copied ?: bitmap
        val ownsCopy = copied != null

        val initialHints = if (liveBarcode != null) {
            mergeScannedPalletWithHints(
                base = ScannedPalletData(),
                barcode = liveBarcode,
                catalogoProdutos = produtosCatalogo.value,
                defaultNumeroPrensa = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA,
            )
        } else {
            ScannedPalletData(
                palletDetails = PalletDetails(numeroPrensa = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA),
            )
        }
        val initialMatchedProd = produtosCatalogo.value.firstOrNull {
            initialHints.referencia.isNotBlank() &&
                it.sku.trim().equals(initialHints.referencia, ignoreCase = true)
        }

        val placeholder = ContinuousScanItem(
            localId = localId,
            tipo = tipo,
            sku = initialHints.referencia,
            descricao = initialHints.descricao.ifBlank { initialMatchedProd?.nomeItem.orEmpty() },
            lote = initialHints.lote,
            quantidade = initialHints.quantidade.coerceAtLeast(0L),
            numeroPaletes = 1L,
            produtoId = initialMatchedProd?.id.orEmpty(),
            palletDetails = initialHints.palletDetails,
            matchedBySscc = liveBarcode?.hasSscc == true,
            status = ScanQueueStatus.ANALYZING,
            analysisError = null,
        )

        _scanError.value = null
        _actionError.value = null
        pendingBackgroundScans[localId] = PendingBackgroundScan(
            localId = localId,
            registroDiarioId = registroDiarioId,
            tipo = tipo,
            bitmap = safeBitmap,
            ownsBitmapCopy = ownsCopy,
            ownerUserId = resolvedOwner,
            liveBarcode = liveBarcode,
        )
        _continuousScanQueue.update { it + placeholder }
        onQueued(placeholder)

        launchBackgroundAnalysisForItem(
            localId = localId,
            movimentacoesExistentes = movimentacoesExistentes,
            onFinished = onFinished,
        )
        return localId
    }

    fun tentarNovamenteItemNaFila(
        localId: String,
        movimentacoesExistentes: List<Movimentacao>? = null,
        onFinished: (ContinuousScanItem) -> Unit = {},
    ) {
        val pending = pendingBackgroundScans[localId] ?: return
        if (pending.bitmap.isRecycled) return
        backgroundScanJobs.remove(localId)?.cancel()
        _continuousScanQueue.update { list ->
            list.map { item ->
                if (item.localId == localId) {
                    item.copy(status = ScanQueueStatus.ANALYZING, analysisError = null)
                } else {
                    item
                }
            }
        }
        launchBackgroundAnalysisForItem(
            localId = localId,
            movimentacoesExistentes = movimentacoesExistentes,
            onFinished = onFinished,
        )
    }

    private fun launchBackgroundAnalysisForItem(
        localId: String,
        movimentacoesExistentes: List<Movimentacao>?,
        onFinished: (ContinuousScanItem) -> Unit,
    ) {
        val job = viewModelScope.launch {
            val pending = pendingBackgroundScans[localId] ?: return@launch
            try {
                val scanResult = backgroundScanSemaphore.withPermit {
                    palletSheetAnalyzer.analyzePalletSheet(
                        bitmap = pending.bitmap,
                        isOnline = isOnline.value,
                        liveBarcode = pending.liveBarcode,
                        catalogoProdutos = produtosCatalogo.value,
                    )
                }

                // Abort quietly if user deleted this item from queue while analyzing
                if (_continuousScanQueue.value.none { it.localId == localId }) {
                    releasePendingBackgroundScan(localId)
                    return@launch
                }

                scanResult.onFailure { err ->
                    val errorMsg = friendlyActionError(
                        err,
                        "Não foi possível ler os dados completos da folha.",
                    )
                    var updatedItem: ContinuousScanItem? = null
                    _continuousScanQueue.update { list ->
                        list.map { current ->
                            if (current.localId == localId) {
                                current.copy(
                                    status = ScanQueueStatus.ERROR,
                                    analysisError = errorMsg,
                                ).also { updatedItem = it }
                            } else {
                                current
                            }
                        }
                    }
                    updatedItem?.let(onFinished)
                }.onSuccess { scanned ->
                    val matchedProduto = produtosCatalogo.value.firstOrNull {
                        it.sku.trim().equals(scanned.referencia, ignoreCase = true)
                    }
                    val resolvedDesc = scanned.descricao.ifBlank {
                        matchedProduto?.nomeItem.orEmpty()
                    }
                    val resolvedDetails = scanned.palletDetails.copy(
                        numeroPrensa = scanned.palletDetails.numeroPrensa
                            .ifBlank { TurnoLogDefaults.DEFAULT_NUMERO_PRENSA },
                    ).normalized()

                    val existentesDb = movimentacoesExistentes
                        ?: repository.getMovimentacoes(
                            pending.registroDiarioId,
                            ownerUserId = pending.ownerUserId,
                        ).getOrDefault(emptyList())
                    val outrosDaFila = _continuousScanQueue.value
                        .filter { it.localId != localId && it.status == ScanQueueStatus.READY }
                        .map { it.toMovimentacao() }
                    val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                        existentes = existentesDb + outrosDaFila,
                        tipo = pending.tipo,
                        descricao = resolvedDesc,
                        lote = scanned.lote,
                        numeroOrdem = resolvedDetails.numeroOrdem,
                        sscc = resolvedDetails.sscc,
                        codigoBarras = resolvedDetails.codigoBarras,
                    )

                    var updatedItem: ContinuousScanItem? = null
                    _continuousScanQueue.update { list ->
                        list.map { current ->
                            if (current.localId == localId) {
                                current.copy(
                                    sku = scanned.referencia,
                                    descricao = resolvedDesc,
                                    lote = scanned.lote,
                                    quantidade = scanned.quantidade.coerceAtLeast(0L),
                                    numeroPaletes = 1L,
                                    produtoId = matchedProduto?.id.orEmpty(),
                                    palletDetails = resolvedDetails,
                                    matchedBySscc = pending.liveBarcode?.hasSscc == true ||
                                        resolvedDetails.sscc.isNotBlank(),
                                    status = if (duplicada != null) {
                                        ScanQueueStatus.ERROR
                                    } else {
                                        ScanQueueStatus.READY
                                    },
                                    analysisError = if (duplicada != null) {
                                        DUPLICATE_PALLET_MESSAGE
                                    } else {
                                        null
                                    },
                                ).also { updatedItem = it }
                            } else {
                                current
                            }
                        }
                    }

                    if (duplicada == null) {
                        releasePendingBackgroundScan(localId)
                    }
                    updatedItem?.let(onFinished)
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                if (backgroundScanJobs[localId] === coroutineContext[Job]) {
                    backgroundScanJobs.remove(localId)
                }
            }
        }
        backgroundScanJobs[localId] = job
    }

    fun escanearParaFilaContinua(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        bitmap: Bitmap,
        ownerUserId: String = currentUserId,
        movimentacoesExistentes: List<Movimentacao>? = null,
        liveBarcode: ParsedGs1Barcode? = null,
        onAdded: (ContinuousScanItem) -> Unit,
    ) {
        if (_isScanningPallet.value || _isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        _isScanningPallet.value = true
        _scanError.value = null
        _actionError.value = null
        viewModelScope.launch {
            try {
                val scanResult = palletSheetAnalyzer.analyzePalletSheet(
                    bitmap = bitmap,
                    isOnline = isOnline.value,
                    liveBarcode = liveBarcode,
                    catalogoProdutos = produtosCatalogo.value,
                )
                scanResult.onFailure { err ->
                    _scanError.value = err.localizedMessage ?: "Não foi possível ler os dados da folha."
                }.onSuccess { scanned ->
                    val matchedProduto = produtosCatalogo.value.firstOrNull {
                        it.sku.trim().equals(scanned.referencia, ignoreCase = true)
                    }
                    val resolvedDesc = scanned.descricao.ifBlank {
                        matchedProduto?.nomeItem.orEmpty()
                    }
                    val resolvedDetails = scanned.palletDetails.copy(
                        numeroPrensa = scanned.palletDetails.numeroPrensa
                            .ifBlank { TurnoLogDefaults.DEFAULT_NUMERO_PRENSA },
                    ).normalized()
                    val existentesDb = movimentacoesExistentes
                        ?: repository.getMovimentacoes(registroDiarioId, ownerUserId = resolvedOwner)
                            .getOrDefault(emptyList())
                    val filaAtualComoMovs = _continuousScanQueue.value.map { it.toMovimentacao() }
                    val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                        existentes = existentesDb + filaAtualComoMovs,
                        tipo = tipo,
                        descricao = resolvedDesc,
                        lote = scanned.lote,
                        numeroOrdem = resolvedDetails.numeroOrdem,
                        sscc = resolvedDetails.sscc,
                        codigoBarras = resolvedDetails.codigoBarras,
                    )
                    if (duplicada != null) {
                        _scanError.value = DUPLICATE_PALLET_MESSAGE
                        return@onSuccess
                    }

                    val item = ContinuousScanItem(
                        tipo = tipo,
                        sku = scanned.referencia,
                        descricao = resolvedDesc,
                        lote = scanned.lote,
                        quantidade = scanned.quantidade.coerceAtLeast(0L),
                        numeroPaletes = 1L,
                        produtoId = matchedProduto?.id.orEmpty(),
                        palletDetails = resolvedDetails,
                        matchedBySscc = liveBarcode?.hasSscc == true,
                        status = ScanQueueStatus.READY,
                    )
                    _continuousScanQueue.update { it + item }
                    onAdded(item)
                }
            } finally {
                _isScanningPallet.value = false
            }
        }
    }

    fun adicionarBarcodeNaFilaContinua(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        barcode: ParsedGs1Barcode,
        matchedKnownMovimentacao: Movimentacao? = null,
        ownerUserId: String = currentUserId,
        movimentacoesExistentes: List<Movimentacao>? = null,
        onAdded: (ContinuousScanItem) -> Unit,
    ) {
        if (_isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        _scanError.value = null
        _actionError.value = null
        viewModelScope.launch {
            val existentesDb = movimentacoesExistentes
                ?: repository.getMovimentacoes(registroDiarioId, ownerUserId = resolvedOwner)
                    .getOrDefault(emptyList())
            val filaAtualComoMovs = _continuousScanQueue.value.map { it.toMovimentacao() }
            val todasExistentes = existentesDb + filaAtualComoMovs

            val known = matchedKnownMovimentacao ?: encontrarPaleteConhecidoPorSscc(
                existentes = todasExistentes,
                sscc = barcode.sscc,
                codigoBarras = barcode.displayCode,
                preferenciaTipoOpostoDe = tipo,
            )

            val baseScanned = if (known != null) {
                ScannedPalletData(
                    referencia = known.sku,
                    lote = known.lote,
                    descricao = known.descricao,
                    quantidade = known.quantidade,
                    palletDetails = known.palletDetails,
                )
            } else {
                ScannedPalletData()
            }
            val merged = mergeScannedPalletWithHints(
                base = baseScanned,
                barcode = barcode,
                catalogoProdutos = produtosCatalogo.value,
                defaultNumeroPrensa = TurnoLogDefaults.DEFAULT_NUMERO_PRENSA,
            )
            val matchedProduto = produtosCatalogo.value.firstOrNull {
                it.sku.trim().equals(merged.referencia, ignoreCase = true)
            }
            val resolvedDesc = merged.descricao.ifBlank { matchedProduto?.nomeItem.orEmpty() }

            val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                existentes = todasExistentes,
                tipo = tipo,
                descricao = resolvedDesc,
                lote = merged.lote,
                numeroOrdem = merged.palletDetails.numeroOrdem,
                sscc = merged.palletDetails.sscc,
                codigoBarras = merged.palletDetails.codigoBarras,
            )
            if (duplicada != null) {
                _scanError.value = DUPLICATE_PALLET_MESSAGE
                return@launch
            }

            val item = ContinuousScanItem(
                tipo = tipo,
                sku = merged.referencia,
                descricao = resolvedDesc,
                lote = merged.lote,
                quantidade = merged.quantidade.coerceAtLeast(0L),
                numeroPaletes = 1L,
                produtoId = matchedProduto?.id ?: known?.produtoId.orEmpty(),
                palletDetails = merged.palletDetails,
                matchedBySscc = barcode.hasSscc || known != null,
                status = ScanQueueStatus.READY,
            )
            _continuousScanQueue.update { it + item }
            onAdded(item)
        }
    }

    fun confirmarLoteEscaneamentoContinuo(
        registroDiarioId: String,
        ownerUserId: String = currentUserId,
        movimentacoesExistentes: List<Movimentacao>? = null,
        onSuccess: (totalSalvos: Int) -> Unit,
    ) {
        if (_isSubmitting.value) return
        val items = _continuousScanQueue.value
        if (items.isEmpty()) {
            _actionError.value = "Nenhuma leitura na fila para confirmar."
            return
        }
        val emAnalise = items.count { it.isAnalyzing }
        if (emAnalise > 0) {
            _actionError.value =
                "Aguarde a conclusão da análise de $emAnalise folha(s) em segundo plano."
            return
        }
        val incompletos = items.count { !it.isValidForSave }
        if (incompletos > 0) {
            _actionError.value =
                "Complete ou remova $incompletos leitura(s) pendente(s) antes de confirmar."
            return
        }

        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                for (item in items) {
                    val sectorError = validarItemNoSetorDoRegistro(
                        registroDiarioId = registroDiarioId,
                        sku = item.sku,
                        produtoId = item.produtoId,
                        ownerUserId = resolvedOwner,
                    )
                    if (sectorError != null) {
                        _actionError.value = "SKU ${item.sku}: $sectorError"
                        return@launch
                    }
                }

                val existentes = movimentacoesExistentes?.toMutableList()
                    ?: repository.getMovimentacoes(registroDiarioId, ownerUserId = resolvedOwner)
                        .getOrDefault(emptyList())
                        .toMutableList()

                var savedCount = 0
                var totalBaixadoEstoque = 0L
                var totalRetornadoEstoque = 0L
                var caixasSemEstoqueCount = 0
                val ruasAfetadas = linkedSetOf<String>()
                for (item in items) {
                    val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                        existentes = existentes,
                        tipo = item.tipo,
                        descricao = item.descricao,
                        lote = item.lote,
                        numeroOrdem = item.palletDetails.numeroOrdem,
                        sscc = item.palletDetails.sscc,
                        codigoBarras = item.palletDetails.codigoBarras,
                    )
                    if (duplicada != null) {
                        _actionError.value =
                            "Item SKU ${item.sku} já está registrado neste turno. Remova-o para continuar."
                        return@launch
                    }

                    val result = repository.adicionarMovimentacaoComResultado(
                        registroDiarioId = registroDiarioId,
                        tipo = item.tipo,
                        sku = item.sku,
                        descricao = item.descricao,
                        lote = item.lote,
                        quantidade = item.quantidade,
                        numeroPaletes = item.numeroPaletes,
                        produtoId = item.produtoId,
                        palletDetails = item.palletDetails,
                        ownerUserId = resolvedOwner,
                        preventDuplicatePallet = true,
                        preferredRuaId = item.retornoRuaId.ifBlank { null },
                        destinoSaida = item.destinoSaida,
                        observacao = item.observacao,
                    )
                    val saidaRes = result.getOrElse { err ->
                        _actionError.value = friendlyActionError(
                            err,
                            "Erro ao adicionar SKU ${item.sku}. Tente confirmar os itens restantes.",
                        )
                        return@launch
                    }
                    if (saidaRes.quantidadeBaixada > 0L) {
                        totalBaixadoEstoque += saidaRes.quantidadeBaixada
                        ruasAfetadas.addAll(saidaRes.ruasAfetadas)
                    }
                    if (item.tipo == TipoMovimentacao.SAIDA &&
                        saidaRes.isCaixaItem &&
                        saidaRes.quantidadeBaixada < saidaRes.quantidadeSolicitada
                    ) {
                        caixasSemEstoqueCount++
                    }
                    if (saidaRes.quantidadeRetornada > 0L) {
                        totalRetornadoEstoque += saidaRes.quantidadeRetornada
                        if (saidaRes.retornoRuaNome.isNotBlank()) {
                            ruasAfetadas.add(saidaRes.retornoRuaNome)
                        }
                    }
                    existentes.add(item.toMovimentacao().copy(id = saidaRes.movimentacaoId))
                    releasePendingBackgroundScan(item.localId)
                    _continuousScanQueue.update { queue -> queue.filterNot { it.localId == item.localId } }
                    savedCount++
                }
                val ruasInfo = if (ruasAfetadas.isNotEmpty()) " (${ruasAfetadas.joinToString(", ")})" else ""
                when {
                    totalBaixadoEstoque > 0L && caixasSemEstoqueCount > 0 ->
                        _stockSyncMessage.value =
                            "Baixa parcial no estoque de caixas: -$totalBaixadoEstoque un$ruasInfo ($caixasSemEstoqueCount item(ns) com estoque insuficiente)."
                    totalBaixadoEstoque > 0L ->
                        _stockSyncMessage.value =
                            "Baixa automática no estoque de caixas: -$totalBaixadoEstoque un$ruasInfo"
                    caixasSemEstoqueCount > 0 ->
                        _stockSyncMessage.value =
                            "Aviso: $caixasSemEstoqueCount caixa(s) sem estoque disponível na aba Caixas (saída salva sem baixa)."
                    totalRetornadoEstoque > 0L ->
                        _stockSyncMessage.value =
                            "Retorno adicionado ao estoque de caixas: +$totalRetornadoEstoque un$ruasInfo"
                }
                onSuccess(savedCount)
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun adicionarMovimentacao(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String = "",
        palletDetails: PalletDetails = PalletDetails(),
        ownerUserId: String = currentUserId,
        checkDuplicatePallet: Boolean = false,
        movimentacoesExistentes: List<Movimentacao>? = null,
        preferredRuaId: String? = null,
        destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
        observacao: String = "",
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val sectorError = validarItemNoSetorDoRegistro(
                    registroDiarioId = registroDiarioId,
                    sku = sku,
                    produtoId = produtoId,
                    ownerUserId = resolvedOwner,
                )
                if (sectorError != null) {
                    _actionError.value = sectorError
                    return@launch
                }
                if (checkDuplicatePallet) {
                    val existentes = movimentacoesExistentes
                        ?: repository.getMovimentacoes(registroDiarioId, ownerUserId = resolvedOwner)
                            .getOrDefault(emptyList())
                    val duplicada = encontrarMovimentacaoDuplicadaParaLancamento(
                        existentes = existentes,
                        tipo = tipo,
                        descricao = descricao,
                        lote = lote,
                        numeroOrdem = palletDetails.numeroOrdem,
                        sscc = palletDetails.sscc,
                        codigoBarras = palletDetails.codigoBarras,
                    )
                    if (duplicada != null) {
                        _actionError.value = DUPLICATE_PALLET_MESSAGE
                        return@launch
                    }
                }
                val result = repository.adicionarMovimentacaoComResultado(
                    registroDiarioId = registroDiarioId,
                    tipo = tipo,
                    sku = sku,
                    descricao = descricao,
                    lote = lote,
                    quantidade = quantidade,
                    numeroPaletes = numeroPaletes,
                    produtoId = produtoId,
                    palletDetails = palletDetails,
                    ownerUserId = resolvedOwner,
                    preventDuplicatePallet = checkDuplicatePallet,
                    preferredRuaId = preferredRuaId,
                    destinoSaida = destinoSaida,
                    observacao = observacao,
                )
                result.onSuccess { saidaRes ->
                    formatarMensagemEstoque(saidaRes, sku)?.let { msg ->
                        _stockSyncMessage.value = msg
                    }
                    onSuccess()
                }.onFailure { err ->
                    _actionError.value = friendlyActionError(err, "Não foi possível salvar o lançamento.")
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun duplicarMovimentacao(
        registroDiarioId: String,
        movimentacao: Movimentacao,
        ownerUserId: String = currentUserId,
        onSuccess: (String) -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val sectorError = validarItemNoSetorDoRegistro(
                    registroDiarioId = registroDiarioId,
                    sku = movimentacao.sku,
                    produtoId = movimentacao.produtoId,
                    ownerUserId = resolvedOwner,
                )
                if (sectorError != null) {
                    _actionError.value = sectorError
                    return@launch
                }
                val result = repository.adicionarMovimentacaoComResultado(
                    registroDiarioId = registroDiarioId,
                    tipo = TipoMovimentacao.fromCode(movimentacao.tipo),
                    sku = movimentacao.sku,
                    descricao = movimentacao.descricao,
                    lote = movimentacao.lote,
                    quantidade = movimentacao.quantidade,
                    numeroPaletes = movimentacao.numeroPaletes.coerceIn(
                        TurnoLogLimits.MIN_PALETES,
                        TurnoLogLimits.MAX_PALETES,
                    ),
                    produtoId = movimentacao.produtoId,
                    palletDetails = movimentacao.palletDetails,
                    ownerUserId = resolvedOwner,
                    preferredRuaId = movimentacao.estoqueRuaId.ifBlank { null },
                    destinoSaida = movimentacao.resolvedDestinoSaida(),
                    observacao = movimentacao.observacao,
                )
                result.onSuccess { saidaRes ->
                    formatarMensagemEstoque(saidaRes, movimentacao.sku)?.let { msg ->
                        _stockSyncMessage.value = msg
                    }
                    onSuccess(saidaRes.movimentacaoId)
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível duplicar o item."
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun atualizarMovimentacao(
        registroDiarioId: String,
        movimentacaoId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String = "",
        palletDetails: PalletDetails = PalletDetails(),
        ownerUserId: String = currentUserId,
        preferredRuaId: String? = null,
        destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
        observacao: String = "",
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        val resolvedOwner = ownerUserId.ifBlank { currentUserId }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val sectorError = validarItemNoSetorDoRegistro(
                    registroDiarioId = registroDiarioId,
                    sku = sku,
                    produtoId = produtoId,
                    ownerUserId = resolvedOwner,
                )
                if (sectorError != null) {
                    _actionError.value = sectorError
                    return@launch
                }
                val result = repository.atualizarMovimentacao(
                    registroDiarioId = registroDiarioId,
                    movimentacaoId = movimentacaoId,
                    sku = sku,
                    descricao = descricao,
                    lote = lote,
                    quantidade = quantidade,
                    numeroPaletes = numeroPaletes,
                    produtoId = produtoId,
                    palletDetails = palletDetails,
                    ownerUserId = resolvedOwner,
                    preferredRuaId = preferredRuaId,
                    destinoSaida = destinoSaida,
                    observacao = observacao,
                )
                result.onSuccess {
                    onSuccess()
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível atualizar o lançamento."
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun excluirMovimentacao(
        registroDiarioId: String,
        movimentacaoId: String,
        ownerUserId: String = currentUserId,
    ) {
        viewModelScope.launch {
            _actionError.value = null
            repository.excluirMovimentacao(
                registroDiarioId = registroDiarioId,
                movimentacaoId = movimentacaoId,
                ownerUserId = ownerUserId.ifBlank { currentUserId },
            )
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível excluir o lançamento."
                }
        }
    }

    fun cadastrarProduto(
        sku: String,
        nomeItem: String,
        categoriaId: String = "",
        categoriaNome: String = "",
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        val trimmedSku = sku.trim()
        val trimmedNome = nomeItem.trim()
        val trimmedCatId = categoriaId.trim()
        val resolvedCatNome = if (trimmedCatId.isNotBlank() && categoriaNome.isBlank()) {
            categoriasDisponiveis.value.firstOrNull { it.id == trimmedCatId }?.nome.orEmpty()
        } else {
            categoriaNome.trim()
        }
        if ((trimmedCatId.isNotBlank() || resolvedCatNome.isNotBlank()) && !canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem definir categorias de produtos."
            return
        }
        if (trimmedSku.isBlank() || trimmedNome.isBlank()) {
            _actionError.value = "Informe o SKU e o Nome do Item."
            return
        }
        if (trimmedSku.length > TurnoLogLimits.MAX_SKU_LENGTH) {
            _actionError.value = "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
            return
        }
        if (trimmedNome.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH) {
            _actionError.value = "O Nome do Item deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
            return
        }
        if (produtosCatalogo.value.any { it.sku.trim().equals(trimmedSku, ignoreCase = true) }) {
            _actionError.value = "Já existe um produto cadastrado com o SKU $trimmedSku."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.cadastrarProduto(
                    sku = trimmedSku,
                    nomeItem = trimmedNome,
                    categoriaId = trimmedCatId,
                    categoriaNome = resolvedCatNome,
                )
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível cadastrar o produto."
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun atualizarProduto(
        produto: ProdutoCatalogo,
        novoSku: String,
        novoNomeItem: String,
        novaCategoriaId: String? = null,
        novaCategoriaNome: String? = null,
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        if (produto.id.isBlank()) {
            _actionError.value = "ID do produto inválido para edição."
            return
        }
        val trimmedSku = novoSku.trim()
        val trimmedNome = novoNomeItem.trim()
        if (trimmedSku.isBlank() || trimmedNome.isBlank()) {
            _actionError.value = "Informe o SKU e o Nome do Item."
            return
        }
        if (trimmedSku.length > TurnoLogLimits.MAX_SKU_LENGTH) {
            _actionError.value = "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
            return
        }
        if (trimmedNome.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH) {
            _actionError.value = "O Nome do Item deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
            return
        }
        if (produtosCatalogo.value.any {
                it.id != produto.id && it.sku.trim().equals(trimmedSku, ignoreCase = true)
            }
        ) {
            _actionError.value = "Já existe outro produto cadastrado com o SKU $trimmedSku."
            return
        }
        val effectiveCatId = if (canManageOtherAccounts.value) novaCategoriaId?.trim() else null
        val effectiveCatNome = if (canManageOtherAccounts.value) {
            when {
                effectiveCatId == null -> null
                effectiveCatId.isBlank() -> ""
                !novaCategoriaNome.isNullOrBlank() -> novaCategoriaNome.trim()
                else -> categoriasDisponiveis.value.firstOrNull { it.id == effectiveCatId }?.nome.orEmpty()
            }
        } else {
            null
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.atualizarProduto(
                    produto = produto,
                    novoSku = trimmedSku,
                    novoNomeItem = trimmedNome,
                    novaCategoriaId = effectiveCatId,
                    novaCategoriaNome = effectiveCatNome,
                )
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível atualizar o produto."
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun excluirProduto(produtoId: String) {
        viewModelScope.launch {
            _actionError.value = null
            repository.excluirProduto(produtoId)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível excluir o produto."
                }
        }
    }

    fun recarregarCategorias() {
        _categoriasLoadError.value = null
        _categoriasRetryTrigger.update { it + 1L }
    }

    fun cadastrarCategoria(
        nome: String,
        contaEstoqueCaixas: Boolean = false,
        onSuccess: () -> Unit = {},
    ) {
        if (!canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem criar categorias."
            return
        }
        val trimmed = nome.trim()
        if (trimmed.length < TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH) {
            _actionError.value = "Informe pelo menos ${TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH} caracteres para a categoria."
            return
        }
        if (trimmed.length > TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH) {
            _actionError.value = "A categoria deve ter no máximo ${TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH} caracteres."
            return
        }
        val exists = categoriasDisponiveis.value.any { normalizarTextoBusca(it.nome) == normalizarTextoBusca(trimmed) }
        if (exists) {
            _actionError.value = "Esta categoria já existe."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.cadastrarCategoria(trimmed, contaEstoqueCaixas)
                .onSuccess {
                    if (_categoriasLoadError.value != null) recarregarCategorias()
                    onSuccess()
                }
                .onFailure { err ->
                    _actionError.value = friendlyActionError(err, "Não foi possível criar a categoria.")
                }
        }
    }

    fun atualizarCategoria(
        categoriaId: String,
        novoNome: String,
        contaEstoqueCaixas: Boolean,
        onSuccess: () -> Unit = {},
    ) {
        if (!canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem editar categorias."
            return
        }
        val trimmed = novoNome.trim()
        if (trimmed.length < TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH) {
            _actionError.value = "Informe pelo menos ${TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH} caracteres para a categoria."
            return
        }
        if (trimmed.length > TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH) {
            _actionError.value = "A categoria deve ter no máximo ${TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH} caracteres."
            return
        }
        val exists = categoriasDisponiveis.value.any {
            it.id != categoriaId && normalizarTextoBusca(it.nome) == normalizarTextoBusca(trimmed)
        }
        if (exists) {
            _actionError.value = "Já existe outra categoria com este nome."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.atualizarCategoria(categoriaId, trimmed, contaEstoqueCaixas)
                .onSuccess { onSuccess() }
                .onFailure { err ->
                    _actionError.value = friendlyActionError(err, "Não foi possível atualizar a categoria.")
                }
        }
    }

    fun excluirCategoria(categoriaId: String) {
        if (!canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem excluir categorias."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.excluirCategoria(categoriaId)
                .onFailure { err ->
                    _actionError.value = friendlyActionError(err, "Não foi possível excluir a categoria.")
                }
        }
    }

    fun recarregarSetores() {
        _setoresLoadError.value = null
        _setoresRetryTrigger.update { it + 1L }
    }

    fun cadastrarSetor(
        nome: String,
        categoriasPermitidas: List<String> = emptyList(),
        onSuccess: () -> Unit = {},
    ) {
        if (!canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem cadastrar setores."
            return
        }
        val trimmed = nome.trim()
        if (trimmed.length < TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH) {
            _actionError.value = "Informe pelo menos ${TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH} caracteres para o setor."
            return
        }
        if (trimmed.length > TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            _actionError.value = "O setor deve ter no máximo ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
            return
        }
        val exists = setoresCustomizados.value.any { it.nome.trim().equals(trimmed, ignoreCase = true) }
        if (exists) {
            _actionError.value = "Este setor já está cadastrado."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.cadastrarSetor(trimmed, categoriasPermitidas)
                .onSuccess {
                    if (_setoresLoadError.value != null) {
                        recarregarSetores()
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val firestoreErr = unwrapFirestoreError(err) as? FirebaseFirestoreException
                    _actionError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        "Permissão negada no Firebase ao cadastrar o setor. Verifique sua conexão e conta autenticada."
                    } else {
                        err.localizedMessage ?: "Não foi possível cadastrar o setor."
                    }
                }
        }
    }

    fun atualizarSetor(
        setorId: String,
        novoNome: String,
        categoriasPermitidas: List<String>? = null,
        onSuccess: () -> Unit = {},
    ) {
        if (!canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem editar setores."
            return
        }
        val trimmed = novoNome.trim()
        if (trimmed.length < TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH) {
            _actionError.value = "Informe pelo menos ${TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH} caracteres para o setor."
            return
        }
        if (trimmed.length > TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            _actionError.value = "O setor deve ter no máximo ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
            return
        }
        val exists = setoresCustomizados.value.any {
            it.id != setorId && it.nome.trim().equals(trimmed, ignoreCase = true)
        }
        if (exists) {
            _actionError.value = "Já existe outro setor com este nome."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.atualizarSetor(setorId, trimmed, categoriasPermitidas)
                .onSuccess { onSuccess() }
                .onFailure { err ->
                    val firestoreErr = unwrapFirestoreError(err) as? FirebaseFirestoreException
                    _actionError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        "Permissão negada no Firebase ao atualizar o setor."
                    } else {
                        err.localizedMessage ?: "Não foi possível atualizar o setor."
                    }
                }
        }
    }

    fun excluirSetor(setorId: String) {
        if (!canManageOtherAccounts.value) {
            _actionError.value = "Somente contas DEV ou ADMIN podem remover setores."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.excluirSetor(setorId)
                .onFailure { err ->
                    val firestoreErr = unwrapFirestoreError(err) as? FirebaseFirestoreException
                    _actionError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        "Permissão negada no Firebase ao remover o setor."
                    } else {
                        err.localizedMessage ?: "Não foi possível remover o setor."
                    }
                }
        }
    }

    private suspend fun validarItemNoSetorDoRegistro(
        registroDiarioId: String,
        sku: String,
        produtoId: String,
        ownerUserId: String,
    ): String? {
        val loadedReg = (registrosResumoState.value as? UiState.Success)?.data
            ?.firstOrNull { it.registro.id == registroDiarioId }
            ?.registro
            ?: repository.getRegistroDiario(registroDiarioId, ownerUserId = ownerUserId).getOrNull()
        val setor = loadedReg?.setor?.trim().orEmpty()
        if (setor.isBlank()) return null
        return validarProdutoNoSetor(
            setor = setor,
            sku = sku,
            produtoId = produtoId,
            setoresCadastrados = setoresCustomizados.value,
            catalogoProdutos = produtosCatalogo.value,
            categorias = categoriasDisponiveis.value,
            estoqueCaixasPorSku = estoqueCaixasPorSku.value,
        )
    }

    private fun formatarMensagemEstoque(
        res: SaidaEstoqueResultado,
        sku: String,
    ): String? {
        if (res.quantidadeRetornada > 0L) {
            val ruaInfo = if (res.retornoRuaNome.isNotBlank()) " na ${res.retornoRuaNome}" else ""
            return "Retorno adicionado ao estoque de caixas: +${res.quantidadeRetornada} un$ruaInfo"
        }
        if (res.isCaixaItem && res.quantidadeSolicitada > 0L) {
            val ruasInfo = if (res.ruasAfetadas.isNotEmpty()) {
                " (${res.ruasAfetadas.joinToString(", ")})"
            } else {
                ""
            }
            return when {
                res.estoqueDisponivelAntes <= 0L ->
                    "Aviso: SKU ${sku.trim()} sem estoque disponível na aba Caixas (saída salva sem baixa)."
                res.quantidadeBaixada < res.quantidadeSolicitada ->
                    "Estoque insuficiente na aba Caixas: baixado ${res.quantidadeBaixada} de ${res.quantidadeSolicitada} un$ruasInfo."
                res.quantidadeBaixada > 0L ->
                    "Baixa automática no estoque de caixas: -${res.quantidadeBaixada} un$ruasInfo"
                else -> null
            }
        }
        if (res.quantidadeBaixada > 0L) {
            val ruasInfo = if (res.ruasAfetadas.isNotEmpty()) {
                " (${res.ruasAfetadas.joinToString(", ")})"
            } else {
                ""
            }
            return "Baixa automática no estoque de caixas: -${res.quantidadeBaixada} un$ruasInfo"
        }
        return null
    }

    fun atualizarCargoConta(
        targetUserId: String,
        novoCargo: CargoPermissao,
        fallbackNome: String = "",
        fallbackEmail: String = "",
        onSuccess: () -> Unit = {},
    ) {
        if (!isDev) {
            _actionError.value = "Somente a conta DEV pode alterar permissões."
            return
        }
        if (_updatingCargoUserId.value == targetUserId) return
        viewModelScope.launch {
            _actionError.value = null
            _updatingCargoUserId.value = targetUserId
            try {
                repository.atualizarCargoConta(
                    targetUserId = targetUserId,
                    novoCargo = novoCargo,
                    fallbackNome = fallbackNome,
                    fallbackEmail = fallbackEmail,
                )
                    .onSuccess { onSuccess() }
                    .onFailure { err ->
                        val firestoreErr = unwrapFirestoreError(err) as? FirebaseFirestoreException
                        _actionError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            "Permissão negada no banco de dados ao atualizar a tag. Confirme que está logado na conta DEV (${TurnoLogDefaults.DEV_EMAIL})."
                        } else {
                            err.localizedMessage ?: "Não foi possível atualizar a permissão."
                        }
                    }
            } finally {
                if (_updatingCargoUserId.value == targetUserId) {
                    _updatingCargoUserId.value = null
                }
            }
        }
    }

    fun verificarAutorizacaoConta() {
        if (isDev || _isAccessActionInProgress.value) return
        viewModelScope.launch {
            _actionError.value = null
            _isAccessActionInProgress.value = true
            try {
                repository.registrarContaConectada()
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível verificar o status da conta."
                    }
                _contaCheckDone.value = true
            } finally {
                _isAccessActionInProgress.value = false
            }
        }
    }

    fun solicitarAcessoNovamente() {
        if (isDev || _isAccessActionInProgress.value) return
        viewModelScope.launch {
            _actionError.value = null
            _isAccessActionInProgress.value = true
            try {
                repository.solicitarAcessoNovamente()
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível reenviar a solicitação."
                    }
            } finally {
                _isAccessActionInProgress.value = false
            }
        }
    }

    fun atualizarStatusAcessoConta(
        targetUserId: String,
        novoStatus: StatusAcessoConta,
        fallbackNome: String = "",
        fallbackEmail: String = "",
        onSuccess: (String) -> Unit = {},
    ) {
        if (!isDev) {
            _actionError.value = "Somente a conta DEV pode gerenciar acessos."
            return
        }
        if (_updatingCargoUserId.value == targetUserId) return
        viewModelScope.launch {
            _actionError.value = null
            _updatingCargoUserId.value = targetUserId
            try {
                repository.atualizarStatusAcessoConta(
                    targetUserId = targetUserId,
                    novoStatus = novoStatus,
                    fallbackNome = fallbackNome,
                    fallbackEmail = fallbackEmail,
                )
                    .onSuccess {
                        val nome = fallbackNome.ifBlank { fallbackEmail }.ifBlank { "Conta" }
                        val msg = when (novoStatus) {
                            StatusAcessoConta.AUTORIZADO -> "Acesso de $nome autorizado!"
                            StatusAcessoConta.RECUSADO -> "Solicitação de $nome recusada."
                            StatusAcessoConta.REVOGADO -> "Acesso de $nome restringido com segurança."
                            StatusAcessoConta.PENDENTE -> "Status de $nome voltou para pendente."
                        }
                        onSuccess(msg)
                    }
                    .onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Não foi possível atualizar o acesso."
                    }
            } finally {
                if (_updatingCargoUserId.value == targetUserId) {
                    _updatingCargoUserId.value = null
                }
            }
        }
    }

    fun exportarBackup(onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onResult(repository.exportarBackupJson())
        }
    }

    fun restaurarBackup(jsonString: String, onResult: (Result<BackupRestoreSummary>) -> Unit) {
        viewModelScope.launch {
            onResult(repository.importarBackupJson(jsonString))
        }
    }

    fun verificarAtualizacoes(silent: Boolean = false) {
        val repoSlug = _updateState.value.repoSlug.trim()
        if (repoSlug.isBlank()) {
            if (!silent) {
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        errorMessage = "Nenhum repositório do GitHub configurado para atualizações.",
                    )
                }
            }
            return
        }
        if (!isOnline.value) {
            if (!silent) {
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        errorMessage = "Sem conexão com a internet para verificar atualizações.",
                    )
                }
            }
            return
        }
        if (_updateState.value.isChecking) return

        viewModelScope.launch {
            _updateState.update { it.copy(isChecking = true, errorMessage = null) }
            val result = gitHubReleaseFetcher.fetchLatestRelease(repoSlug, currentAppVersion)
            result.onSuccess { release ->
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        latestRelease = release,
                        errorMessage = null,
                        lastCheckedAtMillis = System.currentTimeMillis(),
                    )
                }
                if (release.isUpdateAvailable) {
                    val dismissedTag = prefs?.getString(dismissedUpdateTagPrefKey, null)
                    if (!silent || dismissedTag != release.tagName) {
                        _showUpdatePromptDialog.value = true
                    }
                }
            }.onFailure { err ->
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        errorMessage = if (silent) {
                            null
                        } else {
                            err.localizedMessage ?: "Não foi possível verificar atualizações no GitHub."
                        },
                    )
                }
            }
        }
    }

    fun restaurarItemExcluido(
        item: ItemExcluidoUi,
        reaplicarEstoque: Boolean = true,
        onSuccess: (String) -> Unit = {},
    ) {
        if (!isDev) return
        viewModelScope.launch {
            _actionError.value = null
            repository.restaurarItemExcluido(item, reaplicarEstoque = reaplicarEstoque)
                .onSuccess { message ->
                    onSuccess(message)
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível restaurar o item."
                }
        }
    }

    fun reverterAlteracaoAuditoria(
        auditoria: RegistroAuditoria,
        onSuccess: (String) -> Unit = {},
    ) {
        if (!isDev) return
        viewModelScope.launch {
            _actionError.value = null
            repository.reverterAlteracaoAuditoria(auditoria)
                .onSuccess {
                    onSuccess("Alteração em \"${auditoria.titulo}\" revertida com sucesso!")
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível reverter a alteração."
                }
        }
    }

    fun salvarRepositorioGithub(repoInput: String, onSuccess: () -> Unit = {}) {
        if (!isDev) return
        val trimmed = repoInput.trim()
        val normalized = if (trimmed.isEmpty()) {
            ""
        } else {
            parseGitHubRepoSlug(trimmed)
        }
        if (trimmed.isNotEmpty() && normalized == null) {
            _updateState.update {
                it.copy(errorMessage = "Repositório inválido. Use usuario/repositorio ou a URL do GitHub.")
            }
            return
        }
        val slug = normalized.orEmpty()
        viewModelScope.launch {
            _actionError.value = null
            repository.salvarGithubRepoAtualizacao(slug)
                .onSuccess { savedSlug ->
                    apkDownloadJob?.cancel()
                    apkDownloadJob = null
                    _pendingApkInstall.value = null
                    _showUpdatePromptDialog.value = false
                    prefs?.edit()?.putString(githubRepoPrefKey, savedSlug)?.apply()
                    prefs?.edit()?.remove(dismissedUpdateTagPrefKey)?.apply()
                    _updateState.update {
                        it.copy(
                            repoSlug = savedSlug,
                            latestRelease = null,
                            errorMessage = null,
                            lastCheckedAtMillis = null,
                            downloadState = UpdateDownloadState.Idle,
                        )
                    }
                    if (savedSlug.isNotBlank()) {
                        verificarAtualizacoes(silent = false)
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _updateState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Erro ao salvar repositório.")
                    }
                }
        }
    }

    fun abrirDialogAtualizacao() {
        if (_updateState.value.hasUpdate) {
            _showUpdatePromptDialog.value = true
        }
    }

    fun dispensarDialogAtualizacao() {
        val tag = _updateState.value.latestRelease?.tagName
        if (!tag.isNullOrBlank()) {
            prefs?.edit()?.putString(dismissedUpdateTagPrefKey, tag)?.apply()
        }
        _showUpdatePromptDialog.value = false
    }

    fun baixarEInstalarAtualizacao() {
        val state = _updateState.value
        val release = state.latestRelease ?: return
        if (state.downloadState is UpdateDownloadState.Downloading) return

        val ready = state.downloadState as? UpdateDownloadState.ReadyToInstall
        if (ready != null) {
            val existingFile = File(ready.filePath)
            if (existingFile.exists() && existingFile.length() > 0L) {
                _pendingApkInstall.value = existingFile
                return
            }
        }

        val apkUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
        if (apkUrl == null) {
            _updateState.update {
                it.copy(
                    downloadState = UpdateDownloadState.Error(
                        "Nenhum arquivo .apk foi anexado neste lançamento do GitHub."
                    )
                )
            }
            return
        }

        val downloader = apkDownloader
        if (downloader == null) {
            _updateState.update {
                it.copy(downloadState = UpdateDownloadState.Error("Gerenciador de download indisponível."))
            }
            return
        }

        if (!isOnline.value) {
            _updateState.update {
                it.copy(
                    downloadState = UpdateDownloadState.Error(
                        "Sem conexão com a internet para baixar a atualização."
                    )
                )
            }
            return
        }

        val targetFileName = release.apkFileName?.takeIf { it.isNotBlank() }
            ?: "crusoe-foods-${release.versionLabel}.apk"

        apkDownloadJob?.cancel()
        apkDownloadJob = viewModelScope.launch {
            _updateState.update {
                it.copy(
                    downloadState = UpdateDownloadState.Downloading(
                        bytesDownloaded = 0L,
                        totalBytes = release.apkSizeBytes ?: -1L,
                    )
                )
            }
            val result = downloader.downloadApk(
                downloadUrl = apkUrl,
                fileName = targetFileName,
                expectedSizeBytes = release.apkSizeBytes,
                onProgress = { downloaded, total ->
                    _updateState.update { current ->
                        if (current.downloadState is UpdateDownloadState.Downloading) {
                            current.copy(
                                downloadState = UpdateDownloadState.Downloading(
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                )
                            )
                        } else {
                            current
                        }
                    }
                },
            )
            result.onSuccess { file ->
                _updateState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.ReadyToInstall(
                            filePath = file.absolutePath,
                            fileName = file.name,
                        )
                    )
                }
                _pendingApkInstall.value = file
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _updateState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.Error(
                            err.localizedMessage ?: "Não foi possível baixar a atualização."
                        )
                    )
                }
            }
        }
    }

    fun cancelarDownloadAtualizacao() {
        apkDownloadJob?.cancel()
        apkDownloadJob = null
        _updateState.update { it.copy(downloadState = UpdateDownloadState.Idle) }
    }

    fun consumirInstalacaoApk() {
        _pendingApkInstall.value = null
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun clearStockSyncMessage() {
        _stockSyncMessage.value = null
    }

    fun clearExportState() {
        _exportState.value = ExportUiState.Idle
    }

    fun clearEstoqueCaixasExportState() {
        _estoqueCaixasExportState.value = ExportUiState.Idle
    }

    fun transferirCaixaEntreRuas(
        origemRuaId: String,
        destinoRuaId: String,
        caixaId: String,
        onSuccess: (String) -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.transferirCaixaEntreRuas(
                    origemRuaId = origemRuaId,
                    destinoRuaId = destinoRuaId,
                    caixaId = caixaId,
                ).onSuccess { destinoNome ->
                    _stockSyncMessage.value = "Palete transferido para $destinoNome."
                    onSuccess(destinoNome)
                }.onFailure { err ->
                    _actionError.value = friendlyActionError(err, "Não foi possível transferir o palete.")
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun exportarRelatorioEstoqueCaixasExcel(
        context: Context,
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        targetContaUserId: String? = null,
        contaEscopoLabel: String? = null,
    ) {
        if (_estoqueCaixasExportState.value is ExportUiState.Exporting) return
        val ruasAtivas = (ruasResumoState.value as? UiState.Success)?.data
            ?.filter { !it.rua.excluido }
            .orEmpty()
        val regsAtivos = (registrosResumoState.value as? UiState.Success)?.data
            ?.filter { !it.registro.excluido }
        val activeRuaIds = ruasAtivas.map { it.rua.id }.toSet()
        val activeRegIds = regsAtivos?.map { it.registro.id }?.toSet()
        val activeMovKeys = regsAtivos?.flatMap { resumo ->
            resumo.activeMovimentacaoIds.map { "${resumo.registro.id}|$it" }
        }?.toSet()
        val movsVisiveis = filtrarMovimentacoesCaixasVisiveis(
            movimentacoes = movimentacoesCaixas.value,
            activeRuaIds = activeRuaIds,
            activeRegistroIds = activeRegIds,
            activeMovimentacaoKeys = activeMovKeys,
            currentUserId = currentUserId,
            registrosIncluemTodasContas = canManageOtherAccounts.value,
        )
        val movsFiltradas = filtrarMovimentacoesCaixas(
            movimentacoes = movsVisiveis,
            scope = scope,
            anchorIso = anchorDateIso,
            targetContaUserId = targetContaUserId,
        )
        val ruas = ruasAtivas
        _estoqueCaixasExportState.value = ExportUiState.Exporting
        viewModelScope.launch {
            try {
                val exportResult = ReportExporter.exportEstoqueCaixasExcelToDevice(
                    context = context,
                    scope = scope,
                    anchorDateIso = anchorDateIso,
                    ruasResumo = ruas,
                    movimentacoes = movsFiltradas,
                    contaEscopoLabel = contaEscopoLabel,
                )
                exportResult.onSuccess { exported ->
                    _estoqueCaixasExportState.value = ExportUiState.Success(exported)
                }.onFailure { err ->
                    _estoqueCaixasExportState.value = ExportUiState.Error(
                        err.localizedMessage ?: "Não foi possível gerar o relatório Excel do estoque."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estoqueCaixasExportState.value = ExportUiState.Error(
                    e.localizedMessage ?: "Erro ao exportar relatório de estoque."
                )
            }
        }
    }

    fun exportarRelatorioRegistroDiario(
        context: Context,
        registro: RegistroDiario,
        format: ExportFormat,
        movimentacoesCarregadas: List<Movimentacao>? = null,
    ) {
        if (_exportState.value is ExportUiState.Exporting) return
        if (registro.excluido) {
            _exportState.value = ExportUiState.Error("Este registro foi excluído e não pode ser exportado.")
            return
        }
        val resolvedOwner = registro.userId.ifBlank { currentUserId }
        _exportState.value = ExportUiState.Exporting
        viewModelScope.launch {
            try {
                val movsResult = if (movimentacoesCarregadas != null) {
                    Result.success(movimentacoesCarregadas.filter { !it.excluido })
                } else {
                    repository.getMovimentacoes(registro.id, ownerUserId = resolvedOwner)
                }
                val movs = movsResult.getOrElse { err ->
                    _exportState.value = ExportUiState.Error(
                        err.localizedMessage ?: "Não foi possível carregar os movimentos do dia."
                    )
                    return@launch
                }.filter { !it.excluido }
                val exportResult = ReportExporter.exportRegistroReportToDevice(
                    context = context,
                    registro = registro,
                    movimentacoes = movs,
                    format = format,
                )
                exportResult.onSuccess { exported ->
                    _exportState.value = ExportUiState.Success(exported)
                }.onFailure { err ->
                    _exportState.value = ExportUiState.Error(
                        err.localizedMessage ?: "Não foi possível gerar o arquivo de relatório."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _exportState.value = ExportUiState.Error(
                    e.localizedMessage ?: "Erro ao exportar relatório."
                )
            }
        }
    }

    fun exportarRelatorioConsolidadoExcel(
        context: Context,
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        registrosAlvo: List<RegistroDiarioResumo>,
        contaEscopoLabel: String? = null,
    ) {
        if (_exportState.value is ExportUiState.Exporting) return
        val registrosVisiveis = registrosAlvo.filter { !it.registro.excluido }
        if (registrosVisiveis.isEmpty()) {
            _exportState.value = ExportUiState.Error(
                "Nenhum registro encontrado para consolidar neste período."
            )
            return
        }
        val orderedRegistros = registrosVisiveis.sortedWith(
            compareBy<RegistroDiarioResumo> { it.registro.dataReferencia }
                .thenBy { it.registro.turno }
                .thenBy { it.registro.setor.trim().lowercase() }
        )
        _exportState.value = ExportUiState.Exporting
        viewModelScope.launch {
            try {
                val entries = coroutineScope {
                    orderedRegistros.map { resumo ->
                        async {
                            val reg = resumo.registro
                            val resolvedOwner = reg.userId.ifBlank { currentUserId }
                            val movs = repository.getMovimentacoes(
                                reg.id,
                                ownerUserId = resolvedOwner,
                            ).getOrElse { err ->
                                throw err
                            }.filter { !it.excluido }
                            ConsolidatedRegistroEntry(
                                registro = reg,
                                movimentacoes = movs,
                            )
                        }
                    }.awaitAll()
                }
                val exportResult = ReportExporter.exportConsolidatedExcelToDevice(
                    context = context,
                    scope = scope,
                    anchorDateIso = anchorDateIso,
                    entries = entries,
                    contaEscopoLabel = contaEscopoLabel,
                )
                exportResult.onSuccess { exported ->
                    _exportState.value = ExportUiState.Success(exported)
                }.onFailure { err ->
                    _exportState.value = ExportUiState.Error(
                        err.localizedMessage ?: "Não foi possível gerar a planilha consolidada."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _exportState.value = ExportUiState.Error(
                    e.localizedMessage ?: "Erro ao gerar exportação consolidada."
                )
            }
        }
    }

    private fun friendlyActionError(err: Throwable, fallback: String): String {
        if (err is com.example.data.repository.DuplicatePalletException) {
            return err.localizedMessage ?: DUPLICATE_PALLET_MESSAGE
        }
        val unwrapped = unwrapFirestoreError(err)
        if (unwrapped is FirebaseFirestoreException) {
            return when (unwrapped.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Sem permissão para concluir esta ação."
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Conexão instável no momento. Os dados locais continuam salvos."
                else -> fallback
            }
        }
        if (unwrapped is java.util.concurrent.TimeoutException) {
            return "A conexão demorou para responder, mas seus dados locais foram preservados."
        }
        val rawMsg = err.localizedMessage?.trim().orEmpty()
        if (rawMsg.isBlank() ||
            rawMsg.contains("users/", ignoreCase = true) ||
            rawMsg.contains("Timeout", ignoreCase = true) ||
            rawMsg.contains("Exception", ignoreCase = true)
        ) {
            return fallback
        }
        return rawMsg
    }

    private fun unwrapFirestoreError(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private companion object {
        const val TAG = "TurnoLogVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val DUPLICATE_PALLET_MESSAGE =
            "Este produto já está registrado neste registro (descrição, lote e nº de ordem iguais)."
    }
}
