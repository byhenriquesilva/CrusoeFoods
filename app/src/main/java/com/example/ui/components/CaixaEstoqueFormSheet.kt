package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CaixaEstoque
import com.example.data.model.CategoriaItem
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RuaEstoque
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.filtrarSugestoesProdutos
import com.example.data.model.resolverCategoriaDoProduto
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuaFormSheet(
    ruaParaEditar: RuaEstoque? = null,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onSubmit: (nome: String, observacao: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        RuaFormBody(
            ruaParaEditar = ruaParaEditar,
            isSubmitting = isSubmitting,
            serverError = serverError,
            onSubmit = onSubmit,
        )
    }
}

@Composable
fun RuaFormBody(
    ruaParaEditar: RuaEstoque? = null,
    isSubmitting: Boolean,
    serverError: String?,
    onSubmit: (nome: String, observacao: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEditing = ruaParaEditar != null
    var nome by remember(ruaParaEditar) {
        mutableStateOf(ruaParaEditar?.nome.orEmpty())
    }
    var observacao by remember(ruaParaEditar) {
        mutableStateOf(ruaParaEditar?.observacao.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isEditing) "Editar Rua" else "Nova Rua no Estoque",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Organize os paletes e caixas por rua para acompanhar o estoque e dar baixa automática nas saídas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = nome,
            onValueChange = { value ->
                nome = value.take(TurnoLogLimits.MAX_RUA_NOME_LENGTH)
                validationError = null
            },
            label = { Text("Nome da Rua") },
            placeholder = { Text("Ex.: Rua A, Corredor 01") },
            supportingText = { Text("${nome.length}/${TurnoLogLimits.MAX_RUA_NOME_LENGTH}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_rua_nome"),
        )

        OutlinedTextField(
            value = observacao,
            onValueChange = { value ->
                observacao = value.take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
                validationError = null
            },
            label = { Text("Observação (opcional)") },
            placeholder = { Text("Ex.: Lado esquerdo — caixas de embalagem") },
            supportingText = { Text("${observacao.length}/${TurnoLogLimits.MAX_OBSERVACAO_LENGTH}") },
            singleLine = false,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_rua_observacao"),
        )

        val displayError = validationError ?: serverError
        if (displayError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = {
                val trimmedNome = nome.trim()
                val trimmedObs = observacao.trim()
                when {
                    trimmedNome.length < TurnoLogLimits.MIN_RUA_NOME_LENGTH ->
                        validationError = "Informe o nome da rua."
                    trimmedNome.length > TurnoLogLimits.MAX_RUA_NOME_LENGTH ->
                        validationError = "O nome da rua deve ter no máximo ${TurnoLogLimits.MAX_RUA_NOME_LENGTH} caracteres."
                    trimmedObs.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH ->
                        validationError = "A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres."
                    else -> onSubmit(trimmedNome, trimmedObs)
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
                .heightIn(min = 52.dp)
                .testTag("salvar_rua_button"),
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
                    text = if (isEditing) "SALVAR ALTERAÇÕES" else "CRIAR RUA",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaixaEstoqueFormSheet(
    ruaFixaId: String? = null,
    ruaFixaNome: String? = null,
    ruasDisponiveis: List<RuaEstoqueResumo> = emptyList(),
    catalogoProdutos: List<ProdutoCatalogo>,
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    caixaParaEditar: CaixaEstoque? = null,
    isSubmitting: Boolean,
    serverError: String?,
    onSolicitarCriarRua: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        ruaId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String,
        observacao: String,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        CaixaEstoqueFormBody(
            ruaFixaId = ruaFixaId,
            ruaFixaNome = ruaFixaNome,
            ruasDisponiveis = ruasDisponiveis,
            catalogoProdutos = catalogoProdutos,
            categoriasDisponiveis = categoriasDisponiveis,
            caixaParaEditar = caixaParaEditar,
            isSubmitting = isSubmitting,
            serverError = serverError,
            onSolicitarCriarRua = onSolicitarCriarRua,
            onSubmit = onSubmit,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaixaEstoqueFormBody(
    ruaFixaId: String? = null,
    ruaFixaNome: String? = null,
    ruasDisponiveis: List<RuaEstoqueResumo> = emptyList(),
    catalogoProdutos: List<ProdutoCatalogo>,
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    caixaParaEditar: CaixaEstoque? = null,
    isSubmitting: Boolean,
    serverError: String?,
    onSolicitarCriarRua: (() -> Unit)? = null,
    onSubmit: (
        ruaId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        numeroPaletes: Long,
        produtoId: String,
        observacao: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEditing = caixaParaEditar != null
    var selectedRuaId by remember(ruaFixaId, caixaParaEditar, ruasDisponiveis) {
        mutableStateOf(
            ruaFixaId?.takeIf { it.isNotBlank() }
                ?: caixaParaEditar?.ruaId?.takeIf { it.isNotBlank() }
                ?: ruasDisponiveis.singleOrNull()?.rua?.id.orEmpty()
        )
    }
    var sku by remember(caixaParaEditar) {
        mutableStateOf(caixaParaEditar?.sku.orEmpty())
    }
    var descricao by remember(caixaParaEditar) {
        mutableStateOf(caixaParaEditar?.descricao.orEmpty())
    }
    var lote by remember(caixaParaEditar) {
        mutableStateOf(caixaParaEditar?.lote.orEmpty())
    }
    var quantidadeText by remember(caixaParaEditar) {
        mutableStateOf(
            caixaParaEditar?.quantidade?.takeIf { it > 0L }?.toString().orEmpty()
        )
    }
    var quantidadePaletesText by remember(caixaParaEditar) {
        mutableStateOf(
            caixaParaEditar?.numeroPaletes?.coerceAtLeast(1L)?.toString() ?: "1"
        )
    }
    var observacao by remember(caixaParaEditar) {
        mutableStateOf(caixaParaEditar?.observacao.orEmpty())
    }
    var selectedProdutoId by remember(caixaParaEditar) {
        mutableStateOf(caixaParaEditar?.produtoId.orEmpty())
    }
    var showSkuSuggestions by remember { mutableStateOf(false) }
    var showDescSuggestions by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedQuantidade = quantidadeText.toLongOrNull()
    val parsedPaletesPreview = if (isEditing) {
        caixaParaEditar?.numeroPaletes?.coerceAtLeast(1L) ?: 1L
    } else {
        quantidadePaletesText.toLongOrNull() ?: 0L
    }

    val produtosApenasCaixas = remember(catalogoProdutos, categoriasDisponiveis) {
        catalogoProdutos.filter { produto ->
            val categoria = resolverCategoriaDoProduto(
                sku = produto.sku,
                produtoId = produto.id,
                catalogoProdutos = catalogoProdutos,
                categorias = categoriasDisponiveis,
            )
            categoria?.contaEstoqueCaixas == true ||
                categoria?.nome?.lowercase()?.contains("caixa") == true
        }
    }

    val sugestoesPorSku = remember(produtosApenasCaixas, sku, showSkuSuggestions) {
        if (!showSkuSuggestions) emptyList()
        else filtrarSugestoesProdutos(produtosApenasCaixas, sku, porSku = true)
    }

    val sugestoesPorDescricao = remember(produtosApenasCaixas, descricao, showDescSuggestions) {
        if (!showDescSuggestions) emptyList()
        else filtrarSugestoesProdutos(produtosApenasCaixas, descricao, porSku = false)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = when {
                isEditing -> "Editar Entrada de Caixas"
                !ruaFixaNome.isNullOrBlank() -> "Entrada em $ruaFixaNome"
                else -> "Nova Entrada de Caixas"
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Inventory2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = when {
                        isEditing -> "Editando palete cadastrado na rua."
                        parsedPaletesPreview > 1L -> {
                            val detalheTotal = if (parsedQuantidade != null && parsedQuantidade > 0L) {
                                " (${formatCount(parsedQuantidade)} un × $parsedPaletesPreview = ${formatCount(parsedQuantidade * parsedPaletesPreview)} un)."
                            } else {
                                "."
                            }
                            "Serão registrados $parsedPaletesPreview paletes duplicados na rua$detalheTotal"
                        }
                        else -> "Conta como 1 palete no estoque da rua. Aumente os paletes abaixo se quiser duplicar."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("caixa_paletes_preview"),
                )
            }
        }

        if (ruaFixaId.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "RUA DE DESTINO",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ruasDisponiveis.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Nenhuma rua cadastrada ainda. Crie uma rua para armazenar caixas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (onSolicitarCriarRua != null) {
                                OutlinedButton(
                                    onClick = onSolicitarCriarRua,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("criar_primeira_rua_atalho"),
                                ) {
                                    Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Criar primeira rua")
                                }
                            }
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ruasDisponiveis.forEach { resumo ->
                            FilterChip(
                                selected = selectedRuaId == resumo.rua.id,
                                onClick = {
                                    selectedRuaId = resumo.rua.id
                                    validationError = null
                                },
                                label = {
                                    Text(
                                        text = resumo.rua.nome,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_rua_${resumo.rua.id}"),
                            )
                        }
                    }
                }
            }
        }

        // SKU
        OutlinedTextField(
            value = sku,
            onValueChange = { value ->
                val limited = value.uppercase().take(TurnoLogLimits.MAX_SKU_LENGTH)
                if (limited != sku) {
                    sku = limited
                    selectedProdutoId = ""
                }
                showSkuSuggestions = limited.isNotBlank()
                showDescSuggestions = false
                validationError = null
            },
            label = { Text("SKU / Referência da Caixa") },
            placeholder = { Text("Digite ou selecione o SKU") },
            supportingText = { Text("${sku.length}/${TurnoLogLimits.MAX_SKU_LENGTH}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_caixa_sku"),
        )

        AnimatedVisibility(visible = sugestoesPorSku.isNotEmpty()) {
            SugestoesCatalogoCard(
                sugestoes = sugestoesPorSku,
                onSelecionar = { produto ->
                    sku = produto.sku.take(TurnoLogLimits.MAX_SKU_LENGTH)
                    descricao = produto.nomeItem.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
                    selectedProdutoId = produto.id
                    showSkuSuggestions = false
                    showDescSuggestions = false
                    validationError = null
                },
            )
        }

        // Descrição
        OutlinedTextField(
            value = descricao,
            onValueChange = { value ->
                val limited = value.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
                if (limited != descricao) {
                    descricao = limited
                    selectedProdutoId = ""
                }
                showDescSuggestions = limited.isNotBlank()
                showSkuSuggestions = false
                validationError = null
            },
            label = { Text("Descrição") },
            placeholder = { Text("Digite ou selecione o nome do produto/caixa") },
            supportingText = { Text("${descricao.length}/${TurnoLogLimits.MAX_DESCRICAO_LENGTH}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_caixa_descricao"),
        )

        AnimatedVisibility(visible = sugestoesPorDescricao.isNotEmpty()) {
            SugestoesCatalogoCard(
                sugestoes = sugestoesPorDescricao,
                onSelecionar = { produto ->
                    sku = produto.sku.take(TurnoLogLimits.MAX_SKU_LENGTH)
                    descricao = produto.nomeItem.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
                    selectedProdutoId = produto.id
                    showDescSuggestions = false
                    showSkuSuggestions = false
                    validationError = null
                },
            )
        }

        // Quantidade por palete
        OutlinedTextField(
            value = quantidadeText,
            onValueChange = { input ->
                quantidadeText = input.filter { it.isDigit() }.take(9)
                validationError = null
            },
            label = {
                Text(if (isEditing) "Quantidade (un)" else "Quantidade por palete (un)")
            },
            placeholder = { Text("Ex.: 500") },
            supportingText = {
                val infoText = if (!isEditing && parsedPaletesPreview > 1L && parsedQuantidade != null && parsedQuantidade > 0L) {
                    "$parsedPaletesPreview paletes • Total: ${formatCount(parsedQuantidade * parsedPaletesPreview)} un"
                } else {
                    "1 palete • Máx.: 10.000.000"
                }
                Text(infoText)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_caixa_quantidade"),
        )

        if (!isEditing) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = quantidadePaletesText,
                    onValueChange = { input ->
                        quantidadePaletesText = input.filter { it.isDigit() }.take(2)
                        validationError = null
                    },
                    label = { Text("Quantidade de paletes") },
                    placeholder = { Text("1") },
                    supportingText = {
                        val hint = if (parsedPaletesPreview > 1L) {
                            "Vai duplicar em $parsedPaletesPreview paletes no registro"
                        } else {
                            "1 = entrada única • Máx.: ${TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS}"
                        }
                        Text(hint)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_caixa_paletes"),
                )
                FilledTonalIconButton(
                    onClick = {
                        val current = quantidadePaletesText.toIntOrNull() ?: 1
                        quantidadePaletesText = (current - 1).coerceAtLeast(1).toString()
                        validationError = null
                    },
                    enabled = (quantidadePaletesText.toIntOrNull() ?: 1) > 1,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(48.dp)
                        .testTag("diminuir_paletes_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Diminuir quantidade de paletes",
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        val current = quantidadePaletesText.toIntOrNull() ?: 0
                        quantidadePaletesText = (current + 1)
                            .coerceAtMost(TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS)
                            .toString()
                        validationError = null
                    },
                    enabled = (quantidadePaletesText.toIntOrNull() ?: 0) < TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(48.dp)
                        .testTag("aumentar_paletes_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Aumentar quantidade de paletes",
                    )
                }
            }
        }

        // Lote (opcional)
        OutlinedTextField(
            value = lote,
            onValueChange = { value ->
                lote = value.uppercase().take(TurnoLogLimits.MAX_LOTE_LENGTH)
                showSkuSuggestions = false
                showDescSuggestions = false
                validationError = null
            },
            label = { Text("Lote (opcional)") },
            placeholder = { Text("Ex.: L06-337") },
            supportingText = { Text("${lote.length}/${TurnoLogLimits.MAX_LOTE_LENGTH}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_caixa_lote"),
        )

        // Observação (opcional)
        OutlinedTextField(
            value = observacao,
            onValueChange = { value ->
                observacao = value.take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH)
                validationError = null
            },
            label = { Text("Observação (opcional)") },
            placeholder = { Text("Ex.: Posição fundo da rua") },
            supportingText = { Text("${observacao.length}/${TurnoLogLimits.MAX_OBSERVACAO_LENGTH}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_caixa_observacao"),
        )

        val displayError = validationError ?: serverError
        if (displayError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = {
                val resolvedRuaId = (ruaFixaId?.takeIf { it.isNotBlank() } ?: selectedRuaId).trim()
                val trimmedSku = sku.trim()
                val trimmedDesc = descricao.trim()
                val trimmedLote = lote.trim()
                val trimmedObs = observacao.trim()
                val qtd = quantidadeText.toLongOrNull()
                val paletes = if (isEditing) {
                    caixaParaEditar?.numeroPaletes?.coerceAtLeast(1L) ?: 1L
                } else {
                    quantidadePaletesText.toLongOrNull()
                }

                val resolvedCat = resolverCategoriaDoProduto(
                    sku = trimmedSku,
                    produtoId = selectedProdutoId,
                    catalogoProdutos = catalogoProdutos,
                    categorias = categoriasDisponiveis,
                )
                val produtoEncontrado = if (selectedProdutoId.isNotBlank()) {
                    catalogoProdutos.firstOrNull { it.id == selectedProdutoId }
                } else {
                    catalogoProdutos.firstOrNull { it.sku.equals(trimmedSku, ignoreCase = true) }
                }
                val isCatCaixa = resolvedCat?.contaEstoqueCaixas == true ||
                    resolvedCat?.nome?.lowercase()?.contains("caixa") == true
                val isProdutoNaoCaixa = (produtoEncontrado != null && !isCatCaixa) ||
                    (resolvedCat != null && !isCatCaixa)

                when {
                    resolvedRuaId.isBlank() ->
                        validationError = "Selecione a rua de destino."
                    trimmedSku.isBlank() ->
                        validationError = "Informe o SKU da caixa."
                    trimmedSku.length > TurnoLogLimits.MAX_SKU_LENGTH ->
                        validationError = "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
                    trimmedDesc.isBlank() ->
                        validationError = "Informe a descrição da caixa."
                    trimmedDesc.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ->
                        validationError = "A descrição deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
                    isProdutoNaoCaixa ->
                        validationError = "Apenas produtos da categoria Caixas podem ser lançados na aba Caixas."
                    trimmedLote.length > TurnoLogLimits.MAX_LOTE_LENGTH ->
                        validationError = "O lote deve ter no máximo ${TurnoLogLimits.MAX_LOTE_LENGTH} caracteres."
                    qtd == null || qtd < TurnoLogLimits.MIN_QUANTIDADE ->
                        validationError = "A quantidade deve ser maior que zero."
                    qtd > TurnoLogLimits.MAX_QUANTIDADE ->
                        validationError = "A quantidade máxima permitida é 10.000.000."
                    paletes == null || paletes < 1L ->
                        validationError = "Informe pelo menos 1 palete."
                    !isEditing && paletes > TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS ->
                        validationError = "Máximo de ${TurnoLogLimits.MAX_PALETES_POR_LANCAMENTO_CAIXAS} paletes por lançamento."
                    trimmedObs.length > TurnoLogLimits.MAX_OBSERVACAO_LENGTH ->
                        validationError = "A observação deve ter no máximo ${TurnoLogLimits.MAX_OBSERVACAO_LENGTH} caracteres."
                    else -> onSubmit(
                        resolvedRuaId,
                        trimmedSku,
                        trimmedDesc,
                        trimmedLote,
                        qtd,
                        paletes,
                        selectedProdutoId,
                        trimmedObs,
                    )
                }
            },
            enabled = !isSubmitting && !(ruaFixaId.isNullOrBlank() && ruasDisponiveis.isEmpty()),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("salvar_caixa_button"),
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
                val buttonLabel = when {
                    isEditing -> "SALVAR ALTERAÇÕES"
                    parsedPaletesPreview > 1L -> "SALVAR $parsedPaletesPreview PALETES"
                    else -> "SALVAR 1 PALETE"
                }
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
