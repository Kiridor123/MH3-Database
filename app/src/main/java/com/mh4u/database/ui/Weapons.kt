package com.mh4u.database.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mh4u.database.data.Db
import com.mh4u.database.data.Ref
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.Weapon
import com.mh4u.database.data.WeaponListEntry
import com.mh4u.database.data.WeaponBundle
import java.util.concurrent.ConcurrentHashMap

/** English type (as stored in the MH3 database), Spanish name, icon. */
internal val wTypes = listOf(
    Triple("Great Sword", "Gran Espada", "icon_great_sword"),
    Triple("Long Sword", "Espada Larga", "icon_long_sword"),
    Triple("Sword and Shield", "Espada y Escudo", "icon_sword_and_shield"),
    Triple("Hammer", "Martillo", "icon_hammer"),
    Triple("Lance", "Lanza", "icon_lance"),
    Triple("Switch Axe", "Hacha Espada", "icon_switch_axe"),
    Triple("Bowgun Frame", "Ballesta: Cuerpo", "icon_light_bowgun"),
    Triple("Bowgun Barrel", "Ballesta: Cañón", "icon_heavy_bowgun"),
    Triple("Bowgun Stock", "Ballesta: Culata", "icon_light_bowgun"),
)

private fun typeName(type: String) = wTypes.firstOrNull { t -> t.first == type }?.let { t -> tr(t.second, t.first) } ?: type

private val sharpColors = listOf(
    0xFFFF0000, 0xFFFF9800, 0xFFFFEB00, 0xFF00E000, 0xFF1E88E5, 0xFFFFFFFF, 0xFF9C27B0,
).map { Color(it) }

/** Escala exacta de filo en MH3 (máximo 450 unidades con Artesano / Filo +1). */
private const val SHARP_SCALE = 450f

private val sharpCache = ConcurrentHashMap<String, List<IntArray>>()

/** "11.16.3.0.0.0.0 11.16.9.2.0.0.0" -> dos barras (base y con Maestría). Se interpreta una sola vez por texto. */
private fun parseSharp(s: String): List<IntArray> = sharpCache.getOrPut(s) {
    s.trim().split(" ").filter { g -> g.isNotEmpty() }.take(2)
        .map { g -> g.split(".").map { v -> v.toIntOrNull() ?: 0 }.toIntArray() }
}

/** Fracciones (0..1) de cada color del filo, ya calculadas: dibujar solo suma rectángulos. */
private val sharpFracCache = ConcurrentHashMap<String, Array<FloatArray>>()

private fun sharpFractions(s: String): Array<FloatArray> = sharpFracCache.getOrPut(s) {
    parseSharp(s).map { g -> FloatArray(g.size) { i -> g[i] / SHARP_SCALE } }.toTypedArray()
}

private fun DrawScope.drawSharp(groups: Array<FloatArray>) {
    drawRect(Color.Black)
    val pad = 2.dp.toPx()
    val gap = 2.dp.toPx()
    val n = groups.size.coerceAtLeast(1)
    val barH = (size.height - pad * 2 - gap * (n - 1)) / n
    val full = size.width - pad * 2
    for (gi in groups.indices) {
        val g = groups[gi]
        var x = pad
        val y = pad + gi * (barH + gap)
        for (i in g.indices) {
            val fr = g[i]
            if (fr > 0f) {
                val w = (full * fr).coerceAtMost(full - (x - pad))
                if (w > 0f) drawRect(sharpColors[i.coerceAtMost(sharpColors.lastIndex)], Offset(x, y), Size(w, barH))
                x += w
            }
        }
    }
}

/** Las dos barras de filo sobre fondo negro, dibujadas en UN solo elemento (Canvas). */
@Composable
private fun SharpBars(groups: Array<FloatArray>, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawSharp(groups) }
}

@Composable
fun SharpStack(sharp: String, modifier: Modifier = Modifier) {
    if (sharp.isBlank()) return
    val groups = remember(sharp) { sharpFractions(sharp) }
    SharpBars(groups, modifier)
}

// ---------- Elementos ----------
private fun elemName(e: String) = when (e) {
    "Fire" -> tr("Fuego", "Fire")
    "Water" -> tr("Agua", "Water")
    "Thunder" -> tr("Rayo", "Thunder")
    "Ice" -> tr("Hielo", "Ice")
    "Dragon" -> tr("Dragón", "Dragon")
    "Poison" -> tr("Veneno", "Poison")
    "Paralysis" -> tr("Parálisis", "Paralysis")
    "Sleep" -> tr("Sueño", "Sleep")
    "Blastblight" -> tr("Explosión", "Blast")
    else -> e
}

