package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.data.model.CategoriaItem
import com.example.data.model.FiltroExistencia
import com.example.data.model.FiltroRegistros
import com.example.data.model.PeriodoVisualizacao
import com.example.data.model.RegistroDiarioResumo
import com.example.data.model.SetorCadastrado
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.formatarNomesCategoriasPermitidas
import com.example.data.model.resolverCategoriasPermitidasDoSetor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors

@Composable
fun PeriodoSelectorBar(
    periodoSelecionado: PeriodoVisualizacao,
    onSelecionarPeriodo: (PeriodoVisualizacao) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth(),
    ) {
        PeriodoVisualizacao.entries.forEachIndexed { index, modo ->
            SegmentedButton(
                selected = periodoSelecionado == modo,
                onClick = { onSelecionarPeriodo(modo) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = PeriodoVisualizacao.entries.size,
                ),
                icon = {},
                modifier = Modifier.testTag("periodo_tab_${modo.code.lowercase()}"),
            ) {
                if (modo == PeriodoVisualizacao.DIA) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = "Visualizar por dia",
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = modo.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun RegistroResumoCard(
    resumo: RegistroDiarioResumo,
    onAbrirClick: () -> Unit,
    onEditarClick: () -> Unit,
    onEditarDataClick: (() -> Unit)? = null,
    onExportarClick: () -> Unit = {},
    onExcluirClick: () -> Unit,
    showFullDate: Boolean = true,
    showCreator: Boolean = false,
) {
    val registro = resumo.registro
    val semantic = LocalSemanticColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val diaNumero = registro.dataReferencia.split("-").getOrNull(2).orEmpty()
    val tituloLinha = if (showFullDate) {
        "${formatIsoDateToBr(registro.dataReferencia)} • ${registro.turno}"
    } else {
        "Dia $diaNumero • ${registro.turno}"
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAbrirClick)
            .testTag("registro_card_${registro.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = tituloLinha,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )

                Text(
                    text = registro.setor,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (resumo.hasSaidas) {
                        StatusDotBadge(
                            label = "Saídas",
                            dotColor = semantic.saidaAccent,
                            containerColor = semantic.saidaContainer.copy(alpha = 0.7f),
                            textColor = semantic.onSaidaContainer,
                        )
                    }
                    if (resumo.hasRetornos) {
                        StatusDotBadge(
                            label = "Retornos",
                            dotColor = semantic.retornoAccent,
                            containerColor = semantic.retornoContainer.copy(alpha = 0.7f),
                            textColor = semantic.onRetornoContainer,
                        )
                    }
                    if (!resumo.hasSaidas && !resumo.hasRetornos) {
                        Text(
                            text = "Sem lançamentos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (showCreator && (registro.criadoPorEmail.isNotBlank() || registro.criadoPorNome.isNotBlank() || registro.userId.isNotBlank())) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.testTag("registro_autor_${registro.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = registro.autorDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("registro_menu_${registro.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Opções do registro",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Abrir") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onAbrirClick()
                        },
                        modifier = Modifier.testTag("registro_abrir_${registro.id}"),
                    )
                    DropdownMenuItem(
                        text = { Text("Editar") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEditarClick()
                        },
                        modifier = Modifier.testTag("registro_editar_${registro.id}"),
                    )
                    if (onEditarDataClick != null) {
                        DropdownMenuItem(
                            text = { Text("Alterar data") },
                            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditarDataClick()
                            },
                            modifier = Modifier.testTag("registro_alterar_data_${registro.id}"),
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Exportar") },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onExportarClick()
                        },
                        modifier = Modifier.testTag("registro_exportar_${registro.id}"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Excluir registro",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onExcluirClick()
                        },
                        modifier = Modifier.testTag("registro_excluir_${registro.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusDotBadge(
    label: String,
    dotColor: Color,
    containerColor: Color,
    textColor: Color,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
            )
        }
    }
}

@Composable
fun ExcluirRegistroConfirmDialog(
    resumo: RegistroDiarioResumo,
    isSubmitting: Boolean,
    showCreator: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val registro = resumo.registro
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = "Tem certeza de que deseja excluir este registro diário?",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Esta ação remove o registro e todos os lançamentos vinculados (saídas e retornos). Produtos e setores permanecem intactos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DetailInfoRow("Data", formatIsoDateToBr(registro.dataReferencia))
                        DetailInfoRow("Turno", registro.turno)
                        DetailInfoRow("Setor", registro.setor)
                        if (showCreator) {
                            DetailInfoRow("Conta", registro.autorDisplay)
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        DetailInfoRow("Lançamentos de saída", resumo.saidasCount.toString())
                        DetailInfoRow("Lançamentos de retorno", resumo.retornosCount.toString())
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("confirmar_exclusao_registro"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("EXCLUIR REGISTRO")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.testTag("cancelar_exclusao_registro"),
            ) {
                Text("CANCELAR")
            }
        },
    )
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditarRegistroBottomSheet(
    resumo: RegistroDiarioResumo,
    setoresDisponiveis: List<String>,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onSubmit: (dataIso: String, turno: String, setor: String, salvarSeNovo: Boolean) -> Unit,
    setoresCadastrados: List<SetorCadastrado> = emptyList(),
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    canManageSetores: Boolean = false,
    abrirDataAoAbrir: Boolean = false,
) {
    val registro = resumo.registro
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var dataReferencia by remember(registro.id) { mutableStateOf(registro.dataReferencia) }
    var turnoSelecionado by remember(registro.id) { mutableStateOf(registro.turno) }
    val preDefined = remember(setoresDisponiveis, registro.setor) {
        setoresDisponiveis.any { it.equals(registro.setor, ignoreCase = true) }
    }
    var setorSelecionado by remember(registro.id) {
        mutableStateOf(
            setoresDisponiveis.firstOrNull { it.equals(registro.setor, ignoreCase = true) }
                ?: if (!canManageSetores && registro.setor.isNotBlank()) registro.setor else setoresDisponiveis.firstOrNull().orEmpty()
        )
    }
    var usarOutroSetor by remember(registro.id, canManageSetores) { mutableStateOf(canManageSetores && !preDefined) }
    var outroSetorTexto by remember(registro.id) { mutableStateOf(if (!preDefined) registro.setor else "") }
    var showDatePicker by remember(registro.id, abrirDataAoAbrir) { mutableStateOf(abrirDataAoAbrir) }
    var localError by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = isoDateToUtcMillis(dataReferencia)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            dataReferencia = utcMillisToIsoDate(it)
                        }
                        showDatePicker = false
                    }
                ) { Text("Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Editar Registro Diário",
                style = MaterialTheme.typography.titleLarge,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Data de criação / referência",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { showDatePicker = true }
                        .testTag("editar_registro_data_button"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = "Selecionar data do registro",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = formatIsoDateToBr(dataReferencia),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                ),
                            )
                        }
                        Text(
                            text = "ALTERAR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = "Altera a data exibida nas listas, filtros e relatórios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (registro.criadoEm != null) {
                    Text(
                        text = "Registrado originalmente em: ${formatTimestampFull(registro.criadoEm)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TurnoLogDefaults.turnos.forEach { turno ->
                    FilterChip(
                        selected = turnoSelecionado == turno,
                        onClick = { turnoSelecionado = turno },
                        label = { Text(turno) },
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                setoresDisponiveis.forEach { setor ->
                    FilterChip(
                        selected = !usarOutroSetor && setorSelecionado.equals(setor, ignoreCase = true),
                        onClick = {
                            usarOutroSetor = false
                            setorSelecionado = setor
                            localError = null
                        },
                        label = { Text(setor) },
                    )
                }
                if (!preDefined && !canManageSetores && registro.setor.isNotBlank()) {
                    FilterChip(
                        selected = setorSelecionado.equals(registro.setor, ignoreCase = true),
                        onClick = {
                            setorSelecionado = registro.setor
                            localError = null
                        },
                        label = { Text(registro.setor) },
                    )
                }
                if (canManageSetores) {
                    FilterChip(
                        selected = usarOutroSetor,
                        onClick = {
                            usarOutroSetor = true
                            localError = null
                        },
                        label = { Text("Outro") },
                    )
                }
            }

            if (!usarOutroSetor && setorSelecionado.isNotBlank()) {
                val permitidasResumo = remember(setorSelecionado, setoresCadastrados, categoriasDisponiveis) {
                    formatarNomesCategoriasPermitidas(
                        resolverCategoriasPermitidasDoSetor(setorSelecionado, setoresCadastrados),
                        categoriasDisponiveis,
                    )
                }
                Text(
                    text = "Aceita no registro: $permitidasResumo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (usarOutroSetor && canManageSetores) {
                OutlinedTextField(
                    value = outroSetorTexto,
                    onValueChange = {
                        outroSetorTexto = it.take(TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH)
                        localError = null
                    },
                    label = { Text("Nome do setor") },
                    supportingText = {
                        Text("${outroSetorTexto.length}/${TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH}")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val err = localError ?: serverError
            if (err != null) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    val usingCustom = usarOutroSetor && canManageSetores
                    val finalSetor = if (usingCustom) outroSetorTexto.trim() else setorSelecionado
                    val maxLen = if (usingCustom) {
                        TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH
                    } else {
                        TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH
                    }
                    when {
                        finalSetor.length < TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH ->
                            localError = "Informe um setor válido."
                        finalSetor.length > maxLen ->
                            localError = "O nome do setor deve ter no máximo $maxLen caracteres."
                        else -> onSubmit(dataReferencia, turnoSelecionado, finalSetor, usingCustom)
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("salvar_edicao_registro_button"),
            ) {
                Text("SALVAR ALTERAÇÕES")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FiltrosRegistrosBottomSheet(
    filtroAtual: FiltroRegistros,
    setoresDisponiveis: List<String>,
    onDismiss: () -> Unit,
    onAtualizarFiltro: (FiltroRegistros) -> Unit,
    onLimparFiltros: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = isoDateToUtcMillis(filtroAtual.dataEspecificaIso ?: todayIsoDate())
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onAtualizarFiltro(filtroAtual.copy(dataEspecificaIso = utcMillisToIsoDate(millis)))
                        }
                        showDatePicker = false
                    }
                ) { Text("Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filtros Complementares",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (filtroAtual.activeCount > 0) {
                    TextButton(
                        onClick = onLimparFiltros,
                        modifier = Modifier.testTag("limpar_filtros_button"),
                    ) {
                        Text("Limpar (${filtroAtual.activeCount})")
                    }
                }
            }

            // Turno
            Text("Turno", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filtroAtual.turno == null,
                    onClick = { onAtualizarFiltro(filtroAtual.copy(turno = null)) },
                    label = { Text("Todos") },
                )
                TurnoLogDefaults.turnos.forEach { turno ->
                    FilterChip(
                        selected = filtroAtual.turno == turno,
                        onClick = {
                            val next = if (filtroAtual.turno == turno) null else turno
                            onAtualizarFiltro(filtroAtual.copy(turno = next))
                        },
                        label = { Text(turno) },
                        modifier = Modifier.testTag("filtro_turno_${turno.lowercase()}"),
                    )
                }
            }

            // Setor
            Text("Setor", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = filtroAtual.setor == null,
                    onClick = { onAtualizarFiltro(filtroAtual.copy(setor = null)) },
                    label = { Text("Todos") },
                )
                setoresDisponiveis.forEach { setor ->
                    FilterChip(
                        selected = filtroAtual.setor.equals(setor, ignoreCase = true),
                        onClick = {
                            val next = if (filtroAtual.setor.equals(setor, ignoreCase = true)) null else setor
                            onAtualizarFiltro(filtroAtual.copy(setor = next))
                        },
                        label = { Text(setor) },
                        modifier = Modifier.testTag("filtro_setor_${setor.lowercase()}"),
                    )
                }
            }

            // Data específica
            Text("Data específica", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.testTag("filtro_data_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = filtroAtual.dataEspecificaIso?.let { formatIsoDateToBr(it) } ?: "Selecionar data",
                    )
                }
                if (filtroAtual.dataEspecificaIso != null) {
                    IconButton(
                        onClick = { onAtualizarFiltro(filtroAtual.copy(dataEspecificaIso = null)) },
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Remover filtro de data")
                    }
                }
            }

            // Existência de saídas
            Text("Existência de saídas", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FiltroExistencia.entries.forEach { opt ->
                    FilterChip(
                        selected = filtroAtual.saidas == opt,
                        onClick = { onAtualizarFiltro(filtroAtual.copy(saidas = opt)) },
                        label = { Text(opt.label) },
                        modifier = Modifier.testTag("filtro_saidas_${opt.name.lowercase()}"),
                    )
                }
            }

            // Existência de retornos
            Text("Existência de retornos", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FiltroExistencia.entries.forEach { opt ->
                    FilterChip(
                        selected = filtroAtual.retornos == opt,
                        onClick = { onAtualizarFiltro(filtroAtual.copy(retornos = opt)) },
                        label = { Text(opt.label) },
                        modifier = Modifier.testTag("filtro_retornos_${opt.name.lowercase()}"),
                    )
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("APLICAR FILTROS")
            }
        }
    }
}
