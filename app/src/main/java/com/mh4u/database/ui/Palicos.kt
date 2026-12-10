package com.mh4u.database.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.Comp
import com.mh4u.database.data.NO_DATA
import com.mh4u.database.data.PalicoArmor
import com.mh4u.database.data.PalicoScope
import com.mh4u.database.data.PalicoWeapon
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo3

// Colores de filo: 0 rojo, 1 naranja, 2 amarillo, 3 verde, 4 azul, 5 blanco, 6 morado.
private val sharpPalette = listOf(0xFFFF0000, 0xFFFF8000, 0xFFFFFF00, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF, 0xFFC000FF).map { Color(it) }

@Composable
private fun FelyneSharp(code: Int, modifier: Modifier = Modifier) {
    Box(modifier.border(2.dp, Color.Black).background(sharpPalette.getOrElse(code) { Color.Gray }))
}

/** 0/1/2 valores conocidos; cualquier otro (-1) = no disponible. Nunca se presenta un dato ausente como "Equilibrada". */
private fun balanceLabel(b: Int) = when (b) {
    0 -> tr("Equilibrada", "Balanced")
    1 -> tr("Cuerpo a cuerpo+", "Melee+")
    2 -> tr("Bumerán+", "Boomerang+")
    else -> tr("No disponible", "Not available")
}

private fun recipeName(t: String) = when (t) {
    "Create" -> tr("Crear", "Create")
    "Create A" -> tr("Crear A", "Create A")
    "Create B" -> tr("Crear B", "Create B")
    "Improve" -> tr("Mejorar", "Improve")
    else -> t
}

private fun atkText(v: Int) = if (v < 0) "–" else v.toString()
private fun affText(v: Int) = if (v == NO_DATA) "–" else "$v%"
private fun resText(v: Int) = if (v == NO_DATA) "–" else v.toString()

private fun elementName(e: String) = when (e) {
    "fire" -> tr("Fuego", "Fire")
    "water" -> tr("Agua", "Water")
    "thunder" -> tr("Rayo", "Thunder")
    "ice" -> tr("Hielo", "Ice")
    "dragon" -> tr("Dragón", "Dragon")
    "poison" -> tr("Veneno", "Poison")
    "paralysis" -> tr("Parálisis", "Paralysis")
    "sleep" -> tr("Sueño", "Sleep")
    "blast" -> tr("Explosión", "Blast")
    else -> ""
}

private fun biasName(b: String) = when (b) {
    "Balanced" -> tr("Equilibrado", "Balanced")
    "Large First" -> tr("Grandes primero", "Large first")
    "Large Only" -> tr("Solo grandes", "Large only")
    "Small First" -> tr("Pequeños primero", "Small first")
    "Small Only" -> tr("Solo pequeños", "Small only")
    else -> b
}

/** Texto corto del estado de verificación de los datos; null si no hace falta mostrar nada. */
private fun statusLabel(s: String): String? = when {
    s == "mh4g_database_recovered" -> tr("Estadísticas y materiales leídos de la base de datos de MH4G", "Stats and materials read from the MH4G database")
    s.startsWith("verified_gamecap") -> tr("Estadísticas de MH4G cruzadas por nombre (Game-Cap)", "MH4G stats matched by name (Game-Cap)")
    s == "verified_mh4u_secondary_source" -> tr("Estadísticas MH4U de fuente secundaria", "MH4U stats from a secondary source")
    s == "source_conflict_type" -> tr("Las fuentes no coinciden: tipo de arma sin resolver", "Sources disagree: weapon type unresolved")
    s == "source_conflict_ranged_attack" -> tr("Las fuentes no coinciden: ataque a distancia sin resolver", "Sources disagree: ranged attack unresolved")
    s.startsWith("partial_mh4u") -> tr("Datos MH4U parciales", "Partial MH4U data")
    s.startsWith("pending") -> tr("Estadísticas pendientes", "Stats pending")
    s == "transcribed_from_rank_table" -> tr("Fuente japonesa MH4G; presencia en MH4U occidental sin confirmar", "MH4G Japanese source; presence in western MH4U unconfirmed")
    s.startsWith("candidate_name") || s.startsWith("unmatched") || s == "legacy_unverified" ->
        tr("Datos antiguos de la app; versión del juego sin verificar", "Legacy app data; game version unverified")
    else -> null
}

