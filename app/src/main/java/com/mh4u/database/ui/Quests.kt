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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.QuestFull
import com.mh4u.database.data.QuestListRow
import com.mh4u.database.data.Repo2

private fun rankName(r: String) = when (r) {
    "HR" -> tr("Rango alto", "High rank")
    else -> tr("Rango bajo", "Low rank")
}

private fun questHubName(h: String) = when (h) {
    "Village" -> tr("Aldea Moga", "Moga Village")
    "Loc Lac" -> tr("Ciudad Loc Lac", "Loc Lac City")
    "Arena" -> tr("Arena", "Arena")
    else -> h
}

private fun locLacTierHint(stars: Int): String = when (stars) {
    1 -> tr("RC 1–8 · Urgente: Barroth (RC 8)", "HR 1–8 · Urgent: Barroth (HR 8)")
    2 -> tr("RC 9–17 · Urgente: Lagiacrus (RC 17)", "HR 9–17 · Urgent: Lagiacrus (HR 17)")
    3 -> tr("RC 18–30 · Urgente: Jhen Mohran (RC 30)", "HR 18–30 · Urgent: Jhen Mohran (HR 30)")
    4 -> tr("RC 31–39 · Urgente: Doble peligro (RC 39)", "HR 31–39 · Urgent: Double Trouble (HR 39)")
    5 -> tr("RC 40–50 · Urgente: Alatreon (RC 50)", "HR 40–50 · Urgent: Alatreon (HR 50)")
    6 -> tr("RC 51+ · Rango Alto (rotativas)", "HR 51+ · High Rank (rotating)")
    else -> ""
}

private fun questIcon(q: QuestListRow) = when {
    q.hunterType == 1 -> "quest_cat"
    q.goalType == 3 -> "quest_icon_green"
    q.goalType == 2 -> "quest_icon_grey"
    else -> "quest_icon_red"
}

/**
 * Lista de misiones de Monster Hunter Tri:
 * - Aldea Moga (Village)
 * - Ciudad Loc Lac (Online HR progression: Clave + Urgentes + RC mínimo)
 * - Arena
 */
@Composable
fun QuestListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    val hubs = rememberCached("Quests1", Unit) { Repo2.hubs() }
    val available = listOf("Village", "Loc Lac", "Arena").filter { h -> hubs?.contains(h) == true }
    var picked by rememberSaveable { mutableStateOf("") }
    var onlyKey by rememberSaveable { mutableStateOf(false) }
    Page(tr("Misiones", "Quests"), true, onMenu) {
        if (hubs == null || available.isEmpty()) {
            Loading()
        } else {
            val hub = if (picked in available) picked else available.first()
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DropdownChip(questHubName(hub), available.map { h -> h to questHubName(h) }) { h -> picked = h }
                    if (hub != "Arena") {
                        ToggleChip(tr("Solo Clave/Urgente", "Key/Urgent only"), onlyKey) { onlyKey = !onlyKey }
                    }
                }
                QuestList(hub, onlyKey && hub != "Arena", onOpen)
            }
        }
    }
}

