package com.nexo.cloud.an.core.update

import com.nexo.cloud.an.BuildConfig
import com.nexo.cloud.an.core.model.AppUpdateInfo
import com.nexo.cloud.an.core.model.GitHubReleaseSummary
import com.nexo.cloud.an.core.model.RemoteVersionManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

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

    companion object {
        const val REPO_URL = "https://github.com/nguyenthanhan12062001/NexoCloud"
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
}
