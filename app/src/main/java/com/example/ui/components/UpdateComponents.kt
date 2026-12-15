package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import java.security.MessageDigest
import kotlin.math.roundToInt

sealed interface ApkSignatureCheckResult {
    data object Matched : ApkSignatureCheckResult
    data class PackageMismatch(val archivePackageName: String) : ApkSignatureCheckResult
    data class CertificateMismatch(
        val installedSha256: String,
        val archiveSha256: String,
    ) : ApkSignatureCheckResult
    data object UnreadableArchive : ApkSignatureCheckResult
    data object UnreadableInstalled : ApkSignatureCheckResult
}

sealed interface ApkInstallLaunchResult {
    data object Launched : ApkInstallLaunchResult
    data object NeedsUnknownSourcesPermission : ApkInstallLaunchResult
    data class CertificateMismatch(
        val apkFile: File,
        val installedSha256: String,
        val archiveSha256: String,
    ) : ApkInstallLaunchResult
    data class Error(val message: String) : ApkInstallLaunchResult
}

internal fun sha256Fingerprint(certBytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
    return digest.joinToString(":") { byte -> "%02X".format(byte) }
}

@Suppress("DEPRECATION")
private fun extrairCertificadosPackageInfo(info: PackageInfo?): List<ByteArray> {
    if (info == null) return emptyList()
    val certsByHash = linkedMapOf<String, ByteArray>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val signingInfo = info.signingInfo
        signingInfo?.apkContentsSigners?.forEach { sig ->
            val bytes = sig.toByteArray()
            if (bytes.isNotEmpty()) {
                certsByHash.putIfAbsent(sha256Fingerprint(bytes), bytes)
            }
        }
        signingInfo?.signingCertificateHistory?.forEach { sig ->
            val bytes = sig.toByteArray()
            if (bytes.isNotEmpty()) {
                certsByHash.putIfAbsent(sha256Fingerprint(bytes), bytes)
            }
        }
    }
    info.signatures?.forEach { sig ->
        val bytes = sig.toByteArray()
        if (bytes.isNotEmpty()) {
            certsByHash.putIfAbsent(sha256Fingerprint(bytes), bytes)
        }
    }
    return certsByHash.values.toList()
}

@Suppress("DEPRECATION")
private fun assinaturaFlagsCandidatas(): List<Int> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        listOf(
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
            PackageManager.GET_SIGNING_CERTIFICATES,
            PackageManager.GET_SIGNATURES,
        )
    } else {
        listOf(PackageManager.GET_SIGNATURES)
    }
}

/**
 * Compara o certificado do APK baixado com o certificado do app instalado,
 * tentando as flags modernas (API 28+) e legadas (v1) para evitar falsos negativos.
 */
@Suppress("DEPRECATION")
fun diagnosticarAssinaturaApk(context: Context, apkFile: File): ApkSignatureCheckResult {
    return runCatching {
        val pm = context.packageManager
        val flagsList = assinaturaFlagsCandidatas()

        val installedCerts = flagsList.asSequence()
            .mapNotNull { flags ->
                runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
            }
            .flatMap { extrairCertificadosPackageInfo(it).asSequence() }
            .associateBy { sha256Fingerprint(it) }

        if (installedCerts.isEmpty()) {
            return@runCatching ApkSignatureCheckResult.UnreadableInstalled
        }

        var firstArchiveInfo: PackageInfo? = null
        val archiveCerts = linkedMapOf<String, ByteArray>()
        for (flags in flagsList) {
            val archive = runCatching {
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }.getOrNull()
            if (archive != null && firstArchiveInfo == null) {
                firstArchiveInfo = archive
            }
            extrairCertificadosPackageInfo(archive).forEach { bytes ->
                archiveCerts.putIfAbsent(sha256Fingerprint(bytes), bytes)
            }
            if (archiveCerts.isNotEmpty()) break
        }

        val archiveInfo = firstArchiveInfo ?: return@runCatching ApkSignatureCheckResult.UnreadableArchive
        val archivePkg = archiveInfo.packageName
        if (!archivePkg.isNullOrBlank() && archivePkg != context.packageName) {
            return@runCatching ApkSignatureCheckResult.PackageMismatch(archivePkg)
        }

        if (archiveCerts.isEmpty()) {
            return@runCatching ApkSignatureCheckResult.UnreadableArchive
        }

        val hasMatch = archiveCerts.keys.any { it in installedCerts.keys }
        if (hasMatch) {
            ApkSignatureCheckResult.Matched
        } else {
            ApkSignatureCheckResult.CertificateMismatch(
                installedSha256 = installedCerts.keys.first(),
                archiveSha256 = archiveCerts.keys.first(),
            )
        }
    }.getOrDefault(ApkSignatureCheckResult.UnreadableArchive)
}

/**
 * Verifica se o APK baixado está assinado com o mesmo certificado do app instalado.
 */
fun verificaAssinaturaApk(context: Context, apkFile: File): Boolean =
    diagnosticarAssinaturaApk(context, apkFile) is ApkSignatureCheckResult.Matched

