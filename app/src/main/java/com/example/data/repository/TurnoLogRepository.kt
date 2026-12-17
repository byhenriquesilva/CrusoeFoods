package com.example.data.repository

import android.content.Context
import com.crusoefoods.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.CargoPermissao
import com.example.data.model.ContaConectada
import com.example.data.model.DeletedRegistroSnapshot
import com.example.data.model.Movimentacao
import com.example.data.model.PalletDetails
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RegistroDiario
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.SetorCadastrado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.buildDefaultSetorDocumentId
import com.example.data.model.buildMovimentacaoReadableBaseId
import com.example.data.model.buildPalletUniqueDocumentId
import com.example.data.model.buildProdutoBaseDocumentId
import com.example.data.model.buildRegistroBaseDocumentId
import com.example.data.model.buildSetorBaseDocumentId
import com.example.data.model.isReadableMovimentacaoDocumentId
import com.example.data.model.isReadableProdutoDocumentId
import com.example.data.model.isReadableRegistroDocumentId
import com.example.data.model.isReadableSetorDocumentId
import com.example.data.model.isValidIsoDate
import com.example.data.model.resolveNextUniqueDocId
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
    ): String {
        val existing = knownExistingIds ?: runCatching {
            getQuerySnapshotOfflineSafe(collectionRef).documents.map { it.id }.toSet()
        }.getOrDefault(emptySet())

        return synchronized(reservedIdsLock) {
            val reserved = reservedDocIdsByCollectionPath.getOrPut(collectionRef.path) { mutableSetOf() }
            reserved.addAll(existing)
            resolveNextUniqueDocId(baseId, reserved)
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
                    }.sortedWith(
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
                            val normalized = if (reg.userId.isBlank()) reg.copy(userId = userId) else reg
                            hydrateOwnRegistroAuthor(normalized)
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
                    ).sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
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
                    ).map { produto ->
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
                    ).sortedBy { it.nome.lowercase() }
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
            commitWriteOfflineSafe(
                docRef.set(updates, com.google.firebase.firestore.SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )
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
                if (doc.metadata.hasPendingWrites()) mov.copy(lancadoEm = null) else mov
            }

            val docRefsToDelete = movsSnap.documents.map { it.reference }
            val chunks = docRefsToDelete.chunked(450)
            if (chunks.isEmpty()) {
                commitWriteOfflineSafe(regRef.delete(), OperationType.DELETE, regRef.path)
            } else {
                for (i in chunks.indices) {
                    val batch = db.batch()
                    chunks[i].forEach { ref -> batch.delete(ref) }
                    if (i == chunks.lastIndex) {
                        batch.delete(regRef)
                    }
                    commitWriteOfflineSafe(batch.commit(), OperationType.DELETE, regRef.path)
                }
            }
            clearPendingScopesWithPrefix("movs_${targetUid}_${registroId}")
            releaseReservedDocId(regRef.parent.path, registroId)

            Result.success(DeletedRegistroSnapshot(registro = registro, movimentacoes = movimentacoes))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, regRef.path, auth)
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
            val regPayload = mutableMapOf<String, Any>(
                "userId" to targetUid,
                "dataReferencia" to reg.dataReferencia,
                "turno" to reg.turno,
                "setor" to reg.setor,
                "criadoEm" to (reg.criadoEm ?: FieldValue.serverTimestamp()),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            if (reg.criadoPorNome.isNotBlank()) {
                regPayload["criadoPorNome"] = reg.criadoPorNome.take(120)
            }
            if (reg.criadoPorEmail.isNotBlank()) {
                regPayload["criadoPorEmail"] = reg.criadoPorEmail.take(160)
            }
            // Parent RegistroDiario must exist before movimentacoes rules check exists(...)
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
    ): Result<String> {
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
            "lancadoEm" to FieldValue.serverTimestamp(),
        )
        if (trimmedProdutoId.isNotBlank()) {
            payload["produtoId"] = trimmedProdutoId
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
            Result.success(docRef.id)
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
        val trimmedPallet = palletDetails.normalized()
        validateMovimentacaoFields(trimmedSku, trimmedDesc, trimmedLote, quantidade, numeroPaletes)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }

        val targetUid = ownerUserId?.takeIf { it.isNotBlank() } ?: uid
        val docRef = db.collection("users").document(targetUid)
            .collection("registros_diarios").document(registroDiarioId)
            .collection("movimentacoes").document(movimentacaoId)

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
        )
        return try {
            commitWriteOfflineSafe(
                docRef.set(updates, com.google.firebase.firestore.SetOptions.merge()),
                OperationType.UPDATE,
                docRef.path,
            )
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
            ).sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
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
            ).sortedByDescending { it.lancadoEm ?: Timestamp(0, 0) }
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
            commitWriteOfflineSafe(docRef.delete(), OperationType.DELETE, docRef.path)
            releaseReservedDocId(docRef.parent.path, movimentacaoId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun cadastrarProduto(sku: String, nomeItem: String): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedSku = sku.trim()
        val trimmedNome = nomeItem.trim()
        validateProdutoFields(trimmedSku, trimmedNome)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        val collectionRef = db.collection("produtos")
        val (autorNome, autorEmail) = resolveCurrentUserAuthor()
        return try {
            val existingSnap = getQuerySnapshotOfflineSafe(collectionRef)
            val existing = existingSnap.toObjects(ProdutoCatalogo::class.java)
            if (existing.any { it.sku.trim().equals(trimmedSku, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe um produto cadastrado com o SKU $trimmedSku."))
            }
            val readableProdId = resolveUniqueReadableDocId(
                collectionRef = collectionRef,
                baseId = buildProdutoBaseDocumentId(trimmedSku, trimmedNome),
                knownExistingIds = existingSnap.documents.map { it.id }.toSet(),
            )
            val docRef = collectionRef.document(readableProdId)
            val payload = mapOf(
                "userId" to uid,
                "sku" to trimmedSku,
                "nomeItem" to trimmedNome,
                "criadoPorNome" to autorNome,
                "criadoPorEmail" to autorEmail,
                "criadoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp(),
            )
            commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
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
        val collectionRef = db.collection("produtos")
        val docRef = collectionRef.document(produto.id)
        return try {
            val existing = getQuerySnapshotOfflineSafe(collectionRef)
                .toObjects(ProdutoCatalogo::class.java)
            if (existing.any { it.id != produto.id && it.sku.trim().equals(trimmedSku, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe outro produto cadastrado com o SKU $trimmedSku."))
            }
            commitWriteOfflineSafe(
                docRef.set(
                    mapOf(
                        "sku" to trimmedSku,
                        "nomeItem" to trimmedNome,
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    ),
                    com.google.firebase.firestore.SetOptions.merge(),
                ),
                OperationType.UPDATE,
                docRef.path,
            )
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
            commitWriteOfflineSafe(docRef.delete(), OperationType.DELETE, docRef.path)
            releaseReservedDocId(docRef.parent.path, produtoId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path, auth)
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

    suspend fun cadastrarSetor(nome: String): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedNome = nome.trim()
        if (trimmedNome.length !in TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH..TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "O nome do setor deve ter entre ${TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH} e ${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH} caracteres."
                )
            )
        }
        val collectionRef = db.collection("setores")
        return try {
            val existingSnap = getQuerySnapshotServerPreferred(collectionRef)
            val existing = existingSnap.toObjects(SetorCadastrado::class.java)
            if (existing.any { it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe um setor cadastrado com o nome \"$trimmedNome\"."))
            }
            val knownIds = existingSnap.documents.map { it.id }.toMutableSet()
            val payload = mapOf(
                "userId" to uid,
                "nome" to trimmedNome,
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
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun atualizarSetor(setorId: String, novoNome: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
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
            val existing = getQuerySnapshotOfflineSafe(collectionRef)
                .toObjects(SetorCadastrado::class.java)
            if (existing.any { it.id != setorId && it.nome.trim().equals(trimmedNome, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Já existe outro setor cadastrado com o nome \"$trimmedNome\"."))
            }
            commitWriteOfflineSafe(
                docRef.set(
                    mapOf(
                        "nome" to trimmedNome,
                        "atualizadoEm" to FieldValue.serverTimestamp(),
                    ),
                    com.google.firebase.firestore.SetOptions.merge(),
                ),
                OperationType.UPDATE,
                docRef.path,
            )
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
        if (!isSafeDocId(setorId)) {
            return Result.failure(IllegalArgumentException("ID do setor inválido."))
        }
        val docRef = db.collection("setores").document(setorId)
        return try {
            commitWriteOfflineSafe(docRef.delete(), OperationType.DELETE, docRef.path)
            releaseReservedDocId(docRef.parent.path, setorId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun migrarSetoresLocaisEPadroesParaGlobal(): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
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

        return try {
            // 1) Setores globais (/setores)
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
                        commitWriteOnlineConfirmed(
                            newSetorRef.set(
                                mapOf(
                                    "userId" to uid,
                                    "nome" to nome,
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
            val adminOrDev = isCurrentUserAdminOrDev()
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
        putPalletDetailsIfPresent(payload, mov.palletDetails)
        return payload
    }

    suspend fun registrarContaConectada(): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val (nome, email) = resolveCurrentUserAuthor()
        val docRef = db.collection("contas_conectadas").document(uid)
        val isDev = isCurrentUserDev()
        return try {
            val snap = getDocumentOfflineSafe(docRef)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "nome" to nome,
                    "email" to email,
                    "cargo" to (if (isDev) CargoPermissao.DEV.code else CargoPermissao.USUARIO.code),
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                commitWriteOfflineSafe(docRef.set(payload), OperationType.CREATE, docRef.path)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "nome" to nome,
                    "email" to email,
                    "ultimoAcessoEm" to FieldValue.serverTimestamp(),
                )
                if (isDev && snap.getString("cargo") != CargoPermissao.DEV.code) {
                    updates["cargo"] = CargoPermissao.DEV.code
                }
                commitWriteOfflineSafe(docRef.update(updates), OperationType.UPDATE, docRef.path)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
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

            val produtosArray = JSONArray()
            for (prodDoc in produtosSnap.documents) {
                val prod = prodDoc.toObject(ProdutoCatalogo::class.java) ?: continue
                produtosArray.put(
                    JSONObject().apply {
                        put("id", prodDoc.id)
                        put("sku", prod.sku)
                        put("nomeItem", prod.nomeItem)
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
                    }
                )
            }

            val root = JSONObject().apply {
                put("versao", 1)
                put("registros_diarios", registrosArray)
                put("produtos", produtosArray)
                put("setores", setoresArray)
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
        return try {
            val root = JSONObject(jsonString)
            var prodCount = 0
            var setorCount = 0
            var regCount = 0
            var movCount = 0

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
                        commitWriteOfflineSafe(
                            ref.set(
                                mapOf(
                                    "userId" to uid,
                                    "sku" to sku,
                                    "nomeItem" to nomeItem,
                                    "criadoPorNome" to nomeAutor,
                                    "criadoPorEmail" to emailAutor,
                                    "criadoEm" to FieldValue.serverTimestamp(),
                                    "atualizadoEm" to FieldValue.serverTimestamp(),
                                )
                            ),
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
                    val setorRef = globalSetoresCol.document(targetSetorId)
                    commitWriteOfflineSafe(
                        setorRef.set(
                            mapOf(
                                "userId" to uid,
                                "nome" to nome,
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

            Result.success(
                BackupRestoreSummary(
                    registrosRestaurados = regCount,
                    movimentacoesRestauradas = movCount,
                    produtosRestaurados = prodCount,
                    setoresRestaurados = setorCount,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path, auth)
            Result.failure(e)
        }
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
}
