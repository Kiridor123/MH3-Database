package com.mh4u.database.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.CustomArmorRow
import com.mh4u.database.data.CustomWeaponRow
import com.mh4u.database.data.Piece
import com.mh4u.database.data.Ref
import com.mh4u.database.data.Repo
import com.mh4u.database.data.UserDb
import com.mh4u.database.data.Weapon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Versión 1.5.6. Armas y armaduras 100% personalizables (reliquias hechas a mano).
 * Las reliquias del juego tienen estadísticas aleatorias, así que no hay una tabla que copiar: aquí se escribe cada valor.
 * Se guardan en user.db (tablas custom_weapon y custom_armor) y en un set se identifican con el id NEGATIVO.
 */

// ---------- Conversión a los modelos de la app ----------

/** El arma personalizada convertida al mismo modelo que las armas del juego (id negativo). */
internal fun customWeaponOf(c: CustomWeaponRow): Weapon {
    val icon = wTypes.firstOrNull { t -> t.first == c.wtype }?.third ?: "icon_great_sword"
    return Weapon(
        ref = Ref(-c.id, c.name, icon, 0, 8),
        wtype = c.wtype, parent = 0L, depth = 0, attack = c.attack,
        element = c.element, elemAtk = if (c.element.isBlank()) "" else c.elemAtk.toString(),
        element2 = c.element2, elem2Atk = if (c.element2.isBlank()) "" else c.elem2Atk.toString(),
        awaken = "", awakenAtk = "", defense = "", sharp = c.sharp, affinity = c.affinity.toString(),
        slots = c.slots, creation = "", upgrade = "", isFinal = true, extra = emptyList(),
    )
}

/** La armadura personalizada convertida al mismo modelo que las piezas del juego (id negativo). */
internal fun customArmorPiece(a: CustomArmorRow): Piece {
    val key = slotKeys[a.slot.coerceIn(0, 4)]
    return Piece(
        ref = Ref(-a.id, a.name, "armor_" + key.lowercase(), 0, 1),
        slot = key, slots = a.slots, def = a.def, maxDef = a.maxDef,
        fire = a.fire, water = a.water, thunder = a.thunder, ice = a.ice, dragon = a.dragon,
    )
}

private fun elemLabel(key: String): String = when (key) {
    "Fire" -> tr("Fuego", "Fire")
    "Water" -> tr("Agua", "Water")
    "Thunder" -> tr("Rayo", "Thunder")
    "Ice" -> tr("Hielo", "Ice")
    "Dragon" -> tr("Dragón", "Dragon")
    "Poison" -> tr("Veneno", "Poison")
    "Paralysis" -> tr("Parálisis", "Paralysis")
    "Sleep" -> tr("Sueño", "Sleep")
    "Blastblight" -> tr("Explosión", "Blast")
    else -> tr("Ninguno", "None")
}

private val elemKeys = listOf("", "Fire", "Water", "Thunder", "Ice", "Dragon", "Poison", "Paralysis", "Sleep", "Blastblight")

private fun typeLabel(type: String): String =
    wTypes.firstOrNull { t -> t.first == type }?.let { t -> tr(t.second, t.first) } ?: type

private fun isRanged(type: String) = type == "Light Bowgun" || type == "Heavy Bowgun" || type == "Bow"

internal fun customWeaponSummary(c: CustomWeaponRow): String {
    val parts = ArrayList<String>()
    parts.add(typeLabel(c.wtype))
    parts.add(tr("Ataque ${c.attack}", "Attack ${c.attack}"))
    RawCalc.pure(c.wtype, c.attack)?.let { r -> parts.add("Raw $r") }
    if (c.element.isNotBlank()) parts.add("${elemLabel(c.element)} ${c.elemAtk}")
    if (c.element2.isNotBlank()) parts.add("${elemLabel(c.element2)} ${c.elem2Atk}")
    return parts.joinToString(" · ")
}

internal fun customArmorSkillsLine(a: CustomArmorRow, names: Map<Long, String>): String =
    listOf(a.skill1 to a.pts1, a.skill2 to a.pts2, a.skill3 to a.pts3)
        .filter { (t, p) -> t > 0 && p != 0 }
        .joinToString(", ") { (t, p) -> names[t].orEmpty() + " " + (if (p > 0) "+$p" else p.toString()) }

// ---------- Piezas de interfaz del editor ----------

