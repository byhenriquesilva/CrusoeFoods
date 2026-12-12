package com.example.data.update

import com.crusoefoods.BuildConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

@IgnoreExtraProperties
data class AtualizacaoConfig(
    @DocumentId val id: String = "",
    val githubRepo: String = "",
    val atualizadoPorEmail: String = "",
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
)

data class GitHubReleaseInfo(
    val tagName: String,
    val versionLabel: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long? = null,
    val publishedAtIso: String = "",
    val isPrerelease: Boolean = false,
    val isUpdateAvailable: Boolean = false,
) {
    val downloadUrl: String
        get() = apkDownloadUrl?.takeIf { it.isNotBlank() } ?: htmlUrl
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : UpdateDownloadState {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }
    data class ReadyToInstall(
        val filePath: String,
        val fileName: String,
    ) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

data class UpdateCheckUiState(
    val repoSlug: String = "",
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val isChecking: Boolean = false,
    val latestRelease: GitHubReleaseInfo? = null,
    val errorMessage: String? = null,
    val lastCheckedAtMillis: Long? = null,
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
) {
    val hasUpdate: Boolean
        get() = latestRelease?.isUpdateAvailable == true
}

interface ApkDownloader {
    suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long?,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ): Result<File>
}

class AndroidApkDownloader(
    private val cacheDir: File,
    private val userAgent: String = "CrusoeFoods-Android/${BuildConfig.VERSION_NAME}",
) : ApkDownloader {
    override suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long?,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isTrustedDownloadUrl(downloadUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Link de download inválido. Utilize apenas endereços HTTPS.")
            )
        }

        val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
        val safeName = sanitizeApkFileName(fileName)
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")

        // Remove downloads antigos do cache para não acumular arquivos
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.absolutePath != tempFile.absolutePath) {
                runCatching { existing.delete() }
            }
        }
        if (tempFile.exists()) {
            runCatching { tempFile.delete() }
        }

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(downloadUrl, maxRedirects = 6)
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                return@withContext Result.failure(
                    IOException("Falha ao baixar atualização (HTTP $statusCode).")
                )
            }

            val headerLength = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val totalBytes = when {
                headerLength > 0L -> headerLength
                expectedSizeBytes != null && expectedSizeBytes > 0L -> expectedSizeBytes
                else -> -1L
            }

            var downloaded = 0L
            var lastReported = 0L
            onProgress(0L, totalBytes)

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 65_536L || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastReported = downloaded
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 2L || !hasZipMagicHeader(tempFile)) {
                runCatching { tempFile.delete() }
                return@withContext Result.failure(
                    IOException("O arquivo baixado não é um pacote APK válido.")
                )
            }

            if (targetFile.exists()) {
                runCatching { targetFile.delete() }
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                runCatching { tempFile.delete() }
            }
            onProgress(downloaded, totalBytes.coerceAtLeast(downloaded))
            Result.success(targetFile)
        } catch (e: CancellationException) {
            runCatching { tempFile.delete() }
            throw e
        } catch (e: IOException) {
            runCatching { tempFile.delete() }
            Result.failure(IOException("Erro de conexão ao baixar atualização.", e))
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String, maxRedirects: Int): HttpURLConnection {
        var currentUrl = startUrl
        repeat(maxRedirects) {
            if (!isTrustedDownloadUrl(currentUrl)) {
                throw IOException("Redirecionamento para URL não suportada.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 12_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/octet-stream, application/vnd.android.package-archive, */*")
                setRequestProperty("User-Agent", userAgent)
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty().trim()
                conn.disconnect()
                if (location.isBlank()) {
                    throw IOException("Redirecionamento inválido do GitHub.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Muitos redirecionamentos ao baixar o APK.")
    }

    private fun hasZipMagicHeader(file: File): Boolean =
        runCatching {
            file.inputStream().use { stream ->
                val b0 = stream.read()
                val b1 = stream.read()
                b0 == 0x50 && b1 == 0x4B // 'P', 'K'
            }
        }.getOrDefault(false)

    private fun sanitizeApkFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "atualizacao.apk" }
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }
}

interface GitHubReleaseFetcher {
    suspend fun fetchLatestRelease(
        repoSlug: String,
        currentVersion: String,
    ): Result<GitHubReleaseInfo>
}

