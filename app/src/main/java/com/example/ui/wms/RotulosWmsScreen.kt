package com.example.ui.wms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.Warehouse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.export.ReportExporter
import com.example.data.model.CategoriaItem
import com.example.data.model.ModoDensidadeWms
import com.example.data.model.ModuloWms
import com.example.data.model.filtrarProdutosPermitidosWms
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FiltroStatusVaga
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.ResumoOcupacaoWms
import com.example.data.model.ResultadoBuscaWms
import com.example.data.model.VagaPortaPalete
import com.example.data.model.formatPercentPtBr
import com.example.data.model.formatQuantidadeWms
import com.example.data.model.parseHexColorToLong
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.viewmodel.RotulosWmsViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RotulosWmsScreen(
    wmsViewModel: RotulosWmsViewModel,
    catalogoProdutos: List<ProdutoCatalogo>,
    categorias: List<CategoriaItem> = emptyList(),
    modulo: ModuloWms = wmsViewModel.modulo,
    canManageStructures: Boolean,
    isOnline: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    bottomOverlayPadding: Dp = 0.dp,
    excludeBottomWindowInsetsForFloatingBar: Boolean = false,
    onFullscreenMapChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val portaPaletesState by wmsViewModel.portaPaletesState.collectAsStateWithLifecycle()
    val selectedRack by wmsViewModel.selectedPortaPalete.collectAsStateWithLifecycle()
    val vagasState by wmsViewModel.vagasState.collectAsStateWithLifecycle()
    val resumo by wmsViewModel.resumoOcupacao.collectAsStateWithLifecycle()
    val movimentacoesWms by wmsViewModel.movimentacoesWms.collectAsStateWithLifecycle()
    val filtroStatus by wmsViewModel.filtroStatus.collectAsStateWithLifecycle()
    val modoDensidade by wmsViewModel.modoDensidade.collectAsStateWithLifecycle()
    val selectedVagaEndereco by wmsViewModel.selectedVagaEndereco.collectAsStateWithLifecycle()
    val pendingScrollColumnY by wmsViewModel.pendingScrollColumnY.collectAsStateWithLifecycle()
    val pendingOpenVagaEndereco by wmsViewModel.pendingOpenVagaEndereco.collectAsStateWithLifecycle()
    val searchQuery by wmsViewModel.searchQuery.collectAsStateWithLifecycle()
    val isSearching by wmsViewModel.isSearching.collectAsStateWithLifecycle()
    val searchResults by wmsViewModel.searchResults.collectAsStateWithLifecycle()
    val isSubmitting by wmsViewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionMessage by wmsViewModel.actionMessage.collectAsStateWithLifecycle()
    val actionError by wmsViewModel.actionError.collectAsStateWithLifecycle()
    val conflictAddresses by wmsViewModel.conflictAddresses.collectAsStateWithLifecycle()
    val transferDestinoVagas by wmsViewModel.transferDestinoVagas.collectAsStateWithLifecycle()
    val isLoadingTransferVagas by wmsViewModel.isLoadingTransferVagas.collectAsStateWithLifecycle()

    var showRackSelectorSheet by remember { mutableStateOf(false) }
    var showBuilderDialog by remember { mutableStateOf(false) }
    var showHistoricoSheet by remember { mutableStateOf(false) }
    var isExportingExcel by remember { mutableStateOf(false) }
    var rackParaEditar by remember { mutableStateOf<PortaPaleteEstrutura?>(null) }
    var rackParaExcluir by remember { mutableStateOf<PortaPaleteEstrutura?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var activeVagaEnderecoForSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var showFullscreenMap by rememberSaveable { mutableStateOf(false) }
    var previousOrientation by rememberSaveable { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) }
    val hostActivity = remember(context) {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return@remember ctx
            ctx = ctx.baseContext
        }
        null
    }

    LaunchedEffect(showFullscreenMap) {
        onFullscreenMapChanged(showFullscreenMap)
    }
    androidx.compose.runtime.DisposableEffect(hostActivity) {
        onDispose {
            if (hostActivity?.isChangingConfigurations != true) {
                onFullscreenMapChanged(false)
            }
        }
    }

    fun openFullscreenMap() {
        hostActivity?.let { previousOrientation = it.requestedOrientation }
        onFullscreenMapChanged(true)
        showFullscreenMap = true
    }

    val todasEstruturas = (portaPaletesState as? UiState.Success)?.data.orEmpty()
    val vagasAtuais = (vagasState as? UiState.Success)?.data.orEmpty()
    val produtosPermitidos = remember(catalogoProdutos, categorias, modulo) {
        filtrarProdutosPermitidosWms(catalogoProdutos, categorias, modulo)
    }
    val modTag = modulo.code.lowercase()

    fun triggerExportExcel() {
        if (isExportingExcel) return
        scope.launch {
            isExportingExcel = true
            val result = ReportExporter.exportWmsExcelToDevice(
                context = context,
                modulo = modulo,
                portaPaletes = todasEstruturas,
                rackAtual = selectedRack,
                vagasDoRackAtual = vagasAtuais,
                movimentacoes = movimentacoesWms,
            )
            isExportingExcel = false
            result.onSuccess { exported ->
                snackbarHostState.showSnackbar("Relatório salvo em ${exported.savedLocationLabel}")
                runCatching {
                    context.startActivity(ReportExporter.buildShareIntent(context, exported))
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Erro ao exportar relatório Excel.")
            }
        }
    }

    // Automatically open slot detail sheet when jumping from global search
    LaunchedEffect(pendingOpenVagaEndereco, vagasAtuais) {
        val target = pendingOpenVagaEndereco
        if (target != null && vagasAtuais.any { it.resolvedEnderecoCompleto == target }) {
            activeVagaEnderecoForSheet = target
            wmsViewModel.consumePendingOpenVagaEndereco()
        }
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            wmsViewModel.clearMessage()
        }
    }

    LaunchedEffect(actionError, showBuilderDialog, activeVagaEnderecoForSheet) {
        val err = actionError
        if (!err.isNullOrBlank() && !showBuilderDialog && activeVagaEnderecoForSheet == null) {
            snackbarHostState.showSnackbar(err)
            wmsViewModel.clearError()
        }
    }

    val contentWindowInsets = if (excludeBottomWindowInsetsForFloatingBar) {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    } else {
        WindowInsets.safeDrawing
    }

    Scaffold(
        contentWindowInsets = contentWindowInsets,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomOverlayPadding),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${modulo.label} • WMS",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showHistoricoSheet = true },
                        modifier = Modifier.testTag("wms_${modTag}_historico_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Histórico de movimentações",
                        )
                    }
                    IconButton(
                        onClick = { triggerExportExcel() },
                        enabled = !isExportingExcel,
                        modifier = Modifier.testTag("wms_${modTag}_export_excel_button"),
                    ) {
                        if (isExportingExcel) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = "Exportar Excel WMS",
                            )
                        }
                    }
                    if (canManageStructures) {
                        Button(
                            onClick = {
                                wmsViewModel.clearError()
                                rackParaEditar = null
                                showBuilderDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .heightIn(min = 48.dp)
                                .testTag(if (modulo == ModuloWms.ROTULOS) "wms_novo_porta_palete_button" else "wms_${modTag}_novo_porta_palete_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Novo", fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = bottomOverlayPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OfflineSyncBanner(
                isOnline = isOnline,
                pendingSyncCount = pendingSyncCount,
                isSyncing = isSyncing,
            )

            if (modulo == ModuloWms.INSUMOS) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Aceita apenas produtos das categorias Insumos e Outros (${produtosPermitidos.size} disponível(is)).",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            when (val ppState = portaPaletesState) {
                is UiState.Loading -> WmsSkeletonLoading()
                is UiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = ppState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is UiState.Success -> {
                    if (ppState.data.isEmpty()) {
                        WmsEmptyState(
                            canManageStructures = canManageStructures,
                            onCreateClick = {
                                wmsViewModel.clearError()
                                rackParaEditar = null
                                showBuilderDialog = true
                            },
                        )
                    } else {
                        val rack = selectedRack ?: ppState.data.first()

                        // Rack selector + quick edit + overflow menu
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clickable { showRackSelectorSheet = true }
                                    .testTag("wms_rack_selector"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(parseHexColorToLong(rack.corMontantesHex))),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rack.displayTitulo,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${formatPercentPtBr(resumo.percentualOcupacao)} ocupado • ${rack.quantidadeColunas}×${rack.quantidadeNiveis}×${rack.vagasPorPosicao}",
                                            style = wmsMonoStyle(
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Trocar porta-palete")
                                }
                            }

                            if (canManageStructures) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    IconButton(
                                        onClick = {
                                            wmsViewModel.clearError()
                                            rackParaEditar = rack
                                            showBuilderDialog = true
                                        },
                                        modifier = Modifier.testTag("wms_edit_rack_button"),
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Editar porta-palete")
                                    }
                                }
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        IconButton(
                                            onClick = { showOverflowMenu = true },
                                            modifier = Modifier.testTag("wms_rack_more_button"),
                                        ) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Mais opções")
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Ver em tela cheia (paisagem)") },
                                            leadingIcon = { Icon(Icons.Outlined.Fullscreen, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                openFullscreenMap()
                                            },
                                            modifier = Modifier.testTag("wms_menu_fullscreen_item"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Novo porta-palete") },
                                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                wmsViewModel.clearError()
                                                rackParaEditar = null
                                                showBuilderDialog = true
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Duplicar estrutura") },
                                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                wmsViewModel.duplicarPortaPalete(rack)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Excluir porta-palete", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                rackParaExcluir = rack
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Search bar (SKU, product name, lot, or address like 2-12-3-A)
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { wmsViewModel.updateSearchQuery(it) },
                            placeholder = { Text("Buscar SKU, produto, lote ou 2-12-3-A") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                when {
                                    isSearching -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    searchQuery.isNotEmpty() -> IconButton(onClick = { wmsViewModel.clearSearch() }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wms_search_input"),
                        )

                        // Search results dropdown card
                        if (searchQuery.isNotBlank() && (searchResults.isNotEmpty() || !isSearching)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                shadowElevation = 2.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (searchResults.isEmpty()) {
                                    Text(
                                        text = "Nenhum endereço ou produto encontrado para \"$searchQuery\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                } else {
                                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                        searchResults.take(8).forEachIndexed { idx, res ->
                                            SearchResultRow(
                                                result = res,
                                                onClick = { wmsViewModel.onSelectSearchResult(res) },
                                            )
                                            if (idx < searchResults.take(8).lastIndex) {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Compact KPI Summary Cards (horizontal scroll)
                        WmsKpiSummaryRow(resumo = resumo)

                        // Compact Color Legend
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        ) {
                            LegendItem(WmsPalette.Livre, "Livre")
                            LegendItem(WmsPalette.Parcial, "Parcial")
                            LegendItem(WmsPalette.Ocupada, "Ocupado")
                            LegendItem(WmsPalette.Bloqueada, "Bloqueado")
                            LegendItem(WmsPalette.Selecionada, "Selecionada")
                        }

                        // Status filter chips (full width for comfortable mobile scrolling)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FiltroStatusVaga.entries.forEach { filtro ->
                                val selected = filtroStatus == filtro
                                FilterChip(
                                    selected = selected,
                                    onClick = { wmsViewModel.setFiltroStatus(filtro) },
                                    label = { Text(filtro.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("wms_filter_${filtro.name.lowercase()}"),
                                )
                            }
                        }

                        // 3-level density selector: Minimapa | Compacto | Detalhado
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ModoDensidadeWms.entries.forEach { modo ->
                                    val isSelected = modoDensidade == modo
                                    val icon = when (modo) {
                                        ModoDensidadeWms.MINIMAPA -> Icons.Outlined.GridView
                                        ModoDensidadeWms.COMPACTO -> Icons.Outlined.ViewColumn
                                        ModoDensidadeWms.DETALHADO -> Icons.Outlined.ViewAgenda
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                        shadowElevation = if (isSelected) 1.dp else 0.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clickable { wmsViewModel.setModoDensidade(modo) }
                                            .testTag("wms_density_${modo.name.lowercase()}"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = modo.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Elevation 2D Grid
                        when (val vState = vagasState) {
                            is UiState.Loading -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                WmsSkeletonLoading()
                            }
                            is UiState.Error -> {
                                Text(vState.message, color = MaterialTheme.colorScheme.error)
                            }
                            is UiState.Success -> {
                                PortaPaleteElevationGrid(
                                    estrutura = rack,
                                    vagas = vState.data,
                                    filtroStatus = filtroStatus,
                                    modoDensidade = modoDensidade,
                                    selectedVagaEndereco = selectedVagaEndereco,
                                    pendingScrollColumnY = pendingScrollColumnY,
                                    onScrollColumnConsumed = { wmsViewModel.consumePendingScrollColumnY() },
                                    onVagaClick = { vaga ->
                                        wmsViewModel.setSelectedVagaEndereco(vaga.resolvedEnderecoCompleto)
                                        wmsViewModel.clearError()
                                        activeVagaEnderecoForSheet = vaga.resolvedEnderecoCompleto
                                    },
                                    onFocusColumnInDetailed = { colY ->
                                        wmsViewModel.focarColunaNoModo(colY, ModoDensidadeWms.DETALHADO)
                                    },
                                    onOpenFullscreen = { openFullscreenMap() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Rack Selector Bottom Sheet
    if (showRackSelectorSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showRackSelectorSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Selecionar porta-palete",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (canManageStructures) {
                        TextButton(
                            onClick = {
                                showRackSelectorSheet = false
                                wmsViewModel.clearError()
                                rackParaEditar = null
                                showBuilderDialog = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Novo")
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(todasEstruturas, key = { it.id }) { pp ->
                        val isCurrent = pp.id == selectedRack?.id
                        val pct = pp.percentualOcupacaoEstimado
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                width = if (isCurrent) 1.5.dp else 1.dp,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    wmsViewModel.selectPortaPalete(pp.id)
                                    showRackSelectorSheet = false
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(parseHexColorToLong(pp.corMontantesHex))),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pp.displayTitulo,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${pp.quantidadeColunas} col × ${pp.quantidadeNiveis} nív × ${pp.vagasPorPosicao} vagas (${pp.totalVagas} end.)",
                                        style = wmsMonoStyle(
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                ) {
                                    Text(
                                        text = formatPercentPtBr(pct),
                                        style = wmsMonoStyle(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create / Edit Porta-Palete Builder Dialog
    if (showBuilderDialog) {
        val nextNumber = (todasEstruturas.maxOfOrNull { it.numero } ?: 0) + 1
        PortaPaleteBuilderDialog(
            estruturaParaEditar = rackParaEditar,
            proximoNumeroSugerido = nextNumber,
            isSubmitting = isSubmitting,
            errorMessage = actionError,
            conflictAddresses = conflictAddresses,
            onDismiss = {
                wmsViewModel.clearError()
                showBuilderDialog = false
                rackParaEditar = null
            },
            onSave = { input ->
                val editing = rackParaEditar
                if (editing == null) {
                    wmsViewModel.criarPortaPalete(input) {
                        showBuilderDialog = false
                    }
                } else {
                    wmsViewModel.editarPortaPalete(editing, input) {
                        showBuilderDialog = false
                        rackParaEditar = null
                    }
                }
            },
        )
    }

    // Delete Confirmation Dialog
    rackParaExcluir?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) rackParaExcluir = null },
            title = { Text("Excluir ${target.displayCurto}?") },
            text = {
                Text("A exclusão será bloqueada automaticamente caso exista qualquer vaga ocupada neste porta-palete.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        wmsViewModel.excluirPortaPalete(target) {
                            rackParaExcluir = null
                        }
                    },
                    enabled = !isSubmitting,
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { rackParaExcluir = null }, enabled = !isSubmitting) {
                    Text("Cancelar")
                }
            },
        )
    }

    // Slot Detail Bottom Sheet (shared composable so it renders above the fullscreen Dialog when active)
    val activeVaga = remember(activeVagaEnderecoForSheet, vagasAtuais) {
        activeVagaEnderecoForSheet?.let { addr ->
            vagasAtuais.firstOrNull { it.resolvedEnderecoCompleto == addr }
        }
    }
    val currentRack = selectedRack
    val renderSlotDetailSheet: @Composable () -> Unit = {
        if (activeVaga != null && currentRack != null) {
            VagaDetailBottomSheet(
                estrutura = currentRack,
                vaga = activeVaga,
                todasEstruturas = todasEstruturas,
                catalogoProdutos = produtosPermitidos,
                transferDestinoVagas = transferDestinoVagas,
                isLoadingTransferVagas = isLoadingTransferVagas,
                isSubmitting = isSubmitting,
                errorMessage = actionError,
                canOperate = true,
                restringirACatalogo = modulo == ModuloWms.INSUMOS,
                mensagemRestricaoCatalogo = "Aba Insumos: aceita somente produtos das categorias Insumos ou Outros.",
                onLoadTransferVagas = { ppId -> wmsViewModel.carregarVagasLivresDestino(ppId) },
                onClearError = { wmsViewModel.clearError() },
                onDismiss = {
                    wmsViewModel.clearError()
                    activeVagaEnderecoForSheet = null
                },
                onAdicionarProduto = { prodNome, sku, qtd, uni, lote, validade, dataEnt, obs ->
                    wmsViewModel.adicionarProdutoNaVaga(
                        portaPaleteId = currentRack.id,
                        vaga = activeVaga,
                        produtoNome = prodNome,
                        sku = sku,
                        quantidade = qtd,
                        unidade = uni,
                        lote = lote,
                        validade = validade,
                        dataEntrada = dataEnt,
                        observacao = obs,
                    ) {
                        activeVagaEnderecoForSheet = null
                    }
                },
                onRegistrarSaida = { qtdSaida, obs ->
                    wmsViewModel.registrarSaidaDaVaga(
                        portaPaleteId = currentRack.id,
                        vaga = activeVaga,
                        quantidadeSaida = qtdSaida,
                        observacao = obs,
                    ) {
                        activeVagaEnderecoForSheet = null
                    }
                },
                onAjustarSaldo = { novaQtd, novaUni, novoLote, novaVal, novaObs ->
                    wmsViewModel.ajustarSaldoVaga(
                        portaPaleteId = currentRack.id,
                        vaga = activeVaga,
                        novaQuantidade = novaQtd,
                        novaUnidade = novaUni,
                        novoLote = novoLote,
                        novaValidade = novaVal,
                        novaObservacao = novaObs,
                    ) {
                        activeVagaEnderecoForSheet = null
                    }
                },
                onTransferir = { ppDestId, vagaDest, obs ->
                    wmsViewModel.transferirEntreVagas(
                        ppOrigemId = currentRack.id,
                        vagaOrigem = activeVaga,
                        ppDestinoId = ppDestId,
                        vagaDestino = vagaDest,
                        observacao = obs,
                    ) {
                        activeVagaEnderecoForSheet = null
                    }
                },
                onAlterarBloqueio = { bloquear, motivo ->
                    wmsViewModel.alterarBloqueioVaga(
                        portaPaleteId = currentRack.id,
                        vaga = activeVaga,
                        bloquear = bloquear,
                        motivo = motivo,
                    ) {
                        activeVagaEnderecoForSheet = null
                    }
                },
            )
        }
    }

    if (showFullscreenMap && currentRack != null) {
        PortaPaleteFullscreenMapDialog(
            estrutura = currentRack,
            vagas = vagasAtuais,
            resumo = resumo,
            filtroStatus = filtroStatus,
            modoDensidade = modoDensidade,
            selectedVagaEndereco = selectedVagaEndereco,
            pendingScrollColumnY = pendingScrollColumnY,
            previousOrientation = previousOrientation,
            onFiltroStatusChange = { wmsViewModel.setFiltroStatus(it) },
            onModoDensidadeChange = { wmsViewModel.setModoDensidade(it) },
            onScrollColumnConsumed = { wmsViewModel.consumePendingScrollColumnY() },
            onVagaClick = { vaga ->
                wmsViewModel.setSelectedVagaEndereco(vaga.resolvedEnderecoCompleto)
                wmsViewModel.clearError()
                activeVagaEnderecoForSheet = vaga.resolvedEnderecoCompleto
            },
            onFocusColumnInDetailed = { colY ->
                wmsViewModel.focarColunaNoModo(colY, ModoDensidadeWms.DETALHADO)
            },
            onDismiss = { showFullscreenMap = false },
            overlayContent = renderSlotDetailSheet,
        )
    } else {
        renderSlotDetailSheet()
    }

    if (showHistoricoSheet) {
        WmsHistoricoBottomSheet(
            modulo = modulo,
            movimentacoes = movimentacoesWms,
            isExporting = isExportingExcel,
            onExportExcel = { triggerExportExcel() },
            onDismiss = { showHistoricoSheet = false },
        )
    }
}

@Composable
private fun WmsKpiSummaryRow(resumo: ResumoOcupacaoWms) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KpiCard("Capacidade", "${resumo.capacidadeTotal}", MaterialTheme.colorScheme.onSurface)
        KpiCard("Ocupados", "${resumo.ocupados}", WmsPalette.Ocupada)
        KpiCard("Disponíveis", "${resumo.disponiveis}", WmsPalette.Livre)
        KpiCard("Bloqueados", "${resumo.bloqueados}", WmsPalette.Bloqueada)
        KpiCard("Ocupação", formatPercentPtBr(resumo.percentualOcupacao), WmsPalette.Selecionada)
    }
}

@Composable
private fun KpiCard(label: String, value: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = wmsMonoStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SearchResultRow(
    result: ResultadoBuscaWms,
    onClick: () -> Unit,
) {
    val statusColor = WmsPalette.forStatus(result.vaga.statusEnum)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(statusColor),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = result.vaga.resolvedEnderecoCompleto,
                    style = wmsMonoStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
                )
                Text(
                    text = result.portaPalete.displayCurto,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (result.vaga.isOcupada) {
                Text(
                    text = "${result.vaga.sku.ifBlank { "S/SKU" }} • ${result.vaga.produtoNome} (${formatQuantidadeWms(result.vaga.quantidade)} ${result.vaga.unidade})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = result.vaga.statusEnum.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Text(
                text = result.campoMatch,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun WmsEmptyState(
    canManageStructures: Boolean,
    onCreateClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Warehouse,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = "Nenhum porta-palete cadastrado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Crie sua primeira estrutura configurando colunas (Y), níveis (Z), vagas (A, B...) e cores para visualizar a ocupação em elevação 2D.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (canManageStructures) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onCreateClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wms_empty_create_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Criar primeiro porta-palete", fontWeight = FontWeight.SemiBold)
                }
            } else {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Aguardando ADMIN ou DEV cadastrar")
                }
            }
        }
    }
}

@Composable
private fun WmsSkeletonLoading() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        )
    }
}
