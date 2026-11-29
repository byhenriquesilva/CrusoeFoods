package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class SetorCadastrado(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nome: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
)

object TurnoLogDefaults {
    const val ADMIN_EMAIL = "henrysilva1707@gmail.com"
    val turnos = listOf("1º Turno", "2º Turno")
    val setoresPadrao = listOf("Despaletização", "Encaixotamento", "Cozinha")

    fun isAdminEmail(email: String?): Boolean =
        email?.trim()?.equals(ADMIN_EMAIL, ignoreCase = true) == true
}
