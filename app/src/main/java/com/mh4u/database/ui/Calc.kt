package com.mh4u.database.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.WeaponListEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Calculadora de daño: sección propia con dos pestañas (Calculadora / Comparar).
 * Usa los mismos componentes y mecanismos que el resto de la app: LazyColumn con claves, rememberCached,
 * IconCache para los iconos y cálculos puros (ver CalcEngine.kt). Los hitzones por monstruo llegarán en la 1.6;
 * por ahora la zona de golpe se escribe a mano (100 = sin reducción, sirve para comparar armas).
 */

// ---------- Tipos de arma y elementos ----------

private class TypeInfo(val id: Int, val db: String, val es: String, val en: String)

private val TYPES = listOf(
    TypeInfo(1, "Great Sword", "Gran Espada", "Great Sword"),
    TypeInfo(2, "Long Sword", "Espada Larga", "Long Sword"),
    TypeInfo(3, "Sword and Shield", "Espada y Escudo", "Sword and Shield"),
    TypeInfo(5, "Hammer", "Martillo", "Hammer"),
    TypeInfo(7, "Lance", "Lanza", "Lance"),
    TypeInfo(9, "Switch Axe", "Hacha Espada", "Switch Axe"),
)

private fun typeName(id: Int): String {
    val t = TYPES.firstOrNull { it.id == id } ?: return ""
    return tr(t.es, t.en)
}

private fun typeIdOf(db: String): Int = TYPES.firstOrNull { it.db == db }?.id ?: 1


/** Información elemental compacta para identificar cada arma directamente desde el selector. */
private fun calcElementName(db: String): String = when (db) {
    "Fire" -> tr("Fuego", "Fire")
    "Water" -> tr("Agua", "Water")
    "Ice" -> tr("Hielo", "Ice")
    "Thunder" -> tr("Rayo", "Thunder")
    "Dragon" -> tr("Dragón", "Dragon")
    "Poison" -> tr("Veneno", "Poison")
    "Paralysis" -> tr("Parálisis", "Paralysis")
    "Sleep" -> tr("Sueño", "Sleep")
    "Blastblight" -> tr("Explosión", "Blast")
    else -> db
}

private fun calcElementSummary(e: WeaponListEntry): String {
    val parts = ArrayList<String>(3)
    if (e.element.isNotBlank()) parts.add("${calcElementName(e.element)} ${e.elemAtk}")
    if (e.element2.isNotBlank()) parts.add("${calcElementName(e.element2)} ${e.elem2Atk}")
    if (e.awaken.isNotBlank()) parts.add("(${calcElementName(e.awaken)} ${e.awakenAtk})")
    return parts.ifEmpty { arrayListOf(tr("Sin elemento", "No element")) }.joinToString(" · ")
}

private class ElemInfo(val id: Int, val es: String, val en: String, val icon: String)

private val ELEMS = listOf(
    ElemInfo(0, "Ninguno", "None", ""),
    ElemInfo(1, "Fuego", "Fire", "element_fire"),
    ElemInfo(2, "Agua", "Water", "element_water"),
    ElemInfo(3, "Hielo", "Ice", "element_ice"),
    ElemInfo(4, "Rayo", "Thunder", "element_thunder"),
    ElemInfo(5, "Dragón", "Dragon", "element_dragon"),
)

private fun elemId(db: String): Int = when (db) {
    "Fire" -> 1
    "Water" -> 2
    "Ice" -> 3
    "Thunder" -> 4
    "Dragon" -> 5
    "Poison" -> 6
    "Paralysis" -> 7
    "Sleep" -> 8
    "Blastblight" -> 9
    else -> 0
}

private fun statusIcon(id: Int): String = when (id) {
    6 -> "status_poison"
    7 -> "status_paralysis"
    8 -> "status_sleep"
    9 -> "status_blastblight"
    else -> ""
}

private val SHARP_COLORS = listOf(
    Color(0xFFD32F2F), Color(0xFFEF6C00), Color(0xFFFBC02D), Color(0xFF7CB342),
    Color(0xFF1E88E5), Color(0xFFFFFFFF), Color(0xFFAB47BC),
)

private val SHARP_NAMES = listOf(
    "Rojo" to "Red", "Naranja" to "Orange", "Amarillo" to "Yellow", "Verde" to "Green",
    "Azul" to "Blue", "Blanco" to "White", "Morado" to "Purple",
)

