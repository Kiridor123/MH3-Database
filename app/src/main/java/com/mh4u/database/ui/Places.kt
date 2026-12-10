package com.mh4u.database.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import com.mh4u.database.data.DecoRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.plain

// ---------- Ubicaciones ----------
@Composable
fun LocationListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    Page(tr("Ubicaciones", "Locations"), true, onMenu) {
        val list = rememberCached("Places1", Unit) { Repo2.locations() }
        if (list == null) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { l -> l.id }) { l ->
                    ListRow(l.name, onClick = { onOpen(l.id) }, leading = { DbIcon(l.map + "_mini", size = 56.dp) })
                }
            }
        }
    }
}

@Composable
fun LocationDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit, onMonster: (Long) -> Unit) {
    val loc = rememberCached("Places2", id) { Repo2.location(id) }
    val av = rememberCached("Places3", id) { Repo2.locationAvail(id) }
    val defs = if (loc == null || av == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Mapa", "Map")) {
            ZoomableMap(loc.map)
        })
        if (av[0]) add(TabDef(tr("Monstruos", "Monsters")) { LocationMonsters(id, onMonster) })
        if (av[1]) add(TabDef(tr("Rango bajo", "Low rank")) { LocationGathering(id, "LR", onItem) })
        if (av[2]) add(TabDef(tr("Rango alto", "High rank")) { LocationGathering(id, "HR", onItem) })
        if (av[3]) add(TabDef(tr("Caza libre", "Free hunt")) { LocationGathering(id, "FREE", onItem) })
    }
    TabbedPage(loc?.name ?: "", onBack, defs)
}

@Composable
private fun LocationMonsters(id: Long, onMonster: (Long) -> Unit) {
    val rows = rememberCached("Places4", id) { Repo2.locationMonsters(id) }
    if (rows == null) {
        Loading()
        return
    }
    if (rows.isEmpty()) {
        Empty()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { m ->
            ListRow(
                m.mon.name,
                onClick = { onMonster(m.mon.id) },
                leading = { DbIcon(m.mon.icon, size = 48.dp) },
                trailing = { Text("${m.start} ▸ ${m.move.replace("/", ", ")} ▸ ${m.rest}", style = MaterialTheme.typography.bodySmall) },
            )
        }
    }
}

@Composable
private fun LocationGathering(id: Long, rank: String, onItem: (Long) -> Unit) {
    val rows = rememberCached("Places5", id to rank) { Repo2.locationGathering(id, rank) }
    if (rows == null) {
        Loading()
        return
    }
    if (rows.isEmpty()) {
        Empty()
        return
    }
    val groups = remember(rows) {
        rows.groupBy { g ->
            g.area + " " + g.site + (if (g.fixed) tr(" [Fijo]", " [Fixed]") else "") + (if (g.rare) tr(" [Raro]", " [Rare]") else "")
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (title, list) ->
            item { Group(title) }
            items(list) { g ->
                ListRow(
                    g.ref.name,
                    onClick = { onItem(g.ref.id) },
                    leading = { ItemIcon(g.ref, 36.dp) },
                    trailing = { Text("x${g.qty}   ${g.pct}%", style = MaterialTheme.typography.bodyMedium) },
                )
            }
        }
    }
}

// ---------- Combinaciones ----------
@Composable
fun CombiningScreen(onMenu: () -> Unit, onItem: (Long) -> Unit) {
    Page(tr("Combinaciones", "Combining"), true, onMenu) {
        val list = rememberCached("Places6", Unit) { Repo2.allCombos() }
        if (list == null) {
            Loading()
        } else {
            var q by rememberSaveable { mutableStateOf("") }
            // Texto sin acentos de cada combinación, calculado una sola vez.
            val index = remember(list) { list.map { c -> plain(c.result.name + " " + c.a.name + " " + c.b.name) } }
            val shown = remember(list, index, q) {
                val t = plain(q.trim())
                if (t.isEmpty()) list else list.filterIndexed { i, _ -> index[i].contains(t) }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        placeholder = { Text(tr("Filtrar…", "Filter…")) },
                        singleLine = true,
                    )
                }
                // Clave estable: (resultado, ingrediente A, ingrediente B) es único en la base (168 de 168 combinaciones).
                items(shown, key = { c -> "${c.result.id}-${c.a.id}-${c.b.id}" }, contentType = { 0 }) { c -> ComboRow(c, onItem) }
            }
        }
    }
}

// ---------- Adorno (decorations) ----------
@Composable
fun DecorationListScreen(onMenu: () -> Unit, onItem: (Long) -> Unit) {
    Page(tr("Adorno", "Decorations"), true, onMenu) {
        val data = rememberCached("Places7", Unit) {
            val decos = Repo2.decorations()
            val lines = Repo.itemSkills(decos.map { d -> d.ref.id }).mapValues { e -> skillsLine(e.value) }
            decos to lines
        }
        if (data == null) {
            Loading()
        } else {
            var q by rememberSaveable { mutableStateOf("") }
            // Texto sin acentos de cada joya, calculado una sola vez (igual que en Combinaciones).
            val index = remember(data) { data.first.map { d -> plain(d.ref.name) } }
            val decos = remember(data, index, q) {
                val t = plain(q.trim())
                if (t.isEmpty()) data.first else data.first.filterIndexed { i, _ -> index[i].contains(t) }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        placeholder = { Text(tr("Filtrar…", "Filter…")) },
                        singleLine = true,
                    )
                }
                items(decos, key = { d -> d.ref.id }, contentType = { 0 }) { d ->
                    DecorationCard(d, data.second[d.ref.id], onItem)
                }
            }
        }
    }
}

/** Tarjeta compacta de una joya: icono, nombre, habilidades y ranuras que ocupa. */
@Composable
private fun DecorationCard(d: DecoRow, skills: String?, onItem: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)
            .clickable { onItem(d.ref.id) }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBox(40.dp) { ItemIcon(d.ref, 30.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(d.ref.name, style = MaterialTheme.typography.bodyLarge)
            if (!skills.isNullOrBlank()) {
                Text(skills, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("●".repeat(d.slots), color = cs.primary)
    }
}

/** Map image with pinch-to-zoom (1x to 5x) and drag; at 1x it simply fills the width. */
@Composable
private fun ZoomableMap(name: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                // Solo captura el gesto con dos dedos (zoom) o con el mapa ya ampliado (arrastrar).
                // A 1x un dedo NO se consume, así el HorizontalPager de las pestañas puede deslizar.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multi = event.changes.count { it.pressed } >= 2
                        if (multi || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val s = (scale * zoom).coerceIn(1f, 5f)
                            val maxX = box.width * (s - 1f) / 2f
                            val maxY = box.height * (s - 1f) / 2f
                            scale = s
                            offset = Offset(
                                (offset.x + pan.x).coerceIn(-maxX, maxX),
                                (offset.y + pan.y).coerceIn(-maxY, maxY),
                            )
                            event.changes.forEach { c -> if (c.positionChanged()) c.consume() }
                        }
                    } while (event.changes.any { c -> c.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        DbImage(
            name,
            Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
        )
    }
}
