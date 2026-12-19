package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Movimentacao
import com.example.data.model.TipoMovimentacao
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovimentacaoDetalheDialog(
    movimentacao: Movimentacao,
    isNewlySavedConfirmation: Boolean = false,
    ruaNomeDisplay: String? = null,
    onDismiss: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val tipoEnum = TipoMovimentacao.fromCode(movimentacao.tipo)
    val accentColor = if (tipoEnum == TipoMovimentacao.SAIDA) {
        semantic.saidaAccent
    } else {
        semantic.retornoAccent
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler {
            onDismiss()
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isNewlySavedConfirmation) {
                                    "Palete Escaneado"
                                } else {
                                    "Detalhes do Palete"
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = if (isNewlySavedConfirmation) {
                                    "Salvo no registro"
                                } else {
                                    "Somente visualização"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isNewlySavedConfirmation) {
                                    accentColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("fechar_detalhe_movimentacao_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Fechar visualização do palete",
                            )
                        }
                    },
                    actions = {
                        Surface(
                            color = accentColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            Text(
                                text = if (tipoEnum == TipoMovimentacao.SAIDA) "SAÍDA" else "RETORNO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
                    .testTag("movimentacao_detalhe_screen"),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DetalheSectionCard(
                        title = "Dados do Produto",
                        icon = Icons.Outlined.Inventory2,
                        accentColor = accentColor,
                    ) {
                        DetalheCampoRow(
                            label = "SKU",
                            value = movimentacao.sku,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Descrição",
                            value = movimentacao.descricao,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Lote",
                            value = movimentacao.lote.trim().ifBlank { "Sem lote" },
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Quantidade",
                            value = "${formatCount(movimentacao.quantidade)} un",
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Nº Ordem",
                            value = movimentacao.numeroOrdem,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Paletes",
                            value = formatCount(movimentacao.numeroPaletes),
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Data/Hora do Lançamento",
                            value = formatTimestampFull(movimentacao.lancadoEm),
                        )
                        if (tipoEnum == TipoMovimentacao.SAIDA) {
                            DetalheDivider()
                            DetalheCampoRow(
                                label = "Destino",
                                value = movimentacao.resolvedDestinoSaida().label,
                            )
                        }
                        if (movimentacao.estoqueBaixadoQtd > 0L || movimentacao.estoqueRetornadoQtd > 0L ||
                            (tipoEnum == TipoMovimentacao.RETORNO && movimentacao.estoqueRuaId.isNotBlank())
                        ) {
                            DetalheDivider()
                            val ruaLabel = ruaNomeDisplay?.takeIf { it.isNotBlank() }
                                ?: movimentacao.estoqueRuaId.takeIf { it.isNotBlank() }
                            val estoqueResumo = buildString {
                                if (movimentacao.estoqueRetornadoQtd > 0L) {
                                    append("+${formatCount(movimentacao.estoqueRetornadoQtd)} un devolvidas ao estoque")
                                    if (ruaLabel != null) append(" ($ruaLabel)")
                                } else if (tipoEnum == TipoMovimentacao.RETORNO && ruaLabel != null) {
                                    append("Retornou para o estoque ($ruaLabel)")
                                }
                                if (movimentacao.estoqueBaixadoQtd > 0L) {
                                    if (isNotEmpty()) append(" • ")
                                    append("-${formatCount(movimentacao.estoqueBaixadoQtd)} un baixadas do estoque")
                                    if (tipoEnum == TipoMovimentacao.SAIDA) {
                                        append(" → ${movimentacao.resolvedDestinoSaida().label}")
                                    }
                                }
                            }
                            DetalheCampoRow(
                                label = "Estoque de Caixas",
                                value = estoqueResumo,
                                monospace = true,
                            )
                        }
                        if (movimentacao.observacao.isNotBlank()) {
                            DetalheDivider()
                            DetalheCampoRow(
                                label = "Observação",
                                value = movimentacao.observacao,
                            )
                        }
                    }

                    DetalheSectionCard(
                        title = "Dados da Folha do Palete",
                        icon = Icons.Outlined.QrCode2,
                        accentColor = accentColor,
                    ) {
                        DetalheCampoRow(
                            label = "MP (Matéria-prima)",
                            value = movimentacao.materiaPrima,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Nº Prensa",
                            value = movimentacao.numeroPrensa,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Data Fabricação",
                            value = movimentacao.dataFabricacao,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Hora Criação",
                            value = movimentacao.horaCriacao,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "PAL. MP",
                            value = movimentacao.paleteMp,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "SSCC",
                            value = movimentacao.sscc,
                            monospace = true,
                        )
                        DetalheDivider()
                        DetalheCampoRow(
                            label = "Código de Barras",
                            value = movimentacao.codigoBarras,
                            monospace = true,
                        )
                    }

                    if (isNewlySavedConfirmation) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Palete salvo neste registro.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("confirmar_palete_ok_button"),
                        ) {
                            Text(
                                text = "OK",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Modo somente visualização. Para editar este palete, utilize o ícone de lápis na lista.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun DetalheSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun DetalheCampoRow(
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    val trimmed = value.trim()
    val hasValue = trimmed.isNotEmpty()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (hasValue) trimmed else "Não informado",
            style = if (monospace && hasValue) {
                MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                )
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = if (hasValue) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
        )
    }
}

@Composable
private fun DetalheDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
}
