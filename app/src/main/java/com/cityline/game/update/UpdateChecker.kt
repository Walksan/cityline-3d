package com.cityline.game.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdateInfo(
    val tagName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val releaseNotes: String
) {
    val sizeMbLabel: String
        get() = if (apkSizeBytes > 0L) {
            val mb = apkSizeBytes / (1024.0 * 1024.0)
            String.format("%.1f MB", mb)
        } else {
            ""
        }
}

data class UpdateUiState(
    val installedVersion: String = "",
    val available: ReleaseUpdateInfo? = null,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val needsInstallPermission: Boolean = false,
    val upToDateNotice: Boolean = false,
    val downloadFailed: Boolean = false,
    val dismissed: Boolean = false
)

/**
 * Lightweight zero-dependency GitHub Releases updater.
 * Checks latest release on app launch, compares semantic version numbers,
 * downloads the signed APK with live progress, and invokes Android's native installer.
 */
object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/Walksan/cityline-3d/releases/latest"

    fun parseVersionTriple(raw: String): Triple<Int, Int, Int>? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val numericPart = cleaned.substringBefore('-').substringBefore('+').trim()
        if (numericPart.isEmpty()) return null
        val parts = numericPart.split('.')
        val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return Triple(major, minor, patch)
    }

    fun isNewerVersion(installed: String, remoteTag: String): Boolean {
        val cur = parseVersionTriple(installed) ?: return false
        val rem = parseVersionTriple(remoteTag) ?: return false
        if (rem.first != cur.first) return rem.first > cur.first
        if (rem.second != cur.second) return rem.second > cur.second
        return rem.third > cur.third
    }

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty()
        }.getOrDefault("")
    }

    fun checkLatestRelease(installedVersion: String): ReleaseUpdateInfo? {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "CITYLINE-3D-Android")
        }
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isEmpty() || !isNewerVersion(installedVersion, tagName)) return null

            val assets = json.optJSONArray("assets") ?: return null
            var apkUrl = ""
            var apkSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl.isBlank()) return null

            val notes = json.optString("body", "")
                .lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("-") || it.startsWith("*") }
                .take(4)
                .joinToString("\n") { it.replace("**", "").replace("`", "") }

            ReleaseUpdateInfo(
                tagName = tagName,
                apkUrl = apkUrl,
                apkSizeBytes = apkSize,
                releaseNotes = notes
            )
        } finally {
            conn.disconnect()
        }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String,
        expectedBytes: Long,
        onProgress: (Float) -> Unit
    ): File {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "cityline-update.apk")
        val tempFile = File(updatesDir, "cityline-update.apk.part")
        if (tempFile.exists()) tempFile.delete()

        var currentUrl = apkUrl
        var conn: HttpURLConnection? = null
        try {
            var redirects = 0
            while (redirects < 6) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", "CITYLINE-3D-Android")
                }
                val code = c.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 || code == 308
                ) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) throw IllegalStateException("Redirect without location")
                    currentUrl = loc
                    redirects++
                } else {
                    conn = c
                    break
                }
            }

            val activeConn = conn ?: throw IllegalStateException("Too many redirects")
            if (activeConn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${activeConn.responseCode}")
            }

            val totalBytes = activeConn.contentLengthLong.takeIf { it > 0L } ?: expectedBytes
            BufferedInputStream(activeConn.inputStream).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastReported = -1f
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val prog = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            if (prog - lastReported >= 0.015f || prog >= 1f) {
                                lastReported = prog
                                onProgress(prog)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(1f)
            return targetFile
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Launches Android's native Package Installer for [apkFile].
     * Returns true if the installer opened, or false if the user was directed to
     * grant "Install unknown apps" permission first.
     */
    fun launchApkInstall(activity: Activity, apkFile: File): Boolean {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activity.packageName}")
            )
            activity.startActivity(permIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(installIntent)
        return true
    }
}
