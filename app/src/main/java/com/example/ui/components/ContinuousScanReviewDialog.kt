package com.example.ui.components

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.data.model.CategoriaItem
import com.example.data.model.DestinoSaida
import com.example.data.model.PalletDetails
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.SetorCadastrado
import com.example.data.model.TipoMovimentacao
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.isItemCategoriaCaixa
import com.example.data.model.validarProdutoNoSetor
import com.example.data.scanner.ContinuousScanItem
import com.example.data.scanner.ScanQueueStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContinuousScanReviewDialog(
    items: List<ContinuousScanItem>,
    catalogoProdutos: List<ProdutoCatalogo>,
    lotesExistentes: List<String>,
    isSubmitting: Boolean,
    actionError: String?,
    onNavigateBackToScanner: () -> Unit,
    onEditItem: (
        localId: String,
        sku: String,
        descricao: String,
        lote: String,
        quantidade: Long,
        paletes: Long,
        produtoId: String,
        palletDetails: PalletDetails,
    ) -> Unit,
    onDeleteItem: (localId: String) -> Unit,
    onConfirmAll: () -> Unit,
    onRetryItem: ((localId: String) -> Unit)? = null,
    useWindowDialog: Boolean = true,
    setorDoRegistro: String = "",
    setoresCadastrados: List<SetorCadastrado> = emptyList(),
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    ruasDisponiveis: List<RuaEstoqueResumo> = emptyList(),
    estoqueCaixasPorSku: Map<String, Long> = emptyMap(),
    onUpdateRetornoRua: (localId: String, ruaId: String) -> Unit = { _, _ -> },
    onUpdateDestinoSaida: (localId: String, destino: DestinoSaida) -> Unit = { _, _ -> },
    onUpdateObservacao: (localId: String, observacao: String) -> Unit = { _, _ -> },
) {
    var itemParaEditar by remember { mutableStateOf<ContinuousScanItem?>(null) }
    val semantic = LocalSemanticColors.current

    val analyzingCount = remember(items) { items.count { it.isAnalyzing } }
    val incompletosCount = remember(items) { items.count { !it.isAnalyzing && !it.isValidForSave } }
    val sectorErrorsById = remember(
        items,
        setorDoRegistro,
        setoresCadastrados,
        catalogoProdutos,
        categoriasDisponiveis,
        estoqueCaixasPorSku,
    ) {
        items.associate { item ->
            item.localId to if (item.isAnalyzing || setorDoRegistro.isBlank()) {
                null
            } else {
                validarProdutoNoSetor(
                    setor = setorDoRegistro,
                    sku = item.sku,
                    produtoId = item.produtoId,
                    setoresCadastrados = setoresCadastrados,
                    catalogoProdutos = catalogoProdutos,
                    categorias = categoriasDisponiveis,
                    estoqueCaixasPorSku = estoqueCaixasPorSku,
                )
            }
        }
    }
    val sectorBlockedCount = remember(sectorErrorsById) {
        sectorErrorsById.values.count { !it.isNullOrBlank() }
    }
    val totalUnidades = remember(items) { items.sumOf { it.quantidade.coerceAtLeast(0L) } }
    val totalPaletes = remember(items) { items.sumOf { it.numeroPaletes.coerceAtLeast(1L) } }
    val saidasCount = remember(items) { items.count { it.tipo == TipoMovimentacao.SAIDA } }
    val retornosCount = remember(items) { items.count { it.tipo == TipoMovimentacao.RETORNO } }

    val reviewContent: @Composable () -> Unit = {
        BackHandler(enabled = !isSubmitting) {
            if (itemParaEditar != null) {
                itemParaEditar = null
            } else {
                onNavigateBackToScanner()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Revisar Leituras",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val resumoSub = buildString {
                                append("${items.size} palete(s)")
                                if (analyzingCount > 0) {
                                    append(" • $analyzingCount analisando")
                                }
                                if (totalUnidades > 0L) {
                                    append(" • ${formatCount(totalUnidades)} un")
                                }
                                if (saidasCount > 0 && retornosCount > 0) {
                                    append(" ($saidasCount S / $retornosCount R)")
                                }
                            }
                            Text(
                                text = resumoSub,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { if (!isSubmitting) onNavigateBackToScanner() },
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("voltar_revisao_continua_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Voltar ao scanner",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${items.size} leitura(s) • ${formatCount(totalPaletes)} palete(s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatCount(totalUnidades)} un",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Button(
                            onClick = onConfirmAll,
                            enabled = items.isNotEmpty() &&
                                analyzingCount == 0 &&
                                incompletosCount == 0 &&
                                sectorBlockedCount == 0 &&
                                !isSubmitting,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("confirmar_todas_leituras_button"),
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Adicionando ao registro...")
                            } else if (analyzingCount > 0) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Aguardando análise ($analyzingCount)...",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Confirmar e Adicionar (${items.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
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
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter),
                ) {
                    if (!actionError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("revisao_continua_erro_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = actionError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    if (analyzingCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("revisao_continua_analisando_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "$analyzingCount folha(s) sendo lida(s) em segundo plano com alta precisão.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }

                    if (incompletosCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("revisao_continua_incompletos_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    text = "$incompletosCount leitura(s) precisam de revisão. Edite ou exclua antes de confirmar.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }

                    if (sectorBlockedCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("revisao_continua_setor_bloqueado_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = "$sectorBlockedCount item(ns) não são aceitos no setor \"$setorDoRegistro\". Exclua ou edite antes de confirmar.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.QrCodeScanner,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Text(
                                        text = "Nenhuma leitura na fila",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Volte ao scanner para ler novas folhas ou códigos SSCC.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    OutlinedButton(
                                        onClick = onNavigateBackToScanner,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("voltar_scanner_vazio_button"),
                                    ) {
                                        Text("Voltar ao scanner")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("continuo_review_list"),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { _, item -> item.localId },
                            ) { index, item ->
                                val itemAccent = if (item.tipo == TipoMovimentacao.SAIDA) {
                                    semantic.saidaAccent
                                } else {
                                    semantic.retornoAccent
                                }
                                val sectorError = sectorErrorsById[item.localId]
                                val isCaixaItem = isItemCategoriaCaixa(
                                    sku = item.sku,
                                    produtoId = item.produtoId,
                                    catalogoProdutos = catalogoProdutos,
                                    categorias = categoriasDisponiveis,
                                    estoqueCaixasPorSku = estoqueCaixasPorSku,
                                )
                                val disponivelCaixaSku = estoqueCaixasPorSku[item.sku.trim().uppercase()] ?: 0L
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = when {
                                            item.isAnalyzing -> MaterialTheme.colorScheme.primary
                                            !sectorError.isNullOrBlank() -> MaterialTheme.colorScheme.error
                                            item.isValidForSave -> MaterialTheme.colorScheme.outline
                                            else -> MaterialTheme.colorScheme.error
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("continuo_item_card_${item.localId}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Surface(
                                                    color = itemAccent.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(6.dp),
                                                ) {
                                                    Text(
                                                        text = if (item.tipo == TipoMovimentacao.SAIDA) "SAÍDA" else "RETORNO",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = itemAccent,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    )
                                                }
                                                if (item.matchedBySscc) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                                        shape = RoundedCornerShape(6.dp),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.QrCode2,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                modifier = Modifier.size(12.dp),
                                                            )
                                                            Text(
                                                                text = "Via SSCC",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            )
                                                        }
                                                    }
                                                }
                                                if (item.isAnalyzing) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.primaryContainer,
                                                        shape = RoundedCornerShape(6.dp),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        ) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(11.dp),
                                                                strokeWidth = 1.6.dp,
                                                                color = MaterialTheme.colorScheme.primary,
                                                            )
                                                            Text(
                                                                text = "Analisando em 2º plano...",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            )
                                                        }
                                                    }
                                                } else if (item.status == ScanQueueStatus.ERROR) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        shape = RoundedCornerShape(6.dp),
                                                    ) {
                                                        Text(
                                                            text = "Falha na leitura — revise ou tente novamente",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        )
                                                    }
                                                } else if (!item.isValidForSave) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        shape = RoundedCornerShape(6.dp),
                                                    ) {
                                                        Text(
                                                            text = "Incompleto — edite antes de salvar",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "#${index + 1}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        if (item.isAnalyzing) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.2.dp,
                                                    color = itemAccent,
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Lendo folha completa com alta precisão...",
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = "Extraindo SKU, descrição, lote, quantidade, nº de ordem e SSCC.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        } else {
                                            if (!item.analysisError.isNullOrBlank()) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Text(
                                                        text = item.analysisError,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = item.sku.ifBlank { "SKU não identificado" },
                                                        style = MaterialTheme.typography.titleMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        color = if (item.sku.isNotBlank()) {
                                                            MaterialTheme.colorScheme.onSurface
                                                        } else {
                                                            MaterialTheme.colorScheme.error
                                                        },
                                                    )
                                                    Text(
                                                        text = item.descricao.ifBlank { "Descrição ausente" },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = if (item.descricao.isNotBlank()) {
                                                            MaterialTheme.colorScheme.onSurface
                                                        } else {
                                                            MaterialTheme.colorScheme.error
                                                        },
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        text = "${formatCount(item.quantidade)} un",
                                                        style = MaterialTheme.typography.titleMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        color = if (item.quantidade > 0L) {
                                                            itemAccent
                                                        } else {
                                                            MaterialTheme.colorScheme.error
                                                        },
                                                    )
                                                    Text(
                                                        text = "${item.numeroPaletes} palete(s)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            val loteLabel = item.lote.ifBlank { "Sem lote" }
                                            Text(
                                                text = "Lote: $loteLabel",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            val prensaLabel = item.palletDetails.numeroPrensa
                                                .ifBlank { TurnoLogDefaults.DEFAULT_NUMERO_PRENSA }
                                            Text(
                                                text = "Prensa: $prensaLabel",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (item.palletDetails.numeroOrdem.isNotBlank()) {
                                                Text(
                                                    text = "Ordem: ${item.palletDetails.numeroOrdem}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (item.palletDetails.sscc.isNotBlank()) {
                                                Text(
                                                    text = "SSCC: ${item.palletDetails.sscc}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (item.palletDetails.materiaPrima.isNotBlank()) {
                                                Text(
                                                    text = "MP: ${item.palletDetails.materiaPrima}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }

                                        if (!sectorError.isNullOrBlank()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("continuo_erro_setor_${item.localId}"),
                                            ) {
                                                Text(
                                                    text = sectorError,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        } else if (!item.isAnalyzing &&
                                            isCaixaItem &&
                                            item.tipo == TipoMovimentacao.SAIDA &&
                                            (disponivelCaixaSku <= 0L || item.quantidade > disponivelCaixaSku)
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("continuo_aviso_estoque_${item.localId}"),
                                            ) {
                                                Text(
                                                    text = if (disponivelCaixaSku <= 0L) {
                                                        "Sem estoque deste SKU na aba Caixas (disponível: 0 un). A saída será salva mesmo assim."
                                                    } else {
                                                        "Estoque em Caixas insuficiente (${formatCount(disponivelCaixaSku)} un disponível). Apenas o disponível será baixado."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        } else if (!item.isAnalyzing &&
                                            isCaixaItem &&
                                            item.tipo == TipoMovimentacao.RETORNO &&
                                            ruasDisponiveis.isNotEmpty()
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "Para qual rua voltou?",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    FilterChip(
                                                        selected = item.retornoRuaId.isBlank(),
                                                        onClick = { onUpdateRetornoRua(item.localId, "") },
                                                        label = { Text("Não devolver") },
                                                        modifier = Modifier.testTag("continuo_retorno_rua_nenhuma_${item.localId}"),
                                                    )
                                                    ruasDisponiveis.forEach { resumo ->
                                                        val qtdMesmoSku = resumo.caixas
                                                            .filter {
                                                                it.quantidade > 0L &&
                                                                    it.sku.trim().equals(item.sku.trim(), ignoreCase = true)
                                                            }
                                                            .sumOf { it.quantidade }
                                                        val chipLabel = if (qtdMesmoSku > 0L) {
                                                            "${resumo.rua.nome} (${formatCount(qtdMesmoSku)} un)"
                                                        } else {
                                                            resumo.rua.nome
                                                        }
                                                        FilterChip(
                                                            selected = item.retornoRuaId == resumo.rua.id,
                                                            onClick = { onUpdateRetornoRua(item.localId, resumo.rua.id) },
                                                            label = { Text(chipLabel) },
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("continuo_retorno_rua_${item.localId}_${resumo.rua.id}"),
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (!item.isAnalyzing && item.tipo == TipoMovimentacao.SAIDA) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "Destino da saída:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    DestinoSaida.entries.forEach { destino ->
                                                        FilterChip(
                                                            selected = item.destinoSaida == destino,
                                                            onClick = { onUpdateDestinoSaida(item.localId, destino) },
                                                            label = { Text(destino.label) },
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("continuo_destino_${item.localId}_${destino.code.lowercase()}"),
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            TextButton(
                                                onClick = { onDeleteItem(item.localId) },
                                                enabled = !isSubmitting,
                                                colors = ButtonDefaults.textButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.error,
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("excluir_continuo_item_${item.localId}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Excluir")
                                            }
                                            if (item.status == ScanQueueStatus.ERROR && onRetryItem != null) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                OutlinedButton(
                                                    onClick = { onRetryItem(item.localId) },
                                                    enabled = !isSubmitting,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("tentar_novamente_continuo_item_${item.localId}"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Refresh,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Reanalisar")
                                                }
                                            }
                                            if (!item.isAnalyzing) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                OutlinedButton(
                                                    onClick = { itemParaEditar = item },
                                                    enabled = !isSubmitting,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("editar_continuo_item_${item.localId}"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Editar")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

            if (itemParaEditar != null) {
                val editing = itemParaEditar!!
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { itemParaEditar = null },
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val sheetHeightFraction = if (maxHeight < 520.dp) 0.96f else 0.92f
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .fillMaxHeight(sheetHeightFraction)
                            .imePadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, start = 20.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Spacer(modifier = Modifier.width(48.dp))
                                BottomSheetDefaults.DragHandle()
                                IconButton(
                                    onClick = { itemParaEditar = null },
                                    modifier = Modifier.testTag("fechar_editar_continuo_sheet_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Fechar edição",
                                    )
                                }
                            }
                            var editPreferredRuaId by remember(editing.localId) {
                                mutableStateOf<String?>(editing.retornoRuaId.ifBlank { null })
                            }
                            var editDestinoSaida by remember(editing.localId) {
                                mutableStateOf(editing.destinoSaida)
                            }
                            var editObservacao by remember(editing.localId) {
                                mutableStateOf(editing.observacao)
                            }
                            MovimentacaoFormBody(
                                tipo = editing.tipo,
                                catalogoProdutos = catalogoProdutos,
                                lotesExistentes = lotesExistentes,
                                movimentacaoParaEditar = editing.toMovimentacao(),
                                scannedDraft = null,
                                estoqueCaixasPorSku = estoqueCaixasPorSku,
                                ruasDisponiveis = ruasDisponiveis,
                                preferredRuaId = editPreferredRuaId,
                                onPreferredRuaIdChange = { editPreferredRuaId = it },
                                isSubmitting = false,
                                serverError = null,
                                modifier = Modifier.weight(1f),
                                onSubmit = { sku, desc, lote, qtd, paletes, produtoId, palletDetails ->
                                    onEditItem(
                                        editing.localId,
                                        sku,
                                        desc,
                                        lote,
                                        qtd,
                                        paletes,
                                        produtoId,
                                        palletDetails,
                                    )
                                    onUpdateRetornoRua(editing.localId, editPreferredRuaId.orEmpty())
                                    onUpdateDestinoSaida(editing.localId, editDestinoSaida)
                                    onUpdateObservacao(
                                        editing.localId,
                                        if (editing.tipo == TipoMovimentacao.RETORNO && editPreferredRuaId.isNullOrBlank()) {
                                            editObservacao
                                        } else {
                                            ""
                                        },
                                    )
                                    itemParaEditar = null
                                },
                                setorDoRegistro = setorDoRegistro,
                                setoresCadastrados = setoresCadastrados,
                                categoriasDisponiveis = categoriasDisponiveis,
                                destinoSaida = editDestinoSaida,
                                onDestinoSaidaChange = { editDestinoSaida = it },
                                observacao = editObservacao,
                                onObservacaoChange = { editObservacao = it },
                            )
                        }
                    }
                }
            }
        }
    }

    if (useWindowDialog) {
        Dialog(
            onDismissRequest = {
                if (!isSubmitting) {
                    onNavigateBackToScanner()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            val dialogView = LocalView.current
            SideEffect {
                val window = (dialogView.parent as? DialogWindowProvider)?.window
                if (window != null) {
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    window.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
            reviewContent()
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            reviewContent()
        }
    }
}