object DefaultGitHubReleaseFetcher : GitHubReleaseFetcher {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    override suspend fun fetchLatestRelease(
        repoSlug: String,
        currentVersion: String,
    ): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        val normalizedRepo = parseGitHubRepoSlug(repoSlug)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Repositório do GitHub inválido. Use o formato usuario/repositorio.")
            )

        try {
            val latestEndpoint = "https://api.github.com/repos/$normalizedRepo/releases/latest"
            val latestResponse = executeGet(latestEndpoint, currentVersion)

            when (latestResponse.statusCode) {
                in 200..299 -> {
                    val parsed = parseGitHubReleaseJson(latestResponse.body, currentVersion)
                        ?: return@withContext Result.failure(
                            IllegalStateException("Não foi possível interpretar a resposta do GitHub.")
                        )
                    Result.success(parsed)
                }

                404 -> {
                    // Fallback: repositório pode ter apenas releases listadas sem flag "latest"
                    val listEndpoint = "https://api.github.com/repos/$normalizedRepo/releases?per_page=5"
                    val listResponse = executeGet(listEndpoint, currentVersion)
                    if (listResponse.statusCode in 200..299) {
                        val parsed = parseGitHubReleasesArrayJson(listResponse.body, currentVersion)
                        if (parsed != null) {
                            Result.success(parsed)
                        } else {
                            Result.failure(
                                IllegalStateException("Nenhuma versão publicada encontrada em $normalizedRepo.")
                            )
                        }
                    } else if (listResponse.statusCode == 404) {
                        Result.failure(
                            IllegalStateException("Repositório $normalizedRepo não encontrado ou privado no GitHub.")
                        )
                    } else {
                        Result.failure(
                            IllegalStateException("Erro ao consultar GitHub (HTTP ${listResponse.statusCode}).")
                        )
                    }
                }

                403 -> Result.failure(
                    IllegalStateException("Limite temporário de consultas ao GitHub atingido. Tente novamente em instantes.")
                )

                else -> Result.failure(
                    IllegalStateException("Erro ao consultar GitHub (HTTP ${latestResponse.statusCode}).")
                )
            }
        } catch (e: IOException) {
            Result.failure(
                IOException("Não foi possível conectar ao GitHub. Verifique sua conexão.", e)
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class HttpResult(val statusCode: Int, val body: String)

    private fun executeGet(urlString: String, currentVersion: String): HttpResult {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "CrusoeFoods-Android/$currentVersion")
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResult(code, body)
        } finally {
            connection.disconnect()
        }
    }
}

private val GITHUB_SLUG_REGEX = Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$")

fun parseGitHubRepoSlug(input: String): String? {
    val trimmed = input.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trim()

    if (trimmed.isBlank()) return null

    val pathPart = when {
        trimmed.startsWith("github.com/", ignoreCase = true) -> trimmed.substringAfter("/")
        else -> trimmed
    }.trim('/')

    val segments = pathPart.split('/').filter { it.isNotBlank() }
    if (segments.size < 2) return null

    val owner = segments[0].trim()
    val repo = segments[1].removeSuffix(".git").trim()
    val slug = "$owner/$repo"
    return slug.takeIf { GITHUB_SLUG_REGEX.matches(it) }
}

fun normalizeVersionLabel(version: String): String =
    version.trim().removePrefix("v").removePrefix("V").trim()

/**
 * Compara versões semânticas (ex.: "1.0" vs "v1.0.1" -> negativo).
 * Retorna < 0 se currentVersion < remoteVersion, 0 se equivalentes, > 0 se currentVersion > remoteVersion.
 */
fun compareSemanticVersions(currentVersion: String, remoteVersion: String): Int {
    val currentParsed = parseVersionParts(currentVersion)
    val remoteParsed = parseVersionParts(remoteVersion)

    if (currentParsed.numbers.isEmpty() && remoteParsed.numbers.isEmpty()) {
        return normalizeVersionLabel(currentVersion).compareTo(normalizeVersionLabel(remoteVersion), ignoreCase = true)
    }

    val maxLen = maxOf(currentParsed.numbers.size, remoteParsed.numbers.size)
    for (i in 0 until maxLen) {
        val a = currentParsed.numbers.getOrElse(i) { 0 }
        val b = remoteParsed.numbers.getOrElse(i) { 0 }
        if (a != b) return a.compareTo(b)
    }

    return when {
        currentParsed.prerelease == remoteParsed.prerelease -> 0
        currentParsed.prerelease.isEmpty() -> 1 // release estável é mais nova que pre-release
        remoteParsed.prerelease.isEmpty() -> -1
        else -> currentParsed.prerelease.compareTo(remoteParsed.prerelease, ignoreCase = true)
    }
}

