package com.mh4u.database.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mh4u.database.data.Combo
import com.mh4u.database.data.ItemFull
import com.mh4u.database.data.ItemRow
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo2

private val itemCategories = listOf("", "quest")

@Composable
fun ItemListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    val tabs = listOf(tr("Objetos", "Items"), tr("De misión", "Quest"))
    Page(tr("Objetos", "Items"), true, onMenu, tabs, equalTabs = true) { tab ->
        val cat = itemCategories[tab.coerceIn(0, itemCategories.lastIndex)]
        val all = rememberCached("Items1", cat) { Repo.itemRows(cat) }
        if (all == null) Loading() else ItemList(all, cat, onOpen)
    }
}

@Composable
private fun ItemList(all: List<ItemRow>, category: String, onOpen: (Long) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(all, q) { if (q.isBlank()) all else all.filter { it.ref.name.contains(q, ignoreCase = true) || it.alt.contains(q, ignoreCase = true) } }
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
        when (category) {
            "quest" -> item { Note(tr("Objetos de misión: el mapa, los suministros que da la misión y los libros de la lista de monstruos.", "Quest items: the map, the supplies a quest gives you and the monster list books.")) }
            "jp_dlc" -> item { Note(tr("Objetos de los DLC de la versión japonesa. Se muestran con su nombre original en japonés; debajo, el nombre en inglés.", "Items from the Japanese version's DLC, with their original Japanese names; the English name is shown below.")) }
        }
        items(list, key = { it.ref.id }) { r ->
            ListRow(
                r.ref.name,
                subtitle = if (r.alt.isNotBlank() && r.alt != r.ref.name) r.alt else null,
                onClick = { onOpen(r.ref.id) },
                leading = { ItemIcon(r.ref) },
            )
        }
    }
}

/** Tabs: only the ones with data. Uses = combinations and things crafted with it. */
@Composable
fun ItemDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit, onMonster: (Long) -> Unit) {
    val item = rememberCached("Items2", id) { Repo.item(id) }
    val av = rememberCached("Items3", id) { Repo2.itemAvail(id) }
    val defs = if (item == null || av == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Detalle", "Detail")) { ItemInfo(item, onItem) })
        if (av[0]) add(TabDef(tr("Usos", "Uses")) { ItemUses(item, onItem) })
        if (av[1]) add(TabDef(tr("Monstruo", "Monster")) { ItemMonsters(item, onMonster) })
        if (av[2]) add(TabDef(tr("Misión", "Quest")) { ItemQuests(item) })
        if (av[3]) add(TabDef(tr("Ubicación", "Location")) { ItemGathering(item) })
    }
    TabbedPage(item?.ref?.name ?: "", onBack, defs, actions = { AddToWishlistButton(id) })
}

/** Combination card: result (with chance and quantity) on the left, the two ingredients on the right. Each one opens its own item. */
@Composable
fun ComboRow(c: Combo, onItem: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clickable { onItem(c.result.id) }.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBox(52.dp) { ItemIcon(c.result, 40.dp) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(c.result.name, style = MaterialTheme.typography.bodyLarge)
                Text("${c.pct}%  x${c.qty}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(end = 4.dp), horizontalAlignment = Alignment.End) {
            listOf(c.a, c.b).forEach { r ->
                Row(
                    Modifier.clickable { onItem(r.id) }.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(r.name, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    IconBox(32.dp) { ItemIcon(r, 24.dp) }
                }
            }
        }
    }
}

@Composable
private fun InlineStat(label: String, value: String, color: Color = Color.Unspecified) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("$label: ", style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
    }
}

@Composable
private fun ItemInfo(full: ItemFull, onItem: (Long) -> Unit) {
    val id = full.ref.id
    val skills = rememberCached("Items4", id) { Repo.itemSkills(listOf(id))[id].orEmpty() }
    val comps = rememberCached("Items5", id) { Repo.components(id) }
    val combos = rememberCached("Items6", id) { Repo.combosMaking(id) }
    val slots = rememberCached("Items7", id) { Repo.decoSlots(id) }
    if (skills == null || comps == null || combos == null) {
        Loading()
        return
    }
    val stats = ArrayList<Triple<String, String, Color>>()
    if (full.carry > 0) stats.add(Triple(tr("Carga Máxima", "Max carry"), full.carry.toString(), Color.Unspecified))
    if (full.buy.isNotBlank() && full.buy != "0") stats.add(Triple(tr("Precio Compra", "Buy"), full.buy + "z", Color.Unspecified))
    if (full.sell > 0) stats.add(Triple(tr("Precio Venta", "Sell"), full.sell.toString() + "z", Color.Unspecified))
    if (slots != null) stats.add(Triple(tr("Espacios", "Slots"), "●".repeat(slots), MaterialTheme.colorScheme.primary))
    LazyColumn(Modifier.fillMaxSize()) {
        item { BigHeader(full.ref.name, tr("Rareza ", "Rarity ") + full.ref.rarity) { ItemIcon(full.ref, 64.dp) } }
        if (full.desc.isNotBlank()) item { Note(full.desc) }
        items(stats.chunked(2)) { pair ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) { pair.forEach { (l, v, c) -> InlineStat(l, v, c) } }
        }
        if (skills.isNotEmpty()) {
            item { Header(tr("Habilidades", "Skills")) }
            items(skills) { s -> ListRow(s.name, trailing = { Text(s.pts.toString()) }) }
        }
        craftingItems(comps, onItem)
        if (combos.isNotEmpty()) {
            item { Header(tr("Combinaciones", "Combinations")) }
            items(combos) { c -> ComboRow(c, onItem) }
        }
    }
}

