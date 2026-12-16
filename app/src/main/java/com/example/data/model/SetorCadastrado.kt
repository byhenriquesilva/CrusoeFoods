package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CargoPermissao(
    val code: String,
    val label: String,
) {
    DEV("DEV", "DEV"),
    ADMIN("ADMIN", "ADMIN"),
    USUARIO("USUARIO", "USUÁRIO");

    val canManageOtherAccounts: Boolean
        get() = this == DEV || this == ADMIN

    val canEditRoleTags: Boolean
        get() = this == DEV

    companion object {
        fun fromCode(code: String?): CargoPermissao = when (code?.trim()?.uppercase()) {
            "DEV" -> DEV
            "ADMIN" -> ADMIN
            else -> USUARIO
        }
    }
}

@IgnoreExtraProperties
data class SetorCadastrado(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nome: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
)

object TurnoLogDefaults {
    const val DEV_EMAIL = "henrysilva1707@gmail.com"
    const val ADMIN_EMAIL = DEV_EMAIL
    const val DEFAULT_GITHUB_REPO = "byhenriquesilva/CrusoeFoods"
    const val DEFAULT_NUMERO_PRENSA = "01"
    val turnos = listOf("1º Turno", "2º Turno")
    val setoresPadrao = listOf("Despaletização", "Encaixotamento", "Cozinha")

    fun isDevEmail(email: String?): Boolean =
        email?.trim()?.equals(DEV_EMAIL, ignoreCase = true) == true

    fun isAdminEmail(email: String?): Boolean = isDevEmail(email)
}

object TurnoLogLimits {
    const val MAX_SKU_LENGTH = 64
    const val MAX_DESCRICAO_LENGTH = 160
    const val MAX_LOTE_LENGTH = 64
    const val MAX_PRODUTO_ID_LENGTH = 128
    const val MAX_MATERIA_PRIMA_LENGTH = 64
    const val MAX_NUMERO_PRENSA_LENGTH = 32
    const val MAX_NUMERO_ORDEM_LENGTH = 32
    const val MAX_DATA_FABRICACAO_LENGTH = 32
    const val MAX_HORA_CRIACAO_LENGTH = 32
    const val MAX_PALETE_MP_LENGTH = 64
    const val MAX_SSCC_LENGTH = 64
    const val MAX_CODIGO_BARRAS_LENGTH = 96
    const val MIN_QUANTIDADE = 1L
    const val MAX_QUANTIDADE = 10_000_000L
    const val MIN_PALETES = 0L
    const val MAX_PALETES = 100_000L
    const val MIN_REGISTRO_SETOR_LENGTH = 1
    const val MAX_REGISTRO_SETOR_LENGTH = 80
    const val MIN_SETOR_CADASTRADO_LENGTH = 2
    const val MAX_SETOR_CADASTRADO_LENGTH = 60
}
