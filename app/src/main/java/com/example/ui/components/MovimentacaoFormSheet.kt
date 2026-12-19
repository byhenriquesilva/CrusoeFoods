package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoriaItem
import com.example.data.model.DestinoSaida
import com.example.data.model.Movimentacao
import com.example.data.model.PalletDetails
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.SetorCadastrado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.filtrarSugestoesProdutos
import com.example.data.model.formatarNomesCategoriasPermitidas
import com.example.data.model.isItemCategoriaCaixa
import com.example.data.model.normalizarTextoBusca
import com.example.data.model.resolverCategoriaDoProduto
import com.example.data.model.resolverCategoriasPermitidasDoSetor
import com.example.data.model.validarProdutoNoSetor
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MovimentacaoFormSheet(
    tipo: TipoMovimentacao,
    catalogoProdutos: List<ProdutoCatalogo>,
    lotesExistentes: List<String>,
    movimentacaoParaEditar: Movimentacao? = null,
    scannedDraft: Movimentacao? = null,
    isAlreadySaved: Boolean = false,
    estoqueCaixasPorSku: Map<String, Long> = emptyMap(),
    ruasDisponiveis: List<RuaEstoqueResumo> = emptyList(),
    preferredRuaId: String? = null,
    onPreferredRuaIdChange: (String?) -> Unit = {},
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
        palletDetails: PalletDetails,
    ) -> Unit,
    setorDoRegistro: String = "",
    setoresCadastrados: List<SetorCadastrado> = emptyList(),
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
    onDestinoSaidaChange: (DestinoSaida) -> Unit = {},
    observacao: String = "",
    onObservacaoChange: (String) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        MovimentacaoFormBody(
            tipo = tipo,
            catalogoProdutos = catalogoProdutos,
            lotesExistentes = lotesExistentes,
            movimentacaoParaEditar = movimentacaoParaEditar,
            scannedDraft = scannedDraft,
            isAlreadySaved = isAlreadySaved,
            estoqueCaixasPorSku = estoqueCaixasPorSku,
            ruasDisponiveis = ruasDisponiveis,
            preferredRuaId = preferredRuaId,
            onPreferredRuaIdChange = onPreferredRuaIdChange,
            isSubmitting = isSubmitting,
            serverError = serverError,
            onDismiss = onDismiss,
            onSubmit = onSubmit,
            setorDoRegistro = setorDoRegistro,
            setoresCadastrados = setoresCadastrados,
            categoriasDisponiveis = categoriasDisponiveis,
            destinoSaida = destinoSaida,
            onDestinoSaidaChange = onDestinoSaidaChange,
            observacao = observacao,
            onObservacaoChange = onObservacaoChange,
        )
    }
}