private fun hasValue(s: String) = s.isNotBlank() && s != "0"

private fun elementText(w: Weapon): String {
    val parts = ArrayList<String>()
    if (w.element.isNotBlank()) parts.add("${elemName(w.element)} ${w.elemAtk}")
    if (w.element2.isNotBlank()) parts.add("${elemName(w.element2)} ${w.elem2Atk}")
    if (w.awaken.isNotBlank()) parts.add("(${elemName(w.awaken)} ${w.awakenAtk})")
    return parts.joinToString("  ")
}

private fun rarityColor(r: Int): Color = Pal.rare.getOrNull(r - 1) ?: Color.Gray

// ---------- Fila de arma (lista del tipo y pestaña Familia) ----------

/** Un elemento o estado del arma: su icono y el valor ("(valor)" si solo se activa con Despertar). */
class EChip(val icon: String, val value: String, val awaken: Boolean)

/**
 * Todo lo que necesita pintar una fila, calculado UNA vez fuera del hilo principal (al cargar la lista).
 * Cada fila solo dibuja: icono del arma, ataque, iconos de elemento, filo (Canvas), afinidad y ranuras.
 */
class WRow(
    val id: Long,
    val stripe: Color,
    val indent: Dp,
    val title: String,
    val craft: Boolean,
    val icon: String,
    val iconTint: Color?,
    val attack: String,
    val chips: List<EChip>,
    val def: String,
    val aff: String,
    val slots: String,
    val sharp: Array<FloatArray>?,
    /** Raw puro (ataque ÷ multiplicador de clase), ya como texto. Vacío si el tipo no tiene multiplicador. */
    val raw: String,
)

/** Nombre del recurso del elemento o estado (element_* y status_* ya existen en la app). */
private fun elemIcon(e: String): String = when (e) {
    "Fire" -> "element_fire"
    "Water" -> "element_water"
    "Thunder" -> "element_thunder"
    "Ice" -> "element_ice"
    "Dragon" -> "element_dragon"
    "Poison" -> "status_poison"
    "Paralysis" -> "status_paralysis"
    "Sleep" -> "status_sleep"
    "Blastblight" -> "status_blastblight"
    else -> ""
}

private fun buildRow(
    ref: Ref, wtype: String, parent: Long, slots: Int, affinity: String, sharp: String, attack: Int,
    element: String, elemAtk: String, element2: String, elem2Atk: String,
    awaken: String, awakenAtk: String, defense: String, craft: Boolean, indentDp: Int,
): WRow {
    val chips = ArrayList<EChip>(3)
    if (element.isNotBlank()) chips.add(EChip(elemIcon(element), elemAtk, false))
    if (element2.isNotBlank()) chips.add(EChip(elemIcon(element2), elem2Atk, false))
    if (awaken.isNotBlank()) chips.add(EChip(elemIcon(awaken), awakenAtk, true))
    return WRow(
        id = ref.id,
        stripe = rarityColor(ref.rarity),
        indent = indentDp.dp,
        title = ref.name + (if (parent <= 0L) "★" else ""),
        craft = craft,
        icon = ref.icon,
        iconTint = tintFor(ref.icon, ref.color, ref.rarity),
        attack = attack.toString(),
        chips = chips,
        def = if (hasValue(defense)) defense else "",
        aff = (if (affinity.isBlank()) "0" else affinity) + "%",
        slots = slotsText(slots),
        sharp = if (sharp.isBlank()) null else sharpFractions(sharp),
        raw = RawCalc.pure(wtype, attack)?.let { r -> "Raw $r" }.orEmpty(),
    )
}

/** Fila a partir del modelo completo (pestaña Familia). */
private fun buildRow(w: Weapon, indentDp: Int): WRow = buildRow(
    w.ref, w.wtype, w.parent, w.slots, w.affinity, w.sharp, w.attack,
    w.element, w.elemAtk, w.element2, w.elem2Atk, w.awaken, w.awakenAtk, w.defense, w.craft, indentDp,
)