private val MOD_ES = mapOf(
    "vo" to "Superar virus frenético", "ha" to "Arma pulida", "awk" to "Despertar", "shp" to "Afilado +1",
    "wex" to "Explotar debilidad", "pc" to "Amuleto de poder", "pt" to "Garra de poder", "dd" to "Demondroga",
    "mdd" to "Mega demondroga", "aupsk" to "Ataque ↑ (P) de cocina", "aupmk" to "Ataque ↑ (M) de cocina",
    "auplk" to "Ataque ↑ (G) de cocina", "ms" to "Semilla de fuerza", "mp" to "Píldora de fuerza",
    "es" to "Hongo excitante", "dh" to "Cuerno demoníaco", "aupxls" to "Ataque ↑ (XG)", "aupls" to "Ataque ↑ (G)",
    "aupms" to "Ataque ↑ (M)", "aupss" to "Ataque ↑ (P)", "adnss" to "Ataque ↓ (P)", "adnms" to "Ataque ↓ (M)",
    "adnls" to "Ataque ↓ (G)", "hb" to "Hoja afilada", "ad" to "Adrenalina +2", "fh" to "Heroísmo felyne",
    "wrao" to "Ira despierta", "auplhh" to "Canción: ataque ↑ (G)", "auplhhe" to "Canción: ataque ↑ (G) + eco",
    "aupshh" to "Canción: ataque ↑ (P)", "aupshhe" to "Canción: ataque ↑ (P) + eco", "eabs" to "Canción: elemento ↑",
    "eabse" to "Canción: elemento ↑ + eco", "fort2" to "Fortaleza +2", "fort1" to "Fortaleza +1",
    "chal2" to "Desafío +2", "chal1" to "Desafío +1", "pru" to "Prudencia", "pp" to "Rendimiento máximo",
    "lp2" to "Poder latente +2", "lp1" to "Poder latente +1", "cd" to "Desenvaine crítico", "ruth" to "Despiadado",
    "cgod" to "Dios del crítico", "crit3" to "Ojo crítico +3", "crit2" to "Ojo crítico +2", "crit1" to "Ojo crítico +1",
    "critn1" to "Ojo crítico -1", "critn2" to "Ojo crítico -2", "critn3" to "Ojo crítico -3", "amp" to "Amplificar",
    "arc" to "Arcana", "eau" to "Ataque elemental ↑", "ead" to "Ataque elemental ↓", "ec" to "Crítico elemental",
    "fatk3" to "Ataque de fuego +3", "fatk2" to "Ataque de fuego +2", "fatk1" to "Ataque de fuego +1",
    "fatkd" to "Ataque de fuego ↓", "watk3" to "Ataque de agua +3", "watk2" to "Ataque de agua +2",
    "watk1" to "Ataque de agua +1", "watkd" to "Ataque de agua ↓", "iatk3" to "Ataque de hielo +3",
    "iatk2" to "Ataque de hielo +2", "iatk1" to "Ataque de hielo +1", "iatkd" to "Ataque de hielo ↓",
    "tatk3" to "Ataque de rayo +3", "tatk2" to "Ataque de rayo +2", "tatk1" to "Ataque de rayo +1",
    "tatkd" to "Ataque de rayo ↓", "datk3" to "Ataque de dragón +3", "datk2" to "Ataque de dragón +2",
    "datk1" to "Ataque de dragón +1", "datkd" to "Ataque de dragón ↓",
)

private val GROUP_ES = mapOf(
    "Overcome Frenzy Virus" to "Virus frenético", "Honed Weapon" to "Arma pulida",
    "Weapon Skills" to "Habilidades de arma", "Items" to "Objetos", "Consumables" to "Consumibles",
    "Kitchen Skills" to "Habilidades de cocina", "Attack Skills" to "Habilidades de ataque",
    "Survivor Skills" to "Superviviente", "Spirit Skills" to "Espíritu", "Gloves Off Skills" to "Guantes fuera",
    "Expert Skills" to "Experto (afinidad)", "Fire Attack Skills" to "Ataque de fuego",
    "Water Attack Skills" to "Ataque de agua", "Ice Attack Skills" to "Ataque de hielo",
    "Thunder Attack Skills" to "Ataque de rayo", "Dragon Attack Skills" to "Ataque de dragón",
    "Elemental Attack Skills" to "Ataque elemental", "Combo Skills" to "Habilidades combinadas",
    "Misc. Skills" to "Otras habilidades", "Hunting Horn Buffs" to "Mejoras del Cuerno de Caza",
)

