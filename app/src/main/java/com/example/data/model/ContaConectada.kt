package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StatusAcessoConta(val code: String, val label: String) {
    PENDENTE("PENDENTE", "Aguardando autorização"),
    AUTORIZADO("AUTORIZADO", "Autorizado"),
    RECUSADO("RECUSADO", "Recusado"),
    REVOGADO("REVOGADO", "Acesso restringido");

    companion object {
        fun fromCode(code: String?): StatusAcessoConta {
            val normalized = code?.trim()?.uppercase().orEmpty()
            // Contas já registradas antes desta regra não possuem statusAcesso e seguem autorizadas
            if (normalized.isBlank()) return AUTORIZADO
            return entries.firstOrNull { it.code == normalized } ?: AUTORIZADO
        }
    }
}

enum class EstadoAcessoConta {
    CARREGANDO,
    AUTORIZADO,
    PENDENTE,
    RECUSADO,
    REVOGADO,
}

@IgnoreExtraProperties
data class ContaConectada(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nome: String = "",
    val email: String = "",
    val cargo: String = CargoPermissao.USUARIO.code,
    val statusAcesso: String = StatusAcessoConta.AUTORIZADO.code,
    val solicitadoEm: Timestamp? = null,
    val statusAtualizadoEm: Timestamp? = null,
    val statusAtualizadoPorEmail: String = "",
    @ServerTimestamp val ultimoAcessoEm: Timestamp? = null,
) {
    val resolvedUid: String
        get() = userId.ifBlank { id }

    val resolvedCargo: CargoPermissao
        get() = if (TurnoLogDefaults.isDevEmail(email)) {
            CargoPermissao.DEV
        } else {
            when (val parsed = CargoPermissao.fromCode(cargo)) {
                CargoPermissao.DEV -> CargoPermissao.USUARIO
                CargoPermissao.ADMIN, CargoPermissao.USUARIO -> parsed
            }
        }

    val resolvedStatusAcesso: StatusAcessoConta
        get() = if (TurnoLogDefaults.isDevEmail(email)) {
            StatusAcessoConta.AUTORIZADO
        } else {
            StatusAcessoConta.fromCode(statusAcesso)
        }
}

data class ContaConectadaResumo(
    val userId: String,
    val nome: String,
    val email: String,
    val registrosCount: Int,
    val cargo: CargoPermissao = CargoPermissao.USUARIO,
    val statusAcesso: StatusAcessoConta = StatusAcessoConta.AUTORIZADO,
    val isCurrentUser: Boolean,
) {
    val isDev: Boolean
        get() = cargo == CargoPermissao.DEV

    val isAdmin: Boolean
        get() = cargo == CargoPermissao.ADMIN

    val canManageOtherAccounts: Boolean
        get() = cargo.canManageOtherAccounts && statusAcesso == StatusAcessoConta.AUTORIZADO

    val tituloDisplay: String
        get() = when {
            nome.isNotBlank() -> nome
            email.isNotBlank() -> email
            else -> "Conta ${userId.take(6)}"
        }

    val subtituloDisplay: String
        get() = when {
            nome.isNotBlank() && email.isNotBlank() -> email
            email.isBlank() && userId.isNotBlank() -> "ID ${userId.take(6)}"
            else -> ""
        }

    val iniciais: String
        get() {
            val base = nome.trim().ifBlank { email.substringBefore("@").trim() }
            val parts = base.split(Regex("[\\s._-]+")).filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
                parts.size == 1 -> parts[0].first().uppercaseChar().toString()
                else -> "?"
            }
        }
}

fun construirResumoContasConectadas(
    contas: List<ContaConectada>,
    registros: List<RegistroDiarioResumo>,
    currentUserId: String,
): List<ContaConectadaResumo> {
    val byUid = linkedMapOf<String, ContaConectadaResumo>()

    for (conta in contas) {
        val uid = conta.resolvedUid.trim()
        if (uid.isBlank()) continue
        val nome = conta.nome.trim()
        val email = conta.email.trim()
        byUid[uid] = ContaConectadaResumo(
            userId = uid,
            nome = nome,
            email = email,
            registrosCount = 0,
            cargo = conta.resolvedCargo,
            statusAcesso = conta.resolvedStatusAcesso,
            isCurrentUser = uid == currentUserId,
        )
    }

    for (item in registros) {
        val reg = item.registro
        val uid = reg.userId.trim()
        if (uid.isBlank()) continue
        val existing = byUid[uid]
        val nome = existing?.nome?.ifBlank { reg.criadoPorNome.trim() } ?: reg.criadoPorNome.trim()
        val email = existing?.email?.ifBlank { reg.criadoPorEmail.trim() } ?: reg.criadoPorEmail.trim()
        val resolvedCargo = when {
            TurnoLogDefaults.isDevEmail(email) -> CargoPermissao.DEV
            existing != null -> existing.cargo
            else -> CargoPermissao.USUARIO
        }
        val resolvedStatus = when {
            TurnoLogDefaults.isDevEmail(email) -> StatusAcessoConta.AUTORIZADO
            existing != null -> existing.statusAcesso
            else -> StatusAcessoConta.AUTORIZADO
        }
        byUid[uid] = ContaConectadaResumo(
            userId = uid,
            nome = nome,
            email = email,
            registrosCount = (existing?.registrosCount ?: 0) + 1,
            cargo = resolvedCargo,
            statusAcesso = resolvedStatus,
            isCurrentUser = uid == currentUserId,
        )
    }

    return byUid.values.sortedWith(
        compareByDescending<ContaConectadaResumo> { it.isCurrentUser }
            .thenByDescending { it.registrosCount }
            .thenBy { it.tituloDisplay.lowercase() }
    )
}
