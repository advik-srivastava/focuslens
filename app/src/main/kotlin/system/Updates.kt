package com.crazifiedstudios.focuslens.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import com.crazifiedstudios.focuslens.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Release(val version: String, val notes: String, val url: String, val sha256: String, val size: Long)

/** Finds new versions on GitHub. The request holds nothing about the phone, the family or its records. */
class Updates(private val context: Context) {
    /** A newer version, once one has been found. */
    val found = MutableStateFlow<Release?>(null)

    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val text = try {
            open("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest").use { it.readBytes().decodeToString() }
        } catch (_: FileNotFoundException) {
            null // 404: nothing has been released yet
        }
        val r = try { text?.let(::parse) } catch (e: JSONException) { throw IOException(e) }
        r?.takeIf { newer(it.version, BuildConfig.VERSION_NAME) }.also { found.value = it }
    }

    private fun open(url: String): InputStream {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "FocusLens")
        return c.inputStream
    }

    /** Downloads the file and refuses it unless it is exactly the released one, signed with the same key as this app. */
    suspend fun download(r: Release): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        open(r.url).use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > r.size) throw IOException("Larger than the released file")
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        }
        val sum = digest.digest().joinToString("") { "%02x".format(it) }
        if (sum != r.sha256 || !trusted(file)) {
            file.delete()
            throw IOException("Not the released file")
        }
        file
    }

    private fun trusted(file: File): Boolean {
        val pm = context.packageManager
        val new = pm.getPackageArchiveInfo(file.path, SIGNERS) ?: return false
        val own = pm.getPackageInfo(context.packageName, SIGNERS)
        return new.packageName == own.packageName && new.longVersion > own.longVersion &&
            signers(own).let { it.isNotEmpty() && it == signers(new) }
    }

    @Suppress("DEPRECATION")
    private fun signers(p: PackageInfo): Set<String> =
        (if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures).orEmpty().mapTo(HashSet()) { it.toCharsString() }

    fun canInstall() = context.packageManager.canRequestPackageInstalls()

    /** Hands the file to Android, which asks for confirmation itself. Records are kept. */
    suspend fun install(file: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(context.packageName) }
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("update", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            // Android adds the result to this intent, so it has to be mutable. It names its receiver explicitly.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(context, id, Intent(context, InstallResult::class.java), flags).intentSender)
        }
        file.delete()
        Unit
    }

    companion object {
        @Suppress("DEPRECATION")
        private val SIGNERS = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

        fun parse(json: String): Release? {
            val o = JSONObject(json)
            val assets = o.getJSONArray("assets")
            val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull {
                // Each edition updates to its own kind, so Shorts counting never appears or disappears by itself.
                val name = it.getString("name")
                name.endsWith(".apk") && name.contains("with-Shorts") == SHORTS
            } ?: return null
            val url = apk.getString("browser_download_url")
            val digest = apk.optString("digest")
            // Without a checksum the file can't be verified, so it isn't offered.
            if (!url.startsWith("https://github.com/${BuildConfig.UPDATE_REPO}/") || !digest.startsWith("sha256:")) return null
            return Release(o.getString("tag_name").removePrefix("v"), o.optString("body").trim().take(600), url, digest.removePrefix("sha256:"), apk.getLong("size"))
        }

        fun newer(a: String, b: String): Boolean {
            val x = a.split('.').map { it.toIntOrNull() ?: 0 }
            val y = b.split('.').map { it.toIntOrNull() ?: 0 }
            return (0 until maxOf(x.size, y.size)).map { x.getOrElse(it) { 0 } - y.getOrElse(it) { 0 } }.firstOrNull { it != 0 }.let { it != null && it > 0 }
        }
    }
}

class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, 0) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