/** Texto corto de lo que hace la habilidad, calculado a partir de sus números. */
private fun modEffect(m: Mod): String {
    val parts = ArrayList<String>(3)
    if (m.dAdd != 0.0) parts.add(tr("ataque ", "attack ") + (if (m.dAdd > 0) "+" else "") + m.dAdd.toInt())
    if (m.dMul != 0.0) parts.add(tr("ataque ×", "attack ×") + String.format("%.2f", 1.0 + m.dMul))
    if (m.aff != 0) parts.add(tr("afinidad ", "affinity ") + (if (m.aff > 0) "+" else "") + m.aff + "%")
    if (m.eMul != 0.0 || m.eAdd != 0.0) {
        val which = if (m.eType in 1..5) tr(ELEMS[m.eType].es, ELEMS[m.eType].en).lowercase() else tr("elemento", "element")
        var s = which + " ×" + String.format("%.2f", 1.0 + m.eMul)
        if (m.eAdd != 0.0) s += " +" + m.eAdd.toInt()
        parts.add(s)
    }
    when (m.key) {
        "vo" -> parts.add(tr("afinidad +15%", "affinity +15%"))
        "wex" -> parts.add(tr("+5% en zonas débiles", "+5% on weak zones"))
        "awk" -> parts.add(tr("activa el elemento de Despertar", "enables the Awakening element"))
        "ec" -> parts.add(tr("el elemento también crítica", "element also crits"))
        "shp", "hb" -> parts.add(tr("filo +1", "sharpness +1"))
    }
    return parts.joinToString(" · ")
}

// ---------- Estado (persiste mientras la app esté abierta) ----------

/** Un arma elegida de la base: la entrada de la lista, su tipo (como está en la base) y su tipo de vial. */
internal class PickedWeapon(val entry: WeaponListEntry, val db: String, val phial: String)

/** Máximo de armas que se pueden comparar a la vez. */
private const val MAX_COMPARE = 10

internal object CalcStore {
    /** true = Automático (se elige un arma y sus datos se cargan solos); false = Manual (todo se escribe a mano). */
    var auto by mutableStateOf(true)
    var picked by mutableStateOf<PickedWeapon?>(null)
    var typeId by mutableIntStateOf(1)
    var weaponName by mutableStateOf("")
    var attack by mutableIntStateOf(1000)
    var affinity by mutableIntStateOf(0)
    var e1 by mutableIntStateOf(0)
    var e1a by mutableIntStateOf(0)
    var e2 by mutableIntStateOf(0)
    var e2a by mutableIntStateOf(0)
    var e3 by mutableIntStateOf(0)
    var e3a by mutableIntStateOf(0)
    var baseSharp by mutableIntStateOf(2)
    var plusSharp by mutableIntStateOf(2)
    var sharp by mutableIntStateOf(2)
    var mods by mutableStateOf(setOf<String>())
    var lsSpirit by mutableIntStateOf(0)
    var phialCount by mutableIntStateOf(1)
    var phialType by mutableStateOf("")
    var hitPhys by mutableIntStateOf(100)
    var hitElem by mutableIntStateOf(100)

    /** Comparativa: cuántas armas se comparan (2 a 10) y el arma elegida a mano en cada hueco. */
    var cmpCount by mutableIntStateOf(2)
    val cmpSlots = mutableStateListOf<PickedWeapon?>().apply { repeat(MAX_COMPARE) { add(null) } }

    fun input(): CalcInput {
        val elems = ArrayList<CElem>(3)
        if (e1 != 0) elems.add(CElem(e1, e1a, false))
        if (e2 != 0) elems.add(CElem(e2, e2a, false))
        if (e3 != 0) elems.add(CElem(e3, e3a, true))
        return CalcInput(
            typeId, if (auto) weaponName else "", attack, affinity, elems, sharp, mods, lsSpirit, phialCount, phialType, hitPhys, hitElem,
        )
    }

    /** Cambia de modalidad. Al volver a Automático se recarga el arma elegida (descarta lo escrito a mano). */
    fun switchMode(a: Boolean) {
        auto = a
        if (a) picked?.let { p -> apply(p) }
    }

