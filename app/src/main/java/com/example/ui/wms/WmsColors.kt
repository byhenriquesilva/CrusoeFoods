package com.example.ui.wms

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.data.model.EstadoPosicaoWms
import com.example.data.model.StatusVagaWms
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Exact WMS palette required by the specification:
 * - Free: Green (#16A34A)
 * - Partial: Yellow (#EAB308)
 * - Occupied: Red (#DC2626)
 * - Blocked: Gray (#64748B)
 * - Selected: Blue (#2563EB)
 */
object WmsPalette {
    val Livre = Color(0xFF16A34A)
    val Parcial = Color(0xFFEAB308)
    val Ocupada = Color(0xFFDC2626)
    val Bloqueada = Color(0xFF64748B)
    val Selecionada = Color(0xFF2563EB)

    @Composable
    fun softContainer(color: Color): Color {
        val isDark = isSystemInDarkTheme()
        return color.copy(alpha = if (isDark) 0.22f else 0.12f)
    }

    @Composable
    fun cellBorder(color: Color, highlighted: Boolean = false): Color {
        if (highlighted) return Selecionada
        val isDark = isSystemInDarkTheme()
        return color.copy(alpha = if (isDark) 0.72f else 0.55f)
    }

    fun forStatus(status: StatusVagaWms): Color = when (status) {
        StatusVagaWms.LIVRE -> Livre
        StatusVagaWms.OCUPADA -> Ocupada
        StatusVagaWms.BLOQUEADA -> Bloqueada
    }

    fun forEstadoPosicao(estado: EstadoPosicaoWms): Color = when (estado) {
        EstadoPosicaoWms.LIVRE -> Livre
        EstadoPosicaoWms.PARCIAL -> Parcial
        EstadoPosicaoWms.OCUPADA -> Ocupada
        EstadoPosicaoWms.BLOQUEADA -> Bloqueada
    }

    fun onSolidColor(color: Color): Color = when (color) {
        Parcial -> Color(0xFF1E293B)
        else -> Color.White
    }
}

@Composable
fun wmsMonoStyle(
    fontSize: TextUnit = 12.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: Color = MaterialTheme.colorScheme.onSurface,
): TextStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontFeatureSettings = "tnum",
    fontSize = fontSize,
    fontWeight = fontWeight,
    color = color,
)
