package com.mh4u.database.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mh4u.database.data.Dmg
import com.mh4u.database.data.Mon
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.Tolerance
import com.mh4u.database.data.Weak

@Composable
fun MonsterListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    Page(tr("Monstruos", "Monsters"), true, onMenu, listOf(tr("Grandes", "Large"), tr("Pequeños", "Small")), equalTabs = true) { tab ->
        val all = rememberCached("Monsters1", Unit) { Repo.monsters() }
        if (all == null) {
            Loading()
        } else {
            val list = remember(all, tab) { all.filter { it.small == (tab == 1) } }
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { m ->
                    ListRow(m.name, onClick = { onOpen(m.id) }, leading = { DbIcon(m.icon, size = 48.dp) })
                }
            }
        }
    }
}

@Composable
fun MonsterDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    val mon = rememberCached("Monsters2", id) { Repo.monster(id) }
    val av = rememberCached("Monsters3", id) { Repo2.monsterAvail(id) }
    val defs = if (mon == null || av == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Resumen", "Summary")) { MonsterSummary(mon) })
        if (av[0]) add(TabDef(tr("Daño", "Damage")) { MonsterDamage(mon) })
        if (av[1]) add(TabDef(tr("Rango bajo", "Low rank")) { MonsterDrops(mon, "LR", onItem) })
        if (av[2]) add(TabDef(tr("Rango alto", "High rank")) { MonsterDrops(mon, "HR", onItem) })
        if (av[4]) add(TabDef(tr("Misiones", "Quests")) { MonsterQuests(mon) })
    }
    TabbedPage(mon?.name ?: "", onBack, defs)
}

private fun stateName(s: String) = when (s) {
    "Enraged" -> tr("Enfurecido", "Enraged")
    "Charged" -> tr("Cargado", "Charged")
    else -> tr("Normal", "Normal")
}

/** Traduce los estados que los monstruos pueden infligir; los valores internos siguen en inglés. */
private fun ailmentName(s: String): String = if (!com.mh4u.database.data.Db.isEs) s else when (s) {
    "Blastblight" -> "Plaga nitro"
    "Bleeding" -> "Sangrado"
    "Deadly Poison" -> "Veneno mortal"
    "Defense Down" -> "Defensa reducida"
    "Dragon Wind Pressure" -> "Presión de viento de dragón"
    "Dragonblight" -> "Plaga de draco"
    "Fireblight" -> "Plaga de fuego"
    "Frenzy Virus" -> "Virus de la cólera"
    "Iceblight" -> "Plaga de hielo"
    "Large Roar" -> "Rugido fuerte"
    "Large Wind Pressure" -> "Presión de viento fuerte"
    "Life Drain" -> "Drenaje de vida"
    "Paralysis" -> "Parálisis"
    "Poison" -> "Veneno"
    "Severe Dragonblight" -> "Plaga de draco intensa"
    "Severe Fireblight" -> "Plaga de fuego intensa"
    "Severe Iceblight" -> "Plaga de hielo intensa"
    "Severe Thunderblight" -> "Plaga de rayo intensa"
    "Severe Waterblight" -> "Plaga de agua intensa"
    "Sleep" -> "Sueño"
    "Small Roar" -> "Rugido débil"
    "Small Wind Pressure" -> "Presión de viento débil"
    "Soiled" -> "Suciedad"
    "Special Roar" -> "Rugido especial"
    "Stun" -> "Aturdimiento"
    "Tarred" -> "Alquitranado"
    "Thunderblight" -> "Plaga de rayo"
    "Waterblight" -> "Plaga de agua"
    "Muddy" -> "Barro"
    "Webbed" -> "Enredado en telaraña"
    else -> s
}