    /** El filo sube un nivel con Afilado +1 o Hoja afilada. */
    fun updateSharp() {
        sharp = if ("shp" in mods || "hb" in mods) plusSharp else baseSharp
    }

    private fun topSharp(g: List<Int>?): Int? {
        if (g == null) return null
        var r = 0
        for (i in g.indices) if (g[i] > 0) r = i
        return r.coerceIn(0, 6)
    }

    private fun sharpOf(e: WeaponListEntry): Pair<Int, Int> {
        val groups = e.sharp.trim().split(" ").filter { it.isNotEmpty() }
            .map { g -> g.split(".").map { v -> v.toIntOrNull() ?: 0 } }
        val base = topSharp(groups.getOrNull(0)) ?: 2
        val plus = topSharp(groups.getOrNull(1)) ?: base
        return base to plus
    }

    private fun elemsOf(e: WeaponListEntry): List<CElem> {
        val out = ArrayList<CElem>(3)
        val a = elemId(e.element)
        val b = elemId(e.element2)
        val c = elemId(e.awaken)
        if (a != 0) out.add(CElem(a, e.elemAtk.toIntOrNull() ?: 0, false))
        if (b != 0) out.add(CElem(b, e.elem2Atk.toIntOrNull() ?: 0, false))
        if (c != 0) out.add(CElem(c, e.awakenAtk.toIntOrNull() ?: 0, true))
        return out
    }

    /** Carga un arma de la base en la calculadora (conserva las habilidades marcadas). */
    fun apply(p: PickedWeapon) {
        val e = p.entry
        picked = p
        typeId = typeIdOf(p.db)
        weaponName = e.ref.name
        attack = e.attack
        affinity = e.affinity.toIntOrNull() ?: 0
        val el = elemsOf(e)
        val x = el.filter { !it.awakenRequired }
        e1 = x.getOrNull(0)?.id ?: 0
        e1a = x.getOrNull(0)?.attack ?: 0
        e2 = x.getOrNull(1)?.id ?: 0
        e2a = x.getOrNull(1)?.attack ?: 0
        val aw = el.firstOrNull { it.awakenRequired }
        e3 = aw?.id ?: 0
        e3a = aw?.attack ?: 0
        val sp = sharpOf(e)
        baseSharp = sp.first
        plusSharp = sp.second
        phialType = p.phial
        updateSharp()
    }

    /** Entrada completa para la comparativa a partir de un arma, con las habilidades y zonas actuales. */
    fun inputFor(p: PickedWeapon): CalcInput {
        val e = p.entry
        val sp = sharpOf(e)
        val sharp = if ("shp" in mods || "hb" in mods) sp.second else sp.first
        return CalcInput(
            typeIdOf(p.db), e.ref.name, e.attack, e.affinity.toIntOrNull() ?: 0, elemsOf(e), sharp, mods,
            lsSpirit, phialCount, p.phial, hitPhys, hitElem,
        )
    }
}

// ---------- Pantalla ----------

@Composable
fun CalculatorScreen(onMenu: () -> Unit) {
    val appCtx = LocalContext.current.applicationContext
    val data = rememberCached("CalcData", Unit) { loadCalcData(appCtx) }
    var picker by remember { mutableIntStateOf(0) } // 0 cerrado, 1 cargar en la calculadora, 2 elegir para un hueco de la comparativa
    var slot by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    Page(
        tr("Calculadora de daño", "Damage calculator"), true, onMenu,
        listOf(tr("Calculadora", "Calculator"), tr("Comparar", "Compare")),
        showSearch = false,
    ) { tab ->
        if (data == null) {
            Loading()
        } else if (tab == 0) {
            CalcTab(data) { picker = 1 }
        } else {
            CompareTab(data) { i ->
                slot = i
                picker = 2
            }
        }
    }
    if (picker != 0) {
        WeaponPicker(
            onDismiss = { picker = 0 },
            onPick = { e, db ->
                val mode = picker
                val target = slot
                picker = 0
                scope.launch {
                    val phial = withContext(Dispatchers.IO) {
                        Repo2.weapon(e.ref.id)?.extra?.firstOrNull { p -> p.first == "phial" }?.second ?: ""
                    }
                    val p = PickedWeapon(e, db, phial)
                    if (mode == 1) {
                        CalcStore.apply(p)
                    } else if (target in 0 until MAX_COMPARE) {
                        CalcStore.cmpSlots[target] = p
                    }
                }
            },
        )
    }
}

