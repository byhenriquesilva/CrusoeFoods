package com.example.ui.wms

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EstadoPosicaoWms
import com.example.data.model.FiltroStatusVaga
import com.example.data.model.ModoDensidadeWms
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.StatusVagaWms
import com.example.data.model.VagaPortaPalete
import com.example.data.model.calcularEstadoPosicao
import com.example.data.model.formatColunaY
import com.example.data.model.formatEnderecoPosicao
import com.example.data.model.formatPercentPtBr
import com.example.data.model.formatQuantidadeWms
import com.example.data.model.parseHexColorToLong
import com.example.data.model.posicaoCorrespondeAoFiltro
import com.example.data.model.vagaCorrespondeAoFiltro

@Composable
fun PortaPaleteElevationGrid(
    estrutura: PortaPaleteEstrutura,
    vagas: List<VagaPortaPalete>,
    filtroStatus: FiltroStatusVaga,
    modoDensidade: ModoDensidadeWms,
    selectedVagaEndereco: String?,
    pendingScrollColumnY: Int?,
    onScrollColumnConsumed: () -> Unit,
    onVagaClick: (VagaPortaPalete) -> Unit,
    onFocusColumnInDetailed: ((Int) -> Unit)? = null,
    onOpenFullscreen: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val colunas = estrutura.quantidadeColunas.coerceAtLeast(1)
    val niveis = estrutura.quantidadeNiveis.coerceAtLeast(1)
    val vagasPorPos = estrutura.vagasPorPosicao.coerceAtLeast(1)

    val corMontantes = remember(estrutura.corMontantesHex) {
        Color(parseHexColorToLong(estrutura.corMontantesHex, 0xFF1E40AF))
    }
    val corLongarinas = remember(estrutura.corLongarinasHex) {
        Color(parseHexColorToLong(estrutura.corLongarinasHex, 0xFFF97316))
    }

    val uprightBrush = remember(corMontantes, isDark) {
        Brush.horizontalGradient(
            colors = listOf(
                lerp(corMontantes, Color.Black, 0.22f),
                lerp(corMontantes, Color.White, if (isDark) 0.16f else 0.24f),
                lerp(corMontantes, Color.Black, 0.26f),
            ),
        )
    }
    val beamBrush = remember(corLongarinas, isDark) {
        Brush.verticalGradient(
            colors = listOf(
                lerp(corLongarinas, Color.White, if (isDark) 0.18f else 0.28f),
                corLongarinas,
                lerp(corLongarinas, Color.Black, 0.28f),
            ),
        )
    }
    val floorColor = if (isDark) Color(0xFF475569) else Color(0xFF94A3B8)
    val footplateColor = lerp(corMontantes, Color.Black, 0.35f)

    // Group once by (colunaY, nivelZ) for O(1) cell lookup during virtualized scroll
    val vagasByPosicao = remember(vagas) {
        vagas.groupBy { it.colunaY to it.nivelZ }
    }
    val ocupacaoPorNivel = remember(vagas, niveis) {
        (1..niveis).associateWith { nivelZ ->
            val doNivel = vagas.filter { it.nivelZ == nivelZ }
            if (doNivel.isEmpty()) 0f
            else doNivel.count { it.isOcupada }.toFloat() / doNivel.size.toFloat()
        }
    }
    val percentualGeral = remember(vagas) {
        if (vagas.isEmpty()) 0.0
        else (vagas.count { it.isOcupada }.toDouble() / vagas.size.toDouble()) * 100.0
    }
    val selectedPosicao = remember(selectedVagaEndereco, vagas) {
        vagas.firstOrNull { it.resolvedEnderecoCompleto == selectedVagaEndereco }?.let {
            it.colunaY to it.nivelZ
        }
    }
    // Local inspection/highlight state shared across the rack map and the numeric address list (non-fullscreen)
    var minimapInspectedPos by remember(estrutura.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    // Slot chooser dialog for multi-slot Minimapa bays in fullscreen map-only mode
    var fullscreenPosVagasPicker by remember(estrutura.id) { mutableStateOf<Pair<String, List<VagaPortaPalete>>?>(null) }
    LaunchedEffect(modoDensidade) {
        if (modoDensidade != ModoDensidadeWms.MINIMAPA) {
            fullscreenPosVagasPicker = null
        } else if (!isFullscreen && minimapInspectedPos == null && selectedPosicao != null) {
            minimapInspectedPos = selectedPosicao
        }
    }
    LaunchedEffect(selectedPosicao) {
        if (selectedPosicao != null) {
            minimapInspectedPos = selectedPosicao
        }
    }

    val activeHighlightPos = minimapInspectedPos ?: selectedPosicao

    val columnIndices = remember(colunas) { (1..colunas).toList() }
    val levelsDescending = remember(niveis) { (niveis downTo 1).toList() }

    val listState = rememberLazyListState()
    LaunchedEffect(pendingScrollColumnY, estrutura.id) {
        val targetY = pendingScrollColumnY
        if (targetY != null && targetY in 1..colunas) {
            listState.animateScrollToItem((targetY - 1).coerceAtLeast(0))
            onScrollColumnConsumed()
        }
    }

    val visibleRangeLabel by remember(listState, colunas) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                "Cols 01–${formatColunaY(colunas)}"
            } else {
                val first = (visibleItems.first().index + 1).coerceIn(1, colunas)
                val last = (visibleItems.last().index + 1).coerceIn(first, colunas)
                if (first == last) {
                    "Col ${formatColunaY(first)} de ${formatColunaY(colunas)}"
                } else {
                    "Cols ${formatColunaY(first)}–${formatColunaY(last)} de ${formatColunaY(colunas)}"
                }
            }
        }
    }

    val isMinimap = modoDensidade == ModoDensidadeWms.MINIMAPA
    val isDetailed = modoDensidade == ModoDensidadeWms.DETALHADO
    val stickyLabelWidth = when (modoDensidade) {
        ModoDensidadeWms.MINIMAPA -> 42.dp
        ModoDensidadeWms.COMPACTO -> 54.dp
        ModoDensidadeWms.DETALHADO -> 58.dp
    }

    Surface(
        shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
        color = if (isFullscreen) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surface,
        border = if (isFullscreen) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = if (isFullscreen) 0.dp else 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isFullscreen) {
            // Technical rack plaque header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(corMontantes),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "${estrutura.displayCurto} • ${colunas}×${niveis} • ${estrutura.totalVagas} vagas",
                            style = wmsMonoStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val dims = buildDimensionsLabel(estrutura)
                        Text(
                            text = if (dims != null) {
                                "${formatPercentPtBr(percentualGeral)} ocupado • $dims"
                            } else {
                                "${formatPercentPtBr(percentualGeral)} ocupado • $vagasPorPos vaga(s)/posição"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = visibleRangeLabel,
                            style = wmsMonoStyle(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("wms_visible_range_badge"),
                        )
                    }
                    if (onOpenFullscreen != null) {
                        IconButton(
                            onClick = onOpenFullscreen,
                            modifier = Modifier.testTag("wms_fullscreen_map_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fullscreen,
                                contentDescription = "Abrir mapa em tela cheia na horizontal",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            }

            AnimatedContent(
                targetState = modoDensidade,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                },
                label = "wms_density_grid",
            ) { targetMode ->
                val modeMinimap = targetMode == ModoDensidadeWms.MINIMAPA
                val modeDetailed = targetMode == ModoDensidadeWms.DETALHADO

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val availableForGrid = (maxWidth - stickyLabelWidth - 20.dp).coerceAtLeast(160.dp)

                    val colContentWidth: Dp = when (targetMode) {
                        ModoDensidadeWms.MINIMAPA -> {
                            val minSlotWidth = when {
                                vagasPorPos >= 4 -> 36.dp
                                vagasPorPos == 3 -> 32.dp
                                else -> 26.dp
                            }
                            val maxSlotWidth = if (isFullscreen) 76.dp else 56.dp
                            val idealFit = (availableForGrid / colunas.toFloat()) - 3.dp
                            idealFit.coerceIn(minSlotWidth, maxSlotWidth)
                        }
                        ModoDensidadeWms.COMPACTO -> when {
                            vagasPorPos <= 1 -> 80.dp
                            vagasPorPos == 2 -> 108.dp
                            vagasPorPos == 3 -> 154.dp
                            else -> (vagasPorPos * 48 + 10).dp.coerceAtMost(290.dp)
                        }
                        ModoDensidadeWms.DETALHADO -> when {
                            vagasPorPos <= 1 -> 124.dp
                            vagasPorPos == 2 -> 188.dp
                            vagasPorPos == 3 -> 244.dp
                            else -> (vagasPorPos * 82 + 12).dp.coerceAtMost(340.dp)
                        }
                    }

                    val cellHeight: Dp = when (targetMode) {
                        ModoDensidadeWms.MINIMAPA -> when {
                            niveis >= 10 -> if (isFullscreen) 28.dp else 26.dp
                            niveis >= 7 -> if (isFullscreen) 36.dp else 32.dp
                            else -> if (isFullscreen) 44.dp else 38.dp
                        }
                        ModoDensidadeWms.COMPACTO -> {
                            val rowsOfSlots = ((vagasPorPos + 2) / 3).coerceAtLeast(1)
                            (28 + rowsOfSlots * 52).dp
                        }
                        ModoDensidadeWms.DETALHADO -> {
                            val rowsOfSlots = ((vagasPorPos + 1) / 2).coerceAtLeast(1)
                            (30 + rowsOfSlots * 68).dp
                        }
                    }

                    val footerHeight = if (modeMinimap) 24.dp else 28.dp
                    val beamHeight = when (targetMode) {
                        ModoDensidadeWms.MINIMAPA -> 3.dp
                        ModoDensidadeWms.COMPACTO -> 5.dp
                        ModoDensidadeWms.DETALHADO -> 6.dp
                    }
                    val uprightWidth = when (targetMode) {
                        ModoDensidadeWms.MINIMAPA -> 2.5.dp
                        ModoDensidadeWms.COMPACTO -> 4.dp
                        ModoDensidadeWms.DETALHADO -> 4.5.dp
                    }
                    val floorLineHeight = if (modeMinimap) 4.dp else 6.dp

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // Sticky left level column with subtle occupancy bar per level
                        Column(
                            modifier = Modifier.width(stickyLabelWidth),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            levelsDescending.forEach { nivelZ ->
                                val isLevelHighlighted = activeHighlightPos?.second == nivelZ
                                val levelRatio = ocupacaoPorNivel[nivelZ] ?: 0f
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cellHeight),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isLevelHighlighted) {
                                            WmsPalette.Selecionada.copy(alpha = if (isDark) 0.28f else 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                                        },
                                        border = if (isLevelHighlighted) {
                                            BorderStroke(1.dp, WmsPalette.Selecionada.copy(alpha = 0.7f))
                                        } else null,
                                        modifier = Modifier.padding(end = 4.dp),
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(
                                                horizontal = if (modeMinimap) 4.dp else 6.dp,
                                                vertical = if (modeMinimap) 2.dp else 4.dp,
                                            ),
                                        ) {
                                            Text(
                                                text = if (modeMinimap) "N$nivelZ" else "Nív $nivelZ",
                                                style = wmsMonoStyle(
                                                    fontSize = if (modeMinimap) 9.sp else 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isLevelHighlighted) WmsPalette.Selecionada
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                ),
                                                maxLines = 1,
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            // Slim occupancy gauge per level
                                            Box(
                                                modifier = Modifier
                                                    .width(if (modeMinimap) 22.dp else 32.dp)
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(
                                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                                    ),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(levelRatio.coerceIn(0f, 1f))
                                                        .background(
                                                            when {
                                                                levelRatio >= 0.99f -> WmsPalette.Ocupada
                                                                levelRatio > 0f -> WmsPalette.Parcial
                                                                else -> WmsPalette.Livre
                                                            },
                                                        ),
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(beamHeight))
                            }
                            Spacer(modifier = Modifier.height(floorLineHeight))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(footerHeight),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Z / Y",
                                    style = wmsMonoStyle(
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }

                        // Horizontally virtualized columns (Y = 01 -> N)
                        LazyRow(
                            state = listState,
                            contentPadding = PaddingValues(end = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wms_elevation_lazy_row"),
                        ) {
                            items(
                                items = columnIndices,
                                key = { colY -> "${estrutura.id}_col_$colY" },
                            ) { colY ->
                                val isLastCol = colY == colunas
                                val isColHighlighted = activeHighlightPos?.first == colY
                                Column(
                                    modifier = Modifier
                                        .width(colContentWidth + uprightWidth + if (isLastCol) uprightWidth else 0.dp)
                                        .background(
                                            if (isColHighlighted) {
                                                WmsPalette.Selecionada.copy(alpha = if (isDark) 0.08f else 0.05f)
                                            } else {
                                                Color.Transparent
                                            },
                                        ),
                                ) {
                                    levelsDescending.forEach { nivelZ ->
                                        val posVagas = vagasByPosicao[colY to nivelZ].orEmpty()
                                        val estadoPos = calcularEstadoPosicao(posVagas)
                                        val posMatches = posicaoCorrespondeAoFiltro(estadoPos, posVagas, filtroStatus)
                                        val posDimAlpha = if (filtroStatus == FiltroStatusVaga.TODOS || posMatches) 1f else 0.22f
                                        val isPosSelected = activeHighlightPos == (colY to nivelZ)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(cellHeight),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            // Metallic left upright (montante)
                                            Box(
                                                modifier = Modifier
                                                    .width(uprightWidth)
                                                    .height(cellHeight)
                                                    .background(uprightBrush),
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(cellHeight)
                                                    .padding(
                                                        horizontal = if (modeMinimap) 1.5.dp else 3.dp,
                                                        vertical = if (modeMinimap) 2.dp else 3.dp,
                                                    )
                                                    .alpha(posDimAlpha),
                                                contentAlignment = Alignment.BottomCenter,
                                            ) {
                                                when (targetMode) {
                                                    ModoDensidadeWms.MINIMAPA -> {
                                                        val posEndereco = formatEnderecoPosicao(estrutura.numero, colY, nivelZ)
                                                        MinimapaPositionCell(
                                                            enderecoPosicao = posEndereco,
                                                            estado = estadoPos,
                                                            vagas = posVagas,
                                                            selectedVagaEndereco = selectedVagaEndereco,
                                                            isInspected = isPosSelected,
                                                            onClick = {
                                                                if (isFullscreen) {
                                                                    if (posVagas.size == 1) {
                                                                        onVagaClick(posVagas.first())
                                                                    } else if (posVagas.isNotEmpty()) {
                                                                        fullscreenPosVagasPicker = posEndereco to posVagas
                                                                    }
                                                                } else {
                                                                    minimapInspectedPos = colY to nivelZ
                                                                    val preferred = posVagas.firstOrNull {
                                                                        it.resolvedEnderecoCompleto == selectedVagaEndereco
                                                                    } ?: posVagas.firstOrNull()
                                                                    if (preferred != null && isPosSelected) {
                                                                        // Second tap on same minimap bay opens slot details immediately
                                                                        onVagaClick(preferred)
                                                                    }
                                                                }
                                                            },
                                                        )
                                                    }
                                                    ModoDensidadeWms.COMPACTO -> {
                                                        CompactPositionCell(
                                                            enderecoPosicao = formatEnderecoPosicao(estrutura.numero, colY, nivelZ),
                                                            estado = estadoPos,
                                                            vagas = posVagas,
                                                            filtroStatus = filtroStatus,
                                                            selectedVagaEndereco = selectedVagaEndereco,
                                                            onVagaClick = onVagaClick,
                                                        )
                                                    }
                                                    ModoDensidadeWms.DETALHADO -> {
                                                        DetailedPositionCell(
                                                            enderecoPosicao = formatEnderecoPosicao(estrutura.numero, colY, nivelZ),
                                                            estado = estadoPos,
                                                            vagas = posVagas,
                                                            filtroStatus = filtroStatus,
                                                            selectedVagaEndereco = selectedVagaEndereco,
                                                            onVagaClick = onVagaClick,
                                                        )
                                                    }
                                                }
                                            }

                                            if (isLastCol) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(uprightWidth)
                                                        .height(cellHeight)
                                                        .background(uprightBrush),
                                                )
                                            }
                                        }

                                        // Metallic horizontal beam (longarina)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(beamHeight)
                                                .background(beamBrush),
                                        )
                                    }

                                    // Industrial floor line with anchor footplates (sapatas)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(floorLineHeight),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.dp)
                                                .align(Alignment.BottomCenter)
                                                .background(floorColor),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(uprightWidth + 4.dp)
                                                .height(if (modeMinimap) 3.dp else 4.dp)
                                                .align(Alignment.TopStart)
                                                .clip(RoundedCornerShape(bottomEnd = 2.dp))
                                                .background(footplateColor),
                                        )
                                        if (isLastCol) {
                                            Box(
                                                modifier = Modifier
                                                    .width(uprightWidth + 4.dp)
                                                    .height(if (modeMinimap) 3.dp else 4.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(RoundedCornerShape(bottomStart = 2.dp))
                                                    .background(footplateColor),
                                            )
                                        }
                                    }

                                    // Column footer plaque (Pos 01, Pos 02...)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(footerHeight),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val colText = if (modeMinimap) formatColunaY(colY) else "Pos ${formatColunaY(colY)}"
                                        if (isColHighlighted) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = WmsPalette.Selecionada,
                                            ) {
                                                Text(
                                                    text = colText,
                                                    style = wmsMonoStyle(
                                                        fontSize = if (modeMinimap) 9.sp else 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                    ),
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = colText,
                                                style = wmsMonoStyle(
                                                    fontSize = if (modeMinimap) 9.sp else 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                ),
                                                maxLines = 1,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Mobile-friendly quick-inspection dock for Minimapa (hidden in map-only fullscreen)
            val coroutineScope = rememberCoroutineScope()
            val targetPos = minimapInspectedPos ?: selectedPosicao
            AnimatedVisibility(
                visible = isMinimap && !isFullscreen,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                val inspectedVagas = targetPos?.let { vagasByPosicao[it].orEmpty() }.orEmpty()
                MinimapaQuickInspector(
                    estrutura = estrutura,
                    posicao = targetPos,
                    vagas = inspectedVagas,
                    onVagaClick = onVagaClick,
                    onZoomToColumn = onFocusColumnInDetailed,
                    onDismiss = { minimapInspectedPos = null },
                )
            }

            // Numeric-only address list displayed in all density modes (hidden in map-only fullscreen)
            if (!isFullscreen) {
                MinimapaNumericAddressList(
                    estrutura = estrutura,
                    vagasByPosicao = vagasByPosicao,
                    filtroStatus = filtroStatus,
                    highlightedPosicao = targetPos,
                    onPosicaoClick = { colY, nivelZ ->
                        minimapInspectedPos = colY to nivelZ
                        coroutineScope.launch {
                            listState.animateScrollToItem((colY - 1).coerceAtLeast(0))
                        }
                    },
                )
            }
        }
    }

    // Slot picker dialog when tapping a multi-slot bay directly in fullscreen Minimapa mode
    fullscreenPosVagasPicker?.let { (posEndereco, posVagas) ->
        AlertDialog(
            onDismissRequest = { fullscreenPosVagasPicker = null },
            title = {
                Text(
                    text = "Posição $posEndereco",
                    style = wmsMonoStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    posVagas.forEach { vaga ->
                        val color = WmsPalette.forStatus(vaga.statusEnum)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = WmsPalette.softContainer(color),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable {
                                    fullscreenPosVagasPicker = null
                                    onVagaClick(vaga)
                                }
                                .testTag("wms_fullscreen_slot_pick_${vaga.resolvedEnderecoCompleto}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = vaga.vagaCodigo,
                                    style = wmsMonoStyle(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = color,
                                    ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (vaga.isOcupada) {
                                            vaga.produtoNome.ifBlank { vaga.sku.ifBlank { "Ocupada" } }
                                        } else {
                                            vaga.statusEnum.label
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (vaga.isOcupada) {
                                        Text(
                                            text = "${vaga.sku.ifBlank { "—" }} • ${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}",
                                            style = wmsMonoStyle(
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { fullscreenPosVagasPicker = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Fechar")
                }
            },
        )
    }
}

private fun buildDimensionsLabel(estrutura: PortaPaleteEstrutura): String? {
    val parts = mutableListOf<String>()
    estrutura.widthM?.let { parts.add("${formatDim(it)}m L") }
    estrutura.heightM?.let { parts.add("${formatDim(it)}m A") }
    estrutura.depthM?.let { parts.add("${formatDim(it)}m P") }
    return if (parts.isEmpty()) null else parts.joinToString(" × ")
}

private fun formatDim(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.2f", value)

/**
 * Mobile-friendly minimap bay: draws one status-colored mini-bar per slot (A, B, C...)
 * so partial positions are readable at a glance without uniform white dots.
 */
@Composable
private fun MinimapaPositionCell(
    enderecoPosicao: String,
    estado: EstadoPosicaoWms,
    vagas: List<VagaPortaPalete>,
    selectedVagaEndereco: String?,
    isInspected: Boolean,
    onClick: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val hasSelectedSlot = vagas.any { it.resolvedEnderecoCompleto == selectedVagaEndereco }
    val highlighted = isInspected || hasSelectedSlot
    val stateColor = WmsPalette.forEstadoPosicao(estado)

    Surface(
        shape = RoundedCornerShape(5.dp),
        color = if (highlighted) {
            WmsPalette.Selecionada.copy(alpha = if (isDark) 0.25f else 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.5f)
        },
        border = BorderStroke(
            width = if (highlighted) 1.8.dp else 0.8.dp,
            color = if (highlighted) WmsPalette.Selecionada else stateColor.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .semantics {
                contentDescription = "Posição $enderecoPosicao, ${estado.label}. Toque para inspecionar vagas."
            }
            .clickable(onClick = onClick)
            .testTag("wms_minimap_pos_$enderecoPosicao"),
    ) {
        if (vagas.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().background(stateColor.copy(alpha = 0.25f)))
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                vagas.forEach { v ->
                    val slotSelected = v.resolvedEnderecoCompleto == selectedVagaEndereco
                    val slotColor = if (slotSelected) WmsPalette.Selecionada else WmsPalette.forStatus(v.statusEnum)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(
                                when (v.statusEnum) {
                                    StatusVagaWms.OCUPADA -> 0.96f
                                    StatusVagaWms.BLOQUEADA -> 0.72f
                                    StatusVagaWms.LIVRE -> 0.42f
                                },
                            )
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when (v.statusEnum) {
                                    StatusVagaWms.LIVRE -> slotColor.copy(alpha = if (isDark) 0.52f else 0.42f)
                                    else -> slotColor
                                },
                            ),
                    )
                }
            }
        }
    }
}

/**
 * Ergonomic quick-inspector bar displayed under the Minimapa so users on small phones
 * can tap comfortable 48.dp slot buttons without risking mis-taps on tiny overview cells.
 */
@Composable
private fun MinimapaQuickInspector(
    estrutura: PortaPaleteEstrutura,
    posicao: Pair<Int, Int>?,
    vagas: List<VagaPortaPalete>,
    onVagaClick: (VagaPortaPalete) -> Unit,
    onZoomToColumn: ((Int) -> Unit)?,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        if (posicao == null || vagas.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CenterFocusStrong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Toque em uma baia do minimapa para ver e abrir as vagas com conforto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val (colY, nivelZ) = posicao
            val enderecoPos = formatEnderecoPosicao(estrutura.numero, colY, nivelZ)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Posição $enderecoPos",
                            style = wmsMonoStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                        Text(
                            text = "Coluna ${formatColunaY(colY)} • Nível $nivelZ • Toque na vaga para abrir",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onZoomToColumn != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { onZoomToColumn(colY) }
                                    .testTag("wms_minimap_zoom_detailed"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.OpenInFull,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Ampliar",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Fechar prévia da posição",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vagas.forEach { vaga ->
                        val color = WmsPalette.forStatus(vaga.statusEnum)
                        val icon = when (vaga.statusEnum) {
                            StatusVagaWms.LIVRE -> Icons.Filled.CheckCircle
                            StatusVagaWms.OCUPADA -> Icons.Filled.Inventory2
                            StatusVagaWms.BLOQUEADA -> Icons.Filled.Block
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = WmsPalette.softContainer(color),
                            border = BorderStroke(1.2.dp, color.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onVagaClick(vaga) }
                                .testTag("wms_minimap_open_${vaga.resolvedEnderecoCompleto}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(16.dp),
                                )
                                Column {
                                    Text(
                                        text = "${vaga.vagaCodigo} • ${vaga.statusEnum.label}",
                                        style = wmsMonoStyle(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    )
                                    if (vaga.isOcupada && (vaga.sku.isNotBlank() || vaga.produtoNome.isNotBlank())) {
                                        Text(
                                            text = "${vaga.sku.ifBlank { vaga.produtoNome }} • ${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
    }
}

/**
 * Compact mode: shows position code + slot letter & status icon only (comfortable >= 48.dp touch target).
 */
@Composable
private fun CompactPositionCell(
    enderecoPosicao: String,
    estado: EstadoPosicaoWms,
    vagas: List<VagaPortaPalete>,
    filtroStatus: FiltroStatusVaga,
    selectedVagaEndereco: String?,
    onVagaClick: (VagaPortaPalete) -> Unit,
) {
    val stateColor = WmsPalette.forEstadoPosicao(estado)
    val hasSelectedSlot = vagas.any { it.resolvedEnderecoCompleto == selectedVagaEndereco }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WmsPalette.softContainer(stateColor),
        border = BorderStroke(
            width = if (hasSelectedSlot) 2.dp else 1.dp,
            color = WmsPalette.cellBorder(stateColor, highlighted = hasSelectedSlot),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = enderecoPosicao,
                    style = wmsMonoStyle(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(stateColor),
                )
            }

            val rows = remember(vagas) { vagas.chunked(3) }
            rows.forEach { rowVagas ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    rowVagas.forEach { vaga ->
                        val isSelected = vaga.resolvedEnderecoCompleto == selectedVagaEndereco
                        val matchFilter = vagaCorrespondeAoFiltro(vaga, estado, filtroStatus)
                        val baseColor = if (isSelected) WmsPalette.Selecionada else WmsPalette.forStatus(vaga.statusEnum)
                        val contentColor = WmsPalette.onSolidColor(baseColor)
                        val icon = when (vaga.statusEnum) {
                            StatusVagaWms.LIVRE -> Icons.Filled.CheckCircle
                            StatusVagaWms.OCUPADA -> Icons.Filled.Inventory2
                            StatusVagaWms.BLOQUEADA -> Icons.Filled.Block
                        }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = baseColor,
                            shadowElevation = if (isSelected) 3.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .alpha(if (filtroStatus == FiltroStatusVaga.TODOS || matchFilter || isSelected) 1f else 0.25f)
                                .semantics {
                                    contentDescription = "Vaga ${vaga.resolvedEnderecoCompleto}, ${vaga.statusEnum.label}"
                                }
                                .clickable { onVagaClick(vaga) }
                                .testTag("wms_vaga_${vaga.resolvedEnderecoCompleto}"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = vaga.vagaCodigo,
                                    style = wmsMonoStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = contentColor,
                                    ),
                                )
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = contentColor.copy(alpha = 0.92f),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Detailed mode: modern tonal industrial bay cards showing slot letter, status, SKU and quantity preview.
 * Free bays use subtle dashed outlines; blocked bays use diagonal caution hatching.
 */
@Composable
private fun DetailedPositionCell(
    enderecoPosicao: String,
    estado: EstadoPosicaoWms,
    vagas: List<VagaPortaPalete>,
    filtroStatus: FiltroStatusVaga,
    selectedVagaEndereco: String?,
    onVagaClick: (VagaPortaPalete) -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val stateColor = WmsPalette.forEstadoPosicao(estado)
    val hasSelectedSlot = vagas.any { it.resolvedEnderecoCompleto == selectedVagaEndereco }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.32f),
        border = BorderStroke(
            width = if (hasSelectedSlot) 2.dp else 1.dp,
            color = if (hasSelectedSlot) WmsPalette.Selecionada else stateColor.copy(alpha = 0.5f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = enderecoPosicao,
                    style = wmsMonoStyle(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = stateColor.copy(alpha = if (isDark) 0.28f else 0.16f),
                ) {
                    Text(
                        text = estado.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) lerp(stateColor, Color.White, 0.32f) else stateColor,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }

            val rows = remember(vagas) { vagas.chunked(2) }
            rows.forEach { rowVagas ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rowVagas.forEach { vaga ->
                        val isSelected = vaga.resolvedEnderecoCompleto == selectedVagaEndereco
                        val matchFilter = vagaCorrespondeAoFiltro(vaga, estado, filtroStatus)
                        val slotColor = if (isSelected) WmsPalette.Selecionada else WmsPalette.forStatus(vaga.statusEnum)
                        val dashedBorderColor = slotColor.copy(alpha = if (isDark) 0.65f else 0.55f)
                        val hatchColor = slotColor.copy(alpha = if (isDark) 0.22f else 0.14f)

                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = when {
                                isSelected -> WmsPalette.Selecionada
                                vaga.isOcupada -> WmsPalette.softContainer(slotColor)
                                vaga.isBloqueada -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.7f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = when {
                                isSelected -> BorderStroke(1.5.dp, WmsPalette.Selecionada)
                                vaga.isOcupada -> BorderStroke(1.2.dp, slotColor.copy(alpha = 0.75f))
                                vaga.isBloqueada -> BorderStroke(1.dp, slotColor.copy(alpha = 0.6f))
                                else -> null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 60.dp)
                                .alpha(if (filtroStatus == FiltroStatusVaga.TODOS || matchFilter || isSelected) 1f else 0.25f)
                                .drawBehind {
                                    if (!isSelected && vaga.isLivre) {
                                        drawRoundRect(
                                            color = dashedBorderColor,
                                            cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                                            style = Stroke(
                                                width = 1.2.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                            ),
                                        )
                                    } else if (!isSelected && vaga.isBloqueada) {
                                        val step = 10.dp.toPx()
                                        var x = -size.height
                                        while (x < size.width + size.height) {
                                            drawLine(
                                                color = hatchColor,
                                                start = Offset(x, size.height),
                                                end = Offset(x + size.height, 0f),
                                                strokeWidth = 3.dp.toPx(),
                                                cap = StrokeCap.Butt,
                                            )
                                            x += step
                                        }
                                    }
                                }
                                .semantics {
                                    contentDescription = if (vaga.isOcupada) {
                                        "Vaga ${vaga.resolvedEnderecoCompleto}, ocupada por ${vaga.produtoNome}, ${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}"
                                    } else {
                                        "Vaga ${vaga.resolvedEnderecoCompleto}, ${vaga.statusEnum.label}"
                                    }
                                }
                                .clickable { onVagaClick(vaga) }
                                .testTag("wms_vaga_${vaga.resolvedEnderecoCompleto}"),
                        ) {
                            val titleColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                            val subColor = if (isSelected) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant
                            val badgeBg = if (isSelected) Color.White.copy(alpha = 0.24f) else slotColor
                            val badgeTextColor = if (isSelected) Color.White else WmsPalette.onSolidColor(slotColor)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = badgeBg,
                                    ) {
                                        Text(
                                            text = vaga.vagaCodigo,
                                            style = wmsMonoStyle(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = badgeTextColor,
                                            ),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                    val icon = when (vaga.statusEnum) {
                                        StatusVagaWms.LIVRE -> Icons.Filled.CheckCircle
                                        StatusVagaWms.OCUPADA -> Icons.Filled.Inventory2
                                        StatusVagaWms.BLOQUEADA -> Icons.Filled.Block
                                    }
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else slotColor,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                                if (vaga.isOcupada) {
                                    Text(
                                        text = vaga.sku.ifBlank { vaga.produtoNome.ifBlank { "Ocupada" } },
                                        style = wmsMonoStyle(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = titleColor,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${formatQuantidadeWms(vaga.quantidade)} ${vaga.unidade}",
                                        style = wmsMonoStyle(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = subColor,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text(
                                        text = vaga.statusEnum.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = subColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    if (rowVagas.size == 1 && vagas.size > 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
