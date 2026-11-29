package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OfflineSyncBanner(
    isOnline: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    onRetrySyncClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visible = !isOnline || pendingSyncCount > 0 || isSyncing

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier,
    ) {
        val isOfflineMode = !isOnline
        val containerColor = if (isOfflineMode) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        }
        val contentColor = if (isOfflineMode) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.primary
        }
        val borderColor = if (isOfflineMode) {
            MaterialTheme.colorScheme.outline
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        }

        val message = when {
            isOfflineMode && pendingSyncCount > 0 -> {
                val itemWord = if (pendingSyncCount == 1) "item salvo localmente" else "itens salvos localmente"
                "Sem internet • $pendingSyncCount $itemWord aguardando conexão"
            }
            isOfflineMode -> {
                "Sem internet • Alterações serão salvas no dispositivo"
            }
            isSyncing || pendingSyncCount > 0 -> {
                if (pendingSyncCount > 0) {
                    "Conectado • Enviando $pendingSyncCount ${if (pendingSyncCount == 1) "item" else "itens"} para o banco..."
                } else {
                    "Sincronizando dados com o banco..."
                }
            }
            else -> ""
        }

        Surface(
            color = containerColor,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isOfflineMode && onRetrySyncClick != null) {
                        Modifier.clickable { onRetrySyncClick() }
                    } else {
                        Modifier
                    }
                )
                .testTag("offline_sync_banner"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!isOfflineMode && isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                } else {
                    Icon(
                        imageVector = if (isOfflineMode) Icons.Outlined.CloudOff else Icons.Outlined.CloudSync,
                        contentDescription = if (isOfflineMode) "Modo offline" else "Sincronizando dados",
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
