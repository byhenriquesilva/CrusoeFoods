package com.example.ui.wms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EstadoPosicaoWms
import com.example.data.model.FiltroStatusVaga
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.VagaPortaPalete
import com.example.data.model.calcularEstadoPosicao
import com.example.data.model.formatEnderecoPosicao
import com.example.data.model.posicaoCorrespondeAoFiltro

private const val INITIAL_NUMERIC_LIST_LIMIT = 30

private data class NumericPosicaoRow(
    val colunaY: Int,
    val nivelZ: Int,
    val codigo: String,
    val estado: EstadoPosicaoWms,
)

/**
 * Compact numeric-only stacked list of physical rack positions (e.g. `2-23-3`, `2-24-3`...)
 * displayed directly below the rack map across all density modes for rapid scanning and one-tap navigation on mobile.
 */
@Composable
fun MinimapaNumericAddressList(
    estrutura: PortaPaleteEstrutura,
    vagasByPosicao: Map<Pair<Int, Int>, List<VagaPortaPalete>>,
    filtroStatus: FiltroStatusVaga,
    highlightedPosicao: Pair<Int, Int>?,
    onPosicaoClick: (colunaY: Int, nivelZ: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val colunas = estrutura.quantidadeColunas.coerceAtLeast(1)
    val niveis = estrutura.quantidadeNiveis.coerceAtLeast(1)

    var selectedNivelFilter by remember(estrutura.id) { mutableStateOf<Int?>(null) }
    var mostrarTodas by remember(estrutura.id, filtroStatus, selectedNivelFilter) { mutableStateOf(false) }

    val todasLinhas = remember(estrutura.id, estrutura.numero, colunas, niveis, vagasByPosicao, filtroStatus) {
        buildList {
            for (z in 1..niveis) {
                for (y in 1..colunas) {
                    val posVagas = vagasByPosicao[y to z].orEmpty()
                    val estado = calcularEstadoPosicao(posVagas)
                    if (filtroStatus == FiltroStatusVaga.TODOS || posicaoCorrespondeAoFiltro(estado, posVagas, filtroStatus)) {
                        add(
                            NumericPosicaoRow(
                                colunaY = y,
                                nivelZ = z,
                                codigo = formatEnderecoPosicao(estrutura.numero, y, z),
                                estado = estado,
                            ),
                        )
                    }
                }
            }
        }
    }

    val linhasFiltradas = remember(todasLinhas, selectedNivelFilter) {
        val nivel = selectedNivelFilter
        if (nivel == null) todasLinhas else todasLinhas.filter { it.nivelZ == nivel }
    }

    val visiveis = remember(linhasFiltradas, mostrarTodas) {
        if (mostrarTodas) linhasFiltradas else linhasFiltradas.take(INITIAL_NUMERIC_LIST_LIMIT)
    }
    val restantes = (linhasFiltradas.size - visiveis.size).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("wms_minimap_numeric_list"),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Endereços (X-Y-Z)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "${linhasFiltradas.size}",
                    style = wmsMonoStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        if (niveis > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LevelChip(
                    label = "Todos",
                    selected = selectedNivelFilter == null,
                    testTag = "wms_num_level_all",
                    onClick = { selectedNivelFilter = null },
                )
                for (z in 1..niveis) {
                    LevelChip(
                        label = "N$z",
                        selected = selectedNivelFilter == z,
                        testTag = "wms_num_level_$z",
                        onClick = {
                            selectedNivelFilter = if (selectedNivelFilter == z) null else z
                        },
                    )
                }
            }
        }

        if (linhasFiltradas.isEmpty()) {
            Text(
                text = "Nenhuma posição encontrada para o filtro atual.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                visiveis.forEach { row ->
                    val isSelected = highlightedPosicao == (row.colunaY to row.nivelZ)
                    val dotColor = if (isSelected) WmsPalette.Selecionada else WmsPalette.forEstadoPosicao(row.estado)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            WmsPalette.Selecionada.copy(alpha = if (isDark) 0.24f else 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.30f else 0.35f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.75.dp,
                            color = if (isSelected) {
                                WmsPalette.Selecionada
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = "Endereço ${row.codigo}, ${row.estado.label}"
                            }
                            .clickable { onPosicaoClick(row.colunaY, row.nivelZ) }
                            .testTag("wms_num_pos_${row.codigo}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Text(
                                text = row.codigo,
                                style = wmsMonoStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) {
                                        WmsPalette.Selecionada
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (linhasFiltradas.size > INITIAL_NUMERIC_LIST_LIMIT) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { mostrarTodas = !mostrarTodas }
                            .testTag("wms_num_list_toggle_all"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = if (mostrarTodas) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (mostrarTodas) {
                                    "Mostrar menos"
                                } else {
                                    "Mostrar mais (+$restantes)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                style = wmsMonoStyle(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
                maxLines = 1,
            )
        }
    }
}
