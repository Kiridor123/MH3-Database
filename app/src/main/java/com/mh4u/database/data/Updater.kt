package com.mh4u.database.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Versión numérica comparable: "1.5.1" > "1.5" y "1.10" > "1.9". Las partes que faltan cuentan como 0 y un sufijo
 * ("-beta") se considera anterior a la misma versión sin sufijo.
 */
class AppVersion(val parts: List<Int>, val suffix: String) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int {
        val n = maxOf(parts.size, other.parts.size)
        for (i in 0 until n) {
            val a = parts.getOrElse(i) { 0 }
            val b = other.parts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return when {
            suffix == other.suffix -> 0
            suffix.isEmpty() -> 1
            other.suffix.isEmpty() -> -1
            else -> suffix.compareTo(other.suffix)
        }
    }
}

/** Un APK adjunto a una Release de GitHub. */
class ApkAsset(val name: String, val url: String, val size: Long, val sha256: String = "")

/** Datos de la Release más reciente que usa la interfaz: tag, notas y fecha de publicación. */
class ReleaseInfo(val tag: String, val body: String, val date: String)

/** Actualización que se ofrece: la Release y su APK. */
class UpdateInfo(val latest: ReleaseInfo, val apk: ApkAsset)

sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    class Available(val info: UpdateInfo) : UpdateCheck
    /** Hay una Release más nueva, pero ninguna trae un APK utilizable. */
    class NoApk(val tag: String) : UpdateCheck
    class Failed(val code: String) : UpdateCheck
}

class UpdateException(val code: String) : Exception(code)

/**
 * Actualizador por GitHub Releases. Nada de versiones fijas: la versión instalada sale de PackageInfo y la remota del
 * tag_name de cada Release publicada, así que sirve igual para 1.5.1, 1.5.3, 1.6.0 y las siguientes.
 */
object Updater {
    private const val OWNER = "Kiridor123"
    private const val REPO = "MH3-Database"
    private const val RELEASES_LATEST_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    private const val CHECK_EVERY_MS = 12L * 60 * 60 * 1000
    private const val FAILED_RETRY_MS = 15L * 60 * 1000

    private val versionRegex = Regex("^[vV]?(\\d+(?:\\.\\d+)*)(.*)$")

    /** "1.5.1", "v1.5.1" o "1.6.0-beta" -> versión. Un tag sin número al principio no es una versión y se ignora. */
    fun parseVersion(raw: String?): AppVersion? {
        val m = versionRegex.find((raw ?: return null).trim()) ?: return null
        val nums = ArrayList<Int>()
        for (p in m.groupValues[1].split('.')) nums.add(p.toIntOrNull() ?: return null)
        return AppVersion(nums, m.groupValues[2].trim().trimStart('-', '_', '+', '.', ' '))
    }