fun instalarApkLocal(
    context: Context,
    apkFile: File,
    signatureChecker: (Context, File) -> ApkSignatureCheckResult = ::diagnosticarAssinaturaApk,
): ApkInstallLaunchResult {
    if (!apkFile.exists() || apkFile.length() <= 0L) {
        return ApkInstallLaunchResult.Error("Arquivo de atualização não encontrado.")
    }
    when (val check = signatureChecker(context, apkFile)) {
        ApkSignatureCheckResult.Matched -> Unit
        is ApkSignatureCheckResult.CertificateMismatch -> {
            return ApkInstallLaunchResult.CertificateMismatch(
                apkFile = apkFile,
                installedSha256 = check.installedSha256,
                archiveSha256 = check.archiveSha256,
            )
        }
        is ApkSignatureCheckResult.PackageMismatch -> {
            return ApkInstallLaunchResult.Error(
                "O arquivo baixado pertence a outro aplicativo (${check.archivePackageName}) e não pode atualizar o Crusoé Foods."
            )
        }
        ApkSignatureCheckResult.UnreadableArchive -> {
            return ApkInstallLaunchResult.Error(
                "Não foi possível validar o arquivo APK baixado (arquivo corrompido ou sem assinatura). Tente baixar novamente."
            )
        }
        ApkSignatureCheckResult.UnreadableInstalled -> {
            return ApkInstallLaunchResult.Error(
                "Não foi possível verificar o certificado do aplicativo instalado."
            )
        }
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
                                        .heightIn(min = 44.dp)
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
                            UpdateBannerActionRow(
                                primaryText = "Instalar atualização",
                                primaryIcon = Icons.Filled.InstallMobile,
                                primaryTestTag = "instalar_atualizacao_banner_button",
                                onPrimaryClick = onBaixarAtualizacaoClick,
                                onVerDetalhesClick = onVerDetalhesClick,
                            )
                        }

                        is UpdateDownloadState.Error -> {
                            Text(
                                text = downloadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            UpdateBannerActionRow(
                                primaryText = "Tentar novamente",
                                primaryIcon = Icons.Filled.Download,
                                primaryTestTag = "baixar_atualizacao_banner_button",
                                onPrimaryClick = onBaixarAtualizacaoClick,
                                onVerDetalhesClick = onVerDetalhesClick,
                            )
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
                            UpdateBannerActionRow(
                                primaryText = "Baixar e atualizar",
                                primaryIcon = Icons.Filled.Download,
                                primaryTestTag = "baixar_atualizacao_banner_button",
                                onPrimaryClick = onBaixarAtualizacaoClick,
                                onVerDetalhesClick = onVerDetalhesClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBannerActionRow(
    primaryText: String,
    primaryIcon: ImageVector,
    primaryTestTag: String,
    onPrimaryClick: () -> Unit,
    onVerDetalhesClick: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackButtons = maxWidth < 310.dp
        if (stackButtons) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onPrimaryClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(primaryTestTag),
                ) {
                    Icon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                    onClick = onVerDetalhesClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Detalhes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onPrimaryClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(primaryTestTag),
                ) {
                    Icon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                    onClick = onVerDetalhesClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Detalhes", maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
fun AssinaturaIncompativelDialog(
    apkFileName: String,
    installedSha256: String,
    archiveSha256: String,
    onSalvarApkClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = "Assinatura do APK diferente",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "O Android não permite substituir um aplicativo diretamente quando o APK instalado usa um certificado diferente do APK baixado (por exemplo, versão Debug/teste instalada no aparelho vs versão Release do GitHub).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = "Como atualizar agora:",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "1. Toque em \"Salvar APK no aparelho\" para guardar o instalador antes de remover o app atual.\n" +
                        "2. Desinstale o aplicativo atual e abra o APK salvo pelo gerenciador de arquivos.\n" +
                        "Seus registros na nuvem continuam salvos na sua conta Google.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Arquivo: $apkFileName",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Certificado instalado (SHA-256):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = installedSha256,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("certificado_instalado_sha256"),
                        )
                        Text(
                            text = "Certificado do APK baixado (SHA-256):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = archiveSha256,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("certificado_baixado_sha256"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSalvarApkClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("salvar_apk_incompativel_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Salvar APK no aparelho")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("fechar_assinatura_incompativel_button"),
            ) {
                Text("Fechar")
            }
        },
        modifier = Modifier.testTag("assinatura_incompativel_dialog"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtualizacoesGitHubBottomSheet(
    updateState: UpdateCheckUiState,
    @Suppress("UNUSED_PARAMETER") isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onVerificarAgora: () -> Unit,
    onBaixarAtualizacao: () -> Unit,
    onCancelarDownload: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onSalvarRepositorioGithub: (String) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val release = updateState.latestRelease
    val downloadState = updateState.downloadState

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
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
                                            .heightIn(min = 48.dp),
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
                                            .heightIn(min = 48.dp)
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
                                            .heightIn(min = 48.dp)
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
                                            .heightIn(min = 48.dp)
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
                                    text = "Nenhuma fonte de atualizações disponível no momento.",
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
                        .heightIn(min = 48.dp)
                        .testTag("verificar_atualizacao_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Verificar atualizações agora")
                }
            }
        }
    }
}
