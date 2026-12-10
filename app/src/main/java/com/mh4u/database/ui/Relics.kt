package com.mh4u.database.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.ExpGuild
import com.mh4u.database.data.ExpUnlock
import com.mh4u.database.data.RelicInfo
import com.mh4u.database.data.RelicMon
import com.mh4u.database.data.RelicRepo
import com.mh4u.database.data.VeTrade

/*
 * Versión 1.5.5. Tres pantallas con los datos de reliquias, expediciones y trueques:
 *  - Reliquias: pestañas Armas y Armadura (sección propia del menú).
 *  - Intercambio: trueques del Abuelo Verdurita (sección propia del menú).
 *  - Expedición: misiones de expedición; se muestran dentro de Misiones, como una sede más junto a Aldea y Gremio.
 * Todo es lectura de la base integrada (RelicRepo) y se guarda en la caché de consultas como el resto de pantallas.
 */

private fun monNames(list: List<RelicMon>): String = list.joinToString(", ") { m -> m.name }

/** Bloque de textos explicativos (tabla relic_info) de las secciones indicadas. */
@Composable
private fun InfoBlock(info: List<RelicInfo>?, vararg sections: String) {
    val shown = info?.filter { i -> i.section in sections }.orEmpty()
    shown.forEach { i ->
        if (i.title.isNotBlank()) Group(i.title)
        Note(i.text)
    }
}

// ---------- Reliquias ----------

@Composable
fun RelicsScreen(onMenu: () -> Unit, onCustomWeapons: () -> Unit, onCustomArmors: () -> Unit) {
    Page(
        tr("Reliquias", "Relics"), true, onMenu,
        listOf(tr("Armas", "Weapons"), tr("Armadura", "Armor"), tr("Propias", "Custom")),
        showSearch = false,
    ) { tab ->
        when (tab) {
            0 -> RelicWeaponsTab()
            1 -> RelicArmorTab()
            else -> RelicCustomTab(onCustomWeapons, onCustomArmors)
        }
    }
}