// ---------- Piezas pequeñas ----------

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit, icon: String = "") {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) cs.primaryContainer else cs.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon.isNotEmpty()) {
            DbIcon(icon, size = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            color = if (selected) cs.onPrimaryContainer else cs.onSurface,
        )
    }
}

@Composable
private fun NumField(label: String, value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier, min: Int = -100, max: Int = 9999) {
    var text by remember { mutableStateOf(value.toString()) }
    // Si el valor cambia desde fuera (arma elegida), el texto se sincroniza.
    LaunchedEffect(value) {
        if (text.toIntOrNull() != value) text = value.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            val f = t.filter { c -> c.isDigit() || c == '-' }.take(5)
            text = f
            val n = f.toIntOrNull()
            if (n != null) onValue(n.coerceIn(min, max))
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun ElemSlot(
    label: String, id: Int, atk: Int, onId: (Int) -> Unit, onAtk: (Int) -> Unit, allowStatus: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ELEMS.forEach { e ->
                Chip(tr(e.es, e.en), id == e.id, { onId(e.id) }, e.icon)
            }
            if (allowStatus && id >= 6) {
                Chip(tr("Estado (sin daño)", "Status (no damage)"), true, { }, statusIcon(id))
            }
        }
        if (id != 0) NumField(tr("Valor del elemento", "Element value"), atk, onAtk, Modifier.fillMaxWidth(), 0, 9999)
    }
}

