package com.mh4u.database.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mh4u.database.data.ArmorSetData
import com.mh4u.database.data.Comp
import com.mh4u.database.data.Piece
import com.mh4u.database.data.Ref
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.SetCard
import com.mh4u.database.data.SkillPts

private fun hunterName(h: Int) = when (h) {
    0 -> tr("Espadachín", "Blademaster")
    1 -> tr("Artillero", "Gunner")
    else -> tr("Cualquiera", "Any")
}

private fun slotName(slot: String) = when (slot) {
    "Head" -> tr("Cabeza", "Head")
    "Body" -> tr("Pecho", "Body")
    "Arms" -> tr("Brazos", "Arms")
    "Waist" -> tr("Cintura", "Waist")
    "Legs" -> tr("Piernas", "Legs")
    else -> slot
}

/** Drawables armor_head, armor_body, armor_arms, armor_waist, armor_legs. */
private fun slotIcon(slot: String) = "armor_" + slot.lowercase()

// ---------- Rarity list ----------

/**
 * One flat LazyColumn: rarity headers and set cards are siblings, so only visible rows are composed.
 * Results are loaded outside the list items and kept in [QueryCache], so scrolling away and back
 * (or leaving the screen) never queries SQLite again.
 * Cada set es una tarjeta desplegable: al tocarla enseña sus piezas (tocar una pieza abre su ficha) y un
 * enlace al set completo. Los sets abiertos se recuerdan al entrar en una ficha y volver.
 */
