package com.example.ui.wms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PaletasPortaPalete
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.PortaPaleteFormInput
import com.example.data.model.formatEnderecoCompleto
import com.example.data.model.formatVagaLabel
import com.example.data.model.normalizeHexColor
import com.example.data.model.parseHexColorToLong
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortaPaleteBuilderDialog(
    estruturaParaEditar: PortaPaleteEstrutura?,
    proximoNumeroSugerido: Int,
    isSubmitting: Boolean,
    errorMessage: String?,
    conflictAddresses: List<String>,
    onDismiss: () -> Unit,
    onSave: (PortaPaleteFormInput) -> Unit,
) {
    val isEditing = estruturaParaEditar != null
    var numeroText by remember(estruturaParaEditar?.id) {
        mutableStateOf((estruturaParaEditar?.numero ?: proximoNumeroSugerido.coerceAtLeast(1)).toString())
    }
    var nome by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.nome.orEmpty())
    }
    var colunasText by remember(estruturaParaEditar?.id) {
        mutableStateOf((estruturaParaEditar?.quantidadeColunas ?: 12).toString())
    }
    var niveisText by remember(estruturaParaEditar?.id) {
        mutableStateOf((estruturaParaEditar?.quantidadeNiveis ?: 5).toString())
    }
    var vagasText by remember(estruturaParaEditar?.id) {
        mutableStateOf((estruturaParaEditar?.vagasPorPosicao ?: 2).toString())
    }

    var widthMText by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.widthM?.toString().orEmpty())
    }
    var heightMText by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.heightM?.toString().orEmpty())
    }
    var depthMText by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.depthM?.toString().orEmpty())
    }
    var levelSpacingMText by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.levelSpacingM?.toString().orEmpty())
    }

    var paletaNome by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.paletaNome ?: PaletasPortaPalete.AZUL_INDUSTRIAL.nome)
    }
    var corMontantesHex by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.corMontantesHex ?: PaletasPortaPalete.AZUL_INDUSTRIAL.corMontantesHex)
    }
    var corLongarinasHex by remember(estruturaParaEditar?.id) {
        mutableStateOf(estruturaParaEditar?.corLongarinasHex ?: PaletasPortaPalete.AZUL_INDUSTRIAL.corLongarinasHex)
    }
    var showCustomColorPicker by remember { mutableStateOf(false) }
    var editingMontantesColor by remember { mutableStateOf(true) }
    var showDimensoes by remember(estruturaParaEditar?.id) {
        mutableStateOf(
            estruturaParaEditar?.let {
                it.widthM != null || it.heightM != null || it.depthM != null || it.levelSpacingM != null
            } ?: false,
        )
    }
    var localError by remember { mutableStateOf<String?>(null) }

    val numeroVal = numeroText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val colunasVal = colunasText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val niveisVal = niveisText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val vagasVal = vagasText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val totalPosicoes = colunasVal.toLong() * niveisVal.toLong()
    val totalVagas = totalPosicoes * vagasVal.toLong()
    val rangeInicio = formatEnderecoCompleto(numeroVal, 1, 1, formatVagaLabel(0))
    val rangeFim = formatEnderecoCompleto(numeroVal, colunasVal, niveisVal, formatVagaLabel(vagasVal - 1))

    val montantesColor = Color(parseHexColorToLong(corMontantesHex, 0xFF1E40AF))
    val longarinasColor = Color(parseHexColorToLong(corLongarinasHex, 0xFFF97316))

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Header
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { if (!isSubmitting) onDismiss() },
                            modifier = Modifier.testTag("wms_builder_close_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fechar construtor")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEditing) "Editar porta-palete" else "Novo porta-palete",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Configure grade, medidas e aparência",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = {
                                val num = numeroText.toIntOrNull()
                                val cols = colunasText.toIntOrNull()
                                val nivs = niveisText.toIntOrNull()
                                val vgs = vagasText.toIntOrNull()
                                when {
                                    num == null || num < 1 -> localError = "Informe um número X válido (≥ 1)."
                                    cols == null || cols < 1 -> localError = "Informe colunas Y válidas (≥ 1)."
                                    nivs == null || nivs < 1 -> localError = "Informe níveis Z válidos (≥ 1)."
                                    vgs == null || vgs < 1 -> localError = "Informe vagas por posição válidas (≥ 1)."
                                    else -> {
                                        localError = null
                                        onSave(
                                            PortaPaleteFormInput(
                                                numero = num,
                                                nome = nome.trim(),
                                                quantidadeColunas = cols,
                                                quantidadeNiveis = nivs,
                                                vagasPorPosicao = vgs,
                                                widthM = widthMText.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 },
                                                heightM = heightMText.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 },
                                                depthM = depthMText.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 },
                                                levelSpacingM = levelSpacingMText.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 },
                                                paletaNome = paletaNome,
                                                corMontantesHex = normalizeHexColor(corMontantesHex, "#1E40AF"),
                                                corLongarinasHex = normalizeHexColor(corLongarinasHex, "#F97316"),
                                            ),
                                        )
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("wms_builder_save_button"),
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(if (isEditing) "Salvar" else "Criar", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Error or Conflict banner
                    val shownError = localError ?: errorMessage
                    if (!shownError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = shownError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                if (conflictAddresses.isNotEmpty()) {
                                    Text(
                                        text = conflictAddresses.take(12).joinToString(" • "),
                                        style = wmsMonoStyle(
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.error,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    // Live preview card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Pré-visualização em tempo real",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "$colunasVal × $niveisVal × $vagasVal",
                                        style = wmsMonoStyle(
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            // Proportional miniature 2D elevation canvas
                            RackMiniatureCanvas(
                                colunasY = colunasVal,
                                niveisZ = niveisVal,
                                corMontantes = montantesColor,
                                corLongarinas = longarinasColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(10.dp),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PreviewStatChip(
                                    label = "Posições (Y×Z)",
                                    value = "$totalPosicoes",
                                    modifier = Modifier.weight(1f),
                                )
                                PreviewStatChip(
                                    label = "Endereços / vagas",
                                    value = "$totalVagas",
                                    highlight = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Intervalo:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "$rangeInicio  até  $rangeFim",
                                        style = wmsMonoStyle(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    // Identificação
                    BuilderSectionCard(title = "1. Identificação") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = numeroText,
                                onValueChange = { raw ->
                                    if (raw.all { it.isDigit() } && raw.length <= 5) {
                                        numeroText = raw
                                    }
                                },
                                label = { Text("Número (X)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = wmsMonoStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                modifier = Modifier
                                    .width(120.dp)
                                    .testTag("wms_builder_numero_input"),
                            )
                            OutlinedTextField(
                                value = nome,
                                onValueChange = { if (it.length <= 100) nome = it },
                                label = { Text("Nome ou descrição") },
                                placeholder = { Text("Ex.: Corredor B — Rótulos") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wms_builder_nome_input"),
                            )
                        }
                    }

                    // Grade de armazenagem (sem limite fixo!)
                    BuilderSectionCard(title = "2. Grade de armazenagem") {
                        Text(
                            text = "Sem limites fixos — digite qualquer valor ou use + / -.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        NumericStepperRow(
                            label = "Colunas / posições horizontais (Y)",
                            helper = "Esquerda para direita (01 até $colunasVal)",
                            valueText = colunasText,
                            onValueChange = { colunasText = it },
                            testTagPrefix = "wms_builder_colunas",
                        )
                        NumericStepperRow(
                            label = "Níveis de altura (Z)",
                            helper = "Nível 1 no chão até Nível $niveisVal no topo",
                            valueText = niveisText,
                            onValueChange = { niveisText = it },
                            testTagPrefix = "wms_builder_niveis",
                        )
                        NumericStepperRow(
                            label = "Vagas por posição física",
                            helper = "Ex.: 1 (A), 2 (A/B), 3 (A/B/C) — até ${formatVagaLabel(vagasVal - 1)}",
                            valueText = vagasText,
                            onValueChange = { vagasText = it },
                            testTagPrefix = "wms_builder_vagas",
                        )
                    }

                    // Dimensões físicas (opcionais)
                    BuilderSectionCard(
                        title = "3. Dimensões físicas (opcional, em metros)",
                        trailing = {
                            TextButton(
                                onClick = { showDimensoes = !showDimensoes },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Outlined.Straighten, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showDimensoes) "Ocultar" else "Informar")
                            }
                        },
                    ) {
                        if (showDimensoes) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = widthMText,
                                    onValueChange = { widthMText = sanitizeDecimalInput(it) },
                                    label = { Text("Largura (m)") },
                                    placeholder = { Text("2.30") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = heightMText,
                                    onValueChange = { heightMText = sanitizeDecimalInput(it) },
                                    label = { Text("Altura livre (m)") },
                                    placeholder = { Text("1.50") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = depthMText,
                                    onValueChange = { depthMText = sanitizeDecimalInput(it) },
                                    label = { Text("Profundidade (m)") },
                                    placeholder = { Text("1.00") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = levelSpacingMText,
                                    onValueChange = { levelSpacingMText = sanitizeDecimalInput(it) },
                                    label = { Text("Longarina (m)") },
                                    placeholder = { Text("0.12") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            Text(
                                text = "Opcional: largura da baia, altura livre, profundidade e espessura da longarina.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Aparência e paletas
                    BuilderSectionCard(
                        title = "4. Aparência da estrutura",
                        trailing = {
                            TextButton(
                                onClick = { showCustomColorPicker = !showCustomColorPicker },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Outlined.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showCustomColorPicker) "Fechar cores" else "Cor livre")
                            }
                        },
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PaletasPortaPalete.presets.forEach { preset ->
                                val selected = corMontantesHex.equals(preset.corMontantesHex, ignoreCase = true) &&
                                    corLongarinasHex.equals(preset.corLongarinasHex, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            paletaNome = preset.nome
                                            corMontantesHex = preset.corMontantesHex
                                            corLongarinasHex = preset.corLongarinasHex
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(parseHexColorToLong(preset.corMontantesHex)))
                                                    .border(1.dp, Color.White, CircleShape),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(parseHexColorToLong(preset.corLongarinasHex)))
                                                    .border(1.dp, Color.White, CircleShape),
                                            )
                                        }
                                        Text(
                                            text = preset.nome,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                        if (selected) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ColorSwatchSummary(
                                label = "Montantes",
                                hex = corMontantesHex,
                                active = showCustomColorPicker && editingMontantesColor,
                                onClick = {
                                    editingMontantesColor = true
                                    showCustomColorPicker = true
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ColorSwatchSummary(
                                label = "Longarinas",
                                hex = corLongarinasHex,
                                active = showCustomColorPicker && !editingMontantesColor,
                                onClick = {
                                    editingMontantesColor = false
                                    showCustomColorPicker = true
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (showCustomColorPicker) {
                            val activeHex = if (editingMontantesColor) corMontantesHex else corLongarinasHex
                            FreeHexColorEditor(
                                title = if (editingMontantesColor) "Cor dos montantes" else "Cor das longarinas",
                                hex = activeHex,
                                onHexChange = { newHex ->
                                    paletaNome = "Personalizada"
                                    if (editingMontantesColor) {
                                        corMontantesHex = newHex
                                    } else {
                                        corLongarinasHex = newHex
                                    }
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun BuilderSectionCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun PreviewStatChip(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = wmsMonoStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
            )
        }
    }
}

@Composable
private fun NumericStepperRow(
    label: String,
    helper: String,
    valueText: String,
    onValueChange: (String) -> Unit,
    testTagPrefix: String,
) {
    val current = valueText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(
            text = helper,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(48.dp),
                onClick = {
                    if (current > 1) onValueChange((current - 1).toString())
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Remove,
                        contentDescription = "Diminuir $label",
                        modifier = Modifier.testTag("${testTagPrefix}_minus"),
                    )
                }
            }
            OutlinedTextField(
                value = valueText,
                onValueChange = { raw ->
                    if (raw.all { it.isDigit() } && raw.length <= 4) {
                        onValueChange(raw)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = wmsMonoStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold).copy(
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_input"),
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
                onClick = {
                    onValueChange((current + 1).toString())
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = "Aumentar $label",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("${testTagPrefix}_plus"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchSummary(
    label: String,
    hex: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(parseHexColorToLong(hex)))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
            )
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(hex.uppercase(Locale.ROOT), style = wmsMonoStyle(fontSize = 11.sp))
            }
        }
    }
}

@Composable
private fun FreeHexColorEditor(
    title: String,
    hex: String,
    onHexChange: (String) -> Unit,
) {
    val parsed = parseHexColorToLong(hex, 0xFF1E40AF)
    val red = ((parsed shr 16) and 0xFF).toFloat()
    val green = ((parsed shr 8) and 0xFF).toFloat()
    val blue = (parsed and 0xFF).toFloat()

    fun updateRgb(r: Float, g: Float, b: Float) {
        onHexChange(String.format(Locale.US, "#%02X%02X%02X", r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255)))
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(parsed))
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
            }
            Slider(
                value = red,
                onValueChange = { updateRgb(it, green, blue) },
                valueRange = 0f..255f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFFDC2626), activeTrackColor = Color(0xFFDC2626)),
            )
            Slider(
                value = green,
                onValueChange = { updateRgb(red, it, blue) },
                valueRange = 0f..255f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFF16A34A), activeTrackColor = Color(0xFF16A34A)),
            )
            Slider(
                value = blue,
                onValueChange = { updateRgb(red, green, it) },
                valueRange = 0f..255f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFF2563EB), activeTrackColor = Color(0xFF2563EB)),
            )
            OutlinedTextField(
                value = hex,
                onValueChange = { raw ->
                    val clean = raw.uppercase(Locale.ROOT).take(7)
                    if (clean.matches(Regex("^#?[0-9A-F]*$"))) {
                        onHexChange(if (clean.startsWith("#")) clean else "#$clean")
                    }
                },
                label = { Text("Código Hex (#RRGGBB)") },
                singleLine = true,
                textStyle = wmsMonoStyle(fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun RackMiniatureCanvas(
    colunasY: Int,
    niveisZ: Int,
    corMontantes: Color,
    corLongarinas: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val drawCols = colunasY.coerceIn(1, 48)
        val drawLevels = niveisZ.coerceIn(1, 20)
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val colW = w / drawCols
        val rowH = h / drawLevels
        val beamThickness = (rowH * 0.14f).coerceIn(2f, 6f)
        val uprightThickness = (colW * 0.1f).coerceIn(2f, 5f)

        // Subtle bay cells
        for (y in 0 until drawCols) {
            for (z in 0 until drawLevels) {
                drawRect(
                    color = corMontantes.copy(alpha = 0.08f),
                    topLeft = Offset(y * colW + uprightThickness, z * rowH + beamThickness),
                    size = Size(
                        (colW - uprightThickness * 1.4f).coerceAtLeast(1f),
                        (rowH - beamThickness * 1.4f).coerceAtLeast(1f),
                    ),
                )
            }
        }

        // Horizontal beams (longarinas)
        for (z in 0..drawLevels) {
            val yPos = (z * rowH).coerceAtMost(h - beamThickness)
            drawRect(
                color = corLongarinas,
                topLeft = Offset(0f, yPos),
                size = Size(w, beamThickness),
            )
        }

        // Vertical uprights (montantes)
        for (y in 0..drawCols) {
            val xPos = (y * colW).coerceAtMost(w - uprightThickness)
            drawRect(
                color = corMontantes,
                topLeft = Offset(xPos, 0f),
                size = Size(uprightThickness, h),
            )
        }
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' || it == ',' }
    val firstSep = filtered.indexOfFirst { it == '.' || it == ',' }
    if (firstSep == -1) return filtered.take(7)
    val intPart = filtered.substring(0, firstSep)
    val decPart = filtered.substring(firstSep + 1).replace(".", "").replace(",", "").take(3)
    return "$intPart.$decPart"
}
