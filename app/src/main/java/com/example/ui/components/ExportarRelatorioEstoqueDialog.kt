package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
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
import androidx.compose.ui.unit.dp
import com.example.data.export.ConsolidatedExportScope
import com.example.data.export.ExportedReportFile
import com.example.data.export.filtrarMovimentacoesCaixas
import com.example.data.export.formatConsolidatedScopeSubtitle
import com.example.data.model.ContaConectadaResumo
import com.example.data.model.MovimentacaoCaixa
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.TipoMovimentacaoCaixa
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.ExportUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportarRelatorioEstoqueDialog(
    ruasResumo: List<RuaEstoqueResumo>,
    movimentacoes: List<MovimentacaoCaixa>,
    contasConectadas: List<ContaConectadaResumo>,
    isAdminOrDev: Boolean,
    currentUserId: String,
    initialAnchorDateIso: String,
    exportState: ExportUiState,
    onExportExcel: (
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        targetContaUserId: String?,
        contaEscopoLabel: String?,
    ) -> Unit,
    onShareClick: (ExportedReportFile) -> Unit,
    onOpenFileClick: (ExportedReportFile) -> Unit,
    onRetryReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var scope by remember { mutableStateOf(ConsolidatedExportScope.DIA) }
    var anchorDateIso by remember { mutableStateOf(initialAnchorDateIso.ifBlank { todayIsoDate() }) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedContaUserId by remember { mutableStateOf<String?>(null) }

    val contasFiltro = remember(contasConectadas, movimentacoes, isAdminOrDev, currentUserId) {
        if (isAdminOrDev) {
            val fromContas = contasConectadas.map { it.userId to it.nome.ifBlank { it.email }.ifBlank { "Usuário" } }
            val fromMovs = movimentacoes.mapNotNull { m ->
                m.userId.takeIf { it.isNotBlank() }?.let { uid -> uid to m.autorDisplay }
            }
            (fromContas + fromMovs).distinctBy { it.first }.sortedBy { it.second.lowercase() }
        } else {
            emptyList()
        }
    }

    val contaEscopoLabel = remember(selectedContaUserId, contasFiltro) {
        if (selectedContaUserId == null) {
            "Todas as contas"
        } else {
            contasFiltro.firstOrNull { it.first == selectedContaUserId }?.second ?: "Conta selecionada"
        }
    }

    val movsPreview = remember(movimentacoes, scope, anchorDateIso, selectedContaUserId) {
        filtrarMovimentacoesCaixas(
            movimentacoes = movimentacoes,
            scope = scope,
            anchorIso = anchorDateIso,
            targetContaUserId = selectedContaUserId,
        )
    }

    val totalAtualQtd = remember(ruasResumo) { ruasResumo.sumOf { it.totalQuantidade } }
    val totalAtualPaletes = remember(ruasResumo) { ruasResumo.sumOf { it.totalPaletes } }
    val entradasCount = remember(movsPreview) { movsPreview.count { it.tipoEnum == TipoMovimentacaoCaixa.ENTRADA } }
    val saidasCount = remember(movsPreview) {
        movsPreview.count {
            it.tipoEnum == TipoMovimentacaoCaixa.SAIDA_PRODUCAO || it.tipoEnum == TipoMovimentacaoCaixa.SAIDA_CD
        }
    }
    val retornosCount = remember(movsPreview) { movsPreview.count { it.tipoEnum == TipoMovimentacaoCaixa.RETORNO } }
    val transfCount = remember(movsPreview) { movsPreview.count { it.tipoEnum == TipoMovimentacaoCaixa.TRANSFERENCIA } }

    val isExporting = exportState is ExportUiState.Exporting

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        title = {
            Text(
                text = when (exportState) {
                    is ExportUiState.Success -> "Relatório salvo no celular!"
                    else -> "Relatório de Estoque (Excel)"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("exportar_estoque_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = formatConsolidatedScopeSubtitle(scope, anchorDateIso),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Estoque atual: $totalAtualQtd cx • $totalAtualPaletes pal. • ${ruasResumo.size} rua(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Período: $entradasCount entr. • $saidasCount saída(s) • $retornosCount ret. • $transfCount transf.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                when (exportState) {
                    ExportUiState.Idle -> {
                        Text(
                            text = "Período das movimentações:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ConsolidatedExportScope.entries.forEach { option ->
                                val label = when (option) {
                                    ConsolidatedExportScope.DIA -> "Dia"
                                    ConsolidatedExportScope.SEMANA -> "Semana"
                                    ConsolidatedExportScope.MES -> "Mês"
                                }
                                FilterChip(
                                    selected = scope == option,
                                    onClick = { scope = option },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("estoque_export_scope_${option.code}"),
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showDatePicker = true }
                                .testTag("estoque_export_date_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = "Selecionar data",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column {
                                    Text(
                                        text = "Data de referência",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = formatIsoDateToBr(anchorDateIso),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                        ),
                                    )
                                }
                            }
                        }

                        if (contasFiltro.isNotEmpty()) {
                            Text(
                                text = "Filtrar movimentações por conta:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = selectedContaUserId == null,
                                    onClick = { selectedContaUserId = null },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Group,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("Todas as contas") },
                                    modifier = Modifier.testTag("estoque_export_conta_todas"),
                                )
                                contasFiltro.forEach { (uid, label) ->
                                    FilterChip(
                                        selected = selectedContaUserId == uid,
                                        onClick = { selectedContaUserId = uid },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Person,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("estoque_export_conta_${uid.take(8)}"),
                                    )
                                }
                            }
                        }

                        Surface(
                            color = Color(0xFF047857).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF047857).copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onExportExcel(
                                        scope,
                                        anchorDateIso,
                                        selectedContaUserId,
                                        contaEscopoLabel,
                                    )
                                }
                                .testTag("gerar_relatorio_estoque_excel_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color(0xFF047857).copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.TableChart,
                                        contentDescription = null,
                                        tint = Color(0xFF047857),
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Gerar planilha Excel (.xlsx)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "4 abas: Estoque Atual, Movimentações, Resumo por Conta e Resumo por SKU.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                text = "Gerando planilha Excel do estoque...",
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
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                .testTag("compartilhar_estoque_relatorio_button"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Compartilhar")
                        }
                        OutlinedButton(
                            onClick = { onOpenFileClick(exported) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("abrir_estoque_relatorio_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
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
                        OutlinedButton(onClick = onRetryReset, modifier = Modifier.fillMaxWidth()) {
                            Text("Tentar novamente")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (exportState is ExportUiState.Success) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("fechar_exportar_estoque_button"),
                ) {
                    Text("Fechar")
                }
            }
        },
        dismissButton = {
            if (exportState !is ExportUiState.Success && !isExporting) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancelar_exportar_estoque_button"),
                ) {
                    Text("Cancelar")
                }
            }
        },
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = isoDateToUtcMillis(anchorDateIso),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            anchorDateIso = utcMillisToIsoDate(millis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Selecionar")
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
}
