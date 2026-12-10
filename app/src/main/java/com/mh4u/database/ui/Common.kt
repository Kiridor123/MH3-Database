@file:OptIn(ExperimentalMaterial3Api::class)

package com.mh4u.database.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabPosition
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.mh4u.database.data.Comp
import com.mh4u.database.data.Db
import com.mh4u.database.data.Ref
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

fun tr(es: String, en: String): String = if (Db.isEs) es else en

/** Accesos globales de la barra superior, proporcionados por AppRoot. */
val LocalGlobalSearch = staticCompositionLocalOf<(() -> Unit)?> { null }
val LocalGlobalUpdates = staticCompositionLocalOf<(() -> Unit)?> { null }
val LocalHasUnseenUpdate = staticCompositionLocalOf { false }

object Pal {
    val item = listOf(
        0xFFFFFFFF, 0xFFF85858, 0xFF70C888, 0xFF90B0F8, 0xFFF8D058, 0xFFB890C0, 0xFF98D8F0,
        0xFFF89858, 0xFFE890A0, 0xFFC6F29F, 0xFFA0A0A0, 0xFFE2A626, 0xFF5CCCFF, 0xFF639929,
        0xFFAA3C3C, 0xFF4066BB, 0xFF803A8E,
    ).map { Color(it) }
    val rare = listOf(
        0xFFFFFFFF, 0xFFB53BC6, 0xFFFBD646, 0xFFF287A2, 0xFF57D284, 0xFF90B0F8,
        0xFFFF3E56, 0xFF9ACCFF, 0xFFFF9A53, 0xFFFF33FF, 0xFF5834B8,
    ).map { Color(it) }
}

/** Armor and weapon icons are tinted by rarity; the others by their icon_color. */
fun tintFor(icon: String, color: Int, rarity: Int): Color? = when {
    icon.startsWith("icon_") -> Pal.rare.getOrNull(rarity - 1)
    color > 0 -> Pal.item.getOrNull(color)
    else -> null
}

fun slotsText(n: Int): String = "○".repeat(n) + "–".repeat((3 - n).coerceAtLeast(0))

fun rankOfRarity(r: Int): String = when {
    r <= 3 -> tr("Rango Bajo", "Low Rank")
    r <= 7 -> tr("Rango Alto", "High Rank")
    else -> tr("Rango G", "G Rank")
}

private val drawableIds = ConcurrentHashMap<String, Int>()

/** Resolves a drawable by name once per process (names come from SQLite, so it must stay dynamic). */
fun drawableId(ctx: Context, name: String): Int {
    if (name.isBlank()) return 0
    return drawableIds.getOrPut(name) { ctx.resources.getIdentifier(name.lowercase(), "drawable", ctx.packageName) }
}

/**
 * Iconos ya decodificados en memoria. Antes cada fila decodificaba su PNG en el hilo principal mientras
 * se hacía scroll (era la causa principal del lag). Ahora se decodifica una vez, fuera del hilo principal,
 * y las filas siguientes lo toman de aquí al instante.
 */
