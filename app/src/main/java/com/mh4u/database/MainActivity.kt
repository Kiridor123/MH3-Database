package com.mh4u.database

import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import com.mh4u.database.data.Db
import com.mh4u.database.data.UserDb
import com.mh4u.database.ui.AppRoot
import com.mh4u.database.ui.IconCache
import com.mh4u.database.ui.Loading
import com.mh4u.database.ui.Mh4uTheme
import com.mh4u.database.ui.QueryCache
import com.mh4u.database.ui.ThemeSettings
import com.mh4u.database.ui.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Mide un bloque y lo anota en logcat (etiqueta MH4U-Startup). Solo informa: no altera el resultado ni las excepciones. */
private inline fun <T> timed(label: String, block: () -> T): T {
    val t0 = SystemClock.elapsedRealtime()
    try {
        return block()
    } finally {
        Log.d("MH4U-Startup", "$label: ${SystemClock.elapsedRealtime() - t0} ms")
    }
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Asegura el fix de Foundation 1.13 antes de crear cualquier contenido Compose.
        ComposeFoundationFlags.isDraggableInitialPassConsumptionFixEnabled = true
        val createdAt = SystemClock.elapsedRealtime()
        ThemeSettings.load(applicationContext)
        Wallpaper.loadDim(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val app = applicationContext
        setContent {
            Mh4uTheme {
                var ready by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    withContext(Dispatchers.IO) {
                        // En paralelo: la base de usuario no depende de la base de datos del juego.
                        coroutineScope {
                            val user = async { timed("UserDb.init") { UserDb.init(app) } }
                            val wall = async { timed("Wallpaper.load") { Wallpaper.load(app) } }
                            timed("Db.init") { Db.init(app) }
                            user.await()
                            wall.await()
                        }
                    }
                    ready = true
                    Log.d("MH4U-Startup", "listo para mostrar AppRoot: ${SystemClock.elapsedRealtime() - createdAt} ms desde onCreate")
                }
                // Marca el "totalmente dibujado" para medirlo con `adb logcat | grep Fully` o `am start -W`.
                LaunchedEffect(ready) { if (ready) reportFullyDrawn() }
                if (ready) AppRoot() else Loading()
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) QueryCache.clear()
        // Con la app ya en segundo plano nadie ve los iconos: se pueden soltar. En primer plano NO se vacían
        // (evita una avalancha de recargas en la pantalla visible); se recargan bajo demanda al volver.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) IconCache.clear()
    }
}
