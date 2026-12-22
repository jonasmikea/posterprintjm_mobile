package com.devjm.posterprintjm.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.devjm.posterprintjm.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val sha256: String,
    val notes: String,
    val releaseUrl: String
)

object AppUpdater {
    const val GITHUB_REPO = "jonasmikea/posterprintjm_mobile"
    const val UPDATE_JSON_URL = "https://github.com/$GITHUB_REPO/releases/latest/download/update.json"
    const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    const val DEFAULT_APK_NAME = "PosterPrintJM.apk"

    fun parseSemver(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        return cleaned.split(".").map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }.ifEmpty { listOf(0) }
    }

    fun isNewerVersion(
        remoteVersionName: String,
        remoteVersionCode: Int,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        if (remoteVersionCode > 0 && currentVersionCode > 0 && remoteVersionCode != currentVersionCode) {
            return remoteVersionCode > currentVersionCode
        }
        val r = parseSemver(remoteVersionName)
        val c = parseSemver(currentVersionName)
        val len = maxOf(r.size, c.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    fun parseUpdateJson(rawJson: String): UpdateInfo? {
        val json = JSONObject(rawJson)
        val versionName = json.optString("versionName", "").trim().removePrefix("v").removePrefix("V")
        if (versionName.isBlank()) return null
        val versionCode = json.optInt("versionCode", 0)
        val apkName = json.optString("apk", DEFAULT_APK_NAME).ifBlank { DEFAULT_APK_NAME }
        val downloadUrl = json.optString("downloadUrl", "").ifBlank {
            "https://github.com/$GITHUB_REPO/releases/download/v$versionName/$apkName"
        }
        val sha256 = json.optString("sha256", "").trim().lowercase()
        val notes = json.optString("notes", "").trim()
        val releaseUrl = "https://github.com/$GITHUB_REPO/releases/tag/v$versionName"
        return UpdateInfo(versionName, versionCode, downloadUrl, sha256, notes, releaseUrl)
    }

    fun parseGitHubReleaseApi(rawJson: String): UpdateInfo? {
        val json = JSONObject(rawJson)
        val tag = json.optString("tag_name", "").trim()
        if (tag.isBlank()) return null
        val versionName = tag.removePrefix("v").removePrefix("V")
        val assets = json.optJSONArray("assets") ?: return null
        var downloadUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            if (name.equals(DEFAULT_APK_NAME, ignoreCase = true) || name.endsWith(".apk", ignoreCase = true)) {
                downloadUrl = asset.optString("browser_download_url", "")
                if (name.equals(DEFAULT_APK_NAME, ignoreCase = true)) break
            }
        }
        if (downloadUrl.isBlank()) return null
        val body = json.optString("body", "")
        val notes = body.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.removePrefix("- ").removePrefix("* ").trim() }
            .take(4)
            .joinToString(" · ")
            .take(300)
        val releaseUrl = json.optString("html_url", "https://github.com/$GITHUB_REPO/releases/latest")
        return UpdateInfo(versionName, 0, downloadUrl, "", notes, releaseUrl)
    }

    private fun httpGetText(urlStr: String, timeoutMs: Int = 8000): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PosterPrintJM-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    fun checkForUpdates(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateInfo? {
        val info = runCatching {
            httpGetText(UPDATE_JSON_URL)?.let { parseUpdateJson(it) }
        }.getOrNull() ?: runCatching {
            httpGetText(RELEASES_API_URL)?.let { parseGitHubReleaseApi(it) }
        }.getOrNull() ?: return null

        return if (isNewerVersion(info.versionName, info.versionCode, currentVersionName, currentVersionCode)) {
            info
        } else {
            null
        }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(65536)
            var read: Int
            while (input.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(file: File, expectedSha256: String): Boolean {
        val expected = expectedSha256.trim().lowercase()
        if (expected.isEmpty()) return true
        return computeSha256(file) == expected
    }

    fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit = {}
    ): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, DEFAULT_APK_NAME)
        if (target.exists()) target.delete()

        val conn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PosterPrintJM-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            require(conn.responseCode == HttpURLConnection.HTTP_OK) {
                "Erro ao baixar atualização (HTTP ${conn.responseCode})."
            }
            val total = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(65536)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        out.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        if (info.sha256.isNotBlank() && !verifySha256(target, info.sha256)) {
            target.delete()
            error("A verificação de segurança (SHA-256) do APK falhou. Atualização cancelada.")
        }
        return target
    }

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
