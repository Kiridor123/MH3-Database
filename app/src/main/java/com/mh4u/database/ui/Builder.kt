package com.mh4u.database.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.AsbRow
import com.mh4u.database.data.ASB_CHARM_SLOT
import com.mh4u.database.data.ASB_WEAPON_SLOT
import com.mh4u.database.data.CharmRow
import com.mh4u.database.data.CustomWeaponRow
import com.mh4u.database.data.DecoRow
import com.mh4u.database.data.Piece
import com.mh4u.database.data.Ref
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.SkillReq
import com.mh4u.database.data.UserDb
import com.mh4u.database.data.Weapon
import com.mh4u.database.data.plain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(tr("Nombre", "Name")) },
            )
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onOk(name.trim()) }) { Text(tr("Crear", "Create")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar", "Cancel")) } },
    )
}

// ---------- Lista de deseos ----------

/** "+" button for the top bar: adds the item to a wishlist chosen in a dialog. */
@Composable
fun AddToWishlistButton(itemId: Long) {
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    IconButton(onClick = { open = true }) {
        Icon(Icons.Filled.Add, contentDescription = tr("Añadir a lista de deseos", "Add to wishlist"))
    }
    if (open) {
        val lists = rememberQuery(Unit) { UserDb.wishlists() }
        val add: (Long) -> Unit = { listId ->
            scope.launch {
                withContext(Dispatchers.IO) { UserDb.addItem(listId, itemId, 1) }
                open = false
                Toast.makeText(ctx, tr("Añadido a la lista", "Added to wishlist"), Toast.LENGTH_SHORT).show()
            }
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(tr("Lista de deseos", "Wishlist")) },
            text = {
                Column {
                    lists?.forEach { w -> ListRow(w.name, subtitle = w.count.toString(), onClick = { add(w.id) }) }
                    ListRow(
                        tr("Nueva lista", "New list"),
                        onClick = {
                            scope.launch {
                                val id = withContext(Dispatchers.IO) { UserDb.createWishlist(tr("Mi lista de deseos", "My wishlist")) }
                                add(id)
                            }
                        },
                    )
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Cerrar", "Close")) } },
        )
    }
}

@Composable
fun WishlistListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Page(
        tr("Lista de Deseos", "Wishlists"), true, onMenu,
        fab = { FloatingActionButton(onClick = { dialog = true }) { Icon(Icons.Filled.Add, contentDescription = null) } },
    ) {
        val lists = rememberQuery(ver) { UserDb.wishlists() }
        if (lists == null) {
            Loading()
        } else if (lists.isEmpty()) {
            Empty(tr("Aún no tienes listas. Toca + para crear una.", "No lists yet. Tap + to create one."))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(lists, key = { w -> w.id }) { w ->
                    ListRow(
                        w.name,
                        subtitle = tr("${w.count} objetos", "${w.count} items"),
                        onClick = { onOpen(w.id) },
                        trailing = {
                            IconButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { UserDb.deleteWishlist(w.id) }
                                    ver++
                                }
                            }) { Icon(Icons.Filled.Delete, contentDescription = null) }
                        },
                    )
                }
            }
        }
    }
    if (dialog) {
        NameDialog(tr("Nueva lista", "New list"), { dialog = false }) { n ->
            dialog = false
            scope.launch {
                withContext(Dispatchers.IO) { UserDb.createWishlist(n) }
                ver++
            }
        }
    }
}

private class WishData(val items: List<Pair<Ref, Int>>, val mats: List<Pair<Ref, Int>>)

private fun loadWish(id: Long): WishData {
    val rows = UserDb.wishlistItems(id)
    val ids = rows.map { r -> r.first }
    val refs = Repo2.refs(ids)
    val comps = Repo2.componentsFor(ids).groupBy { c -> c.createdId }
    val totals = LinkedHashMap<Long, Pair<Ref, Int>>()
    for ((itemId, qty) in rows) {
        val list = comps[itemId].orEmpty()
        val type = listOf("Create", "Create A", "Improve").firstOrNull { t -> list.any { c -> c.type == t } } ?: continue
        for (c in list.filter { x -> x.type == type }) {
            val prev = totals[c.item.id]
            totals[c.item.id] = c.item to ((prev?.second ?: 0) + c.qty * qty)
        }
    }
    return WishData(
        rows.mapNotNull { (itemId, qty) -> refs[itemId]?.let { r -> r to qty } },
        totals.values.sortedBy { p -> p.first.name },
    )
}

@Composable
fun WishlistDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val name = rememberQuery(id) { UserDb.wishlistName(id) }
    val data = rememberQuery(id to ver) { loadWish(id) }
    Page(name ?: "", false, onBack, listOf(tr("Objetos", "Items"), tr("Materiales", "Materials"))) { tab ->
        if (data == null) {
            Loading()
        } else if (tab == 0) {
            if (data.items.isEmpty()) {
                Empty(tr("Añade objetos con el botón + de su pantalla.", "Add items with the + button on their screen."))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(data.items, key = { p -> p.first.id }) { (r, qty) ->
                        ListRow(
                            r.name,
                            onClick = { onItem(r.id) },
                            leading = { ItemIcon(r, 36.dp) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        scope.launch { withContext(Dispatchers.IO) { UserDb.addItem(id, r.id, -1) }; ver++ }
                                    }) { Text("−") }
                                    Text(qty.toString())
                                    TextButton(onClick = {
                                        scope.launch { withContext(Dispatchers.IO) { UserDb.addItem(id, r.id, 1) }; ver++ }
                                    }) { Text("+") }
                                }
                            },
                        )
                    }
                }
            }
        } else if (data.mats.isEmpty()) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(data.mats, key = { p -> p.first.id }) { (r, total) ->
                    ListRow(r.name, onClick = { onItem(r.id) }, leading = { ItemIcon(r, 36.dp) }, trailing = { Text("x$total") })
                }
            }
        }
    }
}

