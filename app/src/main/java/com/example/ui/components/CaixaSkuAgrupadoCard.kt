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
import androidx.compose.material.icons.outlined.SwapHoriz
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CaixaEstoque
import com.example.data.model.CaixaSkuResumo
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CaixaSkuAgrupadoCard(
    skuGrupo: CaixaSkuResumo,
    onViewEntrada: (CaixaEstoque) -> Unit = {},
    onDuplicateEntrada: (CaixaEstoque) -> Unit = {},
    onEditEntrada: (CaixaEstoque) -> Unit,
    onDeleteEntrada: (CaixaEstoque) -> Unit,
    onTransferirEntrada: (CaixaEstoque) -> Unit = {},
) {
    var skuExpanded by rememberSaveable(skuGrupo.skuKey) { mutableStateOf(false) }
    val descricaoPrincipal = skuGrupo.descricoes.joinToString(" • ").ifBlank { "Sem descrição" }
    val primaryColor = MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (skuExpanded) {
                primaryColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caixa_sku_card_${skuGrupo.skuKey}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                    val palLabel = if (skuGrupo.totalPaletes == 1L) {
                        "1 palete"
                    } else {
                        "${formatCount(skuGrupo.totalPaletes)} paletes"
                    }
                    Text(
                        text = "$palLabel • ${formatCount(skuGrupo.totalQuantidade)} un",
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
                        skuGrupo.entradas.forEach { entrada ->
                            CaixaEntradaIndividualRow(
                                entrada = entrada,
                                onViewClick = { onViewEntrada(entrada) },
                                onTransferirClick = { onTransferirEntrada(entrada) },
                                onDuplicateClick = { onDuplicateEntrada(entrada) },
                                onEditClick = { onEditEntrada(entrada) },
                                onDeleteClick = { onDeleteEntrada(entrada) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaixaEntradaIndividualRow(
    entrada: CaixaEstoque,
    onViewClick: () -> Unit,
    onTransferirClick: () -> Unit,
    onDuplicateClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Surface(
        onClick = onViewClick,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caixa_entrada_${entrada.id}"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        ) {
            val stackActions = maxWidth < 285.dp
            val summaryContent: @Composable (Modifier) -> Unit = { colModifier ->
                Column(
                    modifier = colModifier,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val paletes = entrada.numeroPaletes.coerceAtLeast(1L)
                    val paletesText = if (paletes == 1L) {
                        "1 palete"
                    } else {
                        "${formatCount(paletes)} paletes"
                    }
                    Text(
                        text = "${formatCount(entrada.quantidade)} un • $paletesText",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val loteTexto = entrada.lote.trim().let {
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
                    if (entrada.observacao.isNotBlank()) {
                        Text(
                            text = entrada.observacao.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val autor = entrada.autorDisplay.trim()
                    if (autor.isNotBlank() && autor != "Usuário") {
                        Text(
                            text = "Por $autor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = formatTimestampFull(entrada.lancadoEm),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val actionsContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onTransferirClick,
                        modifier = Modifier.testTag("transferir_caixa_${entrada.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "Transferir palete para outra rua",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDuplicateClick,
                        modifier = Modifier.testTag("duplicar_caixa_${entrada.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Duplicar palete de caixas",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.testTag("editar_caixa_${entrada.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Editar entrada de caixas",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.testTag("excluir_caixa_${entrada.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Excluir entrada de caixas",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