@Composable
private fun ModRow(m: Mod, on: Boolean, onToggle: () -> Unit) {
    val effect = remember(m.key) { modEffect(m) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = on, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(tr(MOD_ES[m.key] ?: m.nameEn, m.nameEn), style = MaterialTheme.typography.bodyLarge)
            if (effect.isNotEmpty()) {
                Text(effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------- Pestaña Calculadora ----------

/** Elementos del arma en una línea: "Fuego 24 · (Hielo 20)" (entre paréntesis el de Despertar). */
private fun elemLine(inp: CalcInput): String {
    if (inp.elems.isEmpty()) return tr("Sin elemento", "No element")
    return inp.elems.joinToString(" · ") { e ->
        val n = ELEMS.firstOrNull { x -> x.id == e.id }?.let { x -> tr(x.es, x.en) } ?: tr("Estado", "Status")
        if (e.awakenRequired) "($n ${e.attack})" else "$n ${e.attack}"
    }
}

@Composable
private fun SummaryCard(
    inp: CalcInput, eff: Effective, rawPure: Int, rawEff: Int, auto: Boolean, onPick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainer).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (auto && inp.label.isNotBlank()) inp.label else tr("Arma manual", "Manual weapon"),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    typeName(inp.typeId) + " · " + tr("ATQ ", "ATK ") + inp.attack,
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
            if (auto) {
                Button(onClick = onPick) { Text(tr("Cambiar arma", "Change weapon")) }
            }
        }
        StatRow {
            Stat(rawPure.toString(), tr("Raw puro", "Pure raw"))
            Stat(rawEff.toString(), tr("Raw efectivo", "Effective raw"), cs.primary)
            Stat(eff.total.toString(), tr("Daño real", "Real damage"))
            Stat(eff.affinity.toString() + "%", tr("Afinidad", "Affinity"))
        }
        Text(
            tr("Físico ", "Physical ") + eff.phys + " · " + tr("Elemento ", "Element ") + eff.elem,
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun ModeChips() {
    val st = CalcStore
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(tr("Automático", "Automatic"), st.auto, { st.switchMode(true) })
            Chip(tr("Manual", "Manual"), !st.auto, { st.switchMode(false) })
        }
        Text(
            if (st.auto) {
                tr(
                    "Elige un arma: su ataque, afinidad, elementos y filo se cargan solos. Tú pones las habilidades y los objetos.",
                    "Pick a weapon: its attack, affinity, elements and sharpness load automatically. You set the skills and items.",
                )
            } else {
                tr(
                    "No se elige arma: escribes el ataque, la afinidad y los elementos. Las habilidades y los objetos funcionan igual.",
                    "No weapon is picked: you type the attack, affinity and elements. Skills and items work the same way.",
                )
            },
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CalcTab(data: CalcData, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val st = CalcStore
    val auto = st.auto

    // Automático sin arma elegida: solo se pide el arma (con números de relleno no se mediría nada).
    if (auto && st.picked == null) {
        Column(Modifier.fillMaxSize()) {
            ModeChips()
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    tr("Aún no has elegido ningún arma.", "No weapon picked yet."),
                    style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant,
                )
                Button(onClick = onPick, modifier = Modifier.padding(top = 12.dp)) { Text(tr("Elegir arma", "Pick weapon")) }
            }
        }
        return
    }

    val inp = st.input()
    val eff = calcEffective(data, inp)
    val rawPure = calcRawPure(data, inp)
    val rawEff = calcRawEffective(data, inp)
    val moves = calcMoves(data, inp)
    val maxTotal = (moves.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)

    Column(Modifier.fillMaxSize()) {
        ModeChips()
        SummaryCard(inp, eff, rawPure, rawEff, auto, onPick)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "h_weapon") { Header(tr("Arma", "Weapon")) }
            if (auto) {
                // Datos del arma elegida: solo lectura.
                item(key = "autostats") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            tr("Ataque ", "Attack ") + inp.attack + " · " + tr("Afinidad ", "Affinity ") + inp.affinity + "%",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(elemLine(inp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                }
            } else {
                item(key = "types") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TYPES.forEach { t -> Chip(tr(t.es, t.en), st.typeId == t.id, { st.typeId = t.id }) }
                    }
                }
                item(key = "stats") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumField(tr("Ataque", "Attack"), st.attack, { v -> st.attack = v }, Modifier.weight(1f), 0, 9999)
                        NumField(tr("Afinidad %", "Affinity %"), st.affinity, { v -> st.affinity = v }, Modifier.weight(1f), -100, 100)
                    }
                }
            }
            item(key = "sharp") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        tr("Filo: ", "Sharpness: ") + tr(SHARP_NAMES[st.sharp].first, SHARP_NAMES[st.sharp].second),
                        style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant,
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SHARP_COLORS.forEachIndexed { i, c ->
                            val sel = st.sharp == i
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(c)
                                    .border(if (sel) 3.dp else 1.dp, if (sel) cs.primary else cs.outline, CircleShape)
                                    .clickable { st.sharp = i },
                            )
                        }
                    }
                }
            }
            if (st.typeId == 2) {
                item(key = "spirit") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(tr("Nivel de espíritu", "Spirit level"), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (n in 0..3) Chip(n.toString(), st.lsSpirit == n, { st.lsSpirit = n })
                        }
                    }
                }
            }
            if (st.typeId == 9 || st.typeId == 10) {
                item(key = "phial") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        // El tipo de vial solo se elige en Manual; en Automático viene del arma.
                        if (!auto) {
                            Text(tr("Vial", "Phial"), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (st.typeId == 9) {
                                    Chip(tr("Poder", "Power"), st.phialType == "Power", { st.phialType = "Power" })
                                    Chip(tr("Elemento", "Element"), st.phialType == "Element", { st.phialType = "Element" })
                                    Chip(tr("Otro", "Other"), st.phialType != "Power" && st.phialType != "Element", { st.phialType = "Other" })
                                } else {
                                    Chip(tr("Impacto", "Impact"), st.phialType == "Impact", { st.phialType = "Impact" })
                                    Chip(tr("Elemento", "Element"), st.phialType == "Element", { st.phialType = "Element" })
                                }
                            }
                        }
                        if (st.typeId == 10) {
                            Text(
                                tr("Viales cargados", "Charged phials"),
                                modifier = Modifier.padding(top = if (auto) 0.dp else 10.dp),
                                style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant,
                            )
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (n in 1..5) Chip(n.toString(), st.phialCount == n, { st.phialCount = n })
                            }
                        }
                    }
                }
            }

            if (!auto) {
                item(key = "h_elem") { Header(tr("Elementos", "Elements")) }
                item(key = "e1") { ElemSlot(tr("Elemento", "Element"), st.e1, st.e1a, { v -> st.e1 = v }, { v -> st.e1a = v }) }
                item(key = "e2") { ElemSlot(tr("Segundo elemento (espadas dobles)", "Second element (dual blades)"), st.e2, st.e2a, { v -> st.e2 = v }, { v -> st.e2a = v }) }
                item(key = "e3") { ElemSlot(tr("Elemento de Despertar", "Awakening element"), st.e3, st.e3a, { v -> st.e3 = v }, { v -> st.e3a = v }) }
            }

            item(key = "h_hit") { Header(tr("Zona de golpe del monstruo", "Monster hit zone")) }
            item(key = "hit") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumField(tr("Física %", "Physical %"), st.hitPhys, { v -> st.hitPhys = v }, Modifier.weight(1f), 0, 300)
                        NumField(tr("Elemental %", "Elemental %"), st.hitElem, { v -> st.hitElem = v }, Modifier.weight(1f), 0, 300)
                    }
                    Text(
                        tr(
                            "100 = sin reducción (sirve para comparar armas). En la versión 1.6 se podrá elegir la parte de un monstruo y rellenar esto solo.",
                            "100 = no reduction (good for comparing weapons). Version 1.6 will let you pick a monster part and fill this in automatically.",
                        ),
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }

            item(key = "h_mods") { Header(tr("Habilidades y objetos", "Skills and items")) }
            item(key = "n_mods") {
                Note(
                    tr(
                        "Las que comparten grupo no se acumulan: al activar una se apaga la otra.",
                        "Skills in the same group do not stack: turning one on turns the other off.",
                    ),
                )
            }
            data.groups.forEach { g ->
                item(key = "g_" + g.title) { Group(tr(GROUP_ES[g.title] ?: g.title, g.title)) }
                items(g.keys, key = { k -> "m_$k" }) { k ->
                    val m = data.mods[k]
                    if (m != null) {
                        ModRow(m, k in st.mods) {
                            st.mods = toggleMod(data, st.mods, k)
                            st.updateSharp()
                        }
                    }
                }
            }

            item(key = "h_moves") { Header(tr("Daño por movimiento", "Damage per move")) }
            item(key = "n_moves") {
                Note(
                    tr(
                        "Los nombres de los movimientos se muestran como en la calculadora original. El color marca el más fuerte.",
                        "Move names are shown as in the original calculator. The color marks the strongest.",
                    ),
                )
            }
            item(key = "moves_head") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(tr("Movimiento", "Move"), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    Text("VM", Modifier.width(44.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    Text(tr("Fís.", "Phys."), Modifier.width(48.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    Text(tr("Elem.", "Elem."), Modifier.width(48.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    Text("Total", Modifier.width(56.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
            itemsIndexed(moves, key = { i, _ -> "mv_${st.typeId}_$i" }) { _, r ->
                val heat = cs.primary.copy(alpha = 0.05f + 0.30f * (r.total.toFloat() / maxTotal))
                Row(
                    Modifier.fillMaxWidth().background(heat).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(r.mv.toString(), Modifier.width(44.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                    Text(r.phys.toString(), Modifier.width(48.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                    Text(r.elem.toString(), Modifier.width(48.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                    Text(r.total.toString(), Modifier.width(56.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
            item(key = "credit") {
                Note(
                    tr(
                        "Fórmulas y valores de movimiento: The Calculating Palico y MH4U Effective Power Calculator (MIT). Arcos y ballestas no están incluidos.",
                        "Formulas and motion values: The Calculating Palico and MH4U Effective Power Calculator (MIT). Bows and bowguns are not included.",
                    ),
                )
            }
        }
    }
}

// ---------- Pestaña Comparar ----------

/** Resultado de un hueco de la comparativa ya calculado (null si el hueco está vacío). */
private class SlotResult(val picked: PickedWeapon, val input: CalcInput, val eff: Effective, val rawPure: Int, val rawEff: Int)

@Composable
private fun CompareTab(data: CalcData, onPickSlot: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val st = CalcStore
    val n = st.cmpCount.coerceIn(2, MAX_COMPARE)
    // Cada hueco se calcula con las habilidades, el filo y las zonas de golpe actuales de la pestaña Calculadora.
    val results = (0 until n).map { i ->
        st.cmpSlots[i]?.let { p ->
            val inp = st.inputFor(p)
            SlotResult(p, inp, calcEffective(data, inp), calcRawPure(data, inp), calcRawEffective(data, inp))
        }
    }
    val best = (results.maxOfOrNull { r -> r?.eff?.total ?: 0 } ?: 1).coerceAtLeast(1)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "count") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Armas a comparar", "Weapons to compare"), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { if (n > 2) st.cmpCount = n - 1 }, enabled = n > 2) {
                    Icon(Icons.Filled.Remove, contentDescription = tr("Menos", "Fewer"))
                }
                Text(n.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = { if (n < MAX_COMPARE) st.cmpCount = n + 1 }, enabled = n < MAX_COMPARE) {
                    Icon(Icons.Filled.Add, contentDescription = tr("Más", "More"))
                }
            }
        }
        item(key = "note") {
            Note(
                tr(
                    "Toca cada hueco para elegir su arma (máximo $MAX_COMPARE). Se compara el daño real por golpe (VM 100) con las habilidades, el filo y las zonas de golpe de la pestaña Calculadora.",
                    "Tap each slot to pick its weapon (up to $MAX_COMPARE). Real damage per hit (MV 100) is compared using the skills, sharpness and hit zones from the Calculator tab.",
                ),
            )
        }
        items(n, key = { i -> "slot$i" }) { i ->
            val r = results[i]
            Column(
                Modifier.fillMaxWidth().clickable { onPickSlot(i) }.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium, color = cs.primary)
                    Column(Modifier.weight(1f)) {
                        if (r == null) {
                            Text(tr("Toca para elegir un arma", "Tap to pick a weapon"), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
                        } else {
                            Text(r.input.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                typeName(r.input.typeId) + " · " + tr("ATQ ", "ATK ") + r.input.attack + " · Raw " + r.rawPure +
                                    " · " + tr("Efect. ", "Eff. ") + r.rawEff,
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    if (r != null) {
                        Text(r.eff.total.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { st.cmpSlots[i] = null }) {
                            Icon(Icons.Filled.Delete, contentDescription = tr("Quitar", "Remove"))
                        }
                    }
                }
                if (r != null) {
                    val frac = r.eff.total.toFloat() / best
                    Box(
                        Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(cs.surfaceContainerHigh),
                    ) {
                        Box(Modifier.fillMaxWidth(frac.coerceIn(0.02f, 1f)).height(10.dp).background(cs.primary))
                    }
                    // Puesto entre las armas ya elegidas (1 = la que más daño real hace).
                    val rank = 1 + results.count { o -> o != null && o.eff.total > r.eff.total }
                    Text(
                        tr("Puesto ", "Rank ") + rank + " · " + tr("Físico ", "Physical ") + r.eff.phys + " · " +
                            tr("Elemento ", "Element ") + r.eff.elem + " · " + (r.eff.total * 100 / best) + "%",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "clear") {
            TextButton(
                onClick = { for (i in 0 until MAX_COMPARE) st.cmpSlots[i] = null },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(tr("Vaciar comparativa", "Clear comparison"))
            }
        }
    }
}

// ---------- Selector de arma ----------

@Composable
private fun WeaponPicker(onDismiss: () -> Unit, onPick: (WeaponListEntry, String) -> Unit) {
    var typeId by remember { mutableIntStateOf(CalcStore.typeId) }
    var query by remember { mutableStateOf("") }
    val db = TYPES.first { it.id == typeId }.db
    val list = rememberCached("CalcW", db) { Repo2.weaponListOfType(db) }
    val shown = remember(list, query) {
        if (list == null) null else if (query.isBlank()) list else list.filter { e -> e.ref.name.contains(query, ignoreCase = true) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 24.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Text(
                    tr("Elegir arma", "Pick a weapon"),
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TYPES.forEach { t -> Chip(tr(t.es, t.en), t.id == typeId, { typeId = t.id }) }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(tr("Buscar", "Search")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                if (shown == null) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { Loading() }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(shown, key = { e -> e.ref.id }) { e ->
                            ListRow(
                                e.ref.name,
                                subtitle = tr("ATQ ", "ATK ") + e.attack + " · " + tr("Afinidad ", "Affinity ") + (e.affinity.ifBlank { "0" }) + "% · " + calcElementSummary(e),
                                onClick = { onPick(e, db) },
                                leading = { ItemIcon(e.ref, 36.dp) },
                            )
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(8.dp)) {
                    Text(tr("Cerrar", "Close"))
                }
            }
        }
    }
}