// ---------- Constructor de sets ----------

internal val slotLabels get() = listOf(tr("Cabeza", "Head"), tr("Pecho", "Chest"), tr("Brazos", "Arms"), tr("Cintura", "Waist"), tr("Piernas", "Legs"))
internal val slotKeys = listOf("Head", "Body", "Arms", "Waist", "Legs")

@Composable
fun AsbListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Page(
        tr("Constructor de Sets", "Armor Set Builder"), true, onMenu,
        fab = { FloatingActionButton(onClick = { dialog = true }) { Icon(Icons.Filled.Add, contentDescription = null) } },
    ) {
        val sets = rememberQuery(ver) { UserDb.asbSets() }
        if (sets == null) {
            Loading()
        } else if (sets.isEmpty()) {
            Empty(tr("Aún no tienes sets. Toca + para crear uno.", "No sets yet. Tap + to create one."))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(sets, key = { s -> s.id }) { s ->
                    ListRow(
                        s.name,
                        subtitle = tr(
                            "${s.pieces.count { p -> p != 0L }} de 5 piezas${if (s.weapon != 0L) " · arma" else ""}",
                            "${s.pieces.count { p -> p != 0L }} of 5 pieces${if (s.weapon != 0L) " · weapon" else ""}",
                        ),
                        onClick = { onOpen(s.id) },
                        trailing = {
                            IconButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { UserDb.deleteAsb(s.id) }
                                    ver++
                                }
                            }) { Icon(Icons.Filled.Delete, contentDescription = null) }
                        },
                    )
                }
            }
        }
    }
    if (dialog) {
        NameDialog(tr("Nuevo set", "New set"), { dialog = false }) { n ->
            dialog = false
            scope.launch {
                val newId = withContext(Dispatchers.IO) { UserDb.createAsb(n) }
                onOpen(newId)
            }
        }
    }
}

private class ActiveSkill(val name: String, val pts: Int, val active: String?)

/** Joya engastada: [rowId] es la fila en user.db, [slots] las ranuras que ocupa. */
private class DecoInst(val rowId: Long, val ref: Ref, val slots: Int)

private class AsbView(
    val set: AsbRow,
    val pieces: List<Piece?>,
    val weapon: Weapon?,
    val skills: List<ActiveSkill>,
    val decos: Map<Int, List<DecoInst>>,
    val charm: CharmRow,
    val charmText: String,
    /** Bono de las habilidades fijas del set (Ataque, Ojo crítico, Filo de cuchilla) y raw resultante (1.5.6). */
    val bonus: SkillBonus,
    val raw: RawCalc.SetRaw?,
)

/** Habilidad activa para unos puntos dados (positivos o negativos); null si no llega a ningún nivel. */
private fun activeName(cands: List<SkillReq>, pts: Int): String? =
    if (pts > 0) {
        cands.filter { r -> r.req in 1..pts }.maxByOrNull { r -> r.req }?.name
    } else {
        cands.filter { r -> r.req in pts..-1 }.minByOrNull { r -> r.req }?.name
    }

/** Joyas de todos los huecos del set (0-4 = armadura, 5 = amuleto, 6 = arma). */
private fun loadDecos(setId: Long): Map<Int, List<DecoInst>> {
    val rows = UserDb.asbDecos(setId)
    if (rows.isEmpty()) return emptyMap()
    val ids = rows.map { r -> r.itemId }.distinct()
    val refs = Repo2.refs(ids)
    val sizes = Repo2.decoSlotsOf(ids)
    return rows.mapNotNull { r ->
        val ref = refs[r.itemId] ?: return@mapNotNull null
        r.slot to DecoInst(r.rowId, ref, sizes[r.itemId] ?: 1)
    }.groupBy({ pr -> pr.first }, { pr -> pr.second })
}