@Composable
fun ArmorRarityScreen(onMenu: () -> Unit, onOpenSet: (Long) -> Unit, onOpenPiece: (Long) -> Unit) {
    Page(tr("Sets de Armaduras", "Armor Sets"), true, onMenu, listOf(tr("Espad.", "Blade"), tr("Artill.", "Gun")), equalTabs = true) { hunter ->
        // Acordeón: 0 = todo cerrado (estado inicial); solo una rareza abierta a la vez.
        var expanded by rememberSaveable { mutableIntStateOf(0) }
        // Ids de los sets desplegados (lista simple: se puede guardar al abrir una ficha y volver).
        var openSets by rememberSaveable { mutableStateOf(listOf<Long>()) }
        val loaded = remember(hunter) { mutableStateMapOf<Int, List<SetCard>>() }
        LaunchedEffect(hunter, expanded) {
            val r = expanded
            if (r in 1..7 && loaded[r] == null) {
                loaded[r] = QueryCache.load("armorCards", hunter to r) { Repo2.armorSetCards(r, hunter) }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (r in 1..7) {
                val isOpen = expanded == r
                item(key = "h$r") {
                    RarityHeader(r, isOpen) { expanded = if (isOpen) 0 else r }
                }
                if (isOpen) {
                    val cards = loaded[r]
                    if (cards == null) {
                        item(key = "l$r") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(24.dp))
                            }
                        }
                    } else if (cards.isEmpty()) {
                        item(key = "e$r") { Note(tr("Sin datos", "No data")) }
                    } else {
                        items(cards, key = { c -> "f${c.family.id}" }) { c ->
                            val open = c.family.id in openSets
                            ArmorSetCard(
                                c, r, open,
                                onToggle = { openSets = if (open) openSets - c.family.id else openSets + c.family.id },
                                onOpenSet = onOpenSet, onOpenPiece = onOpenPiece,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RarityHeader(r: Int, isOpen: Boolean, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (isOpen) cs.secondaryContainer else cs.surfaceContainerHigh)
            .clickable(onClick = onToggle).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr("Rareza ", "Rarity ") + r, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (isOpen) cs.onSecondaryContainer else cs.onSurface)
        Text(rankOfRarity(r), color = if (isOpen) cs.onSecondaryContainer else cs.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        ExpandChevron(isOpen)
    }
}

@Composable
private fun ArmorSetCard(
    c: SetCard, rarity: Int, open: Boolean,
    onToggle: () -> Unit, onOpenSet: (Long) -> Unit, onOpenPiece: (Long) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)) {
        Row(
            Modifier.fillMaxWidth().background(if (open) cs.surfaceContainerHighest else Color.Transparent)
                .clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBox(48.dp) { DbIcon("armor_body", size = 36.dp, tint = Pal.rare.getOrNull(rarity - 1)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.family.name, style = MaterialTheme.typography.bodyLarge)
                Text("${c.def}~${c.maxDef}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            ExpandChevron(open)
        }
        AnimatedVisibility(visible = open) {
            Column(Modifier.fillMaxWidth()) {
                c.pieces.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenPiece(p.ref.id) }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBox(40.dp) { ItemIcon(p.ref, 30.dp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.ref.name, style = MaterialTheme.typography.bodyMedium)
                            Text(tr("Rareza ", "Rarity ") + p.ref.rarity, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Text(slotsText(p.slots), fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = cs.onSurfaceVariant)
                    }
                }
                Column(Modifier.fillMaxWidth().clickable { onOpenSet(c.family.id) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (c.skills.isNotEmpty()) {
                        Text(skillsLine(c.skills), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Text(
                        tr("Ver set completo", "Open full set") + " ▸",
                        Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelLarge, color = cs.primary,
                    )
                }
            }
        }
    }
}

internal fun skillsLine(list: List<SkillPts>?): String =
    list.orEmpty().joinToString(", ") { s -> s.name + (if (s.pts >= 0) "+" else "") + s.pts }

// ---------- Set screen: SET tab + one tab per piece (like MHGU) ----------

@Composable
fun ArmorSetScreen(familyId: Long, startPiece: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    val d = rememberCached("armorSet", familyId) { Repo2.armorSetData(familyId) }
    if (d == null) {
        Page(tr("Armadura", "Armor"), false, onBack) { Loading() }
    } else {
        ArmorSetContent(d, startPiece, onBack, onItem)
    }
}

@Composable
private fun ArmorSetContent(d: ArmorSetData, startPiece: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    // Opening a single piece (from items, skills, ...) lands on that piece's tab.
    val start = d.pieces.indexOfFirst { p -> p.ref.id == startPiece } + 1
    val tabState = rememberSaveable { mutableIntStateOf(start) }
    val labels = listOf("SET") + d.pieces.map { p -> slotName(p.slot) }
    val icons = listOf("") + d.pieces.map { p -> slotIcon(p.slot) }
    Page(
        d.family.name, false, onBack, labels,
        tabIcons = icons,
        tabControl = tabState,
        tabActions = { t -> d.pieces.getOrNull(t - 1)?.let { p -> AddToWishlistButton(p.ref.id) } },
    ) { tab ->
        if (tab == 0) {
            SetTab(d, onItem) { i -> tabState.intValue = i + 1 }
        } else {
            val p = d.pieces.getOrNull(tab - 1)
            if (p == null) {
                Empty()
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    pieceItems(p, d.skills[p.ref.id].orEmpty(), d.compsByPiece[p.ref.id].orEmpty(), onItem)
                }
            }
        }
    }
}

@Composable
private fun SetTab(d: ArmorSetData, onItem: (Long) -> Unit, onPiece: (Int) -> Unit) {
    val totals = remember(d) {
        d.skills.values.flatten().groupBy { s -> s.treeId }
            .map { (t, l) -> SkillPts(t, l.first().name, l.sumOf { s -> s.pts }) }
            .filter { s -> s.pts != 0 }
            .sortedByDescending { s -> s.pts }
    }
    val pieces = d.pieces
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "head") {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(hunterName(d.family.hunter), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    Stat(d.family.rarity.toString(), tr("Rareza", "Rarity"))
                    Spacer(Modifier.width(24.dp))
                    Stat("${pieces.sumOf { p -> p.def }}~${pieces.sumOf { p -> p.maxDef }}", tr("Defensa", "Defense"))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        item(key = "res") {
            Column(Modifier.padding(vertical = 8.dp)) {
                Resistances(
                    pieces.sumOf { p -> p.fire }, pieces.sumOf { p -> p.water }, pieces.sumOf { p -> p.thunder },
                    pieces.sumOf { p -> p.ice }, pieces.sumOf { p -> p.dragon },
                )
            }
        }
        item(key = "skills") { Header(tr("Habilidades", "Skills")) }
        if (totals.isEmpty()) item(key = "noskills") { Note(tr("Sin datos", "No data")) }
        items(totals, key = { t -> "s${t.treeId}" }) { t ->
            ListRow(
                t.name,
                trailing = { Text(t.pts.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) },
            )
        }
        item(key = "pieces") { Header(tr("Piezas de armadura", "Armor pieces")) }
        items(pieces, key = { p -> "p${p.ref.id}" }) { p ->
            Column(Modifier.clickable { onPiece(pieces.indexOf(p)) }) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ItemIcon(p.ref, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(p.ref.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        slotsText(p.slots),
                        fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        skillsLine(d.skills[p.ref.id]),
                        Modifier.widthIn(max = 120.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (d.materials.isNotEmpty()) {
            item(key = "crafting") { Header(tr("Elaboración", "Crafting")) }
            items(d.materials, key = { m -> "m${m.item.id}" }) { m -> MaterialRow(m.item, m.qty, m.key, onItem) }
        }
    }
}

@Composable
private fun MaterialRow(item: Ref, qty: Int, key: Boolean, onItem: (Long) -> Unit) {
    Column(Modifier.clickable { onItem(item.id) }) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemIcon(item, 36.dp)
            Spacer(Modifier.width(14.dp))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(item.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge)
                if (key) KeyBadge()
            }
            Spacer(Modifier.width(8.dp))
            Text(qty.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun KeyBadge() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.padding(start = 8.dp),
    ) {
        Text(
            tr("Clave", "Key"),
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

/** Body shared by a piece tab and the fallback single-piece screen. */
private fun LazyListScope.pieceItems(p: Piece, skills: List<SkillPts>, comps: List<Comp>, onItem: (Long) -> Unit) {
    item(key = "ph") {
        Column {
            BigHeader(p.ref.name, tr("Rareza ", "Rarity ") + p.ref.rarity) { ItemIcon(p.ref, 64.dp) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
    item(key = "ps") {
        Column {
            StatRow {
                Stat(slotName(p.slot), tr("Pieza", "Piece"))
                Stat(slotsText(p.slots), tr("Espacios", "Slots"))
                Stat("${p.def}~${p.maxDef}", tr("Defensa", "Defense"))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
    item(key = "pr") {
        Column(Modifier.padding(vertical = 8.dp)) { Resistances(p.fire, p.water, p.thunder, p.ice, p.dragon) }
    }
    item(key = "psk") { Header(tr("Habilidades", "Skills")) }
    if (skills.isEmpty()) item(key = "pnone") { Note(tr("Sin datos", "No data")) }
    items(skills) { s ->
        ListRow(s.name, trailing = { Text(s.pts.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) })
    }
    if (comps.isNotEmpty()) {
        item(key = "pc") { Header(tr("Elaboración", "Crafting")) }
        items(comps) { c -> MaterialRow(c.item, c.qty, c.key, onItem) }
    }
}

@Composable
fun Resistances(fire: Int, water: Int, thunder: Int, ice: Int, dragon: Int) {
    ResistRow("element_fire", tr("Res. Fuego", "Fire res."), fire)
    ResistRow("element_water", tr("Res. Agua", "Water res."), water)
    ResistRow("element_thunder", tr("Res. Trueno", "Thunder res."), thunder)
    ResistRow("element_ice", tr("Res. Hielo", "Ice res."), ice)
    ResistRow("element_dragon", tr("Res. Dragón", "Dragon res."), dragon)
}

// ---------- Single piece (from items, skills, wishlists...) ----------

/** A piece opens its whole set on the piece's own tab; a piece without a family keeps the simple page. */
@Composable
fun ArmorPieceScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    val fam = rememberCached("pieceFamily", id) { Repo.pieceFamily(id) }
    when {
        fam == null -> Page(tr("Armadura", "Armor"), false, onBack) { Loading() }
        fam > 0 -> ArmorSetScreen(fam, id, onBack, onItem)
        else -> LonePiece(id, onBack, onItem)
    }
}

@Composable
private fun LonePiece(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit) {
    val p = rememberCached("lonePiece", id) { Repo.piece(id) }
    val skills = rememberCached("loneSkills", id) { Repo.itemSkills(listOf(id))[id].orEmpty() }
    val comps = rememberCached("loneComps", id) { Repo.components(id) }
    Page(p?.ref?.name ?: "", false, onBack, actions = { AddToWishlistButton(id) }) {
        if (p == null || skills == null || comps == null) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize()) { pieceItems(p, skills, comps, onItem) }
        }
    }
}