/** Traduce las condiciones de obtención sin alterar los textos originales de la base de datos. */
private fun dropConditionName(s: String): String {
    if (!com.mh4u.database.data.Db.isEs) return s
    val exact = mapOf(
        "Body Carve" to "Despiece del cuerpo",
        "Body Carve (Apparent Death)" to "Despiece del cuerpo (muerte aparente)",
        "Body Carve (KO Large Kelbi)" to "Despiece del cuerpo (Kelbi grande aturdido)",
        "Body Carve (KO)" to "Despiece del cuerpo (aturdido)",
        "Broken Crown Carve" to "Despiece de corona rota",
        "Broken Horn Carve" to "Despiece de cuerno roto",
        "Capture" to "Captura",
        "Head Carve" to "Despiece de la cabeza",
        "Lower Body Carve" to "Despiece de la parte inferior del cuerpo",
        "Upper Body Carve" to "Despiece de la parte superior del cuerpo",
        "Mouth Carve" to "Despiece de la boca",
        "Tail Carve" to "Despiece de la cola",
        "Shiny Drop" to "Objeto brillante",
        "Moga Woods" to "Bosque de Moga (Caza Libre)",
        "Virus Reward" to "Recompensa de cólera",
        "Bug-Catching Back" to "Captura de insectos (espalda)",
        "Mining Back" to "Minería en espalda",
        "Mining Ore" to "Mineral extraído",
        "Mining Scale" to "Escama extraída",
    )
    exact[s]?.let { return it }
    if (s.startsWith("Break ")) {
        val part = s.removePrefix("Break ")
        val parts = mapOf(
            "Antenna" to "antena", "Arms (Braces)" to "brazos", "Back" to "espalda",
            "Back (Shellshocker)" to "espalda (electrocristales)", "Back / Spine Cracks" to "espalda / grietas",
            "Back Fin" to "aleta dorsal", "Back Leg" to "pata trasera", "Beak" to "pico", "Beard" to "barba",
            "Belly" to "vientre", "Blowhole" to "espiráculo", "Body" to "cuerpo", "Chest" to "pecho",
            "Claw" to "garra", "Claws" to "garras", "Claws (Forelegs)" to "garras (patas del.)",
            "Claws (Legs)" to "garras (patas)", "Cover Skin" to "piel protectora",
            "Crest (Head)" to "cresta (cabeza)", "Ear" to "oreja", "Eye" to "ojo", "Fin" to "aleta",
            "Flintstones (Wings)" to "piedras pedernal (alas)", "Forelegs / Claws" to "brazos / garras",
            "Frill (Head)" to "gorguera (cabeza)", "Front Leg" to "pata delantera", "Head" to "cabeza",
            "Head / Jaw" to "cabeza / mandíbula", "Head / Tail" to "cabeza / cola",
            "Horn" to "cuerno", "Horns" to "cuernos", "Horns (Head)" to "cuernos (cabeza)",
            "Jaw" to "mandíbula", "Lantern (Head)" to "farol (cabeza)", "Leg" to "pata",
            "Poison Stinger" to "aguijón venenoso", "Shell" to "caparazón", "Spongy Mane" to "esponja / melena",
            "Tail" to "cola", "Talon" to "garra", "Tusks" to "colmillos", "Wing" to "ala",
            "Wings" to "alas", "Wing Leg" to "pata del ala", "Wing Spikes" to "alas / púas",
        )
        return "Rotura: " + (parts[part] ?: part)
    }
    if (s.startsWith("Shiny Drop (")) return "Objeto brillante (${s.substringAfter('(').substringBeforeLast(')')})"
    return s
}

private fun hubName(s: String): String = when (s) {
    "Village" -> tr("Aldea Moga", "Moga Village")
    "Loc Lac" -> tr("Ciudad Loc Lac", "Loc Lac City")
    "Arena" -> tr("Arena", "Arena")
    "Guild" -> tr("Gremio", "Guild")
    "Event" -> tr("Evento", "Event")
    else -> s
}

@Composable
private fun MonsterSummary(m: Mon) {
    val weak = rememberCached("Monsters4", m.id) { Repo.weaknesses(m.id) }
    val ail = rememberCached("Monsters5", m.id) { Repo.ailments(m.id) }
    val hab = rememberCached("Monsters6", m.id) { Repo.habitats(m.id) }
    if (weak == null || ail == null || hab == null) {
        Loading()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item { BigHeader(m.name) { DbIcon(m.icon, size = 72.dp) } }
        weak.forEach { w ->
            item { Header(stateName(w.state)) }
            item { WeakGrid(w) }
        }
        item { Header(tr("Estados alterados", "Status ailments")) }
        if (ail.isEmpty()) item { Note(tr("Sin datos", "No data")) } else items(ail) { Note(ailmentName(it)) }
        item { Header(tr("Hábitats", "Habitats")) }
        if (hab.isEmpty()) {
            item { Note(tr("Sin datos", "No data")) }
        } else {
            items(hab) { h ->
                ListRow(
                    h.location,
                    subtitle = "${h.start} ▸ ${h.move.replace("/", ", ")} ▸ ${h.rest}",
                )
            }
        }
    }
}

/**
 * La base de datos solo distingue 4 niveles de debilidad elemental (0 a 3). Se reparten en la escala de 5 estrellas
 * sin inventar datos: 0 -> 0 estrellas, 1 -> 2, 2 -> 3 y 3 -> 5.
 */
private fun elementStars(level: Int): Int = when {
    level <= 0 -> 0
    level == 1 -> 2
    level == 2 -> 3
    else -> 5
}

