package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class RegistroDiario(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dataReferencia: String = "",
    val turno: String = "",
    val setor: String = "",
    val criadoPorNome: String = "",
    val criadoPorEmail: String = "",
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
) {
    val autorDisplay: String
        get() {
            val nome = criadoPorNome.trim()
            val email = criadoPorEmail.trim()
            return when {
                nome.isNotBlank() && email.isNotBlank() -> "$nome ($email)"
                nome.isNotBlank() -> nome
                email.isNotBlank() -> email
                userId.isNotBlank() -> "Conta ${userId.take(6)}"
                else -> "Usuário não identificado"
            }
        }
}

data class RegistroDiarioResumo(
    val registro: RegistroDiario,
    val saidasCount: Int = 0,
    val retornosCount: Int = 0,
    val activeMovimentacaoIds: Set<String> = emptySet(),
) {
    val hasSaidas: Boolean get() = saidasCount > 0
    val hasRetornos: Boolean get() = retornosCount > 0
}

data class DeletedRegistroSnapshot(
    val registro: RegistroDiario,
    val movimentacoes: List<Movimentacao>,
)
