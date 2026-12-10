package com.mh4u.database.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.io.File
import kotlin.math.roundToInt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** A color choice. brand = null means Material You (colors from the wallpaper, Android 12+). */
class Palette(val es: String, val en: String, val brand: Color?)

val palettes = listOf(
    Palette("Material You (fondo de pantalla)", "Material You (wallpaper)", null),
    Palette("Naranja", "Orange", Color(0xFFE65100)),
    Palette("Rojo", "Red", Color(0xFFC62828)),
    Palette("Rosa", "Pink", Color(0xFFAD1457)),
    Palette("Morado", "Purple", Color(0xFF6A1B9A)),
    Palette("Índigo", "Indigo", Color(0xFF283593)),
    Palette("Azul", "Blue", Color(0xFF1565C0)),
    Palette("Verde azulado", "Teal", Color(0xFF00695C)),
    Palette("Verde", "Green", Color(0xFF2E7D32)),
    Palette("Café", "Brown", Color(0xFF5D4037)),
    Palette("Gris", "Gray", Color(0xFF455A64)),
)

/** Color del texto elegido en Opciones. color = null: el del modo (claro u oscuro). */
class TextColorOpt(val es: String, val en: String, val color: Color?)

val textColors = listOf(
    TextColorOpt("Automático (según el modo)", "Automatic (by mode)", null),
    TextColorOpt("Blanco", "White", Color(0xFFFFFFFF)),
    TextColorOpt("Negro", "Black", Color(0xFF000000)),
    TextColorOpt("Amarillo", "Yellow", Color(0xFFFFE066)),
    TextColorOpt("Naranja", "Orange", Color(0xFFFFB366)),
    TextColorOpt("Rojo claro", "Light red", Color(0xFFFF8A80)),
    TextColorOpt("Rosa", "Pink", Color(0xFFF8A5C8)),
    TextColorOpt("Lila", "Lilac", Color(0xFFD1B3FF)),
    TextColorOpt("Azul claro", "Light blue", Color(0xFF8AB4FF)),
    TextColorOpt("Celeste", "Cyan", Color(0xFF80DEEA)),
    TextColorOpt("Verde", "Green", Color(0xFFA5D6A7)),
    TextColorOpt("Marrón", "Brown", Color(0xFF6D4C41)),
)

/** Opciones de apariencia guardadas en SharedPreferences: paleta de acentos, modo oscuro/claro y color del texto. */
object ThemeSettings {
    var index by mutableIntStateOf(1)
        private set

    /** true = fondo negro (modo original); false = modo claro. */
    var dark by mutableStateOf(true)
        private set

    var textIndex by mutableIntStateOf(0)
        private set

    private fun default() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0 else 1
    private fun prefs(context: Context) = context.getSharedPreferences("mh4u", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val prefs = prefs(context)
        index = prefs.getInt("palette", default()).coerceIn(0, palettes.lastIndex)
        if (palettes[index].brand == null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) index = 1
        dark = prefs.getBoolean("dark_mode", true)
        textIndex = prefs.getInt("text_color", 0).coerceIn(0, textColors.lastIndex)
    }

    fun set(context: Context, i: Int) {
        index = i
        prefs(context).edit().putInt("palette", i).apply()
    }

    fun setDark(context: Context, v: Boolean) {
        dark = v
        prefs(context).edit().putBoolean("dark_mode", v).apply()
    }

    fun setTextColor(context: Context, i: Int) {
        textIndex = i.coerceIn(0, textColors.lastIndex)
        prefs(context).edit().putInt("text_color", textIndex).apply()
    }
}

private val Black = Color(0xFF000000)

private val White = Color(0xFFFFFFFF)
private val InkLight = Color(0xFF1B1B1B)

private fun schemeFor(brand: Color, dark: Boolean): ColorScheme {
    if (!dark) {
        return lightColorScheme(
            primary = brand, onPrimary = White,
            primaryContainer = brand, onPrimaryContainer = White,
            secondary = brand, secondaryContainer = lerp(White, brand, 0.25f), onSecondaryContainer = InkLight,
            tertiary = Color(0xFF8A7F00),
            tertiaryContainer = Color(0xFFDDD233), onTertiaryContainer = Black,
            background = White, onBackground = InkLight,
            surface = White, onSurface = InkLight, onSurfaceVariant = Color(0xFF4A4A4A),
            surfaceContainer = lerp(White, brand, 0.08f),
            surfaceContainerHigh = lerp(White, brand, 0.16f),
            surfaceContainerHighest = lerp(White, brand, 0.22f),
            outline = Color(0xFF777777), outlineVariant = Color(0xFFCCCCCC),
        )
    }
    val accent = lerp(brand, Color.White, 0.55f)
    return darkColorScheme(
        primary = accent, onPrimary = Black,
        primaryContainer = brand, onPrimaryContainer = Color.White,
        secondary = accent, tertiary = Color(0xFFDDD233),
        tertiaryContainer = Color(0xFFDDD233), onTertiaryContainer = Black,
        background = Black, onBackground = Color(0xFFEDEDED),
        surface = Black, onSurface = Color(0xFFEDEDED), onSurfaceVariant = Color(0xFFC4C4C4),
        surfaceContainer = lerp(Black, brand, 0.12f),
        surfaceContainerHigh = lerp(Black, brand, 0.25f),
        surfaceContainerHighest = lerp(Black, brand, 0.32f),
        outline = Color(0xFF8A8A8A), outlineVariant = Color(0xFF3A3A3A),
    )
}

