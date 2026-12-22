package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.FiltroStatusVaga
import com.example.data.model.ModoDensidadeWms
import com.example.data.model.ModuloWms
import com.example.data.model.MovimentacaoWms
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.PortaPaleteFormInput
import com.example.data.model.ResultadoBuscaWms
import com.example.data.model.ResumoOcupacaoWms
import com.example.data.model.VagaPortaPalete
import com.example.data.model.calcularResumoOcupacao
import com.example.data.repository.PortaPaleteConflictException
import com.example.data.repository.PortaPaleteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class RotulosWmsViewModel(
    private val repository: PortaPaleteRepository,
) : ViewModel() {

    val modulo: ModuloWms
        get() = repository.modulo

    private val _selectedPortaPaleteId = MutableStateFlow<String?>(null)
    val selectedPortaPaleteId: StateFlow<String?> = _selectedPortaPaleteId.asStateFlow()

    private val _filtroStatus = MutableStateFlow(FiltroStatusVaga.TODOS)
    val filtroStatus: StateFlow<FiltroStatusVaga> = _filtroStatus.asStateFlow()

    private val _modoDensidade = MutableStateFlow(ModoDensidadeWms.COMPACTO)
    val modoDensidade: StateFlow<ModoDensidadeWms> = _modoDensidade.asStateFlow()

    private val _selectedVagaEndereco = MutableStateFlow<String?>(null)
    val selectedVagaEndereco: StateFlow<String?> = _selectedVagaEndereco.asStateFlow()

    private val _pendingScrollColumnY = MutableStateFlow<Int?>(null)
    val pendingScrollColumnY: StateFlow<Int?> = _pendingScrollColumnY.asStateFlow()

    private val _pendingOpenVagaEndereco = MutableStateFlow<String?>(null)
    val pendingOpenVagaEndereco: StateFlow<String?> = _pendingOpenVagaEndereco.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ResultadoBuscaWms>>(emptyList())
    val searchResults: StateFlow<List<ResultadoBuscaWms>> = _searchResults.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _conflictAddresses = MutableStateFlow<List<String>>(emptyList())
    val conflictAddresses: StateFlow<List<String>> = _conflictAddresses.asStateFlow()

    private val _transferDestinoVagas = MutableStateFlow<List<VagaPortaPalete>>(emptyList())
    val transferDestinoVagas: StateFlow<List<VagaPortaPalete>> = _transferDestinoVagas.asStateFlow()

    private val _isLoadingTransferVagas = MutableStateFlow(false)
    val isLoadingTransferVagas: StateFlow<Boolean> = _isLoadingTransferVagas.asStateFlow()

    val portaPaletesState: StateFlow<UiState<List<PortaPaleteEstrutura>>> =
        repository.observePortaPaletes()
            .onEach { list ->
                val current = _selectedPortaPaleteId.value
                if (current == null || list.none { it.id == current }) {
                    _selectedPortaPaleteId.value = list.firstOrNull()?.id
                }
            }
            .map<List<PortaPaleteEstrutura>, UiState<List<PortaPaleteEstrutura>>> { UiState.Success(it) }
            .catch { error ->
                Log.w(TAG, "Error observing porta_paletes", error)
                emit(UiState.Error(error.message ?: "Erro ao carregar porta-paletes."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = UiState.Loading,
            )

    val selectedPortaPalete: StateFlow<PortaPaleteEstrutura?> =
        combine(portaPaletesState, _selectedPortaPaleteId) { state, selectedId ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val vagasState: StateFlow<UiState<List<VagaPortaPalete>>> =
        selectedPortaPalete
            .map { it?.id }
            .distinctUntilChanged()
            .flatMapLatest { ppId ->
                if (ppId.isNullOrBlank()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeVagas(ppId)
                        .map<List<VagaPortaPalete>, UiState<List<VagaPortaPalete>>> { UiState.Success(it) }
                        .catch { error ->
                            Log.w(TAG, "Error observing vagas for $ppId", error)
                            emit(UiState.Error(error.message ?: "Erro ao carregar vagas."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = UiState.Loading,
            )

    val resumoOcupacao: StateFlow<ResumoOcupacaoWms> =
        combine(selectedPortaPalete, vagasState) { estrutura, vState ->
            val vagas = (vState as? UiState.Success)?.data.orEmpty()
            calcularResumoOcupacao(estrutura, vagas)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ResumoOcupacaoWms(),
        )

    val movimentacoesWms: StateFlow<List<MovimentacaoWms>> =
        combine(
            repository.observeMovimentacoesWms(),
            portaPaletesState,
        ) { movs, racksState ->
            val racks = (racksState as? UiState.Success)?.data ?: return@combine emptyList()
            val activeIds = racks.map { it.id }.toSet()
            movs.filter { mov ->
                val orig = mov.portaPaleteOrigemId.trim()
                val dest = mov.portaPaleteDestinoId.trim()
                when {
                    orig.isNotBlank() && dest.isNotBlank() -> orig in activeIds || dest in activeIds
                    dest.isNotBlank() -> dest in activeIds
                    orig.isNotBlank() -> orig in activeIds
                    else -> activeIds.isNotEmpty()
                }
            }
        }
            .catch { error ->
                Log.w(TAG, "Error observing movimentacoes_wms", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    init {
        viewModelScope.launch {
            _searchQuery
                .debounce(260)
                .distinctUntilChanged()
                .collect { raw ->
                    val q = raw.trim()
                    if (q.isEmpty()) {
                        _searchResults.value = emptyList()
                        _isSearching.value = false
                        return@collect
                    }
                    val estruturas = (portaPaletesState.value as? UiState.Success)?.data.orEmpty()
                    if (estruturas.isEmpty()) {
                        _searchResults.value = emptyList()
                        return@collect
                    }
                    _isSearching.value = true
                    _searchResults.value = repository.buscarEmTodosPortaPaletes(q, estruturas)
                    _isSearching.value = false
                }
        }
    }

    fun selectPortaPalete(ppId: String) {
        if (_selectedPortaPaleteId.value != ppId) {
            _selectedPortaPaleteId.value = ppId
            _selectedVagaEndereco.value = null
            _filtroStatus.value = FiltroStatusVaga.TODOS
        }
    }

    fun setFiltroStatus(filtro: FiltroStatusVaga) {
        _filtroStatus.value = if (_filtroStatus.value == filtro && filtro != FiltroStatusVaga.TODOS) {
            FiltroStatusVaga.TODOS
        } else {
            filtro
        }
    }

    fun setModoDensidade(modo: ModoDensidadeWms) {
        _modoDensidade.value = modo
    }

    fun focarColunaNoModo(colunaY: Int, modo: ModoDensidadeWms) {
        _modoDensidade.value = modo
        _pendingScrollColumnY.value = colunaY
    }

    fun setSelectedVagaEndereco(endereco: String?) {
        _selectedVagaEndereco.value = endereco
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _isSearching.value = false
    }

    fun onSelectSearchResult(result: ResultadoBuscaWms) {
        _selectedPortaPaleteId.value = result.portaPalete.id
        _filtroStatus.value = FiltroStatusVaga.TODOS
        _selectedVagaEndereco.value = result.vaga.resolvedEnderecoCompleto
        _pendingScrollColumnY.value = result.vaga.colunaY
        _pendingOpenVagaEndereco.value = result.vaga.resolvedEnderecoCompleto
        _searchQuery.value = ""
        _searchResults.value = emptyList()
    }

    fun consumePendingScrollColumnY() {
        _pendingScrollColumnY.value = null
    }

    fun consumePendingOpenVagaEndereco() {
        _pendingOpenVagaEndereco.value = null
    }

    fun clearFeedback() {
        _actionError.value = null
        _actionMessage.value = null
        _conflictAddresses.value = emptyList()
    }

    fun clearError() {
        _actionError.value = null
        _conflictAddresses.value = emptyList()
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun carregarVagasLivresDestino(ppId: String) {
        viewModelScope.launch {
            _isLoadingTransferVagas.value = true
            _transferDestinoVagas.value = repository.listarVagasLivresDePortaPalete(ppId)
            _isLoadingTransferVagas.value = false
        }
    }

    fun criarPortaPalete(
        input: PortaPaleteFormInput,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            _conflictAddresses.value = emptyList()
            val result = repository.criarPortaPalete(input)
            _isSubmitting.value = false
            result.onSuccess { criada ->
                _selectedPortaPaleteId.value = criada.id
                _actionMessage.value = "${criada.displayCurto} criado com ${criada.totalVagas} vagas."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Não foi possível criar o porta-palete."
                if (err is PortaPaleteConflictException) {
                    _conflictAddresses.value = err.enderecosBloqueados
                }
            }
        }
    }

    fun editarPortaPalete(
        atual: PortaPaleteEstrutura,
        input: PortaPaleteFormInput,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            _conflictAddresses.value = emptyList()
            val result = repository.editarPortaPalete(atual, input)
            _isSubmitting.value = false
            result.onSuccess {
                _actionMessage.value = "Porta-palete atualizado com sucesso."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Não foi possível atualizar o porta-palete."
                if (err is PortaPaleteConflictException) {
                    _conflictAddresses.value = err.enderecosBloqueados
                }
            }
        }
    }

    fun duplicarPortaPalete(origem: PortaPaleteEstrutura) {
        val todos = (portaPaletesState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val result = repository.duplicarPortaPalete(origem, todos)
            _isSubmitting.value = false
            result.onSuccess { copia ->
                _selectedPortaPaleteId.value = copia.id
                _actionMessage.value = "${copia.displayCurto} criado como cópia."
            }.onFailure { err ->
                _actionError.value = err.message ?: "Não foi possível duplicar o porta-palete."
            }
        }
    }

    fun excluirPortaPalete(
        estrutura: PortaPaleteEstrutura,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            _conflictAddresses.value = emptyList()
            val result = repository.excluirPortaPalete(estrutura)
            _isSubmitting.value = false
            result.onSuccess {
                _selectedVagaEndereco.value = null
                _actionMessage.value = "${estrutura.displayCurto} removido."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Não foi possível excluir o porta-palete."
                if (err is PortaPaleteConflictException) {
                    _conflictAddresses.value = err.enderecosBloqueados
                }
            }
        }
    }

    fun adicionarProdutoNaVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        produtoNome: String,
        sku: String,
        quantidade: Double,
        unidade: String,
        lote: String,
        validade: String,
        dataEntrada: String,
        observacao: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val result = repository.adicionarProdutoNaVaga(
                portaPaleteId = portaPaleteId,
                vaga = vaga,
                produtoNome = produtoNome,
                sku = sku,
                quantidade = quantidade,
                unidade = unidade,
                lote = lote,
                validade = validade,
                dataEntrada = dataEntrada,
                observacao = observacao,
            )
            _isSubmitting.value = false
            result.onSuccess {
                _actionMessage.value = "Produto adicionado em ${vaga.resolvedEnderecoCompleto}."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Erro ao adicionar produto."
            }
        }
    }

    fun registrarSaidaDaVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        quantidadeSaida: Double,
        observacao: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val result = repository.registrarSaidaDaVaga(
                portaPaleteId = portaPaleteId,
                vaga = vaga,
                quantidadeSaida = quantidadeSaida,
                observacao = observacao,
            )
            _isSubmitting.value = false
            result.onSuccess {
                _actionMessage.value = "Saída registrada de ${vaga.resolvedEnderecoCompleto}."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Erro ao registrar saída."
            }
        }
    }

    fun ajustarSaldoVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        novaQuantidade: Double,
        novaUnidade: String,
        novoLote: String,
        novaValidade: String,
        novaObservacao: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val result = repository.ajustarSaldoVaga(
                portaPaleteId = portaPaleteId,
                vaga = vaga,
                novaQuantidade = novaQuantidade,
                novaUnidade = novaUnidade,
                novoLote = novoLote,
                novaValidade = novaValidade,
                novaObservacao = novaObservacao,
            )
            _isSubmitting.value = false
            result.onSuccess {
                _actionMessage.value = "Saldo atualizado em ${vaga.resolvedEnderecoCompleto}."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Erro ao ajustar saldo."
            }
        }
    }

    fun transferirEntreVagas(
        ppOrigemId: String,
        vagaOrigem: VagaPortaPalete,
        ppDestinoId: String,
        vagaDestino: VagaPortaPalete,
        observacao: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val result = repository.transferirEntreVagas(
                ppOrigemId = ppOrigemId,
                vagaOrigem = vagaOrigem,
                ppDestinoId = ppDestinoId,
                vagaDestino = vagaDestino,
                observacao = observacao,
            )
            _isSubmitting.value = false
            result.onSuccess {
                _selectedPortaPaleteId.value = ppDestinoId
                _filtroStatus.value = FiltroStatusVaga.TODOS
                _selectedVagaEndereco.value = vagaDestino.resolvedEnderecoCompleto
                _pendingScrollColumnY.value = vagaDestino.colunaY
                _actionMessage.value = "Transferido para ${vagaDestino.resolvedEnderecoCompleto}."
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Erro ao transferir produto."
            }
        }
    }

    fun alterarBloqueioVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        bloquear: Boolean,
        motivo: String = "",
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val result = repository.alterarBloqueioVaga(
                portaPaleteId = portaPaleteId,
                vaga = vaga,
                bloquear = bloquear,
                motivo = motivo,
            )
            _isSubmitting.value = false
            result.onSuccess {
                _actionMessage.value = if (bloquear) {
                    "Vaga ${vaga.resolvedEnderecoCompleto} bloqueada."
                } else {
                    "Vaga ${vaga.resolvedEnderecoCompleto} desbloqueada."
                }
                onSuccess()
            }.onFailure { err ->
                _actionError.value = err.message ?: "Erro ao atualizar bloqueio da vaga."
            }
        }
    }

    private companion object {
        const val TAG = "RotulosWmsViewModel"
    }
}
