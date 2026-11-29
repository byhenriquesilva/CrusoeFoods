package com.example.ui.viewmodel

import android.content.SharedPreferences
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ContaConectada
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.DeletedRegistroSnapshot
import com.example.data.model.FiltroRegistros
import com.example.data.model.Movimentacao
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.SetorCadastrado
import com.example.data.model.SkuAgrupado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.BuildConfig
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.model.construirResumoContasConectadas
import com.example.data.model.deslocarDataPorPeriodo
import com.example.data.repository.BackupRestoreSummary
import com.example.data.repository.TurnoLogRepository
import com.example.data.update.ApkDownloader
import com.example.data.update.DefaultGitHubReleaseFetcher
import com.example.data.update.GitHubReleaseFetcher
import com.example.data.update.UpdateCheckUiState
import com.example.data.update.UpdateDownloadState
import com.example.data.update.parseGitHubRepoSlug
import com.example.ui.components.todayIsoDate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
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
) : ViewModel() {

    val isAdmin: Boolean = TurnoLogDefaults.isAdminEmail(currentUserEmail)

    private val periodoPrefKey = "periodo_visualizacao_$currentUserId"
    private val githubRepoPrefKey = "github_update_repo_global"
    private val dismissedUpdateTagPrefKey = "dismissed_update_tag_$currentUserId"

    private val contasConectadasDocs: StateFlow<List<ContaConectada>> =
        if (isAdmin) {
            repository.observeContasConectadas()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing contas conectadas", root)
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

    val registrosResumoState: StateFlow<UiState<List<RegistroDiarioResumo>>> =
        combine(
            repository.observeRegistrosComResumo(currentUserId, includeAllAccounts = isAdmin),
            contasConectadasDocs,
        ) { resumos, contas ->
            val resolved: List<RegistroDiarioResumo> = if (!isAdmin || contas.isEmpty()) {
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
        combine(contasConectadasDocs, registrosResumoState) { contas, state ->
            if (!isAdmin) {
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
            repository.observeProdutos(currentUserId),
            contasConectadasDocs,
        ) { produtos, contas ->
            if (!isAdmin || contas.isEmpty()) {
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

    val setoresCustomizados: StateFlow<List<SetorCadastrado>> =
        repository.observeSetores(currentUserId)
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing setores", root)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val todosSetoresDisponiveis: StateFlow<List<String>> =
        setoresCustomizados
            .map { custom ->
                (TurnoLogDefaults.setoresPadrao + custom.map { it.nome })
                    .distinctBy { it.trim().lowercase() }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = TurnoLogDefaults.setoresPadrao,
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

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    val isOnline: StateFlow<Boolean> = isOnlineFlow
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true,
        )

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
            repoSlug = prefs?.getString(githubRepoPrefKey, null).orEmpty(),
            currentVersion = currentAppVersion,
        )
    )
    val updateState: StateFlow<UpdateCheckUiState> = _updateState.asStateFlow()

    private val _showUpdatePromptDialog = MutableStateFlow(false)
    val showUpdatePromptDialog: StateFlow<Boolean> = _showUpdatePromptDialog.asStateFlow()

    private val _pendingApkInstall = MutableStateFlow<File?>(null)
    val pendingApkInstall: StateFlow<File?> = _pendingApkInstall.asStateFlow()

    private var apkDownloadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.registrarContaConectada()
            repository.migrarProdutosLocaisParaGlobal()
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
                        val previousSlug = _updateState.value.repoSlug
                        if (remoteSlug != previousSlug) {
                            prefs?.edit()?.putString(githubRepoPrefKey, remoteSlug)?.apply()
                            _updateState.update {
                                it.copy(
                                    repoSlug = remoteSlug,
                                    latestRelease = if (remoteSlug.isBlank()) null else it.latestRelease,
                                    errorMessage = null,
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

    fun criarRegistroDiario(
        dataReferencia: String,
        turno: String,
        setor: String,
        salvarSetorSeNovo: Boolean,
        onCreated: (String) -> Unit,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val trimmedSetor = setor.trim()
                if (salvarSetorSeNovo && trimmedSetor.length >= 2) {
                    val alreadyExists = todosSetoresDisponiveis.value.any {
                        it.trim().equals(trimmedSetor, ignoreCase = true)
                    }
                    if (!alreadyExists) {
                        repository.cadastrarSetor(trimmedSetor)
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
        ownerUserId: String = currentUserId,
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val trimmedSetor = setor.trim()
                if (salvarSetorSeNovo && trimmedSetor.length >= 2) {
                    val alreadyExists = todosSetoresDisponiveis.value.any {
                        it.trim().equals(trimmedSetor, ignoreCase = true)
                    }
                    if (!alreadyExists) {
                        repository.cadastrarSetor(trimmedSetor)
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

    fun adicionarMovimentacao(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String = "",
        ownerUserId: String = currentUserId,
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val result = repository.adicionarMovimentacao(
                    registroDiarioId = registroDiarioId,
                    tipo = tipo,
                    sku = sku,
                    descricao = descricao,
                    lote = lote,
                    quantidade = quantidade,
                    numeroPaletes = numeroPaletes,
                    produtoId = produtoId,
                    ownerUserId = ownerUserId.ifBlank { currentUserId },
                )
                result.onSuccess {
                    onSuccess()
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível salvar o lançamento."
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
        ownerUserId: String = currentUserId,
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                val result = repository.atualizarMovimentacao(
                    registroDiarioId = registroDiarioId,
                    movimentacaoId = movimentacaoId,
                    sku = sku,
                    descricao = descricao,
                    lote = lote,
                    quantidade = quantidade,
                    numeroPaletes = numeroPaletes,
                    produtoId = produtoId,
                    ownerUserId = ownerUserId.ifBlank { currentUserId },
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

    fun cadastrarProduto(sku: String, nomeItem: String, onSuccess: () -> Unit) {
        if (_isSubmitting.value) return
        val trimmedSku = sku.trim()
        val trimmedNome = nomeItem.trim()
        if (trimmedSku.isBlank() || trimmedNome.isBlank()) {
            _actionError.value = "Informe o SKU e o Nome do Item."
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
                repository.cadastrarProduto(trimmedSku, trimmedNome)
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
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        val trimmedSku = novoSku.trim()
        val trimmedNome = novoNomeItem.trim()
        if (trimmedSku.isBlank() || trimmedNome.isBlank()) {
            _actionError.value = "Informe o SKU e o Nome do Item."
            return
        }
        if (produtosCatalogo.value.any {
                it.id != produto.id && it.sku.trim().equals(trimmedSku, ignoreCase = true)
            }
        ) {
            _actionError.value = "Já existe outro produto cadastrado com o SKU $trimmedSku."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            try {
                repository.atualizarProduto(produto, trimmedSku, trimmedNome)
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

    fun cadastrarSetor(nome: String, onSuccess: () -> Unit = {}) {
        val trimmed = nome.trim()
        if (trimmed.length < 2) {
            _actionError.value = "Informe pelo menos 2 caracteres para o setor."
            return
        }
        val exists = todosSetoresDisponiveis.value.any { it.trim().equals(trimmed, ignoreCase = true) }
        if (exists) {
            _actionError.value = "Este setor já está cadastrado."
            return
        }
        viewModelScope.launch {
            _actionError.value = null
            repository.cadastrarSetor(trimmed)
                .onSuccess { onSuccess() }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível cadastrar o setor."
                }
        }
    }

    fun excluirSetor(setorId: String) {
        viewModelScope.launch {
            _actionError.value = null
            repository.excluirSetor(setorId)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Não foi possível remover o setor."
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

    fun salvarRepositorioGithub(repoInput: String, onSuccess: () -> Unit = {}) {
        if (!isAdmin) return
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
                    prefs?.edit()?.putString(githubRepoPrefKey, savedSlug)?.apply()
                    prefs?.edit()?.remove(dismissedUpdateTagPrefKey)?.apply()
                    _updateState.update {
                        it.copy(
                            repoSlug = savedSlug,
                            latestRelease = null,
                            errorMessage = null,
                            lastCheckedAtMillis = null,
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
    }
}
