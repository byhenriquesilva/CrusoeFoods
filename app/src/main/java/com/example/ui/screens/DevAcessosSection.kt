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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContaConectada
import com.example.data.model.StatusAcessoConta
import com.example.data.model.TurnoLogDefaults
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.LocalSemanticColors

internal enum class DevAccessFilter(val label: String) {
    TODAS("Todas"),
    PENDENTES("Pendentes"),
    AUTORIZADAS("Autorizadas"),
    RESTRITAS("Restritas"),
}

@Composable
internal fun DevPendingRequestsBanner(
    pendingCount: Int,
    onOpenAcessos: () -> Unit,
) {
    Surface(
        onClick = onOpenAcessos,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("dev_pending_requests_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.HourglassTop,
                contentDescription = "Solicitações pendentes",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = if (pendingCount == 1) {
                    "1 solicitação de acesso aguardando revisão"
                } else {
                    "$pendingCount solicitações de acesso aguardando revisão"
                },
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = "Ir para Acessos",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun DevAccessSectionHeader(
    title: String,
    count: Int,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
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
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                ),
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
    val semantic = LocalSemanticColors.current
    val status = conta.resolvedStatusAcesso
    val isMainDev = TurnoLogDefaults.isDevEmail(conta.email)
    val displayName = conta.nome.trim().ifBlank { conta.email.trim() }.ifBlank { "Conta ${conta.resolvedUid.take(6)}" }
    val iniciais = displayName
        .split(Regex("[\\s._@-]+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "?" }

    val badgeBg = when {
        isMainDev -> MaterialTheme.colorScheme.primaryContainer
        status == StatusAcessoConta.PENDENTE -> MaterialTheme.colorScheme.primaryContainer
        status == StatusAcessoConta.AUTORIZADO -> semantic.retornoContainer
        status == StatusAcessoConta.RECUSADO -> semantic.saidaContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = when {
        isMainDev -> MaterialTheme.colorScheme.onPrimaryContainer
        status == StatusAcessoConta.PENDENTE -> MaterialTheme.colorScheme.onPrimaryContainer
        status == StatusAcessoConta.AUTORIZADO -> semantic.onRetornoContainer
        status == StatusAcessoConta.RECUSADO -> semantic.onSaidaContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (status == StatusAcessoConta.PENDENTE && !isMainDev) 1.5.dp else 1.dp,
            color = if (status == StatusAcessoConta.PENDENTE && !isMainDev) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dev_conta_card_${conta.resolvedUid}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                DevBadgePill(
                    text = if (isMainDev) "DEV" else status.label,
                    containerColor = badgeBg,
                    contentColor = badgeFg,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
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
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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
}

internal val DevManageAccountsIcon get() = Icons.Outlined.ManageAccounts
