package com.example.ui.wms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ModuloWms
import com.example.data.model.MovimentacaoWms
import com.example.data.model.TipoMovimentacaoWms
import com.example.data.model.formatQuantidadeWms
import com.example.ui.components.formatTimestampShort

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WmsHistoricoBottomSheet(
    modulo: ModuloWms,
    movimentacoes: List<MovimentacaoWms>,
    isExporting: Boolean,
    onExportExcel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filtroTipo by remember { mutableStateOf<TipoMovimentacaoWms?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filtradas = remember(movimentacoes, filtroTipo, searchQuery) {
        val q = searchQuery.trim().lowercase()
        movimentacoes.filter { mov ->
            val matchTipo = filtroTipo == null || mov.tipoEnum == filtroTipo
            val matchSearch = q.isEmpty() ||
                mov.sku.lowercase().contains(q) ||
                mov.produtoNome.lowercase().contains(q) ||
                mov.enderecoOrigem.lowercase().contains(q) ||
                mov.enderecoDestino.lowercase().contains(q) ||
                mov.lote.lowercase().contains(q) ||
                mov.usuarioNome.lowercase().contains(q) ||
                mov.usuarioEmail.lowercase().contains(q)
            matchTipo && matchSearch
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "Histórico • ${modulo.label}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${filtradas.size} movimentação(ões)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(
                    onClick = onExportExcel,
                    enabled = !isExporting,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wms_historico_export_excel"),
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isExporting) "Gerando..." else "Excel")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar SKU, produto, endereço ou autor") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = filtroTipo == null,
                    onClick = { filtroTipo = null },
                    label = { Text("Todos") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                TipoMovimentacaoWms.entries.forEach { tipo ->
                    FilterChip(
                        selected = filtroTipo == tipo,
                        onClick = { filtroTipo = if (filtroTipo == tipo) null else tipo },
                        label = { Text(tipo.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (filtradas.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Nenhuma movimentação encontrada neste filtro.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtradas, key = { it.id.ifBlank { "${it.tipo}_${it.criadoEm}_${it.enderecoDestino}_${it.enderecoOrigem}" } }) { mov ->
                        WmsMovimentacaoItemCard(mov)
                    }
                }
            }
        }
    }
}

@Composable
private fun WmsMovimentacaoItemCard(mov: MovimentacaoWms) {
    val badgeColor = when (mov.tipoEnum) {
        TipoMovimentacaoWms.ENTRADA -> WmsPalette.Livre
        TipoMovimentacaoWms.SAIDA -> WmsPalette.Ocupada
        TipoMovimentacaoWms.TRANSFERENCIA -> WmsPalette.Selecionada
        TipoMovimentacaoWms.AJUSTE -> WmsPalette.Parcial
        TipoMovimentacaoWms.BLOQUEIO, TipoMovimentacaoWms.DESBLOQUEIO -> WmsPalette.Bloqueada
    }
    val rotaEndereco = when {
        mov.enderecoOrigem.isNotBlank() && mov.enderecoDestino.isNotBlank() ->
            "${mov.enderecoOrigem} → ${mov.enderecoDestino}"
        mov.enderecoDestino.isNotBlank() -> mov.enderecoDestino
        mov.enderecoOrigem.isNotBlank() -> mov.enderecoOrigem
        else -> "—"
    }
    val autor = mov.usuarioNome.ifBlank { mov.usuarioEmail }.ifBlank { "Usuário" }
    val dataStr = formatTimestampShort(mov.criadoEm)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WmsPalette.softContainer(badgeColor),
                ) {
                    Text(
                        text = mov.tipoEnum.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (badgeColor == WmsPalette.Parcial) Color(0xFF92400E) else badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = dataStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = rotaEndereco,
                style = wmsMonoStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            )
            if (mov.produtoNome.isNotBlank() || mov.sku.isNotBlank()) {
                Text(
                    text = "${mov.sku.ifBlank { "S/SKU" }} • ${mov.produtoNome} (${formatQuantidadeWms(mov.quantidade)} ${mov.unidade})",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (mov.observacao.isNotBlank()) {
                Text(
                    text = mov.observacao,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Por: $autor",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