@Composable
private fun NumField(label: String, value: Int, max: Int, onChange: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            val clean = t.filter { ch -> ch.isDigit() }.take(4)
            text = clean
            onChange((clean.toIntOrNull() ?: 0).coerceIn(0, max))
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun StepBtn(text: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 2.dp).width(40.dp).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Fila con − / + de uno y de [big] en [big] (para llegar rápido a valores altos). */
@Composable
private fun Stepper(
    label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit,
    big: Int = 5, labelColor: Color = Color.Unspecified, signed: Boolean = false,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = labelColor)
        StepBtn("−$big") { onChange((value - big).coerceIn(min, max)) }
        StepBtn("−1") { onChange((value - 1).coerceIn(min, max)) }
        Text(
            if (signed && value > 0) "+$value" else value.toString(),
            Modifier.width(44.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
        )
        StepBtn("+1") { onChange((value + 1).coerceIn(min, max)) }
        StepBtn("+$big") { onChange((value + big).coerceIn(min, max)) }
    }
}

/** Botones del tipo de arma, cada uno con su icono. */
@Composable
private fun TypeGrid(current: String, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        wTypes.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    val sel = t.first == current
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) cs.primaryContainer else cs.surfaceContainerHigh)
                            .clickable { onPick(t.first) }
                            .padding(vertical = 10.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        DbIcon(t.third, size = 36.dp, tint = if (sel) cs.onPrimaryContainer else cs.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tr(t.second, t.first), style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center, maxLines = 2,
                            color = if (sel) cs.onPrimaryContainer else cs.onSurface,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Selector de elemento o estado (el primero es "Ninguno"). */
@Composable
private fun ElementPicker(current: String, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        elemKeys.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    val sel = k == current
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) cs.primaryContainer else cs.surfaceContainerHigh)
                            .clickable { onPick(k) }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            elemLabel(k), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            color = if (sel) cs.onPrimaryContainer else cs.onSurface,
                        )
                    }
                }
            }
        }
    }
}

private val sharpNames get() = listOf(
    tr("Rojo", "Red"), tr("Naranja", "Orange"), tr("Amarillo", "Yellow"), tr("Verde", "Green"),
    tr("Azul", "Blue"), tr("Blanco", "White"), tr("Morado", "Purple"),
)
private val sharpTints = listOf(0xFFFF0000, 0xFFFF9800, 0xFFFFEB00, 0xFF00E000, 0xFF1E88E5, 0xFFFFFFFF, 0xFF9C27B0).map { Color(it) }

/** Máximo de puntos de filo en total: es lo que equivale a una barra llena en la ficha de armas. */
private const val SHARP_TOTAL = 70
private const val SHARP_EACH = 40

private fun sharpValues(s: String): IntArray {
    val g = s.trim().split(" ").firstOrNull { it.isNotEmpty() }?.split(".").orEmpty()
    return IntArray(7) { i -> g.getOrNull(i)?.toIntOrNull() ?: 0 }
}

private fun sharpText(v: IntArray): String = if (v.all { it == 0 }) "" else v.joinToString(".")

@Composable
private fun ConfirmDelete(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(tr("Se quitará también de los sets que la usan.", "It will also be removed from the sets that use it.")) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr("Eliminar", "Delete")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar", "Cancel")) } },
    )
}

// ---------- Lista de armas personalizadas ----------

@Composable
fun CustomWeaponsScreen(onBack: () -> Unit, onEdit: (Long) -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<CustomWeaponRow?>(null) }
    val scope = rememberCoroutineScope()
    val list = rememberQuery(ver) { UserDb.customWeapons() }
    Page(tr("Armas personalizadas", "Custom weapons"), false, onBack, showSearch = false) {
        if (list == null) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "create") {
                    ListRow(
                        tr("Crear arma personalizada", "Create custom weapon"),
                        onClick = { onEdit(0L) },
                        leading = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(6.dp)) },
                    )
                }
                items(list, key = { c -> c.id }) { c ->
                    val w = remember(c) { customWeaponOf(c) }
                    ListRow(
                        c.name, subtitle = customWeaponSummary(c), onClick = { onEdit(c.id) },
                        leading = { ItemIcon(w.ref, 36.dp) },
                        trailing = {
                            IconButton(onClick = { toDelete = c }) {
                                Icon(Icons.Filled.Delete, contentDescription = tr("Eliminar", "Delete"))
                            }
                        },
                    )
                }
                if (list.isEmpty()) item(key = "empty") {
                    Note(tr("Aún no has creado ninguna arma. Se usan en el Constructor de sets.", "You have not created any weapon yet. They are used in the Set Builder."))
                }
            }
        }
    }
    toDelete?.let { c ->
        ConfirmDelete(tr("¿Eliminar \"${c.name}\"?", "Delete \"${c.name}\"?"), { toDelete = null }) {
            toDelete = null
            scope.launch {
                withContext(Dispatchers.IO) { UserDb.deleteCustomWeapon(c.id) }
                ver++
            }
        }
    }
}