@Composable
private fun StarCell(icon: String, label: AnnotatedString, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        DbIcon(icon, size = 32.dp)
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Icono de un objeto con su marca: ✓ verde si funciona contra el monstruo, ✗ roja si no (y el icono atenuado). */
@Composable
private fun EffectIcon(icon: String, works: Boolean) {
    Box {
        DbIcon(icon, modifier = Modifier.alpha(if (works) 1f else 0.3f), size = 40.dp)
        Box(
            Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape)
                .background(if (works) Color(0xFF2E9E3E) else Color(0xFFD33A3A)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (works) Icons.Filled.Check else Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
        }
    }
}

@Composable
private fun WeakGrid(w: Weak) {
    val elements = listOf(
        "fire" to "element_fire", "water" to "element_water", "thunder" to "element_thunder",
        "ice" to "element_ice", "dragon" to "element_dragon",
    )
    val status = listOf("poison" to "status_poison", "paralysis" to "status_paralysis", "sleep" to "status_sleep")
    val objects = listOf(
        "pitfall_trap" to "item_trap_pitfall", "shock_trap" to "item_trap_shock", "flash_bomb" to "item_bomb_flash",
        "sonic_bomb" to "item_bomb_sonic", "dung_bomb" to "item_bomb_dung", "meat" to "item_meat",
    )
    val cs = MaterialTheme.colorScheme
    val filled = cs.primary
    val empty = cs.onSurfaceVariant.copy(alpha = 0.45f)
    var help by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            elements.forEach { (key, icon) ->
                val n = elementStars(w.v[key] ?: 0)
                val label = buildAnnotatedString {
                    withStyle(SpanStyle(color = filled)) { append("★".repeat(n)) }
                    withStyle(SpanStyle(color = empty)) { append("☆".repeat(5 - n)) }
                }
                StarCell(icon, label, cs.onSurfaceVariant, Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            status.forEach { (key, icon) ->
                val v = w.v[key] ?: 0
                StarCell(
                    icon, AnnotatedString(if (v > 0) "★".repeat(v) else "–"),
                    if (v > 0) filled else cs.onSurfaceVariant, Modifier.weight(1f),
                )
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainer)) {
            Row(
                Modifier.fillMaxWidth().background(cs.secondaryContainer).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tr("Efectividad de objetos", "Item effectiveness"), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, color = cs.onSecondaryContainer,
                )
                IconButton(onClick = { help = true }) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = cs.onSecondaryContainer)
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                objects.forEach { (key, icon) ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { EffectIcon(icon, (w.v[key] ?: 0) > 0) }
                }
            }
        }
    }
    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            confirmButton = { TextButton(onClick = { help = false }) { Text(tr("Entendido", "Got it")) } },
            title = { Text(tr("Efectividad de objetos", "Item effectiveness")) },
            text = {
                Text(
                    tr(
                        "✓ el objeto funciona contra este monstruo; ✗ no funciona. Cada estado del monstruo (Normal, Enfurecido…) tiene su propia lista.\n\nLa debilidad elemental se muestra de 0 a 5 estrellas.",
                        "✓ the item works on this monster; ✗ it does not. Each monster state (Normal, Enraged…) has its own list.\n\nElemental weakness is shown from 0 to 5 stars.",
                    ),
                )
            },
        )
    }
}

// ---------- Tablas de daño (como la guía de referencia) ----------
private val physIcons = listOf("icon_cutting", "icon_blunt", "icon_heavy_bowgun", "status_ko")
private val elemIcons = listOf("element_fire", "element_water", "element_ice", "element_thunder", "element_dragon")
private val tolIcons = listOf(
    "Poison" to "status_poison", "Sleep" to "status_sleep", "Para" to "status_paralysis", "KO" to "status_ko",
    "Exhaust" to "status_exhaust", "Mount" to "status_mount", "Jump" to "status_jump", "Blast" to "status_blastblight",
)
private val CELL = 52.dp

/** Valores de zona a partir del que se resalta en negrita: físico 45, elemental 25 (zonas débiles). */
private const val WEAK_PHYSICAL = 45
private const val WEAK_ELEMENT = 25

@Composable
private fun BandHeader(label: String, icons: List<String>) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        icons.forEach { ic -> Box(Modifier.width(CELL), contentAlignment = Alignment.Center) { DbIcon(ic, size = 34.dp) } }
    }
}

private fun partLabel(d: Dmg, gray: Color): AnnotatedString = buildAnnotatedString {
    append(d.part)
    if (d.cond.isNotBlank()) {
        withStyle(SpanStyle(fontSize = 13.sp, color = gray)) { append(" (${d.cond})") }
    }
}