private data class PendingMovimentacaoConfirmacao(
    val sku: String,
    val descricao: String,
    val lote: String,
    val quantidade: Long,
    val paletes: Long,
    val produtoId: String,
    val palletDetails: PalletDetails,
    val disponivelEstoque: Long,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovimentacaoFormBody(
    tipo: TipoMovimentacao,
    catalogoProdutos: List<ProdutoCatalogo>,
    lotesExistentes: List<String>,
    movimentacaoParaEditar: Movimentacao? = null,
    scannedDraft: Movimentacao? = null,
    isAlreadySaved: Boolean = false,
    estoqueCaixasPorSku: Map<String, Long> = emptyMap(),
    ruasDisponiveis: List<RuaEstoqueResumo> = emptyList(),
    preferredRuaId: String? = null,
    onPreferredRuaIdChange: (String?) -> Unit = {},
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit = {},
    onSubmit: (
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        paletes: Long,
        produtoId: String,
        palletDetails: PalletDetails,
    ) -> Unit,
    modifier: Modifier = Modifier,
    setorDoRegistro: String = "",
    setoresCadastrados: List<SetorCadastrado> = emptyList(),
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    destinoSaida: DestinoSaida = DestinoSaida.PRODUCAO,
    onDestinoSaidaChange: (DestinoSaida) -> Unit = {},
    observacao: String = "",
    onObservacaoChange: (String) -> Unit = {},
) {
    val isEditing = movimentacaoParaEditar != null
    val initialSource = movimentacaoParaEditar ?: scannedDraft

    var sku by remember(initialSource) {
        mutableStateOf(initialSource?.sku.orEmpty())
    }
    var descricao by remember(initialSource) {
        mutableStateOf(initialSource?.descricao.orEmpty())
    }
    var lote by remember(initialSource) {
        mutableStateOf(initialSource?.lote.orEmpty())
    }
    var quantidadeText by remember(initialSource) {
        mutableStateOf(
            initialSource?.quantidade?.takeIf { it > 0L }?.toString().orEmpty()
        )
    }
    var selectedProdutoId by remember(initialSource) {
        mutableStateOf(initialSource?.produtoId.orEmpty())
    }

    var materiaPrima by remember(initialSource) {
        mutableStateOf(initialSource?.materiaPrima.orEmpty())
    }
    var numeroPrensa by remember(initialSource) {
        mutableStateOf(
            initialSource?.numeroPrensa?.takeIf { it.isNotBlank() }
                ?: TurnoLogDefaults.DEFAULT_NUMERO_PRENSA
        )
    }
    var numeroOrdem by remember(initialSource) {
        mutableStateOf(initialSource?.numeroOrdem.orEmpty())
    }
    var dataFabricacao by remember(initialSource) {
        mutableStateOf(initialSource?.dataFabricacao.orEmpty())
    }
    var horaCriacao by remember(initialSource) {
        mutableStateOf(initialSource?.horaCriacao.orEmpty())
    }
    var paleteMp by remember(initialSource) {
        mutableStateOf(initialSource?.paleteMp.orEmpty())
    }
    var sscc by remember(initialSource) {
        mutableStateOf(initialSource?.sscc.orEmpty())
    }
    var codigoBarras by remember(initialSource) {
        mutableStateOf(initialSource?.codigoBarras.orEmpty())
    }

    val hasExtraSheetDetails = initialSource != null && (
        initialSource.materiaPrima.isNotBlank() ||
            initialSource.numeroPrensa.isNotBlank() ||
            initialSource.dataFabricacao.isNotBlank() ||
            initialSource.horaCriacao.isNotBlank() ||
            initialSource.paleteMp.isNotBlank() ||
            initialSource.sscc.isNotBlank() ||
            initialSource.codigoBarras.isNotBlank()
        )
    var showPalletExtraFields by remember(initialSource) {
        mutableStateOf(hasExtraSheetDetails || scannedDraft != null)
    }
    var showSkuSuggestions by remember { mutableStateOf(false) }
    var showDescSuggestions by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pendingSemEstoqueConfirm by remember { mutableStateOf<PendingMovimentacaoConfirmacao?>(null) }
    var ruaRetornoTouchedByUser by remember(initialSource) { mutableStateOf(isEditing) }

    val permitidasSetor = remember(setorDoRegistro, setoresCadastrados) {
        resolverCategoriasPermitidasDoSetor(setorDoRegistro, setoresCadastrados)
    }
    val isDespaletizacao = remember(setorDoRegistro) {
        setorDoRegistro.isBlank() || normalizarTextoBusca(setorDoRegistro) == "despaletizacao"
    }

    val sugestoesPorSku = remember(
        catalogoProdutos,
        sku,
        showSkuSuggestions,
        setorDoRegistro,
        setoresCadastrados,
        categoriasDisponiveis,
        estoqueCaixasPorSku,
    ) {
        if (!showSkuSuggestions) emptyList()
        else filtrarSugestoesProdutos(catalogoProdutos, sku, porSku = true, limit = 12)
            .filter { prod ->
                validarProdutoNoSetor(
                    setor = setorDoRegistro,
                    sku = prod.sku,
                    produtoId = prod.id,
                    setoresCadastrados = setoresCadastrados,
                    catalogoProdutos = catalogoProdutos,
                    categorias = categoriasDisponiveis,
                    estoqueCaixasPorSku = estoqueCaixasPorSku,
                ) == null
            }
            .take(6)
    }

    val sugestoesPorDescricao = remember(
        catalogoProdutos,
        descricao,
        showDescSuggestions,
        setorDoRegistro,
        setoresCadastrados,
        categoriasDisponiveis,
        estoqueCaixasPorSku,
    ) {
        if (!showDescSuggestions) emptyList()
        else filtrarSugestoesProdutos(catalogoProdutos, descricao, porSku = false, limit = 12)
            .filter { prod ->
                validarProdutoNoSetor(
                    setor = setorDoRegistro,
                    sku = prod.sku,
                    produtoId = prod.id,
                    setoresCadastrados = setoresCadastrados,
                    catalogoProdutos = catalogoProdutos,
                    categorias = categoriasDisponiveis,
                    estoqueCaixasPorSku = estoqueCaixasPorSku,
                ) == null
            }
            .take(6)
    }

    pendingSemEstoqueConfirm?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingSemEstoqueConfirm = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Estoque insuficiente na aba Caixas") },
            text = {
                val msg = if (pending.disponivelEstoque <= 0L) {
                    "Não há estoque disponível para o SKU ${pending.sku} na aba Caixas (disponível: 0 un). Deseja lançar a saída de ${formatCount(pending.quantidade)} un mesmo assim?"
                } else {
                    "O estoque do SKU ${pending.sku} na aba Caixas tem ${formatCount(pending.disponivelEstoque)} un, menor que ${formatCount(pending.quantidade)} un solicitadas. Apenas o disponível será baixado. Deseja lançar mesmo assim?"
                }
                Text(msg)
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSemEstoqueConfirm = null
                        onSubmit(
                            pending.sku,
                            pending.descricao,
                            pending.lote,
                            pending.quantidade,
                            pending.paletes,
                            pending.produtoId,
                            pending.palletDetails,
                        )
                    },
                    modifier = Modifier.testTag("confirmar_lancar_sem_estoque_button"),
                ) {
                    Text("Lançar mesmo assim")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingSemEstoqueConfirm = null },
                    modifier = Modifier.testTag("cancelar_lancar_sem_estoque_button"),
                ) {
                    Text("Cancelar")
                }
            },
            modifier = Modifier.testTag("confirmar_saida_sem_estoque_dialog"),
        )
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
                    isEditing -> "Editar Lançamento (${tipo.tabLabel})"
                    tipo == TipoMovimentacao.SAIDA -> "Novo Lançamento — Saída"
                    else -> "Novo Lançamento — Retorno"
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (setorDoRegistro.isNotBlank() && permitidasSetor.isNotEmpty()) {
                val permitidasText = formatarNomesCategoriasPermitidas(permitidasSetor, categoriasDisponiveis)
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setor_categorias_permitidas_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Setor $setorDoRegistro • aceita: $permitidasText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            // 1. SKU / REFERENCIA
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
                label = { Text("SKU / Referência") },
                placeholder = { Text("Digite ou selecione o SKU") },
                supportingText = { Text("${sku.length}/${TurnoLogLimits.MAX_SKU_LENGTH}") },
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
                        sku = produto.sku.take(TurnoLogLimits.MAX_SKU_LENGTH)
                        descricao = produto.nomeItem.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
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
                    val limited = value.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
                    if (limited != descricao) {
                        descricao = limited
                        selectedProdutoId = ""
                    }
                    showDescSuggestions = limited.isNotBlank()
                    showSkuSuggestions = false
                    validationError = null
                },
                label = { Text("DESCRIÇÃO") },
                placeholder = { Text("Digite ou selecione o nome do produto") },
                supportingText = { Text("${descricao.length}/${TurnoLogLimits.MAX_DESCRICAO_LENGTH}") },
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
                        sku = produto.sku.take(TurnoLogLimits.MAX_SKU_LENGTH)
                        descricao = produto.nomeItem.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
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
                    lote = value.uppercase().take(TurnoLogLimits.MAX_LOTE_LENGTH)
                    showSkuSuggestions = false
                    showDescSuggestions = false
                    validationError = null
                },
                label = { Text("LOTE (OPCIONAL)") },
                placeholder = { Text("Opcional — digite se o item tiver lote") },
                supportingText = { Text("${lote.length}/${TurnoLogLimits.MAX_LOTE_LENGTH}") },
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
                                lote = existingLot.take(TurnoLogLimits.MAX_LOTE_LENGTH)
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
                    quantidadeText = input.filter { it.isDigit() }.take(9)
                    validationError = null
                },
                label = { Text("QUANTIDADE REGISTRADA") },
                placeholder = { Text("Informe a quantidade") },
                supportingText = { Text("Máx.: 10.000.000") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_quantidade"),
            )

            if (tipo == TipoMovimentacao.SAIDA && !isAlreadySaved) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "DESTINO DA SAÍDA",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DestinoSaida.entries.forEach { destino ->
                            FilterChip(
                                selected = destinoSaida == destino,
                                onClick = { onDestinoSaidaChange(destino) },
                                label = { Text(destino.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_destino_${destino.code.lowercase()}"),
                            )
                        }
                    }
                }
            }

            val skuNormalizado = sku.trim().uppercase()
            val resolvedCategoria = remember(sku, selectedProdutoId, catalogoProdutos, categoriasDisponiveis) {
                resolverCategoriaDoProduto(
                    sku = sku,
                    produtoId = selectedProdutoId,
                    catalogoProdutos = catalogoProdutos,
                    categorias = categoriasDisponiveis,
                )
            }
            val isCaixaItem = remember(
                sku,
                selectedProdutoId,
                catalogoProdutos,
                categoriasDisponiveis,
                estoqueCaixasPorSku,
            ) {
                isItemCategoriaCaixa(
                    sku = sku,
                    produtoId = selectedProdutoId,
                    catalogoProdutos = catalogoProdutos,
                    categorias = categoriasDisponiveis,
                    estoqueCaixasPorSku = estoqueCaixasPorSku,
                )
            }
            val disponivelEstoque = estoqueCaixasPorSku[skuNormalizado] ?: 0L
            val disponivelParaEsteLancamento = disponivelEstoque + if (
                isEditing &&
                tipo == TipoMovimentacao.SAIDA &&
                movimentacaoParaEditar?.sku?.trim().equals(skuNormalizado, ignoreCase = true)
            ) {
                movimentacaoParaEditar?.estoqueBaixadoQtd ?: 0L
            } else {
                0L
            }
            val qtdDigitada = quantidadeText.toLongOrNull()

            val ruasComSku = remember(ruasDisponiveis, skuNormalizado) {
                if (skuNormalizado.isBlank()) {
                    emptyList()
                } else {
                    ruasDisponiveis.mapNotNull { resumo ->
                        val qtdRua = resumo.caixas
                            .filter { it.quantidade > 0L && it.sku.trim().uppercase() == skuNormalizado }
                            .sumOf { it.quantidade }
                        if (qtdRua > 0L) resumo to qtdRua else null
                    }
                }
            }
            val ruasRetornoComQtdSku = remember(ruasDisponiveis, skuNormalizado) {
                ruasDisponiveis.map { resumo ->
                    val qtdRua = if (skuNormalizado.isBlank()) {
                        0L
                    } else {
                        resumo.caixas
                            .filter { it.quantidade > 0L && it.sku.trim().uppercase() == skuNormalizado }
                            .sumOf { it.quantidade }
                    }
                    resumo to qtdRua
                }
            }
            val defaultRuaRetornoId = remember(ruasRetornoComQtdSku) {
                ruasRetornoComQtdSku.firstOrNull { it.second > 0L }?.first?.rua?.id
            }

            LaunchedEffect(tipo, skuNormalizado, isCaixaItem, isAlreadySaved, ruasComSku) {
                if (tipo == TipoMovimentacao.SAIDA && !isAlreadySaved && isCaixaItem && ruasComSku.isNotEmpty()) {
                    val atualValida = !preferredRuaId.isNullOrBlank() &&
                        ruasComSku.any { it.first.rua.id == preferredRuaId }
                    if (!atualValida) {
                        onPreferredRuaIdChange(ruasComSku.first().first.rua.id)
                    }
                }
            }

            LaunchedEffect(
                tipo,
                skuNormalizado,
                isCaixaItem,
                isAlreadySaved,
                defaultRuaRetornoId,
                ruaRetornoTouchedByUser,
            ) {
                if (tipo == TipoMovimentacao.RETORNO &&
                    !isAlreadySaved &&
                    isCaixaItem &&
                    !ruaRetornoTouchedByUser
                ) {
                    val target = defaultRuaRetornoId ?: ""
                    if (preferredRuaId != target) {
                        onPreferredRuaIdChange(target)
                    }
                }
            }

            if (tipo == TipoMovimentacao.SAIDA &&
                !isAlreadySaved &&
                skuNormalizado.isNotBlank() &&
                isCaixaItem
            ) {
                val faltaEstoque = disponivelParaEsteLancamento <= 0L ||
                    (qtdDigitada != null && qtdDigitada > disponivelParaEsteLancamento)
                Surface(
                    color = if (faltaEstoque) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (faltaEstoque) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("estoque_caixas_info_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (faltaEstoque) Icons.Filled.WarningAmber else Icons.Outlined.Info,
                                contentDescription = null,
                                tint = if (faltaEstoque) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = when {
                                    disponivelParaEsteLancamento <= 0L ->
                                        "Atenção: não há estoque deste SKU na aba Caixas (disponível: 0 un)."
                                    qtdDigitada != null && qtdDigitada > disponivelParaEsteLancamento ->
                                        "Atenção: estoque em Caixas insuficiente (${formatCount(disponivelParaEsteLancamento)} un disponível para ${formatCount(qtdDigitada)} un)."
                                    else ->
                                        "Estoque em Caixas: ${formatCount(disponivelParaEsteLancamento)} un disponível • selecione a rua de retirada"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (faltaEstoque) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }

                        if (ruasComSku.isNotEmpty()) {
                            Text(
                                text = "De qual rua retirar este palete?",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val selectedSaidaId = if (!preferredRuaId.isNullOrBlank() &&
                                    ruasComSku.any { it.first.rua.id == preferredRuaId }
                                ) {
                                    preferredRuaId
                                } else {
                                    ruasComSku.first().first.rua.id
                                }
                                ruasComSku.forEach { (resumo, qtdRua) ->
                                    FilterChip(
                                        selected = selectedSaidaId == resumo.rua.id,
                                        onClick = { onPreferredRuaIdChange(resumo.rua.id) },
                                        label = {
                                            Text("${resumo.rua.nome} (${formatCount(qtdRua)} un)")
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("chip_rua_baixa_${resumo.rua.id}"),
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (tipo == TipoMovimentacao.RETORNO &&
                !isAlreadySaved &&
                ((isCaixaItem && ruasDisponiveis.isNotEmpty()) ||
                    (isEditing && !preferredRuaId.isNullOrBlank() && resolvedCategoria?.contaEstoqueCaixas != false))
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("retorno_caixas_rua_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Para qual rua esta caixa voltou?",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = "Ao selecionar uma rua, a quantidade será adicionada de volta ao estoque de Caixas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val naoDevolverSelecionado = preferredRuaId.isNullOrBlank()
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = naoDevolverSelecionado,
                                onClick = {
                                    ruaRetornoTouchedByUser = true
                                    onPreferredRuaIdChange("")
                                },
                                label = { Text("Não devolver ao estoque") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_rua_retorno_nenhuma"),
                            )
                            ruasRetornoComQtdSku.forEach { (resumo, qtdSkuNaRua) ->
                                val chipText = if (qtdSkuNaRua > 0L) {
                                    "${resumo.rua.nome} (${formatCount(qtdSkuNaRua)} un)"
                                } else {
                                    resumo.rua.nome
                                }
                                FilterChip(
                                    selected = preferredRuaId == resumo.rua.id,
                                    onClick = {
                                        ruaRetornoTouchedByUser = true
                                        onPreferredRuaIdChange(resumo.rua.id)
                                    },
                                    label = { Text(chipText) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chip_rua_retorno_${resumo.rua.id}"),
                                )
                            }
                        }

                        AnimatedVisibility(visible = naoDevolverSelecionado) {
                            OutlinedTextField(
                                value = observacao,
                                onValueChange = { value ->
                                    onObservacaoChange(value.take(TurnoLogLimits.MAX_OBSERVACAO_LENGTH))
                                    validationError = null
                                },
                                label = { Text("Observação (opcional)") },
                                placeholder = { Text("Ex.: Motivo por não devolver ao estoque") },
                                supportingText = {
                                    Text("${observacao.length}/${TurnoLogLimits.MAX_OBSERVACAO_LENGTH}")
                                },
                                singleLine = false,
                                maxLines = 3,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_observacao_retorno"),
                            )
                        }
                    }
                }
            }

            if (isDespaletizacao) {
            // 5. Nº DE ORDEM (OPCIONAL)
            OutlinedTextField(
                value = numeroOrdem,
                onValueChange = { value ->
                    numeroOrdem = value.filter { it.isDigit() }.take(TurnoLogLimits.MAX_NUMERO_ORDEM_LENGTH)
                    validationError = null
                },
                label = { Text("Nº DE ORDEM (OPCIONAL)") },
                placeholder = { Text("Opcional — ex.: 18") },
                supportingText = { Text("${numeroOrdem.length}/${TurnoLogLimits.MAX_NUMERO_ORDEM_LENGTH}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_numero_ordem"),
            )

            // 6. DADOS COMPLETOS DA FOLHA DE PALETE (EXPANSÍVEL)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPalletExtraFields = !showPalletExtraFields }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("toggle_dados_palete_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Dados da folha do palete (opcional)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Icon(
                            imageVector = if (showPalletExtraFields) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showPalletExtraFields) "Ocultar dados do palete" else "Mostrar dados do palete",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = showPalletExtraFields) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                            OutlinedTextField(
                                value = materiaPrima,
                                onValueChange = {
                                    materiaPrima = it.uppercase().take(TurnoLogLimits.MAX_MATERIA_PRIMA_LENGTH)
                                },
                                label = { Text("MP (Matéria-prima)") },
                                placeholder = { Text("Ex.: LI607221") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_materia_prima"),
                            )

                            OutlinedTextField(
                                value = numeroPrensa,
                                onValueChange = {
                                    numeroPrensa = it.take(TurnoLogLimits.MAX_NUMERO_PRENSA_LENGTH)
                                },
                                label = { Text("Nº Prensa") },
                                placeholder = { Text("Ex.: 01") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_numero_prensa"),
                            )

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                if (maxWidth < 360.dp) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = dataFabricacao,
                                            onValueChange = {
                                                dataFabricacao = it.take(TurnoLogLimits.MAX_DATA_FABRICACAO_LENGTH)
                                            },
                                            label = { Text("Data Fabricação") },
                                            placeholder = { Text("Ex.: 29.09.2026") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("input_data_fabricacao"),
                                        )
                                        OutlinedTextField(
                                            value = horaCriacao,
                                            onValueChange = {
                                                horaCriacao = it.take(TurnoLogLimits.MAX_HORA_CRIACAO_LENGTH)
                                            },
                                            label = { Text("Hora Criação") },
                                            placeholder = { Text("Ex.: 18:38:10") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("input_hora_criacao"),
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = dataFabricacao,
                                            onValueChange = {
                                                dataFabricacao = it.take(TurnoLogLimits.MAX_DATA_FABRICACAO_LENGTH)
                                            },
                                            label = { Text("Data Fabricação") },
                                            placeholder = { Text("Ex.: 29.09.2026") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("input_data_fabricacao"),
                                        )
                                        OutlinedTextField(
                                            value = horaCriacao,
                                            onValueChange = {
                                                horaCriacao = it.take(TurnoLogLimits.MAX_HORA_CRIACAO_LENGTH)
                                            },
                                            label = { Text("Hora Criação") },
                                            placeholder = { Text("Ex.: 18:38:10") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("input_hora_criacao"),
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = paleteMp,
                                onValueChange = {
                                    paleteMp = it.uppercase().take(TurnoLogLimits.MAX_PALETE_MP_LENGTH)
                                },
                                label = { Text("PAL. MP") },
                                placeholder = { Text("Ex.: 2603380-2642546-003") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_palete_mp"),
                            )

                            OutlinedTextField(
                                value = sscc,
                                onValueChange = {
                                    sscc = it.take(TurnoLogLimits.MAX_SSCC_LENGTH)
                                },
                                label = { Text("SSCC") },
                                placeholder = { Text("Ex.: 378989431633758378") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_sscc"),
                            )

                            OutlinedTextField(
                                value = codigoBarras,
                                onValueChange = {
                                    codigoBarras = it.take(TurnoLogLimits.MAX_CODIGO_BARRAS_LENGTH)
                                },
                                label = { Text("Código de Barras") },
                                placeholder = { Text("Ex.: (00)378989431633758378") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_codigo_barras"),
                            )
                        }
                    }
                }
            }
            }

            val displayError = if (isAlreadySaved) null else (validationError ?: serverError)
            if (isAlreadySaved) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Este palete já está salvo neste registro.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else if (displayError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else if (scannedDraft != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Confira ou complete os campos em branco antes de salvar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 6. BOTÃO OK (JÁ SALVO) OU SALVAR LANÇAMENTO
            if (isAlreadySaved) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("ok_movimentacao_button"),
                ) {
                    Text(
                        text = "OK",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                Button(
                    onClick = {
                        val trimmedSku = sku.trim()
                        val trimmedDesc = descricao.trim()
                        val trimmedLote = lote.trim()
                        val qtd = quantidadeText.toLongOrNull()
                        val paletes = movimentacaoParaEditar?.numeroPaletes
                            ?.coerceIn(TurnoLogLimits.MIN_PALETES, TurnoLogLimits.MAX_PALETES)
                            ?.takeIf { it > 0L } ?: 1L
                        val palletDetails = PalletDetails(
                            materiaPrima = materiaPrima,
                            numeroPrensa = numeroPrensa,
                            numeroOrdem = numeroOrdem,
                            dataFabricacao = dataFabricacao,
                            horaCriacao = horaCriacao,
                            paleteMp = paleteMp,
                            sscc = sscc,
                            codigoBarras = codigoBarras,
                        ).normalized()

                        val sectorViolation = validarProdutoNoSetor(
                            setor = setorDoRegistro,
                            sku = trimmedSku,
                            produtoId = selectedProdutoId,
                            setoresCadastrados = setoresCadastrados,
                            catalogoProdutos = catalogoProdutos,
                            categorias = categoriasDisponiveis,
                            estoqueCaixasPorSku = estoqueCaixasPorSku,
                        )

                        when {
                            trimmedSku.isBlank() -> validationError = "Informe o SKU do material."
                            trimmedSku.length > TurnoLogLimits.MAX_SKU_LENGTH ->
                                validationError = "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
                            trimmedDesc.isBlank() -> validationError = "Informe a descrição do material."
                            trimmedDesc.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ->
                                validationError = "A descrição deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
                            trimmedLote.length > TurnoLogLimits.MAX_LOTE_LENGTH ->
                                validationError = "O lote deve ter no máximo ${TurnoLogLimits.MAX_LOTE_LENGTH} caracteres."
                            qtd == null || qtd < TurnoLogLimits.MIN_QUANTIDADE ->
                                validationError = "A quantidade deve ser maior que zero."
                            qtd > TurnoLogLimits.MAX_QUANTIDADE ->
                                validationError = "A quantidade máxima permitida é 10.000.000."
                            numeroOrdem.trim().length > TurnoLogLimits.MAX_NUMERO_ORDEM_LENGTH ->
                                validationError = "O Nº de ordem deve ter no máximo ${TurnoLogLimits.MAX_NUMERO_ORDEM_LENGTH} caracteres."
                            sectorViolation != null ->
                                validationError = sectorViolation
                            tipo == TipoMovimentacao.SAIDA &&
                                isCaixaItem &&
                                (disponivelParaEsteLancamento <= 0L || qtd > disponivelParaEsteLancamento) -> {
                                pendingSemEstoqueConfirm = PendingMovimentacaoConfirmacao(
                                    sku = trimmedSku,
                                    descricao = trimmedDesc,
                                    lote = trimmedLote,
                                    quantidade = qtd,
                                    paletes = paletes,
                                    produtoId = selectedProdutoId,
                                    palletDetails = palletDetails,
                                    disponivelEstoque = disponivelParaEsteLancamento,
                                )
                            }
                            else -> {
                                if (tipo == TipoMovimentacao.SAIDA &&
                                    isCaixaItem &&
                                    ruasComSku.isNotEmpty() &&
                                    (preferredRuaId.isNullOrBlank() || ruasComSku.none { it.first.rua.id == preferredRuaId })
                                ) {
                                    onPreferredRuaIdChange(ruasComSku.first().first.rua.id)
                                }
                                onSubmit(
                                    trimmedSku,
                                    trimmedDesc,
                                    trimmedLote,
                                    qtd,
                                    paletes,
                                    selectedProdutoId,
                                    palletDetails,
                                )
                            }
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
fun SugestoesCatalogoCard(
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
                    verticalAlignment = Alignment.CenterVertically,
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
