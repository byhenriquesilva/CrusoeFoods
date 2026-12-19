package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContaConectada
import com.example.data.model.StatusAcessoConta
import com.example.data.model.TurnoLogDefaults
import com.example.ui.components.formatTimestampShort

@Composable
internal fun DevPendingRequestsBanner(
    pendingCount: Int,
    onOpenAcessos: () -> Unit,
) {
    Surface(
        onClick = onOpenAcessos,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("dev_pending_requests_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.HourglassTop,
                contentDescription = "Solicitações pendentes",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pendingCount == 1) {
                        "1 nova solicitação de conta aguardando aprovação"
                    } else {
                        "$pendingCount novas solicitações aguardando aprovação"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Toque para revisar, aprovar ou recusar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
internal fun DevAccessSectionHeader(
    title: String,
    count: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun DevContaAcessoCard(
    conta: ContaConectada,
    isUpdating: Boolean,
    onAprovarClick: () -> Unit,
    onRecusarClick: () -> Unit,
    onRevogarClick: () -> Unit,
    onRestaurarClick: () -> Unit,
) {
    val status = conta.resolvedStatusAcesso
    val isMainDev = TurnoLogDefaults.isDevEmail(conta.email)
    val displayName = conta.nome.trim().ifBlank { conta.email.trim() }.ifBlank { "Conta ${conta.resolvedUid.take(6)}" }
    val iniciais = displayName
        .split(Regex("[\\s._@-]+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "?" }

    val badgeBg = when (status) {
        StatusAcessoConta.PENDENTE -> MaterialTheme.colorScheme.primaryContainer
        StatusAcessoConta.AUTORIZADO -> MaterialTheme.colorScheme.secondaryContainer
        StatusAcessoConta.RECUSADO -> MaterialTheme.colorScheme.tertiaryContainer
        StatusAcessoConta.REVOGADO -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = when (status) {
        StatusAcessoConta.PENDENTE -> MaterialTheme.colorScheme.onPrimaryContainer
        StatusAcessoConta.AUTORIZADO -> MaterialTheme.colorScheme.onSecondaryContainer
        StatusAcessoConta.RECUSADO -> MaterialTheme.colorScheme.onTertiaryContainer
        StatusAcessoConta.REVOGADO -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (status == StatusAcessoConta.PENDENTE) 1.5.dp else 1.dp,
            color = if (status == StatusAcessoConta.PENDENTE) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dev_conta_card_${conta.resolvedUid}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(badgeBg, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = iniciais,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = badgeFg,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (conta.email.isNotBlank()) {
                        Text(
                            text = conta.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(color = badgeBg, shape = CircleShape) {
                    Text(
                        text = if (isMainDev) "DEV" else status.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Cargo: ${conta.resolvedCargo.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val dataRef = when (status) {
                    StatusAcessoConta.PENDENTE -> conta.solicitadoEm ?: conta.ultimoAcessoEm
                    else -> conta.statusAtualizadoEm ?: conta.ultimoAcessoEm
                }
                dataRef?.let {
                    Text(
                        text = formatTimestampShort(it),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!isMainDev) {
                when (status) {
                    StatusAcessoConta.PENDENTE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onRecusarClick,
                                enabled = !isUpdating,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dev_refuse_account_${conta.resolvedUid}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Recusar", maxLines = 1)
                            }
                            Button(
                                onClick = onAprovarClick,
                                enabled = !isUpdating,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dev_approve_account_${conta.resolvedUid}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Aprovar", maxLines = 1)
                            }
                        }
                    }
                    StatusAcessoConta.AUTORIZADO -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            OutlinedButton(
                                onClick = onRevogarClick,
                                enabled = !isUpdating,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dev_revoke_account_${conta.resolvedUid}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Revogar acesso", maxLines = 1)
                            }
                        }
                    }
                    StatusAcessoConta.RECUSADO, StatusAcessoConta.REVOGADO -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            FilledTonalButton(
                                onClick = onRestaurarClick,
                                enabled = !isUpdating,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dev_restore_account_${conta.resolvedUid}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (status == StatusAcessoConta.REVOGADO) "Restaurar acesso" else "Autorizar conta",
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val DevManageAccountsIcon get() = Icons.Outlined.ManageAccounts