private fun loadAsb(id: Long): AsbView? {
    val set = UserDb.asbSet(id) ?: return null
    // Ids positivos = juego; ids negativos = armas y armaduras personalizadas (1.5.6).
    val pieceIds = set.pieces.filter { p -> p > 0 }
    val customArmors = UserDb.customArmorsByIds(set.pieces.filter { p -> p < 0 }.map { p -> -p })
    val pcs = HashMap<Long, Piece>(Repo2.piecesByIds(pieceIds))
    for (a in customArmors.values) pcs[-a.id] = customArmorPiece(a)
    val weapon = when {
        set.weapon > 0 -> Repo2.weapon(set.weapon)
        set.weapon < 0 -> UserDb.customWeapon(-set.weapon)?.let { w -> customWeaponOf(w) }
        else -> null
    }
    val decos = loadDecos(id)
    val charm = UserDb.asbCharm(id)
    val allDecos = decos.values.flatten()
    // Todas las fuentes de habilidades (armadura, arma y joyas) se consultan juntas y sin IDs duplicados.
    val equippedIds = (pieceIds + listOfNotNull(weapon?.ref?.id?.takeIf { it > 0 }) + allDecos.map { d -> d.ref.id }).distinct()
    val perItem = Repo.itemSkills(equippedIds)

    // Puntos de habilidad = piezas + joyas (una vez por cada joya engastada) + amuleto personalizado.
    val names = HashMap<Long, String>()
    val totals = LinkedHashMap<Long, Int>()
    fun add(tree: Long, name: String, pts: Int) {
        names[tree] = name
        totals[tree] = (totals[tree] ?: 0) + pts
    }
    for (pid in pieceIds) perItem[pid]?.forEach { s -> add(s.treeId, s.name, s.pts) }
    weapon?.let { w -> perItem[w.ref.id]?.forEach { s -> add(s.treeId, s.name, s.pts) } }
    for (d in allDecos) perItem[d.ref.id]?.forEach { s -> add(s.treeId, s.name, s.pts) }
    val charmSkills = listOf(charm.skill1 to charm.pts1, charm.skill2 to charm.pts2).filter { (t, p) -> t > 0 && p != 0 }
    for ((t, p) in charmSkills) add(t, Repo.skillTreeName(t), p)
    // Habilidades de las armaduras personalizadas.
    for (a in customArmors.values) {
        listOf(a.skill1 to a.pts1, a.skill2 to a.pts2, a.skill3 to a.pts3)
            .filter { (t, p) -> t > 0 && p != 0 }
            .forEach { (t, p) -> add(t, Repo.skillTreeName(t), p) }
    }

    val nonZero = totals.filter { (_, p) -> p != 0 }
    val reqs = Repo2.skillReqs(nonZero.keys.toList())
    val skills = nonZero.map { (t, pts) -> ActiveSkill(names[t] ?: "", pts, activeName(reqs[t].orEmpty(), pts)) }
        .sortedByDescending { s -> s.pts }
    val charmText = charmSkills.joinToString(", ") { (t, p) -> (names[t] ?: "") + " " + (if (p > 0) "+$p" else p.toString()) }
    // Raw "volátil": cambia con las habilidades fijas del set (p. ej. Ataque +1 suma 10 de raw).
    val bonus = skillBonusOf(nonZero)
    val raw = weapon?.let { w -> RawCalc.forSet(w.wtype, w.attack, w.affinity, w.sharp, bonus) }
    return AsbView(set, set.pieces.map { pid -> pcs[pid] }, weapon, skills, decos, charm, charmText, bonus, raw)
}

/** Indicador compacto: cada círculo representa una ranura; se rellena según las ranuras ocupadas por las joyas. */
@Composable
private fun SlotDots(capacity: Int, used: Int) {
    val filled = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.width((capacity.coerceIn(0, 3) * 13 + 2).dp).height(12.dp)) {
        val count = capacity.coerceIn(0, 3)
        val radius = size.height * 0.32f
        val step = size.height + 1.dp.toPx()
        repeat(count) { index ->
            val center = androidx.compose.ui.geometry.Offset(radius + index * step, size.height / 2f)
            if (index < used) drawCircle(filled, radius, center)
            else drawCircle(empty, radius, center, style = Stroke(width = 1.25.dp.toPx()))
        }
    }
}

