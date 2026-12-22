package com.example.data.repository

import android.content.Context
import android.util.Log
import com.crusoefoods.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AcaoAuditoria
import com.example.data.model.EntidadeAuditoria
import com.example.data.model.ModuloWms
import com.example.data.model.MovimentacaoWms
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.PortaPaleteFormInput
import com.example.data.model.ResultadoBuscaWms
import com.example.data.model.StatusVagaWms
import com.example.data.model.TipoMovimentacaoWms
import com.example.data.model.VagaPortaPalete
import com.example.data.model.buildPortaPaleteDocId
import com.example.data.model.buildVagaDocId
import com.example.data.model.classificarMatchBuscaWms
import com.example.data.model.detectarVagasImpedindoReducao
import com.example.data.model.formatEnderecoCompleto
import com.example.data.model.formatEnderecoPosicao
import com.example.data.model.formatQuantidadeWms
import com.example.data.model.formatVagaLabel
import com.example.data.model.normalizeHexColor
import com.example.data.sync.isDeviceOnline
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

private const val WMS_BATCH_CHUNK_SIZE = 420
private const val WMS_COLLECTION_PORTA_PALETES = "porta_paletes"
private const val WMS_SUBCOLLECTION_VAGAS = "vagas"
private const val WMS_COLLECTION_MOVIMENTACOES = "movimentacoes_wms"

class PortaPaleteConflictException(
    message: String,
    val enderecosBloqueados: List<String> = emptyList(),
) : IllegalStateException(message)

class PortaPaleteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val isOnlineProvider: () -> Boolean = { true },
    val modulo: ModuloWms = ModuloWms.ROTULOS,
) {
    constructor(context: Context, modulo: ModuloWms = ModuloWms.ROTULOS) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        isOnlineProvider = { isDeviceOnline(context.applicationContext) },
        modulo = modulo,
    )

    private val portaPaletesCol get() = db.collection(WMS_COLLECTION_PORTA_PALETES)
    private val movimentacoesCol get() = db.collection(WMS_COLLECTION_MOVIMENTACOES)
    private val auditoriaCol get() = db.collection("historico_auditoria")

    private fun vagasCol(ppId: String) = portaPaletesCol.document(ppId).collection(WMS_SUBCOLLECTION_VAGAS)

    private fun currentUserIdentity(): Triple<String, String, String> {
        val user = auth.currentUser
        val uid = user?.uid.orEmpty().ifBlank { "desconhecido" }
        val nome = user?.displayName?.trim().orEmpty()
        val email = user?.email?.trim().orEmpty()
        return Triple(uid, nome, email)
    }

    fun observePortaPaletes(): Flow<List<PortaPaleteEstrutura>> {
        return portaPaletesCol
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { doc ->
                        doc.toObject(PortaPaleteEstrutura::class.java)?.copy(id = doc.id)
                    }
                    .filter { !it.excluido && it.resolvedModulo == modulo }
                    .sortedBy { it.numero }
            }
    }

    fun observeMovimentacoesWms(): Flow<List<MovimentacaoWms>> {
        return movimentacoesCol
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { doc ->
                        doc.toObject(MovimentacaoWms::class.java)?.copy(id = doc.id)
                    }
                    .filter { it.resolvedModulo == modulo }
                    .sortedByDescending { it.criadoEm ?: Timestamp(0, 0) }
            }
    }

    fun observeVagas(portaPaleteId: String): Flow<List<VagaPortaPalete>> {
        return vagasCol(portaPaleteId)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { doc ->
                        doc.toObject(VagaPortaPalete::class.java)?.copy(id = doc.id)
                    }
                    .sortedWith(compareBy({ it.colunaY }, { it.nivelZ }, { it.vagaCodigo }))
            }
    }

    suspend fun criarPortaPalete(input: PortaPaleteFormInput): Result<PortaPaleteEstrutura> {
        val path = WMS_COLLECTION_PORTA_PALETES
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            require(input.numero >= 1) { "Informe um número válido para o porta-palete (mínimo 1)." }
            require(input.quantidadeColunas >= 1) { "A quantidade de colunas (Y) deve ser no mínimo 1." }
            require(input.quantidadeNiveis >= 1) { "A quantidade de níveis (Z) deve ser no mínimo 1." }
            require(input.vagasPorPosicao >= 1) { "A quantidade de vagas por posição deve ser no mínimo 1." }

            val allDocs = portaPaletesCol.get().await().documents
            val existentes = allDocs
                .mapNotNull { doc -> doc.toObject(PortaPaleteEstrutura::class.java)?.copy(id = doc.id) }
                .filter { !it.excluido && it.resolvedModulo == modulo }
            if (existentes.any { it.numero == input.numero }) {
                throw IllegalArgumentException("Já existe um porta-palete com o número ${input.numero} em ${modulo.label}. Escolha outro número X.")
            }

            val baseDocId = buildPortaPaleteDocId(input.numero, modulo)
            val allIds = allDocs.map { it.id }.toSet()
            val ppId = if (baseDocId !in allIds) {
                baseDocId
            } else {
                "${baseDocId}_${System.currentTimeMillis()}"
            }

            val now = Timestamp.now()
            val corMont = normalizeHexColor(input.corMontantesHex, "#1E40AF")
            val corLong = normalizeHexColor(input.corLongarinasHex, "#F97316")
            val nomeLimpo = input.nome.trim().take(100)

            val docData = mutableMapOf<String, Any>(
                "userId" to uid,
                "modulo" to modulo.code,
                "numero" to input.numero,
                "nome" to nomeLimpo,
                "quantidadeColunas" to input.quantidadeColunas,
                "quantidadeNiveis" to input.quantidadeNiveis,
                "vagasPorPosicao" to input.vagasPorPosicao,
                "paletaNome" to input.paletaNome.trim().take(60),
                "corMontantesHex" to corMont,
                "corLongarinasHex" to corLong,
                "vagasOcupadasCount" to 0,
                "vagasBloqueadasCount" to 0,
                "criadoPorNome" to nomeUser.take(120),
                "criadoPorEmail" to emailUser.take(160),
                "excluido" to false,
                "criadoEm" to now,
                "atualizadoEm" to now,
            )
            input.widthM?.takeIf { it > 0 }?.let { docData["widthM"] = it }
            input.heightM?.takeIf { it > 0 }?.let { docData["heightM"] = it }
            input.depthM?.takeIf { it > 0 }?.let { docData["depthM"] = it }
            input.levelSpacingM?.takeIf { it > 0 }?.let { docData["levelSpacingM"] = it }

            val ppRef = portaPaletesCol.document(ppId)
            ppRef.set(docData).await()

            val vagasOps = buildVagaDocsToCreate(
                ppId = ppId,
                numeroPP = input.numero,
                colunasY = input.quantidadeColunas,
                niveisZ = input.quantidadeNiveis,
                vagasPorPosicao = input.vagasPorPosicao,
                existingIds = emptySet(),
                uid = uid,
                nomeUser = nomeUser,
                emailUser = emailUser,
                now = now,
            )
            commitVagaWritesInChunks(ppId, vagasOps)

            val criada = PortaPaleteEstrutura(
                id = ppId,
                userId = uid,
                modulo = modulo.code,
                numero = input.numero,
                nome = nomeLimpo,
                quantidadeColunas = input.quantidadeColunas,
                quantidadeNiveis = input.quantidadeNiveis,
                vagasPorPosicao = input.vagasPorPosicao,
                widthM = input.widthM,
                heightM = input.heightM,
                depthM = input.depthM,
                levelSpacingM = input.levelSpacingM,
                paletaNome = input.paletaNome,
                corMontantesHex = corMont,
                corLongarinasHex = corLong,
                criadoPorNome = nomeUser,
                criadoPorEmail = emailUser,
                criadoEm = now,
                atualizadoEm = now,
            )
            registrarAuditoriaWms(
                entidade = EntidadeAuditoria.PORTA_PALETE,
                acao = AcaoAuditoria.CRIACAO,
                docId = ppId,
                docPath = "$WMS_COLLECTION_PORTA_PALETES/$ppId",
                titulo = "[${modulo.label}] ${criada.displayTitulo}",
                resumo = "Porta-palete criado: ${criada.quantidadeColunas} col × ${criada.quantidadeNiveis} nív × ${criada.vagasPorPosicao} vagas (${criada.totalVagas} endereços)",
                dadosNovos = mapOf(
                    "modulo" to modulo.code,
                    "numero" to criada.numero,
                    "nome" to criada.nome,
                    "quantidadeColunas" to criada.quantidadeColunas,
                    "quantidadeNiveis" to criada.quantidadeNiveis,
                    "vagasPorPosicao" to criada.vagasPorPosicao,
                ),
            )
            criada
        }.onFailure { error ->
            if (error !is IllegalArgumentException && error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun editarPortaPalete(
        atual: PortaPaleteEstrutura,
        input: PortaPaleteFormInput,
    ): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/${atual.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            require(input.numero >= 1) { "Informe um número válido para o porta-palete (mínimo 1)." }
            require(input.quantidadeColunas >= 1) { "A quantidade de colunas (Y) deve ser no mínimo 1." }
            require(input.quantidadeNiveis >= 1) { "A quantidade de níveis (Z) deve ser no mínimo 1." }
            require(input.vagasPorPosicao >= 1) { "A quantidade de vagas por posição deve ser no mínimo 1." }

            if (input.numero != atual.numero) {
                val conflitoNum = portaPaletesCol.get().await().documents
                    .mapNotNull { doc -> doc.toObject(PortaPaleteEstrutura::class.java)?.copy(id = doc.id) }
                    .any { !it.excluido && it.resolvedModulo == modulo && it.id != atual.id && it.numero == input.numero }
                if (conflitoNum) {
                    throw IllegalArgumentException("Já existe outro porta-palete com o número ${input.numero} em ${modulo.label}.")
                }
            }

            val vagasSnap = vagasCol(atual.id).get().await()
            val vagasAtuais = vagasSnap.documents.mapNotNull { doc ->
                doc.toObject(VagaPortaPalete::class.java)?.copy(id = doc.id)
            }

            val bloqueios = detectarVagasImpedindoReducao(
                vagasAtuais = vagasAtuais,
                novasColunasY = input.quantidadeColunas,
                novosNiveisZ = input.quantidadeNiveis,
                novasVagasPorPosicao = input.vagasPorPosicao,
            )
            if (bloqueios.isNotEmpty()) {
                val preview = bloqueios.take(8).joinToString(", ") { it.resolvedEnderecoCompleto }
                val extra = if (bloqueios.size > 8) " e mais ${bloqueios.size - 8}" else ""
                throw PortaPaleteConflictException(
                    message = "Não é possível reduzir a estrutura porque ${bloqueios.size} vaga(s) fora do novo limite estão ocupadas ou bloqueadas: $preview$extra.",
                    enderecosBloqueados = bloqueios.map { it.resolvedEnderecoCompleto },
                )
            }

            val now = Timestamp.now()
            val corMont = normalizeHexColor(input.corMontantesHex, atual.corMontantesHex)
            val corLong = normalizeHexColor(input.corLongarinasHex, atual.corLongarinasHex)

            val codigosPermitidos = (0 until input.vagasPorPosicao).map { formatVagaLabel(it) }.toSet()
            val vagasParaRemover = vagasAtuais.filter { v ->
                (v.colunaY > input.quantidadeColunas ||
                    v.nivelZ > input.quantidadeNiveis ||
                    v.vagaCodigo.uppercase(Locale.ROOT) !in codigosPermitidos) &&
                    v.isLivre
            }

            val vagasMantidas = vagasAtuais.filterNot { rem -> vagasParaRemover.any { it.id == rem.id } }
            val existingIds = vagasMantidas.map { it.id }.toSet()

            val updateMap = mutableMapOf<String, Any>(
                "numero" to input.numero,
                "nome" to input.nome.trim().take(100),
                "quantidadeColunas" to input.quantidadeColunas,
                "quantidadeNiveis" to input.quantidadeNiveis,
                "vagasPorPosicao" to input.vagasPorPosicao,
                "paletaNome" to input.paletaNome.trim().take(60),
                "corMontantesHex" to corMont,
                "corLongarinasHex" to corLong,
                "vagasOcupadasCount" to vagasMantidas.count { it.isOcupada },
                "vagasBloqueadasCount" to vagasMantidas.count { it.isBloqueada },
                "atualizadoEm" to now,
            )
            updateMap["widthM"] = input.widthM?.takeIf { it > 0 } ?: FieldValue.delete()
            updateMap["heightM"] = input.heightM?.takeIf { it > 0 } ?: FieldValue.delete()
            updateMap["depthM"] = input.depthM?.takeIf { it > 0 } ?: FieldValue.delete()
            updateMap["levelSpacingM"] = input.levelSpacingM?.takeIf { it > 0 } ?: FieldValue.delete()

            portaPaletesCol.document(atual.id).update(updateMap).await()

            // Update addresses on kept slots if rack number (X) changed
            if (input.numero != atual.numero) {
                vagasMantidas.chunked(WMS_BATCH_CHUNK_SIZE).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { vaga ->
                        val posAddr = formatEnderecoPosicao(input.numero, vaga.colunaY, vaga.nivelZ)
                        val fullAddr = formatEnderecoCompleto(input.numero, vaga.colunaY, vaga.nivelZ, vaga.vagaCodigo)
                        batch.update(
                            vagasCol(atual.id).document(vaga.id),
                            mapOf(
                                "numeroPP" to input.numero,
                                "enderecoPosicao" to posAddr,
                                "enderecoCompleto" to fullAddr,
                                "atualizadoEm" to now,
                            ),
                        )
                    }
                    batch.commit().await()
                }
            }

            // Create missing slots when expanding
            val novasVagas = buildVagaDocsToCreate(
                ppId = atual.id,
                numeroPP = input.numero,
                colunasY = input.quantidadeColunas,
                niveisZ = input.quantidadeNiveis,
                vagasPorPosicao = input.vagasPorPosicao,
                existingIds = existingIds,
                uid = uid,
                nomeUser = nomeUser,
                emailUser = emailUser,
                now = now,
            )
            commitVagaWritesInChunks(atual.id, novasVagas)

            // Safely delete only empty LIVRE excess slots
            vagasParaRemover.chunked(WMS_BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { vaga ->
                    batch.delete(vagasCol(atual.id).document(vaga.id))
                }
                batch.commit().await()
            }
            registrarAuditoriaWms(
                entidade = EntidadeAuditoria.PORTA_PALETE,
                acao = AcaoAuditoria.EDICAO,
                docId = atual.id,
                docPath = path,
                titulo = "[${modulo.label}] PP ${input.numero} — ${input.nome.trim().ifBlank { atual.nome }}",
                resumo = "Estrutura alterada: ${atual.quantidadeColunas}×${atual.quantidadeNiveis}×${atual.vagasPorPosicao} → ${input.quantidadeColunas}×${input.quantidadeNiveis}×${input.vagasPorPosicao}",
                dadosAnteriores = mapOf(
                    "numero" to atual.numero,
                    "nome" to atual.nome,
                    "quantidadeColunas" to atual.quantidadeColunas,
                    "quantidadeNiveis" to atual.quantidadeNiveis,
                    "vagasPorPosicao" to atual.vagasPorPosicao,
                    "corMontantesHex" to atual.corMontantesHex,
                    "corLongarinasHex" to atual.corLongarinasHex,
                ),
                dadosNovos = mapOf(
                    "numero" to input.numero,
                    "nome" to input.nome.trim().take(100),
                    "quantidadeColunas" to input.quantidadeColunas,
                    "quantidadeNiveis" to input.quantidadeNiveis,
                    "vagasPorPosicao" to input.vagasPorPosicao,
                    "corMontantesHex" to corMont,
                    "corLongarinasHex" to corLong,
                ),
            )
        }.onFailure { error ->
            if (error !is IllegalArgumentException && error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun duplicarPortaPalete(
        origem: PortaPaleteEstrutura,
        todosAtivos: List<PortaPaleteEstrutura>,
    ): Result<PortaPaleteEstrutura> {
        val proximoNumero = (todosAtivos.maxOfOrNull { it.numero } ?: 0) + 1
        val nomeCopia = if (origem.nome.isBlank()) "Cópia de ${origem.displayCurto}" else "${origem.nome} (Cópia)"
        return criarPortaPalete(
            PortaPaleteFormInput(
                numero = proximoNumero,
                nome = nomeCopia.take(100),
                quantidadeColunas = origem.quantidadeColunas,
                quantidadeNiveis = origem.quantidadeNiveis,
                vagasPorPosicao = origem.vagasPorPosicao,
                widthM = origem.widthM,
                heightM = origem.heightM,
                depthM = origem.depthM,
                levelSpacingM = origem.levelSpacingM,
                paletaNome = origem.paletaNome,
                corMontantesHex = origem.corMontantesHex,
                corLongarinasHex = origem.corLongarinasHex,
            ),
        ).onSuccess { copia ->
            registrarAuditoriaWms(
                entidade = EntidadeAuditoria.PORTA_PALETE,
                acao = AcaoAuditoria.DUPLICACAO,
                docId = copia.id,
                docPath = "$WMS_COLLECTION_PORTA_PALETES/${copia.id}",
                titulo = "[${modulo.label}] ${copia.displayTitulo}",
                resumo = "Estrutura duplicada a partir de ${origem.displayTitulo}",
            )
        }
    }

    suspend fun excluirPortaPalete(estrutura: PortaPaleteEstrutura): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/${estrutura.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            val vagasSnap = vagasCol(estrutura.id).get().await()
            val ocupadas = vagasSnap.documents
                .mapNotNull { it.toObject(VagaPortaPalete::class.java)?.copy(id = it.id) }
                .filter { it.isOcupada }
                .sortedWith(compareBy({ it.colunaY }, { it.nivelZ }, { it.vagaCodigo }))

            if (ocupadas.isNotEmpty()) {
                val preview = ocupadas.take(8).joinToString(", ") { it.resolvedEnderecoCompleto }
                val extra = if (ocupadas.size > 8) " e mais ${ocupadas.size - 8}" else ""
                throw PortaPaleteConflictException(
                    message = "Não é possível excluir ${estrutura.displayCurto}: existem ${ocupadas.size} vaga(s) ocupada(s) ($preview$extra).",
                    enderecosBloqueados = ocupadas.map { it.resolvedEnderecoCompleto },
                )
            }

            val now = Timestamp.now()
            portaPaletesCol.document(estrutura.id).update(
                mapOf(
                    "excluido" to true,
                    "excluidoEm" to now,
                    "excluidoPorUid" to uid,
                    "excluidoPorNome" to nomeUser.take(120),
                    "excluidoPorEmail" to emailUser.take(160),
                    "atualizadoEm" to now,
                ),
            ).await()
            registrarAuditoriaWms(
                entidade = EntidadeAuditoria.PORTA_PALETE,
                acao = AcaoAuditoria.EXCLUSAO,
                docId = estrutura.id,
                docPath = path,
                titulo = "[${modulo.label}] ${estrutura.displayTitulo}",
                resumo = "Porta-palete movido para a lixeira DEV (${estrutura.totalVagas} endereços preservados)",
            )
            Unit
        }.onFailure { error ->
            if (error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun adicionarProdutoNaVaga(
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
    ): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/$portaPaleteId/$WMS_SUBCOLLECTION_VAGAS/${vaga.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            require(produtoNome.isNotBlank()) { "Informe o nome do produto." }
            require(quantidade > 0.0) { "A quantidade deve ser maior que zero." }

            val now = Timestamp.now()
            val ppRef = portaPaletesCol.document(portaPaleteId)
            val vagaRef = vagasCol(portaPaleteId).document(vaga.id)

            db.runTransaction { tx ->
                val ppSnap = tx.get(ppRef)
                val vSnap = tx.get(vagaRef)
                if (!ppSnap.exists() || !vSnap.exists()) {
                    throw PortaPaleteConflictException("A vaga ou estrutura não foi encontrada. Atualize a tela e tente novamente.")
                }
                val statusAtual = StatusVagaWms.fromCode(vSnap.getString("status"))
                if (statusAtual != StatusVagaWms.LIVRE) {
                    throw PortaPaleteConflictException("A vaga ${vaga.resolvedEnderecoCompleto} não está mais livre (status atual: ${statusAtual.label}).")
                }
                val occAtual = (ppSnap.getLong("vagasOcupadasCount") ?: 0L).toInt()
                tx.update(
                    vagaRef,
                    mapOf(
                        "status" to StatusVagaWms.OCUPADA.code,
                        "produtoNome" to produtoNome.trim().take(160),
                        "sku" to sku.trim().take(64),
                        "quantidade" to quantidade,
                        "unidade" to unidade.trim().ifBlank { "UN" }.take(24),
                        "lote" to lote.trim().take(64),
                        "validade" to validade.trim().take(24),
                        "dataEntrada" to dataEntrada.trim().take(24),
                        "observacao" to observacao.trim().take(200),
                        "atualizadoPorUid" to uid,
                        "atualizadoPorNome" to nomeUser.take(120),
                        "atualizadoPorEmail" to emailUser.take(160),
                        "atualizadoEm" to now,
                    ),
                )
                tx.update(
                    ppRef,
                    mapOf(
                        "vagasOcupadasCount" to (occAtual + 1),
                        "atualizadoEm" to now,
                    ),
                )
            }.await()

            registrarMovimentacaoWms(
                tipo = TipoMovimentacaoWms.ENTRADA,
                ppDestinoId = portaPaleteId,
                enderecoDestino = vaga.resolvedEnderecoCompleto,
                sku = sku,
                produtoNome = produtoNome,
                quantidade = quantidade,
                unidade = unidade,
                lote = lote,
                observacao = observacao,
            )
        }.onFailure { error ->
            if (error !is IllegalArgumentException && error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun registrarSaidaDaVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        quantidadeSaida: Double,
        observacao: String,
    ): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/$portaPaleteId/$WMS_SUBCOLLECTION_VAGAS/${vaga.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            require(quantidadeSaida > 0.0) { "A quantidade de saída deve ser maior que zero." }

            val now = Timestamp.now()
            val ppRef = portaPaletesCol.document(portaPaleteId)
            val vagaRef = vagasCol(portaPaleteId).document(vaga.id)
            var skuLog = vaga.sku
            var prodLog = vaga.produtoNome
            var uniLog = vaga.unidade
            var loteLog = vaga.lote

            db.runTransaction { tx ->
                val ppSnap = tx.get(ppRef)
                val vSnap = tx.get(vagaRef)
                if (!ppSnap.exists() || !vSnap.exists()) {
                    throw PortaPaleteConflictException("A vaga ou estrutura não foi encontrada. Atualize a tela e tente novamente.")
                }
                val statusAtual = StatusVagaWms.fromCode(vSnap.getString("status"))
                if (statusAtual != StatusVagaWms.OCUPADA) {
                    throw PortaPaleteConflictException("Esta vaga não está ocupada.")
                }
                val saldoAtual = vSnap.getDouble("quantidade") ?: 0.0
                if (quantidadeSaida > saldoAtual + 0.0001) {
                    throw IllegalArgumentException("Quantidade de saída maior que o saldo disponível ($saldoAtual).")
                }
                skuLog = vSnap.getString("sku").orEmpty()
                prodLog = vSnap.getString("produtoNome").orEmpty()
                uniLog = vSnap.getString("unidade").orEmpty().ifBlank { "UN" }
                loteLog = vSnap.getString("lote").orEmpty()

                val novoSaldo = (saldoAtual - quantidadeSaida).let { if (it < 0.0001) 0.0 else it }
                if (novoSaldo <= 0.0) {
                    val occAtual = (ppSnap.getLong("vagasOcupadasCount") ?: 1L).toInt()
                    tx.update(
                        vagaRef,
                        mapOf(
                            "status" to StatusVagaWms.LIVRE.code,
                            "produtoNome" to "",
                            "sku" to "",
                            "quantidade" to 0.0,
                            "unidade" to "UN",
                            "lote" to "",
                            "validade" to "",
                            "dataEntrada" to "",
                            "observacao" to "",
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                    tx.update(
                        ppRef,
                        mapOf(
                            "vagasOcupadasCount" to (occAtual - 1).coerceAtLeast(0),
                            "atualizadoEm" to now,
                        ),
                    )
                } else {
                    tx.update(
                        vagaRef,
                        mapOf(
                            "quantidade" to novoSaldo,
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                }
            }.await()

            registrarMovimentacaoWms(
                tipo = TipoMovimentacaoWms.SAIDA,
                ppOrigemId = portaPaleteId,
                enderecoOrigem = vaga.resolvedEnderecoCompleto,
                sku = skuLog,
                produtoNome = prodLog,
                quantidade = quantidadeSaida,
                unidade = uniLog,
                lote = loteLog,
                observacao = observacao,
            )
        }.onFailure { error ->
            if (error !is IllegalArgumentException && error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun ajustarSaldoVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        novaQuantidade: Double,
        novaUnidade: String,
        novoLote: String,
        novaValidade: String,
        novaObservacao: String,
    ): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/$portaPaleteId/$WMS_SUBCOLLECTION_VAGAS/${vaga.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            require(novaQuantidade >= 0.0) { "A quantidade não pode ser negativa." }

            val now = Timestamp.now()
            val ppRef = portaPaletesCol.document(portaPaleteId)
            val vagaRef = vagasCol(portaPaleteId).document(vaga.id)
            var skuLog = vaga.sku
            var prodLog = vaga.produtoNome

            db.runTransaction { tx ->
                val ppSnap = tx.get(ppRef)
                val vSnap = tx.get(vagaRef)
                if (!ppSnap.exists() || !vSnap.exists()) {
                    throw PortaPaleteConflictException("A vaga ou estrutura não foi encontrada. Atualize a tela e tente novamente.")
                }
                val statusAtual = StatusVagaWms.fromCode(vSnap.getString("status"))
                if (statusAtual != StatusVagaWms.OCUPADA) {
                    throw PortaPaleteConflictException("Esta vaga não está ocupada.")
                }
                skuLog = vSnap.getString("sku").orEmpty()
                prodLog = vSnap.getString("produtoNome").orEmpty()
                if (novaQuantidade <= 0.0) {
                    val occAtual = (ppSnap.getLong("vagasOcupadasCount") ?: 1L).toInt()
                    tx.update(
                        vagaRef,
                        mapOf(
                            "status" to StatusVagaWms.LIVRE.code,
                            "produtoNome" to "",
                            "sku" to "",
                            "quantidade" to 0.0,
                            "unidade" to "UN",
                            "lote" to "",
                            "validade" to "",
                            "dataEntrada" to "",
                            "observacao" to "",
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                    tx.update(
                        ppRef,
                        mapOf(
                            "vagasOcupadasCount" to (occAtual - 1).coerceAtLeast(0),
                            "atualizadoEm" to now,
                        ),
                    )
                } else {
                    tx.update(
                        vagaRef,
                        mapOf(
                            "quantidade" to novaQuantidade,
                            "unidade" to novaUnidade.trim().ifBlank { "UN" }.take(24),
                            "lote" to novoLote.trim().take(64),
                            "validade" to novaValidade.trim().take(24),
                            "observacao" to novaObservacao.trim().take(200),
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                }
            }.await()

            registrarMovimentacaoWms(
                tipo = TipoMovimentacaoWms.AJUSTE,
                ppDestinoId = portaPaleteId,
                enderecoDestino = vaga.resolvedEnderecoCompleto,
                sku = skuLog,
                produtoNome = prodLog,
                quantidade = novaQuantidade,
                unidade = novaUnidade.trim().ifBlank { "UN" },
                lote = novoLote,
                observacao = novaObservacao.ifBlank { "Saldo ajustado manualmente" },
            )
        }.onFailure { error ->
            if (error !is IllegalArgumentException && error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun transferirEntreVagas(
        ppOrigemId: String,
        vagaOrigem: VagaPortaPalete,
        ppDestinoId: String,
        vagaDestino: VagaPortaPalete,
        observacao: String,
    ): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/$ppOrigemId/$WMS_SUBCOLLECTION_VAGAS/${vagaOrigem.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            if (ppOrigemId == ppDestinoId && vagaOrigem.id == vagaDestino.id) {
                throw IllegalArgumentException("Selecione uma vaga de destino diferente da origem.")
            }

            val now = Timestamp.now()
            val ppOrigemRef = portaPaletesCol.document(ppOrigemId)
            val ppDestinoRef = portaPaletesCol.document(ppDestinoId)
            val vagaOrigemRef = vagasCol(ppOrigemId).document(vagaOrigem.id)
            val vagaDestinoRef = vagasCol(ppDestinoId).document(vagaDestino.id)

            var skuLog = vagaOrigem.sku
            var prodLog = vagaOrigem.produtoNome
            var qtdLog = vagaOrigem.quantidade
            var uniLog = vagaOrigem.unidade
            var loteLog = vagaOrigem.lote

            db.runTransaction { tx ->
                val srcSnap = tx.get(vagaOrigemRef)
                val dstSnap = tx.get(vagaDestinoRef)
                val ppSrcSnap = tx.get(ppOrigemRef)
                val ppDstSnap = if (ppOrigemId == ppDestinoId) ppSrcSnap else tx.get(ppDestinoRef)

                if (!srcSnap.exists() || !dstSnap.exists() || !ppSrcSnap.exists() || !ppDstSnap.exists()) {
                    throw PortaPaleteConflictException("Uma das vagas ou estruturas selecionadas não foi encontrada. Atualize a tela.")
                }

                val srcStatus = StatusVagaWms.fromCode(srcSnap.getString("status"))
                val dstStatus = StatusVagaWms.fromCode(dstSnap.getString("status"))
                if (srcStatus != StatusVagaWms.OCUPADA) {
                    throw PortaPaleteConflictException("A vaga de origem ${vagaOrigem.resolvedEnderecoCompleto} não está ocupada.")
                }
                if (dstStatus != StatusVagaWms.LIVRE) {
                    throw PortaPaleteConflictException("A vaga de destino ${vagaDestino.resolvedEnderecoCompleto} não está livre.")
                }

                skuLog = srcSnap.getString("sku").orEmpty()
                prodLog = srcSnap.getString("produtoNome").orEmpty()
                qtdLog = srcSnap.getDouble("quantidade") ?: 0.0
                uniLog = srcSnap.getString("unidade").orEmpty().ifBlank { "UN" }
                loteLog = srcSnap.getString("lote").orEmpty()
                val validade = srcSnap.getString("validade").orEmpty()
                val dataEntrada = srcSnap.getString("dataEntrada").orEmpty()
                val obsSrc = observacao.trim().ifBlank { srcSnap.getString("observacao").orEmpty() }.take(200)

                tx.update(
                    vagaDestinoRef,
                    mapOf(
                        "status" to StatusVagaWms.OCUPADA.code,
                        "produtoNome" to prodLog,
                        "sku" to skuLog,
                        "quantidade" to qtdLog,
                        "unidade" to uniLog,
                        "lote" to loteLog,
                        "validade" to validade,
                        "dataEntrada" to dataEntrada,
                        "observacao" to obsSrc,
                        "atualizadoPorUid" to uid,
                        "atualizadoPorNome" to nomeUser.take(120),
                        "atualizadoPorEmail" to emailUser.take(160),
                        "atualizadoEm" to now,
                    ),
                )
                tx.update(
                    vagaOrigemRef,
                    mapOf(
                        "status" to StatusVagaWms.LIVRE.code,
                        "produtoNome" to "",
                        "sku" to "",
                        "quantidade" to 0.0,
                        "unidade" to "UN",
                        "lote" to "",
                        "validade" to "",
                        "dataEntrada" to "",
                        "observacao" to "",
                        "atualizadoPorUid" to uid,
                        "atualizadoPorNome" to nomeUser.take(120),
                        "atualizadoPorEmail" to emailUser.take(160),
                        "atualizadoEm" to now,
                    ),
                )
                if (ppOrigemId != ppDestinoId) {
                    val srcOcc = (ppSrcSnap.getLong("vagasOcupadasCount") ?: 1L).toInt()
                    val dstOcc = (ppDstSnap.getLong("vagasOcupadasCount") ?: 0L).toInt()
                    tx.update(
                        ppOrigemRef,
                        mapOf(
                            "vagasOcupadasCount" to (srcOcc - 1).coerceAtLeast(0),
                            "atualizadoEm" to now,
                        ),
                    )
                    tx.update(
                        ppDestinoRef,
                        mapOf(
                            "vagasOcupadasCount" to (dstOcc + 1),
                            "atualizadoEm" to now,
                        ),
                    )
                }
            }.await()

            registrarMovimentacaoWms(
                tipo = TipoMovimentacaoWms.TRANSFERENCIA,
                ppOrigemId = ppOrigemId,
                enderecoOrigem = vagaOrigem.resolvedEnderecoCompleto,
                ppDestinoId = ppDestinoId,
                enderecoDestino = vagaDestino.resolvedEnderecoCompleto,
                sku = skuLog,
                produtoNome = prodLog,
                quantidade = qtdLog,
                unidade = uniLog,
                lote = loteLog,
                observacao = observacao,
            )
        }.onFailure { error ->
            if (error !is IllegalArgumentException && error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun alterarBloqueioVaga(
        portaPaleteId: String,
        vaga: VagaPortaPalete,
        bloquear: Boolean,
        motivo: String = "",
    ): Result<Unit> {
        val path = "$WMS_COLLECTION_PORTA_PALETES/$portaPaleteId/$WMS_SUBCOLLECTION_VAGAS/${vaga.id}"
        return runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            val now = Timestamp.now()
            val ppRef = portaPaletesCol.document(portaPaleteId)
            val vagaRef = vagasCol(portaPaleteId).document(vaga.id)

            db.runTransaction { tx ->
                val ppSnap = tx.get(ppRef)
                val vSnap = tx.get(vagaRef)
                if (!ppSnap.exists() || !vSnap.exists()) {
                    throw PortaPaleteConflictException("A vaga ou estrutura não foi encontrada. Atualize a tela e tente novamente.")
                }
                val statusAtual = StatusVagaWms.fromCode(vSnap.getString("status"))
                val blqAtual = (ppSnap.getLong("vagasBloqueadasCount") ?: 0L).toInt()
                if (bloquear) {
                    if (statusAtual != StatusVagaWms.LIVRE) {
                        throw PortaPaleteConflictException("Apenas vagas livres podem ser bloqueadas.")
                    }
                    tx.update(
                        vagaRef,
                        mapOf(
                            "status" to StatusVagaWms.BLOQUEADA.code,
                            "observacao" to motivo.trim().take(200),
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                    tx.update(
                        ppRef,
                        mapOf(
                            "vagasBloqueadasCount" to (blqAtual + 1),
                            "atualizadoEm" to now,
                        ),
                    )
                } else {
                    if (statusAtual != StatusVagaWms.BLOQUEADA) {
                        throw PortaPaleteConflictException("Esta vaga não está bloqueada.")
                    }
                    tx.update(
                        vagaRef,
                        mapOf(
                            "status" to StatusVagaWms.LIVRE.code,
                            "observacao" to "",
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                    tx.update(
                        ppRef,
                        mapOf(
                            "vagasBloqueadasCount" to (blqAtual - 1).coerceAtLeast(0),
                            "atualizadoEm" to now,
                        ),
                    )
                }
            }.await()

            registrarMovimentacaoWms(
                tipo = if (bloquear) TipoMovimentacaoWms.BLOQUEIO else TipoMovimentacaoWms.DESBLOQUEIO,
                ppDestinoId = portaPaleteId,
                enderecoDestino = vaga.resolvedEnderecoCompleto,
                observacao = motivo,
            )
        }.onFailure { error ->
            if (error !is PortaPaleteConflictException) {
                handleFirestoreError(error, OperationType.WRITE, path, auth)
            }
        }
    }

    suspend fun listarVagasLivresDePortaPalete(portaPaleteId: String): List<VagaPortaPalete> {
        return runCatching {
            vagasCol(portaPaleteId).get().await().documents
                .mapNotNull { it.toObject(VagaPortaPalete::class.java)?.copy(id = it.id) }
                .filter { it.isLivre }
                .sortedWith(compareBy({ it.colunaY }, { it.nivelZ }, { it.vagaCodigo }))
        }.getOrDefault(emptyList())
    }

    suspend fun buscarEmTodosPortaPaletes(
        query: String,
        portaPaletes: List<PortaPaleteEstrutura>,
    ): List<ResultadoBuscaWms> {
        if (query.trim().isBlank() || portaPaletes.isEmpty()) return emptyList()
        val ppMap = portaPaletes.associateBy { it.id }
        return runCatching {
            val snap = db.collectionGroup(WMS_SUBCOLLECTION_VAGAS).get().await()
            val results = mutableListOf<ResultadoBuscaWms>()
            for (doc in snap.documents) {
                val vaga = doc.toObject(VagaPortaPalete::class.java)?.copy(id = doc.id) ?: continue
                val pp = ppMap[vaga.portaPaleteId] ?: continue
                val campo = classificarMatchBuscaWms(vaga, query) ?: continue
                results.add(ResultadoBuscaWms(portaPalete = pp, vaga = vaga, campoMatch = campo))
            }
            results.sortedWith(
                compareBy(
                    { it.campoMatch != "Endereço" },
                    { !it.vaga.isOcupada },
                    { it.portaPalete.numero },
                    { it.vaga.colunaY },
                    { it.vaga.nivelZ },
                    { it.vaga.vagaCodigo },
                ),
            ).take(40)
        }.onFailure { err ->
            Log.w("PortaPaleteRepository", "Erro ao buscar vagas em todos os porta-paletes", err)
        }.getOrDefault(emptyList())
    }

    private suspend fun registrarMovimentacaoWms(
        tipo: TipoMovimentacaoWms,
        ppOrigemId: String = "",
        enderecoOrigem: String = "",
        ppDestinoId: String = "",
        enderecoDestino: String = "",
        sku: String = "",
        produtoNome: String = "",
        quantidade: Double = 0.0,
        unidade: String = "UN",
        lote: String = "",
        observacao: String = "",
    ) {
        runCatching {
            val (uid, nomeUser, emailUser) = currentUserIdentity()
            val now = Timestamp.now()
            val movData = mapOf(
                "userId" to uid,
                "modulo" to modulo.code,
                "usuarioNome" to nomeUser.take(120),
                "usuarioEmail" to emailUser.take(160),
                "tipo" to tipo.code,
                "portaPaleteOrigemId" to ppOrigemId.take(128),
                "enderecoOrigem" to enderecoOrigem.take(64),
                "portaPaleteDestinoId" to ppDestinoId.take(128),
                "enderecoDestino" to enderecoDestino.take(64),
                "sku" to sku.trim().take(64),
                "produtoNome" to produtoNome.trim().take(160),
                "quantidade" to quantidade.coerceAtLeast(0.0),
                "unidade" to unidade.trim().ifBlank { "UN" }.take(24),
                "lote" to lote.trim().take(64),
                "observacao" to observacao.trim().take(200),
                "criadoEm" to now,
            )
            val movRef = movimentacoesCol.document()
            movRef.set(movData).await()

            val acaoAudit = when (tipo) {
                TipoMovimentacaoWms.ENTRADA, TipoMovimentacaoWms.SAIDA -> AcaoAuditoria.MOVIMENTACAO
                TipoMovimentacaoWms.TRANSFERENCIA -> AcaoAuditoria.TRANSFERENCIA
                TipoMovimentacaoWms.AJUSTE -> AcaoAuditoria.EDICAO
                TipoMovimentacaoWms.BLOQUEIO, TipoMovimentacaoWms.DESBLOQUEIO -> AcaoAuditoria.BLOQUEIO
            }
            val enderecoPrincipal = enderecoDestino.ifBlank { enderecoOrigem }
            val ppPrincipal = ppDestinoId.ifBlank { ppOrigemId }
            val detalhe = when (tipo) {
                TipoMovimentacaoWms.TRANSFERENCIA ->
                    "$enderecoOrigem → $enderecoDestino • ${formatQuantidadeWms(quantidade)} $unidade ($produtoNome)"
                TipoMovimentacaoWms.BLOQUEIO ->
                    "Vaga $enderecoPrincipal bloqueada${if (observacao.isNotBlank()) ": $observacao" else ""}"
                TipoMovimentacaoWms.DESBLOQUEIO ->
                    "Vaga $enderecoPrincipal desbloqueada"
                else ->
                    "${tipo.label}: ${formatQuantidadeWms(quantidade)} $unidade • ${sku.ifBlank { "S/SKU" }} $produtoNome"
            }
            registrarAuditoriaWms(
                entidade = EntidadeAuditoria.VAGA_WMS,
                acao = acaoAudit,
                docId = movRef.id,
                docPath = "$WMS_COLLECTION_PORTA_PALETES/$ppPrincipal",
                parentId = ppPrincipal,
                titulo = "[${modulo.label}] ${tipo.label} • $enderecoPrincipal",
                resumo = detalhe.trim(),
            )
        }.onFailure { err ->
            Log.w("PortaPaleteRepository", "Falha ao registrar movimentação WMS ($tipo)", err)
        }
    }

    private suspend fun registrarAuditoriaWms(
        entidade: EntidadeAuditoria,
        acao: AcaoAuditoria,
        docId: String,
        docPath: String,
        parentId: String = "",
        titulo: String,
        resumo: String,
        dadosAnteriores: Map<String, Any> = emptyMap(),
        dadosNovos: Map<String, Any> = emptyMap(),
    ) {
        val user = auth.currentUser ?: return
        val uid = user.uid
        val nome = user.displayName?.trim().orEmpty()
        val email = user.email?.trim().orEmpty()
        val auditId = "aud_wms_${System.currentTimeMillis()}_${(1000..9999).random()}"
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "entidade" to entidade.code,
            "acao" to acao.code,
            "docId" to docId.trim().take(128).ifBlank { "wms" },
            "docPath" to docPath.trim().take(400),
            "titulo" to titulo.trim().take(200),
            "resumo" to resumo.trim().take(1000),
            "criadoEm" to FieldValue.serverTimestamp(),
        )
        if (nome.isNotBlank()) payload["usuarioNome"] = nome.take(120)
        if (email.isNotBlank()) payload["usuarioEmail"] = email.take(160)
        if (parentId.isNotBlank()) payload["parentId"] = parentId.trim().take(128)
        if (dadosAnteriores.isNotEmpty()) payload["dadosAnteriores"] = dadosAnteriores
        if (dadosNovos.isNotEmpty()) payload["dadosNovos"] = dadosNovos
        runCatching {
            auditoriaCol.document(auditId).set(payload).await()
        }.onFailure { err ->
            Log.w("PortaPaleteRepository", "Falha ao gravar auditoria WMS ($acao)", err)
        }
    }

    private fun buildVagaDocsToCreate(
        ppId: String,
        numeroPP: Int,
        colunasY: Int,
        niveisZ: Int,
        vagasPorPosicao: Int,
        existingIds: Set<String>,
        uid: String,
        nomeUser: String,
        emailUser: String,
        now: Timestamp,
    ): List<Pair<String, Map<String, Any>>> {
        val estimatedSize = (colunasY.toLong() * niveisZ.toLong() * vagasPorPosicao.toLong())
            .coerceIn(0L, 4096L)
            .toInt()
        val list = ArrayList<Pair<String, Map<String, Any>>>(estimatedSize)
        for (y in 1..colunasY) {
            for (z in 1..niveisZ) {
                val posAddr = formatEnderecoPosicao(numeroPP, y, z)
                for (vIdx in 0 until vagasPorPosicao) {
                    val vagaCodigo = formatVagaLabel(vIdx)
                    val docId = buildVagaDocId(y, z, vagaCodigo)
                    if (docId in existingIds) continue
                    val fullAddr = formatEnderecoCompleto(numeroPP, y, z, vagaCodigo)
                    list.add(
                        docId to mapOf(
                            "userId" to uid,
                            "portaPaleteId" to ppId,
                            "numeroPP" to numeroPP,
                            "colunaY" to y,
                            "nivelZ" to z,
                            "vagaCodigo" to vagaCodigo,
                            "enderecoPosicao" to posAddr,
                            "enderecoCompleto" to fullAddr,
                            "status" to StatusVagaWms.LIVRE.code,
                            "produtoNome" to "",
                            "sku" to "",
                            "quantidade" to 0.0,
                            "unidade" to "UN",
                            "lote" to "",
                            "validade" to "",
                            "dataEntrada" to "",
                            "observacao" to "",
                            "atualizadoPorUid" to uid,
                            "atualizadoPorNome" to nomeUser.take(120),
                            "atualizadoPorEmail" to emailUser.take(160),
                            "atualizadoEm" to now,
                        ),
                    )
                }
            }
        }
        return list
    }

    private suspend fun commitVagaWritesInChunks(
        ppId: String,
        docs: List<Pair<String, Map<String, Any>>>,
    ) {
        if (docs.isEmpty()) return
        val col = vagasCol(ppId)
        docs.chunked(WMS_BATCH_CHUNK_SIZE).forEach { chunk ->
            val batch = db.batch()
            for ((docId, data) in chunk) {
                val ref: DocumentReference = col.document(docId)
                batch.set(ref, data, SetOptions.merge())
            }
            batch.commit().await()
        }
    }
}
