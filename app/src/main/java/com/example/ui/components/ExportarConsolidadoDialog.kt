package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.export.ConsolidatedExportScope
import com.example.data.export.ExportedReportFile
import com.example.data.export.filtrarRegistrosParaConsolidado
import com.example.data.export.formatConsolidatedScopeSubtitle
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.deslocarDataPorPeriodo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.ExportUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportarConsolidadoDialog(
    initialScope: ConsolidatedExportScope,
    initialAnchorDateIso: String,
    allRegistros: List<RegistroDiarioResumo>,
    currentUserId: String,
    canManageOtherAccounts: Boolean,
    selectedContaUserId: String?,
    contasConectadas: List<ContaConectadaResumo>,
    exportState: ExportUiState,
    onExportClick: (
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        registrosAlvo: List<RegistroDiarioResumo>,
        contaEscopoLabel: String?,
    ) -> Unit,
    onShareClick: (ExportedReportFile) -> Unit,
    onOpenFileClick: (ExportedReportFile) -> Unit,
    onRetryReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedScope by remember(initialScope) { mutableStateOf(initialScope) }
    var selectedDateIso by remember(initialAnchorDateIso) { mutableStateOf(initialAnchorDateIso) }
    var incluirTodasContas by remember(canManageOtherAccounts, selectedContaUserId) {
        mutableStateOf(canManageOtherAccounts && selectedContaUserId == null)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val targetContaUid = remember(canManageOtherAccounts, incluirTodasContas, selectedContaUserId, currentUserId) {
        when {
            !canManageOtherAccounts -> currentUserId
            incluirTodasContas -> null
            else -> selectedContaUserId?.takeIf { it.isNotBlank() } ?: currentUserId
        }
    }

    val contaEscopoLabel = remember(canManageOtherAccounts, incluirTodasContas, targetContaUid, contasConectadas) {
        when {
            !canManageOtherAccounts -> "Meus registros"
            incluirTodasContas -> "Todas as contas"
            else -> {
                val conta = contasConectadas.firstOrNull { it.userId == targetContaUid }
                when {
                    conta == null -> if (targetContaUid == currentUserId) "Minha conta" else "Conta selecionada"
                    conta.isCurrentUser -> "${conta.tituloDisplay} (você)"
                    else -> conta.tituloDisplay
                }
            }
        }
    }

    val registrosAlvo = remember(allRegistros, selectedScope, selectedDateIso, targetContaUid) {
        filtrarRegistrosParaConsolidado(
            registros = allRegistros,
            scope = selectedScope,
            anchorIso = selectedDateIso,
            targetContaUserId = targetContaUid,
        )
    }

    val setoresCount = remember(registrosAlvo) {
        registrosAlvo.map { it.registro.setor.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .size
    }
    val turnosCount = remember(registrosAlvo) {
        registrosAlvo.map { it.registro.turno.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .size
    }
    val totalSaidasLanc = remember(registrosAlvo) { registrosAlvo.sumOf { it.saidasCount } }
    val totalRetornosLanc = remember(registrosAlvo) { registrosAlvo.sumOf { it.retornosCount } }

    val periodTitle = remember(selectedScope, selectedDateIso) {
        formatConsolidatedScopeSubtitle(selectedScope, selectedDateIso)
    }

    val isExporting = exportState is ExportUiState.Exporting

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = isoDateToUtcMillis(selectedDateIso)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDateIso = utcMillisToIsoDate(millis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        title = {
            Text(
                text = when (exportState) {
                    is ExportUiState.Success -> "Planilha consolidada salva!"
                    else -> "Exportação Consolidada"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("exportar_consolidado_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (exportState) {
                    ExportUiState.Idle -> {
                        Text(
                            text = "Gere uma planilha Excel (.xlsx) única reunindo todos os setores e turnos de um dia, semana ou mês.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Período da consolidação",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ConsolidatedExportScope.entries.forEach { scopeOption ->
                                    FilterChip(
                                        selected = selectedScope == scopeOption,
                                        onClick = { selectedScope = scopeOption },
                                        label = { Text(scopeOption.label) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("escopo_consolidado_${scopeOption.code}"),
                                    )
                                }
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = {
                                        selectedDateIso = deslocarDataPorPeriodo(
                                            anchorIso = selectedDateIso,
                                            modo = selectedScope.toPeriodoVisualizacao(),
                                            delta = -1,
                                        )
                                    },
                                    modifier = Modifier.testTag("consolidado_periodo_anterior_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Período anterior",
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable { showDatePicker = true }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("consolidado_alterar_data_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = "Alterar data de referência",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = periodTitle,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        selectedDateIso = deslocarDataPorPeriodo(
                                            anchorIso = selectedDateIso,
                                            modo = selectedScope.toPeriodoVisualizacao(),
                                            delta = 1,
                                        )
                                    },
                                    modifier = Modifier.testTag("consolidado_periodo_proximo_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Próximo período",
                                    )
                                }
                            }
                        }

                        if (canManageOtherAccounts) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Contas incluídas",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FilterChip(
                                        selected = incluirTodasContas,
                                        onClick = { incluirTodasContas = true },
                                        label = { Text("Todas as contas") },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("escopo_conta_todas"),
                                    )
                                    FilterChip(
                                        selected = !incluirTodasContas,
                                        onClick = { incluirTodasContas = false },
                                        label = {
                                            Text(
                                                if (selectedContaUserId == null || selectedContaUserId == currentUserId) {
                                                    "Somente minha conta"
                                                } else {
                                                    "Conta em exibição"
                                                }
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("escopo_conta_atual"),
                                    )
                                }
                            }
                        }

                        Surface(
                            color = if (registrosAlvo.isEmpty()) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (registrosAlvo.isEmpty()) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("resumo_consolidado_preview"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (registrosAlvo.isEmpty()) {
                                    Text(
                                        text = "Nenhum registro encontrado em $periodTitle ($contaEscopoLabel).",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                } else {
                                    val regLabel = if (registrosAlvo.size == 1) "1 registro" else "${registrosAlvo.size} registros"
                                    val setorLabel = if (setoresCount == 1) "1 setor" else "$setoresCount setores"
                                    val turnoLabel = if (turnosCount == 1) "1 turno" else "$turnosCount turnos"
                                    Text(
                                        text = "$regLabel • $setorLabel • $turnoLabel",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "$totalSaidasLanc lanç. de saída • $totalRetornosLanc de retorno ($contaEscopoLabel)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "Inclui abas: Geral, Setor/Turno, SKU/Lote e Totais por Produto.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    ExportUiState.Exporting -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Consolidando registros e gerando planilha Excel...",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    is ExportUiState.Success -> {
                        val exported = exportState.exportedFile
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF047857),
                                modifier = Modifier.size(24.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = exported.fileName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Salvo em: ${exported.savedLocationLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Button(
                            onClick = { onShareClick(exported) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("compartilhar_consolidado_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Compartilhar")
                        }

                        OutlinedButton(
                            onClick = { onOpenFileClick(exported) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("abrir_consolidado_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Abrir arquivo")
                        }
                    }

                    is ExportUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = exportState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = onRetryReset,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Voltar e ajustar período")
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (exportState) {
                ExportUiState.Idle -> {
                    Button(
                        onClick = {
                            onExportClick(
                                selectedScope,
                                selectedDateIso,
                                registrosAlvo,
                                contaEscopoLabel,
                            )
                        },
                        enabled = registrosAlvo.isNotEmpty(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gerar_excel_consolidado_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TableChart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gerar Excel (.xlsx)")
                    }
                }
                is ExportUiState.Success -> {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("fechar_consolidado_button"),
                    ) {
                        Text("Fechar")
                    }
                }
                else -> Unit
            }
        },
        dismissButton = {
            if (exportState !is ExportUiState.Success && !isExporting) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancelar_consolidado_button"),
                ) {
                    Text("Cancelar")
                }
            }
        },
    )
}