/** Sección plegable: la vista normal ocupa una sola fila; los nombres de joyas solo aparecen al abrirla. */
@Composable
private fun DecoSlots(
    capacity: Int,
    decos: List<DecoInst>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (DecoInst) -> Unit,
) {
    val used = decos.sumOf { d -> d.slots }.coerceAtMost(capacity)
    val free = (capacity - used).coerceAtLeast(0)
    Column {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 2.dp, bottom = 2.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DbIcon("icon_jewel", size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr("Joyas", "Jewels"), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            SlotDots(capacity, used)
            Text("$used/$capacity", Modifier.padding(start = 7.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) tr("Cerrar joyas", "Collapse jewels") else tr("Abrir joyas", "Expand jewels"),
                modifier = Modifier.padding(start = 4.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            decos.forEach { d ->
                Box(Modifier.padding(start = 24.dp)) {
                    ListRow(
                        d.ref.name,
                        subtitle = tr("Ocupa ${d.slots} ranura(s)", "Uses ${d.slots} slot(s)"),
                        leading = { ItemIcon(d.ref, 28.dp) },
                        trailing = {
                            IconButton(onClick = { onRemove(d) }) {
                                Icon(Icons.Filled.Close, contentDescription = tr("Quitar joya", "Remove jewel"))
                            }
                        },
                    )
                }
            }
            if (free > 0) {
                Box(Modifier.padding(start = 24.dp)) {
                    ListRow(
                        tr("Añadir joya", "Add jewel"),
                        subtitle = tr("$free ranura(s) libre(s)", "$free free slot(s)"),
                        onClick = onAdd,
                        leading = { DbIcon("icon_jewel", size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        trailing = { Icon(Icons.Filled.Add, contentDescription = null) },
                    )
                }
            }
        }
    }
}

/** Indicador de ranuras integrado en la fila del arma o pieza correspondiente. */
@Composable
private fun EquipmentSlotIndicator(
    capacity: Int,
    decos: List<DecoInst>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    if (capacity <= 0) {
        Text(slotsText(capacity))
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SlotDots(capacity, decos.sumOf { d -> d.slots }.coerceAtMost(capacity))
            IconButton(onClick = onToggle) {
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) tr("Cerrar joyas", "Collapse jewels") else tr("Abrir joyas", "Expand jewels"),
                )
            }
        }
    }
}

/** Contenido desplegable de joyas; los puntos de ocupación permanecen junto a la pieza equipada. */
@Composable
private fun EquipmentDecoItems(
    capacity: Int,
    decos: List<DecoInst>,
    onAdd: () -> Unit,
    onRemove: (DecoInst) -> Unit,
) {
    val used = decos.sumOf { d -> d.slots }.coerceAtMost(capacity)
    val free = (capacity - used).coerceAtLeast(0)
    Column {
        decos.forEach { d ->
            Box(Modifier.padding(start = 24.dp)) {
                ListRow(
                    d.ref.name,
                    subtitle = tr("Ocupa ${d.slots} ranura(s)", "Uses ${d.slots} slot(s)"),
                    leading = { ItemIcon(d.ref, 28.dp) },
                    trailing = {
                        IconButton(onClick = { onRemove(d) }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("Quitar joya", "Remove jewel"))
                        }
                    },
                )
            }
        }
        if (free > 0) {
            Box(Modifier.padding(start = 24.dp)) {
                ListRow(
                    tr("Añadir joya", "Add jewel"),
                    subtitle = tr("$free ranura(s) libre(s)", "$free free slot(s)"),
                    onClick = onAdd,
                    leading = { DbIcon("icon_jewel", size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailing = { Icon(Icons.Filled.Add, contentDescription = null) },
                )
            }
        }
    }
}

@Composable
fun AsbDetailScreen(
    id: Long,
    onBack: () -> Unit,
    onPick: (Int) -> Unit,
    onWeapon: () -> Unit,
    onCharm: () -> Unit,
    onDeco: (Int) -> Unit,
) {
    var ver by remember { mutableIntStateOf(0) }
    var expandedJewels by rememberSaveable { mutableStateOf(setOf<Int>()) }
    var confirmClearWeapon by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val v = rememberQuery(id to ver) { loadAsb(id) }
    val remove: (DecoInst) -> Unit = { d ->
        scope.launch {
            withContext(Dispatchers.IO) { UserDb.removeAsbDeco(d.rowId) }
            ver++
        }
    }
    val toggleJewels: (Int) -> Unit = { slot ->
        expandedJewels = if (slot in expandedJewels) expandedJewels - slot else expandedJewels + slot
    }
    Page(v?.set?.name ?: "", false, onBack) {
        if (v == null) {
            Loading()
        } else {
            val have = v.pieces.filterNotNull()
            val totalSlots = have.sumOf { p -> p.slots } + v.charm.slots + (v.weapon?.slots ?: 0)
            val usedSlots = v.decos.values.flatten().sumOf { d -> d.slots }
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "h_weapon") { Header(tr("Arma", "Weapon")) }
                item(key = "weapon") {
                    Column {
                        ListRow(
                            v.weapon?.ref?.name ?: tr("Elegir arma…", "Choose weapon…"),
                            subtitle = v.weapon?.let { w ->
                                val r = v.raw
                                val rawText = when {
                                    r == null -> ""
                                    v.bonus.attackAdd != 0 -> " · Raw ${r.withSkills} (${r.pure}${if (v.bonus.attackAdd > 0) " +" else " "}${v.bonus.attackAdd})"
                                    else -> " · Raw ${r.pure}"
                                }
                                tr("Ataque ${w.attack}", "Attack ${w.attack}") + rawText
                            }
                                ?: tr("Selecciona un arma para añadir sus ranuras y habilidades al set.", "Choose a weapon to include its slots and skills in the set."),
                            onClick = onWeapon,
                            leading = {
                                if (v.weapon != null) ItemIcon(v.weapon.ref, 36.dp)
                                else DbIcon("drawer_weapons", size = 36.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            },
                            trailing = {
                                if (v.weapon != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        EquipmentSlotIndicator(
                                            v.weapon.slots, v.decos[ASB_WEAPON_SLOT].orEmpty(),
                                            ASB_WEAPON_SLOT in expandedJewels,
                                            { toggleJewels(ASB_WEAPON_SLOT) },
                                        )
                                        IconButton(
                                            onClick = { confirmClearWeapon = true },
                                            modifier = Modifier.padding(start = 2.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = tr("Quitar arma del set", "Remove weapon from set"),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.width(18.dp).height(18.dp),
                                            )
                                        }
                                    }
                                } else {
                                    Icon(Icons.Filled.Add, contentDescription = tr("Elegir arma", "Choose weapon"))
                                }
                            },
                        )
                        if (v.weapon != null && v.weapon.slots > 0 && ASB_WEAPON_SLOT in expandedJewels) {
                            EquipmentDecoItems(
                                v.weapon.slots, v.decos[ASB_WEAPON_SLOT].orEmpty(),
                                { onDeco(ASB_WEAPON_SLOT) }, remove,
                            )
                        }
                    }
                }
                item(key = "h_pieces") { Header(tr("Piezas", "Pieces")) }
                for (i in 0 until 5) {
                    val p = v.pieces[i]
                    item(key = "piece$i") {
                        Column {
                            ListRow(
                                slotLabels[i],
                                subtitle = p?.ref?.name ?: tr("Elegir…", "Choose…"),
                                onClick = { onPick(i) },
                                leading = {
                                    if (p != null) {
                                        ItemIcon(p.ref, 36.dp)
                                    } else {
                                        DbIcon("armor_" + slotKeys[i].lowercase(), size = 36.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                trailing = {
                                    if (p != null) {
                                        EquipmentSlotIndicator(
                                            p.slots, v.decos[i].orEmpty(), i in expandedJewels,
                                            { toggleJewels(i) },
                                        )
                                    }
                                },
                            )
                            if (p != null && p.slots > 0 && i in expandedJewels) {
                                EquipmentDecoItems(p.slots, v.decos[i].orEmpty(), { onDeco(i) }, remove)
                            }
                        }
                    }
                }
                // El amuleto va debajo de las piezas de armadura. No hay tabla de amuletos en el juego: es 100% personalizado.
                item(key = "h_charm") { Header(tr("Amuleto", "Charm")) }
                item(key = "charm") {
                    Column {
                        ListRow(
                            tr("Amuleto personalizado", "Custom charm"),
                            subtitle = v.charmText.ifBlank { tr("Toca para elegir ranuras y habilidades", "Tap to choose slots and skills") },
                            onClick = onCharm,
                            leading = { DbIcon("icon_talisman", size = 36.dp) },
                            trailing = {
                                EquipmentSlotIndicator(
                                    v.charm.slots, v.decos[ASB_CHARM_SLOT].orEmpty(),
                                    ASB_CHARM_SLOT in expandedJewels,
                                    { toggleJewels(ASB_CHARM_SLOT) },
                                )
                            },
                        )
                        if (v.charm.slots > 0 && ASB_CHARM_SLOT in expandedJewels) {
                            EquipmentDecoItems(
                                v.charm.slots, v.decos[ASB_CHARM_SLOT].orEmpty(),
                                { onDeco(ASB_CHARM_SLOT) }, remove,
                            )
                        }
                    }
                }
                item(key = "stats") {
                    StatRow {
                        Stat("${have.sumOf { p -> p.def }}~${have.sumOf { p -> p.maxDef }}", tr("Defensa", "Defense"))
                        Stat(totalSlots.toString(), tr("Espacios", "Slots"), MaterialTheme.colorScheme.primary)
                        Stat((totalSlots - usedSlots).toString(), tr("Libres", "Free"))
                    }
                }
                if (v.weapon != null && v.raw != null) {
                    item(key = "rawstats") {
                        val r = v.raw ?: return@item
                        StatRow {
                            Stat(
                                r.withSkills.toString(), "Raw",
                                if (v.bonus.attackAdd != 0) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                            )
                            Stat(r.effective.toString(), tr("Raw efect.", "Eff. raw"))
                            Stat("${r.affinity}%", tr("Afinidad", "Affinity"))
                        }
                    }
                    item(key = "rawnote") {
                        Note(
                            tr(
                                "El raw cambia con las habilidades fijas del set (Ataque, Ojo crítico, Filo de cuchilla). Las que dependen del combate (Adrenalina, Espíritu, Fortalecer…) no se suman.",
                                "Raw changes with the set's always-on skills (Attack, Critical Eye, Razor Sharp). Combat-dependent skills (Adrenaline, Challenger, Fortify…) are not included.",
                            ),
                        )
                    }
                }
                item(key = "resist") {
                    Resistances(
                        have.sumOf { p -> p.fire }, have.sumOf { p -> p.water }, have.sumOf { p -> p.thunder },
                        have.sumOf { p -> p.ice }, have.sumOf { p -> p.dragon },
                    )
                }
                item(key = "h_skills") { Header(tr("Habilidades", "Skills")) }
                if (v.skills.isEmpty()) item(key = "no_skills") { Note(tr("Elige piezas para ver las habilidades.", "Pick pieces to see skills.")) }
                items(v.skills, key = { s -> "sk_" + s.name }) { s ->
                    ListRow(
                        s.name,
                        subtitle = s.active,
                        trailing = { Text(if (s.pts > 0) "+${s.pts}" else s.pts.toString()) },
                    )
                }
            }
        }
    }
    if (confirmClearWeapon) {
        AlertDialog(
            onDismissRequest = { confirmClearWeapon = false },
            title = { Text(tr("Quitar arma del set", "Remove weapon from set")) },
            text = {
                Text(
                    tr(
                        "El arma dejará de ocupar el espacio del set y se quitarán las joyas de sus ranuras. Tu arma personalizada seguirá guardada en Reliquias.",
                        "The weapon will no longer occupy the set slot and its socket jewels will be removed. Your custom weapon will remain saved in Relics.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearWeapon = false
                    scope.launch {
                        withContext(Dispatchers.IO) { UserDb.setAsbWeapon(id, 0L) }
                        expandedJewels = expandedJewels - ASB_WEAPON_SLOT
                        ver++
                    }
                }) { Text(tr("Quitar", "Remove")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearWeapon = false }) { Text(tr("Cancelar", "Cancel")) }
            },
        )
    }
}

// ---------- Amuleto personalizado ----------

private class CharmData(
    val charm: CharmRow,
    val decos: List<DecoInst>,
    val name1: String?,
    val name2: String?,
    val active1: String?,
    val active2: String?,
)

private fun loadCharm(id: Long): CharmData {
    val c = UserDb.asbCharm(id)
    val decos = loadDecos(id)[ASB_CHARM_SLOT].orEmpty()
    val reqs = Repo2.skillReqs(listOf(c.skill1, c.skill2).filter { t -> t > 0 })
    fun treeName(t: Long): String? = if (t > 0) Repo.skillTreeName(t).ifBlank { null } else null
    return CharmData(
        c, decos, treeName(c.skill1), treeName(c.skill2),
        activeName(reqs[c.skill1].orEmpty(), c.pts1), activeName(reqs[c.skill2].orEmpty(), c.pts2),
    )
}

@Composable
internal fun SlotChoices(current: Int, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (0..3).forEach { n ->
            val sel = n == current
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (sel) cs.primaryContainer else cs.surfaceContainerHigh)
                    .clickable { onPick(n) }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (n == 0) "–" else "○".repeat(n),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (sel) cs.onPrimaryContainer else cs.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun PointsStepper(pts: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Puntos", "Points"), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = { onChange((pts - 1).coerceIn(-10, 15)) }) { Icon(Icons.Filled.Remove, contentDescription = "−") }
        Text(
            if (pts > 0) "+$pts" else pts.toString(),
            Modifier.width(48.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
        IconButton(onClick = { onChange((pts + 1).coerceIn(-10, 15)) }) { Icon(Icons.Filled.Add, contentDescription = "+") }
    }
}

@Composable
internal fun SkillPickDialog(trees: List<Pair<Long, String>>?, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Elegir habilidad", "Choose skill")) },
        text = {
            Column {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr("Filtrar…", "Filter…")) },
                )
                val needle = plain(q)
                val list = remember(trees, needle) {
                    when {
                        trees == null -> emptyList<Pair<Long, String>>()
                        needle.isBlank() -> trees
                        else -> trees.filter { t -> plain(t.second).contains(needle) }
                    }
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(list, key = { t -> t.first }) { t -> ListRow(t.second, onClick = { onPick(t.first) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar", "Close")) } },
    )
}

/** Editor del amuleto: ranuras (0-3), hasta dos habilidades con sus puntos y las joyas de sus ranuras. */
@Composable
fun AsbCharmScreen(id: Long, onBack: () -> Unit, onDeco: (Int) -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    var picking by remember { mutableIntStateOf(0) } // 0 = ninguna, 1 o 2 = habilidad que se está eligiendo
    var jewelsExpanded by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val trees = rememberCached("AsbCharmTrees", Unit) { Repo.skillTrees() }
    val data = rememberQuery(id to ver) { loadCharm(id) }
    val save: (CharmRow) -> Unit = { c ->
        scope.launch {
            withContext(Dispatchers.IO) { UserDb.saveAsbCharm(id, c) }
            ver++
        }
    }
    val remove: (DecoInst) -> Unit = { d ->
        scope.launch {
            withContext(Dispatchers.IO) { UserDb.removeAsbDeco(d.rowId) }
            ver++
        }
    }
    Page(tr("Amuleto personalizado", "Custom charm"), false, onBack, showSearch = false) {
        if (data == null) {
            Loading()
        } else {
            val c = data.charm
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "note") {
                    Note(
                        tr(
                            "El juego no trae una tabla de amuletos: crea el tuyo con las ranuras y habilidades que busques para armar tu set.",
                            "The game has no charm table: build yours with the slots and skills you are aiming for.",
                        ),
                    )
                }
                item(key = "h_slots") { Header(tr("Ranuras", "Slots")) }
                item(key = "slots") { SlotChoices(c.slots) { n -> if (n != c.slots) save(c.copy(slots = n)) } }
                if (c.slots > 0) item(key = "slots_note") {
                    Note(tr("Si reduces las ranuras, se quitan las joyas del amuleto.", "Lowering the slots removes the charm's jewels."))
                }

                item(key = "h_s1") { Header(tr("Habilidad 1", "Skill 1")) }
                item(key = "s1") {
                    ListRow(
                        data.name1 ?: tr("Elegir habilidad…", "Choose skill…"),
                        subtitle = if (data.name1 != null) data.active1 ?: tr("Sin habilidad activa", "No active skill") else null,
                        onClick = { picking = 1 },
                        trailing = {
                            if (data.name1 != null) {
                                IconButton(onClick = { save(c.copy(skill1 = 0, pts1 = 0)) }) {
                                    Icon(Icons.Filled.Close, contentDescription = tr("Quitar habilidad", "Remove skill"))
                                }
                            }
                        },
                    )
                }
                if (data.name1 != null) item(key = "p1") { PointsStepper(c.pts1) { n -> save(c.copy(pts1 = n)) } }

                item(key = "h_s2") { Header(tr("Habilidad 2", "Skill 2")) }
                item(key = "s2") {
                    ListRow(
                        data.name2 ?: tr("Elegir habilidad…", "Choose skill…"),
                        subtitle = if (data.name2 != null) data.active2 ?: tr("Sin habilidad activa", "No active skill") else null,
                        onClick = { picking = 2 },
                        trailing = {
                            if (data.name2 != null) {
                                IconButton(onClick = { save(c.copy(skill2 = 0, pts2 = 0)) }) {
                                    Icon(Icons.Filled.Close, contentDescription = tr("Quitar habilidad", "Remove skill"))
                                }
                            }
                        },
                    )
                }
                if (data.name2 != null) item(key = "p2") { PointsStepper(c.pts2) { n -> save(c.copy(pts2 = n)) } }

                item(key = "h_jewels") { Header(tr("Joyas", "Jewels")) }
                if (c.slots == 0) {
                    item(key = "no_slots") { Note(tr("Elige al menos una ranura para engastar joyas.", "Pick at least one slot to socket jewels.")) }
                } else {
                    item(key = "jewels") {
                        DecoSlots(
                            c.slots, data.decos, jewelsExpanded, { jewelsExpanded = !jewelsExpanded },
                            { onDeco(ASB_CHARM_SLOT) }, remove,
                        )
                    }
                }
            }
        }
    }
    if (picking != 0) {
        val which = picking
        SkillPickDialog(trees, onDismiss = { picking = 0 }) { treeId ->
            picking = 0
            val cur = data?.charm ?: CharmRow()
            // Al elegir una habilidad nueva se empieza con unos puntos razonables (4); se ajustan con − / +.
            if (which == 1) {
                save(cur.copy(skill1 = treeId, pts1 = if (cur.skill1 == treeId) cur.pts1 else 4))
            } else {
                save(cur.copy(skill2 = treeId, pts2 = if (cur.skill2 == treeId) cur.pts2 else 4))
            }
        }
    }
}

/** Ranuras libres del hueco (0-4 = armadura, 5 = amuleto, 6 = arma). */
private fun freeSlots(setId: Long, slot: Int): Int {
    val set = UserDb.asbSet(setId) ?: return 0
    val cap = when (slot) {
        ASB_CHARM_SLOT -> UserDb.asbCharm(setId).slots
        ASB_WEAPON_SLOT -> when {
            set.weapon > 0 -> Repo2.weapon(set.weapon)?.slots ?: 0
            set.weapon < 0 -> UserDb.customWeapon(-set.weapon)?.slots ?: 0
            else -> 0
        }
        else -> {
            val pid = set.pieces.getOrNull(slot) ?: 0L
            when {
                pid > 0 -> Repo2.piecesByIds(listOf(pid))[pid]?.slots ?: 0
                pid < 0 -> UserDb.customArmor(-pid)?.slots ?: 0
                else -> 0
            }
        }
    }
    return (cap - loadDecos(setId)[slot].orEmpty().sumOf { d -> d.slots }).coerceAtLeast(0)
}

/** Lista de joyas que caben en las ranuras libres del hueco. Se queda abierta para poder poner varias seguidas. */
@Composable
fun AsbDecoPickerScreen(id: Long, slot: Int, onBack: () -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val free = rememberQuery(ver) { freeSlots(id, slot) }
    val data = rememberCached("AsbDecoList", Unit) {
        val l = Repo2.decorations().sortedWith(compareBy<DecoRow>({ d -> d.slots }, { d -> d.ref.name }))
        l to Repo.itemSkills(l.map { d -> d.ref.id })
    }
    Page(tr("Añadir joya", "Add jewel"), false, onBack, showSearch = false) {
        if (data == null || free == null) {
            Loading()
        } else {
            var q by rememberSaveable { mutableStateOf("") }
            val needle = remember(q) { plain(q) }
            val list = remember(data, free, needle) {
                data.first.filter { d -> d.slots <= free && (needle.isBlank() || plain(d.ref.name).contains(needle)) }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "free") { Note(tr("Ranuras libres: $free", "Free slots: $free")) }
                item(key = "filter") {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        placeholder = { Text(tr("Filtrar…", "Filter…")) },
                        singleLine = true,
                    )
                }
                if (free <= 0) {
                    item(key = "none") { Note(tr("No quedan ranuras libres. Quita una joya para poner otra.", "No free slots left. Remove a jewel to add another.")) }
                }
                items(list, key = { d -> d.ref.id }) { d ->
                    ListRow(
                        d.ref.name,
                        subtitle = skillsLine(data.second[d.ref.id]),
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    // Se vuelve a comprobar el espacio por si se tocó dos veces seguidas.
                                    if (d.slots <= freeSlots(id, slot)) UserDb.addAsbDeco(id, slot, d.ref.id)
                                }
                                ver++
                            }
                        },
                        leading = { ItemIcon(d.ref, 36.dp) },
                        trailing = { Text(slotsText(d.slots)) },
                    )
                }
            }
        }
    }
}