    // ---------- Versión instalada ----------
    @Suppress("DEPRECATION")
    private fun installedInfo(ctx: Context): PackageInfo = ctx.packageManager.getPackageInfo(ctx.packageName, 0)

    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    fun installedVersionName(ctx: Context): String = try {
        installedInfo(ctx).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    fun installedVersionCode(ctx: Context): Long = try {
        versionCodeOf(installedInfo(ctx))
    } catch (e: Exception) {
        0L
    }

    // ---------- Preferencias ----------
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("mh4u", Context.MODE_PRIVATE)

    fun autoCheckEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("update_auto", true)
    fun setAutoCheck(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("update_auto", on).apply()

    /** Consulta automática al abrir: cada 12 h tras una respuesta válida; tras un fallo, reintenta en 15 min. */
    fun shouldAutoCheck(ctx: Context): Boolean {
        if (!autoCheckEnabled(ctx)) return false
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        val lastSuccess = p.getLong("update_last", 0L)
        val lastFailure = p.getLong("update_failed", 0L)
        return if (lastFailure > lastSuccess) {
            now - lastFailure > FAILED_RETRY_MS
        } else {
            now - lastSuccess > CHECK_EVERY_MS
        }
    }

    fun markChecked(ctx: Context) {
        prefs(ctx).edit()
            .putLong("update_last", System.currentTimeMillis())
            .remove("update_failed")
            .apply()
    }

    fun markFailedCheck(ctx: Context) {
        prefs(ctx).edit().putLong("update_failed", System.currentTimeMillis()).apply()
    }

    // ---------- Consulta de GitHub Releases ----------
    // No se hace una comprobación previa con ConnectivityManager: algunos dispositivos/VPN/redes
    // devuelven activeNetwork o NetworkCapabilities como null aun cuando la petición HTTP sí funciona.
    // Dejamos que la conexión real a GitHub determine el error (DNS, timeout, HTTP, TLS, etc.).

    fun errorCode(error: Throwable): String {
        // Algunas capas HTTP envuelven la causa real en IOException; recorremos la cadena
        // para no convertir un fallo DNS/TLS/timeout en un mensaje genérico de red.
        var cause: Throwable? = error
        while (cause != null) {
            when (cause) {
                is UpdateException -> return cause.code
                is JSONException -> return "parse"
                is UnknownHostException -> return "dns"
                is SocketTimeoutException -> return "timeout"
                is SSLException -> return "ssl"
                is ConnectException -> return "connect"
                is SecurityException -> return "security"
            }
            cause = cause.cause
        }
        return if (error is IOException) "network" else "unexpected"
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = true
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "MH4U-Database-Updater/1.5")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            val code = c.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            val body = try {
                c.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            } catch (_: Exception) { "" }
            when (code) {
                401 -> throw UpdateException("unauthorized")
                403, 429 -> {
                    val remaining = c.getHeaderField("X-RateLimit-Remaining")
                    val retryAfter = c.getHeaderField("Retry-After")
                    val rateLimited = remaining == "0" || !retryAfter.isNullOrBlank() ||
                        body.contains("rate limit", ignoreCase = true)
                    throw UpdateException(if (rateLimited) "ratelimit" else "forbidden")
                }
                404 -> throw UpdateException("notfound")
                in 500..599 -> throw UpdateException("server")
                else -> throw UpdateException("http$code")
            }
        } finally {
            c.disconnect()
        }
    }

