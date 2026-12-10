package com.mh4u.database.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.UpdateCheck
import com.mh4u.database.data.UpdateException
import com.mh4u.database.data.UpdateInfo
import com.mh4u.database.data.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Estado visible de la sección de actualizaciones. */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val currentVersion: String) : UpdateStatus
    class Available(val info: UpdateInfo) : UpdateStatus
    class NoApk(val tag: String) : UpdateStatus
    class Error(val code: String) : UpdateStatus
    class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateStatus
    class Ready(val info: UpdateInfo, val file: File) : UpdateStatus
    class Failed(val info: UpdateInfo, val code: String) : UpdateStatus
}

/** Estado único para que la consulta/descarga continúe al salir y volver a la pantalla de Actualizaciones. */
object UpdateState {
    var status by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set
    var needsPermission by mutableStateOf(false)
        private set
    var hasUnseenUpdate by mutableStateOf(false)
        private set

    private const val UI_PREFS = "mh4u_update_ui"
    private const val KEY_SEEN_RELEASE = "seen_release_tag"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    /** Consulta /releases/latest en Dispatchers.IO; la interfaz nunca espera la petición en el hilo principal. */
    fun check(ctx: Context) {
        val app = ctx.applicationContext
        if (status is UpdateStatus.Checking || status is UpdateStatus.Downloading) return
        status = UpdateStatus.Checking
        job = scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    Updater.check(Updater.installedVersionName(app))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateCheck.Failed(Updater.errorCode(e))
            }

            if (result is UpdateCheck.Failed) Updater.markFailedCheck(app) else Updater.markChecked(app)
            when (result) {
                is UpdateCheck.Available -> {
                    val seen = app.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
                        .getString(KEY_SEEN_RELEASE, null)
                    hasUnseenUpdate = result.info.latest.tag.isNotBlank() && result.info.latest.tag != seen
                }
                is UpdateCheck.UpToDate, is UpdateCheck.NoApk -> hasUnseenUpdate = false
                is UpdateCheck.Failed -> Unit // No borra un aviso pendiente por un fallo de red.
            }
            status = when (result) {
                is UpdateCheck.Available -> UpdateStatus.Available(result.info)
                is UpdateCheck.UpToDate -> UpdateStatus.UpToDate(Updater.installedVersionName(app))
                is UpdateCheck.NoApk -> UpdateStatus.NoApk(result.tag)
                is UpdateCheck.Failed -> UpdateStatus.Error(result.code)
            }
        }
    }

    /** Al abrir Actualizaciones, el punto se considera visto para la Release que está en pantalla. */
    fun markUpdatesSeen(ctx: Context) {
        val available = status as? UpdateStatus.Available ?: return
        val tag = available.info.latest.tag
        if (tag.isBlank()) return
        ctx.applicationContext.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SEEN_RELEASE, tag).apply()
        hasUnseenUpdate = false
    }

    /** Descarga, comprueba SHA-256, paquete, versionCode y firma; después deja disponible el botón Instalar. */
    fun download(ctx: Context, info: UpdateInfo) {
        val app = ctx.applicationContext
        if (status is UpdateStatus.Downloading) return
        needsPermission = false
        status = UpdateStatus.Downloading(info, 0L, info.apk.size)
        job = scope.launch {
            try {
                val file = Updater.download(app, info.apk) { done, total ->
                    // Updater descarga en IO; las mutaciones del estado Compose vuelven al hilo principal.
                    scope.launch { if (status is UpdateStatus.Downloading) status = UpdateStatus.Downloading(info, done, total) }
                }
                val problem = withContext(Dispatchers.IO) { Updater.verify(app, file) }
                if (problem != null) {
                    file.delete()
                    status = UpdateStatus.Failed(info, problem)
                    return@launch
                }
                status = UpdateStatus.Ready(info, file)
            } catch (e: CancellationException) {
                status = UpdateStatus.Available(info)
                throw e
            } catch (e: UpdateException) {
                status = UpdateStatus.Failed(info, e.code)
            } catch (e: Exception) {
                status = UpdateStatus.Failed(info, Updater.errorCode(e))
            }
        }
    }

    fun cancelDownload() {
        job?.cancel()
    }

    /** Abre el permiso de instalación de Android o el instalador, según corresponda. */
    fun install(ctx: Context) {
        val ready = status as? UpdateStatus.Ready ?: return
        val app = ctx.applicationContext
        if (!Updater.canInstall(app)) {
            needsPermission = true
            Updater.openInstallSettings(app)
            return
        }
        needsPermission = false
        try {
            Updater.install(app, ready.file)
        } catch (_: Exception) {
            status = UpdateStatus.Failed(ready.info, "installer")
        }
    }
}