private fun typeLabel(t: String) = when (t) {
    "Armor" -> tr("Armaduras", "Armor")
    "Weapon" -> tr("Armas", "Weapons")
    "Decoration" -> tr("Adornos", "Decorations")
    else -> t
}

private fun recipeLabel(t: String) = when (t) {
    "Create" -> tr("Crear", "Create")
    "Create A" -> tr("Crear A", "Create A")
    "Create B" -> tr("Crear B", "Create B")
    "Improve" -> tr("Mejorar", "Improve")
    else -> t
}

@Composable
private fun ItemUses(full: ItemFull, onItem: (Long) -> Unit) {
    val combos = rememberCached("Items8", full.ref.id) { Repo.combosUsing(full.ref.id) }
    val used = rememberCached("Items9", full.ref.id) { Repo2.itemUsedIn(full.ref.id) }
    if (combos == null || used == null) {
        Loading()
        return
    }
    val usedGroups = remember(used) { used.groupBy { u -> u.itemType } }
    LazyColumn(Modifier.fillMaxSize()) {
        if (combos.isNotEmpty()) {
            item { Header(tr("Combinaciones", "Combinations")) }
            items(combos) { c -> ComboRow(c, onItem) }
        }
        usedGroups.forEach { (type, list) ->
            item { Header(typeLabel(type)) }
            items(list) { u ->
                ListRow(
                    u.item.name,
                    subtitle = recipeLabel(u.recipe),
                    onClick = { onItem(u.item.id) },
                    leading = { ItemIcon(u.item, 40.dp) },
                    trailing = { Text("x${u.qty}") },
                )
            }
        }
    }
}

@Composable
private fun ItemMonsters(full: ItemFull, onMonster: (Long) -> Unit) {
    val rows = rememberCached("Items10", full.ref.id) { Repo.itemDrops(full.ref.id) }
    if (rows == null) {
        Loading()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { r ->
            ListRow(
                r.name,
                subtitle = "${r.rank} ${r.cond}",
                onClick = { onMonster(r.monId) },
                leading = { DbIcon(r.icon, size = 64.dp) },
                trailing = {
                    Row {
                        Text("x${r.stack}")
                        Spacer(Modifier.width(20.dp))
                        Text("${r.pct}%")
                    }
                },
            )
        }
    }
}

private fun hubName(h: String) = when (h) {
    "Village" -> tr("Aldea Moga", "Moga Village")
    "Loc Lac" -> tr("Ciudad Loc Lac", "Loc Lac City")
    "Arena" -> tr("Arena", "Arena")
    "Guild" -> tr("Gremio", "Guild")
    "Event" -> tr("Evento", "Event")
    else -> h
}

/** Quests that give this item as a reward: slot, amount and chance. */
@Composable
private fun ItemQuests(full: ItemFull) {
    val rows = rememberCached("Items11", full.ref.id) { Repo.itemQuests(full.ref.id) }
    if (rows == null) {
        Loading()
        return
    }
    val groups = remember(rows) { rows.groupBy { r -> r.hub } }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (hub, list) ->
            item { Group(hubName(hub)) }
            items(list) { q ->
                ListRow("${q.stars}★ ${q.name}", trailing = { Text(q.extra, style = MaterialTheme.typography.bodyMedium) })
            }
        }
    }
}

private fun siteLabel(s: String) = when (s) {
    "Gather" -> tr("Recolección", "Gathering")
    "Mine" -> tr("Extracción", "Mining")
    "Bug" -> tr("Bicho", "Bug")
    "Fish" -> tr("Pesca", "Fishing")
    else -> s
}

private fun areaLabel(a: String) = when {
    a == "Camp" -> tr("Campamento", "Camp")
    a.startsWith("Area ") -> tr("Zona ", "Area ") + a.removePrefix("Area ")
    else -> a
}

@Composable
private fun ItemGathering(full: ItemFull) {
    val rows = rememberCached("Items12", full.ref.id) { Repo.itemGathering(full.ref.id) }
    if (rows == null) {
        Loading()
        return
    }
    val groups = remember(rows) { rows.groupBy { r -> r.rank + " " + r.location } }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (title, list) ->
            item { Group(title) }
            items(list) { g ->
                val tag = if (g.fixed) tr("[Fijo]", "[Fixed]") else if (g.rare) tr("[Raro]", "[Rare]") else tr("[Común]", "[Common]")
                ListRow(
                    areaLabel(g.area),
                    trailing = {
                        Row {
                            Text("x${g.qty}")
                            Spacer(Modifier.width(12.dp))
                            Text("$tag ${siteLabel(g.site)}", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.width(12.dp))
                            Text("${g.pct}%")
                        }
                    },
                )
            }
        }
    }
}
