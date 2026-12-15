package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LoteNoSku
import com.example.data.model.Movimentacao
import com.example.data.model.SkuAgrupado
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SkuAgrupadoCard(
    skuGrupo: SkuAgrupado,
    accentColor: Color,
    onViewMovimentacao: (Movimentacao) -> Unit = {},
    onDuplicateMovimentacao: (Movimentacao) -> Unit = {},
    onEditMovimentacao: (Movimentacao) -> Unit,
    onDeleteMovimentacao: (Movimentacao) -> Unit,
) {
    var skuExpanded by rememberSaveable(skuGrupo.skuKey) { mutableStateOf(false) }
    val descricaoPrincipal = skuGrupo.descricoes.joinToString(" • ").ifBlank { "Sem descrição" }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (skuExpanded) {
                accentColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sku_card_${skuGrupo.skuKey}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Level 1: SKU Header (Minimalist collapsed view)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { skuExpanded = !skuExpanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "SKU ${skuGrupo.skuDisplay} — $descricaoPrincipal",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val lotesReais = skuGrupo.lotes.count { !it.semLote }
                    val hasSemLote = skuGrupo.lotes.any { it.semLote }
                    val lotesLabel = when {
                        lotesReais == 0 -> "Sem lote"
                        hasSemLote -> if (lotesReais == 1) "1 lote + sem lote" else "$lotesReais lotes + sem lote"
                        lotesReais == 1 -> "1 lote"
                        else -> "$lotesReais lotes"
                    }
                    val summaryText = if (skuGrupo.totalPaletes > 0L) {
                        val palLabel = if (skuGrupo.totalPaletes == 1L) "1 palete" else "${formatCount(skuGrupo.totalPaletes)} paletes"
                        "$lotesLabel • ${formatCount(skuGrupo.totalQuantidade)} un • $palLabel"
                    } else {
                        "$lotesLabel • ${formatCount(skuGrupo.totalQuantidade)} un"
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Icon(
                    imageVector = if (skuExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (skuExpanded) "Recolher SKU" else "Expandir SKU",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            // Level 2: Lots inside this SKU
            AnimatedVisibility(
                visible = skuExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        skuGrupo.lotes.forEach { loteGrupo ->
                            LoteNoSkuItem(
                                skuKey = skuGrupo.skuKey,
                                loteGrupo = loteGrupo,
                                accentColor = accentColor,
                                onViewMovimentacao = onViewMovimentacao,
                                onDuplicateMovimentacao = onDuplicateMovimentacao,
                                onEditMovimentacao = onEditMovimentacao,
                                onDeleteMovimentacao = onDeleteMovimentacao,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoteNoSkuItem(
    skuKey: String,
    loteGrupo: LoteNoSku,
    accentColor: Color,
    onViewMovimentacao: (Movimentacao) -> Unit,
    onDuplicateMovimentacao: (Movimentacao) -> Unit,
    onEditMovimentacao: (Movimentacao) -> Unit,
    onDeleteMovimentacao: (Movimentacao) -> Unit,
) {
    var loteExpanded by rememberSaveable("${skuKey}_${loteGrupo.loteKey}") { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (loteExpanded) {
                accentColor.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lote_card_${skuKey}_${loteGrupo.loteKey.ifBlank { "sem_lote" }}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { loteExpanded = !loteExpanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = loteGrupo.loteDisplay,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        color = if (loteGrupo.semLote) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
                    )
                    val loteSummary = if (loteGrupo.totalPaletes > 0L) {
                        val paletesText = if (loteGrupo.totalPaletes == 1L) {
                            "1 palete"
                        } else {
                            "${formatCount(loteGrupo.totalPaletes)} paletes"
                        }
                        "${formatCount(loteGrupo.totalQuantidade)} unidades • $paletesText"
                    } else {
                        "${formatCount(loteGrupo.totalQuantidade)} unidades"
                    }
                    Text(
                        text = loteSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Icon(
                    imageVector = if (loteExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (loteExpanded) "Recolher lote" else "Expandir lote",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Level 3: Individual launches inside this Lot
            AnimatedVisibility(
                visible = loteExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        loteGrupo.lancamentos.forEach { lancamento ->
                            LancamentoIndividualRow(
                                movimentacao = lancamento,
                                accentColor = accentColor,
                                onViewClick = { onViewMovimentacao(lancamento) },
                                onDuplicateClick = { onDuplicateMovimentacao(lancamento) },
                                onEditClick = { onEditMovimentacao(lancamento) },
                                onDeleteClick = { onDeleteMovimentacao(lancamento) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LancamentoIndividualRow(
    movimentacao: Movimentacao,
    accentColor: Color,
    onViewClick: () -> Unit,
    onDuplicateClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Surface(
        onClick = onViewClick,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lancamento_item_${movimentacao.id}"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
        ) {
            val stackActions = maxWidth < 270.dp
            val summaryContent: @Composable (Modifier) -> Unit = { colModifier ->
                Column(
                    modifier = colModifier,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val rowSummary = if (movimentacao.numeroPaletes > 0L) {
                        val paletesText = if (movimentacao.numeroPaletes == 1L) {
                            "1 palete"
                        } else {
                            "${formatCount(movimentacao.numeroPaletes)} paletes"
                        }
                        "${formatCount(movimentacao.quantidade)} un • $paletesText"
                    } else {
                        "${formatCount(movimentacao.quantidade)} un"
                    }
                    Text(
                        text = rowSummary,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val loteTexto = movimentacao.lote.trim().let {
                        if (it.isBlank()) "Sem lote" else "Lote $it"
                    }
                    Text(
                        text = loteTexto,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (movimentacao.numeroOrdem.isNotBlank()) {
                        Text(
                            text = "Ordem ${movimentacao.numeroOrdem.trim()}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = formatTimestampFull(movimentacao.lancadoEm),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val actionsContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onDuplicateClick,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("duplicar_lancamento_${movimentacao.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Duplicar item",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("editar_lancamento_${movimentacao.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Editar lançamento",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("excluir_lancamento_${movimentacao.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Excluir lançamento",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    summaryContent(Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        actionsContent()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    summaryContent(Modifier.weight(1f))
                    actionsContent()
                }
            }
        }
    }
}