    /** Elige el APK publicado en los assets de la Release; nunca usa latest.json ni enlaces externos. */
    private fun pickApk(assets: org.json.JSONArray?): ApkAsset? {
        if (assets == null) return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
            val normalizedName = name.lowercase()
            if (normalizedName.contains("debug") || normalizedName.contains("unsigned")) continue
            if (asset.optString("state", "uploaded") != "uploaded") continue
            val expectedPrefix = "https://github.com/$OWNER/$REPO/releases/download/"
            if (!url.startsWith(expectedPrefix, ignoreCase = true)) continue
            val digest = asset.optString("digest", "").lowercase().removePrefix("sha256:").trim()
            val sha = if (digest.matches(Regex("[a-f0-9]{64}"))) digest else ""
            return ApkAsset(name, url, asset.optLong("size", 0L), sha)
        }
        return null
    }

    /**
     * Consulta exclusivamente /releases/latest. La igualdad entre tag_name y versionName significa que ya está
     * instalada la última versión. Se aceptan tags con prefijo v/V (p. ej. v1.5.3).
     */
    private fun checkLatestRelease(installedName: String): UpdateCheck {
        // /releases/latest solo devuelve Releases publicadas (nunca borradores ni prereleases).
        val release = org.json.JSONObject(httpGet(RELEASES_LATEST_URL))
        val tag = release.optString("tag_name").trim()
        val remoteVersion = parseVersion(tag) ?: throw UpdateException("parse")
        val installedVersion = parseVersion(installedName) ?: throw UpdateException("installedversion")

        // Misma versión o una instalada superior: no hay actualización disponible.
        if (remoteVersion <= installedVersion) return UpdateCheck.UpToDate

        val apk = pickApk(release.optJSONArray("assets")) ?: return UpdateCheck.NoApk(tag)
        val info = ReleaseInfo(tag = tag, body = release.optString("body"), date = release.optString("published_at").take(10))
        return UpdateCheck.Available(UpdateInfo(info, apk))
    }

    /** Ejecutar desde Dispatchers.IO; consulta solo la Release más reciente de GitHub. */
    fun check(installedName: String): UpdateCheck {
        return try {
            checkLatestRelease(installedName)
        } catch (e: Exception) {
            UpdateCheck.Failed(errorCode(e))
        }
    }

    // ---------- Descarga ----------
    suspend fun download(ctx: Context, apk: ApkAsset, onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { f -> f.delete() }
        val safeName = apk.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(dir, safeName)
        val tmp = File(dir, "$safeName.part")
        val c = URL(apk.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "MH4U-Database-Updater")
            val code = c.responseCode
            if (code != 200) throw UpdateException("http$code")
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else apk.size
            var done = 0L
            var lastReport = 0L
            c.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        val now = System.nanoTime()
                        if (now - lastReport > 100_000_000L) {
                            lastReport = now
                            onProgress(done, total)
                        }
                    }
                }
            }
            onProgress(done, total)
            if (apk.size > 0 && done != apk.size) throw UpdateException("size")
            if (apk.sha256.isNotBlank()) {
                val digest = MessageDigest.getInstance("SHA-256")
                tmp.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                val actual = digest.digest().joinToString("") { b -> "%02x".format(b) }
                if (!actual.equals(apk.sha256, ignoreCase = true)) throw UpdateException("checksum")
            }
            if (!tmp.renameTo(out)) throw UpdateException("io")
            out
        } finally {
            c.disconnect()
            if (tmp.exists()) tmp.delete()
        }
    }

    // ---------- Verificación del APK descargado ----------
    @Suppress("DEPRECATION")
    private fun signerHashes(info: PackageInfo, withHistory: Boolean): Set<String> {
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo
            when {
                si == null -> null
                si.hasMultipleSigners() -> si.apkContentsSigners
                withHistory -> si.signingCertificateHistory
                else -> si.apkContentsSigners
            }
        } else {
            info.signatures
        }
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.orEmpty().map { s -> md.digest(s.toByteArray()).joinToString("") { b -> "%02x".format(b) } }.toSet()
    }

    /**
     * Comprueba que el APK descargado puede instalarse ENCIMA de la app actual. Devuelve null si todo está bien o un
     * código: unreadable, package (otro applicationId), version (versionCode no superior), minsdk o signature.
     */
    @Suppress("DEPRECATION")
    fun verify(ctx: Context, file: File): String? {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = try {
            pm.getPackageArchiveInfo(file.path, flags)
        } catch (e: Exception) {
            null
        } ?: return "unreadable"
        if (archive.packageName != ctx.packageName) return "package"
        val installed = try {
            pm.getPackageInfo(ctx.packageName, flags)
        } catch (e: Exception) {
            return "unreadable"
        }
        if (versionCodeOf(archive) <= versionCodeOf(installed)) return "version"
        val minSdk = if (Build.VERSION.SDK_INT >= 24) archive.applicationInfo?.minSdkVersion ?: 0 else 0
        if (minSdk > Build.VERSION.SDK_INT) return "minsdk"
        // La firma instalada debe estar entre las del APK nuevo (incluido su historial de rotación de clave).
        val current = signerHashes(installed, withHistory = false)
        val incoming = signerHashes(archive, withHistory = true)
        if (current.isEmpty() || incoming.isEmpty() || current.none { h -> h in incoming }) return "signature"
        return null
    }

    // ---------- Instalación ----------
    fun canInstall(ctx: Context): Boolean = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    /** Abre el ajuste de Android para permitir instalar apps desde MH4U Database. */
    fun openInstallSettings(ctx: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
            // Sin pantalla de ajustes disponible: el usuario puede darlo a mano en Ajustes > Apps.
        }
    }

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