private data class ParsedVersion(
    val numbers: List<Long>,
    val prerelease: String,
)

private fun parseVersionParts(raw: String): ParsedVersion {
    val cleaned = normalizeVersionLabel(raw)
        .substringBefore("+")
        .trim()
    if (cleaned.isBlank()) return ParsedVersion(emptyList(), "")

    val dashIdx = cleaned.indexOf('-')
    val corePart = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
    val prePart = if (dashIdx >= 0) cleaned.substring(dashIdx + 1).trim() else ""

    val numbers = corePart.split('.')
        .mapNotNull { segment ->
            val digits = segment.takeWhile { it.isDigit() }
            digits.toLongOrNull()
        }
    return ParsedVersion(numbers = numbers, prerelease = prePart)
}

fun parseGitHubReleaseJson(
    jsonString: String,
    currentVersion: String,
): GitHubReleaseInfo? {
    if (jsonString.isBlank()) return null
    return runCatching {
        parseReleaseObject(JSONObject(jsonString), currentVersion)
    }.getOrNull()
}

fun parseGitHubReleasesArrayJson(
    jsonString: String,
    currentVersion: String,
): GitHubReleaseInfo? {
    if (jsonString.isBlank()) return null
    return runCatching {
        val array = JSONArray(jsonString)
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = parseReleaseObject(obj, currentVersion)
            if (parsed != null) return@runCatching parsed
        }
        null
    }.getOrNull()
}

private fun parseReleaseObject(
    obj: JSONObject,
    currentVersion: String,
): GitHubReleaseInfo? {
    val isDraft = obj.optBoolean("draft", false)
    if (isDraft) return null

    val tagName = obj.optString("tag_name").trim()
    if (tagName.isBlank()) return null

    val isPrerelease = obj.optBoolean("prerelease", false)
    val versionLabel = normalizeVersionLabel(tagName).ifBlank { tagName }
    val rawName = obj.optString("name").trim()
    val title = rawName.ifBlank { "Versão $versionLabel" }
    val releaseNotes = obj.optString("body").trim()
    val htmlUrl = obj.optString("html_url").trim()
    val publishedAt = obj.optString("published_at").trim()

    var apkDownloadUrl: String? = null
    var apkFileName: String? = null
    var apkSizeBytes: Long? = null

    val assets = obj.optJSONArray("assets")
    if (assets != null) {
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val url = asset.optString("browser_download_url").trim()
            if (name.endsWith(".apk", ignoreCase = true) && isTrustedDownloadUrl(url)) {
                apkDownloadUrl = url
                apkFileName = name
                val size = asset.optLong("size", -1L)
                if (size > 0L) apkSizeBytes = size
                break
            }
        }
    }

    val safeHtmlUrl = htmlUrl.takeIf { isTrustedDownloadUrl(it) }.orEmpty()
    val hasValidTarget = !apkDownloadUrl.isNullOrBlank() || safeHtmlUrl.isNotBlank()
    val isNewer = compareSemanticVersions(currentVersion, tagName) < 0

    return GitHubReleaseInfo(
        tagName = tagName,
        versionLabel = versionLabel,
        title = title,
        releaseNotes = releaseNotes,
        htmlUrl = safeHtmlUrl,
        apkDownloadUrl = apkDownloadUrl,
        apkFileName = apkFileName,
        apkSizeBytes = apkSizeBytes,
        publishedAtIso = publishedAt,
        isPrerelease = isPrerelease,
        isUpdateAvailable = hasValidTarget && isNewer,
    )
}

fun isTrustedDownloadUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isBlank()) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
    val host = uri.host?.lowercase(Locale.ROOT)?.trim('[', ']') ?: return false
    if (host.isBlank()) return false
    return when (scheme) {
        "https" -> true
        "http" -> host == "127.0.0.1" || host == "localhost" || host == "::1"
        else -> false
    }
}

fun formatFileSizePtBr(bytes: Long?): String? {
    if (bytes == null || bytes <= 0L) return null
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val ptBr = Locale.forLanguageTag("pt-BR")
    return if (mb >= 1.0) {
        String.format(ptBr, "%.1f MB", mb)
    } else {
        String.format(ptBr, "%.0f KB", kb.coerceAtLeast(1.0))
    }
}
