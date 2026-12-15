package com.nexo.cloud.an.core.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.core.model.AppUpdateInfo
import com.nexo.cloud.an.core.model.GitHubReleaseSummary
import com.nexo.cloud.an.core.model.RemoteVersionManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }
    data class ReadyToInstall(
        val apkFile: File,
        val versionName: String
    ) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

class AppUpdateChecker(
    private val versionManifestUrl: String =
        "https://raw.githubusercontent.com/nguyenthanhan12062001/NexoCloud/main/version.json",
    private val githubReleasesApiUrl: String =
        "https://api.github.com/repos/nguyenthanhan12062001/NexoCloud/releases",
    private val fallbackReleasesWebUrl: String =
        "https://github.com/nguyenthanhan12062001/NexoCloud/releases"
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdates(preferredChannel: String): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val channel = if (preferredChannel.equals("beta", ignoreCase = true)) "beta" else "stable"
            val manifestRaw = httpGet(versionManifestUrl)
            val manifest = json.decodeFromString<RemoteVersionManifest>(manifestRaw)
            val channelMeta = if (channel == "beta") {
                manifest.beta ?: manifest.stable
            } else {
                manifest.stable ?: manifest.beta
            } ?: error("Remote version manifest missing channel metadata")

            val releases = runCatching {
                val relRaw = httpGet(githubReleasesApiUrl)
                json.decodeFromString<List<GitHubReleaseSummary>>(relRaw)
            }.getOrDefault(emptyList())

            val matchedRelease = releases.firstOrNull { rel ->
                rel.tag_name == channelMeta.tag ||
                    (channel == "beta" && rel.prerelease) ||
                    (channel == "stable" && !rel.prerelease)
            }

            val currentCode = BuildConfig.VERSION_CODE
            val releaseUrl = matchedRelease?.html_url?.takeIf { it.isNotBlank() }
                ?: "$fallbackReleasesWebUrl/tag/${channelMeta.tag}"
            val apkAssetUrl = matchedRelease?.assets
                ?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?.browser_download_url
                ?.takeIf { it.isNotBlank() }

            AppUpdateInfo(
                channel = channel,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = currentCode,
                latestVersionName = channelMeta.versionName,
                latestVersionCode = channelMeta.versionCode,
                minimumSupportedVersionCode = manifest.minimumSupportedVersionCode,
                releaseNotes = matchedRelease?.body?.takeIf { it.isNotBlank() } ?: channelMeta.releaseNotes,
                releaseUrl = releaseUrl,
                apkDownloadUrl = apkAssetUrl,
                isUpdateAvailable = channelMeta.versionCode > currentCode,
                isBelowMinimumSupported = currentCode < manifest.minimumSupportedVersionCode
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        versionName: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeUrl = apkUrl.trim()
        if (!safeUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Insecure update URL"))
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
        // Purge any previous downloaded update APKs before fetching a new one
        deleteAllUpdateFilesInDir(updatesDir)

        val safeVersion = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val partFile = File(updatesDir, "NexoCloud-$safeVersion.apk.part")
        val finalFile = File(updatesDir, "NexoCloud-$safeVersion.apk")

        runCatching {
            val conn = openFollowingRedirects(safeUrl)
            conn.useDisconnect {
                val code = responseCode
                if (code !in 200..299) {
                    error("HTTP $code while downloading update")
                }
                val totalBytes = contentLengthLong
                var downloaded = 0L
                onProgress(0L, totalBytes)

                inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, totalBytes)
                        }
                        output.fd.sync()
                    }
                }

                if (downloaded <= 0L || (totalBytes > 0L && downloaded < totalBytes)) {
                    partFile.delete()
                    error("Incomplete APK download")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                finalFile
            }
        }.onFailure {
            runCatching { partFile.delete() }
            runCatching { finalFile.delete() }
        }
    }

    private fun openFollowingRedirects(initialUrl: String): HttpURLConnection {
        var urlStr = initialUrl
        repeat(5) {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "NexoCloud-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("Empty redirect location")
                urlStr = URL(URL(urlStr), next).toString()
                if (!urlStr.startsWith("https://", ignoreCase = true)) {
                    error("Insecure redirect target")
                }
            } else {
                return conn
            }
        }
        error("Too many redirects while downloading APK")
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NexoCloud-Android/${BuildConfig.VERSION_NAME}")
        }
        return conn.useDisconnect {
            val code = responseCode
            if (code !in 200..299) {
                error("HTTP $code while checking updates")
            }
            inputStream.bufferedReader().use { it.readText() }
        }
    }

    private inline fun <T> HttpURLConnection.useDisconnect(block: HttpURLConnection.() -> T): T {
        return try {
            block()
        } finally {
            disconnect()
        }
    }

    companion object {
        const val REPO_URL = "https://github.com/nguyenthanhan12062001/NexoCloud"
        const val UPDATES_DIR_NAME = "updates"

        fun canInstallPackages(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
        }

        fun buildInstallPermissionIntent(context: Context): Intent {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            } else {
                Intent(Settings.ACTION_SECURITY_SETTINGS)
            }
        }

        fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
            return runCatching {
                require(apkFile.exists()) { "APK file missing" }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            }
        }

        fun cleanupStaleUpdateApks(context: Context) {
            runCatching {
                val dirs = listOfNotNull(
                    File(context.cacheDir, UPDATES_DIR_NAME),
                    context.cacheDir,
                    context.externalCacheDir,
                    File(context.filesDir, UPDATES_DIR_NAME)
                )
                val currentVersionCode = BuildConfig.VERSION_CODE.toLong()
                dirs.forEach { dir ->
                    cleanupDirApks(dir, currentVersionCode, context)
                }
            }
        }

        internal fun cleanupDirApks(
            dir: File,
            currentVersionCode: Long,
            context: Context? = null,
            apkVersionResolver: ((File) -> Long?)? = context?.let { ctx -> { file -> readApkVersionCode(ctx, file) } }
        ) {
            if (!dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val lower = file.name.lowercase()
                if (lower.endsWith(".apk.part") || lower.endsWith(".tmp")) {
                    file.delete()
                } else if (lower.endsWith(".apk")) {
                    val archiveVersion = apkVersionResolver?.invoke(file)
                    // Delete if corrupt/unreadable OR already installed (archiveVersion <= currentVersionCode)
                    if (archiveVersion == null || archiveVersion <= currentVersionCode) {
                        file.delete()
                    }
                }
            }
        }

        @Suppress("DEPRECATION")
        private fun readApkVersionCode(context: Context, apkFile: File): Long? {
            return runCatching {
                val info: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        android.content.pm.PackageManager.PackageInfoFlags.of(0L)
                    )
                } else {
                    context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }
                if (info == null) {
                    null
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    info.versionCode.toLong()
                }
            }.getOrNull()
        }

        fun deleteAllUpdateFilesInDir(dir: File) {
            if (!dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".apk", true) || file.name.endsWith(".part", true))) {
                    file.delete()
                }
            }
        }
    }
}