private fun scopeTitle(scope: String) = when (scope) {
    PalicoScope.WESTERN -> tr("MH4U (catálogo occidental)", "MH4U (western catalog)")
    PalicoScope.JAPANESE -> tr("Solo en MH4G (Japón/Corea; no confirmado en MH4U occidental)", "MH4G only (Japan/Korea; unconfirmed in western MH4U)")
    else -> tr("Datos antiguos de la app (versión sin verificar)", "Legacy app data (version unverified)")
}

/** Rareza desconocida (0) al final de su grupo. */
private fun rarityKey(r: Int) = if (r <= 0) 99 else r

// ---------- Pantalla principal: pestañas Armas / Armaduras ----------
@Composable
fun PalicosScreen(onMenu: () -> Unit, onWeapon: (Long) -> Unit, onArmor: (Long) -> Unit) {
    Page(
        tr("Camaradas", "Palicos"), true, onMenu,
        tabs = listOf(tr("Armas", "Weapons"), tr("Armaduras", "Armor")),
        tabIcons = listOf("", ""),
    ) { tab ->
        if (tab == 0) PalicoWeaponList(onWeapon) else PalicoArmorList(onArmor)
    }
}

@Composable
private fun AtkLine(label: String, atk: Int, aff: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label + ":", Modifier.width(112.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(atkText(atk), style = MaterialTheme.typography.bodyMedium)
        if (aff != 0 && aff != NO_DATA) {
            Spacer(Modifier.width(16.dp))
            Text("$aff%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PalicoWeaponList(onOpen: (Long) -> Unit) {
    val list = rememberCached("Palico1", Unit) { Repo3.palicoWeapons() }
    if (list == null) {
        Loading()
        return
    }
    if (list.isEmpty()) {
        Empty()
        return
    }
    // Agrupar y ordenar una sola vez por lista cargada (no en cada recomposición).
    val groups = remember(list) {
        list.groupBy { w -> w.scope }.entries
            .sortedBy { e -> PalicoScope.rank(e.key) }
            .map { e -> e.key to e.value.sortedWith(compareBy<PalicoWeapon>({ w -> rarityKey(w.ref.rarity) }, { w -> w.ref.name })) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (scope, rows) ->
            item(key = "g_$scope") { Header(scopeTitle(scope)) }
            items(rows, key = { w -> w.ref.id }) { w -> PalicoWeaponRow(w, onOpen) }
        }
    }
}

@Composable
private fun PalicoWeaponRow(w: PalicoWeapon, onOpen: (Long) -> Unit) {
    Column(Modifier.clickable { onOpen(w.ref.id) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(w.ref, 36.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(w.ref.name, style = MaterialTheme.typography.bodyLarge)
                if (w.melee >= 0 || w.ranged >= 0) {
                    AtkLine(tr("Cuerpo a cuerpo", "Melee"), w.melee, w.affMelee)
                    AtkLine(tr("A distancia", "Ranged"), w.ranged, w.affRanged)
                } else if (w.attackGeneric >= 0) {
                    AtkLine(tr("Ataque", "Attack"), w.attackGeneric, w.affMelee)
                } else {
                    Text(tr("Estadísticas pendientes", "Stats pending"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (w.element.isNotEmpty()) {
                    val v = if (w.elementValue >= 0) w.elementValue.toString() else "?"
                    Text("${elementName(w.element)} $v", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (w.sharp >= 0 || w.balance >= 0) {
                Column(horizontalAlignment = Alignment.End) {
                    if (w.sharp >= 0) {
                        FelyneSharp(w.sharp, Modifier.width(96.dp).height(14.dp))
                        Spacer(Modifier.height(6.dp))
                    }
                    if (w.balance >= 0) {
                        Text(balanceLabel(w.balance), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Un set de camarada: casco + armadura corporal. La base no los enlaza, así que se emparejan por rareza y resistencias idénticas. */
private class PSet(val id: Long, val head: PalicoArmor?, val body: PalicoArmor?) {
    val pieces: List<PalicoArmor> get() = listOfNotNull(head, body)
    val main: PalicoArmor get() = (head ?: body)!!
    fun defLine(): String {
        val known = pieces.filter { p -> p.defense != NO_DATA }
        return if (known.isEmpty()) tr("Estadísticas pendientes", "Stats pending") else tr("Defensa ", "Defense ") + known.sumOf { p -> p.defense }
    }
}

private class PBucket(val key: String, val title: String, val sub: String, val sets: List<PSet>)

/** Casco y cuerpo con las mismas resistencias se emparejan en el orden de la base (los datos vienen ordenados por id). */
private fun pairSets(list: List<PalicoArmor>): List<PSet> {
    val bodies = list.filter { a -> a.sub != "Head" }
    val used = HashSet<Long>()
    val out = ArrayList<PSet>()
    for (h in list.filter { a -> a.sub == "Head" }) {
        val b = bodies.firstOrNull { x -> x.ref.id !in used && x.res == h.res }
        if (b != null) used.add(b.ref.id)
        out.add(PSet(h.ref.id, h, b))
    }
    for (b in bodies) if (b.ref.id !in used) out.add(PSet(b.ref.id, null, b))
    return out
}

private fun palicoBuckets(list: List<PalicoArmor>): List<PBucket> = buildList {
    list.filter { a -> a.scope == PalicoScope.WESTERN }
        .groupBy { a -> rarityKey(a.ref.rarity) }.toSortedMap()
        .forEach { (r, items) ->
            val unknown = r == 99
            add(
                PBucket(
                    "w$r",
                    if (unknown) tr("Rareza desconocida", "Unknown rarity") else tr("Rareza ", "Rarity ") + r,
                    if (unknown) "" else rankOfRarity(r),
                    pairSets(items),
                ),
            )
        }
    val other = list.filter { a -> a.scope != PalicoScope.WESTERN }
    if (other.isNotEmpty()) add(PBucket("other", scopeTitle(PalicoScope.JAPANESE), "", pairSets(other)))
}

@Composable
private fun PalicoArmorList(onOpen: (Long) -> Unit) {
    val list = rememberCached("Palico4", Unit) { Repo3.palicoArmors() }
    if (list == null) {
        Loading()
        return
    }
    if (list.isEmpty()) {
        Empty()
        return
    }
    // Se agrupa una sola vez por lista cargada; un solo LazyColumn plano (solo se componen las filas visibles).
    val buckets = remember(list) { palicoBuckets(list) }
    var expanded by rememberSaveable { mutableStateOf("") }
    var openSets by rememberSaveable { mutableStateOf(listOf<Long>()) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        buckets.forEach { b ->
            val isOpen = expanded == b.key
            item(key = "h_${b.key}") { PalicoBucketHeader(b.title, b.sub, isOpen) { expanded = if (isOpen) "" else b.key } }
            if (isOpen) {
                items(b.sets, key = { s -> "s${s.id}" }) { s ->
                    val open = s.id in openSets
                    PalicoSetCard(s, open, { openSets = if (open) openSets - s.id else openSets + s.id }, onOpen)
                }
            }
        }
    }
}

@Composable
private fun PalicoBucketHeader(title: String, sub: String, isOpen: Boolean, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (isOpen) cs.secondaryContainer else cs.surfaceContainerHigh)
            .clickable(onClick = onToggle).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (isOpen) cs.onSecondaryContainer else cs.onSurface)
        if (sub.isNotEmpty()) {
            Text(sub, color = if (isOpen) cs.onSecondaryContainer else cs.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
        }
        ExpandChevron(isOpen)
    }
}

@Composable
private fun PalicoSetCard(s: PSet, open: Boolean, onToggle: () -> Unit, onOpen: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)) {
        Row(
            Modifier.fillMaxWidth().background(if (open) cs.surfaceContainerHighest else Color.Transparent)
                .clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBox(48.dp) { ItemIcon(s.main.ref, 36.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.main.ref.name, style = MaterialTheme.typography.bodyLarge)
                Text(s.defLine(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            ExpandChevron(open)
        }
        AnimatedVisibility(visible = open) {
            Column(Modifier.fillMaxWidth()) {
                s.pieces.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(p.ref.id) }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBox(40.dp) { ItemIcon(p.ref, 30.dp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.ref.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (p.sub == "Head") tr("Casco", "Helmet") else tr("Armadura", "Armor"),
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                        }
                        Text(resText(p.defense), color = cs.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

// ---------- Detalle de arma ----------
@Composable
fun PalicoWeaponDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    val w = rememberCached("Palico2", id) { Repo3.palicoWeapon(id) }
    val comps = rememberCached("Palico3", id) { Repo.components(id) }
    val defs = if (w == null || comps == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Detalle", "Detail")) { PalicoWeaponInfo(w) })
        if (comps.isNotEmpty()) add(TabDef(tr("Componentes", "Components")) { PalicoComponents(comps, onItem) })
    }
    TabbedPage(tr("Camaradas", "Palicos"), onBack, defs)
}

@Composable
private fun Field(label: String, value: String? = null, content: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        if (value != null) Text(value, style = MaterialTheme.typography.titleLarge)
        content?.invoke()
    }
}

@Composable
private fun StatLine(label: String, a: String, b: String, c: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf(a, b, c).forEach { v ->
            Text(v, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PalicoWeaponInfo(w: PalicoWeapon) {
    val elemLabel = if (w.element.isEmpty()) tr("Ninguno", "None") else elementName(w.element)
    val elemValue = when {
        w.element.isEmpty() -> "0"
        w.elementValue >= 0 -> w.elementValue.toString()
        else -> "?"
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { Text(w.ref.name, Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.headlineMedium) }
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                if (w.melee < 0 && w.ranged < 0 && w.attackGeneric >= 0) {
                    // La fuente da un único ataque sin separar cuerpo a cuerpo / distancia: no se inventa el reparto.
                    StatLine(tr("Ataque (sin dividir)", "Attack (not split)"), w.attackGeneric.toString(), elemValue, affText(w.affMelee))
                } else {
                    StatLine(tr("Cuerpo a cuerpo", "Melee"), atkText(w.melee), elemValue, affText(w.affMelee))
                    Spacer(Modifier.height(8.dp))
                    StatLine(tr("A distancia", "Ranged"), atkText(w.ranged), elemValue, affText(w.affRanged))
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Spacer(Modifier.weight(1.3f))
                    listOf(tr("Ataque", "Attack"), elemLabel, tr("Afinidad", "Affinity")).forEach { t ->
                        Text(t, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
        // Las armas de camarada de MH4U/MH4G no tienen filo en ninguna fuente; solo se muestra donde hay dato.
        if (w.sharp >= 0) {
            item {
                Field(tr("Filo", "Sharpness")) { FelyneSharp(w.sharp, Modifier.width(220.dp).height(26.dp)) }
            }
        }
        item {
            Field(
                tr("Tipo de arma", "Weapon type"),
                when (w.blunt) {
                    1 -> tr("Contundente", "Blunt")
                    0 -> tr("Cortante", "Cutting")
                    else -> tr("Sin verificar", "Unverified")
                },
            )
        }
        item { Field(tr("Equilibrio", "Balance"), balanceLabel(w.balance)) }
        if (w.defense != NO_DATA) item { Field(tr("Defensa del arma", "Weapon defense"), w.defense.toString()) }
        if (w.cost >= 0) item { Field(tr("Coste de creación", "Creation cost"), w.cost.toString()) }
        if (w.ref.rarity > 0) item { Field(tr("Rareza", "Rarity"), w.ref.rarity.toString()) }
        if (w.desc.isNotBlank()) item { Field(tr("Descripción", "Description"), w.desc) }
        item { SourceInfo(w.scope, w.status, w.note) }
    }
}

/** Procedencia y estado de verificación; las discrepancias se muestran, no se ocultan. */
@Composable
private fun SourceInfo(scope: String, status: String, note: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(tr("Origen de los datos", "Data source"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(scopeTitle(scope), style = MaterialTheme.typography.bodyMedium)
        statusLabel(status)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (note.isNotBlank() && !status.startsWith("verified")) {
            Spacer(Modifier.height(4.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PalicoComponents(comps: List<Comp>, onItem: (Long) -> Unit) {
    val groups = remember(comps) { comps.groupBy { c -> c.type } }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (type, list) ->
            item { Group(recipeName(type)) }
            items(list) { c ->
                ListRow(
                    c.item.name,
                    onClick = { onItem(c.item.id) },
                    leading = { ItemIcon(c.item, 36.dp) },
                    trailing = { Text(c.qty.toString()) },
                )
            }
        }
    }
}

// ---------- Detalle de armadura ----------
@Composable
fun PalicoArmorDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    val a = rememberCached("Palico5", id) { Repo3.palicoArmor(id) }
    val comps = rememberCached("Palico6", id) { Repo.components(id) }
    val defs = if (a == null || comps == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Detalle", "Detail")) { PalicoArmorInfo(a) })
        if (comps.isNotEmpty()) add(TabDef(tr("Componentes", "Components")) { PalicoComponents(comps, onItem) })
    }
    TabbedPage(tr("Camaradas", "Palicos"), onBack, defs)
}

@Composable
private fun PalicoArmorInfo(a: PalicoArmor) {
    val labels = listOf(tr("Fuego", "Fire"), tr("Agua", "Water"), tr("Rayo", "Thunder"), tr("Hielo", "Ice"), tr("Dragón", "Dragon"))
    val rarity = if (a.ref.rarity > 0) tr("Rareza ", "Rarity ") + a.ref.rarity else null
    LazyColumn(Modifier.fillMaxSize()) {
        item { BigHeader(a.ref.name, rarity) { ItemIcon(a.ref, 64.dp) } }
        item { StatRow { Stat(resText(a.defense), tr("Defensa", "Defense")) } }
        // Resistencias: solo si la fuente las da; un NO_DATA se muestra como "–", nunca como 0.
        if (a.res.any { r -> r != NO_DATA } && (a.scope != PalicoScope.LEGACY || a.res.any { r -> r != 0 })) {
            item { Header(tr("Resistencias", "Resistances")) }
            items(labels.indices.toList()) { i -> ListRow(labels[i], trailing = { Text(resText(a.res[i])) }) }
        }
        if (a.targetBias.isNotEmpty() || a.health != NO_DATA || a.cost >= 0) {
            item { Header(tr("Camarada", "Palico")) }
            if (a.targetBias.isNotEmpty()) item { ListRow(tr("Preferencia de objetivo", "Target bias"), trailing = { Text(biasName(a.targetBias)) }) }
            if (a.health != NO_DATA) item { ListRow(tr("Bonus de salud", "Health bonus"), trailing = { Text(a.health.toString()) }) }
            if (a.cost >= 0) item { ListRow(tr("Coste de creación", "Creation cost"), trailing = { Text(a.cost.toString()) }) }
        }
        if (a.materialsText.isNotBlank()) {
            // Materiales de la fuente sin cantidades confirmadas: texto, no una receta verificada.
            item { Header(tr("Materiales (texto de la fuente, sin cantidades)", "Materials (source text, no quantities)")) }
            item { Note(a.materialsText) }
        }
        item { Header(tr("Origen de los datos", "Data source")) }
        item { Note(scopeTitle(a.scope)) }
        statusLabel(a.status)?.let { label -> item { Note(label) } }
    }
}
