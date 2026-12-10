package com.mh4u.database.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.Repo
import com.mh4u.database.data.Repo2

@Composable
fun SkillListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit) {
    Page(tr("Habilidades", "Skills"), true, onMenu) {
        val list = rememberCached("Skills1", Unit) { Repo.skillTrees() }
        if (list == null) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { s -> s.first }) { s -> ListRow(s.second, onClick = { onOpen(s.first) }) }
            }
        }
    }
}

private val armorSlots = listOf("Head", "Body", "Arms", "Waist", "Legs")

@Composable
fun SkillDetailScreen(id: Long, onBack: () -> Unit, onItem: (Long) -> Unit, onPiece: (Long) -> Unit) {
    val name = rememberCached("Skills2", id) { Repo.skillTreeName(id) }
    val av = rememberCached("Skills3", id) { Repo2.skillAvail(id) }
    val labels = listOf(tr("Cabeza", "Head"), tr("Pecho", "Chest"), tr("Brazos", "Arms"), tr("Cintura", "Waist"), tr("Piernas", "Legs"))
    val defs = if (av == null) emptyList<TabDef>() else buildList<TabDef> {
        add(TabDef(tr("Detalles", "Details")) { SkillDetails(id) })
        if (av[0]) add(TabDef(tr("Adorno", "Decorations")) { SkillDecorations(id, onItem) })
        armorSlots.forEachIndexed { i, slot ->
            if (av[i + 1]) add(TabDef(labels[i]) { SkillArmor(id, slot, onPiece) })
        }
    }
    TabbedPage(name ?: "", onBack, defs)
}

@Composable
private fun SkillDetails(id: Long) {
    val rows = rememberCached("Skills4", id) { Repo.skillsOfTree(id) }
    if (rows == null) {
        Loading()
        return
    }
    if (rows.isEmpty()) {
        Empty()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { s ->
            ListRow(
                s.name,
                subtitle = s.desc.ifBlank { null },
                trailing = { Text(s.req.toString(), style = MaterialTheme.typography.bodyLarge) },
            )
        }
    }
}

@Composable
private fun SkillDecorations(id: Long, onItem: (Long) -> Unit) {
    val rows = rememberCached("Skills5", id) { Repo.decorationsWithSkill(id) }
    if (rows == null) {
        Loading()
        return
    }
    if (rows.isEmpty()) {
        Empty()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { d ->
            ListRow(
                d.ref.name,
                subtitle = tr("Espacios: ", "Slots: ") + d.slots,
                onClick = { onItem(d.ref.id) },
                leading = { ItemIcon(d.ref, 36.dp) },
                trailing = { Text(d.pts.toString()) },
            )
        }
    }
}

@Composable
private fun SkillArmor(id: Long, slot: String, onPiece: (Long) -> Unit) {
    val rows = rememberCached("Skills6", id to slot) { Repo.armorWithSkill(id, slot) }
    if (rows == null) {
        Loading()
        return
    }
    if (rows.isEmpty()) {
        Empty()
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { a ->
            ListRow(
                a.piece.ref.name,
                subtitle = "${a.piece.def}~${a.piece.maxDef}   ${slotsText(a.piece.slots)}",
                onClick = { onPiece(a.piece.ref.id) },
                leading = { ItemIcon(a.piece.ref, 36.dp) },
                trailing = { Text(a.pts.toString()) },
            )
        }
    }
}