// ---------- Editor de arma ----------

/** [id] = 0 para crear. Si [setId] > 0 el arma nueva se equipa en ese set al guardar y se llama [onDoneForSet]. */
@Composable
fun CustomWeaponEditor(id: Long, setId: Long, onBack: () -> Unit, onDoneForSet: () -> Unit) {
    val loaded = rememberQuery(id) {
        UserDb.customWeapon(id) ?: CustomWeaponRow(0L, "", "Great Sword", 0, 0, "", 0, "", 0, "", 0)
    }
    Page(
        if (id > 0) tr("Editar arma", "Edit weapon") else tr("Nueva arma personalizada", "New custom weapon"),
        false, onBack, showSearch = false,
    ) {
        if (loaded == null) Loading() else WeaponForm(loaded, setId, onBack, onDoneForSet)
    }
}

@Composable
private fun WeaponForm(initial: CustomWeaponRow, setId: Long, onBack: () -> Unit, onDoneForSet: () -> Unit) {
    var w by remember { mutableStateOf(initial) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ranged = isRanged(w.wtype)
    val sharp = remember(w.sharp) { sharpValues(w.sharp) }
    val raw = remember(w.wtype, w.attack, w.affinity, w.sharp) {
        RawCalc.forSet(w.wtype, w.attack, w.affinity.toString(), w.sharp, SkillBonus(0, 0, false))
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "note") {
            Note(
                tr(
                    "Las reliquias del juego salen con valores aleatorios (ataque, elemento, filo, afinidad y ranuras). Aquí escribes cada valor tal como lo muestra tu arma.",
                    "Relics in the game roll random values (attack, element, sharpness, affinity and slots). Enter each value exactly as your weapon shows it.",
                ),
            )
        }
        item(key = "h_name") { Header(tr("Nombre", "Name")) }
        item(key = "name") {
            OutlinedTextField(
                value = w.name, onValueChange = { t -> w = w.copy(name = t.take(40)) },
                singleLine = true, placeholder = { Text(tr("Mi reliquia", "My relic")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        item(key = "h_type") { Header(tr("Tipo de arma", "Weapon type")) }
        item(key = "types") {
            TypeGrid(w.wtype) { t ->
                w = w.copy(
                    wtype = t,
                    sharp = if (isRanged(t)) "" else w.sharp,
                    element2 = if (t == "Dual Blades") w.element2 else "",
                    elem2Atk = if (t == "Dual Blades") w.elem2Atk else 0,
                )
            }
        }
        item(key = "h_stats") { Header(tr("Ataque y afinidad", "Attack and affinity")) }
        item(key = "attack") { NumField(tr("Ataque (el número que muestra el juego)", "Attack (the number the game shows)"), w.attack, 9999) { n -> w = w.copy(attack = n) } }
        item(key = "aff") {
            Stepper(tr("Afinidad %", "Affinity %"), w.affinity, -100, 100, { n -> w = w.copy(affinity = n) }, big = 10, signed = true)
        }
        if (raw != null) item(key = "raw") {
            StatRow {
                Stat(raw.pure.toString(), "Raw")
                Stat(raw.effective.toString(), tr("Raw efect.", "Eff. raw"))
            }
        }
        item(key = "h_elem") { Header(tr("Elemento o estado", "Element or status")) }
        item(key = "elem") { ElementPicker(w.element) { k -> w = w.copy(element = k, elemAtk = if (k.isEmpty()) 0 else w.elemAtk) } }
        if (w.element.isNotBlank()) item(key = "elemAtk") {
            NumField(tr("Valor de ${elemLabel(w.element)}", "${elemLabel(w.element)} value"), w.elemAtk, 9999) { n -> w = w.copy(elemAtk = n) }
        }
        if (w.wtype == "Dual Blades") {
            item(key = "h_elem2") { Header(tr("Segundo elemento (espadas dobles)", "Second element (dual blades)")) }
            item(key = "elem2") { ElementPicker(w.element2) { k -> w = w.copy(element2 = k, elem2Atk = if (k.isEmpty()) 0 else w.elem2Atk) } }
            if (w.element2.isNotBlank()) item(key = "elem2Atk") {
                NumField(tr("Valor de ${elemLabel(w.element2)}", "${elemLabel(w.element2)} value"), w.elem2Atk, 9999) { n -> w = w.copy(elem2Atk = n) }
            }
        }
        if (!ranged) {
            item(key = "h_sharp") { Header(tr("Filo", "Sharpness")) }
            item(key = "sharpBar") {
                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    SharpStack(w.sharp, Modifier.fillMaxWidth().height(14.dp))
                }
            }
            for (i in 0 until 7) {
                item(key = "sharp$i") {
                    Stepper(sharpNames[i], sharp[i], 0, SHARP_EACH, { n ->
                        val others = sharp.sum() - sharp[i]
                        val v = sharp.copyOf()
                        v[i] = n.coerceAtMost((SHARP_TOTAL - others).coerceAtLeast(0))
                        w = w.copy(sharp = sharpText(v))
                    }, big = 5, labelColor = sharpTints[i].takeIf { i != 5 } ?: Color.Unspecified)
                }
            }
            item(key = "sharpNote") {
                Note(tr("Máximo $SHARP_EACH por color y $SHARP_TOTAL en total (barra llena).", "Up to $SHARP_EACH per color and $SHARP_TOTAL in total (full bar)."))
            }
        }
        item(key = "h_slots") { Header(tr("Ranuras", "Slots")) }
        item(key = "slots") { SlotChoices(w.slots) { n -> w = w.copy(slots = n) } }
        item(key = "save") {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val newId = withContext(Dispatchers.IO) { UserDb.saveCustomWeapon(w) }
                            if (initial.id <= 0L && setId > 0L && newId > 0L) {
                                withContext(Dispatchers.IO) { UserDb.setAsbWeapon(setId, -newId) }
                                onDoneForSet()
                            } else {
                                onBack()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(tr("Guardar arma", "Save weapon")) }
                if (initial.id > 0L) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Eliminar arma", "Delete weapon"))
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDelete(tr("¿Eliminar \"${initial.name}\"?", "Delete \"${initial.name}\"?"), { confirmDelete = false }) {
            confirmDelete = false
            scope.launch {
                withContext(Dispatchers.IO) { UserDb.deleteCustomWeapon(initial.id) }
                onBack()
            }
        }
    }
}

// ---------- Lista de armaduras personalizadas ----------

@Composable
fun CustomArmorsScreen(onBack: () -> Unit, onEdit: (Long) -> Unit) {
    var ver by remember { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<CustomArmorRow?>(null) }
    val scope = rememberCoroutineScope()
    val list = rememberQuery(ver) { UserDb.customArmors() }
    val trees = rememberCached("AsbCharmTrees", Unit) { Repo.skillTrees() }
    val names = remember(trees) { trees?.toMap().orEmpty() }
    Page(tr("Armaduras personalizadas", "Custom armor"), false, onBack, showSearch = false) {
        if (list == null) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "create") {
                    ListRow(
                        tr("Crear armadura personalizada", "Create custom armor"),
                        onClick = { onEdit(0L) },
                        leading = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(6.dp)) },
                    )
                }
                items(list, key = { a -> a.id }) { a ->
                    val p = remember(a) { customArmorPiece(a) }
                    ListRow(
                        a.name,
                        subtitle = slotLabels[a.slot.coerceIn(0, 4)] + " · ${a.def}~${a.maxDef} · ${slotsText(a.slots)} " + customArmorSkillsLine(a, names),
                        onClick = { onEdit(a.id) },
                        leading = { ItemIcon(p.ref, 36.dp) },
                        trailing = {
                            IconButton(onClick = { toDelete = a }) {
                                Icon(Icons.Filled.Delete, contentDescription = tr("Eliminar", "Delete"))
                            }
                        },
                    )
                }
                if (list.isEmpty()) item(key = "empty") {
                    Note(tr("Aún no has creado ninguna armadura. Se usan en el Constructor de sets.", "You have not created any armor yet. They are used in the Set Builder."))
                }
            }
        }
    }
    toDelete?.let { a ->
        ConfirmDelete(tr("¿Eliminar \"${a.name}\"?", "Delete \"${a.name}\"?"), { toDelete = null }) {
            toDelete = null
            scope.launch {
                withContext(Dispatchers.IO) { UserDb.deleteCustomArmor(a.id) }
                ver++
            }
        }
    }
}

