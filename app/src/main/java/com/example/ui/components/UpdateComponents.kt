package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.update.GitHubReleaseInfo
import com.example.data.update.UpdateCheckUiState
import com.example.data.update.UpdateDownloadState
import com.example.data.update.formatFileSizePtBr
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import kotlin.math.roundToInt

sealed interface ApkInstallLaunchResult {
    data object Launched : ApkInstallLaunchResult
    data object NeedsUnknownSourcesPermission : ApkInstallLaunchResult
    data class Error(val message: String) : ApkInstallLaunchResult
}

fun instalarApkLocal(context: Context, apkFile: File): ApkInstallLaunchResult {
    if (!apkFile.exists() || apkFile.length() <= 0L) {
        return ApkInstallLaunchResult.Error("Arquivo de atualização não encontrado.")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        return ApkInstallLaunchResult.NeedsUnknownSourcesPermission
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        ApkInstallLaunchResult.Launched
    }.getOrElse { err ->
        ApkInstallLaunchResult.Error(
            err.localizedMessage ?: "Não foi possível abrir o instalador do sistema."
        )
    }
}

fun abrirPermissaoFontesDesconhecidasIntent(context: Context): Intent {
    val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
    } else {
        Settings.ACTION_SECURITY_SETTINGS
    }
    return Intent(action, Uri.parse("package:${context.packageName}"))
}

private fun formatarProgressoDownload(state: UpdateDownloadState.Downloading): String {
    val downloadedText = formatFileSizePtBr(state.bytesDownloaded) ?: "0 KB"
    val totalText = formatFileSizePtBr(state.totalBytes)
    val fraction = state.progressFraction
    return when {
        fraction != null && totalText != null -> {
            val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
            "Baixando em segundo plano... $pct% ($downloadedText / $totalText)"
        }
        else -> "Baixando em segundo plano... ($downloadedText)"
    }
}

@Composable
fun UpdateAvailableBanner(
    updateState: UpdateCheckUiState,
    onBaixarAtualizacaoClick: () -> Unit,
    onCancelarDownloadClick: () -> Unit,
    onVerDetalhesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val release = updateState.latestRelease
    val downloadState = updateState.downloadState
    AnimatedVisibility(
        visible = release != null && release.isUpdateAvailable,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        if (release != null && release.isUpdateAvailable) {
            val sizeText = formatFileSizePtBr(release.apkSizeBytes)?.let { " • $it" }.orEmpty()
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onVerDetalhesClick)
                    .testTag("update_available_banner"),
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
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = "Atualização disponível",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Atualização disponível: v${release.versionLabel}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Versão atual v${updateState.currentVersion}$sizeText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    when (downloadState) {
                        is UpdateDownloadState.Downloading -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val fraction = downloadState.progressFraction
                                if (fraction != null) {
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("download_progress_indicator"),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("download_progress_indicator"),
                                    )
                                }
                                Text(
                                    text = formatarProgressoDownload(downloadState),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                OutlinedButton(
                                    onClick = onCancelarDownloadClick,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("cancelar_download_banner_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Cancelar download")
                                }
                            }
                        }

                        is UpdateDownloadState.ReadyToInstall -> {
                            Text(
                                text = "Download concluído (${downloadState.fileName}). Pronto para instalar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onBaixarAtualizacaoClick,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("instalar_atualizacao_banner_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.InstallMobile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Instalar atualização")
                                }
                                TextButton(
                                    onClick = onVerDetalhesClick,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Detalhes")
                                }
                            }
                        }

                        is UpdateDownloadState.Error -> {
                            Text(
                                text = downloadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onBaixarAtualizacaoClick,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("baixar_atualizacao_banner_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Tentar novamente")
                                }
                                TextButton(
                                    onClick = onVerDetalhesClick,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Detalhes")
                                }
                            }
                        }

                        UpdateDownloadState.Idle -> {
                            if (release.releaseNotes.isNotBlank()) {
                                Text(
                                    text = release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onBaixarAtualizacaoClick,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("baixar_atualizacao_banner_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Baixar e atualizar")
                                }
                                TextButton(
                                    onClick = onVerDetalhesClick,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Detalhes")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    currentVersion: String,
    release: GitHubReleaseInfo,
    downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    onBaixarAtualizacaoClick: () -> Unit,
    onCancelarDownloadClick: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sizeText = formatFileSizePtBr(release.apkSizeBytes)?.let { " ($it)" }.orEmpty()
    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val isReady = downloadState is UpdateDownloadState.ReadyToInstall

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isReady) Icons.Filled.InstallMobile else Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = if (isReady) "Atualização pronta para instalar" else "Nova atualização disponível",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "v$currentVersion  →  v${release.versionLabel}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (release.title.isNotBlank()) {
                            Text(
                                text = release.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (!release.apkFileName.isNullOrBlank()) {
                            Text(
                                text = "Arquivo: ${release.apkFileName}$sizeText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        val fraction = downloadState.progressFraction
                        if (fraction != null) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dialog_download_progress"),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dialog_download_progress"),
                            )
                        }
                        Text(
                            text = formatarProgressoDownload(downloadState),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        Text(
                            text = "O pacote foi baixado em segundo plano. Toque em Instalar atualização para confirmar a atualização do aplicativo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    UpdateDownloadState.Idle -> Unit
                }

                Text(
                    text = release.releaseNotes.ifBlank {
                        "Uma nova versão está publicada e pronta para ser baixada em segundo plano."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (isDownloading) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ocultar_dialog_download_button"),
                ) {
                    Text("Continuar em segundo plano")
                }
            } else {
                Button(
                    onClick = onBaixarAtualizacaoClick,
                    modifier = Modifier.testTag("baixar_atualizacao_dialog_button"),
                ) {
                    Icon(
                        imageVector = if (isReady) Icons.Filled.InstallMobile else Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (isReady) "Instalar atualização" else "Baixar e atualizar")
                }
            }
        },
        dismissButton = {
            if (isDownloading) {
                TextButton(
                    onClick = onCancelarDownloadClick,
                    modifier = Modifier.testTag("cancelar_download_dialog_button"),
                ) {
                    Text("Cancelar")
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dispensar_atualizacao_dialog_button"),
                ) {
                    Text("Agora não")
                }
            }
        },
        modifier = Modifier.testTag("atualizacao_disponivel_dialog"),
    )
}