/** Mensajes de error específicos: no oculta DNS, HTTP, rate limit, firma ni errores del APK. */
fun updateErrorText(code: String): String = when {
    code == "ratelimit" -> tr("GitHub limitó las consultas por ahora. Inténtalo más tarde.", "GitHub is rate-limiting requests. Try again later.")
    code == "notfound" -> tr("No se encontró la última Release. Comprueba que el repositorio tenga una versión publicada.", "The latest Release was not found. Check that the repository has a published release.")
    code == "parse" -> tr("GitHub devolvió datos de versión inválidos o un JSON que no se pudo leer.", "GitHub returned invalid version data or unreadable JSON.")
    code == "installedversion" -> tr("No se pudo leer la versión instalada de la aplicación.", "Could not read the installed app version.")
    code == "dns" -> tr("No se pudo resolver el servidor de GitHub (DNS). Comprueba la conexión o prueba otra red.", "GitHub's server could not be resolved (DNS). Check your connection or try another network.")
    code == "timeout" -> tr("La conexión tardó demasiado. Comprueba tu red e inténtalo de nuevo.", "The connection timed out. Check your network and try again.")
    code == "ssl" -> tr("No se pudo establecer una conexión segura con GitHub. Revisa la fecha y hora del dispositivo.", "A secure connection to GitHub could not be established. Check the device date and time.")
    code == "connect" -> tr("No se pudo conectar con GitHub. La red podría estar bloqueando la conexión.", "Could not connect to GitHub. The network may be blocking the connection.")
    code == "forbidden" -> tr("GitHub rechazó la consulta (403). Inténtalo más tarde.", "GitHub rejected the request (403). Try again later.")
    code == "unauthorized" -> tr("GitHub no autorizó la consulta pública. Comprueba la configuración del repositorio.", "GitHub did not authorize the public request. Check repository settings.")
    code == "server" -> tr("GitHub no está disponible temporalmente (error del servidor).", "GitHub is temporarily unavailable (server error).")
    code == "checksum" -> tr("La APK descargada no coincide con su SHA-256. Se canceló la instalación.", "The downloaded APK does not match its SHA-256 digest. Installation was cancelled.")
    code == "security" -> tr("Android bloqueó el acceso a internet para esta aplicación. Revisa los permisos.", "Android blocked this app's internet access. Check its permissions.")
    code == "network" -> tr("Falló la conexión de red. Comprueba que tengas internet y vuelve a intentarlo.", "The network request failed. Check your internet connection and try again.")
    code == "unreadable" -> tr("El archivo descargado no es un APK válido.", "The downloaded file is not a valid APK.")
    code == "package" -> tr("El APK pertenece a otra aplicación (applicationId diferente).", "The APK belongs to another app (different applicationId).")
    code == "version" -> tr("El APK no tiene un versionCode superior al instalado.", "The APK does not have a higher versionCode than the installed app.")
    code == "minsdk" -> tr("El APK necesita una versión de Android más reciente que la de este dispositivo.", "The APK requires a newer Android version than this device.")
    code == "signature" -> tr("La firma del APK no coincide con la aplicación instalada. Android no permitiría actualizarla encima.", "The APK signature does not match the installed app. Android would not allow an in-place update.")
    code == "size" -> tr("La descarga quedó incompleta. Inténtalo de nuevo.", "The download is incomplete. Try again.")
    code == "io" -> tr("No se pudo guardar el archivo descargado.", "Could not save the downloaded file.")
    code == "installer" -> tr("No se pudo abrir el instalador de Android.", "Could not open Android's installer.")
    code.startsWith("http") -> tr("GitHub respondió con un error ($code).", "GitHub responded with an error ($code).")
    else -> tr("Ocurrió un error inesperado al actualizar ($code).", "An unexpected update error occurred ($code).")
}

private fun cleanNotes(md: String): String =
    md.replace("\r", "").lines().joinToString("\n") { line ->
        line.trim()
            .replace(Regex("^#{1,6}\\s*"), "")
            .replace(Regex("^[-*]\\s+"), "• ")
            .replace("**", "").replace("__", "").replace("`", "")
    }.replace(Regex("\\n{3,}"), "\n\n").trim()

private fun formatMb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)