// ---------- Editor de armadura ----------

/** [id] = 0 para crear en el hueco [slotHint]. Si [setId] > 0 la pieza nueva se equipa en ese set al guardar. */
@Composable
fun CustomArmorEditor(id: Long, setId: Long, slotHint: Int, onBack: () -> Unit, onDoneForSet: () -> Unit) {
    val loaded = rememberQuery(id) {
        UserDb.customArmor(id) ?: CustomArmorRow(0L, "", slotHint.coerceIn(0, 4), 0, 0, 0, 0, 0, 0, 0, 0, 0L, 0, 0L, 0, 0L, 0)
    }
    val trees = rememberCached("AsbCharmTrees", Unit) { Repo.skillTrees() }
    Page(
        if (id > 0) tr("Editar armadura", "Edit armor") else tr("Nueva armadura personalizada", "New custom armor"),
        false, onBack, showSearch = false,
    ) {
        if (loaded == null) Loading() else ArmorForm(loaded, trees, setId, onBack, onDoneForSet)
    }
}

@Composable
private fun ArmorForm(
    initial: CustomArmorRow, trees: List<Pair<Long, String>>?, setId: Long, onBack: () -> Unit, onDoneForSet: () -> Unit,
) {
    var a by remember { mutableStateOf(initial) }
    var picking by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val names = remember(trees) { trees?.toMap().orEmpty() }
    val cs = MaterialTheme.colorScheme

    fun skillOf(n: Int): Pair<Long, Int> = when (n) {
        1 -> a.skill1 to a.pts1
        2 -> a.skill2 to a.pts2
        else -> a.skill3 to a.pts3
    }
    fun setSkill(n: Int, tree: Long, pts: Int) {
        a = when (n) {
            1 -> a.copy(skill1 = tree, pts1 = pts)
            2 -> a.copy(skill2 = tree, pts2 = pts)
            else -> a.copy(skill3 = tree, pts3 = pts)
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "note") {
            Note(
                tr(
                    "Las armaduras reliquia tienen estadísticas aleatorias que dependen del nivel del monstruo de la misión, y la wiki no publica sus valores. Aquí escribes los de tu pieza.",
                    "Relic armor has random stats that depend on the quest monster's level, and the wiki does not publish the values. Enter your piece's stats here.",
                ),
            )
        }
        item(key = "h_name") { Header(tr("Nombre", "Name")) }
        item(key = "name") {
            OutlinedTextField(
                value = a.name, onValueChange = { t -> a = a.copy(name = t.take(40)) },
                singleLine = true, placeholder = { Text(tr("Mi armadura reliquia", "My relic armor")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        item(key = "h_slot") { Header(tr("Pieza", "Piece")) }
        item(key = "slot") {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 5) {
                    val sel = a.slot == i
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) cs.primaryContainer else cs.surfaceContainerHigh)
                            .clickable { a = a.copy(slot = i) }.padding(vertical = 10.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        DbIcon("armor_" + slotKeys[i].lowercase(), size = 32.dp, tint = if (sel) cs.onPrimaryContainer else cs.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            slotLabels[i], style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            color = if (sel) cs.onPrimaryContainer else cs.onSurface,
                        )
                    }
                }
            }
        }
        item(key = "h_def") { Header(tr("Defensa", "Defense")) }
        item(key = "def") { NumField(tr("Defensa inicial", "Base defense"), a.def, 9999) { n -> a = a.copy(def = n) } }
        item(key = "maxdef") { NumField(tr("Defensa máxima", "Max defense"), a.maxDef, 9999) { n -> a = a.copy(maxDef = n) } }
        item(key = "h_res") { Header(tr("Resistencias", "Resistances")) }
        item(key = "r_fire") { Stepper(tr("Res. Fuego", "Fire res."), a.fire, -99, 99, { n -> a = a.copy(fire = n) }, signed = true) }
        item(key = "r_water") { Stepper(tr("Res. Agua", "Water res."), a.water, -99, 99, { n -> a = a.copy(water = n) }, signed = true) }
        item(key = "r_thunder") { Stepper(tr("Res. Trueno", "Thunder res."), a.thunder, -99, 99, { n -> a = a.copy(thunder = n) }, signed = true) }
        item(key = "r_ice") { Stepper(tr("Res. Hielo", "Ice res."), a.ice, -99, 99, { n -> a = a.copy(ice = n) }, signed = true) }
        item(key = "r_dragon") { Stepper(tr("Res. Dragón", "Dragon res."), a.dragon, -99, 99, { n -> a = a.copy(dragon = n) }, signed = true) }
        item(key = "h_slots") { Header(tr("Ranuras", "Slots")) }
        item(key = "slots") { SlotChoices(a.slots) { n -> a = a.copy(slots = n) } }
        for (n in 1..3) {
            item(key = "h_skill$n") { Header(tr("Habilidad $n", "Skill $n")) }
            item(key = "skill$n") {
                val (tree, _) = skillOf(n)
                val name = if (tree > 0) names[tree] else null
                ListRow(
                    name ?: tr("Elegir habilidad…", "Choose skill…"),
                    onClick = { picking = n },
                    trailing = {
                        if (name != null) {
                            IconButton(onClick = { setSkill(n, 0L, 0) }) {
                                Icon(Icons.Filled.Close, contentDescription = tr("Quitar habilidad", "Remove skill"))
                            }
                        }
                    },
                )
            }
            if (skillOf(n).first > 0) item(key = "pts$n") {
                PointsStepper(skillOf(n).second) { p -> setSkill(n, skillOf(n).first, p) }
            }
        }
        item(key = "save") {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val newId = withContext(Dispatchers.IO) { UserDb.saveCustomArmor(a) }
                            if (initial.id <= 0L && setId > 0L && newId > 0L) {
                                withContext(Dispatchers.IO) { UserDb.setAsbPiece(setId, a.slot, -newId) }
                                onDoneForSet()
                            } else {
                                onBack()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(tr("Guardar armadura", "Save armor")) }
                if (initial.id > 0L) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Eliminar armadura", "Delete armor"))
                    }
                }
            }
        }
    }
    if (picking != 0) {
        val which = picking
        SkillPickDialog(trees, onDismiss = { picking = 0 }) { treeId ->
            picking = 0
            val cur = skillOf(which)
            // Habilidad nueva: se empieza con 10 puntos (el primer nivel de casi todas) y se ajusta con − / +.
            setSkill(which, treeId, if (cur.first == treeId) cur.second else 10)
        }
    }
    if (confirmDelete) {
        ConfirmDelete(tr("¿Eliminar \"${initial.name}\"?", "Delete \"${initial.name}\"?"), { confirmDelete = false }) {
            confirmDelete = false
            scope.launch {
                withContext(Dispatchers.IO) { UserDb.deleteCustomArmor(initial.id) }
                onBack()
            }
        }
    }
}

