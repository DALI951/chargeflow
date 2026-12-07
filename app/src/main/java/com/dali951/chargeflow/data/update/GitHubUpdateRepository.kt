package com.dali951.chargeflow.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.dali951.chargeflow.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = "",
)

data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val apkDownloadUrl: String,
    val sha256DownloadUrl: String?,
)

sealed class UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class DownloadProgress {
    data class Running(val bytesRead: Long, val totalBytes: Long) : DownloadProgress() {
        val fraction: Float get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }
    data object Verifying : DownloadProgress()
    data class Ready(val apkFile: File) : DownloadProgress()
    data class Failed(val message: String) : DownloadProgress()
}

class GitHubUpdateRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    val repoUrl: String = "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
    private val latestApiUrl: String =
        "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val current = BuildConfig.VERSION_NAME.removeSuffix("-debug")
        runCatching {
            val conn = (URL(latestApiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ChargeFlow/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code == 404) return@withContext UpdateCheckResult.UpToDate(current)
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val dto = json.decodeFromString<GitHubReleaseDto>(body)
            if (dto.draft || dto.tagName.isBlank()) {
                return@withContext UpdateCheckResult.UpToDate(current)
            }
            val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: return@withContext UpdateCheckResult.UpToDate(current)
            val shaAsset = dto.assets.firstOrNull {
                it.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                    it.name.endsWith(".sha256", ignoreCase = true)
            }

            if (VersionComparator.isNewer(dto.tagName, current)) {
                UpdateCheckResult.Available(
                    UpdateInfo(
                        tagName = dto.tagName,
                        versionName = dto.tagName.removePrefix("v").removePrefix("V"),
                        title = dto.name.ifBlank { "ChargeFlow ${dto.tagName}" },
                        releaseNotes = dto.body.trim(),
                        htmlUrl = dto.htmlUrl.ifBlank { "$repoUrl/releases/latest" },
                        apkName = apkAsset.name,
                        apkSizeBytes = apkAsset.size,
                        apkDownloadUrl = apkAsset.downloadUrl,
                        sha256DownloadUrl = shaAsset?.downloadUrl,
                    ),
                )
            } else {
                UpdateCheckResult.UpToDate(current)
            }
        }.getOrElse { e ->
            UpdateCheckResult.Error(e.localizedMessage ?: "Network error")
        }
    }

    fun downloadAndVerify(info: UpdateInfo): Flow<DownloadProgress> = flow {
        val dir = File(context.cacheDir, "updates").apply {
            if (exists()) listFiles()?.forEach { it.delete() }
            mkdirs()
        }
        val safeName = info.apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val target = File(dir, safeName)

        try {
            val conn = (URL(info.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "ChargeFlow/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                emit(DownloadProgress.Failed("Download failed (HTTP ${conn.responseCode})"))
                return@flow
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.apkSizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var readTotal = 0L
            var lastEmitMs = 0L
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buf = ByteArray(16_384)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        readTotal += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 120L) {
                            lastEmitMs = now
                            emit(DownloadProgress.Running(readTotal, total))
                        }
                    }
                }
            }
            conn.disconnect()
            emit(DownloadProgress.Running(readTotal, total))

            // Fail-closed SHA-256 verification when a checksum asset is published alongside the APK
            if (!info.sha256DownloadUrl.isNullOrBlank()) {
                emit(DownloadProgress.Verifying)
                val shaConn = (URL(info.sha256DownloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "ChargeFlow/${BuildConfig.VERSION_NAME}")
                }
                val expectedRaw = try {
                    if (shaConn.responseCode !in 200..299) {
                        target.delete()
                        emit(DownloadProgress.Failed("Checksum download failed (HTTP ${shaConn.responseCode})"))
                        return@flow
                    }
                    shaConn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    shaConn.disconnect()
                }
                val expectedHash = expectedRaw.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (expectedHash == null || !SHA256_REGEX.matches(expectedHash)) {
                    target.delete()
                    emit(DownloadProgress.Failed("Invalid SHA-256 checksum file"))
                    return@flow
                }
                if (expectedHash != actualHash) {
                    target.delete()
                    emit(DownloadProgress.Failed("SHA-256 checksum mismatch"))
                    return@flow
                }
            }

            emit(DownloadProgress.Ready(target))
        } catch (ce: CancellationException) {
            target.delete()
            throw ce
        } catch (e: Exception) {
            target.delete()
            emit(DownloadProgress.Failed(e.localizedMessage ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun buildInstallPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun launchApkInstaller(apkFile: File): Boolean = runCatching {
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
        true
    }.getOrDefault(false)

    companion object {
        private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")
    }
}
