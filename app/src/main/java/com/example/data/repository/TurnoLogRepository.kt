package com.example.data.repository

import android.content.Context
import com.crusoefoods.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AcaoAuditoria
import com.example.data.model.AuditoriaServidor
import com.example.data.model.BaixaEstoqueItemPlano
import com.example.data.model.CaixaEstoque
import com.example.data.model.CargoPermissao
import com.example.data.model.CategoriaItem
import com.example.data.model.ContaConectada
import com.example.data.model.DeletedRegistroSnapshot
import com.example.data.model.DestinoSaida
import com.example.data.model.EntidadeAuditoria
import com.example.data.model.ItemExcluidoUi
import com.example.data.model.Movimentacao
import com.example.data.model.MovimentacaoCaixa
import com.example.data.model.PalletDetails
import com.example.data.model.PlanoBaixaEstoque
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroAuditoria
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.RuaEstoque
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.SaidaEstoqueResultado
import com.example.data.model.SetorCadastrado
import com.example.data.model.StatusAcessoConta
import com.example.data.model.StatusCaixa
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TipoMovimentacaoCaixa
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.buildCaixaBaseDocumentId
import com.example.data.model.buildCategoriaBaseDocumentId
import com.example.data.model.buildDefaultSetorDocumentId
import com.example.data.model.buildMovimentacaoReadableBaseId
import com.example.data.model.buildPalletUniqueDocumentId
import com.example.data.model.buildProdutoBaseDocumentId
import com.example.data.model.buildRegistroBaseDocumentId
import com.example.data.model.buildRuaBaseDocumentId
import com.example.data.model.buildSetorBaseDocumentId
import com.example.data.model.calcularEstoqueCaixasPorSku
import com.example.data.model.calcularPlanoBaixaEstoqueCaixas
import com.example.data.model.construirRuaEstoqueResumo
import com.example.data.model.isReadableCategoriaDocumentId
import com.example.data.model.isReadableMovimentacaoDocumentId
import com.example.data.model.isReadableProdutoDocumentId
import com.example.data.model.isReadableRegistroDocumentId
import com.example.data.model.isReadableSetorDocumentId
import com.example.data.model.isValidIsoDate
import com.example.data.model.mesclarCategoriasDisponiveis
import com.example.data.model.normalizarTextoBusca
import com.example.data.model.resolveNextUniqueDocId
import com.example.data.model.resolverCategoriaDoProduto
import com.example.data.sync.isDeviceOnline
import com.example.data.update.AtualizacaoConfig
import com.example.data.update.parseGitHubRepoSlug
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

private const val SERVER_ACK_TIMEOUT_MS = 2500L
private const val SERVER_PREF_TIMEOUT_MS = 8000L
private const val SYNC_WAIT_TIMEOUT_MS = 8000L

data class BackupRestoreSummary(
    val registrosRestaurados: Int,
    val movimentacoesRestauradas: Int,
    val produtosRestaurados: Int,
    val setoresRestaurados: Int,
    val ruasRestauradas: Int = 0,
    val caixasRestauradas: Int = 0,
    val categoriasRestauradas: Int = 0,
)

data class ReadableIdsMigrationSummary(
    val setoresMigrados: Int = 0,
    val produtosMigrados: Int = 0,
    val registrosMigrados: Int = 0,
    val movimentacoesMigradas: Int = 0,
)

class DuplicatePalletException(
    message: String = "Este produto já está registrado neste registro (SSCC ou descrição, lote e nº de ordem iguais).",
) : IllegalStateException(message)

class TurnoLogRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val isOnlineProvider: () -> Boolean = { true },
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        isOnlineProvider = { isDeviceOnline(context.applicationContext) },
    )

    private val _pendingSyncPathsByScope = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    private val nextPendingScopeSeq = AtomicInteger(0)
    private val reservedIdsLock = Any()
    private val reservedDocIdsByCollectionPath = mutableMapOf<String, MutableSet<String>>()

    val pendingSyncCount: Flow<Int> = _pendingSyncPathsByScope
        .map { scopes ->
            scopes.values.asSequence().flatten().distinct().count()
        }
        .distinctUntilChanged()

    private suspend fun resolveUniqueReadableDocId(
        collectionRef: CollectionReference,
        baseId: String,
        knownExistingIds: Set<String>? = null,
    ): String = resolveUniqueReadableDocIds(
        collectionRef = collectionRef,
        baseId = baseId,
        count = 1,
        knownExistingIds = knownExistingIds,
    ).first()

    private suspend fun resolveUniqueReadableDocIds(
        collectionRef: CollectionReference,
        baseId: String,
        count: Int,
        knownExistingIds: Set<String>? = null,
    ): List<String> {
        val safeCount = count.coerceAtLeast(1)
        val existing = knownExistingIds ?: runCatching {
            getQuerySnapshotOfflineSafe(collectionRef).documents.map { it.id }.toSet()
        }.getOrDefault(emptySet())

        return synchronized(reservedIdsLock) {
            val reserved = reservedDocIdsByCollectionPath.getOrPut(collectionRef.path) { mutableSetOf() }
            reserved.addAll(existing)
            List(safeCount) {
                resolveNextUniqueDocId(baseId, reserved)
            }
        }
    }

    private fun releaseReservedDocId(collectionPath: String, docId: String) {
        synchronized(reservedIdsLock) {
            reservedDocIdsByCollectionPath[collectionPath]?.remove(docId)
        }
    }

    private fun updatePendingPaths(scopeKey: String, snapshot: QuerySnapshot) {
        val pendingPaths = snapshot.documents
            .asSequence()
            .filter { it.metadata.hasPendingWrites() }
            .map { it.reference.path }
            .toSet()
        _pendingSyncPathsByScope.update { current ->
            if (pendingPaths.isEmpty()) {
                if (current.containsKey(scopeKey)) current - scopeKey else current
            } else {
                current + (scopeKey to pendingPaths)
            }
        }
    }

    private fun clearPendingScope(scopeKey: String) {
        _pendingSyncPathsByScope.update { current ->
            if (current.containsKey(scopeKey)) current - scopeKey else current
        }
    }

    private fun clearPendingScopesWithPrefix(prefix: String) {
        _pendingSyncPathsByScope.update { current ->
            val keysToRemove = current.keys.filter { it.startsWith(prefix) }
            if (keysToRemove.isEmpty()) current else current - keysToRemove.toSet()
        }
    }

    private suspend fun commitWriteOfflineSafe(
        task: Task<Void>,
        opType: OperationType,
        path: String,
    ) {
        if (!isOnlineProvider()) {
            return
        }
        try {
            withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) {
                task.await()
            } ?: return
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                return
            }
            handleFirestoreError(e, opType, path, auth)
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, path, auth)
            throw e
        }
    }

    private suspend fun getQuerySnapshotOfflineSafe(query: Query): QuerySnapshot {
        if (!isOnlineProvider()) {
            return query.get(Source.CACHE).await()
        }
        return try {
            withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) {
                query.get(Source.DEFAULT).await()
            } ?: query.get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                query.get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    private suspend fun getDocumentOfflineSafe(docRef: DocumentReference): DocumentSnapshot {
        if (!isOnlineProvider()) {
            return docRef.get(Source.CACHE).await()
        }
        return try {
            withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) {
                docRef.get(Source.DEFAULT).await()
            } ?: docRef.get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                docRef.get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    private suspend fun getQuerySnapshotServerPreferred(query: Query): QuerySnapshot {
        if (!isOnlineProvider()) {
            return query.get(Source.CACHE).await()
        }
        return try {
            withTimeoutOrNull(SERVER_PREF_TIMEOUT_MS) {
                query.get(Source.DEFAULT).await()
            } ?: query.get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                query.get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    private suspend fun getDocumentServerPreferred(docRef: DocumentReference): DocumentSnapshot {
        if (!isOnlineProvider()) {
            return docRef.get(Source.CACHE).await()
        }
        return try {
            withTimeoutOrNull(SERVER_PREF_TIMEOUT_MS) {
                docRef.get(Source.DEFAULT).await()
            } ?: docRef.get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                docRef.get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    private suspend fun commitWriteOnlineConfirmed(
        task: Task<Void>,
        opType: OperationType,
        path: String,
    ) {
        try {
            val completed = withTimeoutOrNull(SERVER_PREF_TIMEOUT_MS) {
                task.await()
                true
            } ?: false
            if (!completed) {
                throw TimeoutException("Tempo esgotado aguardando confirmação do servidor para $path.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, path, auth)
            throw e
        }
    }

    suspend fun sincronizarPendencias(): Result<Unit> = try {
        db.enableNetwork().await()
        withTimeoutOrNull(SYNC_WAIT_TIMEOUT_MS) {
            db.waitForPendingWrites().await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun isCurrentUserDev(): Boolean =
        TurnoLogDefaults.isDevEmail(auth.currentUser?.email)

    private suspend fun isCurrentUserAdminOrDev(): Boolean {
        if (isCurrentUserDev()) return true
        val uid = auth.currentUser?.uid ?: return false
        return try {
            val docRef = db.collection("contas_conectadas").document(uid)
            val snap = getDocumentOfflineSafe(docRef)
            snap.exists() && CargoPermissao.fromCode(snap.getString("cargo")) == CargoPermissao.ADMIN
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveCurrentUserAuthor(): Pair<String, String> {
        val user = auth.currentUser ?: return "" to ""
        val nome = (user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstNotNullOfOrNull { it.displayName?.trim()?.takeIf(String::isNotBlank) })
            .orEmpty()
            .take(120)
        val email = (user.email?.trim()?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstNotNullOfOrNull { it.email?.trim()?.takeIf(String::isNotBlank) })
            .orEmpty()
            .take(160)
        return nome to email
    }

    private fun hydrateOwnRegistroAuthor(registro: RegistroDiario): RegistroDiario {
        val uid = auth.currentUser?.uid ?: return registro
        if (registro.userId != uid) return registro
        if (registro.criadoPorNome.isNotBlank() || registro.criadoPorEmail.isNotBlank()) return registro
        val (nome, email) = resolveCurrentUserAuthor()
        if (nome.isBlank() && email.isBlank()) return registro
        return registro.copy(criadoPorNome = nome, criadoPorEmail = email)
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Usuário deve estar autenticado antes de acessar o banco de dados.")

    fun observeRegistrosDiarios(
        userId: String,
        includeAllAccounts: Boolean = false,
    ): Flow<List<RegistroDiario>> = flow {
        val query: Query = if (includeAllAccounts) {
            db.collectionGroup("registros_diarios")
        } else {
            db.collection("users").document(userId).collection("registros_diarios")
        }
        val pathLabel = if (includeAllAccounts) "registros_diarios(collectionGroup)" else "users/$userId/registros_diarios"
        val scopeSeq = nextPendingScopeSeq.incrementAndGet()
        val scopeKey = if (includeAllAccounts) {
            "registros_all_${userId}#$scopeSeq"
        } else {
            "registros_${userId}#$scopeSeq"
        }
        emitAll(
            query.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            RegistroDiario::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { reg ->
                            val resolvedUid = reg.userId.ifBlank { doc.reference.parent.parent?.id.orEmpty() }
                            val normalized = if (resolvedUid != reg.userId) reg.copy(userId = resolvedUid) else reg
                            hydrateOwnRegistroAuthor(normalized)
                        }
                    }.filter { !it.excluido }.sortedWith(
                        compareByDescending<RegistroDiario> { it.dataReferencia }
                            .thenByDescending { it.criadoEm ?: Timestamp(0, 0) }
                    )
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && ((includeAllAccounts && auth.currentUser != null) || auth.currentUser?.uid == userId)) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, pathLabel, auth)
                    }
                    throw error
                }
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRegistrosComResumo(
        userId: String,
        includeAllAccounts: Boolean = false,
    ): Flow<List<RegistroDiarioResumo>> =
        observeRegistrosDiarios(userId, includeAllAccounts).flatMapLatest { registros ->
            if (registros.isEmpty()) {
                flowOf(emptyList())
            } else {
                val perRegistroFlows = registros.map { reg ->
                    val ownerUid = reg.userId.ifBlank { userId }
                    observeMovimentacoes(ownerUid, reg.id).map { movs ->
                        RegistroDiarioResumo(
                            registro = reg,
                            saidasCount = movs.count { it.tipo == TipoMovimentacao.SAIDA.code },
                            retornosCount = movs.count { it.tipo == TipoMovimentacao.RETORNO.code },
                            activeMovimentacaoIds = movs.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet(),
                        )
                    }
                }
                combine(perRegistroFlows) { it.toList() }
            }
        }

    fun observeRegistroDiario(userId: String, registroId: String): Flow<RegistroDiario?> = flow {
        val docRef = db.collection("users").document(userId)
            .collection("registros_diarios").document(registroId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            RegistroDiario::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { reg ->
                            if (reg.excluido) {
                                null
                            } else {
                                val normalized = if (reg.userId.isBlank()) reg.copy(userId = userId) else reg
                                hydrateOwnRegistroAuthor(normalized)
                            }
                        }
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && (auth.currentUser?.uid == userId || isCurrentUserAdminOrDev())) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeMovimentacoes(userId: String, registroId: String): Flow<List<Movimentacao>> = flow {
        val collectionRef = db.collection("users").document(userId)
            .collection("registros_diarios").document(registroId)
            .collection("movimentacoes")
        val scopeKey = "movs_${userId}_${registroId}#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.toObjects(
                        Movimentacao::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { !it.excluido }.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && (auth.currentUser?.uid == userId || isCurrentUserAdminOrDev())) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun observeProdutos(userId: String): Flow<List<ProdutoCatalogo>> = flow {
        val collectionRef = db.collection("produtos")
        val scopeKey = "produtos_global#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    val admin = isCurrentUserAdminOrDev()
                    val currentUid = auth.currentUser?.uid
                    val (ownNome, ownEmail) = resolveCurrentUserAuthor()
                    snapshot.toObjects(
                        ProdutoCatalogo::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { !it.excluido }.map { produto ->
                        if (admin) {
                            if (produto.userId == currentUid &&
                                produto.criadoPorNome.isBlank() &&
                                produto.criadoPorEmail.isBlank()
                            ) {
                                produto.copy(criadoPorNome = ownNome, criadoPorEmail = ownEmail)
                            } else {
                                produto
                            }
                        } else {
                            produto.copy(criadoPorNome = "", criadoPorEmail = "")
                        }
                    }.sortedBy { it.nomeItem.lowercase() }
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun observeSetores(userId: String): Flow<List<SetorCadastrado>> = flow {
        val collectionRef = db.collection("setores")
        val scopeKey = "setores_global#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.toObjects(
                        SetorCadastrado::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { !it.excluido }.sortedBy { it.nome.lowercase() }
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeCategorias(): Flow<List<CategoriaItem>> = flow {
        val collectionRef = db.collection("categorias")
        val scopeKey = "categorias_global#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.toObjects(
                        CategoriaItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { !it.excluido }.sortedBy { it.nome.trim().lowercase() }
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeRuas(): Flow<List<RuaEstoque>> = flow {
        val collectionRef = db.collection("ruas")
        val scopeKey = "ruas_global#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.toObjects(
                        RuaEstoque::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).filter { !it.excluido }.sortedWith(
                        compareBy<RuaEstoque> { it.nome.trim().lowercase() }
                            .thenBy { it.criadoEm ?: Timestamp(0, 0) }
                    )
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeRua(ruaId: String): Flow<RuaEstoque?> = flow {
        if (!isSafeDocId(ruaId)) {
            emit(null)
            return@flow
        }
        val docRef = db.collection("ruas").document(ruaId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            RuaEstoque::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.takeIf { !it.excluido }
                    } else {
                        null
                    }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeCaixasDaRua(ruaId: String): Flow<List<CaixaEstoque>> = flow {
        if (!isSafeDocId(ruaId)) {
            emit(emptyList())
            return@flow
        }
        val collectionRef = db.collection("ruas").document(ruaId).collection("caixas")
        val scopeKey = "caixas_${ruaId}#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.toObjects(
                        CaixaEstoque::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).filter { it.estaAtivo() }.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRuasComResumo(): Flow<List<RuaEstoqueResumo>> =
        observeRuas().flatMapLatest { ruas ->
            if (ruas.isEmpty()) {
                flowOf(emptyList())
            } else {
                val perRuaFlows = ruas.map { rua ->
                    observeCaixasDaRua(rua.id).map { caixas ->
                        construirRuaEstoqueResumo(rua = rua, caixas = caixas)
                    }
                }
                combine(perRuaFlows) { it.toList() }
            }
        }

    fun observeMovimentacoesCaixas(): Flow<List<MovimentacaoCaixa>> = flow {
        val collectionRef = db.collection("movimentacoes_caixas")
        val scopeKey = "mov_caixas#${nextPendingScopeSeq.incrementAndGet()}"
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    updatePendingPaths(scopeKey, snapshot)
                    snapshot.toObjects(
                        MovimentacaoCaixa::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.criadoEm ?: Timestamp(0, 0) }
                }
                .distinctUntilChanged()
                .onCompletion { clearPendingScope(scopeKey) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    private suspend fun registrarMovimentacaoCaixaInterno(
        tipo: TipoMovimentacaoCaixa,
        sku: String,
        descricao: String,
        lote: String = "",
        quantidade: Long,
        numeroPaletes: Long = 1L,
        produtoId: String = "",
        ruaOrigemId: String = "",
        ruaOrigemNome: String = "",
        ruaDestinoId: String = "",
        ruaDestinoNome: String = "",
        registroDiarioId: String = "",
        movimentacaoRegistroId: String = "",
        setor: String = "",
        turno: String = "",
        observacao: String = "",
        dataReferencia: String = "",
    ) {
        val uid = auth.currentUser?.uid ?: return
        val trimmedSku = sku.trim().take(TurnoLogLimits.MAX_SKU_LENGTH)
        val trimmedDesc = descricao.trim().ifBlank { trimmedSku }.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
        if (trimmedSku.isBlank()) return
        val (autorNome, autorEmail) = resolveCurrentUserAuthor()
        val movColRef = db.collection("movimentacoes_caixas")
        val movId = "mc_${System.currentTimeMillis()}_${(1000..9999).random()}"
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "tipo" to tipo.code,
            "sku" to trimmedSku,
            "descricao" to trimmedDesc,
            "lote" to lote.trim().take(TurnoLogLimits.MAX_LOTE_LENGTH),
            "quantidade" to quantidade.coerceIn(0L, TurnoLogLimits.MAX_QUANTIDADE),
            "numeroPaletes" to numeroPaletes.coerceIn(0L, TurnoLogLimits.MAX_PALETES),
            "criadoEm" to FieldValue.serverTimestamp(),
        )
        if (autorNome.isNotBlank()) payload["usuarioNome"] = autorNome
        if (autorEmail.isNotBlank()) payload["usuarioEmail"] = autorEmail
        if (produtoId.isNotBlank()) payload["produtoId"] = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        if (ruaOrigemId.isNotBlank()) payload["ruaOrigemId"] = ruaOrigemId.trim().take(128)
        if (ruaOrigemNome.isNotBlank()) payload["ruaOrigemNome"] = ruaOrigemNome.trim().take(80)
        if (ruaDestinoId.isNotBlank()) payload["ruaDestinoId"] = ruaDestinoId.trim().take(128)
        if (ruaDestinoNome.isNotBlank()) payload["ruaDestinoNome"] = ruaDestinoNome.trim().take(80)
        if (registroDiarioId.isNotBlank()) payload["registroDiarioId"] = registroDiarioId.trim().take(128)
        if (movimentacaoRegistroId.isNotBlank()) payload["movimentacaoRegistroId"] = movimentacaoRegistroId.trim().take(128)
        if (setor.isNotBlank()) payload["setor"] = setor.trim().take(80)
        if (turno.isNotBlank()) payload["turno"] = turno.trim().take(40)
        if (observacao.isNotBlank()) payload["observacao"] = observacao.trim().take(240)
        if (dataReferencia.isNotBlank() && isValidIsoDate(dataReferencia.trim())) {
            payload["dataReferencia"] = dataReferencia.trim()
        }
        runCatching {
            val docRef = movColRef.document(movId)
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
        }
    }

    suspend fun criarRua(
        nome: String,
        observacao: String = "",
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedNome = nome.trim()
        val trimmedObs = observacao.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_RUA_NOME_LENGTH..TurnoLogLimits.MAX_RUA_NOME_LENGTH) {
            return Result.failure(
                IllegalArgumentException("O nome da rua deve ter entre 1 e ${TurnoLogLimits.MAX_RUA_NOME_LENGTH} caracteres.")
            )
        }
        if (trimmedObs.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH) {
            return Result.failure(
                IllegalArgumentException("A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres.")
            )
        }
        val collectionRef = db.collection("ruas")
        val (autorNome, autorEmail) = resolveCurrentUserAuthor()
        return try {
            val existingSnap = getQuerySnapshotOfflineSafe(collectionRef)
            val existing = existingSnap.toObjects(RuaEstoque::class.java).filter { !it.excluido }
            if (existing.any { it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe uma rua cadastrada com o nome \"$trimmedNome\"."))
            }
            val readableRuaId = resolveUniqueReadableDocId(
                collectionRef = collectionRef,
                baseId = buildRuaBaseDocumentId(trimmedNome),
                knownExistingIds = existingSnap.documents.map { it.id }.toSet(),
            )
            val docRef = collectionRef.document(readableRuaId)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "nome" to trimmedNome,
                "criadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            if (trimmedObs.isNotBlank()) {
                payload["observacao"] = trimmedObs
            }
            if (autorNome.isNotBlank()) {
                payload["criadoPorNome"] = autorNome
            }
            if (autorEmail.isNotBlank()) {
                payload["criadoPorEmail"] = autorEmail
            }
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.RUA,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                titulo = trimmedNome,
                resumo = "Rua criada no estoque de caixas${if (trimmedObs.isNotBlank()) " • $trimmedObs" else ""}",
                dadosNovos = mapOf("nome" to trimmedNome, "observacao" to trimmedObs),
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarRua(
        ruaId: String,
        novoNome: String,
        novaObservacao: String = "",
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(ruaId)) {
            return Result.failure(IllegalArgumentException("Identificador da rua inválido."))
        }
        val trimmedNome = novoNome.trim()
        val trimmedObs = novaObservacao.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_RUA_NOME_LENGTH..TurnoLogLimits.MAX_RUA_NOME_LENGTH) {
            return Result.failure(
                IllegalArgumentException("O nome da rua deve ter entre 1 e ${TurnoLogLimits.MAX_RUA_NOME_LENGTH} caracteres.")
            )
        }
        if (trimmedObs.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH) {
            return Result.failure(
                IllegalArgumentException("A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres.")
            )
        }
        val collectionRef = db.collection("ruas")
        val docRef = collectionRef.document(ruaId)
        return try {
            val ruaSnap = getDocumentOfflineSafe(docRef)
            val oldRua = ruaSnap.toObject(RuaEstoque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val existing = getQuerySnapshotOfflineSafe(collectionRef).toObjects(RuaEstoque::class.java).filter { !it.excluido }
            if (existing.any { it.id != ruaId && it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe outra rua cadastrada com o nome \"$trimmedNome\"."))
            }
            val updates = mapOf<String, Any>(
                "nome" to trimmedNome,
                "observacao" to trimmedObs,
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            commitWriteOfflineSafe(docRef.set(updates, SetOptions.merge()), OperationType.UPDATE, docRef.path)
            if (oldRua != null) {
                val diffs = mutableListOf<String>()
                if (oldRua.nome != trimmedNome) diffs.add("Nome: ${oldRua.nome} → $trimmedNome")
                if (oldRua.observacao != trimmedObs) diffs.add("Observação atualizada")
                if (diffs.isNotEmpty()) {
                    registrarAuditoriaInterno(
                        entidade = EntidadeAuditoria.RUA,
                        acao = AcaoAuditoria.EDICAO,
                        docId = ruaId,
                        docPath = docRef.path,
                        titulo = trimmedNome,
                        resumo = diffs.joinToString(" • "),
                        dadosAnteriores = mapOf("nome" to oldRua.nome, "observacao" to oldRua.observacao),
                        dadosNovos = mapOf("nome" to trimmedNome, "observacao" to trimmedObs),
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun excluirRua(ruaId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(ruaId)) {
            return Result.failure(IllegalArgumentException("Identificador da rua inválido."))
        }
        val ruaRef = db.collection("ruas").document(ruaId)
        return try {
            val ruaSnap = getDocumentOfflineSafe(ruaRef)
            val rua = ruaSnap.toObject(RuaEstoque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val ruaNome = rua?.nome?.trim().orEmpty().ifBlank { ruaId }
            val softDelete = buildSoftDeletePayload(includeAtualizadoEm = true)
            commitWriteOfflineSafe(ruaRef.set(softDelete, SetOptions.merge()), OperationType.UPDATE, ruaRef.path)
            clearPendingScopesWithPrefix("caixas_${ruaId}#")
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.RUA,
                acao = AcaoAuditoria.EXCLUSAO,
                docId = ruaId,
                docPath = ruaRef.path,
                titulo = ruaNome,
                resumo = "Rua ocultada do estoque (os paletes dentro dela foram preservados para restauração)",
                dadosAnteriores = mapOf(
                    "nome" to ruaNome,
                    "observacao" to rua?.observacao.orEmpty(),
                ),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ruaRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun adicionarCaixaNaRua(
        ruaId: String,
        sku: String,
        descricao: String,
        lote: String = "",
        quantidade: Long,
        numeroPaletes: Long = 1L,
        produtoId: String = "",
        observacao: String = "",
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(ruaId)) {
            return Result.failure(IllegalArgumentException("Identificador da rua inválido."))
        }
        val trimmedSku = sku.trim()
        val trimmedDesc = descricao.trim()
        val trimmedLote = lote.trim()
        val trimmedProdutoId = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        val trimmedObs = observacao.trim()
        val coercedPaletes = numeroPaletes.coerceIn(1L, TurnoLogLimits.MAX_PALETES)
        validateCaixaFields(trimmedSku, trimmedDesc, trimmedLote, quantidade, coercedPaletes, trimmedObs)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }

        val ruaRef = db.collection("ruas").document(ruaId)
        val caixasColRef = ruaRef.collection("caixas")
        return try {
            val ruaSnap = getDocumentOfflineSafe(ruaRef)
            if (!ruaSnap.exists()) {
                return Result.failure(IllegalStateException("A rua selecionada não foi encontrada no estoque."))
            }
            val ruaNome = ruaSnap.getString("nome")?.trim().orEmpty().ifBlank { ruaId }
            val (autorNome, autorEmail) = resolveCurrentUserAuthor()
            val caixaId = resolveUniqueReadableDocId(
                collectionRef = caixasColRef,
                baseId = buildCaixaBaseDocumentId(trimmedSku, trimmedLote),
            )
            val docRef = caixasColRef.document(caixaId)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "ruaId" to ruaId,
                "sku" to trimmedSku,
                "descricao" to trimmedDesc,
                "lote" to trimmedLote,
                "quantidade" to quantidade,
                "numeroPaletes" to coercedPaletes,
                "status" to StatusCaixa.ATIVO.code,
                "lancadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            if (trimmedProdutoId.isNotBlank()) {
                payload["produtoId"] = trimmedProdutoId
            }
            if (trimmedObs.isNotBlank()) {
                payload["observacao"] = trimmedObs
            }
            if (autorNome.isNotBlank()) {
                payload["criadoPorNome"] = autorNome
            }
            if (autorEmail.isNotBlank()) {
                payload["criadoPorEmail"] = autorEmail
            }
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            registrarMovimentacaoCaixaInterno(
                tipo = TipoMovimentacaoCaixa.ENTRADA,
                sku = trimmedSku,
                descricao = trimmedDesc,
                lote = trimmedLote,
                quantidade = quantidade,
                numeroPaletes = coercedPaletes,
                produtoId = trimmedProdutoId,
                ruaDestinoId = ruaId,
                ruaDestinoNome = ruaNome,
                observacao = trimmedObs.ifBlank { "Entrada manual no estoque" },
            )
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CAIXA,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                parentId = ruaId,
                titulo = "$trimmedSku • $trimmedDesc",
                resumo = "Entrada manual na rua $ruaNome: $quantidade un ($coercedPaletes palete(s)) • Lote: ${trimmedLote.ifBlank { "—" }}",
                dadosNovos = mapOf(
                    "sku" to trimmedSku,
                    "descricao" to trimmedDesc,
                    "lote" to trimmedLote,
                    "quantidade" to quantidade,
                    "numeroPaletes" to coercedPaletes,
                ),
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, caixasColRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun adicionarMultiplasCaixasNaRua(
        ruaId: String,
        sku: String,
        descricao: String,
        lote: String = "",
        quantidade: Long,
        quantidadePaletesLote: Int = 1,
        produtoId: String = "",
        observacao: String = "",
    ): Result<List<String>> {
        if (quantidadePaletesLote !in 1..TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS) {
            return Result.failure(
                IllegalArgumentException(
                    "A quantidade de paletes por lançamento deve estar entre 1 e ${TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS}."
                )
            )
        }
        if (quantidadePaletesLote == 1) {
            return adicionarCaixaNaRua(
                ruaId = ruaId,
                sku = sku,
                descricao = descricao,
                lote = lote,
                quantidade = quantidade,
                numeroPaletes = 1L,
                produtoId = produtoId,
                observacao = observacao,
            ).map { listOf(it) }
        }

        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(ruaId)) {
            return Result.failure(IllegalArgumentException("Identificador da rua inválido."))
        }
        val trimmedSku = sku.trim()
        val trimmedDesc = descricao.trim()
        val trimmedLote = lote.trim()
        val trimmedProdutoId = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        val trimmedObs = observacao.trim()
        validateCaixaFields(trimmedSku, trimmedDesc, trimmedLote, quantidade, 1L, trimmedObs)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }

        val ruaRef = db.collection("ruas").document(ruaId)
        val caixasColRef = ruaRef.collection("caixas")
        return try {
            val ruaSnap = getDocumentOfflineSafe(ruaRef)
            if (!ruaSnap.exists()) {
                return Result.failure(IllegalStateException("A rua selecionada não foi encontrada no estoque."))
            }
            val ruaNome = ruaSnap.getString("nome")?.trim().orEmpty().ifBlank { ruaId }
            val (autorNome, autorEmail) = resolveCurrentUserAuthor()
            val docIds = resolveUniqueReadableDocIds(
                collectionRef = caixasColRef,
                baseId = buildCaixaBaseDocumentId(trimmedSku, trimmedLote),
                count = quantidadePaletesLote,
            )
            docIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { caixaId ->
                    val payload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "ruaId" to ruaId,
                        "sku" to trimmedSku,
                        "descricao" to trimmedDesc,
                        "lote" to trimmedLote,
                        "quantidade" to quantidade,
                        "numeroPaletes" to 1L,
                        "status" to StatusCaixa.ATIVO.code,
                        "lancadoEm" to FieldValue.serverTimestamp(),
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    )
                    if (trimmedProdutoId.isNotBlank()) {
                        payload["produtoId"] = trimmedProdutoId
                    }
                    if (trimmedObs.isNotBlank()) {
                        payload["observacao"] = trimmedObs
                    }
                    if (autorNome.isNotBlank()) {
                        payload["criadoPorNome"] = autorNome
                    }
                    if (autorEmail.isNotBlank()) {
                        payload["criadoPorEmail"] = autorEmail
                    }
                    batch.set(caixasColRef.document(caixaId), payload)
                }
                commitWriteOfflineSafe(batch.commit(), OperationType.CREATE, caixasColRef.path)
            }
            registrarMovimentacaoCaixaInterno(
                tipo = TipoMovimentacaoCaixa.ENTRADA,
                sku = trimmedSku,
                descricao = trimmedDesc,
                lote = trimmedLote,
                quantidade = quantidade * quantidadePaletesLote.toLong(),
                numeroPaletes = quantidadePaletesLote.toLong(),
                produtoId = trimmedProdutoId,
                ruaDestinoId = ruaId,
                ruaDestinoNome = ruaNome,
                observacao = trimmedObs.ifBlank { "Entrada de $quantidadePaletesLote paletes ($quantidade un/palete)" },
            )
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CAIXA,
                acao = AcaoAuditoria.CRIACAO,
                docId = docIds.firstOrNull().orEmpty().ifBlank { ruaId },
                docPath = caixasColRef.path,
                parentId = ruaId,
                titulo = "$trimmedSku • $trimmedDesc",
                resumo = "Entrada em lote na rua $ruaNome: $quantidadePaletesLote palete(s) × $quantidade un",
            )
            Result.success(docIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, caixasColRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarCaixaDaRua(
        ruaId: String,
        caixaId: String,
        sku: String,
        descricao: String,
        lote: String = "",
        quantidade: Long,
        numeroPaletes: Long = 1L,
        produtoId: String = "",
        observacao: String = "",
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(ruaId) || !isSafeDocId(caixaId)) {
            return Result.failure(IllegalArgumentException("Identificador da entrada inválido."))
        }
        val trimmedSku = sku.trim()
        val trimmedDesc = descricao.trim()
        val trimmedLote = lote.trim()
        val trimmedProdutoId = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        val trimmedObs = observacao.trim()
        val coercedPaletes = numeroPaletes.coerceIn(1L, TurnoLogLimits.MAX_PALETES)
        validateCaixaFields(trimmedSku, trimmedDesc, trimmedLote, quantidade, coercedPaletes, trimmedObs)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }

        val ruaRef = db.collection("ruas").document(ruaId)
        val docRef = ruaRef.collection("caixas").document(caixaId)
        val updates = mapOf<String, Any>(
            "sku" to trimmedSku,
            "descricao" to trimmedDesc,
            "lote" to trimmedLote,
            "quantidade" to quantidade,
            "numeroPaletes" to coercedPaletes,
            "produtoId" to trimmedProdutoId,
            "observacao" to trimmedObs,
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        return try {
            val ruaNome = runCatching {
                getDocumentOfflineSafe(ruaRef).getString("nome")?.trim().orEmpty()
            }.getOrDefault("").ifBlank { ruaId }
            val oldCaixa = runCatching {
                getDocumentOfflineSafe(docRef).toObject(
                    CaixaEstoque::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()
            val oldQtd = oldCaixa?.quantidade
            commitWriteOfflineSafe(docRef.set(updates, SetOptions.merge()), OperationType.UPDATE, docRef.path)
            registrarMovimentacaoCaixaInterno(
                tipo = TipoMovimentacaoCaixa.AJUSTE,
                sku = trimmedSku,
                descricao = trimmedDesc,
                lote = trimmedLote,
                quantidade = quantidade,
                numeroPaletes = coercedPaletes,
                produtoId = trimmedProdutoId,
                ruaDestinoId = ruaId,
                ruaDestinoNome = ruaNome,
                observacao = if (oldQtd != null && oldQtd != quantidade) {
                    "Ajuste manual: de $oldQtd para $quantidade un"
                } else {
                    trimmedObs.ifBlank { "Edição manual de entrada" }
                },
            )
            if (oldCaixa != null) {
                val diffs = mutableListOf<String>()
                if (oldCaixa.sku != trimmedSku) diffs.add("SKU: ${oldCaixa.sku} → $trimmedSku")
                if (oldCaixa.descricao != trimmedDesc) diffs.add("Descrição alterada")
                if (oldCaixa.lote != trimmedLote) diffs.add("Lote: ${oldCaixa.lote.ifBlank { "—" }} → ${trimmedLote.ifBlank { "—" }}")
                if (oldCaixa.quantidade != quantidade) diffs.add("Qtd: ${oldCaixa.quantidade} → $quantidade un")
                if (oldCaixa.numeroPaletes != coercedPaletes) diffs.add("Paletes: ${oldCaixa.numeroPaletes} → $coercedPaletes")
                if (oldCaixa.observacao != trimmedObs) diffs.add("Observação alterada")
                if (diffs.isNotEmpty()) {
                    registrarAuditoriaInterno(
                        entidade = EntidadeAuditoria.CAIXA,
                        acao = AcaoAuditoria.EDICAO,
                        docId = caixaId,
                        docPath = docRef.path,
                        parentId = ruaId,
                        titulo = "$trimmedSku • $trimmedDesc ($ruaNome)",
                        resumo = diffs.joinToString(" • "),
                        dadosAnteriores = mapOf(
                            "sku" to oldCaixa.sku,
                            "descricao" to oldCaixa.descricao,
                            "lote" to oldCaixa.lote,
                            "quantidade" to oldCaixa.quantidade,
                            "numeroPaletes" to oldCaixa.numeroPaletes.coerceAtLeast(1L),
                            "produtoId" to oldCaixa.produtoId,
                            "observacao" to oldCaixa.observacao,
                        ),
                        dadosNovos = mapOf(
                            "sku" to trimmedSku,
                            "descricao" to trimmedDesc,
                            "lote" to trimmedLote,
                            "quantidade" to quantidade,
                            "numeroPaletes" to coercedPaletes,
                            "produtoId" to trimmedProdutoId,
                            "observacao" to trimmedObs,
                        ),
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun excluirCaixaDaRua(
        ruaId: String,
        caixaId: String,
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(ruaId) || !isSafeDocId(caixaId)) {
            return Result.failure(IllegalArgumentException("Identificador da entrada inválido."))
        }
        val ruaRef = db.collection("ruas").document(ruaId)
        val docRef = ruaRef.collection("caixas").document(caixaId)
        return try {
            val oldCaixa = runCatching {
                getDocumentOfflineSafe(docRef).toObject(
                    CaixaEstoque::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()
            val ruaNome = runCatching {
                getDocumentOfflineSafe(ruaRef).getString("nome")?.trim().orEmpty()
            }.getOrDefault("").ifBlank { ruaId }
            val softDelete = buildSoftDeletePayload(includeAtualizadoEm = true).toMutableMap()
            softDelete["status"] = StatusCaixa.EXCLUIDO.code
            commitWriteOfflineSafe(docRef.set(softDelete, SetOptions.merge()), OperationType.UPDATE, docRef.path)
            if (oldCaixa != null) {
                registrarMovimentacaoCaixaInterno(
                    tipo = TipoMovimentacaoCaixa.EXCLUSAO,
                    sku = oldCaixa.sku,
                    descricao = oldCaixa.descricao,
                    lote = oldCaixa.lote,
                    quantidade = oldCaixa.quantidade,
                    numeroPaletes = oldCaixa.numeroPaletes.coerceAtLeast(1L),
                    produtoId = oldCaixa.produtoId,
                    ruaOrigemId = ruaId,
                    ruaOrigemNome = ruaNome,
                    observacao = "Exclusão lógica (ocultada) da rua $ruaNome",
                )
                registrarAuditoriaInterno(
                    entidade = EntidadeAuditoria.CAIXA,
                    acao = AcaoAuditoria.EXCLUSAO,
                    docId = caixaId,
                    docPath = docRef.path,
                    parentId = ruaId,
                    titulo = "${oldCaixa.sku} • ${oldCaixa.descricao}",
                    resumo = "Ocultado da rua $ruaNome (${oldCaixa.quantidade} un • ${oldCaixa.numeroPaletes.coerceAtLeast(1L)} palete(s))",
                    dadosAnteriores = mapOf(
                        "sku" to oldCaixa.sku,
                        "descricao" to oldCaixa.descricao,
                        "lote" to oldCaixa.lote,
                        "quantidade" to oldCaixa.quantidade,
                        "numeroPaletes" to oldCaixa.numeroPaletes.coerceAtLeast(1L),
                    ),
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun transferirCaixaEntreRuas(
        origemRuaId: String,
        destinoRuaId: String,
        caixaId: String,
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(origemRuaId) || !isSafeDocId(destinoRuaId) || !isSafeDocId(caixaId)) {
            return Result.failure(IllegalArgumentException("Identificador inválido para transferência."))
        }
        if (origemRuaId == destinoRuaId) {
            return Result.failure(IllegalArgumentException("Selecione uma rua de destino diferente da rua atual."))
        }
        val origemRuaRef = db.collection("ruas").document(origemRuaId)
        val destinoRuaRef = db.collection("ruas").document(destinoRuaId)
        val origemCaixaRef = origemRuaRef.collection("caixas").document(caixaId)
        val destinoCaixasCol = destinoRuaRef.collection("caixas")
        return try {
            val (autorNome, autorEmail) = resolveCurrentUserAuthor()
            val novoCaixaIdHint = resolveUniqueReadableDocId(
                collectionRef = destinoCaixasCol,
                baseId = "transfer_${System.currentTimeMillis()}_${(100..999).random()}",
            )
            val transferResult: Triple<CaixaEstoque, String, String> = if (isOnlineProvider()) {
                try {
                    db.runTransaction { tx ->
                        val origemRuaSnap = tx.get(origemRuaRef)
                        val destinoRuaSnap = tx.get(destinoRuaRef)
                        if (!destinoRuaSnap.exists() || destinoRuaSnap.getBoolean("excluido") == true) {
                            throw IllegalStateException("A rua de destino não foi encontrada ou está oculta.")
                        }
                        val caixaSnap = tx.get(origemCaixaRef)
                        if (!isCaixaSnapAtiva(caixaSnap)) {
                            throw IllegalStateException("Este palete já foi esgotado, removido ou transferido por outra conta.")
                        }
                        val caixaTx = caixaSnap.toObject(
                            CaixaEstoque::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: throw IllegalStateException("O palete selecionado não foi encontrado na rua de origem.")

                        val origemRuaNomeTx = origemRuaSnap.getString("nome")?.trim().orEmpty().ifBlank { origemRuaId }
                        val destinoRuaNomeTx = destinoRuaSnap.getString("nome")?.trim().orEmpty().ifBlank { destinoRuaId }
                        val destinoCaixaRef = destinoCaixasCol.document(novoCaixaIdHint)
                        val payload = mutableMapOf<String, Any>(
                            "userId" to uid,
                            "ruaId" to destinoRuaId,
                            "sku" to caixaTx.sku.trim().take(TurnoLogLimits.MAX_SKU_LENGTH),
                            "descricao" to caixaTx.descricao.trim().ifBlank { caixaTx.sku }.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH),
                            "lote" to caixaTx.lote.trim().take(TurnoLogLimits.MAX_LOTE_LENGTH),
                            "quantidade" to caixaTx.quantidade.coerceIn(TurnoLogLimits.MIN_QUANTIDADE, TurnoLogLimits.MAX_QUANTIDADE),
                            "numeroPaletes" to caixaTx.numeroPaletes.coerceIn(1L, TurnoLogLimits.MAX_PALETES),
                            "status" to StatusCaixa.ATIVO.code,
                            "lancadoEm" to FieldValue.serverTimestamp(),
                            "atualizadoEm" to FieldValue.serverTimestamp(),
                        )
                        if (caixaTx.produtoId.isNotBlank()) {
                            payload["produtoId"] = caixaTx.produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
                        }
                        val obsTransferencia = "Transferido de $origemRuaNomeTx"
                        payload["observacao"] = caixaTx.observacao.trim().ifBlank { obsTransferencia }.take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
                        val nomeFinal = caixaTx.criadoPorNome.trim().ifBlank { autorNome }
                        val emailFinal = caixaTx.criadoPorEmail.trim().ifBlank { autorEmail }
                        if (nomeFinal.isNotBlank()) payload["criadoPorNome"] = nomeFinal
                        if (emailFinal.isNotBlank()) payload["criadoPorEmail"] = emailFinal

                        tx.set(destinoCaixaRef, payload)
                        tx.update(
                            origemCaixaRef,
                            buildEncerramentoCaixaPayload(
                                status = StatusCaixa.TRANSFERIDO,
                                ruaDestinoId = destinoRuaId,
                                ruaDestinoNome = destinoRuaNomeTx,
                                caixaDestinoId = destinoCaixaRef.id,
                            ),
                        )
                        Triple(caixaTx, origemRuaNomeTx, destinoRuaNomeTx)
                    }.await()
                } catch (txErr: FirebaseFirestoreException) {
                    if (txErr.code != FirebaseFirestoreException.Code.UNAVAILABLE &&
                        txErr.code != FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                    ) {
                        throw txErr
                    }
                    executarTransferenciaOfflineFallback(
                        uid = uid,
                        origemRuaId = origemRuaId,
                        destinoRuaId = destinoRuaId,
                        origemRuaRef = origemRuaRef,
                        destinoRuaRef = destinoRuaRef,
                        origemCaixaRef = origemCaixaRef,
                        destinoCaixasCol = destinoCaixasCol,
                        autorNome = autorNome,
                        autorEmail = autorEmail,
                    )
                }
            } else {
                executarTransferenciaOfflineFallback(
                    uid = uid,
                    origemRuaId = origemRuaId,
                    destinoRuaId = destinoRuaId,
                    origemRuaRef = origemRuaRef,
                    destinoRuaRef = destinoRuaRef,
                    origemCaixaRef = origemCaixaRef,
                    destinoCaixasCol = destinoCaixasCol,
                    autorNome = autorNome,
                    autorEmail = autorEmail,
                )
            }

            val (caixa, origemRuaNome, destinoRuaNome) = transferResult
            releaseReservedDocId(origemCaixaRef.parent.path, caixaId)

            registrarMovimentacaoCaixaInterno(
                tipo = TipoMovimentacaoCaixa.TRANSFERENCIA,
                sku = caixa.sku,
                descricao = caixa.descricao,
                lote = caixa.lote,
                quantidade = caixa.quantidade,
                numeroPaletes = caixa.numeroPaletes.coerceAtLeast(1L),
                produtoId = caixa.produtoId,
                ruaOrigemId = origemRuaId,
                ruaOrigemNome = origemRuaNome,
                ruaDestinoId = destinoRuaId,
                ruaDestinoNome = destinoRuaNome,
                observacao = "Transferência de $origemRuaNome para $destinoRuaNome",
            )
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CAIXA,
                acao = AcaoAuditoria.TRANSFERENCIA,
                docId = caixaId,
                docPath = origemCaixaRef.path,
                parentId = destinoRuaId,
                titulo = "${caixa.sku} • ${caixa.descricao}",
                resumo = "Palete transferido: $origemRuaNome → $destinoRuaNome (${caixa.quantidade} un)",
            )
            Result.success(destinoRuaNome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, destinoCaixasCol.path, auth)
            Result.failure(e)
        }
    }

    suspend fun criarRegistroDiario(
        dataReferencia: String,
        turno: String,
        setor: String,
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedData = dataReferencia.trim()
        val trimmedTurno = turno.trim()
        val trimmedSetor = setor.trim()
        if (!isValidIsoDate(trimmedData)) {
            return Result.failure(IllegalArgumentException("Data de referência inválida."))
        }
        if (trimmedTurno !in TurnoLogDefaults.turnos) {
            return Result.failure(IllegalArgumentException("Turno inválido."))
        }
        if (trimmedSetor.length !in TurnoLogLimits.MIN_REGISTRO_SETOR_LENGTH..TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH) {
            return Result.failure(
                IllegalArgumentException("O setor deve ter entre 1 e ${TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH} caracteres.")
            )
        }
        val (autorNome, autorEmail) = resolveCurrentUserAuthor()
        val registrosCol = db.collection("users").document(uid)
            .collection("registros_diarios")
        val readableRegId = resolveUniqueReadableDocId(
            collectionRef = registrosCol,
            baseId = buildRegistroBaseDocumentId(
                setor = trimmedSetor,
                turno = trimmedTurno,
                dataReferencia = trimmedData,
            ),
        )
        val docRef = registrosCol.document(readableRegId)
        val payload = mapOf(
            "userId" to uid,
            "dataReferencia" to trimmedData,
            "turno" to trimmedTurno,
            "setor" to trimmedSetor,
            "criadoPorNome" to autorNome,
            "criadoPorEmail" to autorEmail,
            "criadoEm" to FieldValue.serverTimestamp(),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        return try {
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.REGISTRO,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                ownerUserId = uid,
                titulo = "$trimmedData • $trimmedTurno",
                resumo = "Registro diário criado no setor $trimmedSetor",
                dadosNovos = mapOf(
                    "dataReferencia" to trimmedData,
                    "turno" to trimmedTurno,
                    "setor" to trimmedSetor,
                ),
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun getRegistroDiario(
        registroId: String,
        ownerUserId: String? = null,
    ): Result<RegistroDiario?> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(registroId)) {
            return Result.failure(IllegalArgumentException("Identificador do registro inválido."))
        }
        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val docRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroId)
        return try {
            val snap = getDocumentOfflineSafe(docRef)
            val item = if (snap.exists()) {
                snap.toObject(
                    RegistroDiario::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.let(::hydrateOwnRegistroAuthor)
            } else {
                null
            }
            Result.success(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarRegistroDiario(
        registroId: String,
        dataReferencia: String,
        turno: String,
        setor: String,
        ownerUserId: String? = null,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(registroId)) {
            return Result.failure(IllegalArgumentException("Identificador do registro inválido."))
        }
        val trimmedData = dataReferencia.trim()
        val trimmedTurno = turno.trim()
        val trimmedSetor = setor.trim()
        if (!isValidIsoDate(trimmedData)) {
            return Result.failure(IllegalArgumentException("Data de referência inválida."))
        }
        if (trimmedTurno !in TurnoLogDefaults.turnos) {
            return Result.failure(IllegalArgumentException("Turno inválido."))
        }
        if (trimmedSetor.length !in TurnoLogLimits.MIN_REGISTRO_SETOR_LENGTH..TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH) {
            return Result.failure(
                IllegalArgumentException("O setor deve ter entre 1 e ${TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH} caracteres.")
            )
        }
        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val docRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroId)
        val updates = mapOf(
            "dataReferencia" to trimmedData,
            "turno" to trimmedTurno,
            "setor" to trimmedSetor,
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        return try {
            val oldReg = runCatching {
                getDocumentOfflineSafe(docRef).toObject(
                    RegistroDiario::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()
            commitWriteOfflineSafe(
                docRef.set(updates, com.google.firebase.firestore.SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )
            if (oldReg != null) {
                val diffs = mutableListOf<String>()
                if (oldReg.dataReferencia != trimmedData) diffs.add("Data: ${oldReg.dataReferencia} → $trimmedData")
                if (oldReg.turno != trimmedTurno) diffs.add("Turno: ${oldReg.turno} → $trimmedTurno")
                if (oldReg.setor != trimmedSetor) diffs.add("Setor: ${oldReg.setor} → $trimmedSetor")
                if (diffs.isNotEmpty()) {
                    registrarAuditoriaInterno(
                        entidade = EntidadeAuditoria.REGISTRO,
                        acao = AcaoAuditoria.EDICAO,
                        docId = registroId,
                        docPath = docRef.path,
                        ownerUserId = targetUid,
                        titulo = "$trimmedData • $trimmedTurno • $trimmedSetor",
                        resumo = diffs.joinToString(" • "),
                        dadosAnteriores = mapOf(
                            "dataReferencia" to oldReg.dataReferencia,
                            "turno" to oldReg.turno,
                            "setor" to oldReg.setor,
                        ),
                        dadosNovos = mapOf(
                            "dataReferencia" to trimmedData,
                            "turno" to trimmedTurno,
                            "setor" to trimmedSetor,
                        ),
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun excluirRegistroDiarioCompleto(
        registroId: String,
        ownerUserId: String? = null,
    ): Result<DeletedRegistroSnapshot> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val regRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroId)
        val movsColRef = regRef.collection("movimentacoes")

        return try {
            val regSnap = getDocumentOfflineSafe(regRef)
            val registroBase = if (regSnap.exists()) {
                regSnap.toObject(
                    RegistroDiario::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            } ?: return Result.failure(IllegalStateException("Registro diário não encontrado."))

            val registro = if (regSnap.metadata.hasPendingWrites()) {
                registroBase.copy(criadoEm = null, atualizadoEm = null)
            } else {
                registroBase
            }

            val movsSnap = getQuerySnapshotOfflineSafe(movsColRef)
            val movimentacoes = movsSnap.documents.mapNotNull { doc ->
                val mov = doc.toObject(
                    Movimentacao::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                if (mov.excluido) return@mapNotNull null
                if (doc.metadata.hasPendingWrites()) mov.copy(lancadoEm = null) else mov
            }

            val softDeletePayload = buildSoftDeletePayload(includeAtualizadoEm = true)
            commitWriteOfflineSafe(
                regRef.set(softDeletePayload, SetOptions.merge()),
                OperationType.UPDATE,
                regRef.path,
            )
            clearPendingScopesWithPrefix("movs_${targetUid}_${registroId}")

            for (mov in movimentacoes) {
                if (mov.tipo == TipoMovimentacao.SAIDA.code && mov.estoqueBaixadoQtd > 0L) {
                    runCatching {
                        restaurarEstoqueCaixasInterno(
                            ruaIdPreferencial = mov.estoqueRuaId,
                            sku = mov.sku,
                            descricao = mov.descricao,
                            lote = mov.lote,
                            quantidade = mov.estoqueBaixadoQtd,
                            produtoId = mov.produtoId,
                        )
                    }
                } else if (mov.tipo == TipoMovimentacao.RETORNO.code && mov.estoqueRetornadoQtd > 0L) {
                    runCatching {
                        estornarRetornoEstoqueCaixasInterno(mov)
                    }
                }
            }

            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.REGISTRO,
                acao = AcaoAuditoria.EXCLUSAO,
                docId = registroId,
                docPath = regRef.path,
                ownerUserId = targetUid,
                titulo = "${registro.dataReferencia} • ${registro.turno} • ${registro.setor}",
                resumo = "Registro ocultado com ${movimentacoes.size} lançamento(s) preservado(s) no banco",
                dadosAnteriores = mapOf(
                    "dataReferencia" to registro.dataReferencia,
                    "turno" to registro.turno,
                    "setor" to registro.setor,
                ),
            )

            Result.success(DeletedRegistroSnapshot(registro = registro, movimentacoes = movimentacoes))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, regRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun restaurarRegistroExcluido(snapshot: DeletedRegistroSnapshot): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val reg = snapshot.registro
        val targetUid = reg.userId.ifBlank { uid }
        val regRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(reg.id)

        return try {
            val regSnap = runCatching { getDocumentOfflineSafe(regRef) }.getOrNull()
            if (regSnap != null && regSnap.exists()) {
                val restorePayload = buildRestoreSoftDeletePayload(includeAtualizadoEm = true)
                commitWriteOfflineSafe(
                    regRef.set(restorePayload, SetOptions.merge()),
                    OperationType.UPDATE,
                    regRef.path,
                )
            } else {
                val regPayload = mutableMapOf<String, Any>(
                    "userId" to targetUid,
                    "dataReferencia" to reg.dataReferencia,
                    "turno" to reg.turno,
                    "setor" to reg.setor,
                    "excluido" to false,
                    "criadoEm" to (reg.criadoEm ?: FieldValue.serverTimestamp()),
                    "atualizadoEm" to FieldValue.serverTimestamp(),
                )
                if (reg.criadoPorNome.isNotBlank()) {
                    regPayload["criadoPorNome"] = reg.criadoPorNome.take(120)
                }
                if (reg.criadoPorEmail.isNotBlank()) {
                    regPayload["criadoPorEmail"] = reg.criadoPorEmail.take(160)
                }
                commitWriteOfflineSafe(regRef.set(regPayload), OperationType.CREATE, regRef.path)

                val movChunks = snapshot.movimentacoes.chunked(450)
                for (chunk in movChunks) {
                    val batch = db.batch()
                    chunk.forEach { mov ->
                        val movRef = if (mov.id.isNotBlank()) {
                            regRef.collection("movimentacoes").document(mov.id)
                        } else {
                            regRef.collection("movimentacoes").document()
                        }
                        val movPayload = mutableMapOf<String, Any>(
                            "userId" to targetUid,
                            "registroDiarioId" to reg.id,
                            "tipo" to mov.tipo,
                            "sku" to mov.sku,
                            "descricao" to mov.descricao,
                            "lote" to mov.lote,
                            "quantidade" to mov.quantidade,
                            "numeroPaletes" to mov.numeroPaletes,
                            "excluido" to false,
                            "lancadoEm" to (mov.lancadoEm ?: FieldValue.serverTimestamp()),
                        )
                        if (mov.produtoId.isNotBlank()) {
                            movPayload["produtoId"] = mov.produtoId
                        }
                        putPalletDetailsIfPresent(movPayload, mov.palletDetails)
                        batch.set(movRef, movPayload)
                    }
                    commitWriteOfflineSafe(batch.commit(), OperationType.CREATE, regRef.path)
                }
            }

            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.REGISTRO,
                acao = AcaoAuditoria.RESTAURACAO,
                docId = reg.id,
                docPath = regRef.path,
                ownerUserId = targetUid,
                titulo = "${reg.dataReferencia} • ${reg.turno} • ${reg.setor}",
                resumo = "Registro restaurado com ${snapshot.movimentacoes.size} lançamento(s)",
            )

            for (mov in snapshot.movimentacoes) {
                if (mov.tipo == TipoMovimentacao.SAIDA.code && mov.estoqueBaixadoQtd > 0L) {
                    val movRef = regRef.collection("movimentacoes").document(mov.id)
                    runCatching {
                        val plano = baixarEstoqueCaixasInterno(
                            sku = mov.sku,
                            quantidadeSolicitada = minOf(mov.quantidade, mov.estoqueBaixadoQtd),
                            preferredRuaId = mov.estoqueRuaId.ifBlank { null },
                        )
                        if (plano.totalAbatido > 0L && mov.id.isNotBlank()) {
                            commitWriteOfflineSafe(
                                movRef.set(
                                    mapOf(
                                        "estoqueBaixadoQtd" to plano.totalAbatido,
                                        "estoqueRuaId" to plano.primaryRuaId,
                                    ),
                                    SetOptions.merge(),
                                ),
                                OperationType.UPDATE,
                                movRef.path,
                            )
                        }
                    }
                } else if (mov.tipo == TipoMovimentacao.RETORNO.code &&
                    mov.estoqueRetornadoQtd > 0L &&
                    mov.estoqueRuaId.isNotBlank()
                ) {
                    val movRef = regRef.collection("movimentacoes").document(mov.id)
                    runCatching {
                        val returned = retornarEstoqueCaixasNaRua(
                            ruaId = mov.estoqueRuaId,
                            sku = mov.sku,
                            descricao = mov.descricao,
                            lote = mov.lote,
                            quantidade = minOf(mov.quantidade, mov.estoqueRetornadoQtd),
                            produtoId = mov.produtoId,
                        )
                        if (returned != null && returned.third > 0L && mov.id.isNotBlank()) {
                            commitWriteOfflineSafe(
                                movRef.set(
                                    mapOf(
                                        "estoqueRuaId" to mov.estoqueRuaId,
                                        "estoqueRetornadoQtd" to returned.third,
                                        "estoqueRetornoCaixaId" to returned.first,
                                    ),
                                    SetOptions.merge(),
                                ),
                                OperationType.UPDATE,
                                movRef.path,
                            )
                        }
                    }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, regRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun adicionarMovimentacao(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String = "",
        palletDetails: PalletDetails = PalletDetails(),
        ownerUserId: String? = null,
        preventDuplicatePallet: Boolean = false,
        preferredRuaId: String? = null,
        destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
        observacao: String = "",
    ): Result<String> = adicionarMovimentacaoComResultado(
        registroDiarioId = registroDiarioId,
        tipo = tipo,
        sku = sku,
        descricao = descricao,
        lote = lote,
        quantidade = quantidade,
        numeroPaletes = numeroPaletes,
        produtoId = produtoId,
        palletDetails = palletDetails,
        ownerUserId = ownerUserId,
        preventDuplicatePallet = preventDuplicatePallet,
        preferredRuaId = preferredRuaId,
        destinoSaida = destinoSaida,
        observacao = observacao,
    ).map { it.movimentacaoId }

    suspend fun adicionarMovimentacaoComResultado(
        registroDiarioId: String,
        tipo: TipoMovimentacao,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String = "",
        palletDetails: PalletDetails = PalletDetails(),
        ownerUserId: String? = null,
        preventDuplicatePallet: Boolean = false,
        preferredRuaId: String? = null,
        destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
        observacao: String = "",
    ): Result<SaidaEstoqueResultado> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(registroDiarioId)) {
            return Result.failure(IllegalArgumentException("Identificador do registro inválido."))
        }
        val trimmedSku = sku.trim()
        val trimmedDesc = descricao.trim()
        val trimmedLote = lote.trim()
        val trimmedProdutoId = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        val trimmedObservacao = observacao.trim().take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
        val trimmedPallet = palletDetails.normalized()
        validateMovimentacaoFields(trimmedSku, trimmedDesc, trimmedLote, quantidade, numeroPaletes)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }

        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val regRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroDiarioId)
        val movsColRef = regRef.collection("movimentacoes")
        val deterministicId = if (preventDuplicatePallet) {
            buildPalletUniqueDocumentId(
                tipo = tipo,
                descricao = trimmedDesc,
                lote = trimmedLote,
                palletDetails = trimmedPallet,
            )?.takeIf(::isSafeDocId)
        } else {
            null
        }
        val docRef = if (deterministicId != null) {
            movsColRef.document(deterministicId)
        } else {
            val readableMovId = resolveUniqueReadableDocId(
                collectionRef = movsColRef,
                baseId = buildMovimentacaoReadableBaseId(
                    tipo = tipo,
                    sku = trimmedSku,
                    lote = trimmedLote,
                ),
            )
            movsColRef.document(readableMovId)
        }

        val payload = mutableMapOf<String, Any>(
            "userId" to targetUid,
            "registroDiarioId" to registroDiarioId,
            "tipo" to tipo.code,
            "sku" to trimmedSku,
            "descricao" to trimmedDesc,
            "lote" to trimmedLote,
            "quantidade" to quantidade,
            "numeroPaletes" to numeroPaletes,
            "destinoSaida" to if (tipo == TipoMovimentacao.SAIDA) destinoSaida.code else "",
            "lancadoEm" to FieldValue.serverTimestamp(),
        )
        if (trimmedProdutoId.isNotBlank()) {
            payload["produtoId"] = trimmedProdutoId
        }
        if (trimmedObservacao.isNotBlank()) {
            payload["observacao"] = trimmedObservacao
        }
        putPalletDetailsIfPresent(payload, trimmedPallet)
        return try {
            if (deterministicId != null) {
                var regCacheSnap = runCatching { regRef.get(Source.CACHE).await() }.getOrNull()
                if (isOnlineProvider() &&
                    regCacheSnap?.exists() == true &&
                    regCacheSnap.metadata.hasPendingWrites()
                ) {
                    withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) {
                        db.waitForPendingWrites().await()
                    }
                    regCacheSnap = runCatching { regRef.get(Source.CACHE).await() }.getOrNull()
                }

                val parentPendingInQueue = regCacheSnap?.exists() == true &&
                    regCacheSnap.metadata.hasPendingWrites()

                if (isOnlineProvider() && !parentPendingInQueue) {
                    val committedViaTx = try {
                        withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) {
                            db.runTransaction { transaction ->
                                val snapshot = transaction.get(docRef)
                                if (snapshot.exists()) {
                                    throw DuplicatePalletException()
                                }
                                transaction.set(docRef, payload)
                                true
                            }.await()
                        } ?: false
                    } catch (e: FirebaseFirestoreException) {
                        when (e.code) {
                            FirebaseFirestoreException.Code.UNAVAILABLE,
                            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> false

                            FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                                val recovered = tryRecoverMissingParentForTxPermissionDenied(
                                    regRef = regRef,
                                    targetUid = targetUid,
                                    currentUid = uid,
                                )
                                if (recovered) {
                                    false
                                } else {
                                    throw e
                                }
                            }

                            else -> throw e
                        }
                    }

                    if (!committedViaTx) {
                        val cached = try {
                            docRef.get(Source.CACHE).await()
                        } catch (_: Exception) {
                            null
                        }
                        if (cached?.exists() == true) {
                            throw DuplicatePalletException()
                        }
                        commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
                    }
                } else {
                    val cached = try {
                        docRef.get(Source.CACHE).await()
                    } catch (_: Exception) {
                        null
                    }
                    if (cached?.exists() == true) {
                        throw DuplicatePalletException()
                    }
                    commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
                }
            } else {
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            }

            val isCaixaExplicit = runCatching {
                resolverIsCaixaParaMovimentacao(trimmedSku, trimmedProdutoId)
            }.getOrNull()
            val regInfo = runCatching {
                getDocumentOfflineSafe(regRef).toObject(
                    RegistroDiario::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()
            val regSetor = regInfo?.setor.orEmpty()
            val regTurno = regInfo?.turno.orEmpty()
            val regData = regInfo?.dataReferencia.orEmpty()

            val stockResult = when (tipo) {
                TipoMovimentacao.SAIDA -> {
                    if (isCaixaExplicit == false) {
                        SaidaEstoqueResultado(
                            movimentacaoId = docRef.id,
                            isCaixaItem = false,
                            quantidadeSolicitada = quantidade,
                        )
                    } else {
                        val ruas = runCatching { carregarTodasRuasComResumo() }.getOrDefault(emptyList())
                        val disponivelAntes = calcularEstoqueCaixasPorSku(ruas)[trimmedSku.uppercase()] ?: 0L
                        val isCaixaItem = (isCaixaExplicit == true) || (disponivelAntes > 0L)
                        if (!isCaixaItem) {
                            SaidaEstoqueResultado(
                                movimentacaoId = docRef.id,
                                isCaixaItem = false,
                                quantidadeSolicitada = quantidade,
                            )
                        } else {
                            val plano = runCatching {
                                baixarEstoqueCaixasInternoComRuas(
                                    ruas = ruas,
                                    sku = trimmedSku,
                                    quantidadeSolicitada = quantidade,
                                    preferredRuaId = preferredRuaId,
                                )
                            }.getOrNull()
                            val tipoAuditoriaSaida = if (destinoSaida == DestinoSaida.CD) {
                                TipoMovimentacaoCaixa.SAIDA_CD
                            } else {
                                TipoMovimentacaoCaixa.SAIDA_PRODUCAO
                            }
                            if (plano != null && plano.totalAbatido > 0L) {
                                runCatching {
                                    val stockMeta = mutableMapOf<String, Any>(
                                        "estoqueBaixadoQtd" to plano.totalAbatido,
                                    )
                                    if (plano.primaryRuaId.isNotBlank()) {
                                        stockMeta["estoqueRuaId"] = plano.primaryRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
                                    }
                                    commitWriteOfflineSafe(
                                        docRef.set(stockMeta, SetOptions.merge()),
                                        OperationType.UPDATE,
                                        docRef.path,
                                    )
                                }
                                val totalPaletesRemovidos = plano.operacoes.count { it.removerDocumento }
                                plano.operacoes.forEachIndexed { idx, op ->
                                    val paletesOp = when {
                                        op.removerDocumento -> op.caixa.numeroPaletes.coerceAtLeast(1L)
                                        totalPaletesRemovidos == 0 && idx == 0 -> numeroPaletes.coerceAtLeast(1L)
                                        else -> 1L
                                    }
                                    registrarMovimentacaoCaixaInterno(
                                        tipo = tipoAuditoriaSaida,
                                        sku = trimmedSku,
                                        descricao = trimmedDesc,
                                        lote = trimmedLote.ifBlank { op.caixa.lote },
                                        quantidade = op.quantidadeAbatida,
                                        numeroPaletes = paletesOp,
                                        produtoId = trimmedProdutoId,
                                        ruaOrigemId = op.ruaId,
                                        ruaOrigemNome = op.ruaNome,
                                        registroDiarioId = registroDiarioId,
                                        movimentacaoRegistroId = docRef.id,
                                        setor = regSetor,
                                        turno = regTurno,
                                        dataReferencia = regData,
                                        observacao = "Saída para ${destinoSaida.label} (Registro Diário)",
                                    )
                                }
                                SaidaEstoqueResultado(
                                    movimentacaoId = docRef.id,
                                    quantidadeBaixada = plano.totalAbatido,
                                    paletesRemovidos = totalPaletesRemovidos,
                                    paletesAtualizados = plano.operacoes.count { !it.removerDocumento },
                                    primaryRuaId = plano.primaryRuaId,
                                    ruasAfetadas = plano.ruasAfetadas,
                                    isCaixaItem = true,
                                    quantidadeSolicitada = quantidade,
                                    estoqueDisponivelAntes = disponivelAntes,
                                )
                            } else {
                                registrarMovimentacaoCaixaInterno(
                                    tipo = tipoAuditoriaSaida,
                                    sku = trimmedSku,
                                    descricao = trimmedDesc,
                                    lote = trimmedLote,
                                    quantidade = quantidade,
                                    numeroPaletes = numeroPaletes.coerceAtLeast(1L),
                                    produtoId = trimmedProdutoId,
                                    registroDiarioId = registroDiarioId,
                                    movimentacaoRegistroId = docRef.id,
                                    setor = regSetor,
                                    turno = regTurno,
                                    dataReferencia = regData,
                                    observacao = "Saída para ${destinoSaida.label} (sem saldo disponível no estoque)",
                                )
                                SaidaEstoqueResultado(
                                    movimentacaoId = docRef.id,
                                    isCaixaItem = true,
                                    quantidadeSolicitada = quantidade,
                                    estoqueDisponivelAntes = disponivelAntes,
                                )
                            }
                        }
                    }
                }

                TipoMovimentacao.RETORNO -> {
                    val targetRuaId = preferredRuaId?.trim().orEmpty()
                    val shouldReturnToStock = targetRuaId.isNotBlank() && isCaixaExplicit != false
                    if (shouldReturnToStock) {
                        val returned = runCatching {
                            retornarEstoqueCaixasNaRua(
                                ruaId = targetRuaId,
                                sku = trimmedSku,
                                descricao = trimmedDesc,
                                lote = trimmedLote,
                                quantidade = quantidade,
                                produtoId = trimmedProdutoId,
                            )
                        }.getOrNull()
                        if (returned != null && returned.third > 0L) {
                            runCatching {
                                commitWriteOfflineSafe(
                                    docRef.set(
                                        mapOf(
                                            "estoqueRuaId" to targetRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH),
                                            "estoqueRetornadoQtd" to returned.third,
                                            "estoqueRetornoCaixaId" to returned.first.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH),
                                        ),
                                        SetOptions.merge(),
                                    ),
                                    OperationType.UPDATE,
                                    docRef.path,
                                )
                            }
                            registrarMovimentacaoCaixaInterno(
                                tipo = TipoMovimentacaoCaixa.RETORNO,
                                sku = trimmedSku,
                                descricao = trimmedDesc,
                                lote = trimmedLote,
                                quantidade = returned.third,
                                numeroPaletes = 1L,
                                produtoId = trimmedProdutoId,
                                ruaDestinoId = targetRuaId,
                                ruaDestinoNome = returned.second,
                                registroDiarioId = registroDiarioId,
                                movimentacaoRegistroId = docRef.id,
                                setor = regSetor,
                                turno = regTurno,
                                dataReferencia = regData,
                                observacao = "Retorno da produção para ${returned.second} (1 palete)",
                            )
                            SaidaEstoqueResultado(
                                movimentacaoId = docRef.id,
                                isCaixaItem = true,
                                quantidadeSolicitada = quantidade,
                                quantidadeRetornada = returned.third,
                                retornoRuaId = targetRuaId,
                                retornoRuaNome = returned.second,
                                retornoCaixaId = returned.first,
                            )
                        } else {
                            SaidaEstoqueResultado(
                                movimentacaoId = docRef.id,
                                isCaixaItem = isCaixaExplicit == true,
                                quantidadeSolicitada = quantidade,
                            )
                        }
                    } else {
                        SaidaEstoqueResultado(
                            movimentacaoId = docRef.id,
                            isCaixaItem = isCaixaExplicit == true,
                            quantidadeSolicitada = quantidade,
                        )
                    }
                }
            }

            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.MOVIMENTACAO,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                parentId = registroDiarioId,
                ownerUserId = targetUid,
                titulo = "${if (tipo == TipoMovimentacao.RETORNO) "Retorno" else "Saída"} • $trimmedSku",
                resumo = "$trimmedDesc • $quantidade un ($numeroPaletes palete(s)) • Lote: ${trimmedLote.ifBlank { "—" }} • $regSetor ($regTurno $regData)",
                dadosNovos = mapOf(
                    "tipo" to tipo.code,
                    "sku" to trimmedSku,
                    "descricao" to trimmedDesc,
                    "lote" to trimmedLote,
                    "quantidade" to quantidade,
                    "numeroPaletes" to numeroPaletes,
                ),
            )
            Result.success(stockResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DuplicatePalletException) {
            Result.failure(e)
        } catch (e: Exception) {
            val duplicateError = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<DuplicatePalletException>()
                .firstOrNull()
            if (duplicateError != null) {
                Result.failure(duplicateError)
            } else {
                handleFirestoreError(e, OperationType.CREATE, docRef.path, auth)
                Result.failure(e)
            }
        }
    }

    private suspend fun tryRecoverMissingParentForTxPermissionDenied(
        regRef: DocumentReference,
        targetUid: String,
        currentUid: String,
    ): Boolean {
        val regAfterTxCache = runCatching { regRef.get(Source.CACHE).await() }.getOrNull()
        if (regAfterTxCache == null || !regAfterTxCache.exists()) {
            return false
        }
        // Transaction bypasses Firestore's local pending write queue; if parent still has
        // pending local writes, falling back to regular docRef.set() queues cleanly behind it.
        if (regAfterTxCache.metadata.hasPendingWrites()) {
            return true
        }
        if (targetUid != currentUid && !isCurrentUserAdminOrDev()) {
            return false
        }
        val regServerSnap = runCatching {
            withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) { regRef.get(Source.SERVER).await() }
        }.getOrNull()
        if (regServerSnap != null && regServerSnap.exists()) {
            return false
        }

        val cachedReg = regAfterTxCache.toObject(
            RegistroDiario::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: return false
        val trimmedData = cachedReg.dataReferencia.trim()
        val trimmedTurno = cachedReg.turno.trim()
        val trimmedSetor = cachedReg.setor.trim()
        if (!isValidIsoDate(trimmedData) ||
            trimmedTurno !in TurnoLogDefaults.turnos ||
            trimmedSetor.length !in TurnoLogLimits.MIN_REGISTRO_SETOR_LENGTH..TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH
        ) {
            return false
        }

        val regPayload = mutableMapOf<String, Any>(
            "userId" to targetUid,
            "dataReferencia" to trimmedData,
            "turno" to trimmedTurno,
            "setor" to trimmedSetor,
            "criadoEm" to (cachedReg.criadoEm ?: FieldValue.serverTimestamp()),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        if (cachedReg.criadoPorNome.isNotBlank()) {
            regPayload["criadoPorNome"] = cachedReg.criadoPorNome.trim().take(120)
        }
        if (cachedReg.criadoPorEmail.isNotBlank()) {
            regPayload["criadoPorEmail"] = cachedReg.criadoPorEmail.trim().take(160)
        }
        return runCatching {
            commitWriteOfflineSafe(regRef.set(regPayload), OperationType.CREATE, regRef.path)
            true
        }.getOrDefault(false)
    }

    suspend fun atualizarMovimentacao(
        registroDiarioId: String,
        movimentacaoId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String = "",
        palletDetails: PalletDetails = PalletDetails(),
        ownerUserId: String? = null,
        preferredRuaId: String? = null,
        destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
        observacao: String = "",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(registroDiarioId) || !isSafeDocId(movimentacaoId)) {
            return Result.failure(IllegalArgumentException("Identificador do lançamento inválido."))
        }
        val trimmedSku = sku.trim()
        val trimmedDesc = descricao.trim()
        val trimmedLote = lote.trim()
        val trimmedProdutoId = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        val trimmedObservacao = observacao.trim().take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
        val trimmedPallet = palletDetails.normalized()
        validateMovimentacaoFields(trimmedSku, trimmedDesc, trimmedLote, quantidade, numeroPaletes)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }

        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val docRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroDiarioId)
            .collection("movimentacoes").document(movimentacaoId)

        return try {
            val oldMov = runCatching {
                getDocumentOfflineSafe(docRef).toObject(
                    Movimentacao::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()

            val updates = mapOf<String, Any>(
                "sku" to trimmedSku,
                "descricao" to trimmedDesc,
                "lote" to trimmedLote,
                "quantidade" to quantidade,
                "numeroPaletes" to numeroPaletes,
                "produtoId" to trimmedProdutoId,
                "materiaPrima" to trimmedPallet.materiaPrima,
                "numeroPrensa" to trimmedPallet.numeroPrensa,
                "numeroOrdem" to trimmedPallet.numeroOrdem,
                "dataFabricacao" to trimmedPallet.dataFabricacao,
                "horaCriacao" to trimmedPallet.horaCriacao,
                "paleteMp" to trimmedPallet.paleteMp,
                "sscc" to trimmedPallet.sscc,
                "codigoBarras" to trimmedPallet.codigoBarras,
                "destinoSaida" to if (oldMov?.tipo == TipoMovimentacao.RETORNO.code) "" else destinoSaida.code,
                "observacao" to trimmedObservacao,
            )

            commitWriteOfflineSafe(
                docRef.set(updates, com.google.firebase.firestore.SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )

            if (oldMov != null && oldMov.tipo == TipoMovimentacao.SAIDA.code) {
                reconciliarEstoqueCaixasNaEdicaoSaida(
                    docRef = docRef,
                    oldMov = oldMov,
                    novoSku = trimmedSku,
                    novaDescricao = trimmedDesc,
                    novoLote = trimmedLote,
                    novaQuantidade = quantidade,
                    novoProdutoId = trimmedProdutoId,
                    preferredRuaId = preferredRuaId,
                )
            } else if (oldMov != null && oldMov.tipo == TipoMovimentacao.RETORNO.code) {
                reconciliarEstoqueCaixasNaEdicaoRetorno(
                    docRef = docRef,
                    oldMov = oldMov,
                    novoSku = trimmedSku,
                    novaDescricao = trimmedDesc,
                    novoLote = trimmedLote,
                    novaQuantidade = quantidade,
                    novoProdutoId = trimmedProdutoId,
                    preferredRuaId = preferredRuaId,
                )
            }

            if (oldMov != null) {
                val diffs = mutableListOf<String>()
                if (oldMov.sku != trimmedSku) diffs.add("SKU: ${oldMov.sku} → $trimmedSku")
                if (oldMov.descricao != trimmedDesc) diffs.add("Descrição alterada")
                if (oldMov.lote != trimmedLote) diffs.add("Lote: ${oldMov.lote.ifBlank { "—" }} → ${trimmedLote.ifBlank { "—" }}")
                if (oldMov.quantidade != quantidade) diffs.add("Qtd: ${oldMov.quantidade} → $quantidade")
                if (oldMov.numeroPaletes != numeroPaletes) diffs.add("Paletes: ${oldMov.numeroPaletes} → $numeroPaletes")
                val novoDest = if (oldMov.tipo == TipoMovimentacao.RETORNO.code) "" else destinoSaida.code
                if (oldMov.destinoSaida != novoDest) diffs.add("Destino: ${oldMov.destinoSaida.ifBlank { "—" }} → ${novoDest.ifBlank { "—" }}")
                if (oldMov.observacao != trimmedObservacao) diffs.add("Observação alterada")
                if (diffs.isNotEmpty()) {
                    registrarAuditoriaInterno(
                        entidade = EntidadeAuditoria.MOVIMENTACAO,
                        acao = AcaoAuditoria.EDICAO,
                        docId = movimentacaoId,
                        docPath = docRef.path,
                        parentId = registroDiarioId,
                        ownerUserId = targetUid,
                        titulo = "${if (oldMov.tipo == TipoMovimentacao.RETORNO.code) "Retorno" else "Saída"} • $trimmedSku",
                        resumo = diffs.joinToString(" • "),
                        dadosAnteriores = mapOf(
                            "sku" to oldMov.sku,
                            "descricao" to oldMov.descricao,
                            "lote" to oldMov.lote,
                            "quantidade" to oldMov.quantidade,
                            "numeroPaletes" to oldMov.numeroPaletes,
                            "produtoId" to oldMov.produtoId,
                            "destinoSaida" to oldMov.destinoSaida,
                            "observacao" to oldMov.observacao,
                        ),
                        dadosNovos = mapOf(
                            "sku" to trimmedSku,
                            "descricao" to trimmedDesc,
                            "lote" to trimmedLote,
                            "quantidade" to quantidade,
                            "numeroPaletes" to numeroPaletes,
                            "produtoId" to trimmedProdutoId,
                            "destinoSaida" to novoDest,
                            "observacao" to trimmedObservacao,
                        ),
                    )
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun getMovimentacoes(
        registroDiarioId: String,
        ownerUserId: String? = null,
    ): Result<List<Movimentacao>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(registroDiarioId)) {
            return Result.failure(IllegalArgumentException("Identificador do registro inválido."))
        }
        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val collectionRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroDiarioId)
            .collection("movimentacoes")
        return try {
            val snap = getQuerySnapshotOfflineSafe(collectionRef)
            val list = snap.toObjects(
                Movimentacao::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).filter { !it.excluido }.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collectionRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun getMovimentacoesFromLocalCache(
        registroDiarioId: String,
        ownerUserId: String? = null,
    ): List<Movimentacao> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        if (!isSafeDocId(registroDiarioId)) return emptyList()
        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val collectionRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroDiarioId)
            .collection("movimentacoes")
        return runCatching {
            val snap = collectionRef.get(Source.CACHE).await()
            snap.toObjects(
                Movimentacao::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).filter { !it.excluido }.sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
        }.getOrDefault(emptyList())
    }

    suspend fun excluirMovimentacao(
        registroDiarioId: String,
        movimentacaoId: String,
        ownerUserId: String? = null,
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(registroDiarioId) || !isSafeDocId(movimentacaoId)) {
            return Result.failure(IllegalArgumentException("Identificador do lançamento inválido."))
        }
        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val docRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroDiarioId)
            .collection("movimentacoes").document(movimentacaoId)
        return try {
            val mov = runCatching {
                getDocumentOfflineSafe(docRef).toObject(
                    Movimentacao::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()

            val softDelete = buildSoftDeletePayload(includeAtualizadoEm = false)
            commitWriteOfflineSafe(docRef.set(softDelete, SetOptions.merge()), OperationType.UPDATE, docRef.path)

            if (mov != null && mov.tipo == TipoMovimentacao.SAIDA.code && mov.estoqueBaixadoQtd > 0L) {
                runCatching {
                    restaurarEstoqueCaixasInterno(
                        ruaIdPreferencial = mov.estoqueRuaId,
                        sku = mov.sku,
                        descricao = mov.descricao,
                        lote = mov.lote,
                        quantidade = mov.estoqueBaixadoQtd,
                        produtoId = mov.produtoId,
                    )
                }
            } else if (mov != null && mov.tipo == TipoMovimentacao.RETORNO.code && mov.estoqueRetornadoQtd > 0L) {
                runCatching {
                    estornarRetornoEstoqueCaixasInterno(mov)
                }
            }

            if (mov != null) {
                registrarAuditoriaInterno(
                    entidade = EntidadeAuditoria.MOVIMENTACAO,
                    acao = AcaoAuditoria.EXCLUSAO,
                    docId = movimentacaoId,
                    docPath = docRef.path,
                    parentId = registroDiarioId,
                    ownerUserId = targetUid,
                    titulo = "${if (mov.tipo == TipoMovimentacao.RETORNO.code) "Retorno" else "Saída"} • ${mov.sku}",
                    resumo = "Lançamento ocultado: ${mov.descricao} (${mov.quantidade} un • ${mov.numeroPaletes} palete(s))",
                    dadosAnteriores = mapOf(
                        "sku" to mov.sku,
                        "descricao" to mov.descricao,
                        "lote" to mov.lote,
                        "quantidade" to mov.quantidade,
                        "numeroPaletes" to mov.numeroPaletes,
                    ),
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun cadastrarProduto(
        sku: String,
        nomeItem: String,
        categoriaId: String = "",
        categoriaNome: String = "",
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedSku = sku.trim()
        val trimmedNome = nomeItem.trim()
        val trimmedCatId = categoriaId.trim().take(64)
        val trimmedCatNome = categoriaNome.trim().take(60)
        validateProdutoFields(trimmedSku, trimmedNome)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        if ((trimmedCatId.isNotBlank() || trimmedCatNome.isNotBlank()) && !isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem definir categorias de produtos."))
        }
        val collectionRef = db.collection("produtos")
        val (autorNome, autorEmail) = resolveCurrentUserAuthor()
        return try {
            val existingSnap = getQuerySnapshotOfflineSafe(collectionRef)
            val existing = existingSnap.toObjects(ProdutoCatalogo::class.java).filter { !it.excluido }
            if (existing.any { it.sku.trim().equals(trimmedSku, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe um produto cadastrado com o SKU $trimmedSku."))
            }
            val readableProdId = resolveUniqueReadableDocId(
                collectionRef = collectionRef,
                baseId = buildProdutoBaseDocumentId(trimmedSku, trimmedNome),
                knownExistingIds = existingSnap.documents.map { it.id }.toSet(),
            )
            val docRef = collectionRef.document(readableProdId)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "sku" to trimmedSku,
                "nomeItem" to trimmedNome,
                "criadoPorNome" to autorNome,
                "criadoPorEmail" to autorEmail,
                "criadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            if (trimmedCatId.isNotBlank()) {
                payload["categoriaId"] = trimmedCatId
            }
            if (trimmedCatNome.isNotBlank()) {
                payload["categoriaNome"] = trimmedCatNome
            }
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.PRODUTO,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                titulo = "$trimmedSku • $trimmedNome",
                resumo = "Produto cadastrado${if (trimmedCatNome.isNotBlank()) " na categoria $trimmedCatNome" else ""}",
                dadosNovos = mapOf(
                    "sku" to trimmedSku,
                    "nomeItem" to trimmedNome,
                    "categoriaNome" to trimmedCatNome,
                ),
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarProduto(
        produto: ProdutoCatalogo,
        novoSku: String,
        novoNomeItem: String,
        novaCategoriaId: String? = null,
        novaCategoriaNome: String? = null,
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(produto.id)) {
            return Result.failure(IllegalArgumentException("ID do produto inválido para edição."))
        }
        val trimmedSku = novoSku.trim()
        val trimmedNome = novoNomeItem.trim()
        validateProdutoFields(trimmedSku, trimmedNome)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        val categoryProvided = novaCategoriaId != null || novaCategoriaNome != null
        val nextCatId = novaCategoriaId?.trim().orEmpty().take(64)
        val nextCatNome = novaCategoriaNome?.trim().orEmpty().take(60)
        val categoryChanged = categoryProvided && (
            nextCatId != produto.categoriaId.trim() ||
                nextCatNome != produto.categoriaNome.trim()
            )
        if (categoryChanged && !isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem alterar categorias de produtos."))
        }
        val collectionRef = db.collection("produtos")
        val docRef = collectionRef.document(produto.id)
        return try {
            val existing = getQuerySnapshotOfflineSafe(collectionRef)
                .toObjects(ProdutoCatalogo::class.java)
                .filter { !it.excluido }
            if (existing.any { it.id != produto.id && it.sku.trim().equals(trimmedSku, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe outro produto cadastrado com o SKU $trimmedSku."))
            }
            val updates = mutableMapOf<String, Any>(
                "sku" to trimmedSku,
                "nomeItem" to trimmedNome,
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            if (categoryChanged) {
                updates["categoriaId"] = nextCatId
                updates["categoriaNome"] = nextCatNome
            }
            commitWriteOfflineSafe(
                docRef.set(updates, SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )
            val diffs = mutableListOf<String>()
            if (produto.sku != trimmedSku) diffs.add("SKU: ${produto.sku} → $trimmedSku")
            if (produto.nomeItem != trimmedNome) diffs.add("Nome: ${produto.nomeItem} → $trimmedNome")
            if (categoryChanged) diffs.add("Categoria: ${produto.categoriaNome.ifBlank { "Sem" }} → ${nextCatNome.ifBlank { "Sem" }}")
            if (diffs.isNotEmpty()) {
                val ant = mutableMapOf<String, Any>(
                    "sku" to produto.sku,
                    "nomeItem" to produto.nomeItem,
                )
                val nov = mutableMapOf<String, Any>(
                    "sku" to trimmedSku,
                    "nomeItem" to trimmedNome,
                )
                if (categoryChanged) {
                    ant["categoriaId"] = produto.categoriaId
                    ant["categoriaNome"] = produto.categoriaNome
                    nov["categoriaId"] = nextCatId
                    nov["categoriaNome"] = nextCatNome
                }
                registrarAuditoriaInterno(
                    entidade = EntidadeAuditoria.PRODUTO,
                    acao = AcaoAuditoria.EDICAO,
                    docId = produto.id,
                    docPath = docRef.path,
                    titulo = "$trimmedSku • $trimmedNome",
                    resumo = diffs.joinToString(" • "),
                    dadosAnteriores = ant,
                    dadosNovos = nov,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun excluirProduto(produtoId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isSafeDocId(produtoId)) {
            return Result.failure(IllegalArgumentException("ID do produto inválido para exclusão."))
        }
        val docRef = db.collection("produtos").document(produtoId)
        return try {
            val oldProd = runCatching {
                getDocumentOfflineSafe(docRef).toObject(
                    ProdutoCatalogo::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.getOrNull()
            val softDelete = buildSoftDeletePayload(includeAtualizadoEm = true)
            commitWriteOfflineSafe(docRef.set(softDelete, SetOptions.merge()), OperationType.UPDATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.PRODUTO,
                acao = AcaoAuditoria.EXCLUSAO,
                docId = produtoId,
                docPath = docRef.path,
                titulo = if (oldProd != null) "${oldProd.sku} • ${oldProd.nomeItem}" else produtoId,
                resumo = "Produto ocultado do catálogo${if (!oldProd?.categoriaNome.isNullOrBlank()) " (Categoria: ${oldProd?.categoriaNome})" else ""}",
                dadosAnteriores = if (oldProd != null) {
                    mapOf(
                        "sku" to oldProd.sku,
                        "nomeItem" to oldProd.nomeItem,
                        "categoriaId" to oldProd.categoriaId,
                        "categoriaNome" to oldProd.categoriaNome,
                    )
                } else emptyMap(),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun migrarProdutosLocaisParaGlobal(): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val legacyCol = db.collection("users").document(uid).collection("produtos")
        val globalCol = db.collection("produtos")
        return try {
            val legacySnap = getQuerySnapshotOfflineSafe(legacyCol)
            if (legacySnap.isEmpty) {
                return Result.success(0)
            }
            val globalSnap = getQuerySnapshotOfflineSafe(globalCol)
            val existingSkus = globalSnap.toObjects(ProdutoCatalogo::class.java)
                .map { it.sku.trim().uppercase() }
                .toMutableSet()
            val existingGlobalIds = globalSnap.documents.map { it.id }.toMutableSet()
            val currentUser = auth.currentUser
            var migrated = 0
            for (legacyDoc in legacySnap.documents) {
                val prod = legacyDoc.toObject(
                    ProdutoCatalogo::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                val sku = prod?.sku?.trim().orEmpty()
                val nomeItem = prod?.nomeItem?.trim().orEmpty()
                if (sku.isNotBlank() && nomeItem.isNotBlank() && existingSkus.add(sku.uppercase())) {
                    val targetId = resolveNextUniqueDocId(
                        baseId = buildProdutoBaseDocumentId(sku, nomeItem),
                        existingOrReservedIds = existingGlobalIds,
                    )
                    val targetRef = globalCol.document(targetId)
                    val nomeAutor = prod?.criadoPorNome?.trim().orEmpty()
                        .ifBlank { currentUser?.displayName?.trim().orEmpty() }
                        .take(120)
                    val emailAutor = prod?.criadoPorEmail?.trim().orEmpty()
                        .ifBlank { currentUser?.email?.trim().orEmpty() }
                        .take(160)
                    val criadoEmValue: Any = if (legacyDoc.metadata.hasPendingWrites() || prod?.criadoEm == null) {
                        FieldValue.serverTimestamp()
                    } else {
                        prod.criadoEm
                    }
                    commitWriteOfflineSafe(
                        targetRef.set(
                            mapOf(
                                "userId" to uid,
                                "sku" to sku.take(64),
                                "nomeItem" to nomeItem.take(160),
                                "criadoPorNome" to nomeAutor,
                                "criadoPorEmail" to emailAutor,
                                "criadoEm" to criadoEmValue,
                                "atualizadoEm" to FieldValue.serverTimestamp(),
                            )
                        ),
                        OperationType.CREATE,
                        targetRef.path,
                    )
                    migrated++
                }
                commitWriteOfflineSafe(
                    legacyDoc.reference.delete(),
                    OperationType.DELETE,
                    legacyDoc.reference.path,
                )
            }
            Result.success(migrated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, globalCol.path, auth)
            Result.failure(e)
        }
    }

    suspend fun cadastrarCategoria(
        nome: String,
        contaEstoqueCaixas: Boolean = false,
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem criar categorias."))
        }
        val trimmedNome = nome.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH..TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "O nome da categoria deve ter entre ${TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH} e ${TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH} caracteres."
                )
            )
        }
        val collectionRef = db.collection("categorias")
        return try {
            val existingSnap = getQuerySnapshotServerPreferred(collectionRef)
            val existing = existingSnap.toObjects(CategoriaItem::class.java).filter { !it.excluido }
            if (existing.any { normalizarTextoBusca(it.nome) == normalizarTextoBusca(trimmedNome) }) {
                return Result.failure(IllegalArgumentException("Já existe uma categoria com o nome \"$trimmedNome\"."))
            }
            val knownIds = existingSnap.documents.map { it.id }.toMutableSet()
            val candidateId = resolveUniqueReadableDocId(
                collectionRef = collectionRef,
                baseId = buildCategoriaBaseDocumentId(trimmedNome),
                knownExistingIds = knownIds,
            )
            val docRef = collectionRef.document(candidateId)
            val payload = mapOf(
                "userId" to uid,
                "nome" to trimmedNome,
                "contaEstoqueCaixas" to contaEstoqueCaixas,
                "criadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CATEGORIA,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                titulo = trimmedNome,
                resumo = "Categoria criada${if (contaEstoqueCaixas) " (contabiliza estoque de caixas)" else ""}",
                dadosNovos = mapOf("nome" to trimmedNome, "contaEstoqueCaixas" to contaEstoqueCaixas),
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarCategoria(
        categoriaId: String,
        novoNome: String,
        contaEstoqueCaixas: Boolean,
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem editar categorias."))
        }
        if (!isSafeDocId(categoriaId)) {
            return Result.failure(IllegalArgumentException("Identificador da categoria inválido."))
        }
        val trimmedNome = novoNome.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH..TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "O nome da categoria deve ter entre ${TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH} e ${TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH} caracteres."
                )
            )
        }
        val collectionRef = db.collection("categorias")
        val docRef = collectionRef.document(categoriaId)
        return try {
            val oldCat = runCatching {
                getDocumentOfflineSafe(docRef).toObject(CategoriaItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
            val existing = getQuerySnapshotOfflineSafe(collectionRef).toObjects(CategoriaItem::class.java).filter { !it.excluido }
            if (existing.any { it.id != categoriaId && normalizarTextoBusca(it.nome) == normalizarTextoBusca(trimmedNome) }) {
                return Result.failure(IllegalArgumentException("Já existe outra categoria com o nome \"$trimmedNome\"."))
            }
            commitWriteOfflineSafe(
                docRef.set(
                    mapOf(
                        "nome" to trimmedNome,
                        "contaEstoqueCaixas" to contaEstoqueCaixas,
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ),
                OperationType.UPDATE,
                docRef.path,
            )
            // Mantém categoriaNome sincronizado nos produtos que usam esta categoria
            val produtosAfetados = runCatching {
                getQuerySnapshotOfflineSafe(
                    db.collection("produtos").whereEqualTo("categoriaId", categoriaId)
                ).documents
            }.getOrDefault(emptyList())
            produtosAfetados.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { prodDoc ->
                    batch.set(
                        prodDoc.reference,
                        mapOf(
                            "categoriaNome" to trimmedNome,
                            "atualizadoEm" to FieldValue.serverTimestamp(),
                        ),
                        SetOptions.merge(),
                    )
                }
                commitWriteOfflineSafe(batch.commit(), OperationType.UPDATE, "produtos")
            }
            if (oldCat != null) {
                val diffs = mutableListOf<String>()
                if (oldCat.nome != trimmedNome) diffs.add("Nome: ${oldCat.nome} → $trimmedNome")
                if (oldCat.contaEstoqueCaixas != contaEstoqueCaixas) {
                    diffs.add("Estoque caixas: ${if (oldCat.contaEstoqueCaixas) "Sim" else "Não"} → ${if (contaEstoqueCaixas) "Sim" else "Não"}")
                }
                if (diffs.isNotEmpty()) {
                    registrarAuditoriaInterno(
                        entidade = EntidadeAuditoria.CATEGORIA,
                        acao = AcaoAuditoria.EDICAO,
                        docId = categoriaId,
                        docPath = docRef.path,
                        titulo = trimmedNome,
                        resumo = diffs.joinToString(" • "),
                        dadosAnteriores = mapOf("nome" to oldCat.nome, "contaEstoqueCaixas" to oldCat.contaEstoqueCaixas),
                        dadosNovos = mapOf("nome" to trimmedNome, "contaEstoqueCaixas" to contaEstoqueCaixas),
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun excluirCategoria(categoriaId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem excluir categorias."))
        }
        if (!isSafeDocId(categoriaId)) {
            return Result.failure(IllegalArgumentException("Identificador da categoria inválido."))
        }
        val docRef = db.collection("categorias").document(categoriaId)
        return try {
            val oldCat = runCatching {
                getDocumentOfflineSafe(docRef).toObject(CategoriaItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
            val softDelete = buildSoftDeletePayload(includeAtualizadoEm = true)
            commitWriteOfflineSafe(docRef.set(softDelete, SetOptions.merge()), OperationType.UPDATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CATEGORIA,
                acao = AcaoAuditoria.EXCLUSAO,
                docId = categoriaId,
                docPath = docRef.path,
                titulo = oldCat?.nome?.ifBlank { categoriaId } ?: categoriaId,
                resumo = "Categoria ocultada (vínculo com produtos preservado para restauração)",
                dadosAnteriores = if (oldCat != null) {
                    mapOf("nome" to oldCat.nome, "contaEstoqueCaixas" to oldCat.contaEstoqueCaixas)
                } else emptyMap(),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun migrarCategoriasPadrao(): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.success(0)
        }
        val globalCol = db.collection("categorias")
        val seedDocRef = db.collection("configuracoes").document("categorias_seed")
        return try {
            val seedSnap = getDocumentServerPreferred(seedDocRef)
            if (seedSnap.exists()) {
                return Result.success(0)
            }
            val globalSnap = getQuerySnapshotServerPreferred(globalCol)
            val existingNames = globalSnap.toObjects(CategoriaItem::class.java)
                .map { normalizarTextoBusca(it.nome) }
                .toMutableSet()
            var created = 0
            for (padrao in TurnoLogDefaults.categoriasPadrao) {
                if (existingNames.add(normalizarTextoBusca(padrao.nome))) {
                    val targetRef = globalCol.document(padrao.id)
                    if (!getDocumentServerPreferred(targetRef).exists()) {
                        try {
                            commitWriteOfflineSafe(
                                targetRef.set(
                                    mapOf(
                                        "userId" to uid,
                                        "nome" to padrao.nome,
                                        "contaEstoqueCaixas" to padrao.contaEstoqueCaixas,
                                        "criadoEm" to FieldValue.serverTimestamp(),
                                        "atualizadoEm" to FieldValue.serverTimestamp(),
                                    )
                                ),
                                OperationType.CREATE,
                                targetRef.path,
                            )
                            created++
                        } catch (e: FirebaseFirestoreException) {
                            val existsOnServer = runCatching {
                                targetRef.get(Source.SERVER).await().exists()
                            }.getOrDefault(false)
                            if (!existsOnServer) throw e
                        }
                    }
                }
            }
            commitWriteOfflineSafe(
                seedDocRef.set(
                    mapOf(
                        "initialized" to true,
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    )
                ),
                OperationType.CREATE,
                seedDocRef.path,
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, globalCol.path, auth)
            Result.failure(e)
        }
    }

    suspend fun cadastrarSetor(
        nome: String,
        categoriasPermitidas: List<String> = emptyList(),
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem cadastrar setores."))
        }
        val trimmedNome = nome.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH..TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "O nome do setor deve ter entre ${TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH} e ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
                )
            )
        }
        val cleanCategorias = categoriasPermitidas
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(TurnoLogLimits.MAX_CATEGORIAS_PERMITIDAS_POR_SETOR)
        val collectionRef = db.collection("setores")
        return try {
            val existingSnap = getQuerySnapshotServerPreferred(collectionRef)
            val existing = existingSnap.toObjects(SetorCadastrado::class.java).filter { !it.excluido }
            if (existing.any { it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe um setor cadastrado com o nome \"$trimmedNome\"."))
            }
            val knownIds = existingSnap.documents.map { it.id }.toMutableSet()
            val payload = mapOf(
                "userId" to uid,
                "nome" to trimmedNome,
                "categoriasPermitidas" to cleanCategorias,
                "criadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            var candidateId = resolveUniqueReadableDocId(
                collectionRef = collectionRef,
                baseId = buildSetorBaseDocumentId(trimmedNome),
                knownExistingIds = knownIds,
            )
            var docRef = collectionRef.document(candidateId)
            try {
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && isOnlineProvider()) {
                    val serverSnap = runCatching { collectionRef.get(Source.SERVER).await() }.getOrNull()
                    if (serverSnap != null) {
                        val serverSetores = serverSnap.toObjects(SetorCadastrado::class.java)
                        if (serverSetores.any { it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                            return Result.failure(
                                IllegalArgumentException("Já existe um setor cadastrado com o nome \"$trimmedNome\".")
                            )
                        }
                        val serverIds = serverSnap.documents.map { it.id }.toMutableSet()
                        if (candidateId in serverIds) {
                            candidateId = resolveUniqueReadableDocId(
                                collectionRef = collectionRef,
                                baseId = buildSetorBaseDocumentId(trimmedNome),
                                knownExistingIds = serverIds,
                            )
                            docRef = collectionRef.document(candidateId)
                            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
                        } else {
                            throw e
                        }
                    } else {
                        throw e
                    }
                } else {
                    throw e
                }
            }
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.SETOR,
                acao = AcaoAuditoria.CRIACAO,
                docId = docRef.id,
                docPath = docRef.path,
                titulo = trimmedNome,
                resumo = "Setor criado (${cleanCategorias.size} categoria(s) permitida(s))",
                dadosNovos = mapOf("nome" to trimmedNome),
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarSetor(
        setorId: String,
        novoNome: String,
        categoriasPermitidas: List<String>? = null,
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem editar setores."))
        }
        if (!isSafeDocId(setorId)) {
            return Result.failure(IllegalArgumentException("ID do setor inválido para edição."))
        }
        val trimmedNome = novoNome.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH..TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "O nome do setor deve ter entre ${TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH} e ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
                )
            )
        }
        val collectionRef = db.collection("setores")
        val docRef = collectionRef.document(setorId)
        return try {
            val oldSetor = runCatching {
                getDocumentOfflineSafe(docRef).toObject(SetorCadastrado::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
            val existing = getQuerySnapshotOfflineSafe(collectionRef)
                .toObjects(SetorCadastrado::class.java)
                .filter { !it.excluido }
            if (existing.any { it.id != setorId && it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe outro setor cadastrado com o nome \"$trimmedNome\"."))
            }
            val cleanNewCats = categoriasPermitidas
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.distinct()
                ?.take(TurnoLogLimits.MAX_CATEGORIAS_PERMITIDAS_POR_SETOR)
            val updates = mutableMapOf<String, Any>(
                "nome" to trimmedNome,
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            if (cleanNewCats != null) {
                updates["categoriasPermitidas"] = cleanNewCats
            }
            commitWriteOfflineSafe(
                docRef.set(updates, SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )
            if (oldSetor != null) {
                val diffs = mutableListOf<String>()
                if (oldSetor.nome != trimmedNome) diffs.add("Nome: ${oldSetor.nome} → $trimmedNome")
                if (cleanNewCats != null && oldSetor.categoriasPermitidas != cleanNewCats) {
                    diffs.add("Categorias permitidas atualizadas")
                }
                if (diffs.isNotEmpty()) {
                    val ant = mutableMapOf<String, Any>("nome" to oldSetor.nome)
                    val nov = mutableMapOf<String, Any>("nome" to trimmedNome)
                    if (cleanNewCats != null) {
                        ant["categoriasPermitidas"] = oldSetor.categoriasPermitidas
                        nov["categoriasPermitidas"] = cleanNewCats
                    }
                    registrarAuditoriaInterno(
                        entidade = EntidadeAuditoria.SETOR,
                        acao = AcaoAuditoria.EDICAO,
                        docId = setorId,
                        docPath = docRef.path,
                        titulo = trimmedNome,
                        resumo = diffs.joinToString(" • "),
                        dadosAnteriores = ant,
                        dadosNovos = nov,
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun excluirSetor(setorId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.failure(IllegalAccessException("Somente contas DEV ou ADMIN podem excluir setores."))
        }
        if (!isSafeDocId(setorId)) {
            return Result.failure(IllegalArgumentException("ID do setor inválido."))
        }
        val docRef = db.collection("setores").document(setorId)
        return try {
            val oldSetor = runCatching {
                getDocumentOfflineSafe(docRef).toObject(SetorCadastrado::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
            val softDelete = buildSoftDeletePayload(includeAtualizadoEm = true)
            commitWriteOfflineSafe(docRef.set(softDelete, SetOptions.merge()), OperationType.UPDATE, docRef.path)
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.SETOR,
                acao = AcaoAuditoria.EXCLUSAO,
                docId = setorId,
                docPath = docRef.path,
                titulo = oldSetor?.nome?.ifBlank { setorId } ?: setorId,
                resumo = "Setor ocultado da lista de setores",
                dadosAnteriores = if (oldSetor != null) {
                    mapOf("nome" to oldSetor.nome, "categoriasPermitidas" to oldSetor.categoriasPermitidas)
                } else emptyMap(),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun migrarSetoresLocaisEPadroesParaGlobal(): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserAdminOrDev()) {
            return Result.success(0)
        }
        val legacyCol = db.collection("users").document(uid).collection("setores")
        val globalCol = db.collection("setores")
        val seedDocRef = db.collection("configuracoes").document("setores_seed")
        return try {
            val legacySnap = getQuerySnapshotServerPreferred(legacyCol)
            val globalSnap = getQuerySnapshotServerPreferred(globalCol)
            val existingNames = globalSnap.toObjects(SetorCadastrado::class.java)
                .map { it.nome.trim().lowercase() }
                .toMutableSet()
            val existingGlobalSetorIds = globalSnap.documents.map { it.id }.toMutableSet()
            var migrated = 0

            for (legacyDoc in legacySnap.documents) {
                val setor = legacyDoc.toObject(
                    SetorCadastrado::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                val nome = setor?.nome?.trim().orEmpty()
                if (nome.length in TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH..TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH &&
                    existingNames.add(nome.lowercase())
                ) {
                    val targetId = resolveNextUniqueDocId(
                        baseId = buildSetorBaseDocumentId(nome),
                        existingOrReservedIds = existingGlobalSetorIds,
                    )
                    val targetRef = globalCol.document(targetId)
                    val criadoEmValue: Any = if (legacyDoc.metadata.hasPendingWrites() || setor?.criadoEm == null) {
                        FieldValue.serverTimestamp()
                    } else {
                        setor.criadoEm
                    }
                    commitWriteOfflineSafe(
                        targetRef.set(
                            mapOf(
                                "userId" to uid,
                                "nome" to nome,
                                "categoriasPermitidas" to TurnoLogDefaults.categoriasPermitidasPadraoPorSetor(nome),
                                "criadoEm" to criadoEmValue,
                                "atualizadoEm" to FieldValue.serverTimestamp(),
                            )
                        ),
                        OperationType.CREATE,
                        targetRef.path,
                    )
                    migrated++
                }
                commitWriteOfflineSafe(
                    legacyDoc.reference.delete(),
                    OperationType.DELETE,
                    legacyDoc.reference.path,
                )
            }

            val seedSnap = getDocumentServerPreferred(seedDocRef)
            if (!seedSnap.exists()) {
                for (padrao in TurnoLogDefaults.setoresPadrao) {
                    if (existingNames.add(padrao.trim().lowercase())) {
                        val docId = buildDefaultSetorDocumentId(padrao)
                        val targetRef = globalCol.document(docId)
                        if (!getDocumentServerPreferred(targetRef).exists()) {
                            try {
                                commitWriteOfflineSafe(
                                    targetRef.set(
                                        mapOf(
                                            "userId" to uid,
                                            "nome" to padrao,
                                            "categoriasPermitidas" to TurnoLogDefaults.categoriasPermitidasPadraoPorSetor(padrao),
                                            "criadoEm" to FieldValue.serverTimestamp(),
                                            "atualizadoEm" to FieldValue.serverTimestamp(),
                                        )
                                    ),
                                    OperationType.CREATE,
                                    targetRef.path,
                                )
                                migrated++
                            } catch (e: FirebaseFirestoreException) {
                                // Se outro usuário criou este mesmo setor padrão em paralelo, ignora com segurança.
                                val existsOnServer = runCatching {
                                    targetRef.get(Source.SERVER).await().exists()
                                }.getOrDefault(false)
                                if (!existsOnServer) {
                                    throw e
                                }
                            }
                        }
                    }
                }
                commitWriteOfflineSafe(
                    seedDocRef.set(
                        mapOf(
                            "initialized" to true,
                            "atualizadoEm" to FieldValue.serverTimestamp(),
                        )
                    ),
                    OperationType.CREATE,
                    seedDocRef.path,
                )
            }

            Result.success(migrated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, globalCol.path, auth)
            Result.failure(e)
        }
    }

    suspend fun migrarIdsLegiveisNoFirebase(
        excludeRegistroIds: Set<String> = emptySet(),
    ): Result<ReadableIdsMigrationSummary> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isOnlineProvider()) {
            return Result.failure(IllegalStateException("Aguardando conexão online para migrar identificadores."))
        }

        var setoresMigrados = 0
        var produtosMigrados = 0
        var registrosMigrados = 0
        var movimentacoesMigradas = 0

        val adminOrDev = isCurrentUserAdminOrDev()

        return try {
            // 1) Setores globais (/setores) - exclusivo DEV/ADMIN
            if (adminOrDev) {
                val setoresCol = db.collection("setores")
                val setoresSnap = getQuerySnapshotServerPreferred(setoresCol)
                val usedSetorIds = setoresSnap.documents.map { it.id }.toMutableSet()
                val readableSetorNames = setoresSnap.documents
                    .filter { isReadableSetorDocumentId(it.id) }
                    .mapNotNull { it.getString("nome")?.trim()?.lowercase() }
                    .toMutableSet()

                for (doc in setoresSnap.documents) {
                    if (isReadableSetorDocumentId(doc.id)) continue
                    val setor = doc.toObject(
                        SetorCadastrado::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ) ?: continue
                    val nome = setor.nome.trim().take(TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH)
                    if (nome.length < TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH) continue
                    val normalizedNome = nome.lowercase()

                    if (readableSetorNames.add(normalizedNome)) {
                        val isPadrao = TurnoLogDefaults.setoresPadrao.any { it.trim().equals(nome, ignoreCase = true) }
                        val baseId = if (isPadrao) buildDefaultSetorDocumentId(nome) else buildSetorBaseDocumentId(nome)
                        val newSetorId = resolveNextUniqueDocId(baseId, usedSetorIds)
                        val newSetorRef = setoresCol.document(newSetorId)
                        if (!getDocumentServerPreferred(newSetorRef).exists()) {
                            val criadoEmValue: Any = if (doc.metadata.hasPendingWrites() || setor.criadoEm == null) {
                                FieldValue.serverTimestamp()
                            } else {
                                setor.criadoEm
                            }
                            val atualizadoEmValue: Any = if (doc.metadata.hasPendingWrites() || setor.atualizadoEm == null) {
                                FieldValue.serverTimestamp()
                            } else {
                                setor.atualizadoEm
                            }
                            val catsPermitidas = setor.categoriasPermitidas
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                                .take(TurnoLogLimits.MAX_CATEGORIAS_PERMITIDAS_POR_SETOR)
                                .ifEmpty { TurnoLogDefaults.categoriasPermitidasPadraoPorSetor(nome) }
                            commitWriteOnlineConfirmed(
                                newSetorRef.set(
                                    mapOf(
                                        "userId" to uid,
                                        "nome" to nome,
                                        "categoriasPermitidas" to catsPermitidas,
                                        "criadoEm" to criadoEmValue,
                                        "atualizadoEm" to atualizadoEmValue,
                                    )
                                ),
                                OperationType.CREATE,
                                newSetorRef.path,
                            )
                        }
                        setoresMigrados++
                    }
                    commitWriteOnlineConfirmed(doc.reference.delete(), OperationType.DELETE, doc.reference.path)
                    releaseReservedDocId(setoresCol.path, doc.id)
                }
            }

            // 2) Catálogo global de produtos (/produtos)
            val produtosCol = db.collection("produtos")
            val produtosSnap = getQuerySnapshotOfflineSafe(produtosCol)
            val usedProdutoIds = produtosSnap.documents.map { it.id }.toMutableSet()
            val readableProductIdBySku = mutableMapOf<String, String>()
            val allActiveProductIds = mutableSetOf<String>()
            val migratedProdIdMap = mutableMapOf<String, String>()

            for (doc in produtosSnap.documents) {
                if (isReadableProdutoDocumentId(doc.id)) {
                    allActiveProductIds.add(doc.id)
                    val skuKey = doc.getString("sku")?.trim()?.uppercase().orEmpty()
                    if (skuKey.isNotBlank()) {
                        readableProductIdBySku.putIfAbsent(skuKey, doc.id)
                    }
                }
            }

            for (doc in produtosSnap.documents) {
                if (isReadableProdutoDocumentId(doc.id)) continue
                val prod = doc.toObject(
                    ProdutoCatalogo::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ) ?: continue
                if (!adminOrDev && (prod.categoriaId.isNotBlank() || prod.categoriaNome.isNotBlank())) {
                    continue
                }
                val sku = prod.sku.trim().take(TurnoLogLimits.MAX_SKU_LENGTH)
                val nomeItem = prod.nomeItem.trim().take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
                if (sku.isBlank() || nomeItem.isBlank()) continue
                val skuKey = sku.uppercase()

                val existingReadableId = readableProductIdBySku[skuKey]
                if (existingReadableId != null) {
                    migratedProdIdMap[doc.id] = existingReadableId
                } else {
                    val newProdId = resolveNextUniqueDocId(
                        baseId = buildProdutoBaseDocumentId(sku, nomeItem),
                        existingOrReservedIds = usedProdutoIds,
                    )
                    val newProdRef = produtosCol.document(newProdId)
                    if (!getDocumentOfflineSafe(newProdRef).exists()) {
                        val criadoEmValue: Any = if (doc.metadata.hasPendingWrites() || prod.criadoEm == null) {
                            FieldValue.serverTimestamp()
                        } else {
                            prod.criadoEm
                        }
                        val atualizadoEmValue: Any = if (doc.metadata.hasPendingWrites() || prod.atualizadoEm == null) {
                            FieldValue.serverTimestamp()
                        } else {
                            prod.atualizadoEm
                        }
                        val payload = mutableMapOf<String, Any>(
                            "userId" to uid,
                            "sku" to sku,
                            "nomeItem" to nomeItem,
                            "criadoEm" to criadoEmValue,
                            "atualizadoEm" to atualizadoEmValue,
                        )
                        if (adminOrDev && prod.categoriaId.isNotBlank()) {
                            payload["categoriaId"] = prod.categoriaId.trim().take(64)
                        }
                        if (adminOrDev && prod.categoriaNome.isNotBlank()) {
                            payload["categoriaNome"] = prod.categoriaNome.trim().take(60)
                        }
                        if (prod.criadoPorNome.isNotBlank()) {
                            payload["criadoPorNome"] = prod.criadoPorNome.trim().take(120)
                        }
                        if (prod.criadoPorEmail.isNotBlank()) {
                            payload["criadoPorEmail"] = prod.criadoPorEmail.trim().take(160)
                        }
                        commitWriteOfflineSafe(newProdRef.set(payload), OperationType.CREATE, newProdRef.path)
                    }
                    readableProductIdBySku[skuKey] = newProdId
                    allActiveProductIds.add(newProdId)
                    migratedProdIdMap[doc.id] = newProdId
                    produtosMigrados++
                }
                commitWriteOfflineSafe(doc.reference.delete(), OperationType.DELETE, doc.reference.path)
                releaseReservedDocId(produtosCol.path, doc.id)
            }

            // 3) Registros diários e movimentações
            val registrosQuery: Query = if (adminOrDev) {
                db.collectionGroup("registros_diarios")
            } else {
                db.collection("users").document(uid).collection("registros_diarios")
            }
            val registrosSnap = try {
                getQuerySnapshotOfflineSafe(registrosQuery)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                getQuerySnapshotOfflineSafe(
                    db.collection("users").document(uid).collection("registros_diarios")
                )
            }

            val usedRegIdsByOwner = mutableMapOf<String, MutableSet<String>>()
            for (regDoc in registrosSnap.documents) {
                val ownerUid = regDoc.reference.parent.parent?.id?.takeIf { it.isNotBlank() }
                    ?: regDoc.getString("userId")?.takeIf { it.isNotBlank() }
                    ?: uid
                usedRegIdsByOwner.getOrPut(ownerUid) { mutableSetOf() }.add(regDoc.id)
            }

            for (regDoc in registrosSnap.documents) {
                if (regDoc.id in excludeRegistroIds) {
                    continue
                }
                val reg = regDoc.toObject(
                    RegistroDiario::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ) ?: continue
                val ownerUid = regDoc.reference.parent.parent?.id?.takeIf { it.isNotBlank() }
                    ?: reg.userId.ifBlank { uid }
                val trimmedData = reg.dataReferencia.trim()
                val trimmedTurno = reg.turno.trim()
                val trimmedSetor = reg.setor.trim()
                if (!isValidIsoDate(trimmedData) ||
                    trimmedTurno !in TurnoLogDefaults.turnos ||
                    trimmedSetor.length !in TurnoLogLimits.MIN_REGISTRO_SETOR_LENGTH..TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH
                ) {
                    continue
                }

                val oldMovsCol = regDoc.reference.collection("movimentacoes")
                val movsSnap = getQuerySnapshotOfflineSafe(oldMovsCol)

                if (!isReadableRegistroDocumentId(regDoc.id)) {
                    val ownerRegIds = usedRegIdsByOwner.getOrPut(ownerUid) { mutableSetOf() }
                    val newRegId = resolveNextUniqueDocId(
                        baseId = buildRegistroBaseDocumentId(trimmedSetor, trimmedTurno, trimmedData),
                        existingOrReservedIds = ownerRegIds,
                    )
                    val newRegRef = db.collection("users").document(ownerUid)
                        .collection("registros_diarios").document(newRegId)

                    val criadoEmValue: Any = if (regDoc.metadata.hasPendingWrites() || reg.criadoEm == null) {
                        FieldValue.serverTimestamp()
                    } else {
                        reg.criadoEm
                    }
                    val atualizadoEmValue: Any = if (regDoc.metadata.hasPendingWrites() || reg.atualizadoEm == null) {
                        FieldValue.serverTimestamp()
                    } else {
                        reg.atualizadoEm
                    }
                    val regPayload = mutableMapOf<String, Any>(
                        "userId" to ownerUid,
                        "dataReferencia" to trimmedData,
                        "turno" to trimmedTurno,
                        "setor" to trimmedSetor,
                        "criadoEm" to criadoEmValue,
                        "atualizadoEm" to atualizadoEmValue,
                    )
                    if (reg.criadoPorNome.isNotBlank()) {
                        regPayload["criadoPorNome"] = reg.criadoPorNome.trim().take(120)
                    }
                    if (reg.criadoPorEmail.isNotBlank()) {
                        regPayload["criadoPorEmail"] = reg.criadoPorEmail.trim().take(160)
                    }

                    // Cria o registro pai primeiro (exigido pelas regras ao gravar movimentações)
                    commitWriteOfflineSafe(newRegRef.set(regPayload), OperationType.CREATE, newRegRef.path)

                    val usedNewMovIds = mutableSetOf<String>()
                    val newMovWrites = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
                    val oldMovDocsToDelete = mutableListOf<DocumentReference>()
                    var skippedInvalidMov = false

                    for (movDoc in movsSnap.documents) {
                        val mov = movDoc.toObject(
                            Movimentacao::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                        if (mov == null ||
                            (mov.tipo != TipoMovimentacao.SAIDA.code && mov.tipo != TipoMovimentacao.RETORNO.code) ||
                            validateMovimentacaoFields(
                                mov.sku.trim(),
                                mov.descricao.trim(),
                                mov.lote.trim(),
                                mov.quantidade,
                                mov.numeroPaletes,
                            ) != null
                        ) {
                            skippedInvalidMov = true
                            continue
                        }

                        val newMovId = chooseReadableMovimentacaoId(
                            oldId = movDoc.id,
                            mov = mov,
                            usedMovIds = usedNewMovIds,
                        )
                        val resolvedProdId = resolveMigratedProdutoId(
                            currentProdId = mov.produtoId,
                            sku = mov.sku,
                            migratedProdIdMap = migratedProdIdMap,
                            readableProductIdBySku = readableProductIdBySku,
                            allActiveProductIds = allActiveProductIds,
                        )
                        val movPayload = buildMigratedMovimentacaoPayload(
                            ownerUid = ownerUid,
                            registroDiarioId = newRegId,
                            mov = mov,
                            resolvedProdutoId = resolvedProdId,
                            hasPendingWrites = movDoc.metadata.hasPendingWrites(),
                        )
                        newMovWrites.add(newRegRef.collection("movimentacoes").document(newMovId) to movPayload)
                        oldMovDocsToDelete.add(movDoc.reference)
                    }

                    for (chunk in newMovWrites.chunked(400)) {
                        val batch = db.batch()
                        chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                        commitWriteOfflineSafe(batch.commit(), OperationType.CREATE, newRegRef.path)
                        movimentacoesMigradas += chunk.size
                    }

                    for (chunk in oldMovDocsToDelete.chunked(400)) {
                        val batch = db.batch()
                        chunk.forEach { ref -> batch.delete(ref) }
                        commitWriteOfflineSafe(batch.commit(), OperationType.DELETE, regDoc.reference.path)
                    }

                    if (!skippedInvalidMov) {
                        commitWriteOfflineSafe(regDoc.reference.delete(), OperationType.DELETE, regDoc.reference.path)
                        releaseReservedDocId(regDoc.reference.parent.path, regDoc.id)
                    }
                    registrosMigrados++
                } else {
                    val usedMovIds = movsSnap.documents.map { it.id }.toMutableSet()
                    for (movDoc in movsSnap.documents) {
                        val mov = movDoc.toObject(
                            Movimentacao::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: continue
                        val resolvedProdId = resolveMigratedProdutoId(
                            currentProdId = mov.produtoId,
                            sku = mov.sku,
                            migratedProdIdMap = migratedProdIdMap,
                            readableProductIdBySku = readableProductIdBySku,
                            allActiveProductIds = allActiveProductIds,
                        )

                        if (!isReadableMovimentacaoDocumentId(movDoc.id)) {
                            if ((mov.tipo != TipoMovimentacao.SAIDA.code && mov.tipo != TipoMovimentacao.RETORNO.code) ||
                                validateMovimentacaoFields(
                                    mov.sku.trim(),
                                    mov.descricao.trim(),
                                    mov.lote.trim(),
                                    mov.quantidade,
                                    mov.numeroPaletes,
                                ) != null
                            ) {
                                continue
                            }
                            val newMovId = chooseReadableMovimentacaoId(
                                oldId = movDoc.id,
                                mov = mov,
                                usedMovIds = usedMovIds,
                            )
                            val newMovRef = oldMovsCol.document(newMovId)
                            val movPayload = buildMigratedMovimentacaoPayload(
                                ownerUid = ownerUid,
                                registroDiarioId = regDoc.id,
                                mov = mov,
                                resolvedProdutoId = resolvedProdId,
                                hasPendingWrites = movDoc.metadata.hasPendingWrites(),
                            )
                            commitWriteOfflineSafe(newMovRef.set(movPayload), OperationType.CREATE, newMovRef.path)
                            commitWriteOfflineSafe(movDoc.reference.delete(), OperationType.DELETE, movDoc.reference.path)
                            releaseReservedDocId(oldMovsCol.path, movDoc.id)
                            movimentacoesMigradas++
                        } else if (resolvedProdId.isNotBlank() && resolvedProdId != mov.produtoId) {
                            commitWriteOfflineSafe(
                                movDoc.reference.set(mapOf("produtoId" to resolvedProdId), SetOptions.merge()),
                                OperationType.UPDATE,
                                movDoc.reference.path,
                            )
                        }
                    }
                }
            }

            Result.success(
                ReadableIdsMigrationSummary(
                    setoresMigrados = setoresMigrados,
                    produtosMigrados = produtosMigrados,
                    registrosMigrados = registrosMigrados,
                    movimentacoesMigradas = movimentacoesMigradas,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/registros_diarios", auth)
            Result.failure(e)
        }
    }

    private fun chooseReadableMovimentacaoId(
        oldId: String,
        mov: Movimentacao,
        usedMovIds: MutableSet<String>,
    ): String {
        if (isReadableMovimentacaoDocumentId(oldId) && usedMovIds.add(oldId)) {
            return oldId
        }
        val tipo = TipoMovimentacao.fromCode(mov.tipo)
        if (oldId.startsWith("pal_sscc_") || oldId.startsWith("pal_key_")) {
            val deterministic = buildPalletUniqueDocumentId(
                tipo = tipo,
                descricao = mov.descricao.trim(),
                lote = mov.lote.trim(),
                palletDetails = mov.palletDetails.normalized(),
            )?.takeIf(::isSafeDocId)
            if (deterministic != null && usedMovIds.add(deterministic)) {
                return deterministic
            }
        }
        return resolveNextUniqueDocId(
            baseId = buildMovimentacaoReadableBaseId(
                tipo = tipo,
                sku = mov.sku.trim(),
                lote = mov.lote.trim(),
            ),
            existingOrReservedIds = usedMovIds,
        )
    }

    private fun resolveMigratedProdutoId(
        currentProdId: String,
        sku: String,
        migratedProdIdMap: Map<String, String>,
        readableProductIdBySku: Map<String, String>,
        allActiveProductIds: Set<String>,
    ): String {
        val trimmed = currentProdId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        if (trimmed.isNotBlank()) {
            migratedProdIdMap[trimmed]?.let { return it }
            if (trimmed in allActiveProductIds) return trimmed
        }
        val skuKey = sku.trim().uppercase()
        return readableProductIdBySku[skuKey] ?: trimmed
    }

    private fun buildMigratedMovimentacaoPayload(
        ownerUid: String,
        registroDiarioId: String,
        mov: Movimentacao,
        resolvedProdutoId: String,
        hasPendingWrites: Boolean,
    ): MutableMap<String, Any> {
        val lancadoEmValue: Any = if (hasPendingWrites || mov.lancadoEm == null) {
            FieldValue.serverTimestamp()
        } else {
            mov.lancadoEm
        }
        val payload = mutableMapOf<String, Any>(
            "userId" to ownerUid,
            "registroDiarioId" to registroDiarioId,
            "tipo" to mov.tipo,
            "sku" to mov.sku.trim().take(TurnoLogLimits.MAX_SKU_LENGTH),
            "descricao" to mov.descricao.trim().take(TurnoLogLimits.MAX_DESCRICAO_LENGTH),
            "lote" to mov.lote.trim().take(TurnoLogLimits.MAX_LOTE_LENGTH),
            "quantidade" to mov.quantidade,
            "numeroPaletes" to mov.numeroPaletes,
            "lancadoEm" to lancadoEmValue,
        )
        if (resolvedProdutoId.isNotBlank()) {
            payload["produtoId"] = resolvedProdutoId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        }
        if (mov.estoqueBaixadoQtd > 0L) payload["estoqueBaixadoQtd"] = mov.estoqueBaixadoQtd
        if (mov.estoqueRuaId.isNotBlank()) {
            payload["estoqueRuaId"] = mov.estoqueRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        }
        if (mov.estoqueRetornadoQtd > 0L) payload["estoqueRetornadoQtd"] = mov.estoqueRetornadoQtd
        if (mov.estoqueRetornoCaixaId.isNotBlank()) {
            payload["estoqueRetornoCaixaId"] = mov.estoqueRetornoCaixaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        }
        putPalletDetailsIfPresent(payload, mov.palletDetails)
        return payload
    }

    suspend fun registrarContaConectada(): Result<StatusAcessoConta> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val (nome, email) = resolveCurrentUserAuthor()
        val docRef = db.collection("contas_conectadas").document(uid)
        val isDev = isCurrentUserDev()
        return try {
            val snap = if (isOnlineProvider()) {
                runCatching { docRef.get(Source.SERVER).await() }
                    .getOrElse { getDocumentOfflineSafe(docRef) }
            } else {
                getDocumentOfflineSafe(docRef)
            }
            if (!snap.exists()) {
                val statusInicial = if (isDev) StatusAcessoConta.AUTORIZADO else StatusAcessoConta.PENDENTE
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "nome" to nome,
                    "email" to email,
                    "cargo" to (if (isDev) CargoPermissao.DEV.code else CargoPermissao.USUARIO.code),
                    "statusAcesso" to statusInicial.code,
                    "solicitadoEm" to FieldValue.serverTimestamp(),
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
                Result.success(statusInicial)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "nome" to nome,
                    "email" to email,
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                if (isDev) {
                    if (snap.getString("cargo") != CargoPermissao.DEV.code) {
                        updates["cargo"] = CargoPermissao.DEV.code
                    }
                    if (snap.getString("statusAcesso") != StatusAcessoConta.AUTORIZADO.code) {
                        updates["statusAcesso"] = StatusAcessoConta.AUTORIZADO.code
                    }
                }
                commitWriteOfflineSafe(docRef.update(updates), OperationType.UPDATE, docRef.path)
                val statusAtual = if (isDev) {
                    StatusAcessoConta.AUTORIZADO
                } else {
                    StatusAcessoConta.fromCode(snap.getString("statusAcesso"))
                }
                Result.success(statusAtual)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun solicitarAcessoNovamente(): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val (nome, email) = resolveCurrentUserAuthor()
        val docRef = db.collection("contas_conectadas").document(uid)
        return try {
            val snap = if (isOnlineProvider()) {
                runCatching { docRef.get(Source.SERVER).await() }
                    .getOrElse { getDocumentOfflineSafe(docRef) }
            } else {
                getDocumentOfflineSafe(docRef)
            }
            if (!snap.exists()) {
                val payload = mapOf<String, Any>(
                    "userId" to uid,
                    "nome" to nome,
                    "email" to email,
                    "cargo" to CargoPermissao.USUARIO.code,
                    "statusAcesso" to StatusAcessoConta.PENDENTE.code,
                    "solicitadoEm" to FieldValue.serverTimestamp(),
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            } else {
                val atual = StatusAcessoConta.fromCode(snap.getString("statusAcesso"))
                if (atual == StatusAcessoConta.REVOGADO) {
                    return Result.failure(IllegalStateException("Seu acesso está restringido. Aguarde liberação do administrador."))
                }
                if (atual == StatusAcessoConta.RECUSADO) {
                    val updates = mapOf<String, Any>(
                        "nome" to nome,
                        "email" to email,
                        "statusAcesso" to StatusAcessoConta.PENDENTE.code,
                        "solicitadoEm" to FieldValue.serverTimestamp(),
                        "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                    )
                    commitWriteOfflineSafe(docRef.update(updates), OperationType.UPDATE, docRef.path)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarStatusAcessoConta(
        targetUserId: String,
        novoStatus: StatusAcessoConta,
        fallbackNome: String = "",
        fallbackEmail: String = "",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserDev()) {
            return Result.failure(IllegalAccessException("Somente a conta DEV pode gerenciar acessos de contas."))
        }
        if (!isSafeDocId(targetUserId)) {
            return Result.failure(IllegalArgumentException("Identificador da conta inválido."))
        }
        if (targetUserId == uid || TurnoLogDefaults.isDevEmail(fallbackEmail)) {
            return Result.failure(IllegalArgumentException("Não é possível restringir a conta DEV principal."))
        }
        val (_, devEmail) = resolveCurrentUserAuthor()
        val docRef = db.collection("contas_conectadas").document(targetUserId)
        return try {
            val snap = getDocumentOfflineSafe(docRef)
            if (!snap.exists()) {
                val payload = mapOf<String, Any>(
                    "userId" to targetUserId,
                    "nome" to fallbackNome.trim().take(120),
                    "email" to fallbackEmail.trim().take(160),
                    "cargo" to CargoPermissao.USUARIO.code,
                    "statusAcesso" to novoStatus.code,
                    "statusAtualizadoEm" to FieldValue.serverTimestamp(),
                    "statusAtualizadoPorEmail" to devEmail.take(160),
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            } else {
                if (TurnoLogDefaults.isDevEmail(snap.getString("email"))) {
                    return Result.failure(IllegalArgumentException("Não é possível restringir a conta DEV principal."))
                }
                val updates = mapOf<String, Any>(
                    "statusAcesso" to novoStatus.code,
                    "statusAtualizadoEm" to FieldValue.serverTimestamp(),
                    "statusAtualizadoPorEmail" to devEmail.take(160),
                )
                commitWriteOfflineSafe(
                    docRef.set(updates, SetOptions.merge()),
                    OperationType.UPDATE,
                    docRef.path,
                )
            }
            val acaoAudit = when (novoStatus) {
                StatusAcessoConta.AUTORIZADO -> AcaoAuditoria.RESTAURACAO
                StatusAcessoConta.REVOGADO, StatusAcessoConta.RECUSADO -> AcaoAuditoria.BLOQUEIO
                StatusAcessoConta.PENDENTE -> AcaoAuditoria.EDICAO
            }
            val targetLabel = fallbackNome.trim().ifBlank { fallbackEmail.trim() }.ifBlank { targetUserId }
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CONTA,
                acao = acaoAudit,
                docId = targetUserId,
                docPath = docRef.path,
                titulo = "Acesso: $targetLabel",
                resumo = "Status de acesso alterado para ${novoStatus.label} pelo painel DEV",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    fun observeMinhaContaConectada(userId: String): Flow<ContaConectada?> = flow {
        val docRef = db.collection("contas_conectadas").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ContaConectada::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun atualizarCargoConta(
        targetUserId: String,
        novoCargo: CargoPermissao,
        fallbackNome: String = "",
        fallbackEmail: String = "",
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isCurrentUserDev()) {
            return Result.failure(IllegalAccessException("Somente a conta DEV pode gerenciar permissões de usuários."))
        }
        if (!isSafeDocId(targetUserId)) {
            return Result.failure(IllegalArgumentException("Identificador da conta inválido."))
        }
        if (targetUserId == uid) {
            return Result.failure(IllegalArgumentException("Não é possível alterar o cargo da conta DEV principal."))
        }
        if (novoCargo == CargoPermissao.DEV) {
            return Result.failure(IllegalArgumentException("A tag DEV é exclusiva da conta principal."))
        }
        if (TurnoLogDefaults.isDevEmail(fallbackEmail)) {
            return Result.failure(IllegalArgumentException("A tag DEV não pode ser removida da conta principal."))
        }
        val docRef = db.collection("contas_conectadas").document(targetUserId)
        return try {
            val snap = getDocumentOfflineSafe(docRef)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to targetUserId,
                    "nome" to fallbackNome.trim().take(120),
                    "email" to fallbackEmail.trim().take(160),
                    "cargo" to novoCargo.code,
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            } else {
                if (TurnoLogDefaults.isDevEmail(snap.getString("email"))) {
                    return Result.failure(IllegalArgumentException("A tag DEV não pode ser removida da conta principal."))
                }
                val hasCompleteSchema =
                    snap.getString("userId") == targetUserId &&
                        snap.get("nome") is String &&
                        snap.get("email") is String &&
                        snap.getTimestamp("ultimoAcessoEm") != null
                if (hasCompleteSchema) {
                    commitWriteOfflineSafe(
                        docRef.set(mapOf("cargo" to novoCargo.code), com.google.firebase.firestore.SetOptions.merge()),
                        OperationType.UPDATE,
                        docRef.path,
                    )
                } else {
                    val repairedUpdates = mapOf<String, Any>(
                        "userId" to targetUserId,
                        "nome" to snap.getString("nome")?.trim().orEmpty().ifBlank { fallbackNome.trim() }.take(120),
                        "email" to snap.getString("email")?.trim().orEmpty().ifBlank { fallbackEmail.trim() }.take(160),
                        "cargo" to novoCargo.code,
                        "ultimoAcessoEm" to (snap.getTimestamp("ultimoAcessoEm") ?: FieldValue.serverTimestamp()),
                    )
                    commitWriteOfflineSafe(
                        docRef.set(repairedUpdates, com.google.firebase.firestore.SetOptions.merge()),
                        OperationType.UPDATE,
                        docRef.path,
                    )
                }
            }
            val targetLabel = fallbackNome.trim().ifBlank { fallbackEmail.trim() }.ifBlank { targetUserId }
            registrarAuditoriaInterno(
                entidade = EntidadeAuditoria.CONTA,
                acao = AcaoAuditoria.EDICAO,
                docId = targetUserId,
                docPath = docRef.path,
                titulo = "Cargo: $targetLabel",
                resumo = "Cargo alterado para ${novoCargo.label} pelo painel DEV",
                dadosNovos = mapOf("cargo" to novoCargo.code),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    fun observeContasConectadas(): Flow<List<ContaConectada>> = flow {
        val collectionRef = db.collection("contas_conectadas")
        emitAll(
            collectionRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ContaConectada::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.nome.ifBlank { it.email }.lowercase() }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionRef.path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeAtualizacoesConfig(): Flow<AtualizacaoConfig?> = flow {
        val docRef = db.collection("configuracoes").document("atualizacoes")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AtualizacaoConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun salvarGithubRepoAtualizacao(repoInput: String): Result<String> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmed = repoInput.trim()
        val normalizedSlug = if (trimmed.isEmpty()) {
            ""
        } else {
            parseGitHubRepoSlug(trimmed)
                ?: return Result.failure(
                    IllegalArgumentException("Informe um repositório válido (ex.: usuario/repositorio ou URL do GitHub).")
                )
        }
        val (_, email) = resolveCurrentUserAuthor()
        val docRef = db.collection("configuracoes").document("atualizacoes")
        val payload = mapOf(
            "githubRepo" to normalizedSlug,
            "atualizadoPorEmail" to email.take(160),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        return try {
            commitWriteOfflineSafe(docRef.set(payload), OperationType.WRITE, docRef.path)
            Result.success(normalizedSlug)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun exportarBackupJson(): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(uid)
        val admin = isCurrentUserAdminOrDev()
        return try {
            val registrosQuery: Query = if (admin) {
                db.collectionGroup("registros_diarios")
            } else {
                userRef.collection("registros_diarios")
            }
            val registrosSnap = getQuerySnapshotOfflineSafe(registrosQuery)
            val produtosSnap = getQuerySnapshotOfflineSafe(db.collection("produtos"))
            val setoresSnap = getQuerySnapshotOfflineSafe(db.collection("setores"))
            val categoriasSnap = getQuerySnapshotOfflineSafe(db.collection("categorias"))

            val registrosArray = JSONArray()
            for (regDoc in registrosSnap.documents) {
                val reg = regDoc.toObject(RegistroDiario::class.java) ?: continue
                val movsSnap = getQuerySnapshotOfflineSafe(regDoc.reference.collection("movimentacoes"))
                val movsArray = JSONArray()
                for (movDoc in movsSnap.documents) {
                    val mov = movDoc.toObject(Movimentacao::class.java) ?: continue
                    movsArray.put(
                        JSONObject().apply {
                            put("id", movDoc.id)
                            put("tipo", mov.tipo)
                            put("sku", mov.sku)
                            put("descricao", mov.descricao)
                            put("lote", mov.lote)
                            put("quantidade", mov.quantidade)
                            put("numeroPaletes", mov.numeroPaletes)
                            if (mov.produtoId.isNotBlank()) put("produtoId", mov.produtoId)
                            if (mov.materiaPrima.isNotBlank()) put("materiaPrima", mov.materiaPrima)
                            if (mov.numeroPrensa.isNotBlank()) put("numeroPrensa", mov.numeroPrensa)
                            if (mov.numeroOrdem.isNotBlank()) put("numeroOrdem", mov.numeroOrdem)
                            if (mov.dataFabricacao.isNotBlank()) put("dataFabricacao", mov.dataFabricacao)
                            if (mov.horaCriacao.isNotBlank()) put("horaCriacao", mov.horaCriacao)
                            if (mov.paleteMp.isNotBlank()) put("paleteMp", mov.paleteMp)
                            if (mov.sscc.isNotBlank()) put("sscc", mov.sscc)
                            if (mov.codigoBarras.isNotBlank()) put("codigoBarras", mov.codigoBarras)
                            if (mov.estoqueBaixadoQtd > 0L) put("estoqueBaixadoQtd", mov.estoqueBaixadoQtd)
                            if (mov.estoqueRuaId.isNotBlank()) put("estoqueRuaId", mov.estoqueRuaId)
                            if (mov.estoqueRetornadoQtd > 0L) put("estoqueRetornadoQtd", mov.estoqueRetornadoQtd)
                            if (mov.estoqueRetornoCaixaId.isNotBlank()) put("estoqueRetornoCaixaId", mov.estoqueRetornoCaixaId)
                        }
                    )
                }
                registrosArray.put(
                    JSONObject().apply {
                        put("id", regDoc.id)
                        put("dataReferencia", reg.dataReferencia)
                        put("turno", reg.turno)
                        put("setor", reg.setor)
                        if (admin) {
                            if (reg.criadoPorNome.isNotBlank()) put("criadoPorNome", reg.criadoPorNome)
                            if (reg.criadoPorEmail.isNotBlank()) put("criadoPorEmail", reg.criadoPorEmail)
                        }
                        put("movimentacoes", movsArray)
                    }
                )
            }

            val categoriasArray = JSONArray()
            for (catDoc in categoriasSnap.documents) {
                val cat = catDoc.toObject(CategoriaItem::class.java) ?: continue
                categoriasArray.put(
                    JSONObject().apply {
                        put("id", catDoc.id)
                        put("nome", cat.nome)
                        put("contaEstoqueCaixas", cat.contaEstoqueCaixas)
                    }
                )
            }

            val produtosArray = JSONArray()
            for (prodDoc in produtosSnap.documents) {
                val prod = prodDoc.toObject(ProdutoCatalogo::class.java) ?: continue
                produtosArray.put(
                    JSONObject().apply {
                        put("id", prodDoc.id)
                        put("sku", prod.sku)
                        put("nomeItem", prod.nomeItem)
                        if (prod.categoriaId.isNotBlank()) put("categoriaId", prod.categoriaId)
                        if (prod.categoriaNome.isNotBlank()) put("categoriaNome", prod.categoriaNome)
                        if (admin) {
                            if (prod.criadoPorNome.isNotBlank()) put("criadoPorNome", prod.criadoPorNome)
                            if (prod.criadoPorEmail.isNotBlank()) put("criadoPorEmail", prod.criadoPorEmail)
                        }
                    }
                )
            }

            val setoresArray = JSONArray()
            for (setorDoc in setoresSnap.documents) {
                val setor = setorDoc.toObject(SetorCadastrado::class.java) ?: continue
                setoresArray.put(
                    JSONObject().apply {
                        put("id", setorDoc.id)
                        put("nome", setor.nome)
                        if (setor.categoriasPermitidas.isNotEmpty()) {
                            put("categoriasPermitidas", JSONArray(setor.categoriasPermitidas))
                        }
                    }
                )
            }

            val ruasSnap = getQuerySnapshotOfflineSafe(db.collection("ruas"))
            val ruasArray = JSONArray()
            for (ruaDoc in ruasSnap.documents) {
                val rua = ruaDoc.toObject(RuaEstoque::class.java) ?: continue
                val caixasSnap = getQuerySnapshotOfflineSafe(ruaDoc.reference.collection("caixas"))
                val caixasArray = JSONArray()
                for (caixaDoc in caixasSnap.documents) {
                    val caixa = caixaDoc.toObject(CaixaEstoque::class.java) ?: continue
                    if (!caixa.estaAtivo()) continue
                    caixasArray.put(
                        JSONObject().apply {
                            put("id", caixaDoc.id)
                            put("sku", caixa.sku)
                            put("descricao", caixa.descricao)
                            put("lote", caixa.lote)
                            put("quantidade", caixa.quantidade)
                            put("numeroPaletes", caixa.numeroPaletes.coerceAtLeast(1L))
                            if (caixa.produtoId.isNotBlank()) put("produtoId", caixa.produtoId)
                            if (caixa.observacao.isNotBlank()) put("observacao", caixa.observacao)
                        }
                    )
                }
                ruasArray.put(
                    JSONObject().apply {
                        put("id", ruaDoc.id)
                        put("nome", rua.nome)
                        if (rua.observacao.isNotBlank()) put("observacao", rua.observacao)
                        put("caixas", caixasArray)
                    }
                )
            }

            val root = JSONObject().apply {
                put("versao", 3)
                put("registros_diarios", registrosArray)
                put("categorias", categoriasArray)
                put("produtos", produtosArray)
                put("setores", setoresArray)
                put("ruas", ruasArray)
            }
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, userRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun importarBackupJson(jsonString: String): Result<BackupRestoreSummary> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(uid)
        val adminOrDev = isCurrentUserAdminOrDev()
        return try {
            val root = JSONObject(jsonString)
            var prodCount = 0
            var setorCount = 0
            var catCount = 0
            var regCount = 0
            var movCount = 0
            var ruaCount = 0
            var caixaCount = 0

            if (adminOrDev) {
                val globalCategoriasCol = db.collection("categorias")
                val existingCatsSnap = getQuerySnapshotOfflineSafe(globalCategoriasCol)
                val existingCats = existingCatsSnap.toObjects(CategoriaItem::class.java)
                val existingCatNames = existingCats.map { normalizarTextoBusca(it.nome) }.toMutableSet()
                val usedBackupCatIds = existingCatsSnap.documents.map { it.id }.toMutableSet()

                val categoriasArray = root.optJSONArray("categorias") ?: JSONArray()
                for (i in 0 until categoriasArray.length()) {
                    val obj = categoriasArray.optJSONObject(i) ?: continue
                    val nome = obj.optString("nome").trim()
                    if (nome.length !in TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH..TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH ||
                        existingCatNames.contains(normalizarTextoBusca(nome))
                    ) {
                        continue
                    }
                    val contaCaixas = obj.optBoolean("contaEstoqueCaixas", false)
                    try {
                        val rawOldCatId = obj.optString("id").takeIf { isSafeDocId(it) }
                        val targetCatId = if (rawOldCatId != null &&
                            isReadableCategoriaDocumentId(rawOldCatId) &&
                            usedBackupCatIds.add(rawOldCatId)
                        ) {
                            rawOldCatId
                        } else {
                            resolveNextUniqueDocId(
                                baseId = buildCategoriaBaseDocumentId(nome),
                                existingOrReservedIds = usedBackupCatIds,
                            )
                        }
                        val catRef = globalCategoriasCol.document(targetCatId)
                        commitWriteOfflineSafe(
                            catRef.set(
                                mapOf(
                                    "userId" to uid,
                                    "nome" to nome,
                                    "contaEstoqueCaixas" to contaCaixas,
                                    "criadoEm" to FieldValue.serverTimestamp(),
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                )
                            ),
                            OperationType.CREATE,
                            catRef.path,
                        )
                        existingCatNames.add(normalizarTextoBusca(nome))
                        catCount++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Pula categoria inválida e continua restauração
                    }
                }
            }

            val globalProdutosCol = db.collection("produtos")
            val currentUser = auth.currentUser
            val existingProdsSnap = getQuerySnapshotOfflineSafe(globalProdutosCol)
            val existingProds = existingProdsSnap.toObjects(ProdutoCatalogo::class.java)
            val existingSkus = existingProds.map { it.sku.trim().uppercase() }.toMutableSet()
            val usedBackupProdIds = existingProdsSnap.documents.map { it.id }.toMutableSet()
            val importedProdIdMap = mutableMapOf<String, String>()

            val produtosArray = root.optJSONArray("produtos") ?: JSONArray()
            for (i in 0 until produtosArray.length()) {
                val obj = produtosArray.optJSONObject(i) ?: continue
                val sku = obj.optString("sku").trim()
                val nomeItem = obj.optString("nomeItem").trim()
                if (sku.isBlank() ||
                    sku.length > TurnoLogLimits.MAX_SKU_LENGTH ||
                    nomeItem.isBlank() ||
                    nomeItem.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ||
                    existingSkus.contains(sku.uppercase())
                ) {
                    continue
                }
                try {
                    val rawOldId = obj.optString("id").takeIf { isSafeDocId(it) }
                    val targetId = if (rawOldId != null && isReadableProdutoDocumentId(rawOldId) && usedBackupProdIds.add(rawOldId)) {
                        rawOldId
                    } else {
                        resolveNextUniqueDocId(
                            baseId = buildProdutoBaseDocumentId(sku, nomeItem),
                            existingOrReservedIds = usedBackupProdIds,
                        )
                    }
                    val ref = globalProdutosCol.document(targetId)
                    if (!getDocumentOfflineSafe(ref).exists()) {
                        val nomeAutor = obj.optString("criadoPorNome").trim()
                            .ifBlank { currentUser?.displayName?.trim().orEmpty() }
                            .take(120)
                        val emailAutor = obj.optString("criadoPorEmail").trim()
                            .ifBlank { currentUser?.email?.trim().orEmpty() }
                            .take(160)
                        val prodPayload = mutableMapOf<String, Any>(
                            "userId" to uid,
                            "sku" to sku,
                            "nomeItem" to nomeItem,
                            "criadoPorNome" to nomeAutor,
                            "criadoPorEmail" to emailAutor,
                            "criadoEm" to FieldValue.serverTimestamp(),
                            "atualizadoEm" to FieldValue.serverTimestamp(),
                        )
                        if (adminOrDev) {
                            val catId = obj.optString("categoriaId").trim().take(64)
                            val catNome = obj.optString("categoriaNome").trim().take(60)
                            if (catId.isNotBlank()) prodPayload["categoriaId"] = catId
                            if (catNome.isNotBlank()) prodPayload["categoriaNome"] = catNome
                        }
                        commitWriteOfflineSafe(
                            ref.set(prodPayload),
                            OperationType.CREATE,
                            ref.path,
                        )
                        existingSkus.add(sku.uppercase())
                        if (rawOldId != null) {
                            importedProdIdMap[rawOldId] = ref.id
                        }
                        prodCount++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Pula item inválido sem interromper os demais itens do backup
                }
            }

            if (adminOrDev) {
                val globalSetoresCol = db.collection("setores")
                val existingSetoresSnap = getQuerySnapshotOfflineSafe(globalSetoresCol)
                val existingSetores = existingSetoresSnap.toObjects(SetorCadastrado::class.java)
                val existingSetorNames = existingSetores.map { it.nome.trim().lowercase() }.toMutableSet()
                val usedBackupSetorIds = existingSetoresSnap.documents.map { it.id }.toMutableSet()

                val setoresArray = root.optJSONArray("setores") ?: JSONArray()
                for (i in 0 until setoresArray.length()) {
                    val obj = setoresArray.optJSONObject(i) ?: continue
                    val nome = obj.optString("nome").trim()
                    if (nome.length !in TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH..TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH ||
                        existingSetorNames.contains(nome.lowercase())
                    ) {
                        continue
                    }
                    try {
                        val rawOldSetorId = obj.optString("id").takeIf { isSafeDocId(it) }
                        val targetSetorId = if (rawOldSetorId != null &&
                            isReadableSetorDocumentId(rawOldSetorId) &&
                            usedBackupSetorIds.add(rawOldSetorId)
                        ) {
                            rawOldSetorId
                        } else {
                            resolveNextUniqueDocId(
                                baseId = buildSetorBaseDocumentId(nome),
                                existingOrReservedIds = usedBackupSetorIds,
                            )
                        }
                        val catsArr = obj.optJSONArray("categoriasPermitidas")
                        val catsPermitidas = if (catsArr != null) {
                            (0 until catsArr.length())
                                .map { idx -> catsArr.optString(idx).trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                                .take(TurnoLogLimits.MAX_CATEGORIAS_PERMITIDAS_POR_SETOR)
                        } else {
                            TurnoLogDefaults.categoriasPermitidasPadraoPorSetor(nome)
                        }
                        val setorRef = globalSetoresCol.document(targetSetorId)
                        commitWriteOfflineSafe(
                            setorRef.set(
                                mapOf(
                                    "userId" to uid,
                                    "nome" to nome,
                                    "categoriasPermitidas" to catsPermitidas,
                                    "criadoEm" to FieldValue.serverTimestamp(),
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                )
                            ),
                            OperationType.CREATE,
                            setorRef.path,
                        )
                        existingSetorNames.add(nome.lowercase())
                        setorCount++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Pula setor inválido e continua restauração
                    }
                }
            }

            val registrosCol = userRef.collection("registros_diarios")
            val existingRegIds = getQuerySnapshotOfflineSafe(registrosCol).documents.map { it.id }.toMutableSet()
            val registrosArray = root.optJSONArray("registros_diarios")
                ?: root.optJSONArray("registros")
                ?: JSONArray()
            for (i in 0 until registrosArray.length()) {
                val regObj = registrosArray.optJSONObject(i) ?: continue
                val dataRef = regObj.optString("dataReferencia").trim()
                val turno = regObj.optString("turno").trim()
                val setor = regObj.optString("setor").trim()
                if (!isValidIsoDate(dataRef) ||
                    turno !in TurnoLogDefaults.turnos ||
                    setor.length !in TurnoLogLimits.MIN_REGISTRO_SETOR_LENGTH..TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH
                ) {
                    continue
                }
                val rawOldRegId = regObj.optString("id").takeIf { isSafeDocId(it) }
                val targetRegId = if (rawOldRegId != null &&
                    isReadableRegistroDocumentId(rawOldRegId) &&
                    existingRegIds.add(rawOldRegId)
                ) {
                    rawOldRegId
                } else {
                    resolveNextUniqueDocId(
                        baseId = buildRegistroBaseDocumentId(setor, turno, dataRef),
                        existingOrReservedIds = existingRegIds,
                    )
                }
                val regRef = registrosCol.document(targetRegId)
                val parentReady = try {
                    if (!getDocumentOfflineSafe(regRef).exists()) {
                        commitWriteOfflineSafe(
                            regRef.set(
                                mapOf(
                                    "userId" to uid,
                                    "dataReferencia" to dataRef,
                                    "turno" to turno,
                                    "setor" to setor,
                                    "criadoEm" to FieldValue.serverTimestamp(),
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                )
                            ),
                            OperationType.CREATE,
                            regRef.path,
                        )
                        regCount++
                    }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (!parentReady) continue

                val movsCol = regRef.collection("movimentacoes")
                val existingMovIds = getQuerySnapshotOfflineSafe(movsCol).documents.map { it.id }.toMutableSet()
                val movsArray = regObj.optJSONArray("movimentacoes") ?: JSONArray()
                for (j in 0 until movsArray.length()) {
                    val movObj = movsArray.optJSONObject(j) ?: continue
                    val rawTipo = movObj.optString("tipo").trim().ifBlank { TipoMovimentacao.SAIDA.code }
                    val sku = movObj.optString("sku").trim()
                    val descricao = movObj.optString("descricao").trim()
                    val lote = movObj.optString("lote").trim()
                    val quantidade = if (movObj.has("quantidade")) movObj.optLong("quantidade", -1L) else -1L
                    val numeroPaletes = movObj.optLong("numeroPaletes", 0L)

                    if ((rawTipo != TipoMovimentacao.SAIDA.code && rawTipo != TipoMovimentacao.RETORNO.code) ||
                        validateMovimentacaoFields(sku, descricao, lote, quantidade, numeroPaletes) != null
                    ) {
                        continue
                    }

                    try {
                        val rawOldMovId = movObj.optString("id").takeIf { isSafeDocId(it) }
                        val targetMovId = if (rawOldMovId != null &&
                            isReadableMovimentacaoDocumentId(rawOldMovId) &&
                            existingMovIds.add(rawOldMovId)
                        ) {
                            rawOldMovId
                        } else {
                            resolveNextUniqueDocId(
                                baseId = buildMovimentacaoReadableBaseId(
                                    tipo = TipoMovimentacao.fromCode(rawTipo),
                                    sku = sku,
                                    lote = lote,
                                ),
                                existingOrReservedIds = existingMovIds,
                            )
                        }
                        val movRef = movsCol.document(targetMovId)
                        if (!getDocumentOfflineSafe(movRef).exists()) {
                            val payload = mutableMapOf<String, Any>(
                                "userId" to uid,
                                "registroDiarioId" to regRef.id,
                                "tipo" to rawTipo,
                                "sku" to sku,
                                "descricao" to descricao,
                                "lote" to lote,
                                "quantidade" to quantidade,
                                "numeroPaletes" to numeroPaletes,
                                "lancadoEm" to FieldValue.serverTimestamp(),
                            )
                            val rawProdId = movObj.optString("produtoId").trim()
                            val prodId = importedProdIdMap[rawProdId] ?: rawProdId
                            if (prodId.isNotBlank() && prodId.length <= TurnoLogLimits.MAX_PRODUTO_ID_LENGTH) {
                                payload["produtoId"] = prodId
                            }
                            val restoredPallet = PalletDetails(
                                materiaPrima = movObj.optString("materiaPrima"),
                                numeroPrensa = movObj.optString("numeroPrensa"),
                                numeroOrdem = movObj.optString("numeroOrdem"),
                                dataFabricacao = movObj.optString("dataFabricacao"),
                                horaCriacao = movObj.optString("horaCriacao"),
                                paleteMp = movObj.optString("paleteMp"),
                                sscc = movObj.optString("sscc"),
                                codigoBarras = movObj.optString("codigoBarras"),
                            ).normalized()
                            putPalletDetailsIfPresent(payload, restoredPallet)
                            commitWriteOfflineSafe(movRef.set(payload), OperationType.CREATE, movRef.path)
                            movCount++
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Pula movimentação inválida sem interromper o restante do backup
                    }
                }
            }

            val globalRuasCol = db.collection("ruas")
            val existingRuasSnap = getQuerySnapshotOfflineSafe(globalRuasCol)
            val existingRuaIdByNormName = existingRuasSnap.documents.mapNotNull { doc ->
                val nome = doc.getString("nome")?.trim()?.lowercase() ?: return@mapNotNull null
                nome to doc.id
            }.toMap().toMutableMap()
            val usedBackupRuaIds = existingRuasSnap.documents.map { it.id }.toMutableSet()

            val ruasArray = root.optJSONArray("ruas") ?: JSONArray()
            for (i in 0 until ruasArray.length()) {
                val ruaObj = ruasArray.optJSONObject(i) ?: continue
                val nomeRua = ruaObj.optString("nome").trim()
                if (nomeRua.length !in TurnoLogLimits.MIN_RUA_NOME_LENGTH..TurnoLogLimits.MAX_RUA_NOME_LENGTH) {
                    continue
                }
                val obsRua = ruaObj.optString("observacao").trim().take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
                val targetRuaId = existingRuaIdByNormName[nomeRua.lowercase()] ?: run {
                    val rawOldId = ruaObj.optString("id").takeIf { isSafeDocId(it) }
                    val candidateId = if (rawOldId != null && rawOldId.startsWith("rua_") && usedBackupRuaIds.add(rawOldId)) {
                        rawOldId
                    } else {
                        resolveNextUniqueDocId(
                            baseId = buildRuaBaseDocumentId(nomeRua),
                            existingOrReservedIds = usedBackupRuaIds,
                        )
                    }
                    val newRuaRef = globalRuasCol.document(candidateId)
                    val ruaPayload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "nome" to nomeRua,
                        "criadoEm" to FieldValue.serverTimestamp(),
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    )
                    if (obsRua.isNotBlank()) ruaPayload["observacao"] = obsRua
                    try {
                        commitWriteOfflineSafe(newRuaRef.set(ruaPayload), OperationType.CREATE, newRuaRef.path)
                        existingRuaIdByNormName[nomeRua.lowercase()] = candidateId
                        ruaCount++
                        candidateId
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                } ?: continue

                val ruaDocRef = globalRuasCol.document(targetRuaId)
                val caixasColRef = ruaDocRef.collection("caixas")
                val existingCaixaIds = getQuerySnapshotOfflineSafe(caixasColRef).documents.map { it.id }.toMutableSet()
                val caixasArray = ruaObj.optJSONArray("caixas") ?: JSONArray()
                for (j in 0 until caixasArray.length()) {
                    val caixaObj = caixasArray.optJSONObject(j) ?: continue
                    val sku = caixaObj.optString("sku").trim()
                    val desc = caixaObj.optString("descricao").trim()
                    val lote = caixaObj.optString("lote").trim()
                    val qty = caixaObj.optLong("quantidade", -1L)
                    val paletes = caixaObj.optLong("numeroPaletes", 1L).coerceIn(1L, TurnoLogLimits.MAX_PALETES)
                    val obs = caixaObj.optString("observacao").trim().take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
                    if (validateCaixaFields(sku, desc, lote, qty, paletes, obs) != null) continue
                    try {
                        val rawOldCaixaId = caixaObj.optString("id").takeIf { isSafeDocId(it) }
                        val targetCaixaId = if (rawOldCaixaId != null &&
                            rawOldCaixaId.startsWith("caixa_") &&
                            usedBackupRuaIds.contains(targetRuaId) &&
                            existingCaixaIds.add(rawOldCaixaId)
                        ) {
                            rawOldCaixaId
                        } else {
                            resolveNextUniqueDocId(
                                baseId = buildCaixaBaseDocumentId(sku, lote),
                                existingOrReservedIds = existingCaixaIds,
                            )
                        }
                        val caixaRef = caixasColRef.document(targetCaixaId)
                        if (!getDocumentOfflineSafe(caixaRef).exists()) {
                            val caixaPayload = mutableMapOf<String, Any>(
                                "userId" to uid,
                                "ruaId" to targetRuaId,
                                "sku" to sku,
                                "descricao" to desc,
                                "lote" to lote,
                                "quantidade" to qty,
                                "numeroPaletes" to paletes,
                                "status" to StatusCaixa.ATIVO.code,
                                "lancadoEm" to FieldValue.serverTimestamp(),
                                "atualizadoEm" to FieldValue.serverTimestamp(),
                            )
                            val rawProdId = caixaObj.optString("produtoId").trim()
                            val prodId = importedProdIdMap[rawProdId] ?: rawProdId
                            if (prodId.isNotBlank() && prodId.length <= TurnoLogLimits.MAX_PRODUTO_ID_LENGTH) {
                                caixaPayload["produtoId"] = prodId
                            }
                            if (obs.isNotBlank()) caixaPayload["observacao"] = obs
                            commitWriteOfflineSafe(caixaRef.set(caixaPayload), OperationType.CREATE, caixaRef.path)
                            caixaCount++
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Pula caixa inválida sem interromper o backup
                    }
                }
            }

            Result.success(
                BackupRestoreSummary(
                    registrosRestaurados = regCount,
                    movimentacoesRestauradas = movCount,
                    produtosRestaurados = prodCount,
                    setoresRestaurados = setorCount,
                    ruasRestauradas = ruaCount,
                    caixasRestauradas = caixaCount,
                    categoriasRestauradas = catCount,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path, auth)
            Result.failure(e)
        }
    }

    private suspend fun resolverIsCaixaParaMovimentacao(
        sku: String,
        produtoId: String,
    ): Boolean? {
        val produtos = getQuerySnapshotOfflineSafe(db.collection("produtos"))
            .toObjects(ProdutoCatalogo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val catsSnap = runCatching {
            getQuerySnapshotOfflineSafe(db.collection("categorias"))
                .toObjects(CategoriaItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrDefault(emptyList())
        val categorias = mesclarCategoriasDisponiveis(catsSnap)
        val cat = resolverCategoriaDoProduto(
            sku = sku,
            produtoId = produtoId,
            catalogoProdutos = produtos,
            categorias = categorias,
        )
        return cat?.contaEstoqueCaixas
    }

    private suspend fun carregarTodasRuasComResumo(): List<RuaEstoqueResumo> {
        val ruasSnap = getQuerySnapshotOfflineSafe(db.collection("ruas"))
        val ruas = ruasSnap.toObjects(
            RuaEstoque::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ).filter { !it.excluido }
        return ruas.map { rua ->
            val caixasSnap = getQuerySnapshotOfflineSafe(
                db.collection("ruas").document(rua.id).collection("caixas")
            )
            val caixas = caixasSnap.toObjects(
                CaixaEstoque::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ).filter { it.estaAtivo() }
            construirRuaEstoqueResumo(rua = rua, caixas = caixas)
        }
    }

    private suspend fun baixarEstoqueCaixasInterno(
        sku: String,
        quantidadeSolicitada: Long,
        preferredRuaId: String? = null,
    ): PlanoBaixaEstoque = baixarEstoqueCaixasInternoComRuas(
        ruas = carregarTodasRuasComResumo(),
        sku = sku,
        quantidadeSolicitada = quantidadeSolicitada,
        preferredRuaId = preferredRuaId,
    )

    private suspend fun baixarEstoqueCaixasInternoComRuas(
        ruas: List<RuaEstoqueResumo>,
        sku: String,
        quantidadeSolicitada: Long,
        preferredRuaId: String? = null,
    ): PlanoBaixaEstoque {
        val targetSkuKey = sku.trim().uppercase()
        if (targetSkuKey.isBlank() || quantidadeSolicitada <= 0L || ruas.isEmpty()) {
            return PlanoBaixaEstoque(
                operacoes = emptyList(),
                totalAbatido = 0L,
                primaryRuaId = "",
                ruasAfetadas = emptyList(),
            )
        }

        // Quando online, usa transação atômica do Firestore para evitar conflito simultâneo entre contas
        if (isOnlineProvider()) {
            val prefId = preferredRuaId?.trim().orEmpty()
            val candidatos = ruas
                .flatMap { resumo ->
                    resumo.caixas
                        .filter { it.estaAtivo() && it.sku.trim().uppercase() == targetSkuKey }
                        .map { caixa -> Triple(resumo.rua.id, resumo.rua.nome, caixa) }
                }
                .sortedWith(
                    compareByDescending<Triple<String, String, CaixaEstoque>> { prefId.isNotBlank() && it.first == prefId }
                        .thenBy { it.third.lancadoEm ?: Timestamp(Long.MAX_VALUE, 0) }
                        .thenBy { it.second.lowercase() }
                        .thenBy { it.third.id }
                )

            if (candidatos.isEmpty()) {
                return PlanoBaixaEstoque(
                    operacoes = emptyList(),
                    totalAbatido = 0L,
                    primaryRuaId = "",
                    ruasAfetadas = emptyList(),
                )
            }

            try {
                val txPlano = db.runTransaction { tx ->
                    // Todas as leituras precisam acontecer antes de qualquer escrita
                    val liveEntries = candidatos.map { (rId, rNome, caixa) ->
                        val ref = db.collection("ruas").document(rId).collection("caixas").document(caixa.id)
                        Triple(Triple(rId, rNome, caixa), ref, tx.get(ref))
                    }

                    var restante = quantidadeSolicitada
                    val ops = mutableListOf<BaixaEstoqueItemPlano>()
                    val ruasAfetadas = linkedSetOf<String>()
                    var primaryRuaId = ""

                    for ((meta, ref, snap) in liveEntries) {
                        if (restante <= 0L) break
                        if (!isCaixaSnapAtiva(snap)) continue
                        val disponivel = snap.getLong("quantidade") ?: 0L
                        if (disponivel <= 0L) continue
                        val abatido = minOf(disponivel, restante)
                        val novaQtd = (disponivel - abatido).coerceAtLeast(0L)
                        val remover = novaQtd <= 0L
                        if (primaryRuaId.isEmpty()) primaryRuaId = meta.first
                        if (meta.second.isNotBlank()) ruasAfetadas.add(meta.second)

                        if (remover) {
                            tx.update(ref, buildEncerramentoCaixaPayload(status = StatusCaixa.ESGOTADO))
                        } else {
                            tx.update(
                                ref,
                                mapOf(
                                    "quantidade" to novaQtd,
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                ),
                            )
                        }
                        ops.add(
                            BaixaEstoqueItemPlano(
                                ruaId = meta.first,
                                ruaNome = meta.second,
                                caixa = meta.third.copy(quantidade = disponivel),
                                quantidadeAbatida = abatido,
                                novaQuantidade = novaQtd,
                                removerDocumento = remover,
                            )
                        )
                        restante -= abatido
                    }

                    PlanoBaixaEstoque(
                        operacoes = ops,
                        totalAbatido = ops.sumOf { it.quantidadeAbatida },
                        primaryRuaId = primaryRuaId,
                        ruasAfetadas = ruasAfetadas.toList(),
                    )
                }.await()
                txPlano.operacoes.filter { it.removerDocumento }.forEach { op ->
                    releaseReservedDocId(db.collection("ruas").document(op.ruaId).collection("caixas").path, op.caixa.id)
                }
                return txPlano
            } catch (txErr: FirebaseFirestoreException) {
                if (txErr.code != FirebaseFirestoreException.Code.UNAVAILABLE &&
                    txErr.code != FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    throw txErr
                }
                // Cai para fallback offline se a rede caiu no meio da transação
            }
        }

        val plano = calcularPlanoBaixaEstoqueCaixas(
            ruas = ruas,
            sku = sku,
            quantidadeSolicitada = quantidadeSolicitada,
            preferredRuaId = preferredRuaId,
        )
        if (plano.operacoes.isEmpty()) return plano

        for (chunk in plano.operacoes.chunked(400)) {
            val batch = db.batch()
            for (op in chunk) {
                val caixaRef = db.collection("ruas")
                    .document(op.ruaId)
                    .collection("caixas")
                    .document(op.caixa.id)
                if (op.removerDocumento) {
                    batch.update(caixaRef, buildEncerramentoCaixaPayload(status = StatusCaixa.ESGOTADO))
                    releaseReservedDocId(caixaRef.parent.path, op.caixa.id)
                } else {
                    batch.update(
                        caixaRef,
                        mapOf(
                            "quantidade" to op.novaQuantidade,
                            "atualizadoEm" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
            commitWriteOfflineSafe(batch.commit(), OperationType.WRITE, "ruas")
        }
        return plano
    }

    private suspend fun retornarEstoqueCaixasNaRua(
        ruaId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        produtoId: String = "",
        observacao: String = "Retorno da produção",
    ): Triple<String, String, Long>? {
        val trimmedSku = sku.trim()
        if (trimmedSku.isBlank() || quantidade <= 0L || !isSafeDocId(ruaId)) return null
        val uid = auth.currentUser?.uid ?: return null

        val ruaRef = db.collection("ruas").document(ruaId)
        val caixasCol = ruaRef.collection("caixas")
        val trimmedLote = lote.trim()
        val clampedApplied = quantidade.coerceIn(TurnoLogLimits.MIN_QUANTIDADE, TurnoLogLimits.MAX_QUANTIDADE)
        val (autorNome, autorEmail) = resolveCurrentUserAuthor()
        val resolvedDesc = descricao.trim().ifBlank { trimmedSku }.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)

        // Cada palete retornado da produção é sempre tratado como um palete independente (não soma com outro existente)
        val existingCaixas = getQuerySnapshotOfflineSafe(caixasCol).toObjects(
            CaixaEstoque::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
        val caixaId = resolveUniqueReadableDocId(
            collectionRef = caixasCol,
            baseId = buildCaixaBaseDocumentId(trimmedSku, trimmedLote),
            knownExistingIds = existingCaixas.map { it.id }.toSet(),
        )
        val caixaRef = caixasCol.document(caixaId)
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "ruaId" to ruaId,
            "sku" to trimmedSku.take(TurnoLogLimits.MAX_SKU_LENGTH),
            "descricao" to resolvedDesc,
            "lote" to trimmedLote.take(TurnoLogLimits.MAX_LOTE_LENGTH),
            "quantidade" to clampedApplied,
            "numeroPaletes" to 1L,
            "status" to StatusCaixa.ATIVO.code,
            "observacao" to observacao.trim().take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH),
            "lancadoEm" to FieldValue.serverTimestamp(),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        if (produtoId.isNotBlank()) {
            payload["produtoId"] = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        }
        if (autorNome.isNotBlank()) {
            payload["criadoPorNome"] = autorNome
        }
        if (autorEmail.isNotBlank()) {
            payload["criadoPorEmail"] = autorEmail
        }

        if (isOnlineProvider()) {
            try {
                val ruaNomeTx = db.runTransaction { tx ->
                    val ruaSnap = tx.get(ruaRef)
                    if (!ruaSnap.exists() || ruaSnap.getBoolean("excluido") == true) {
                        throw IllegalStateException("A rua selecionada não existe ou está oculta.")
                    }
                    val targetSnap = tx.get(caixaRef)
                    val targetRef = if (targetSnap.exists()) {
                        caixasCol.document("${caixaId}_${(100..999).random()}")
                    } else {
                        caixaRef
                    }
                    tx.set(targetRef, payload)
                    Pair(targetRef.id, ruaSnap.getString("nome")?.trim().orEmpty().ifBlank { ruaId })
                }.await()
                return Triple(ruaNomeTx.first, ruaNomeTx.second, clampedApplied)
            } catch (txErr: FirebaseFirestoreException) {
                if (txErr.code != FirebaseFirestoreException.Code.UNAVAILABLE &&
                    txErr.code != FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    return null
                }
            } catch (_: IllegalStateException) {
                return null
            }
        }

        val ruaSnap = runCatching { getDocumentOfflineSafe(ruaRef) }.getOrNull() ?: return null
        if (!ruaSnap.exists() || ruaSnap.getBoolean("excluido") == true) return null
        val ruaNome = ruaSnap.getString("nome")?.trim().orEmpty().ifBlank { ruaId }
        commitWriteOfflineSafe(caixaRef.set(payload), OperationType.CREATE, caixaRef.path)
        return Triple(caixaId, ruaNome, clampedApplied)
    }

    private suspend fun estornarRetornoEstoqueCaixasInterno(mov: Movimentacao): Boolean {
        val qtyToRemove = mov.estoqueRetornadoQtd
        if (qtyToRemove <= 0L) return false
        val ruaId = mov.estoqueRuaId.trim()
        val caixaId = mov.estoqueRetornoCaixaId.trim()

        if (isSafeDocId(ruaId) && isSafeDocId(caixaId)) {
            val caixaRef = db.collection("ruas").document(ruaId).collection("caixas").document(caixaId)
            if (isOnlineProvider()) {
                val handled = runCatching {
                    db.runTransaction { tx ->
                        val snap = tx.get(caixaRef)
                        if (!isCaixaSnapAtiva(snap)) {
                            return@runTransaction false
                        }
                        val atualQtd = snap.getLong("quantidade") ?: 0L
                        val restante = atualQtd - qtyToRemove
                        if (restante <= 0L) {
                            tx.update(caixaRef, buildEncerramentoCaixaPayload(status = StatusCaixa.ESGOTADO))
                        } else {
                            tx.update(
                                caixaRef,
                                mapOf(
                                    "quantidade" to restante,
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                ),
                            )
                        }
                        true
                    }.await()
                }.getOrNull()
                if (handled == true) {
                    releaseReservedDocId(caixaRef.parent.path, caixaId)
                    return true
                }
            } else {
                val snap = runCatching { getDocumentOfflineSafe(caixaRef) }.getOrNull()
                if (snap != null && isCaixaSnapAtiva(snap)) {
                    val atualQtd = snap.getLong("quantidade") ?: 0L
                    val restante = atualQtd - qtyToRemove
                    if (restante <= 0L) {
                        commitWriteOfflineSafe(
                            caixaRef.update(buildEncerramentoCaixaPayload(status = StatusCaixa.ESGOTADO)),
                            OperationType.UPDATE,
                            caixaRef.path,
                        )
                        releaseReservedDocId(caixaRef.parent.path, caixaId)
                    } else {
                        commitWriteOfflineSafe(
                            caixaRef.update(
                                mapOf(
                                    "quantidade" to restante,
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                )
                            ),
                            OperationType.UPDATE,
                            caixaRef.path,
                        )
                    }
                    return true
                }
            }
        }

        val plano = baixarEstoqueCaixasInterno(
            sku = mov.sku,
            quantidadeSolicitada = qtyToRemove,
            preferredRuaId = ruaId.ifBlank { null },
        )
        return plano.totalAbatido > 0L
    }

    private suspend fun executarTransferenciaOfflineFallback(
        uid: String,
        origemRuaId: String,
        destinoRuaId: String,
        origemRuaRef: DocumentReference,
        destinoRuaRef: DocumentReference,
        origemCaixaRef: DocumentReference,
        destinoCaixasCol: CollectionReference,
        autorNome: String,
        autorEmail: String,
    ): Triple<CaixaEstoque, String, String> {
        val origemRuaSnap = getDocumentOfflineSafe(origemRuaRef)
        val destinoRuaSnap = getDocumentOfflineSafe(destinoRuaRef)
        if (!destinoRuaSnap.exists() || destinoRuaSnap.getBoolean("excluido") == true) {
            throw IllegalStateException("A rua de destino não foi encontrada.")
        }
        val caixaSnap = getDocumentOfflineSafe(origemCaixaRef)
        val caixa = caixaSnap.toObject(
            CaixaEstoque::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: throw IllegalStateException("O palete selecionado não foi encontrado na rua de origem.")
        if (!caixa.estaAtivo()) {
            throw IllegalStateException("Este palete está encerrado ou oculto e não pode ser transferido.")
        }
        val origemRuaNome = origemRuaSnap.getString("nome")?.trim().orEmpty().ifBlank { origemRuaId }
        val destinoRuaNome = destinoRuaSnap.getString("nome")?.trim().orEmpty().ifBlank { destinoRuaId }
        val novoCaixaId = resolveUniqueReadableDocId(
            collectionRef = destinoCaixasCol,
            baseId = buildCaixaBaseDocumentId(caixa.sku, caixa.lote),
        )
        val destinoCaixaRef = destinoCaixasCol.document(novoCaixaId)
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "ruaId" to destinoRuaId,
            "sku" to caixa.sku.trim().take(TurnoLogLimits.MAX_SKU_LENGTH),
            "descricao" to caixa.descricao.trim().ifBlank { caixa.sku }.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH),
            "lote" to caixa.lote.trim().take(TurnoLogLimits.MAX_LOTE_LENGTH),
            "quantidade" to caixa.quantidade.coerceIn(TurnoLogLimits.MIN_QUANTIDADE, TurnoLogLimits.MAX_QUANTIDADE),
            "numeroPaletes" to caixa.numeroPaletes.coerceIn(1L, TurnoLogLimits.MAX_PALETES),
            "status" to StatusCaixa.ATIVO.code,
            "lancadoEm" to FieldValue.serverTimestamp(),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        if (caixa.produtoId.isNotBlank()) {
            payload["produtoId"] = caixa.produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        }
        val obsTransferencia = "Transferido de $origemRuaNome"
        payload["observacao"] = caixa.observacao.trim().ifBlank { obsTransferencia }.take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
        val nomeFinal = caixa.criadoPorNome.trim().ifBlank { autorNome }
        val emailFinal = caixa.criadoPorEmail.trim().ifBlank { autorEmail }
        if (nomeFinal.isNotBlank()) payload["criadoPorNome"] = nomeFinal
        if (emailFinal.isNotBlank()) payload["criadoPorEmail"] = emailFinal

        val batch = db.batch()
        batch.set(destinoCaixaRef, payload)
        batch.update(
            origemCaixaRef,
            buildEncerramentoCaixaPayload(
                status = StatusCaixa.TRANSFERIDO,
                ruaDestinoId = destinoRuaId,
                ruaDestinoNome = destinoRuaNome,
                caixaDestinoId = destinoCaixaRef.id,
            ),
        )
        commitWriteOfflineSafe(batch.commit(), OperationType.WRITE, destinoCaixaRef.path)
        return Triple(caixa, origemRuaNome, destinoRuaNome)
    }

    private suspend fun restaurarEstoqueCaixasInterno(
        ruaIdPreferencial: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        produtoId: String = "",
    ): Boolean {
        val trimmedSku = sku.trim()
        if (trimmedSku.isBlank() || quantidade <= 0L) return false
        val uid = auth.currentUser?.uid ?: return false

        val ruasCol = db.collection("ruas")
        val targetRuaId = if (ruaIdPreferencial.isNotBlank() && isSafeDocId(ruaIdPreferencial)) {
            val prefSnap = runCatching { getDocumentOfflineSafe(ruasCol.document(ruaIdPreferencial)) }.getOrNull()
            if (prefSnap?.exists() == true) ruaIdPreferencial else null
        } else {
            null
        } ?: run {
            val allRuasSnap = getQuerySnapshotOfflineSafe(ruasCol)
            allRuasSnap.documents.firstOrNull { it.getBoolean("excluido") != true }?.id
        } ?: return false

        val caixasCol = ruasCol.document(targetRuaId).collection("caixas")
        val existingCaixas = getQuerySnapshotOfflineSafe(caixasCol).toObjects(
            CaixaEstoque::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
        val trimmedLote = lote.trim()
        val match = existingCaixas.firstOrNull {
            it.estaAtivo() &&
                it.sku.trim().equals(trimmedSku, ignoreCase = true) &&
                it.lote.trim().equals(trimmedLote, ignoreCase = true)
        }
        if (match != null) {
            val novaQtd = (match.quantidade + quantidade).coerceAtMost(TurnoLogLimits.MAX_QUANTIDADE)
            val caixaRef = caixasCol.document(match.id)
            commitWriteOfflineSafe(
                caixaRef.update(
                    mapOf(
                        "quantidade" to novaQtd,
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    )
                ),
                OperationType.UPDATE,
                caixaRef.path,
            )
            return true
        }

        val caixaId = resolveUniqueReadableDocId(
            collectionRef = caixasCol,
            baseId = buildCaixaBaseDocumentId(trimmedSku, trimmedLote),
            knownExistingIds = existingCaixas.map { it.id }.toSet(),
        )
        val caixaRef = caixasCol.document(caixaId)
        val clampedQtd = quantidade.coerceIn(TurnoLogLimits.MIN_QUANTIDADE, TurnoLogLimits.MAX_QUANTIDADE)
        val resolvedDesc = descricao.trim().ifBlank { trimmedSku }.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "ruaId" to targetRuaId,
            "sku" to trimmedSku.take(TurnoLogLimits.MAX_SKU_LENGTH),
            "descricao" to resolvedDesc,
            "lote" to trimmedLote.take(TurnoLogLimits.MAX_LOTE_LENGTH),
            "quantidade" to clampedQtd,
            "numeroPaletes" to 1L,
            "status" to StatusCaixa.ATIVO.code,
            "lancadoEm" to FieldValue.serverTimestamp(),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        if (produtoId.isNotBlank()) {
            payload["produtoId"] = produtoId.trim().take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
        }
        commitWriteOfflineSafe(caixaRef.set(payload), OperationType.CREATE, caixaRef.path)
        return true
    }

    private suspend fun reconciliarEstoqueCaixasNaEdicaoSaida(
        docRef: DocumentReference,
        oldMov: Movimentacao,
        novoSku: String,
        novaDescricao: String,
        novoLote: String,
        novaQuantidade: Long,
        novoProdutoId: String,
        preferredRuaId: String?,
    ) {
        runCatching {
            val isNovaCaixaExplicit = resolverIsCaixaParaMovimentacao(novoSku, novoProdutoId)
            val sameSku = oldMov.sku.trim().equals(novoSku, ignoreCase = true)
            var novaBaixaQtd = oldMov.estoqueBaixadoQtd
            var novaRuaId = oldMov.estoqueRuaId

            if (isNovaCaixaExplicit == false) {
                if (oldMov.estoqueBaixadoQtd > 0L) {
                    restaurarEstoqueCaixasInterno(
                        ruaIdPreferencial = oldMov.estoqueRuaId,
                        sku = oldMov.sku,
                        descricao = oldMov.descricao,
                        lote = oldMov.lote,
                        quantidade = oldMov.estoqueBaixadoQtd,
                        produtoId = oldMov.produtoId,
                    )
                    novaBaixaQtd = 0L
                    novaRuaId = ""
                }
            } else if (sameSku) {
                val delta = novaQuantidade - oldMov.quantidade
                if (delta > 0L) {
                    val plano = baixarEstoqueCaixasInterno(
                        sku = novoSku,
                        quantidadeSolicitada = delta,
                        preferredRuaId = preferredRuaId ?: oldMov.estoqueRuaId.ifBlank { null },
                    )
                    novaBaixaQtd += plano.totalAbatido
                    if (novaRuaId.isBlank() && plano.primaryRuaId.isNotBlank()) {
                        novaRuaId = plano.primaryRuaId
                    }
                } else if (delta < 0L && oldMov.estoqueBaixadoQtd > 0L) {
                    val toRestore = minOf(-delta, oldMov.estoqueBaixadoQtd)
                    val restored = restaurarEstoqueCaixasInterno(
                        ruaIdPreferencial = oldMov.estoqueRuaId,
                        sku = oldMov.sku,
                        descricao = novaDescricao,
                        lote = novoLote,
                        quantidade = toRestore,
                        produtoId = novoProdutoId,
                    )
                    if (restored) {
                        novaBaixaQtd = (oldMov.estoqueBaixadoQtd - toRestore).coerceAtLeast(0L)
                        if (novaBaixaQtd == 0L) novaRuaId = ""
                    }
                }
            } else {
                if (oldMov.estoqueBaixadoQtd > 0L) {
                    restaurarEstoqueCaixasInterno(
                        ruaIdPreferencial = oldMov.estoqueRuaId,
                        sku = oldMov.sku,
                        descricao = oldMov.descricao,
                        lote = oldMov.lote,
                        quantidade = oldMov.estoqueBaixadoQtd,
                        produtoId = oldMov.produtoId,
                    )
                }
                val plano = baixarEstoqueCaixasInterno(
                    sku = novoSku,
                    quantidadeSolicitada = novaQuantidade,
                    preferredRuaId = preferredRuaId,
                )
                novaBaixaQtd = plano.totalAbatido
                novaRuaId = plano.primaryRuaId
            }

            if (novaBaixaQtd != oldMov.estoqueBaixadoQtd || novaRuaId != oldMov.estoqueRuaId) {
                commitWriteOfflineSafe(
                    docRef.set(
                        mapOf(
                            "estoqueBaixadoQtd" to novaBaixaQtd,
                            "estoqueRuaId" to novaRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH),
                        ),
                        SetOptions.merge(),
                    ),
                    OperationType.UPDATE,
                    docRef.path,
                )
            }
        }
    }

    private suspend fun reconciliarEstoqueCaixasNaEdicaoRetorno(
        docRef: DocumentReference,
        oldMov: Movimentacao,
        novoSku: String,
        novaDescricao: String,
        novoLote: String,
        novaQuantidade: Long,
        novoProdutoId: String,
        preferredRuaId: String?,
    ) {
        runCatching {
            val isNovaCaixaExplicit = resolverIsCaixaParaMovimentacao(novoSku, novoProdutoId)
            val targetRuaId = if (preferredRuaId != null) {
                preferredRuaId.trim()
            } else {
                oldMov.estoqueRuaId.trim()
            }
            val sameSku = oldMov.sku.trim().equals(novoSku.trim(), ignoreCase = true)
            val sameLote = oldMov.lote.trim().equals(novoLote.trim(), ignoreCase = true)
            val sameRua = targetRuaId == oldMov.estoqueRuaId.trim()

            if (isNovaCaixaExplicit == false) {
                if (oldMov.estoqueRetornadoQtd > 0L) {
                    estornarRetornoEstoqueCaixasInterno(oldMov)
                    commitWriteOfflineSafe(
                        docRef.set(
                            mapOf(
                                "estoqueRuaId" to "",
                                "estoqueRetornadoQtd" to 0L,
                                "estoqueRetornoCaixaId" to "",
                            ),
                            SetOptions.merge(),
                        ),
                        OperationType.UPDATE,
                        docRef.path,
                    )
                }
                return@runCatching
            }

            if (sameSku && sameLote && sameRua &&
                oldMov.estoqueRetornadoQtd == novaQuantidade &&
                oldMov.estoqueRetornadoQtd > 0L
            ) {
                return@runCatching
            }

            if (oldMov.estoqueRetornadoQtd > 0L) {
                estornarRetornoEstoqueCaixasInterno(oldMov)
            }

            if (targetRuaId.isNotBlank()) {
                val returned = retornarEstoqueCaixasNaRua(
                    ruaId = targetRuaId,
                    sku = novoSku,
                    descricao = novaDescricao,
                    lote = novoLote,
                    quantidade = novaQuantidade,
                    produtoId = novoProdutoId,
                )
                commitWriteOfflineSafe(
                    docRef.set(
                        mapOf(
                            "estoqueRuaId" to (if (returned != null) targetRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH) else ""),
                            "estoqueRetornadoQtd" to (returned?.third ?: 0L),
                            "estoqueRetornoCaixaId" to (returned?.first?.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH) ?: ""),
                        ),
                        SetOptions.merge(),
                    ),
                    OperationType.UPDATE,
                    docRef.path,
                )
            } else if (oldMov.estoqueRetornadoQtd > 0L || oldMov.estoqueRuaId.isNotBlank()) {
                commitWriteOfflineSafe(
                    docRef.set(
                        mapOf(
                            "estoqueRuaId" to "",
                            "estoqueRetornadoQtd" to 0L,
                            "estoqueRetornoCaixaId" to "",
                        ),
                        SetOptions.merge(),
                    ),
                    OperationType.UPDATE,
                    docRef.path,
                )
            }
        }
    }

    private fun validateCaixaFields(
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        observacao: String,
    ): String? = when {
        sku.isBlank() -> "Informe o SKU da caixa."
        sku.length > TurnoLogLimits.MAX_SKU_LENGTH ->
            "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
        descricao.isBlank() -> "Informe a descrição da caixa."
        descricao.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ->
            "A descrição deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
        lote.length > TurnoLogLimits.MAX_LOTE_LENGTH ->
            "O lote deve ter no máximo ${TurnoLogLimits.MAX_LOTE_LENGTH} caracteres."
        quantidade !in TurnoLogLimits.MIN_QUANTIDADE..TurnoLogLimits.MAX_QUANTIDADE ->
            "A quantidade deve ficar entre ${TurnoLogLimits.MIN_QUANTIDADE} e 10.000.000."
        numeroPaletes !in 1L..TurnoLogLimits.MAX_PALETES ->
            "O número de paletes deve ficar entre 1 e 100.000."
        observacao.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH ->
            "A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres."
        else -> null
    }

    private fun validateMovimentacaoFields(
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
    ): String? = when {
        sku.isBlank() -> "Informe o SKU do material."
        sku.length > TurnoLogLimits.MAX_SKU_LENGTH ->
            "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
        descricao.isBlank() -> "Informe a descrição do material."
        descricao.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ->
            "A descrição deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
        lote.length > TurnoLogLimits.MAX_LOTE_LENGTH ->
            "O lote deve ter no máximo ${TurnoLogLimits.MAX_LOTE_LENGTH} caracteres."
        quantidade !in TurnoLogLimits.MIN_QUANTIDADE..TurnoLogLimits.MAX_QUANTIDADE ->
            "A quantidade deve ficar entre ${TurnoLogLimits.MIN_QUANTIDADE} e 10.000.000."
        numeroPaletes !in TurnoLogLimits.MIN_PALETES..TurnoLogLimits.MAX_PALETES ->
            "O número de paletes deve ficar entre 0 e 100.000."
        else -> null
    }

    private fun validateProdutoFields(sku: String, nomeItem: String): String? = when {
        sku.isBlank() -> "Informe o SKU do produto."
        sku.length > TurnoLogLimits.MAX_SKU_LENGTH ->
            "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
        nomeItem.isBlank() -> "Informe o Nome do Item."
        nomeItem.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ->
            "O Nome do Item deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
        else -> null
    }

    private fun putPalletDetailsIfPresent(
        payload: MutableMap<String, Any>,
        details: PalletDetails,
    ) {
        val normalized = details.normalized()
        if (normalized.materiaPrima.isNotBlank()) payload["materiaPrima"] = normalized.materiaPrima
        if (normalized.numeroPrensa.isNotBlank()) payload["numeroPrensa"] = normalized.numeroPrensa
        if (normalized.numeroOrdem.isNotBlank()) payload["numeroOrdem"] = normalized.numeroOrdem
        if (normalized.dataFabricacao.isNotBlank()) payload["dataFabricacao"] = normalized.dataFabricacao
        if (normalized.horaCriacao.isNotBlank()) payload["horaCriacao"] = normalized.horaCriacao
        if (normalized.paleteMp.isNotBlank()) payload["paleteMp"] = normalized.paleteMp
        if (normalized.sscc.isNotBlank()) payload["sscc"] = normalized.sscc
        if (normalized.codigoBarras.isNotBlank()) payload["codigoBarras"] = normalized.codigoBarras
    }

    private fun isSafeDocId(id: String): Boolean =
        id.isNotBlank() && id.length <= TurnoLogLimits.MAX_PRODUTO_ID_LENGTH && id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))

    private fun buildSoftDeletePayload(includeAtualizadoEm: Boolean): Map<String, Any> {
        val uid = auth.currentUser?.uid.orEmpty()
        val (nome, email) = resolveCurrentUserAuthor()
        val map = mutableMapOf<String, Any>(
            "excluido" to true,
            "excluidoEm" to FieldValue.serverTimestamp(),
            "excluidoPorUid" to uid,
            "excluidoPorNome" to nome.take(120),
            "excluidoPorEmail" to email.take(160),
        )
        if (includeAtualizadoEm) {
            map["atualizadoEm"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun buildRestoreSoftDeletePayload(includeAtualizadoEm: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "excluido" to false,
            "excluidoPorUid" to "",
            "excluidoPorNome" to "",
            "excluidoPorEmail" to "",
        )
        if (includeAtualizadoEm) {
            map["atualizadoEm"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun isCaixaSnapAtiva(snap: DocumentSnapshot): Boolean {
        if (!snap.exists() || snap.getBoolean("excluido") == true) return false
        val status = snap.getString("status").orEmpty().ifBlank { StatusCaixa.ATIVO.code }
        if (status != StatusCaixa.ATIVO.code) return false
        return (snap.getLong("quantidade") ?: 0L) > 0L
    }

    private fun buildEncerramentoCaixaPayload(
        status: StatusCaixa,
        ruaDestinoId: String = "",
        ruaDestinoNome: String = "",
        caixaDestinoId: String = "",
    ): Map<String, Any> {
        val uid = auth.currentUser?.uid.orEmpty()
        val (nome, email) = resolveCurrentUserAuthor()
        val map = mutableMapOf<String, Any>(
            "status" to status.code,
            "quantidade" to 0L,
            "encerradoEm" to FieldValue.serverTimestamp(),
            "encerradoPorUid" to uid,
            "encerradoPorNome" to nome.take(120),
            "encerradoPorEmail" to email.take(160),
            "atualizadoEm" to FieldValue.serverTimestamp(),
        )
        if (ruaDestinoId.isNotBlank()) map["ruaDestinoId"] = ruaDestinoId.trim().take(128)
        if (ruaDestinoNome.isNotBlank()) map["ruaDestinoNome"] = ruaDestinoNome.trim().take(80)
        if (caixaDestinoId.isNotBlank()) map["caixaDestinoId"] = caixaDestinoId.trim().take(128)
        return map
    }

    private suspend fun registrarAuditoriaInterno(
        entidade: EntidadeAuditoria,
        acao: AcaoAuditoria,
        docId: String,
        docPath: String,
        parentId: String = "",
        ownerUserId: String = "",
        titulo: String,
        resumo: String,
        dadosAnteriores: Map<String, Any> = emptyMap(),
        dadosNovos: Map<String, Any> = emptyMap(),
    ) {
        val uid = auth.currentUser?.uid ?: return
        val (nome, email) = resolveCurrentUserAuthor()
        val auditId = "aud_${System.currentTimeMillis()}_${(1000..9999).random()}"
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "entidade" to entidade.code,
            "acao" to acao.code,
            "docId" to docId.trim().take(128).ifBlank { "doc" },
            "docPath" to docPath.trim().take(400),
            "titulo" to titulo.trim().take(200).ifBlank { docId.take(200) },
            "resumo" to resumo.trim().take(1000),
            "criadoEm" to FieldValue.serverTimestamp(),
        )
        if (nome.isNotBlank()) payload["usuarioNome"] = nome.take(120)
        if (email.isNotBlank()) payload["usuarioEmail"] = email.take(160)
        if (parentId.isNotBlank()) payload["parentId"] = parentId.trim().take(128)
        if (ownerUserId.isNotBlank()) payload["ownerUserId"] = ownerUserId.trim().take(128)
        if (dadosAnteriores.isNotEmpty()) payload["dadosAnteriores"] = dadosAnteriores
        if (dadosNovos.isNotEmpty()) payload["dadosNovos"] = dadosNovos
        runCatching {
            val docRef = db.collection("historico_auditoria").document(auditId)
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
        }
    }

    fun observeHistoricoAuditoria(): Flow<List<RegistroAuditoria>> = flow {
        val email = auth.currentUser?.email
        if (!TurnoLogDefaults.isDevEmail(email)) {
            emit(emptyList())
            return@flow
        }
        val collectionRef = db.collection("historico_auditoria")
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.toObjects(
                        RegistroAuditoria::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.criadoEm ?: Timestamp(0, 0) }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeAuditoriaServidor(): Flow<List<AuditoriaServidor>> = flow {
        val email = auth.currentUser?.email
        if (!TurnoLogDefaults.isDevEmail(email)) {
            emit(emptyList())
            return@flow
        }
        val collectionRef = db.collection("auditoria_servidor")
        emitAll(
            collectionRef.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.toObjects(
                        AuditoriaServidor::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.criadoEm ?: Timestamp(0, 0) }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeItensExcluidos(): Flow<List<ItemExcluidoUi>> = flow {
        val email = auth.currentUser?.email
        if (!TurnoLogDefaults.isDevEmail(email)) {
            emit(emptyList())
            return@flow
        }

        val registrosFlow = db.collectionGroup("registros_diarios").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val reg = doc.toObject(RegistroDiario::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { r ->
                            val uid = r.userId.ifBlank { doc.reference.parent.parent?.id.orEmpty() }
                            if (uid != r.userId) r.copy(userId = uid) else r
                        } ?: return@mapNotNull null
                    if (!reg.excluido) return@mapNotNull null
                    ItemExcluidoUi(
                        idUnico = "REG_${doc.reference.path}",
                        entidade = EntidadeAuditoria.REGISTRO,
                        docId = reg.id,
                        docPath = doc.reference.path,
                        ownerUserId = reg.userId,
                        titulo = "${reg.dataReferencia} • ${reg.turno}",
                        subtitulo = "Setor: ${reg.setor} • Autor: ${reg.autorDisplay}",
                        excluidoEm = reg.excluidoEm ?: reg.atualizadoEm,
                        excluidoPorNome = reg.excluidoPorNome,
                        excluidoPorEmail = reg.excluidoPorEmail,
                        registro = reg,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val movsFlow = db.collectionGroup("movimentacoes").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val mov = doc.toObject(Movimentacao::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!mov.excluido) return@mapNotNull null
                    val regId = mov.registroDiarioId.ifBlank { doc.reference.parent.parent?.id.orEmpty() }
                    val ownerUid = mov.userId.ifBlank { doc.reference.parent.parent?.parent?.parent?.id.orEmpty() }
                    ItemExcluidoUi(
                        idUnico = "MOV_${doc.reference.path}",
                        entidade = EntidadeAuditoria.MOVIMENTACAO,
                        docId = mov.id,
                        docPath = doc.reference.path,
                        parentId = regId,
                        ownerUserId = ownerUid,
                        titulo = "${if (mov.tipo == TipoMovimentacao.RETORNO.code) "Retorno" else "Saída"} • ${mov.sku}",
                        subtitulo = "${mov.descricao} • ${mov.quantidade} un • Lote: ${mov.lote.ifBlank { "—" }}",
                        excluidoEm = mov.excluidoEm ?: mov.lancadoEm,
                        excluidoPorNome = mov.excluidoPorNome,
                        excluidoPorEmail = mov.excluidoPorEmail,
                        movimentacao = mov,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val ruasFlow = db.collection("ruas").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val rua = doc.toObject(RuaEstoque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!rua.excluido) return@mapNotNull null
                    ItemExcluidoUi(
                        idUnico = "RUA_${doc.reference.path}",
                        entidade = EntidadeAuditoria.RUA,
                        docId = rua.id,
                        docPath = doc.reference.path,
                        titulo = rua.nome,
                        subtitulo = rua.observacao.ifBlank { "Rua do estoque de caixas (paletes preservados)" },
                        excluidoEm = rua.excluidoEm ?: rua.atualizadoEm,
                        excluidoPorNome = rua.excluidoPorNome,
                        excluidoPorEmail = rua.excluidoPorEmail,
                        rua = rua,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val caixasFlow = db.collectionGroup("caixas").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val cx = doc.toObject(CaixaEstoque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!cx.excluido) return@mapNotNull null
                    val ruaId = cx.ruaId.ifBlank { doc.reference.parent.parent?.id.orEmpty() }
                    ItemExcluidoUi(
                        idUnico = "CX_${doc.reference.path}",
                        entidade = EntidadeAuditoria.CAIXA,
                        docId = cx.id,
                        docPath = doc.reference.path,
                        parentId = ruaId,
                        titulo = "${cx.sku} • ${cx.descricao}",
                        subtitulo = "${cx.quantidade} un • ${cx.numeroPaletes.coerceAtLeast(1L)} palete(s) • Rua: $ruaId",
                        excluidoEm = cx.excluidoEm ?: cx.atualizadoEm,
                        excluidoPorNome = cx.excluidoPorNome,
                        excluidoPorEmail = cx.excluidoPorEmail,
                        caixa = cx,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val produtosFlow = db.collection("produtos").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val p = doc.toObject(ProdutoCatalogo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!p.excluido) return@mapNotNull null
                    ItemExcluidoUi(
                        idUnico = "PROD_${doc.reference.path}",
                        entidade = EntidadeAuditoria.PRODUTO,
                        docId = p.id,
                        docPath = doc.reference.path,
                        titulo = "${p.sku} • ${p.nomeItem}",
                        subtitulo = if (p.categoriaNome.isNotBlank()) "Categoria: ${p.categoriaNome}" else "Sem categoria",
                        excluidoEm = p.excluidoEm ?: p.atualizadoEm,
                        excluidoPorNome = p.excluidoPorNome,
                        excluidoPorEmail = p.excluidoPorEmail,
                        produto = p,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val categoriasFlow = db.collection("categorias").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val c = doc.toObject(CategoriaItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!c.excluido) return@mapNotNull null
                    ItemExcluidoUi(
                        idUnico = "CAT_${doc.reference.path}",
                        entidade = EntidadeAuditoria.CATEGORIA,
                        docId = c.id,
                        docPath = doc.reference.path,
                        titulo = c.nome,
                        subtitulo = if (c.contaEstoqueCaixas) "Contabiliza estoque de caixas" else "Categoria padrão",
                        excluidoEm = c.excluidoEm ?: c.atualizadoEm,
                        excluidoPorNome = c.excluidoPorNome,
                        excluidoPorEmail = c.excluidoPorEmail,
                        categoria = c,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val setoresFlow = db.collection("setores").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val s = doc.toObject(SetorCadastrado::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!s.excluido) return@mapNotNull null
                    ItemExcluidoUi(
                        idUnico = "SET_${doc.reference.path}",
                        entidade = EntidadeAuditoria.SETOR,
                        docId = s.id,
                        docPath = doc.reference.path,
                        titulo = s.nome,
                        subtitulo = "Setor operacional",
                        excluidoEm = s.excluidoEm ?: s.atualizadoEm,
                        excluidoPorNome = s.excluidoPorNome,
                        excluidoPorEmail = s.excluidoPorEmail,
                        setor = s,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val portaPaletesFlow = db.collection("porta_paletes").snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val pp = doc.toObject(PortaPaleteEstrutura::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                        ?: return@mapNotNull null
                    if (!pp.excluido) return@mapNotNull null
                    ItemExcluidoUi(
                        idUnico = "PP_${doc.reference.path}",
                        entidade = EntidadeAuditoria.PORTA_PALETE,
                        docId = pp.id,
                        docPath = doc.reference.path,
                        titulo = "[${pp.resolvedModulo.label}] ${pp.displayTitulo}",
                        subtitulo = "${pp.quantidadeColunas} col × ${pp.quantidadeNiveis} nív × ${pp.vagasPorPosicao} vagas (${pp.totalVagas} end.)",
                        excluidoEm = pp.excluidoEm ?: pp.atualizadoEm,
                        excluidoPorNome = pp.excluidoPorNome,
                        excluidoPorEmail = pp.excluidoPorEmail,
                        portaPalete = pp,
                    )
                }
            }
            .catch { emit(emptyList()) }

        val part1 = combine(registrosFlow, movsFlow, ruasFlow, caixasFlow) { r, m, ru, cx ->
            r + m + ru + cx
        }
        val part2 = combine(produtosFlow, categoriasFlow, setoresFlow, portaPaletesFlow) { p, c, s, pp ->
            p + c + s + pp
        }
        emitAll(
            combine(part1, part2) { a, b ->
                (a + b).sortedByDescending { it.excluidoEm ?: Timestamp(0, 0) }
            }.distinctUntilChanged()
        )
    }

    private data class ReaplicacaoEstoqueStatus(
        val aplicado: Boolean = false,
        val parcial: Boolean = false,
        val semSaldoOuRua: Boolean = false,
    )

    private suspend fun reaplicarMovimentacaoNoEstoqueInterno(
        movDocRef: com.google.firebase.firestore.DocumentReference,
        mov: Movimentacao,
        regSetor: String,
        regTurno: String,
        regData: String,
        origemLabel: String,
    ): ReaplicacaoEstoqueStatus {
        if (mov.tipo == TipoMovimentacao.SAIDA.code && mov.estoqueBaixadoQtd > 0L) {
            val plano = runCatching {
                baixarEstoqueCaixasInterno(
                    sku = mov.sku,
                    quantidadeSolicitada = mov.estoqueBaixadoQtd,
                    preferredRuaId = mov.estoqueRuaId.ifBlank { null },
                )
            }.getOrNull() ?: return ReaplicacaoEstoqueStatus(semSaldoOuRua = true)

            val stockMeta = mutableMapOf<String, Any>(
                "estoqueBaixadoQtd" to plano.totalAbatido,
            )
            if (plano.primaryRuaId.isNotBlank()) {
                stockMeta["estoqueRuaId"] = plano.primaryRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH)
            }
            runCatching {
                commitWriteOfflineSafe(
                    movDocRef.set(stockMeta, SetOptions.merge()),
                    OperationType.UPDATE,
                    movDocRef.path,
                )
            }

            if (plano.totalAbatido <= 0L) {
                return ReaplicacaoEstoqueStatus(semSaldoOuRua = true)
            }

            val destinoSaida = mov.resolvedDestinoSaida()
            val tipoAuditoria = if (destinoSaida == DestinoSaida.CD) {
                TipoMovimentacaoCaixa.SAIDA_CD
            } else {
                TipoMovimentacaoCaixa.SAIDA_PRODUCAO
            }
            val totalPaletesRemovidos = plano.operacoes.count { it.removerDocumento }
            plano.operacoes.forEachIndexed { idx, op ->
                val paletesOp = when {
                    op.removerDocumento -> op.caixa.numeroPaletes.coerceAtLeast(1L)
                    totalPaletesRemovidos == 0 && idx == 0 -> mov.numeroPaletes.coerceAtLeast(1L)
                    else -> 1L
                }
                registrarMovimentacaoCaixaInterno(
                    tipo = tipoAuditoria,
                    sku = mov.sku,
                    descricao = mov.descricao,
                    lote = mov.lote.ifBlank { op.caixa.lote },
                    quantidade = op.quantidadeAbatida,
                    numeroPaletes = paletesOp,
                    produtoId = mov.produtoId,
                    ruaOrigemId = op.ruaId,
                    ruaOrigemNome = op.ruaNome,
                    registroDiarioId = mov.registroDiarioId,
                    movimentacaoRegistroId = movDocRef.id,
                    setor = regSetor,
                    turno = regTurno,
                    dataReferencia = regData,
                    observacao = "Reaplicado ao restaurar $origemLabel (${destinoSaida.label})",
                )
            }
            return ReaplicacaoEstoqueStatus(
                aplicado = true,
                parcial = plano.totalAbatido < mov.estoqueBaixadoQtd,
            )
        } else if (mov.tipo == TipoMovimentacao.RETORNO.code &&
            mov.estoqueRetornadoQtd > 0L &&
            mov.estoqueRuaId.isNotBlank()
        ) {
            val returned = runCatching {
                retornarEstoqueCaixasNaRua(
                    ruaId = mov.estoqueRuaId,
                    sku = mov.sku,
                    descricao = mov.descricao,
                    lote = mov.lote,
                    quantidade = mov.estoqueRetornadoQtd,
                    produtoId = mov.produtoId,
                    observacao = "Reaplicado ao restaurar $origemLabel",
                )
            }.getOrNull()

            if (returned == null) {
                runCatching {
                    commitWriteOfflineSafe(
                        movDocRef.set(
                            mapOf(
                                "estoqueRetornadoQtd" to 0L,
                                "estoqueRetornoCaixaId" to "",
                            ),
                            SetOptions.merge(),
                        ),
                        OperationType.UPDATE,
                        movDocRef.path,
                    )
                }
                return ReaplicacaoEstoqueStatus(semSaldoOuRua = true)
            }

            runCatching {
                commitWriteOfflineSafe(
                    movDocRef.set(
                        mapOf(
                            "estoqueRetornoCaixaId" to returned.first.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH),
                            "estoqueRuaId" to mov.estoqueRuaId.take(TurnoLogLimits.MAX_PRODUTO_ID_LENGTH),
                            "estoqueRetornadoQtd" to returned.third,
                        ),
                        SetOptions.merge(),
                    ),
                    OperationType.UPDATE,
                    movDocRef.path,
                )
            }
            registrarMovimentacaoCaixaInterno(
                tipo = TipoMovimentacaoCaixa.RETORNO,
                sku = mov.sku,
                descricao = mov.descricao,
                lote = mov.lote,
                quantidade = returned.third,
                numeroPaletes = 1L,
                produtoId = mov.produtoId,
                ruaDestinoId = mov.estoqueRuaId,
                ruaDestinoNome = returned.second,
                registroDiarioId = mov.registroDiarioId,
                movimentacaoRegistroId = movDocRef.id,
                setor = regSetor,
                turno = regTurno,
                dataReferencia = regData,
                observacao = "Reaplicado ao restaurar $origemLabel",
            )
            return ReaplicacaoEstoqueStatus(aplicado = true)
        }
        return ReaplicacaoEstoqueStatus()
    }

    suspend fun restaurarItemExcluido(
        item: ItemExcluidoUi,
        reaplicarEstoque: Boolean = true,
    ): Result<String> {
        if (!TurnoLogDefaults.isDevEmail(auth.currentUser?.email)) {
            return Result.failure(IllegalAccessException("Somente a conta DEV pode restaurar itens da lixeira."))
        }
        if (item.docPath.isBlank()) {
            return Result.failure(IllegalArgumentException("Caminho do item inválido."))
        }
        val docRef = db.document(item.docPath)
        val includeAtualizadoEm = item.entidade != EntidadeAuditoria.MOVIMENTACAO
        return try {
            val restorePayload = buildRestoreSoftDeletePayload(includeAtualizadoEm = includeAtualizadoEm).toMutableMap()
            if (item.entidade == EntidadeAuditoria.CAIXA) {
                restorePayload["status"] = StatusCaixa.ATIVO.code
                restorePayload["encerradoPorUid"] = ""
                restorePayload["encerradoPorNome"] = ""
                restorePayload["encerradoPorEmail"] = ""
                restorePayload["ruaDestinoId"] = ""
                restorePayload["ruaDestinoNome"] = ""
                restorePayload["caixaDestinoId"] = ""
            }
            if (item.entidade == EntidadeAuditoria.PORTA_PALETE && item.portaPalete != null) {
                val targetModulo = item.portaPalete.resolvedModulo
                val targetNum = item.portaPalete.numero
                val activeConflict = runCatching {
                    getQuerySnapshotOfflineSafe(db.collection("porta_paletes"))
                        .documents
                        .mapNotNull { doc ->
                            doc.toObject(PortaPaleteEstrutura::class.java)?.copy(id = doc.id)
                        }
                        .any {
                            !it.excluido &&
                                it.id != item.docId &&
                                it.resolvedModulo == targetModulo &&
                                it.numero == targetNum
                        }
                }.getOrDefault(false)
                if (activeConflict) {
                    return Result.failure(
                        IllegalStateException(
                            "Já existe um porta-palete ativo com o número $targetNum em ${targetModulo.label}. Edite ou remova o atual antes de restaurar."
                        )
                    )
                }
            }
            // Se for uma caixa cuja rua esteja oculta, restaura a rua também para ficar visível no estoque
            if (item.entidade == EntidadeAuditoria.CAIXA && item.parentId.isNotBlank() && isSafeDocId(item.parentId)) {
                val ruaRef = db.collection("ruas").document(item.parentId)
                val ruaSnap = runCatching { getDocumentOfflineSafe(ruaRef) }.getOrNull()
                if (ruaSnap != null && ruaSnap.exists() && ruaSnap.getBoolean("excluido") == true) {
                    commitWriteOfflineSafe(
                        ruaRef.set(buildRestoreSoftDeletePayload(includeAtualizadoEm = true), SetOptions.merge()),
                        OperationType.UPDATE,
                        ruaRef.path,
                    )
                }
            }
            // Se for uma movimentação cujo registro pai esteja oculto, restaura o registro pai também
            var regSetor = ""
            var regTurno = ""
            var regData = ""
            if (item.entidade == EntidadeAuditoria.MOVIMENTACAO &&
                item.ownerUserId.isNotBlank() &&
                item.parentId.isNotBlank()
            ) {
                val regRef = db.collection("users").document(item.ownerUserId)
                    .collection("registros_diarios").document(item.parentId)
                val regSnap = runCatching { getDocumentOfflineSafe(regRef) }.getOrNull()
                if (regSnap != null && regSnap.exists()) {
                    regSetor = regSnap.getString("setor").orEmpty()
                    regTurno = regSnap.getString("turno").orEmpty()
                    regData = regSnap.getString("dataReferencia").orEmpty()
                    if (regSnap.getBoolean("excluido") == true) {
                        commitWriteOfflineSafe(
                            regRef.set(buildRestoreSoftDeletePayload(includeAtualizadoEm = true), SetOptions.merge()),
                            OperationType.UPDATE,
                            regRef.path,
                        )
                    }
                }
            }

            commitWriteOfflineSafe(
                docRef.set(restorePayload, SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )

            var reaplicados = 0
            var parciais = 0
            var falhasSaldoOuRua = 0
            var tentouReaplicar = false

            if (reaplicarEstoque && item.entidade == EntidadeAuditoria.REGISTRO) {
                val regSnap = runCatching { getDocumentOfflineSafe(docRef) }.getOrNull()
                if (regSnap != null && regSnap.exists()) {
                    regSetor = regSnap.getString("setor").orEmpty()
                    regTurno = regSnap.getString("turno").orEmpty()
                    regData = regSnap.getString("dataReferencia").orEmpty()
                }
                val movsColRef = docRef.collection("movimentacoes")
                val movsSnap = runCatching { getQuerySnapshotOfflineSafe(movsColRef) }.getOrNull()
                val movsParaReaplicar = movsSnap?.documents?.mapNotNull { doc ->
                    val mov = doc.toObject(
                        Movimentacao::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ) ?: return@mapNotNull null
                    if (mov.excluido) return@mapNotNull null
                    doc.reference to mov
                }.orEmpty()
                for ((movRef, mov) in movsParaReaplicar) {
                    val elegivel = (mov.tipo == TipoMovimentacao.SAIDA.code && mov.estoqueBaixadoQtd > 0L) ||
                        (mov.tipo == TipoMovimentacao.RETORNO.code && mov.estoqueRetornadoQtd > 0L && mov.estoqueRuaId.isNotBlank())
                    if (!elegivel) continue
                    tentouReaplicar = true
                    val status = reaplicarMovimentacaoNoEstoqueInterno(
                        movDocRef = movRef,
                        mov = mov,
                        regSetor = regSetor,
                        regTurno = regTurno,
                        regData = regData,
                        origemLabel = "registro",
                    )
                    if (status.aplicado) reaplicados++
                    if (status.parcial) parciais++
                    if (status.semSaldoOuRua) falhasSaldoOuRua++
                }
            } else if (reaplicarEstoque && item.entidade == EntidadeAuditoria.MOVIMENTACAO) {
                val movSnap = runCatching { getDocumentOfflineSafe(docRef) }.getOrNull()
                val mov = movSnap?.toObject(
                    Movimentacao::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                if (mov != null) {
                    val elegivel = (mov.tipo == TipoMovimentacao.SAIDA.code && mov.estoqueBaixadoQtd > 0L) ||
                        (mov.tipo == TipoMovimentacao.RETORNO.code && mov.estoqueRetornadoQtd > 0L && mov.estoqueRuaId.isNotBlank())
                    if (elegivel) {
                        tentouReaplicar = true
                        val status = reaplicarMovimentacaoNoEstoqueInterno(
                            movDocRef = docRef,
                            mov = mov,
                            regSetor = regSetor,
                            regTurno = regTurno,
                            regData = regData,
                            origemLabel = "lançamento",
                        )
                        if (status.aplicado) reaplicados++
                        if (status.parcial) parciais++
                        if (status.semSaldoOuRua) falhasSaldoOuRua++
                    }
                }
            }

            val baseMsg = "${item.entidade.label} \"${item.titulo}\" restaurado(a)!"
            val estoqueSuffix = when {
                !reaplicarEstoque && (item.entidade == EntidadeAuditoria.REGISTRO || item.entidade == EntidadeAuditoria.MOVIMENTACAO) ->
                    " Estoque mantido sem alteração."
                !tentouReaplicar -> ""
                reaplicados > 0 && parciais == 0 && falhasSaldoOuRua == 0 ->
                    " $reaplicados mov. de estoque reaplicada(s)."
                reaplicados > 0 ->
                    " $reaplicados mov. reaplicada(s) (parcial/indisponível em alguns itens)."
                falhasSaldoOuRua > 0 ->
                    " Estoque não reaplicado (sem saldo ou rua oculta)."
                else -> ""
            }
            val finalMsg = baseMsg + estoqueSuffix

            registrarAuditoriaInterno(
                entidade = item.entidade,
                acao = AcaoAuditoria.RESTAURACAO,
                docId = item.docId,
                docPath = item.docPath,
                parentId = item.parentId,
                ownerUserId = item.ownerUserId,
                titulo = item.titulo,
                resumo = "${item.entidade.label} restaurado(a) pelo painel DEV$estoqueSuffix",
            )
            Result.success(finalMsg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun reverterAlteracaoAuditoria(auditoria: RegistroAuditoria): Result<Unit> {
        if (!TurnoLogDefaults.isDevEmail(auth.currentUser?.email)) {
            return Result.failure(IllegalAccessException("Somente a conta DEV pode reverter alterações."))
        }
        if (auditoria.docPath.isBlank() || auditoria.dadosAnteriores.isEmpty()) {
            return Result.failure(IllegalArgumentException("Este registro não possui dados anteriores para reverter."))
        }
        val docRef = db.document(auditoria.docPath)
        val includeAtualizadoEm = auditoria.entidadeEnum != EntidadeAuditoria.MOVIMENTACAO
        return try {
            val payload = auditoria.dadosAnteriores.toMutableMap()
            if (includeAtualizadoEm) {
                payload["atualizadoEm"] = FieldValue.serverTimestamp()
            }
            commitWriteOfflineSafe(
                docRef.set(payload, SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )
            registrarAuditoriaInterno(
                entidade = auditoria.entidadeEnum,
                acao = AcaoAuditoria.RESTAURACAO,
                docId = auditoria.docId,
                docPath = auditoria.docPath,
                parentId = auditoria.parentId,
                ownerUserId = auditoria.ownerUserId,
                titulo = auditoria.titulo,
                resumo = "Alteração revertida para o estado anterior (${auditoria.resumo})",
                dadosNovos = auditoria.dadosAnteriores,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }
}