// ---------- Pestaña "Personalizadas" de Reliquias ----------

@Composable
internal fun RelicCustomTab(onWeapons: () -> Unit, onArmors: () -> Unit) {
    val counts = rememberQuery(Unit) { UserDb.customWeapons().size to UserDb.customArmors().size }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "note") {
            Note(
                tr(
                    "Las reliquias del juego son aleatorias, así que aquí creas las tuyas con los valores que te salieron. Luego las eliges en el Constructor de sets.",
                    "Relics in the game are random, so create yours here with the values you rolled. Then pick them in the Set Builder.",
                ),
            )
        }
        item(key = "weapons") {
            ListRow(
                tr("Armas personalizadas", "Custom weapons"),
                subtitle = counts?.let { c -> tr("${c.first} creadas", "${c.first} created") },
                onClick = onWeapons,
                leading = { DbIcon("icon_great_sword", size = 36.dp, tint = MaterialTheme.colorScheme.onSurface) },
            )
        }
        item(key = "armors") {
            ListRow(
                tr("Armaduras personalizadas", "Custom armor"),
                subtitle = counts?.let { c -> tr("${c.second} creadas", "${c.second} created") },
                onClick = onArmors,
                leading = { DbIcon("armor_body", size = 36.dp, tint = MaterialTheme.colorScheme.onSurface) },
            )
        }
    }
}
