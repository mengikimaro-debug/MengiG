package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateSettings(
    val githubRepo: String = "",
    val autoCheckEnabled: Boolean = true,
    val lastCheckedAtMs: Long = 0L,
    val dismissedVersion: String = ""
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object NeedsRepoConfig : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String, val checkedAtMs: Long) : AppUpdateState
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseTitle: String,
        val releaseNotes: String,
        val releasePageUrl: String,
        val apkDownloadUrl: String?,
        val apkSizeBytes: Long = 0L,
        val publishedAt: String = ""
    ) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

class AppUpdateManager(private val context: Context) {

    private val repoKey = stringPreferencesKey("update_github_repo")
    private val autoCheckKey = booleanPreferencesKey("update_auto_check")
    private val lastCheckedKey = longPreferencesKey("update_last_checked_ms")
    private val dismissedVersionKey = stringPreferencesKey("update_dismissed_version")

    val settingsFlow: Flow<UpdateSettings> = context.themeDataStore.data.map { prefs ->
        UpdateSettings(
            githubRepo = prefs[repoKey].orEmpty(),
            autoCheckEnabled = prefs[autoCheckKey] ?: true,
            lastCheckedAtMs = prefs[lastCheckedKey] ?: 0L,
            dismissedVersion = prefs[dismissedVersionKey].orEmpty()
        )
    }

    suspend fun saveRepo(rawInput: String): String {
        val normalized = normalizeGitHubRepo(rawInput).orEmpty()
        context.themeDataStore.edit { prefs ->
            prefs[repoKey] = normalized
        }
        return normalized
    }

    suspend fun setAutoCheckEnabled(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[autoCheckKey] = enabled
        }
    }

    suspend fun setDismissedVersion(version: String) {
        context.themeDataStore.edit { prefs ->
            prefs[dismissedVersionKey] = version
        }
    }

    suspend fun checkLatestRelease(
        rawRepo: String,
        currentVersion: String
    ): AppUpdateState = withContext(Dispatchers.IO) {
        val repo = normalizeGitHubRepo(rawRepo)
            ?: return@withContext AppUpdateState.NeedsRepoConfig

        return@withContext try {
            val releaseJson = fetchReleaseJson("https://api.github.com/repos/$repo/releases/latest", currentVersion)
                ?: fetchLatestFromList("https://api.github.com/repos/$repo/releases?per_page=1", currentVersion)
                ?: return@withContext AppUpdateState.Error(
                    "No published GitHub releases found yet for \"$repo\"."
                )

            val tagName = releaseJson.optString("tag_name").trim()
            val releaseTitle = releaseJson.optString("name").ifBlank { tagName }
            val releaseNotes = releaseJson.optString("body").ifBlank { "Bug fixes and improvements." }
            val htmlUrl = releaseJson.optString("html_url").trim()
            val publishedAt = releaseJson.optString("published_at").substringBefore('T')

            var apkUrl: String? = null
            var apkSize = 0L
            val assets = releaseJson.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").lowercase()
                    val downloadUrl = asset.optString("browser_download_url").trim()
                    val size = asset.optLong("size", 0L)
                    if (name.endsWith(".apk") && downloadUrl.isNotBlank()) {
                        if (apkUrl == null || name.contains("release")) {
                            apkUrl = downloadUrl
                            apkSize = size
                        }
                    }
                }
            }

            val now = System.currentTimeMillis()
            context.themeDataStore.edit { prefs ->
                prefs[lastCheckedKey] = now
            }

            if (tagName.isNotBlank() && compareSemVer(tagName, currentVersion) > 0) {
                AppUpdateState.UpdateAvailable(
                    latestVersion = tagName,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    releasePageUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    publishedAt = publishedAt
                )
            } else {
                AppUpdateState.UpToDate(
                    currentVersion = currentVersion,
                    checkedAtMs = now
                )
            }
        } catch (e: HttpStatusException) {
            AppUpdateState.Error("Could not check updates (HTTP ${e.code}).")
        } catch (e: Exception) {
            AppUpdateState.Error(e.localizedMessage ?: "Network error while checking updates.")
        }
    }

    private class HttpStatusException(val code: Int) : Exception()

    private fun fetchReleaseJson(endpoint: String, currentVersion: String): JSONObject? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MengiG-Android/$currentVersion")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) throw HttpStatusException(code)
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection?.disconnect()
        }
    }

    private fun fetchLatestFromList(endpoint: String, currentVersion: String): JSONObject? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MengiG-Android/$currentVersion")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) throw HttpStatusException(code)
            val arr = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            if (arr.length() > 0) arr.optJSONObject(0) else null
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        fun normalizeGitHubRepo(raw: String): String? {
            val trimmed = raw.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
            val parts = trimmed.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            return "${parts[0]}/${parts[1]}"
        }

        fun compareSemVer(candidateRaw: String, currentRaw: String): Int {
            val a = parseVersionParts(candidateRaw)
            val b = parseVersionParts(currentRaw)
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val av = a.getOrElse(i) { 0 }
                val bv = b.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }

        private fun parseVersionParts(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return cleaned.split('.').mapNotNull { it.toIntOrNull() }
        }

        fun openExternalUpdateUrl(context: Context, url: String): Boolean {
            if (url.isBlank()) return false
            return try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun postUpdateNotification(context: Context, version: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            try {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val channelId = "mengi_g_updates"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        channelId,
                        "App Updates",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Notifications when a new Mengi G update is available"
                    }
                    manager.createNotificationChannel(channel)
                }

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    1001,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Mengi G $version Available")
                    .setContentText("Tap to open Mengi G and install the latest update.")
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build()

                manager.notify(1001, notification)
            } catch (_: Exception) {
            }
        }
    }
}
