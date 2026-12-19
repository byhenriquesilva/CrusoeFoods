package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private enum class SyncPillMode {
    SYNCED,
    SYNCING,
    OFFLINE,
}

@Composable
fun OfflineSyncBanner(
    isOnline: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    onRetrySyncClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val mode = when {
        !isOnline -> SyncPillMode.OFFLINE
        isSyncing || pendingSyncCount > 0 -> SyncPillMode.SYNCING
        else -> SyncPillMode.SYNCED
    }

    val label = when (mode) {
        SyncPillMode.OFFLINE -> if (pendingSyncCount > 0) {
            val word = if (pendingSyncCount == 1) "pendente" else "pendentes"
            "Offline • $pendingSyncCount $word"
        } else {
            "Offline"
        }
        SyncPillMode.SYNCING -> if (pendingSyncCount > 0) {
            "Enviando $pendingSyncCount..."
        } else {
            "Sincronizando..."
        }
        SyncPillMode.SYNCED -> "Sincronizado"
    }

    val containerColor = when (mode) {
        SyncPillMode.OFFLINE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
        SyncPillMode.SYNCING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        SyncPillMode.SYNCED -> Color.Transparent
    }
    val contentColor = when (mode) {
        SyncPillMode.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant
        SyncPillMode.SYNCING -> MaterialTheme.colorScheme.primary
        SyncPillMode.SYNCED -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }

    val isTappable = mode == SyncPillMode.SYNCING && onRetrySyncClick != null

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        AnimatedContent(
            targetState = Triple(mode, label, isTappable),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "sync_status_pill",
        ) { (currentMode, currentLabel, tappable) ->
            Surface(
                color = containerColor,
                shape = CircleShape,
                modifier = Modifier
                    .then(
                        if (tappable) {
                            Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { onRetrySyncClick?.invoke() }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("offline_sync_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (currentMode == SyncPillMode.SYNCED) 4.dp else 10.dp,
                        vertical = if (currentMode == SyncPillMode.SYNCED) 2.dp else 4.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    when (currentMode) {
                        SyncPillMode.SYNCING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                strokeWidth = 1.6.dp,
                                color = contentColor,
                            )
                        }
                        SyncPillMode.OFFLINE -> {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = "Sem conexão",
                                tint = contentColor,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        SyncPillMode.SYNCED -> {
                            Icon(
                                imageVector = Icons.Outlined.CloudDone,
                                contentDescription = "Dados sincronizados",
                                tint = contentColor,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    Text(
                        text = currentLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (currentMode == SyncPillMode.SYNCED) FontWeight.Normal else FontWeight.Medium,
                        ),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
