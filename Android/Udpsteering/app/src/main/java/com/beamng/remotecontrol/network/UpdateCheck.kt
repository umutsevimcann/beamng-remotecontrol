package com.beamng.remotecontrol.network

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.beamng.remotecontrol.settings.SettingsManager
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks GitHub which version was released last. The address of the latest release answers with
 * a redirect to its tag, so one HEAD request is enough and no page is read. Drafts and
 * pre-releases are never "latest". With it comes the list of what is new ([News]). The app
 * itself is never downloaded: [openDownload] hands the page to the browser.
 */
object UpdateCheck {

    private const val LATEST = "https://github.com/umutsevimcann/beamng-remotecontrol/releases/latest"
    private const val NEWS = "https://raw.githubusercontent.com/umutsevimcann/beamng-remotecontrol/master/docs/news/news.json"
    private val TAG = Regex("https://github\\.com/umutsevimcann/beamng-remotecontrol/releases/tag/v(\\d{1,4}\\.\\d{1,4}\\.\\d{1,4})")
    private val NUMBERS = Regex("(\\d{1,4})\\.(\\d{1,4})\\.(\\d{1,4})(?!\\d).*")
    private const val TIMEOUT_MS = 6000
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** The version in a redirect to a release of this app; anything else is null. */
    fun versionIn(location: String?): String? = location?.let { TAG.matchEntire(it) }?.groupValues?.get(1)

    /** Compared number by number: 3.0.10 comes after 3.0.9. */
    fun isNewer(version: String, installed: String): Boolean {
        val a = numbers(version) ?: return false
        val b = numbers(installed) ?: return false
        for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    private fun numbers(version: String): List<Int>? =
        NUMBERS.matchEntire(version)?.groupValues?.drop(1)?.map { it.toInt() }

    /** At most once a day; a clock that was set back must not stop the check for good. */
    fun isDue(last: Long, now: Long = System.currentTimeMillis()): Boolean = now - last !in 0 until DAY_MS

    fun installed(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""

    /** A version newer than [installed] that an earlier check found. */
    fun known(settings: SettingsManager, installed: String): String? = settings.latestVersion.takeIf { isNewer(it, installed) }

    /** What the main menu may announce: not switched off, not hidden by the user. */
    fun announced(settings: SettingsManager, installed: String): String? =
        known(settings, installed)?.takeIf { settings.isUpdateNotice && it != settings.hiddenVersion }

    /** Asks now and remembers the answer. False = GitHub was not reached or said nothing usable. */
    suspend fun run(settings: SettingsManager): Boolean {
        val (latest, news) = withContext(Dispatchers.IO) { fetchVersion()?.let { it to fetchNews() } } ?: return false
        settings.latestVersion = latest
        // Without the list the version number alone is still worth telling.
        if (news != null) settings.newsFile = news
        settings.lastUpdateCheck = System.currentTimeMillis()
        return true
    }

    private fun fetchVersion(): String? = request(LATEST, "HEAD") {
        if (it.responseCode in 300..399) versionIn(it.getHeaderField("Location")) else null
    }

    private fun fetchNews(): String? = request(NEWS, "GET") { connection ->
        if (connection.responseCode != 200) return@request null
        val bytes = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val part = ByteArray(8192)
            while (true) {
                val n = input.read(part)
                if (n < 0) break
                bytes.write(part, 0, n)
                if (bytes.size() > News.MAX_BYTES) return@request null
            }
        }
        bytes.toString("UTF-8").takeIf { News.newest(it) != null }
    }

    private fun request(address: String, method: String, read: (HttpURLConnection) -> String?): String? = runCatching {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            // Android's own value names the phone's model and system version.
            connection.setRequestProperty("User-Agent", "BeamNG-Remote")
            read(connection)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    fun openDownload(context: Context) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LATEST)))
        } catch (e: ActivityNotFoundException) {
            // No browser on this device: the address can still be typed elsewhere.
            Toast.makeText(context, LATEST, Toast.LENGTH_LONG).show()
        }
    }
}