/** Fila a partir de la entrada reducida de la lista del árbol: mismos valores que con [Weapon]. */
private fun buildRow(e: WeaponListEntry, wtype: String): WRow = buildRow(
    e.ref, wtype, e.parent, e.slots, e.affinity, e.sharp, e.attack,
    e.element, e.elemAtk, e.element2, e.elem2Atk, e.awaken, e.awakenAtk, e.defense, e.craft,
    e.depth.coerceIn(0, 12) * 10,
)

/** Martillito de herrero (arma que se puede fabricar directamente). Un solo Canvas, sin imagen. */
@Composable
private fun CraftHammer(size: Dp = 15.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        rotate(45f, Offset(w / 2f, h / 2f)) {
            drawRect(Color(0xFFB07A3C), Offset(w * 0.44f, h * 0.30f), Size(w * 0.12f, h * 0.68f))
            drawRoundRect(Color(0xFF9FB6C9), Offset(w * 0.12f, h * 0.04f), Size(w * 0.76f, h * 0.30f), CornerRadius(w * 0.08f, w * 0.08f))
        }
    }
}

/**
 * Fila ligera: sin IntrinsicSize, la franja de rareza, el fondo y la línea se dibujan en la propia fila,
 * el filo es un Canvas y los iconos salen de IconCache (una sola decodificación por drawable).
 */