@Composable
private fun RelicWeaponsTab() {
    val info = rememberCached("RelicInfo", Unit) { RelicRepo.info() }
    val types = rememberCached("RelicTypes", Unit) { RelicRepo.weaponTypes() }
    val weapons = rememberCached("RelicWeapons", Unit) { RelicRepo.weapons() }
    var openType by rememberSaveable { mutableStateOf(0L) }
    if (types == null || weapons == null) {
        Loading()
        return
    }
    val cs = MaterialTheme.colorScheme
    val byType = remember(weapons) { weapons.groupBy { w -> w.typeId } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "info") { InfoBlock(info, "general", "weapons") }
        types.forEach { t ->
            val isOpen = openType == t.id
            val list = byType[t.id].orEmpty()
            item(key = "t${t.id}") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (isOpen) cs.secondaryContainer else cs.surfaceContainerHigh)
                        .clickable { openType = if (isOpen) 0L else t.id }
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = wTypes.firstOrNull { w -> w.first == t.en }?.third.orEmpty()
                    DbIcon(icon, size = 40.dp, tint = if (isOpen) cs.onSecondaryContainer else cs.onSurface)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        t.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                        color = if (isOpen) cs.onSecondaryContainer else cs.onSurface,
                    )
                    Text(list.size.toString(), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    ExpandChevron(isOpen)
                }
            }
            if (isOpen) {
                items(list, key = { w -> "w${t.id}_${w.name}" }) { w ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(w.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        if (w.monsters.isNotEmpty()) {
                            Text(
                                tr("Monstruos: ", "Monsters: ") + monNames(w.monsters),
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun seriesName(en: String): String {
    val core = en.removeSuffix(" Series")
    return tr("Serie $core", en)
}

@Composable
private fun RelicArmorTab() {
    val info = rememberCached("RelicInfo", Unit) { RelicRepo.info() }
    val data = rememberCached("RelicArmor", Unit) { RelicRepo.armor() }
    var seriesIdx by rememberSaveable { mutableStateOf(0) }
    if (data == null) {
        Loading()
        return
    }
    val cs = MaterialTheme.colorScheme
    val idx = seriesIdx.coerceIn(0, (data.series.size - 1).coerceAtLeast(0))
    val seriesId = data.series.getOrNull(idx)?.first ?: 0L
    val models = remember(data, seriesId) { data.models.filter { m -> m.seriesId == seriesId }.groupBy { m -> m.groupId } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "info") { InfoBlock(info, "armor") }
        item(key = "series") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                data.series.forEachIndexed { i, s ->
                    ToggleChip(seriesName(s.second), i == idx) { seriesIdx = i }
                }
            }
        }
        data.groups.forEach { g ->
            item(key = "gh${g.id}") {
                Header(tr("Grupo ", "Group ") + g.order)
            }
            item(key = "gm${g.id}") {
                Text(
                    monNames(g.monsters),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
            }
            items(models[g.id].orEmpty(), key = { m -> "m${m.groupId}_${m.variant}_${m.seriesId}" }) { m ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.variant, Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium, color = cs.primary)
                    Text(
                        if (m.set2.isBlank()) m.set1 else m.set1 + " + " + m.set2,
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

// ---------- Intercambio (Abuelo Verdurita) ----------

@Composable
fun TradesScreen(onMenu: () -> Unit, onItem: (Long) -> Unit) {
    val info = rememberCached("RelicInfo", Unit) { RelicRepo.info() }
    val areas = rememberCached("VeAreas", Unit) { RelicRepo.veAreas() }
    val trades = rememberCached("VeTrades", Unit) { RelicRepo.veTrades() }
    var area by rememberSaveable { mutableStateOf(0L) } // 0 = todas las zonas
    var query by rememberSaveable { mutableStateOf("") }
    Page(tr("Intercambio", "Trading"), true, onMenu) {
        if (areas == null || trades == null) {
            Loading()
        } else {
            val rows = remember(trades, area, query) {
                val q = query.trim()
                val shown = trades.filter { t ->
                    (area == 0L || t.areaId == area) &&
                        (q.isEmpty() || t.give.name.contains(q, ignoreCase = true) || t.receive.name.contains(q, ignoreCase = true))
                }
                val out = ArrayList<Any>(shown.size + 9)
                if (area == 0L) {
                    shown.groupBy { t -> t.areaName }.forEach { (name, list) ->
                        out.add(name)
                        out.addAll(list)
                    }
                } else {
                    out.addAll(shown)
                }
                out
            }
            val areaLabel = if (area == 0L) tr("Todas las zonas", "All areas") else areas.firstOrNull { a -> a.id == area }?.name.orEmpty()
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val options = listOf(0L to tr("Todas las zonas", "All areas")) + areas.map { a -> a.id to a.name }
                    DropdownChip(areaLabel, options) { id -> area = id }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(tr("Buscar objeto", "Search item")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                )
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item(key = "info") { InfoBlock(info, "veggie_elder") }
                    if (rows.isEmpty()) item(key = "empty") { Note(tr("Sin resultados", "No results")) }
                    itemsIndexed(rows, key = { i, _ -> "r$i" }) { _, r ->
                        if (r is VeTrade) TradeRow(r, onItem) else Group(r.toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun TradeRow(t: VeTrade, onItem: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).then(if (t.give.id != 0L) Modifier.clickable { onItem(t.give.id) } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemIcon(t.give, 32.dp)
            Spacer(Modifier.width(8.dp))
            Text(t.give.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = cs.primary, modifier = Modifier.padding(horizontal = 8.dp))
        Row(
            Modifier.weight(1f).then(if (t.receive.id != 0L) Modifier.clickable { onItem(t.receive.id) } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemIcon(t.receive, 32.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                t.receive.name + (if (t.qty > 1) " ×${t.qty}" else ""),
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------- Expedición (dentro de Misiones) ----------

private fun expRankName(r: String) = when (r) {
    "low" -> tr("Rango bajo", "Low rank")
    "high" -> tr("Rango alto", "High rank")
    else -> tr("Rango G", "G rank")
}

private fun expSource(s: String) = if (s == "caravan") tr("Aldea", "Village") else tr("Gremio", "Guild")

private fun expCondition(c: String) = when (c) {
    "unstable_only" -> tr(" (solo entorno inestable)", " (unstable only)")
    "rare_only" -> tr(" (solo ecosfera rara)", " (rare only)")
    else -> ""
}

/** Cabecera de acordeón con el mismo aspecto que las de estrellas de la lista de misiones. */
@Composable
private fun AccordionHeader(label: String, count: Int, open: Boolean, onClick: () -> Unit) {
    // count < 0: sin contador
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (open) cs.secondaryContainer else cs.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            color = if (open) cs.onSecondaryContainer else cs.onSurface,
        )
        if (count >= 0) {
            Text(count.toString(), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
        }
        ExpandChevron(open)
    }
}

/**
 * Misiones de expedición: (1) qué misión desbloquea cada monstruo en las expediciones, por rango, y (2) las misiones de
 * gremio de rango G que se pueden recibir al cazar un monstruo en una expedición. Solo un grupo abierto a la vez.
 */
@Composable
fun ExpeditionList(onQuest: (Long) -> Unit) {
    val info = rememberCached("RelicInfo", Unit) { RelicRepo.info() }
    val unlocks = rememberCached("ExpUnlocks", Unit) { RelicRepo.unlocks() }
    val guild = rememberCached("ExpGuild", Unit) { RelicRepo.guildQuests() }
    var open by rememberSaveable { mutableStateOf("") }
    if (unlocks == null || guild == null) {
        Loading()
        return
    }
    val cs = MaterialTheme.colorScheme
    val byRank = remember(unlocks) { unlocks.groupBy { u -> u.rank } }
    val byHunted = remember(guild) { guild.groupBy { g -> g.hunted.name + "|" + g.condition } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "info") {
            AccordionHeader(tr("Cómo funcionan las expediciones", "How expeditions work"), -1, open == "info") {
                open = if (open == "info") "" else "info"
            }
        }
        if (open == "info") item(key = "infotext") { InfoBlock(info, "expedition") }

        item(key = "h_unlock") { Group(tr("Desbloqueo de monstruos", "Monster unlocks")) }
        listOf("low", "high", "G").forEach { rank ->
            val list = byRank[rank].orEmpty()
            val isOpen = open == "u$rank"
            item(key = "uh$rank") {
                AccordionHeader(expRankName(rank), list.size, isOpen) { open = if (isOpen) "" else "u$rank" }
            }
            if (isOpen) {
                itemsIndexed(list, key = { i, _ -> "u${rank}_$i" }) { _, u -> UnlockRow(u, onQuest) }
            }
        }

        item(key = "h_guild") { Group(tr("Misiones de gremio de rango G", "G-rank guild quests")) }
        item(key = "n_guild") {
            Note(
                tr(
                    "Al cazar un monstruo en una expedición puedes recibir una misión de gremio contra otro. La probabilidad y el nivel inicial son estimaciones.",
                    "Hunting a monster on an expedition can give you a guild quest against another one. Chance and starting level are estimates.",
                ),
            )
        }
        byHunted.entries.forEachIndexed { gi, e ->
            val first = e.value.first()
            val key = "g$gi"
            val isOpen = open == key
            item(key = "gh$gi") {
                AccordionHeader(first.hunted.name + expCondition(first.condition), e.value.size, isOpen) {
                    open = if (isOpen) "" else key
                }
            }
            if (isOpen) {
                itemsIndexed(e.value, key = { i, _ -> "${key}_$i" }) { _, g -> GuildRow(g) }
            }
        }
        item(key = "credit") {
            Text(
                tr(
                    "Fuente: Monster Hunter Wiki (Fandom), CC BY-SA; nombres de misión verificados con Kiranico.",
                    "Source: Monster Hunter Wiki (Fandom), CC BY-SA; quest names checked against Kiranico.",
                ),
                Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UnlockRow(u: ExpUnlock, onQuest: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)
            .then(if (u.questId != 0L) Modifier.clickable { onQuest(u.questId) } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBox(44.dp) { DbIcon(u.monster.icon, size = 36.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(u.questName, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                tr("Desbloquea: ", "Unlocks: ") + u.monster.name,
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            expSource(u.source) + " " + u.stars + (if (u.stars.all { c -> c.isDigit() }) "★" else ""),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun GuildRow(g: ExpGuild) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBox(44.dp) { DbIcon(g.received.icon, size = 36.dp) }
        Spacer(Modifier.width(12.dp))
        Text(g.received.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Column(horizontalAlignment = Alignment.End) {
            Text("${g.pct}%", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(tr("Nv ", "Lv ") + g.level, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
}