/** Pantalla independiente de actualizaciones, abierta desde el icono junto a la lupa. */
@Composable
fun UpdateSettingsSection(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val installed = remember { Updater.installedVersionName(ctx) to Updater.installedVersionCode(ctx) }
    val auto = remember { mutableStateOf(Updater.autoCheckEnabled(ctx)) }
    val current = UpdateState.status
    val busy = current is UpdateStatus.Checking || current is UpdateStatus.Downloading

    LaunchedEffect(current) {
        if (current is UpdateStatus.Available) UpdateState.markUpdatesSeen(ctx)
    }

    Page(tr("Actualizaciones", "Updates"), false, onBack, showSearch = false) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(tr("Versión instalada", "Installed version"), style = MaterialTheme.typography.titleSmall)
            Text(
                "${installed.first}  ·  ${tr("código", "code")} ${installed.second}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { UpdateState.check(ctx) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (current is UpdateStatus.Checking) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 10.dp).size(18.dp), strokeWidth = 2.dp)
                    Text(tr("Comprobando GitHub…", "Checking GitHub…"))
                } else {
                    Text(tr("Buscar actualizaciones", "Check for updates"))
                }
            }
            Spacer(Modifier.height(10.dp))

            when (current) {
                is UpdateStatus.Idle -> Text(
                    tr("La app consultará la última versión publicada en GitHub Releases. También puedes comprobarla manualmente.", "The app checks the latest version published on GitHub Releases. You can also check manually."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                is UpdateStatus.Checking -> Text(tr("Consultando la API de GitHub en segundo plano…", "Checking GitHub's API in the background…"))
                is UpdateStatus.UpToDate -> Text(
                    tr("✓ Ya tienes la última versión (${current.currentVersion}).", "✓ You have the latest version (${current.currentVersion})."),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                is UpdateStatus.Available -> Column {
                    Text(tr("Nueva versión disponible: ${current.info.latest.tag}", "New version available: ${current.info.latest.tag}"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    if (current.info.latest.date.isNotBlank()) Text(tr("Publicada: ${current.info.latest.date}", "Published: ${current.info.latest.date}"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("Cambios de esta versión", "Release notes"), fontWeight = FontWeight.SemiBold)
                    Text(
                        cleanNotes(current.info.latest.body).ifBlank { tr("Esta versión no incluye notas.", "This release has no notes.") },
                        Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState()).padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${current.info.apk.name}  ·  ${formatMb(current.info.apk.size)}" + if (current.info.apk.sha256.isNotBlank()) "  ·  SHA-256" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { UpdateState.download(ctx, current.info) }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Descargar APK", "Download APK"))
                    }
                }
                is UpdateStatus.NoApk -> Text(
                    tr("La versión ${current.tag} está publicada, pero todavía no tiene un APK adjunto.", "Version ${current.tag} is published, but it does not have an APK attached yet."),
                    color = MaterialTheme.colorScheme.error,
                )
                is UpdateStatus.Error -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(updateErrorText(current.code), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { UpdateState.check(ctx) }) { Text(tr("Reintentar comprobación", "Retry check")) }
                }
                is UpdateStatus.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Descargando ${current.info.latest.tag}…", "Downloading ${current.info.latest.tag}…"), fontWeight = FontWeight.SemiBold)
                    val fraction = if (current.total > 0) (current.done.toFloat() / current.total).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Text(
                        if (current.total > 0) "${(fraction * 100).toInt()}%  ·  ${formatMb(current.done)} / ${formatMb(current.total)}" else formatMb(current.done),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = { UpdateState.cancelDownload() }) { Text(tr("Cancelar descarga", "Cancel download")) }
                }
                is UpdateStatus.Ready -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("APK descargado y verificado correctamente.", "APK downloaded and verified successfully."), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    if (UpdateState.needsPermission) Text(
                        tr("Activa el permiso para instalar aplicaciones desde MH3 Database en los ajustes de Android y vuelve aquí.", "Allow MH3 Database to install apps in Android settings, then return here."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) else Text(tr("Listo para instalar la versión ${current.info.latest.tag}.", "Ready to install version ${current.info.latest.tag}."))
                    Button(onClick = { UpdateState.install(ctx) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (UpdateState.needsPermission) tr("Volver a comprobar permiso e instalar", "Check permission and install") else tr("Instalar actualización", "Install update"))
                    }
                }
                is UpdateStatus.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(updateErrorText(current.code), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { UpdateState.download(ctx, current.info) }) { Text(tr("Reintentar descarga", "Retry download")) }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(tr("Buscar al abrir la app", "Check on app startup"), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        tr("Como máximo cada 12 horas. Solo consulta GitHub; el resto de la app funciona sin conexión.", "At most once every 12 hours. It only checks GitHub; the rest of the app works offline."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = auto.value,
                    onCheckedChange = { enabled ->
                        auto.value = enabled
                        Updater.setAutoCheck(ctx, enabled)
                    },
                )
            }
        }
    }
}