@Composable
private fun DamageRow(label: AnnotatedString, values: List<Int>, weakAt: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        values.forEach { v ->
            Text(
                if (v > 0) v.toString() else "-",
                Modifier.width(CELL),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (v >= weakAt) FontWeight.Bold else FontWeight.Normal,
                color = if (v > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TolCell(text: String, weight: Float = 1f, header: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(horizontal = 1.dp),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        fontSize = if (header) 11.sp else 15.sp,
        style = if (header) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge,
        color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun TolHeader() {
    val labels = listOf(tr("Inicial", "Initial"), tr("Incremento", "Increase"), tr("Máximo", "Max"), tr("Duración", "Duration"), tr("Daño", "Damage"))
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TolCell(tr("Estados", "Status"), header = true, modifier = Modifier.weight(0.9f))
        labels.forEach { l -> TolCell(l, header = true, modifier = Modifier.weight(1f)) }
    }
}

@Composable
private fun TolRow(icon: String, t: Tolerance?) {
    fun n(v: Int?) = if (v == null || v <= 0) "-" else v.toString()
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(0.9f), contentAlignment = Alignment.Center) { DbIcon(icon, size = 36.dp) }
        TolCell(n(t?.initial), modifier = Modifier.weight(1f))
        TolCell(n(t?.increase), modifier = Modifier.weight(1f))
        TolCell(n(t?.max), modifier = Modifier.weight(1f))
        TolCell(if (t == null || t.duration <= 0) "-" else "${t.duration}s", modifier = Modifier.weight(1f))
        TolCell(n(t?.damage), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MonsterDamage(m: Mon) {
    val rows = rememberCached("Monsters7", m.id) { Repo.damage(m.id) }
    val tol = rememberCached("Monsters10", m.id) { Repo.tolerances(m.id) }
    if (rows == null || tol == null) {
        Loading()
        return
    }
    if (rows.isEmpty() && tol.isEmpty()) {
        Empty()
        return
    }
    // Las etiquetas se arman una sola vez por monstruo, no en cada recomposición.
    val gray = MaterialTheme.colorScheme.onSurfaceVariant
    val labels = remember(rows, gray) { rows.map { d -> partLabel(d, gray) } }
    val byKey = remember(tol) { tol.associateBy { t -> t.key } }
    val area = tr("Área", "Area")
    LazyColumn(Modifier.fillMaxSize()) {
        item { BigHeader(m.name) { DbIcon(m.icon, size = 56.dp) } }
        if (rows.isNotEmpty()) {
            item { BandHeader(area, physIcons) }
            items(rows.size) { i ->
                val v = rows[i].v
                DamageRow(labels[i], listOf(v[0], v[1], v[2], v[8]), WEAK_PHYSICAL)
            }
            item { BandHeader(area, elemIcons) }
            items(rows.size) { i ->
                val v = rows[i].v
                DamageRow(labels[i], listOf(v[3], v[4], v[5], v[6], v[7]), WEAK_ELEMENT)
            }
        }
        if (tol.isNotEmpty()) {
            item { TolHeader() }
            items(tolIcons) { (key, icon) -> TolRow(icon, byKey[key]) }
        }
    }
}

@Composable
private fun MonsterDrops(m: Mon, rank: String, onItem: (Long) -> Unit) {
    val drops = rememberCached("Monsters8", m.id to rank) { Repo.drops(m.id, rank) }
    if (drops == null) {
        Loading()
        return
    }
    if (drops.isEmpty()) {
        Empty()
        return
    }
    val groups = remember(drops) { drops.groupBy { it.cond } }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (cond, list) ->
            item { Group(dropConditionName(cond)) }
            items(list) { d ->
                ListRow(
                    d.item.name,
                    onClick = { onItem(d.item.id) },
                    leading = { ItemIcon(d.item) },
                    trailing = { Text("x${d.stack}   ${d.pct}%", style = MaterialTheme.typography.bodyMedium) },
                )
            }
        }
    }
}

@Composable
private fun MonsterQuests(m: Mon) {
    val quests = rememberCached("Monsters9", m.id) { Repo.monsterQuests(m.id) }
    if (quests == null) {
        Loading()
        return
    }
    if (quests.isEmpty()) {
        Empty()
        return
    }
    val groups = remember(quests) { quests.groupBy { it.hub } }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (hub, list) ->
            item { Group(hubName(hub)) }
            items(list) { q ->
                ListRow("${q.stars}★ ${q.name}", trailing = { Text(q.rank, style = MaterialTheme.typography.bodyMedium) })
            }
        }
    }
}
