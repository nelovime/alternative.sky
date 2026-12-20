package com.nelovime.alternativesky.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
    val sizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data object NoReleasesYet : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Checks GitHub Releases (https://github.com/nelovime/alternative.sky) for newer APK builds
 * and installs updates directly in-app via FileProvider without extra server infrastructure.
 */
object AppUpdater {

    const val GITHUB_OWNER = "nelovime"
    const val GITHUB_REPO = "alternative.sky"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    @Volatile
    private var pendingInstallFile: File? = null

    fun currentVersionName(context: Context): String {
        return runCatching {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pInfo.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    suspend fun checkForUpdate(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val current = currentVersionName(context)
        runCatching {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7_000
                readTimeout = 7_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "alternative.sky/$current (Android)")
            }
            try {
                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult.NoReleasesYet
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("Сервер обновлений вернул код $code")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                val root = JSONObject(body)
                if (root.optBoolean("draft") || root.optBoolean("prerelease")) {
                    return@withContext UpdateCheckResult.UpToDate(current)
                }
                val tag = root.optString("tag_name").trim().ifEmpty {
                    root.optString("name").trim()
                }
                if (tag.isEmpty() || !isNewerVersion(tag, current)) {
                    return@withContext UpdateCheckResult.UpToDate(current)
                }

                val assets = root.optJSONArray("assets")
                var apkUrl = ""
                var sizeBytes = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name").lowercase()
                        val url = asset.optString("browser_download_url")
                        if (name.endsWith(".apk") && url.startsWith("https://")) {
                            apkUrl = url
                            sizeBytes = asset.optLong("size", 0L)
                            break
                        }
                    }
                }
                val htmlUrl = root.optString("html_url")
                if (apkUrl.isEmpty() && htmlUrl.isEmpty()) {
                    return@withContext UpdateCheckResult.NoReleasesYet
                }

                UpdateCheckResult.UpdateAvailable(
                    ReleaseInfo(
                        versionName = tag.removePrefix("v").removePrefix("V"),
                        changelog = root.optString("body").trim(),
                        apkDownloadUrl = apkUrl,
                        htmlUrl = htmlUrl,
                        sizeBytes = sizeBytes
                    )
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.localizedMessage ?: "Не удалось проверить обновления")
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = release.apkDownloadUrl.ifEmpty { error("APK файл не приложен к релизу") }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "alternative-sky-${release.versionName}.apk")
            if (outFile.exists()) outFile.delete()

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "alternative.sky/Android")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("Ошибка загрузки ($code)")
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: release.sizeBytes
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                withContext(Dispatchers.Main) {
                                    onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            withContext(Dispatchers.Main) {
                launchApkInstaller(context, outFile)
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallFile = apkFile
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return
        }

        pendingInstallFile = null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun resumePendingInstallIfAllowed(context: Context): Boolean {
        val file = pendingInstallFile ?: return false
        if (!file.exists()) {
            pendingInstallFile = null
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return false
        }
        pendingInstallFile = null
        runCatching { launchApkInstaller(context, file) }
        return true
    }

    internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseNumericParts(remoteTag)
        val localParts = parseNumericParts(currentVersion)
        if (remoteParts.isEmpty() || localParts.isEmpty()) return false
        val len = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until len) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseNumericParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { it.trim().toIntOrNull() }
    }
}
