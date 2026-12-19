package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crusoefoods.R
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.formatarNomesCategoriasPermitidas
import com.example.data.model.resolverCategoriasPermitidasDoSetor
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.formatIsoDateToBr
import com.example.ui.components.isoDateToUtcMillis
import com.example.ui.components.todayIsoDate
import com.example.ui.components.utcMillisToIsoDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.TurnoLogViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CriarRegistroScreen(
    viewModel: TurnoLogViewModel,
    onNavigateBack: () -> Unit,
    onRegistroCriado: (String) -> Unit,
) {
    val setoresDisponiveis by viewModel.todosSetoresDisponiveis.collectAsStateWithLifecycle()
    val setoresCadastrados by viewModel.setoresCustomizados.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val canManageOtherAccounts by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    var dataReferencia by remember { mutableStateOf(todayIsoDate()) }
    var turnoSelecionado by remember { mutableStateOf(TurnoLogDefaults.turnos.first()) }
    var setorSelecionado by remember { mutableStateOf(setoresDisponiveis.firstOrNull().orEmpty()) }
    var usarOutroSetor by remember { mutableStateOf(false) }
    var outroSetorTexto by remember { mutableStateOf("") }
    var salvarNovoSetor by remember { mutableStateOf(true) }
    var categoriasNovoSetor by remember { mutableStateOf<List<String>>(emptyList()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(setoresDisponiveis, canManageOtherAccounts) {
        if (setoresDisponiveis.isEmpty() && canManageOtherAccounts) {
            setorSelecionado = ""
            usarOutroSetor = true
        } else if (setorSelecionado.isBlank() || setorSelecionado !in setoresDisponiveis) {
            setorSelecionado = setoresDisponiveis.firstOrNull().orEmpty()
            if (!canManageOtherAccounts) {
                usarOutroSetor = false
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = isoDateToUtcMillis(dataReferencia)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dataReferencia = utcMillisToIsoDate(millis)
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

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Novo Registro Diário",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("voltar_criar_registro"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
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
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                OfflineSyncBanner(
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncCount,
                    isSyncing = isSyncing,
                    onRetrySyncClick = { viewModel.forcarSincronizacao() },
                )
                // 1. DATA
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "1. Data de Referência",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                            .testTag("selecionar_data_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = "Selecionar data",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column {
                                    Text(
                                        text = formatIsoDateToBr(dataReferencia),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Toque para alterar a data",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = "ALTERAR",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // 2. TURNO
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "2. Turno",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val stackTurnos = maxWidth < 310.dp
                        if (stackTurnos) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TurnoLogDefaults.turnos.forEachIndexed { index, turno ->
                                    val selected = turnoSelecionado == turno
                                    val icon = if (index == 0) Icons.Filled.WbSunny else Icons.Filled.NightsStay
                                    Surface(
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .clickable { turnoSelecionado = turno }
                                            .testTag(if (index == 0) "turno_1_card" else "turno_2_card"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = turno,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TurnoLogDefaults.turnos.forEachIndexed { index, turno ->
                                    val selected = turnoSelecionado == turno
                                    val icon = if (index == 0) Icons.Filled.WbSunny else Icons.Filled.NightsStay
                                    Surface(
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            },
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 60.dp)
                                            .clickable { turnoSelecionado = turno }
                                            .testTag(if (index == 0) "turno_1_card" else "turno_2_card"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = turno,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. SETOR
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "3. Setor",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        setoresDisponiveis.forEach { setor ->
                            val isSelected = !usarOutroSetor && setorSelecionado == setor
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    usarOutroSetor = false
                                    setorSelecionado = setor
                                    validationError = null
                                },
                                label = {
                                    Text(
                                        text = setor,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Domain,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.testTag("setor_chip_${setor.lowercase()}"),
                            )
                        }

                        if (canManageOtherAccounts) {
                            FilterChip(
                                selected = usarOutroSetor,
                                onClick = {
                                    usarOutroSetor = true
                                    validationError = null
                                },
                                label = {
                                    Text(
                                        text = "Outro setor",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.testTag("setor_chip_outro"),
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
                            modifier = Modifier.testTag("setor_categorias_info"),
                        )
                    }

                    if (usarOutroSetor && canManageOtherAccounts) {
                        val maxSetorLen = if (salvarNovoSetor) {
                            TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH
                        } else {
                            TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH
                        }
                        OutlinedTextField(
                            value = outroSetorTexto,
                            onValueChange = {
                                outroSetorTexto = it.take(maxSetorLen)
                                validationError = null
                            },
                            label = { Text("Nome do setor") },
                            placeholder = { Text("Ex.: Paletização, Expedição, Câmara Fria") },
                            supportingText = { Text("${outroSetorTexto.length}/$maxSetorLen") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setor_outro_input"),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    salvarNovoSetor = !salvarNovoSetor
                                    if (salvarNovoSetor && outroSetorTexto.length > TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
                                        outroSetorTexto = outroSetorTexto.take(TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH)
                                    }
                                },
                        ) {
                            Checkbox(
                                checked = salvarNovoSetor,
                                onCheckedChange = { checked ->
                                    salvarNovoSetor = checked
                                    if (checked && outroSetorTexto.length > TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH) {
                                        outroSetorTexto = outroSetorTexto.take(TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH)
                                    }
                                },
                            )
                            Text(
                                text = "Salvar este setor para próximos registros",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (salvarNovoSetor && categoriasDisponiveis.isNotEmpty()) {
                            Text(
                                text = "Categorias permitidas neste setor (vazio = todas)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                categoriasDisponiveis.forEach { cat ->
                                    val selected = cat.id in categoriasNovoSetor
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            categoriasNovoSetor = if (selected) {
                                                categoriasNovoSetor - cat.id
                                            } else {
                                                categoriasNovoSetor + cat.id
                                            }
                                        },
                                        label = { Text(cat.nome) },
                                        modifier = Modifier.testTag("novo_setor_categoria_${cat.id}"),
                                    )
                                }
                            }
                        }
                    }
                }

                val displayError = validationError ?: actionError
                if (displayError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        val usingCustom = usarOutroSetor && canManageOtherAccounts
                        val finalSetor = if (usingCustom) outroSetorTexto.trim() else setorSelecionado
                        val savingCustom = usingCustom && salvarNovoSetor
                        val maxSetorLen = if (savingCustom) {
                            TurnoLogLimits.MAX_SETOR_CADASTRADO_LENGTH
                        } else {
                            TurnoLogLimits.MAX_REGISTRO_SETOR_LENGTH
                        }
                        when {
                            finalSetor.length < TurnoLogLimits.MIN_SETOR_CADASTRADO_LENGTH ->
                                validationError = "Informe um setor válido (mínimo 2 caracteres)."
                            finalSetor.length > maxSetorLen ->
                                validationError = "O nome do setor deve ter no máximo $maxSetorLen caracteres."
                            else -> viewModel.criarRegistroDiario(
                                dataReferencia = dataReferencia,
                                turno = turnoSelecionado,
                                setor = finalSetor,
                                salvarSetorSeNovo = savingCustom,
                                categoriasPermitidasNovoSetor = if (savingCustom) categoriasNovoSetor else emptyList(),
                                onCreated = onRegistroCriado,
                            )
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("criar_registro_button"),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "CRIANDO REGISTRO...",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    } else {
                        Text(
                            text = stringResource(id = R.string.action_create_record),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