@Composable
private fun QuestList(hub: String, onlyKey: Boolean, onOpen: (Long) -> Unit) {
    val rows = rememberCached("Quests2", hub) { Repo2.quests(hub) }
    var expanded by rememberSaveable(hub) { mutableIntStateOf(1) }
    if (rows == null) {
        Loading()
        return
    }
    val groups = remember(rows, onlyKey) {
        rows.filter { q -> !onlyKey || q.type == "1" || q.type == "2" }
            .groupBy { q -> q.stars }.toSortedMap().entries.toList()
    }
    if (groups.isEmpty()) {
        Note(tr("Sin misiones", "No quests"))
        return
    }
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hub == "Loc Lac") {
            item(key = "loclac_guide") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(cs.secondaryContainer.copy(alpha = 0.72f))
                        .padding(12.dp),
                ) {
                    Text(
                        tr("Cómo subir de estrellas en Ciudad Loc Lac", "How to Rank Up in Loc Lac City"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSecondaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tr(
                            "Completa las 5 misiones Clave de cada estrella Y alcanza el RC mínimo del tramo para desbloquear su misión Urgente (RC 8, 17, 30, 39 y 50). Activa «Solo Clave/Urgente» arriba para ver solo la ruta de avance.",
                            "Clear all 5 Key quests in each tier AND reach the minimum HR (HR 8, 17, 30, 39, 50) to unlock the Urgent quest. Toggle 'Key/Urgent only' above to view the progression path.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSecondaryContainer,
                    )
                }
            }
        }
        groups.forEach { e ->
            val stars = e.key
            val isOpen = expanded == stars
            val tierHint = if (hub == "Loc Lac") locLacTierHint(stars) else ""
            item(key = "s$stars") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (isOpen) cs.secondaryContainer else cs.surfaceContainerHigh)
                        .clickable { expanded = if (isOpen) 0 else stars }
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stars.toString(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isOpen) cs.onSecondaryContainer else cs.onSurface,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("★".repeat(stars), color = cs.primary)
                        }
                        if (tierHint.isNotBlank()) {
                            Text(
                                tierHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOpen) cs.onSecondaryContainer else cs.onSurfaceVariant,
                            )
                        }
                    }
                    ExpandChevron(isOpen)
                }
            }
            if (isOpen) {
                items(e.value, key = { q -> "q${q.id}" }) { q ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainer)
                            .clickable { onOpen(q.id) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBox(44.dp) { DbIcon(questIcon(q), size = 34.dp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(q.name, style = MaterialTheme.typography.bodyLarge)
                            if (q.goal.isNotBlank()) {
                                Text(q.goal, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        QuestBadge(q.type)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestBadge(type: String) {
    val label = when (type) {
        "1" -> tr("Clave", "Key")
        "2" -> tr("Urgente", "Urgent")
        else -> return
    }
    Surface(
        color = if (type == "2") MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (type == "2") MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@Composable
fun QuestDetailScreen(
    id: Long,
    onBack: () -> Unit,
    onItem: (Long) -> Unit,
    onMonster: (Long) -> Unit,
    onQuest: (Long) -> Unit = {},
) {
    val q = rememberCached("Quests3", id) { Repo2.quest(id) }
    val av = rememberCached("Quests4", id) { Repo2.questAvail(id) }
    val defs = if (q == null || av == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Detalle", "Detail")) { QuestInfo(q, onQuest) })
        if (av[0]) add(TabDef(tr("Monstruos", "Monsters")) { QuestMonsters(q, onMonster) })
        if (av[1]) add(TabDef(tr("Recompensas", "Rewards")) { QuestRewards(q, onItem) })
    }
    TabbedPage(q?.name ?: "", onBack, defs)
}

@Composable
private fun QuestInfo(q: QuestFull, onQuest: (Long) -> Unit) {
    val prereqs = rememberCached("QuestPrereqs", q.id) { Repo2.questPrereqs(q.id) }.orEmpty()
    val cs = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            val tag = when (q.type) {
                "1" -> " · " + tr("Clave", "Key")
                "2" -> " · " + tr("Urgente", "Urgent")
                else -> ""
            }
            BigHeader(q.name, "${q.stars}★ · ${questHubName(q.hub)} · ${rankName(q.rank)}$tag")
        }
        if (q.unlockNote.isNotBlank()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.secondaryContainer.copy(alpha = 0.7f))
                        .padding(12.dp),
                ) {
                    Text(
                        tr("Desbloqueo y progreso", "Unlock & Progression"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSecondaryContainer,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(q.unlockNote, style = MaterialTheme.typography.bodyMedium, color = cs.onSecondaryContainer)
                }
            }
        }
        if (prereqs.isNotEmpty()) {
            item { Header(tr("Misiones requisito previas", "Prerequisite Quests")) }
            items(prereqs, key = { p -> "pre_${p.id}" }) { p ->
                ListRow(
                    p.name,
                    subtitle = "${p.stars}★ · ${questHubName(p.hub)}",
                    onClick = { onQuest(p.id) },
                    trailing = { QuestBadge(p.type) },
                )
            }
        }
        if (q.flavor.isNotBlank()) item { Note(q.flavor) }
        item { Header(tr("Objetivo", "Goal")) }
        item { Note(q.goal) }
        if (q.subGoal.isNotBlank() && q.subGoal != "None") {
            item { Header(tr("Submisiones", "Sub-quests")) }
            item { Note(q.subGoal) }
        }
        item { Header(tr("Datos", "Data")) }
        if (q.location.isNotBlank()) item { ListRow(tr("Ubicación", "Location"), trailing = { Text(q.location) }) }
        item { ListRow(tr("Tiempo límite", "Time limit"), trailing = { Text("${q.timeLimit} min") }) }
        item { ListRow(tr("Tarifa", "Fee"), trailing = { Text("${q.fee}z") }) }
        item { ListRow(tr("Recompensa", "Reward"), trailing = { Text("${q.reward}z") }) }
        item { ListRow("HRP", trailing = { Text(q.hrp.toString()) }) }
        if (q.subReward > 0) item { ListRow(tr("Recompensa submisiones", "Sub-quest reward"), trailing = { Text("${q.subReward}z") }) }
    }
}

@Composable
private fun QuestMonsters(q: QuestFull, onMonster: (Long) -> Unit) {
    val rows = rememberCached("Quests5", q.id) { Repo2.questMonsters(q.id) }
    if (rows == null) {
        Loading()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { m ->
            val flags = listOfNotNull(
                if (m.unstable) tr("Inestable", "Unstable") else null,
                if (m.hyper) tr("Hiper", "Hyper") else null,
            ).joinToString(", ")
            ListRow(
                m.mon.name,
                subtitle = flags.ifBlank { null },
                onClick = { onMonster(m.mon.id) },
                leading = { DbIcon(m.mon.icon, size = 48.dp) },
            )
        }
    }
}

@Composable
private fun QuestRewards(q: QuestFull, onItem: (Long) -> Unit) {
    val rows = rememberCached("Quests6", q.id) { Repo2.questRewards(q.id) }
    if (rows == null) {
        Loading()
        return
    }
    val groups = remember(rows) { rows.groupBy { r -> r.slot } }
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (slot, list) ->
            item { Group(tr("Recompensa ", "Reward ") + slot) }
            items(list) { r ->
                ListRow(
                    r.ref.name,
                    onClick = { onItem(r.ref.id) },
                    leading = { ItemIcon(r.ref, 36.dp) },
                    trailing = { Text("x${r.stack}   ${r.pct}%", style = MaterialTheme.typography.bodyMedium) },
                )
            }
        }
    }
}