internal object IconCache {
    private val cache = object : LruCache<Int, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 10).toInt().coerceIn(8 * 1024 * 1024, 40 * 1024 * 1024),
    ) {
        override fun sizeOf(key: Int, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val missing = java.util.Collections.newSetFromMap(ConcurrentHashMap<Int, Boolean>())

    // Un candado por drawable: si varias filas piden el mismo icono a la vez (p. ej. 20 filas con la misma poción),
    // solo la primera lo decodifica; las demás esperan y lo toman de la caché. Hay un candado por id distinto
    // (cientos como máximo), no por fila. Dispatchers.Default ya acota cuántas decodificaciones corren en paralelo.
    private val locks = ConcurrentHashMap<Int, Any>()

    fun peek(id: Int): ImageBitmap? = cache.get(id)

    /** Decodifica (si hace falta) y guarda. Llamar fuera del hilo principal. */
    fun load(ctx: Context, id: Int): ImageBitmap? {
        cache.get(id)?.let { return it }
        if (id in missing) return null
        return synchronized(locks.getOrPut(id) { Any() }) { loadLocked(ctx, id) }
    }

    // Se repite la comprobación dentro del candado: otro hilo pudo terminar mientras este esperaba.
    private fun loadLocked(ctx: Context, id: Int): ImageBitmap? {
        cache.get(id)?.let { return it }
        if (id in missing) return null
        val bmp = try {
            BitmapFactory.decodeResource(ctx.resources, id)
        } catch (e: Exception) {
            null
        }
        if (bmp == null) {
            missing.add(id)
            return null
        }
        val img = bmp.asImageBitmap()
        cache.put(id, img)
        return img
    }

    fun clear() = cache.evictAll()
}

@Composable
fun DbIcon(name: String, modifier: Modifier = Modifier, size: Dp = 40.dp, tint: Color? = null) {
    val ctx = LocalContext.current
    val id = remember(name) { drawableId(ctx, name) }
    if (id == 0) {
        Spacer(modifier.size(size))
        return
    }
    var bmp by remember(id) { mutableStateOf(IconCache.peek(id)) }
    if (bmp == null) {
        LaunchedEffect(id) { bmp = withContext(Dispatchers.Default) { IconCache.load(ctx, id) } }
    }
    val b = bmp
    if (b != null) {
        val filter = remember(tint) { tint?.let { ColorFilter.tint(it, BlendMode.Modulate) } }
        Image(bitmap = b, contentDescription = null, modifier = modifier.size(size), colorFilter = filter)
    } else {
        Spacer(modifier.size(size))
    }
}

@Composable
fun ItemIcon(r: Ref, size: Dp = 40.dp) = DbIcon(r.icon, size = size, tint = tintFor(r.icon, r.color, r.rarity))

@Composable
fun <T> rememberQuery(key: Any?, block: () -> T): T? {
    val state = produceState<T?>(initialValue = null, key) {
        value = withContext(Dispatchers.IO) { block() }
    }
    return state.value
}

/** Small in-memory cache of query results. Only for read-only game data, never for user.db data. */
internal class Hit(val v: Any?)

internal object QueryCache {
    // Límite doble: máximo de consultas Y máximo de "peso" (elementos totales retenidos),
    // para que unas pocas listas enormes no acaparen la RAM en teléfonos modestos.
    private const val MAX_ENTRIES = 160
    private const val MAX_WEIGHT = 14_000
    private var weight = 0
    private val lru = LinkedHashMap<Any, Hit>(64, 0.75f, true)

    private fun weightOf(h: Hit): Int = (h.v as? Collection<*>)?.size?.coerceAtLeast(1) ?: 1

    @Synchronized fun peek(key: Any): Hit? = lru[key]

    @Synchronized fun put(key: Any, hit: Hit) {
        lru.put(key, hit)?.let { weight -= weightOf(it) }
        weight += weightOf(hit)
        val it = lru.entries.iterator()
        while ((lru.size > MAX_ENTRIES || weight > MAX_WEIGHT) && lru.size > 1 && it.hasNext()) {
            val e = it.next()
            if (e.value === hit) continue // nunca expulsar lo que acaba de entrar
            weight -= weightOf(e.value)
            it.remove()
        }
    }

    /** Libera todo bajo presión de memoria; las pantallas volverán a consultar SQLite al abrirse. */
    @Synchronized fun clear() {
        lru.clear()
        weight = 0
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> load(tag: String, key: Any?, block: () -> T): T {
        val ck: Any = tag to key
        val hit = peek(ck)
        if (hit != null) return hit.v as T
        val v = withContext(Dispatchers.IO) { block() }
        put(ck, Hit(v))
        return v
    }
}

/**
 * Like [rememberQuery] but the result survives the composable leaving the screen.
 * [tag] must be unique per query (it is part of the cache key together with [key]).
 */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T> rememberCached(tag: String, key: Any?, block: () -> T): T? {
    val ck: Any = tag to key
    val state = remember(ck) { mutableStateOf(QueryCache.peek(ck)?.v as T?) }
    LaunchedEffect(ck) {
        if (QueryCache.peek(ck) == null) state.value = QueryCache.load(tag, key, block)
    }
    return state.value
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun Empty(text: String = tr("Sin datos", "No data")) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Section band (like "Habilidades" / "Elaboración" in the reference). */
@Composable
fun Header(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Colored sub-heading (like "Create", "Body Carve"). */
@Composable
fun Group(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun Note(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .fillMaxWidth()
            .drawBehind {
                val y = size.height - 0.5f
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1f)
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun StatRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
fun Stat(value: String, label: String, valueColor: Color = Color.Unspecified) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = valueColor, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BigHeader(title: String, subtitle: String? = null, icon: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(16.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ResistRow(icon: String, label: String, value: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DbIcon(icon, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value.toString(), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Indicador ligado al desplazamiento real del pager. A diferencia del indicador Material por
 * defecto (que anima desde selectedTabIndex), este interpola posición y ancho en cada frame del
 * gesto, por lo que acompaña al dedo y no espera a settledPage.
 */
@Composable
private fun PagerTabIndicator(
    pagerState: PagerState,
    tabPositions: List<TabPosition>,
    color: Color,
) {
    if (tabPositions.isEmpty()) return

    val page = pagerState.currentPage.coerceIn(0, tabPositions.lastIndex)
    val pageOffset = pagerState.currentPageOffsetFraction
    val nextPage = (page + if (pageOffset >= 0f) 1 else -1).coerceIn(0, tabPositions.lastIndex)
    val fraction = abs(pageOffset).coerceIn(0f, 1f)
    val start = tabPositions[page]
    val end = tabPositions[nextPage]
    val indicatorLeft = lerp(start.left, end.left, fraction)
    val indicatorWidth = lerp(start.width, end.width, fraction)

    Box(
        Modifier
            .fillMaxWidth()
            .wrapContentSize(Alignment.BottomStart)
            .offset(x = indicatorLeft)
            .width(indicatorWidth)
            .height(3.dp)
            .background(color),
    )
}

/**
 * Common page: top bar (menu or back), optional tabs, content for the selected tab.
 * [tabIcons] (same size as [tabs]) switches to a fixed tab row where a non-empty entry draws that drawable instead of the label.
 * [tabControl] lets the caller own the selected tab; [tabActions] adds top-bar actions that depend on the selected tab.
 */
@Composable
fun Page(
    title: String,
    isRoot: Boolean,
    onNav: () -> Unit,
    tabs: List<String> = emptyList(),
    actions: @Composable () -> Unit = {},
    fab: (@Composable () -> Unit)? = null,
    tabIcons: List<String>? = null,
    tabControl: MutableIntState? = null,
    tabActions: (@Composable (Int) -> Unit)? = null,
    equalTabs: Boolean = false,
    showSearch: Boolean = true,
    content: @Composable (Int) -> Unit,
) {
    val ownTab = rememberSaveable { mutableIntStateOf(0) }
    val tabState = tabControl ?: ownTab
    var tab by tabState
    val pagerState = rememberPagerState(
        initialPage = tab.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
        pageCount = { tabs.size.coerceAtLeast(1) },
    )
    val pageSpec = tween<Float>(durationMillis = 160, easing = FastOutSlowInEasing)
    // La pestaña solo cambia el estado seleccionado. Un único efecto es responsable de animar el pager;
    // así evitamos dos animateScrollToPage simultáneos cuando el usuario toca una pestaña.
    val select: (Int) -> Unit = { i ->
        if (tabs.isNotEmpty()) tab = i.coerceIn(0, tabs.lastIndex)
    }
    if (tabs.size > 1) {
        // Sincroniza también cambios externos (por ejemplo, al abrir una pieza de armadura concreta).
        // Si hay un gesto en curso, espera a que el pager termine antes de iniciar una animación programática.
        LaunchedEffect(tab, tabs.size) {
            val target = tab.coerceIn(0, tabs.lastIndex)
            snapshotFlow { pagerState.isScrollInProgress }.first { moving -> !moving }
            if (pagerState.targetPage != target) {
                pagerState.animateScrollToPage(target, animationSpec = pageSpec)
            }
        }
        // Solo se confirma la pestaña cuando el gesto termina (settledPage); targetPage puede cambiar durante un arrastre diagonal
        // y no debe disparar una segunda sincronización mientras la lista vertical todavía está desplazándose.
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }
                .distinctUntilChanged()
                .collect { page ->
                    if (tab != page) tab = page
                }
        }
        // No se fuerza otra animación retrasada: HorizontalPager + flingBehavior ya realizan el ajuste final.
    }
    val cs = MaterialTheme.colorScheme
    val openSearch = LocalGlobalSearch.current
    val openUpdates = LocalGlobalUpdates.current
    val hasUnseenUpdate = LocalHasUnseenUpdate.current
    // El fondo (negro o la imagen elegida en Opciones) se dibuja en cada pantalla: así las transiciones no se ven transparentes.
    Box(Modifier.fillMaxSize().wallpaperBackground(cs.background)) {
    Scaffold(
        containerColor = Color.Transparent,
        // El Scaffold transparente no debe heredar el color negro por defecto del sistema.
        // El fondo de la app es negro, así que el contenido debe usar el color claro del tema.
        contentColor = cs.onSurface,
        floatingActionButton = { fab?.invoke() },
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                // Barra superior en forma de pastilla (esquinas redondeadas) con la lupa siempre en la esquina.
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer,
                    shadowElevation = 6.dp,
                ) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onNav) {
                            Icon(if (isRoot) Icons.Filled.Menu else Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        }
                        Text(
                            title,
                            Modifier.weight(1f).padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        actions()
                        tabActions?.invoke(tab)
                        if (showSearch && openUpdates != null) {
                            BadgedBox(badge = { if (hasUnseenUpdate) Badge() }) {
                                IconButton(onClick = openUpdates) {
                                    Icon(Icons.Filled.Update, contentDescription = tr("Actualizaciones", "Updates"))
                                }
                            }
                        }
                        if (showSearch && openSearch != null) {
                            IconButton(onClick = openSearch) {
                                Icon(Icons.Filled.Search, contentDescription = tr("Buscar", "Search"))
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                }
                if (tabs.isNotEmpty()) {
                    val sel = pagerState.currentPage.coerceIn(0, tabs.lastIndex)
                    if (tabIcons != null) {
                        TabRow(
                            selectedTabIndex = sel,
                            containerColor = Color.Transparent,
                            contentColor = cs.onSurface,
                            indicator = { positions -> PagerTabIndicator(pagerState, positions, cs.primary) },
                        ) {
                            tabs.forEachIndexed { i, t ->
                                val ic = tabIcons.getOrNull(i).orEmpty()
                                Tab(selected = sel == i, onClick = { select(i) }, modifier = Modifier.height(56.dp)) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (ic.isEmpty()) {
                                            Text(t, maxLines = 1, fontWeight = FontWeight.Medium)
                                        } else {
                                            DbIcon(ic, Modifier.alpha(if (sel == i) 1f else 0.6f), size = 30.dp)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (equalTabs) {
                        TabRow(
                            selectedTabIndex = sel,
                            containerColor = Color.Transparent,
                            contentColor = cs.onSurface,
                            indicator = { positions -> PagerTabIndicator(pagerState, positions, cs.primary) },
                        ) {
                            tabs.forEachIndexed { i, t ->
                                Tab(selected = sel == i, onClick = { select(i) }, text = { Text(t, maxLines = 1) })
                            }
                        }
                    } else {
                        ScrollableTabRow(
                            selectedTabIndex = sel,
                            edgePadding = 0.dp,
                            containerColor = Color.Transparent,
                            contentColor = cs.onSurface,
                            indicator = { positions -> PagerTabIndicator(pagerState, positions, cs.primary) },
                        ) {
                            tabs.forEachIndexed { i, t ->
                                Tab(selected = sel == i, onClick = { select(i) }, text = { Text(t, maxLines = 1) })
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (tabs.size > 1) {
                // La página vecina se prepara de antemano (beyondViewportPageCount = 1): al deslizar ya está lista
                // y no se congela un instante. El asentado al soltar es más rápido y sin rebote.
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    verticalAlignment = Alignment.Top,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 900f),
                    ),
                ) { page -> content(page) }
            } else {
                content(tab)
            }
        }
    }
    }
}

/** Full-width image looked up by drawable name (maps). */
@Composable
fun DbImage(name: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val id = remember(name) { drawableId(ctx, name) }
    if (id != 0) Image(painterResource(id), null, modifier, contentScale = ContentScale.Fit)
}

/** "Crafting" section: materials grouped by recipe type. */
fun LazyListScope.craftingItems(comps: List<Comp>, onItem: (Long) -> Unit) {
    if (comps.isEmpty()) return
    item { Header(tr("Elaboración", "Crafting")) }
    comps.groupBy { c -> c.type }.forEach { (type, list) ->
        item { Group(type) }
        items(list) { c ->
            ListRow(
                c.item.name,
                subtitle = if (c.key) tr("Clave", "Key") else null,
                onClick = { onItem(c.item.id) },
                leading = { ItemIcon(c.item, 36.dp) },
                trailing = { Text("x${c.qty}") },
            )
        }
    }
}

class TabDef(val label: String, val content: @Composable () -> Unit)

/** Detail page whose tabs are only the ones that have data. */
@Composable
fun TabbedPage(title: String, onBack: () -> Unit, defs: List<TabDef>, actions: @Composable () -> Unit = {}) {
    Page(title, false, onBack, defs.map { d -> d.label }, actions = actions) { tab ->
        if (defs.isEmpty()) Loading() else defs[tab.coerceIn(0, defs.lastIndex)].content()
    }
}
