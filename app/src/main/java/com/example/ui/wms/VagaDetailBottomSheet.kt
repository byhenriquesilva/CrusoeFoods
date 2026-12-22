package com.example.ui.wms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.StatusVagaWms
import com.example.data.model.VagaPortaPalete
import com.example.data.model.formatColunaY
import com.example.data.model.formatQuantidadeWms
import com.example.ui.components.todayIsoDate

private enum class VagaSheetMode {
    DETALHE,
    ADICIONAR,
    SAIDA,
    AJUSTAR,
    TRANSFERIR,
    BLOQUEAR,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VagaDetailBottomSheet(
    estrutura: PortaPaleteEstrutura,
    vaga: VagaPortaPalete,
    todasEstruturas: List<PortaPaleteEstrutura>,
    catalogoProdutos: List<ProdutoCatalogo>,
    transferDestinoVagas: List<VagaPortaPalete>,
    isLoadingTransferVagas: Boolean,
    isSubmitting: Boolean,
    errorMessage: String?,
    canOperate: Boolean = true,
    restringirACatalogo: Boolean = false,
    mensagemRestricaoCatalogo: String = "",
    onLoadTransferVagas: (String) -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onAdicionarProduto: (
        produtoNome: String,
        sku: String,
        quantidade: Double,
        unidade: String,
        lote: String,
        validade: String,
        dataEntrada: String,
        observacao: String,
    ) -> Unit,
    onRegistrarSaida: (quantidadeSaida: Double, observacao: String) -> Unit,
    onAjustarSaldo: (
        novaQuantidade: Double,
        novaUnidade: String,
        novoLote: String,
        novaValidade: String,
        novaObservacao: String,
    ) -> Unit,
    onTransferir: (ppDestinoId: String, vagaDestino: VagaPortaPalete, observacao: String) -> Unit,
    onAlterarBloqueio: (bloquear: Boolean, motivo: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember(vaga.id, vaga.status) { mutableStateOf(VagaSheetMode.DETALHE) }
    var showConfirmApagar by remember(vaga.id, vaga.status) { mutableStateOf(false) }

    val statusColor = WmsPalette.forStatus(vaga.statusEnum)
    val statusIcon = when (vaga.statusEnum) {
        StatusVagaWms.LIVRE -> Icons.Filled.CheckCircle
        StatusVagaWms.OCUPADA -> Icons.Filled.Inventory2
        StatusVagaWms.BLOQUEADA -> Icons.Filled.Block
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Sheet header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (mode != VagaSheetMode.DETALHE) {
                    IconButton(
                        onClick = {
                            onClearError()
                            mode = VagaSheetMode.DETALHE
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vaga.resolvedEnderecoCompleto,
                        style = wmsMonoStyle(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                    )
                    Text(
                        text = "${estrutura.displayCurto} • Coluna ${formatColunaY(vaga.colunaY)} • Nível ${vaga.nivelZ} • Vaga ${vaga.vagaCodigo}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WmsPalette.softContainer(statusColor),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = vaga.statusEnum.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                    )
                }
            }

            when (mode) {
                VagaSheetMode.DETALHE -> {
                    when (vaga.statusEnum) {
                        StatusVagaWms.OCUPADA -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = vaga.produtoNome.ifBlank { "Produto sem nome" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    DetailInfoRow("SKU / Código", vaga.sku.ifBlank { "—" }, mono = true)
                                    DetailInfoRow(
                                        "Quantidade",
                                        "${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}",
                                        mono = true,
                                    )
                                    DetailInfoRow("Lote", vaga.lote.ifBlank { "—" }, mono = true)
                                    DetailInfoRow("Validade", vaga.validade.ifBlank { "—" }, mono = true)
                                    DetailInfoRow("Data de entrada", vaga.dataEntrada.ifBlank { "—" }, mono = true)
                                    if (vaga.observacao.isNotBlank()) {
                                        DetailInfoRow("Observação", vaga.observacao)
                                    }
                                }
                            }

                            if (canOperate) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = {
                                                onClearError()
                                                onLoadTransferVagas(estrutura.id)
                                                mode = VagaSheetMode.TRANSFERIR
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("wms_action_transferir"),
                                        ) {
                                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Transferir")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onClearError()
                                                mode = VagaSheetMode.SAIDA
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("wms_action_saida"),
                                        ) {
                                            Icon(Icons.Outlined.Output, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Saída")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onClearError()
                                                mode = VagaSheetMode.AJUSTAR
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("wms_action_ajustar"),
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Ajustar saldo")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onClearError()
                                                showConfirmApagar = true
                                            },
                                            enabled = !isSubmitting,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error,
                                            ),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("wms_action_apagar"),
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Apagar")
                                        }
                                    }
                                }
                            }
                        }

                        StatusVagaWms.LIVRE -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = WmsPalette.softContainer(WmsPalette.Livre),
                            ) {
                                Text(
                                    text = "Esta vaga está livre e pronta para receber um palete ou produto.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                )
                            }
                            if (canOperate) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            onClearError()
                                            mode = VagaSheetMode.ADICIONAR
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = WmsPalette.Livre),
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .heightIn(min = 48.dp)
                                            .testTag("wms_action_adicionar_produto"),
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Adicionar produto", fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onClearError()
                                            mode = VagaSheetMode.BLOQUEAR
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("wms_action_bloquear"),
                                    ) {
                                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Bloquear")
                                    }
                                }
                            }
                        }

                        StatusVagaWms.BLOQUEADA -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = WmsPalette.softContainer(WmsPalette.Bloqueada),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Vaga bloqueada / indisponível",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (vaga.observacao.isNotBlank()) {
                                        Text(
                                            text = "Motivo: ${vaga.observacao}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (canOperate) {
                                Button(
                                    onClick = { onAlterarBloqueio(false, "") },
                                    enabled = !isSubmitting,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("wms_action_desbloquear"),
                                ) {
                                    Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Desbloquear vaga")
                                }
                            }
                        }
                    }
                }

                VagaSheetMode.ADICIONAR -> {
                    AdicionarProdutoForm(
                        catalogoProdutos = catalogoProdutos,
                        restringirACatalogo = restringirACatalogo,
                        mensagemRestricaoCatalogo = mensagemRestricaoCatalogo,
                        isSubmitting = isSubmitting,
                        onSubmit = onAdicionarProduto,
                    )
                }

                VagaSheetMode.SAIDA -> {
                    RegistrarSaidaForm(
                        vaga = vaga,
                        isSubmitting = isSubmitting,
                        onSubmit = onRegistrarSaida,
                    )
                }

                VagaSheetMode.AJUSTAR -> {
                    AjustarSaldoForm(
                        vaga = vaga,
                        isSubmitting = isSubmitting,
                        onSubmit = onAjustarSaldo,
                    )
                }

                VagaSheetMode.TRANSFERIR -> {
                    TransferirForm(
                        estruturaOrigem = estrutura,
                        todasEstruturas = todasEstruturas,
                        vagasLivresDestino = transferDestinoVagas,
                        isLoading = isLoadingTransferVagas,
                        isSubmitting = isSubmitting,
                        onChangeDestinoRack = onLoadTransferVagas,
                        onSubmit = onTransferir,
                    )
                }

                VagaSheetMode.BLOQUEAR -> {
                    var motivo by remember { mutableStateOf("") }
                    Text(
                        text = "Bloquear vaga",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = motivo,
                        onValueChange = { if (it.length <= 200) motivo = it },
                        label = { Text("Motivo do bloqueio (opcional)") },
                        placeholder = { Text("Ex.: Manutenção da longarina") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onAlterarBloqueio(true, motivo) },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = WmsPalette.Bloqueada),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text("Confirmar bloqueio")
                        }
                    }
                }
            }
        }
    }

    if (showConfirmApagar) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showConfirmApagar = false },
            title = { Text("Apagar conteúdo de ${vaga.resolvedEnderecoCompleto}?") },
            text = {
                Text(
                    "O item \"${vaga.produtoNome.ifBlank { vaga.sku }}\" (${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}) será removido e o endereço ficará livre. A movimentação ficará registrada no histórico."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmApagar = false
                        if (vaga.quantidade > 0.0) {
                            onRegistrarSaida(vaga.quantidade, "Apagado manualmente")
                        } else {
                            onAjustarSaldo(0.0, vaga.unidade, "", "", "")
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("wms_confirm_apagar_button"),
                ) {
                    Text("Apagar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmApagar = false },
                    enabled = !isSubmitting,
                ) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = if (mono) wmsMonoStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold)
            else MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdicionarProdutoForm(
    catalogoProdutos: List<ProdutoCatalogo>,
    restringirACatalogo: Boolean = false,
    mensagemRestricaoCatalogo: String = "",
    isSubmitting: Boolean,
    onSubmit: (
        produtoNome: String,
        sku: String,
        quantidade: Double,
        unidade: String,
        lote: String,
        validade: String,
        dataEntrada: String,
        observacao: String,
    ) -> Unit,
) {
    var sku by remember { mutableStateOf("") }
    var produtoNome by remember { mutableStateOf("") }
    var quantidadeText by remember { mutableStateOf("") }
    var unidade by remember { mutableStateOf("UN") }
    var lote by remember { mutableStateOf("") }
    var validade by remember { mutableStateOf("") }
    var dataEntrada by remember { mutableStateOf(todayIsoDate()) }
    var observacao by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val sugestoes = remember(sku, produtoNome, catalogoProdutos, restringirACatalogo) {
        val q = (sku.ifBlank { produtoNome }).trim().lowercase()
        when {
            q.length >= 2 -> catalogoProdutos.filter {
                it.sku.lowercase().contains(q) || it.nomeItem.lowercase().contains(q)
            }.take(if (restringirACatalogo) 6 else 4)
            restringirACatalogo && q.isEmpty() -> catalogoProdutos.take(5)
            else -> emptyList()
        }
    }

    Text("Adicionar produto na vaga", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (restringirACatalogo && mensagemRestricaoCatalogo.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = mensagemRestricaoCatalogo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
    OutlinedTextField(
        value = sku,
        onValueChange = { sku = it.take(64) },
        label = { Text("SKU / Código") },
        singleLine = true,
        textStyle = wmsMonoStyle(fontSize = 14.sp),
        modifier = Modifier.fillMaxWidth().testTag("wms_add_sku_input"),
    )
    if (sugestoes.isNotEmpty() && produtoNome.isBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            sugestoes.forEach { prod ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            sku = prod.sku
                            produtoNome = prod.nomeItem
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(prod.sku, style = wmsMonoStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        Text(prod.nomeItem, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    OutlinedTextField(
        value = produtoNome,
        onValueChange = { produtoNome = it.take(160) },
        label = { Text("Nome do produto *") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("wms_add_nome_input"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = quantidadeText,
            onValueChange = { quantidadeText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) },
            label = { Text("Quantidade *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = wmsMonoStyle(fontSize = 14.sp),
            modifier = Modifier.weight(1.4f).testTag("wms_add_qtd_input"),
        )
        OutlinedTextField(
            value = unidade,
            onValueChange = { unidade = it.uppercase().take(12) },
            label = { Text("Unidade") },
            placeholder = { Text("UN, CX, PL") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = lote,
            onValueChange = { lote = it.take(64) },
            label = { Text("Lote") },
            singleLine = true,
            textStyle = wmsMonoStyle(fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = validade,
            onValueChange = { validade = it.take(24) },
            label = { Text("Validade") },
            placeholder = { Text("AAAA-MM-DD") },
            singleLine = true,
            textStyle = wmsMonoStyle(fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
    }
    OutlinedTextField(
        value = observacao,
        onValueChange = { observacao = it.take(200) },
        label = { Text("Observação (opcional)") },
        modifier = Modifier.fillMaxWidth(),
    )
    localError?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Button(
        onClick = {
            val qtd = quantidadeText.replace(',', '.').toDoubleOrNull()
            val permitidoNoCatalogo = !restringirACatalogo || catalogoProdutos.any { prod ->
                (sku.isNotBlank() && prod.sku.trim().equals(sku.trim(), ignoreCase = true)) ||
                    prod.nomeItem.trim().equals(produtoNome.trim(), ignoreCase = true)
            }
            when {
                produtoNome.isBlank() -> localError = "Informe o nome do produto."
                !permitidoNoCatalogo -> localError =
                    if (catalogoProdutos.isEmpty()) {
                        "Não há produtos cadastrados nas categorias Insumos ou Outros. Cadastre-os em Produtos primeiro."
                    } else {
                        "Nesta aba só são aceitos produtos cadastrados nas categorias Insumos ou Outros."
                    }
                qtd == null || !qtd.isFinite() || qtd <= 0.0 -> localError = "Informe uma quantidade maior que zero."
                else -> {
                    localError = null
                    onSubmit(produtoNome, sku, qtd, unidade.ifBlank { "UN" }, lote, validade, dataEntrada, observacao)
                }
            }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = WmsPalette.Livre),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wms_add_submit_button"),
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text("Salvar na vaga", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RegistrarSaidaForm(
    vaga: VagaPortaPalete,
    isSubmitting: Boolean,
    onSubmit: (quantidadeSaida: Double, observacao: String) -> Unit,
) {
    var qtdText by remember(vaga.id) {
        mutableStateOf(vaga.quantidade.let { if (it.isFinite() && it % 1.0 == 0.0) it.toLong().toString() else it.toString() })
    }
    var observacao by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Text("Registrar saída", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(
        text = "Saldo atual: ${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}",
        style = wmsMonoStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
    )
    OutlinedTextField(
        value = qtdText,
        onValueChange = { qtdText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) },
        label = { Text("Quantidade a retirar (${vaga.unidade})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = wmsMonoStyle(fontSize = 15.sp),
        modifier = Modifier.fillMaxWidth(),
    )
    TextButton(
        onClick = {
            qtdText = if (vaga.quantidade.isFinite() && vaga.quantidade % 1.0 == 0.0) {
                vaga.quantidade.toLong().toString()
            } else {
                vaga.quantidade.toString()
            }
        },
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text("Retirar saldo total (liberar vaga)")
    }
    OutlinedTextField(
        value = observacao,
        onValueChange = { observacao = it.take(200) },
        label = { Text("Observação (opcional)") },
        modifier = Modifier.fillMaxWidth(),
    )
    localError?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Button(
        onClick = {
            val qtd = qtdText.replace(',', '.').toDoubleOrNull()
            when {
                qtd == null || !qtd.isFinite() || qtd <= 0.0 -> localError = "Informe uma quantidade válida."
                qtd > vaga.quantidade + 0.0001 -> localError = "Quantidade maior que o saldo atual."
                else -> {
                    localError = null
                    onSubmit(qtd, observacao)
                }
            }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = WmsPalette.Ocupada),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text("Confirmar saída", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AjustarSaldoForm(
    vaga: VagaPortaPalete,
    isSubmitting: Boolean,
    onSubmit: (Double, String, String, String, String) -> Unit,
) {
    var qtdText by remember(vaga.id) {
        mutableStateOf(if (vaga.quantidade.isFinite() && vaga.quantidade % 1.0 == 0.0) vaga.quantidade.toLong().toString() else vaga.quantidade.toString())
    }
    var unidade by remember { mutableStateOf(vaga.unidade) }
    var lote by remember { mutableStateOf(vaga.lote) }
    var validade by remember { mutableStateOf(vaga.validade) }
    var observacao by remember { mutableStateOf(vaga.observacao) }
    var localError by remember { mutableStateOf<String?>(null) }

    Text("Ajustar saldo da vaga", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = qtdText,
            onValueChange = { qtdText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) },
            label = { Text("Novo saldo (0 = liberar)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = wmsMonoStyle(fontSize = 14.sp),
            modifier = Modifier.weight(1.4f),
        )
        OutlinedTextField(
            value = unidade,
            onValueChange = { unidade = it.uppercase().take(12) },
            label = { Text("Unidade") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = lote,
            onValueChange = { lote = it.take(64) },
            label = { Text("Lote") },
            singleLine = true,
            textStyle = wmsMonoStyle(fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = validade,
            onValueChange = { validade = it.take(24) },
            label = { Text("Validade") },
            singleLine = true,
            textStyle = wmsMonoStyle(fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
    }
    OutlinedTextField(
        value = observacao,
        onValueChange = { observacao = it.take(200) },
        label = { Text("Observação / justificativa") },
        modifier = Modifier.fillMaxWidth(),
    )
    localError?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Button(
        onClick = {
            val qtd = qtdText.replace(',', '.').toDoubleOrNull()
            if (qtd == null || !qtd.isFinite() || qtd < 0.0) {
                localError = "Informe um saldo válido (≥ 0)."
            } else {
                localError = null
                onSubmit(qtd, unidade, lote, validade, observacao)
            }
        },
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text("Salvar ajuste", fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferirForm(
    estruturaOrigem: PortaPaleteEstrutura,
    todasEstruturas: List<PortaPaleteEstrutura>,
    vagasLivresDestino: List<VagaPortaPalete>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    onChangeDestinoRack: (String) -> Unit,
    onSubmit: (ppDestinoId: String, vagaDestino: VagaPortaPalete, observacao: String) -> Unit,
) {
    var selectedRack by remember { mutableStateOf(estruturaOrigem) }
    var rackMenuExpanded by remember { mutableStateOf(false) }
    var filtroEndereco by remember { mutableStateOf("") }
    var vagaEscolhida by remember { mutableStateOf<VagaPortaPalete?>(null) }
    var observacao by remember { mutableStateOf("") }

    LaunchedEffect(selectedRack.id) {
        vagaEscolhida = null
        onChangeDestinoRack(selectedRack.id)
    }

    val vagasFiltradas = remember(vagasLivresDestino, filtroEndereco) {
        val q = filtroEndereco.trim().uppercase()
        val list = if (q.isBlank()) vagasLivresDestino else vagasLivresDestino.filter {
            it.resolvedEnderecoCompleto.uppercase().contains(q)
        }
        list.take(30)
    }

    Text("Transferir para outra vaga livre", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

    ExposedDropdownMenuBox(
        expanded = rackMenuExpanded,
        onExpandedChange = { rackMenuExpanded = it },
    ) {
        OutlinedTextField(
            value = selectedRack.displayTitulo,
            onValueChange = {},
            readOnly = true,
            label = { Text("Porta-palete de destino") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = rackMenuExpanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = rackMenuExpanded,
            onDismissRequest = { rackMenuExpanded = false },
        ) {
            todasEstruturas.forEach { pp ->
                DropdownMenuItem(
                    text = { Text(pp.displayTitulo) },
                    onClick = {
                        selectedRack = pp
                        rackMenuExpanded = false
                    },
                )
            }
        }
    }

    OutlinedTextField(
        value = filtroEndereco,
        onValueChange = { filtroEndereco = it.take(24) },
        label = { Text("Filtrar endereço livre (ex.: 2-04-1-A)") },
        singleLine = true,
        textStyle = wmsMonoStyle(fontSize = 13.sp),
        modifier = Modifier.fillMaxWidth(),
    )

    if (isLoading) {
        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
    } else if (vagasFiltradas.isEmpty()) {
        Text(
            text = "Nenhuma vaga livre encontrada neste porta-palete.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
        ) {
            LazyColumn(contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(vagasFiltradas, key = { it.id }) { cand ->
                    val chosen = vagaEscolhida?.id == cand.id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (chosen) WmsPalette.Selecionada else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { vagaEscolhida = cand },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = cand.resolvedEnderecoCompleto,
                                style = wmsMonoStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (chosen) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            Text(
                                text = "Col ${formatColunaY(cand.colunaY)} • Nív ${cand.nivelZ} • ${cand.vagaCodigo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (chosen) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    OutlinedTextField(
        value = observacao,
        onValueChange = { observacao = it.take(200) },
        label = { Text("Observação (opcional)") },
        modifier = Modifier.fillMaxWidth(),
    )

    Button(
        onClick = {
            vagaEscolhida?.let { dest ->
                onSubmit(selectedRack.id, dest, observacao)
            }
        },
        enabled = !isSubmitting && vagaEscolhida != null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text(
                text = vagaEscolhida?.let { "Transferir para ${it.resolvedEnderecoCompleto}" } ?: "Selecione a vaga de destino",
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
