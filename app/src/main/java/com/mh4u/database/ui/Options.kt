package com.mh4u.database.ui

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opciones: paleta de colores y fondo de pantalla personalizado. */
@Composable
fun OptionsScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Wallpaper.import(ctx, uri) }
                if (!ok) Toast.makeText(ctx, tr("No se pudo leer la imagen", "Could not read the image"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    Page(tr("Opciones", "Options"), true, onMenu) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { Header(tr("Apariencia", "Appearance")) }
            item {
                ListRow(
                    tr("Modo oscuro", "Dark mode"),
                    subtitle = if (ThemeSettings.dark) tr("Fondo negro", "Black background") else tr("Modo claro: fondo blanco", "Light mode: white background"),
                    onClick = { ThemeSettings.setDark(ctx, !ThemeSettings.dark) },
                    trailing = { Switch(checked = ThemeSettings.dark, onCheckedChange = { v -> ThemeSettings.setDark(ctx, v) }) },
                )
            }
            item { Header(tr("Color del texto", "Text color")) }
            item {
                Note(
                    tr(
                        "Cambia el color de las letras de toda la app. En automático el texto es claro en modo oscuro y oscuro en modo claro.",
                        "Changes the color of the text across the app. On automatic the text is light in dark mode and dark in light mode.",
                    ),
                )
            }
            itemsIndexed(textColors) { i, t ->
                val swatch = t.color ?: if (ThemeSettings.dark) Color.White else Color.Black
                ListRow(
                    tr(t.es, t.en),
                    onClick = { ThemeSettings.setTextColor(ctx, i) },
                    leading = { Box(Modifier.size(32.dp).clip(CircleShape).background(swatch).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)) },
                    trailing = {
                        if (i == ThemeSettings.textIndex) Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    },
                )
            }

            item { Header(tr("Paleta de colores", "Color palette")) }
            item { Note(tr("Cambia el color de barras y acentos. Sin fondo de pantalla, el fondo es negro (o blanco en modo claro).", "Changes bar and accent colors. Without a wallpaper the background is black (or white in light mode).")) }
            itemsIndexed(palettes) { i, p ->
                val canUse = p.brand != null || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                if (canUse) {
                    val dot = p.brand ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicDarkColorScheme(ctx).primaryContainer else Color.Gray
                    ListRow(
                        tr(p.es, p.en),
                        onClick = { ThemeSettings.set(ctx, i) },
                        leading = { Box(Modifier.size(32.dp).clip(CircleShape).background(dot)) },
                        trailing = {
                            if (i == ThemeSettings.index) Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                        },
                    )
                }
            }

            item { Header(tr("Fondo de pantalla", "Wallpaper")) }
            item {
                Note(
                    tr(
                        "Elige una imagen de tu galería para usarla de fondo en toda la app. Se guarda una copia dentro de la app.",
                        "Pick an image from your gallery to use as the background everywhere. A copy is stored inside the app.",
                    ),
                )
            }
            item {
                val img = Wallpaper.image
                ListRow(
                    tr("Elegir imagen", "Choose image"),
                    subtitle = if (img == null) tr("Ninguna (fondo liso)", "None (plain background)") else tr("Toca para cambiarla", "Tap to change it"),
                    onClick = { picker.launch("image/*") },
                    leading = {
                        if (img != null) {
                            Image(img, null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                        } else {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
                        }
                    },
                )
            }
            if (Wallpaper.image != null) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            tr("Oscurecer fondo: ", "Dim background: ") + (Wallpaper.dim * 100).toInt() + "%",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Slider(
                            value = Wallpaper.dim,
                            onValueChange = { v -> Wallpaper.setDim(ctx, v) },
                            valueRange = 0f..0.9f,
                        )
                        Text(
                            tr("Más oscuro = el texto se lee mejor.", "Darker = text is easier to read."),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    ListRow(
                        tr("Quitar fondo de pantalla", "Remove wallpaper"),
                        onClick = { Wallpaper.remove(ctx) },
                    )
                }
            }

        }
    }
}