/** Selector del arma del set: primero tipo de arma y después su lista en caché. */
@Composable
fun AsbWeaponPickerScreen(id: Long, onBack: () -> Unit, onCreate: () -> Unit) {
    var selectedType by rememberSaveable { mutableIntStateOf(-1) }
    var query by rememberSaveable { mutableStateOf("") }
    var customWeaponsVersion by remember { mutableIntStateOf(0) }
    var customWeaponToDelete by remember { mutableStateOf<CustomWeaponRow?>(null) }
    val scope = rememberCoroutineScope()
    val type = wTypes.getOrNull(selectedType)
    val weapons = if (type == null) null else rememberCached("AsbWeaponPicker", type.first) {
        Repo2.weaponListOfType(type.first)
    }
    val customs = rememberQuery(customWeaponsVersion) { UserDb.customWeapons() }
    val choose: (Long) -> Unit = { weaponId ->
        scope.launch {
            withContext(Dispatchers.IO) { UserDb.setAsbWeapon(id, weaponId) }
            onBack()
        }
    }
    Page(
        if (type == null) tr("Elegir arma", "Choose weapon") else tr(type.second, type.first),
        false, onBack, showSearch = false,
    ) {
        if (type == null) {
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "none") {
                    ListRow(
                        tr("Sin arma", "No weapon"),
                        subtitle = tr("Quitar el arma del set", "Remove the weapon from this set"),
                        onClick = { choose(0L) },
                    )
                }
                item(key = "h_custom") { Header(tr("Armas personalizadas", "Custom weapons")) }
                items(customs.orEmpty(), key = { c -> "cw${c.id}" }) { c ->
                    val w = remember(c) { customWeaponOf(c) }
                    ListRow(
                        c.name,
                        subtitle = customWeaponSummary(c),
                        onClick = { choose(-c.id) },
                        leading = { ItemIcon(w.ref, 36.dp) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { customWeaponToDelete = c },
                                    modifier = Modifier.width(40.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = tr("Eliminar arma personalizada", "Delete custom weapon"),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                                Text(slotsText(c.slots))
                            }
                        },
                    )
                }
                item(key = "create_custom") {
                    ListRow(
                        tr("Crear arma personalizada…", "Create custom weapon…"),
                        subtitle = tr("Reliquia a tu medida: tipo, ataque, elemento, filo, afinidad y ranuras", "A relic your way: type, attack, element, sharpness, affinity and slots"),
                        onClick = onCreate,
                        leading = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(6.dp)) },
                    )
                }
                item(key = "h_game") { Header(tr("Armas del juego", "Game weapons")) }
                itemsIndexed(wTypes, key = { index, t -> t.first }) { _, t ->
                    ListRow(
                        tr(t.second, t.first),
                        onClick = { selectedType = wTypes.indexOf(t); query = "" },
                        leading = { DbIcon(t.third, size = 42.dp, tint = MaterialTheme.colorScheme.onSurface) },
                    )
                }
            }
        } else if (weapons == null) {
            Loading()
        } else {
            Column(Modifier.fillMaxSize()) {
                TextButton(onClick = { selectedType = -1; query = "" }) {
                    Text(tr("← Tipos de arma", "← Weapon types"))
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    placeholder = { Text(tr("Filtrar armas…", "Filter weapons…")) },
                    singleLine = true,
                )
                val needle = remember(query) { plain(query) }
                val filtered = remember(weapons, needle) {
                    if (needle.isBlank()) weapons else weapons.filter { w -> plain(w.ref.name).contains(needle) }
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { w -> w.ref.id }) { w ->
                        ListRow(
                            w.ref.name,
                            subtitle = tr("Ataque ${w.attack} · ${w.affinity}% afinidad", "Attack ${w.attack} · ${w.affinity}% affinity"),
                            onClick = { choose(w.ref.id) },
                            leading = { ItemIcon(w.ref, 36.dp) },
                            trailing = { Text(slotsText(w.slots)) },
                        )
                    }
                    if (filtered.isEmpty()) item(key = "empty") { Empty(tr("No se encontraron armas.", "No weapons found.")) }
                }
            }
        }
    }
    customWeaponToDelete?.let { custom ->
        AlertDialog(
            onDismissRequest = { customWeaponToDelete = null },
            title = { Text(tr("Eliminar arma personalizada", "Delete custom weapon")) },
            text = {
                Text(
                    tr(
                        "¿Eliminar \"${custom.name}\"? También se quitará de los sets que la utilicen y se eliminarán las joyas de sus ranuras.",
                        "Delete \"${custom.name}\"? It will also be removed from any sets using it, along with the jewels in its slots.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    customWeaponToDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) { UserDb.deleteCustomWeapon(custom.id) }
                        customWeaponsVersion++
                    }
                }) { Text(tr("Eliminar", "Delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { customWeaponToDelete = null }) { Text(tr("Cancelar", "Cancel")) }
            },
        )
    }
}

@Composable
fun AsbPickerScreen(id: Long, slot: Int, onBack: () -> Unit, onCreate: () -> Unit) {
    val scope = rememberCoroutineScope()
    val data = rememberCached("asbPick", slot) {
        val list = Repo2.armorBySlot(slotKeys[slot])
        list to Repo.itemSkills(list.map { p -> p.ref.id })
    }
    val choose: (Long) -> Unit = { itemId ->
        scope.launch {
            withContext(Dispatchers.IO) { UserDb.setAsbPiece(id, slot, itemId) }
            onBack()
        }
    }
    val customs = rememberQuery(slot) { UserDb.customArmors().filter { a -> a.slot == slot } }
    val trees = rememberCached("AsbCharmTrees", Unit) { Repo.skillTrees() }
    val treeNames = remember(trees) { trees?.toMap().orEmpty() }
    Page(slotLabels[slot], false, onBack) {
        if (data == null) {
            Loading()
        } else {
            var q by rememberSaveable { mutableStateOf("") }
            val list = remember(data, q) {
                if (q.isBlank()) data.first else data.first.filter { p -> p.ref.name.contains(q, ignoreCase = true) }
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
                item { ListRow(tr("Ninguna", "None"), onClick = { choose(0L) }) }
                items(customs.orEmpty(), key = { a -> "ca${a.id}" }) { a ->
                    val cp = remember(a) { customArmorPiece(a) }
                    ListRow(
                        a.name,
                        subtitle = "${a.def}~${a.maxDef}  ${slotsText(a.slots)}  " + customArmorSkillsLine(a, treeNames),
                        onClick = { choose(-a.id) },
                        leading = { ItemIcon(cp.ref, 36.dp) },
                        trailing = { Text(tr("Personal.", "Custom"), style = MaterialTheme.typography.labelSmall) },
                    )
                }
                item(key = "create_custom") {
                    ListRow(
                        tr("Crear armadura personalizada…", "Create custom armor…"),
                        subtitle = tr("Reliquia a tu medida: defensa, resistencias, ranuras y habilidades", "A relic your way: defense, resistances, slots and skills"),
                        onClick = onCreate,
                        leading = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(6.dp)) },
                    )
                }
                items(list, key = { p -> p.ref.id }) { p ->
                    ListRow(
                        p.ref.name,
                        subtitle = "${p.def}~${p.maxDef}  ${slotsText(p.slots)}  " + skillsLine(data.second[p.ref.id]),
                        onClick = { choose(p.ref.id) },
                        leading = { ItemIcon(p.ref, 36.dp) },
                    )
                }
            }
        }
    }
}
