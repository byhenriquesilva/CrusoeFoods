package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Movimentacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.TipoMovimentacao
import com.example.data.model.filtrarSugestoesProdutos
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MovimentacaoFormSheet(
    tipo: TipoMovimentacao,
    catalogoProdutos: List<ProdutoCatalogo>,
    lotesExistentes: List<String>,
    movimentacaoParaEditar: Movimentacao? = null,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onSubmit: (
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        paletes: Long,
        produtoId: String,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = movimentacaoParaEditar != null

    var sku by remember(movimentacaoParaEditar) {
        mutableStateOf(movimentacaoParaEditar?.sku.orEmpty())
    }
    var descricao by remember(movimentacaoParaEditar) {
        mutableStateOf(movimentacaoParaEditar?.descricao.orEmpty())
    }
    var lote by remember(movimentacaoParaEditar) {
        mutableStateOf(movimentacaoParaEditar?.lote.orEmpty())
    }
    var quantidadeText by remember(movimentacaoParaEditar) {
        mutableStateOf(movimentacaoParaEditar?.quantidade?.toString().orEmpty())
    }
    var selectedProdutoId by remember(movimentacaoParaEditar) {
        mutableStateOf(movimentacaoParaEditar?.produtoId.orEmpty())
    }
    var showSkuSuggestions by remember { mutableStateOf(false) }
    var showDescSuggestions by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val sugestoesPorSku = remember(catalogoProdutos, sku, showSkuSuggestions) {
        if (!showSkuSuggestions) emptyList()
        else filtrarSugestoesProdutos(catalogoProdutos, sku, porSku = true)
    }

    val sugestoesPorDescricao = remember(catalogoProdutos, descricao, showDescSuggestions) {
        if (!showDescSuggestions) emptyList()
        else filtrarSugestoesProdutos(catalogoProdutos, descricao, porSku = false)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = when {
                    isEditing -> "Editar Lançamento (${tipo.tabLabel})"
                    tipo == TipoMovimentacao.SAIDA -> "Novo Lançamento — Saída"
                    else -> "Novo Lançamento — Retorno"
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // 1. SKU
            OutlinedTextField(
                value = sku,
                onValueChange = { value ->
                    sku = value.uppercase()
                    selectedProdutoId = ""
                    showSkuSuggestions = value.isNotBlank()
                    showDescSuggestions = false
                    validationError = null
                },
                label = { Text("SKU") },
                placeholder = { Text("Digite ou selecione o SKU") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_sku"),
            )

            AnimatedVisibility(visible = sugestoesPorSku.isNotEmpty()) {
                SugestoesCatalogoCard(
                    sugestoes = sugestoesPorSku,
                    onSelecionar = { produto ->
                        sku = produto.sku
                        descricao = produto.nomeItem
                        selectedProdutoId = produto.id
                        showSkuSuggestions = false
                        showDescSuggestions = false
                        validationError = null
                    },
                )
            }

            // 2. DESCRIÇÃO
            OutlinedTextField(
                value = descricao,
                onValueChange = { value ->
                    descricao = value
                    selectedProdutoId = ""
                    showDescSuggestions = value.isNotBlank()
                    showSkuSuggestions = false
                    validationError = null
                },
                label = { Text("DESCRIÇÃO") },
                placeholder = { Text("Digite ou selecione o nome do produto") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_descricao"),
            )

            AnimatedVisibility(visible = sugestoesPorDescricao.isNotEmpty()) {
                SugestoesCatalogoCard(
                    sugestoes = sugestoesPorDescricao,
                    onSelecionar = { produto ->
                        sku = produto.sku
                        descricao = produto.nomeItem
                        selectedProdutoId = produto.id
                        showDescSuggestions = false
                        showSkuSuggestions = false
                        validationError = null
                    },
                )
            }

            // 3. LOTE
            OutlinedTextField(
                value = lote,
                onValueChange = { value ->
                    lote = value.uppercase()
                    showSkuSuggestions = false
                    showDescSuggestions = false
                    validationError = null
                },
                label = { Text("LOTE (OPCIONAL)") },
                placeholder = { Text("Opcional — digite se o item tiver lote") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_lote"),
            )

            if (lotesExistentes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    lotesExistentes.take(6).forEach { existingLot ->
                        FilterChip(
                            selected = lote.equals(existingLot, ignoreCase = true),
                            onClick = {
                                lote = existingLot
                                validationError = null
                            },
                            label = {
                                Text(
                                    text = existingLot,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                    ),
                                )
                            },
                        )
                    }
                }
            }

            // 4. QUANTIDADE REGISTRADA
            OutlinedTextField(
                value = quantidadeText,
                onValueChange = { input ->
                    quantidadeText = input.filter { it.isDigit() }
                    validationError = null
                },
                label = { Text("QUANTIDADE REGISTRADA") },
                placeholder = { Text("Informe a quantidade") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_quantidade"),
            )

            val displayError = validationError ?: serverError
            if (displayError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 6. BOTÃO SALVAR LANÇAMENTO
            Button(
                onClick = {
                    val trimmedSku = sku.trim()
                    val trimmedDesc = descricao.trim()
                    val trimmedLote = lote.trim()
                    val qtd = quantidadeText.toLongOrNull()
                    val paletes = movimentacaoParaEditar?.numeroPaletes?.takeIf { it > 0L } ?: 1L

                    when {
                        trimmedSku.isBlank() -> validationError = "Informe o SKU do material."
                        trimmedDesc.isBlank() -> validationError = "Informe a descrição do material."
                        qtd == null || qtd <= 0L -> validationError = "A quantidade deve ser maior que zero."
                        else -> onSubmit(
                            trimmedSku,
                            trimmedDesc,
                            trimmedLote,
                            qtd,
                            paletes,
                            selectedProdutoId,
                        )
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("salvar_movimentacao_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("SALVANDO...")
                } else {
                    Text(
                        text = "SALVAR LANÇAMENTO",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun SugestoesCatalogoCard(
    sugestoes: List<ProdutoCatalogo>,
    onSelecionar: (ProdutoCatalogo) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sugestoes_catalogo_list"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            sugestoes.forEachIndexed { index, produto ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelecionar(produto) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("sugestao_produto_${produto.sku}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = produto.nomeItem,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "SKU ${produto.sku}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (index < sugestoes.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                }
            }
        }
    }
}