@Composable
private fun WeaponRow(r: WRow, level: String?, highlight: Boolean, onClick: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val line = cs.outlineVariant
    val hl = if (highlight) cs.surfaceContainerHigh else Color.Transparent
    val levelBg = cs.surfaceContainerHighest
    val levelW = if (level != null) 52.dp else 0.dp
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick(r.id) }
            .drawBehind {
                if (hl != Color.Transparent) drawRect(hl)
                val lw = levelW.toPx()
                if (lw > 0f) drawRect(levelBg, Offset.Zero, Size(lw, size.height))
                val x = lw + r.indent.toPx()
                drawRect(r.stripe, Offset(x, 0f), Size(5.dp.toPx(), size.height))
                drawLine(line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (level != null) {
            Text(level, Modifier.width(levelW), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(r.indent + 5.dp))
        Box(Modifier.padding(start = 8.dp).size(42.dp), contentAlignment = Alignment.Center) {
            DbIcon(r.icon, size = 36.dp, tint = r.iconTint)
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.craft) {
                    Spacer(Modifier.width(6.dp))
                    CraftHammer()
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.attack, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                r.chips.forEach { c ->
                    Spacer(Modifier.width(10.dp))
                    DbIcon(c.icon, size = 16.dp)
                    Spacer(Modifier.width(2.dp))
                    Text(if (c.awaken) "(${c.value})" else c.value, style = MaterialTheme.typography.bodyMedium)
                }
                if (r.def.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Text("DEF ${r.def}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            // Raw puro en texto pequeño bajo el ataque.
            if (r.raw.isNotEmpty()) {
                Text(r.raw, fontSize = 11.sp, lineHeight = 13.sp, color = cs.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.End) {
            if (r.sharp != null) SharpBars(r.sharp, Modifier.width(100.dp).height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.aff, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(r.slots, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ---------- Armas: weapon types ----------
@Composable
fun WeaponTypesScreen(onMenu: () -> Unit, onOpen: (Int) -> Unit) {
    Page(tr("Armas", "Weapons"), true, onMenu) {
        LazyColumn(Modifier.fillMaxSize()) {
            items(wTypes.indices.toList()) { i ->
                val t = wTypes[i]
                ListRow(
                    tr(t.second, t.first),
                    onClick = { onOpen(i) },
                    leading = { DbIcon(t.third, size = 56.dp, tint = MaterialTheme.colorScheme.onSurface) },
                )
            }
        }
    }
}

// ---------- Weapon tree of one type ----------
@Composable
fun WeaponTreeScreen(typeIndex: Int, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val t = wTypes[typeIndex.coerceIn(0, wTypes.lastIndex)]
    Page(tr(t.second, t.first), false, onBack) {
        // Las filas se arman en el hilo de la consulta (no en el de dibujo) y se guardan en caché.
        val list = rememberCached("Weapons2", t.first) {
            Repo2.weaponListOfType(t.first).map { e -> buildRow(e, t.first) }
        }
        if (list == null) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { r -> r.id }, contentType = { 0 }) { r ->
                    WeaponRow(r, null, false, onOpen)
                }
            }
        }
    }
}

// ---------- Detail ----------
@Composable
fun WeaponDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit, onWeapon: (Long) -> Unit) {
    // Una sola carga trae el arma, su familia, los materiales y la descripción: las dos pestañas salen ya listas.
    val b = rememberCached("WeaponBundle", id) { Repo2.weaponBundle(id) }
    val defs = if (b == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Detalle", "Detail")) { WeaponInfo(b, onItem) })
        if (b.family.size > 1) add(TabDef(tr("Familia", "Family")) { WeaponFamilyTab(b, onWeapon) })
    }
    TabbedPage(b?.let { typeName(it.w.wtype) } ?: "", onBack, defs, actions = { AddToWishlistButton(id) })
}

private fun Weapon.ex(key: String): String = extra.firstOrNull { p -> p.first == key }?.second.orEmpty()

private fun recipeName(t: String) = when (t) {
    "Create" -> tr("Crear", "Create")
    "Improve" -> tr("Mejorar", "Upgrade")
    else -> t
}

private fun costOf(w: Weapon, type: String): String? {
    val c = when (type) {
        "Create" -> w.creation
        "Improve" -> w.upgrade
        else -> ""
    }
    return if (hasValue(c)) c + "z" else null
}

@Composable
private fun StatCell(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = valueColor)
    }
}

@Composable
private fun StatsRow(left: Pair<String, String>?, right: Pair<String, String>?, w: Weapon) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (left != null) StatCell(left.first, left.second)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (right != null) {
                when (right.first) {
                    "#slots" -> Text(slotsText(w.slots), fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                    "#sharp" -> SharpStack(w.sharp, Modifier.fillMaxWidth().height(22.dp))
                    else -> StatCell(right.first, right.second)
                }
            }
        }
    }
}

// ---------- Traducciones de datos propios de cada tipo ----------
private fun reloadName(v: String) = when (v) {
    "Slowest" -> tr("Muy lenta", "Slowest")
    "Slower" -> tr("Lenta", "Slower")
    "Average" -> tr("Normal", "Average")
    "Faster" -> tr("Rápida", "Faster")
    "Fastest" -> tr("Muy rápida", "Fastest")
    else -> v
}

private fun recoilName(v: String) = when {
    v.startsWith("High") -> tr("Alto", "High") + v.removePrefix("High")
    v.startsWith("Average") -> tr("Medio", "Average") + v.removePrefix("Average")
    v.startsWith("Some") -> tr("Moderado", "Some") + v.removePrefix("Some")
    v.startsWith("Low") -> tr("Bajo", "Low") + v.removePrefix("Low")
    else -> v
}

private fun deviationName(v: String) = when (v) {
    "None" -> tr("Ninguna", "None")
    "Left: High" -> tr("Izq: Alta", "Left: High")
    "Right: High" -> tr("Der: Alta", "Right: High")
    "Left/Right: High" -> tr("Izq/Der: Alta", "Left/Right: High")
    else -> v
}

private fun arcName(v: String) = when (v) {
    "Wide" -> tr("Amplio", "Wide")
    "Focus" -> tr("Concentrado", "Focus")
    "Blast" -> tr("Explosivo", "Blast")
    "Power" -> tr("Potente", "Power")
    else -> v
}

private fun shellingName(v: String): String {
    val p = v.split(" ")
    val kind = when (p[0]) {
        "Normal" -> tr("Normal", "Normal")
        "Wide" -> tr("Amplio", "Wide")
        "Long" -> tr("Largo", "Long")
        else -> p[0]
    }
    return (listOf(kind) + p.drop(1)).joinToString(" ")
}

private fun phialName(v: String) = when (v) {
    "Power" -> tr("Potencia", "Power")
    "Element" -> tr("Elemento", "Element")
    "Poison" -> tr("Veneno", "Poison")
    "Exhaust" -> tr("Fatiga", "Exhaust")
    "Paralysis" -> tr("Parálisis", "Paralysis")
    "Dragon" -> tr("Dragón", "Dragon")
    "Impact" -> tr("Impacto", "Impact")
    else -> v
}

/** Datos propios de cada tipo de arma que se muestran a la derecha de las estadísticas. */
private fun specialStats(w: Weapon): List<Pair<String, String>> = buildList<Pair<String, String>> {
    when (w.wtype) {
        "Light Bowgun", "Heavy Bowgun" -> {
            add(tr("Recarga", "Reload") to reloadName(w.ex("reload_speed")))
            add(tr("Cadencia", "Recoil") to recoilName(w.ex("recoil")))
            add(tr("Desviación", "Deviation") to deviationName(w.ex("deviation")))
        }
        "Bow" -> add(tr("Arco", "Arc") to arcName(w.ex("recoil")))
        "Gunlance" -> if (w.ex("shelling_type").isNotBlank()) add(tr("Disparo", "Shelling") to shellingName(w.ex("shelling_type")))
        "Switch Axe", "Charge Blade" -> if (w.ex("phial").isNotBlank()) add(tr("Vial", "Phial") to phialName(w.ex("phial")))
        else -> Unit
    }
}.filter { p -> p.second.isNotBlank() }

@Composable
private fun WeaponInfo(b: WeaponBundle, onItem: (Long) -> Unit) {
    val w = b.w
    val groups = remember(b) { b.comps.groupBy { c -> c.type } }
    val recipes = remember(b) {
        (listOf("Create", "Improve") + groups.keys).distinct().filter { t -> groups.containsKey(t) || costOf(w, t) != null }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "head") {
            Column {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(w.ref, 64.dp)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(w.ref.name, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            tr("Rareza ", "Rarity ") + w.ref.rarity,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (b.desc.isNotBlank()) {
            item(key = "desc") {
                Column {
                    Text(b.desc, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        item(key = "stats") { WeaponStats(w) }
        if (RawCalc.modifier(w.wtype) != null) {
            item(key = "rawnote") {
                val mod = RawCalc.modifier(w.wtype) ?: 1.0
                Note(
                    tr(
                        "Raw = ataque ÷ $mod (multiplicador de clase). Raw efect. = con la afinidad y el filo base de esta arma, sin habilidades.",
                        "Raw = attack ÷ $mod (weapon class multiplier). Eff. raw = with this weapon's affinity and base sharpness, no skills.",
                    ),
                )
            }
        }
        item(key = "extras") { WeaponExtras(w) }
        recipes.forEach { type ->
            item(key = "band$type") { CostBand(recipeName(type), costOf(w, type)) }
            items(groups[type].orEmpty()) { c ->
                ListRow(
                    c.item.name,
                    subtitle = if (c.key) tr("Clave", "Key") else null,
                    onClick = { onItem(c.item.id) },
                    leading = { ItemIcon(c.item, 40.dp) },
                    trailing = { Text(c.qty.toString(), style = MaterialTheme.typography.bodyLarge) },
                )
            }
        }
    }
}

@Composable
private fun WeaponStats(w: Weapon) {
    val lefts = buildList<Pair<String, String>> {
        add(tr("Ataque", "Attack") to w.attack.toString())
        RawCalc.pure(w.wtype, w.attack)?.let { r -> add("Raw" to r.toString()) }
        RawCalc.effective(w.wtype, w.attack, w.affinity, w.sharp)?.let { r -> add(tr("Raw efect.", "Eff. raw") to r.toString()) }
        add(tr("Afinidad", "Affinity") to ((if (w.affinity.isBlank()) "0" else w.affinity) + "%"))
        add(tr("Defensa", "Defense") to (if (w.defense.isBlank()) "0" else w.defense))
        val e = elementText(w)
        if (e.isNotBlank()) add(tr("Elemento", "Element") to e)
    }
    val rights = buildList<Pair<String, String>> {
        add("#slots" to "")
        if (w.sharp.isNotBlank()) add("#sharp" to "")
        addAll(specialStats(w))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        for (i in 0 until maxOf(lefts.size, rights.size)) {
            StatsRow(lefts.getOrNull(i), rights.getOrNull(i), w)
        }
    }
}

/** Banda de sección con el precio a la derecha ("Crear   850z"). */
@Composable
private fun CostBand(label: String, cost: String?) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (cost != null) Text(cost, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- Familia ----------
@Composable
private fun WeaponFamilyTab(b: WeaponBundle, onWeapon: (Long) -> Unit) {
    val f = b.family
    val cur = b.w.ref.id
    val trunk = remember(f) { f.trunk.map { w -> buildRow(w, 0) } }
    val branches = remember(f) { f.branches.map { p -> p.first to buildRow(p.second, 0) } }
    val finals = remember(f) { f.finals.map { w -> buildRow(w, 0) } }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "hf") { Header(tr("Familia", "Family")) }
        items(trunk, key = { r -> "f${r.id}" }, contentType = { 0 }) { r ->
            WeaponRow(r, null, r.id == cur, onWeapon)
        }
        if (branches.isNotEmpty()) {
            item(key = "hb") { Header(tr("Mejoras", "Upgrades")) }
            items(branches, key = { p -> "b${p.second.id}" }, contentType = { 1 }) { p ->
                WeaponRow(p.second, "Lv${p.first}", p.second.id == cur, onWeapon)
            }
        }
        if (finals.isNotEmpty()) {
            item(key = "he") { Header(tr("Final (Todas las Mejoras)", "Final (All upgrades)")) }
            items(finals, key = { r -> "e${r.id}" }, contentType = { 0 }) { r ->
                WeaponRow(r, null, r.id == cur, onWeapon)
            }
        }
    }
}

// ---------- Munición, cargas, revestimientos, notas ----------
private val hornColors = mapOf(
    'W' to Color(0xFFFFFFFF), 'P' to Color(0xFFB65CE0), 'R' to Color(0xFFE53935), 'B' to Color(0xFF1E88E5),
    'Y' to Color(0xFFFFEB3B), 'C' to Color(0xFF26C6DA), 'G' to Color(0xFF43A047), 'O' to Color(0xFFFB8C00),
)

private class Ammo(val count: Int, val star: Boolean)

/** "Normal1 4|Pierce1 2*|Flaming 3" -> { "Normal1": 4, "Pierce1": 2*, "Flaming": 3 } */
private fun parseAmmo(s: String): Map<String, Ammo> {
    val out = HashMap<String, Ammo>()
    for (t in s.split("|")) {
        val p = t.trim().split(" ")
        if (p.size < 2) continue
        out[p[0]] = Ammo(p[1].trimEnd('*').toIntOrNull() ?: 0, p[1].endsWith("*"))
    }
    return out
}

private val ammoNames = mapOf(
    "Normal" to "Normal", "Pierce" to "Perforante", "Pellet" to "Perdigón", "Crag" to "Explosivo", "Clust" to "Grupo",
    "Recov" to "Recuperación", "Poison" to "Veneno", "Para" to "Parálisis", "Sleep" to "Sueño", "Exhaust" to "Fatiga",
    "Flaming" to "Fuego", "Water" to "Agua", "Thunder" to "Rayo", "Freeze" to "Hielo", "Dragon" to "Dragón",
    "Slicing" to "Cortante", "Tranq" to "Tranquilizante", "Paint" to "Pintura", "Demon" to "Demonio",
    "Armor" to "Armadura", "Blast" to "Explosión", "WyvernFire" to "Fuego de wyvern",
)

/** "Crag1" -> "Explosivo Nv1" */
private fun ammoLabel(token: String): String {
    val m = Regex("^([A-Za-z]+)(\\d?)$").matchEntire(token) ?: return token
    val base = m.groupValues[1]
    val lv = m.groupValues[2]
    val name = if (Db.isEs) (ammoNames[base] ?: base) else base
    return if (lv.isEmpty()) name else "$name " + tr("Nv", "Lv") + lv
}

private fun speedName(v: String) = when (v) {
    "Short" -> tr("Corto", "Short")
    "Medium" -> tr("Medio", "Medium")
    "Long" -> tr("Largo", "Long")
    else -> v
}

@Composable
private fun AmmoCell(a: Ammo?, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Text(
        if (a == null) "0" else a.count.toString() + (if (a.star) "*" else ""),
        modifier,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (a != null && a.star) FontWeight.Bold else FontWeight.Normal,
        color = if (a == null || a.count == 0) cs.outline else cs.onSurface,
    )
}

/** Una tabla pequeña: filas = tipos de munición, columnas = niveles. */
@Composable
private fun AmmoBlock(
    modifier: Modifier,
    levels: Int,
    rows: List<Pair<String, String>>,
    ammo: Map<String, Ammo>,
    levelled: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        Row(Modifier.fillMaxWidth().background(cs.surfaceContainerHigh).padding(vertical = 4.dp)) {
            Spacer(Modifier.weight(1.8f))
            if (levelled) {
                for (l in 1..levels) {
                    Text(l.toString(), Modifier.weight(0.6f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            } else {
                Spacer(Modifier.weight(0.6f))
            }
        }
        rows.forEach { (base, label) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1.8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (levelled) {
                    for (l in 1..levels) AmmoCell(ammo[base + l], Modifier.weight(0.6f))
                } else {
                    AmmoCell(ammo[base], Modifier.weight(0.6f))
                }
            }
        }
    }
}

@Composable
private fun WeaponExtras(w: Weapon) {
    when (w.wtype) {
        "Light Bowgun", "Heavy Bowgun" -> BowgunExtras(w)
        "Bow" -> BowExtras(w)
        "Hunting Horn" -> HornExtras(w)
    }
}

@Composable
private fun HornExtras(w: Weapon) {
    val notes = w.ex("horn_notes")
    if (notes.isBlank()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(tr("Notas", "Notes"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            notes.forEach { ch ->
                Box(Modifier.size(22.dp).clip(CircleShape).background(hornColors[ch] ?: Color.Gray))
            }
        }
    }
}

@Composable
private fun BowgunExtras(w: Weapon) {
    val ammo = remember(w) { parseAmmo(w.ex("ammo")) }
    if (ammo.isEmpty()) return
    val physical = remember { listOf("Normal", "Pierce", "Pellet", "Crag", "Clust").map { k -> k to (if (Db.isEs) ammoNames[k].orEmpty() else k) } }
    val status = remember { listOf("Poison", "Para", "Sleep", "Exhaust", "Recov").map { k -> k to (if (Db.isEs) ammoNames[k].orEmpty() else k) } }
    val element = remember { listOf("Flaming", "Water", "Thunder", "Freeze", "Dragon").map { k -> k to (if (Db.isEs) ammoNames[k].orEmpty() else k) } }
    val shown = remember { physical.map { it.first } + status.map { it.first } + element.map { it.first } }
    val others = remember(ammo) {
        ammo.entries.filter { e -> shown.none { s -> e.key == s || e.key == s + "1" || e.key == s + "2" || e.key == s + "3" } }
            .sortedBy { e -> e.key }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(tr("Munición", "Ammo"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AmmoBlock(Modifier.weight(1.25f), 3, physical, ammo, true)
            AmmoBlock(Modifier.weight(1f), 2, status, ammo, true)
            AmmoBlock(Modifier.weight(0.8f), 1, element, ammo, false)
        }
        if (others.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                others.joinToString("  ·  ") { e -> ammoLabel(e.key) + " " + e.value.count + (if (e.value.star) "*" else "") },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val special = w.ex("special_ammo")
        if (special.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                if (w.wtype == "Light Bowgun") tr("Disparo rápido", "Rapid fire") else tr("Fuego en cuclillas", "Crouching fire"),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            special.split("|").filter { t -> t.isNotBlank() }.forEach { t ->
                val p = t.trim().split(" ")
                val text = buildList<String> {
                    add(ammoLabel(p[0]))
                    if (p.size > 1) add(p[1])
                    if (p.size > 2) add(speedName(p[2]))
                }.joinToString("  ·  ")
                Text(text, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun chargeLabel(t: String): String {
    val star = t.endsWith("*")
    val p = t.trim().trimEnd('*').split(" ")
    val kind = when (p[0]) {
        "Rapid" -> tr("Salva", "Rapid")
        "Spread" -> tr("Abanico", "Spread")
        "Pierce" -> tr("Perforante", "Pierce")
        else -> p[0]
    }
    val lv = p.getOrNull(1)?.removePrefix("L").orEmpty()
    val text = if (lv.isEmpty()) kind else "$kind $lv"
    return if (star) "($text)" else text
}

private fun coatingLabel(t: String) = when (t) {
    "Power" -> tr("Energía", "Power")
    "Poison" -> tr("Veneno", "Poison")
    "Para" -> tr("Parálisis", "Paralysis")
    "Sleep" -> tr("Sueño", "Sleep")
    "Exhaust" -> tr("Fatiga", "Exhaust")
    "Paint" -> tr("Pintura", "Paint")
    "C. Range" -> tr("Corto alcance", "C. Range")
    "Blast" -> tr("Nitro", "Blast")
    else -> t
}

@Composable
private fun BowExtras(w: Weapon) {
    val charges = remember(w) { w.ex("charges").split("|").filter { t -> t.isNotBlank() && t != "-" } }
    val coatings = remember(w) { w.ex("coatings").split("|").filter { t -> t.isNotBlank() && t != "-" } }
    if (charges.isEmpty() && coatings.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(tr("Cargas", "Charges"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            charges.forEach { t -> Text(chargeLabel(t), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge) }
        }
        Column(Modifier.weight(1f)) {
            Text(tr("Revestimientos", "Coatings"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            coatings.forEach { t -> Text(coatingLabel(t), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold) }
        }
    }
}