/**
 * Tema Material 3: fondo negro (modo oscuro) o blanco (modo claro). El acento sale de la paleta elegida y el color del
 * texto se puede cambiar aparte (Opciones). Los iconos de la barra de estado se ajustan al modo.
 */
@Composable
fun Mh4uTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = ThemeSettings.dark
    val p = palettes[ThemeSettings.index.coerceIn(0, palettes.lastIndex)]
    val base = if (dark) Black else White
    var scheme = if (p.brand == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) {
            val d = dynamicDarkColorScheme(ctx)
            d.copy(
                background = Black, surface = Black,
                surfaceContainer = lerp(Black, d.primaryContainer, 0.4f),
                surfaceContainerHigh = lerp(Black, d.primaryContainer, 0.7f),
                surfaceContainerHighest = d.primaryContainer,
                outlineVariant = Color(0xFF3A3A3A),
            )
        } else {
            val d = dynamicLightColorScheme(ctx)
            d.copy(
                background = White, surface = White,
                surfaceContainer = lerp(White, d.primaryContainer, 0.35f),
                surfaceContainerHigh = lerp(White, d.primaryContainer, 0.6f),
                surfaceContainerHighest = d.primaryContainer,
                outlineVariant = Color(0xFFCCCCCC),
            )
        }
    } else {
        schemeFor(p.brand ?: palettes[1].brand!!, dark)
    }
    val tc = textColors[ThemeSettings.textIndex.coerceIn(0, textColors.lastIndex)].color
    if (tc != null) {
        scheme = scheme.copy(onBackground = tc, onSurface = tc, onSurfaceVariant = lerp(tc, base, 0.25f))
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                val c = WindowCompat.getInsetsController(window, view)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * Fondo de pantalla personalizado (Opciones). La imagen se copia a la carpeta privada de la app (reducida a ~2400 px)
 * para no depender de permisos ni de que la foto original siga existiendo.
 */
object Wallpaper {
    var image by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Cuánto se oscurece la imagen para que el texto se lea bien (0 = nada, 0.9 = casi negro). */
    var dim by mutableFloatStateOf(0.55f)
        private set

    private fun file(ctx: Context) = File(ctx.filesDir, "wallpaper.jpg")
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("mh4u", Context.MODE_PRIVATE)

    fun loadDim(ctx: Context) {
        dim = prefs(ctx).getFloat("wall_dim", 0.55f).coerceIn(0f, 0.9f)
    }

    fun setDim(ctx: Context, v: Float) {
        dim = v.coerceIn(0f, 0.9f)
        prefs(ctx).edit().putFloat("wall_dim", dim).apply()
    }

    /** Lee la imagen guardada. Llamar fuera del hilo principal. */
    fun load(ctx: Context) {
        val f = file(ctx)
        image = if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() else null
    }

    /** Copia la imagen elegida. Llamar fuera del hilo principal. Devuelve false si no se pudo leer. */
    fun import(ctx: Context, uri: Uri): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2400) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (raw == null) {
            false
        } else {
            val longest = maxOf(raw.width, raw.height)
            val bmp = if (longest > 2400) {
                val k = 2400f / longest
                Bitmap.createScaledBitmap(raw, (raw.width * k).roundToInt(), (raw.height * k).roundToInt(), true)
            } else {
                raw
            }
            file(ctx).outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            load(ctx)
            true
        }
    } catch (e: Exception) {
        false
    }

    fun remove(ctx: Context) {
        file(ctx).delete()
        image = null
    }
}

/** Color base del tema (negro o blanco), o la imagen elegida recortada al centro y atenuada con ese color. Se lee el estado dentro del dibujo: cambia al instante. */
fun Modifier.wallpaperBackground(base: Color): Modifier = drawBehind {
    drawRect(base)
    val img = Wallpaper.image
    if (img != null) {
        val scale = maxOf(size.width / img.width, size.height / img.height)
        val sw = (size.width / scale).roundToInt().coerceIn(1, img.width)
        val sh = (size.height / scale).roundToInt().coerceIn(1, img.height)
        drawImage(
            img,
            srcOffset = IntOffset((img.width - sw) / 2, (img.height - sh) / 2),
            srcSize = IntSize(sw, sh),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        drawRect(base.copy(alpha = Wallpaper.dim))
    }
}