@Composable
fun PermissaoInstalarApkDialog(
    onPermitirClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.InstallMobile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("Permitir instalação de atualizações") },
        text = {
            Text(
                text = "A atualização já foi baixada. Para concluir, ative a permissão de instalação para o Crusoé Foods nas configurações do Android.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onPermitirClick,
                modifier = Modifier.testTag("permitir_instalacao_apk_button"),
            ) {
                Text("Permitir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Agora não")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtualizacoesGitHubBottomSheet(
    updateState: UpdateCheckUiState,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onVerificarAgora: () -> Unit,
    onBaixarAtualizacao: () -> Unit,
    onCancelarDownload: () -> Unit = {},
    onSalvarRepositorioGithub: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var repoInput by remember(updateState.repoSlug) { mutableStateOf(updateState.repoSlug) }
    val release = updateState.latestRelease
    val downloadState = updateState.downloadState

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
                .testTag("atualizacoes_github_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Atualizações do aplicativo",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Versão instalada: v${updateState.currentVersion}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when {
                        updateState.isChecking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Verificando nova versão disponível...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }

                        release != null && release.isUpdateAvailable -> {
                            val sizePart = formatFileSizePtBr(release.apkSizeBytes)?.let { " ($it)" }.orEmpty()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Nova versão disponível: v${release.versionLabel}$sizePart",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (release.releaseNotes.isNotBlank()) {
                                Text(
                                    text = release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            when (downloadState) {
                                is UpdateDownloadState.Downloading -> {
                                    val fraction = downloadState.progressFraction
                                    if (fraction != null) {
                                        LinearProgressIndicator(
                                            progress = { fraction },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    Text(
                                        text = formatarProgressoDownload(downloadState),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    OutlinedButton(
                                        onClick = onCancelarDownload,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                    ) {
                                        Text("Cancelar download")
                                    }
                                }

                                is UpdateDownloadState.ReadyToInstall -> {
                                    Text(
                                        text = "Pacote pronto: ${downloadState.fileName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Button(
                                        onClick = onBaixarAtualizacao,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("baixar_atualizacao_sheet_button"),
                                    ) {
                                        Icon(Icons.Filled.InstallMobile, contentDescription = null)
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Instalar atualização")
                                    }
                                }

                                is UpdateDownloadState.Error -> {
                                    Text(
                                        text = downloadState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    Button(
                                        onClick = onBaixarAtualizacao,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("baixar_atualizacao_sheet_button"),
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null)
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Tentar novamente")
                                    }
                                }

                                UpdateDownloadState.Idle -> {
                                    Button(
                                        onClick = onBaixarAtualizacao,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("baixar_atualizacao_sheet_button"),
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null)
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Baixar e atualizar")
                                    }
                                }
                            }
                        }

                        release != null -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Você já está na versão mais recente (v${release.versionLabel}).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        updateState.repoSlug.isBlank() -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (isAdmin) {
                                        "Configure abaixo o repositório do GitHub onde os lançamentos (Releases) são publicados."
                                    } else {
                                        "Nenhuma fonte de atualizações configurada pelo administrador."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = "Toque em Verificar atualizações agora para buscar novas versões.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!updateState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = updateState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("atualizacoes_error_text"),
                        )
                    }
                }
            }

            if (updateState.repoSlug.isNotBlank()) {
                OutlinedButton(
                    onClick = onVerificarAgora,
                    enabled = !updateState.isChecking,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("verificar_atualizacao_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Verificar atualizações agora")
                }
            }

            if (isAdmin) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Repositório de Releases (GitHub)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Informe usuario/repositorio ou cole o link do repositório no GitHub. Todos os aparelhos passarão a verificar e baixar novas versões em segundo plano.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("Repositório GitHub") },
                        placeholder = { Text("Ex.: usuario/crusoe-foods") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input"),
                    )
                    Button(
                        onClick = { onSalvarRepositorioGithub(repoInput) },
                        enabled = !updateState.isChecking,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("salvar_github_repo_button"),
                    ) {
                        Text("Salvar e verificar")
                    }
                }
            }
        }
    }
}
