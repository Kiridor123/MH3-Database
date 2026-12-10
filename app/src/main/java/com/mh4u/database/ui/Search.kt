package com.mh4u.database.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.Repo3
import com.mh4u.database.data.SearchHit
import com.mh4u.database.data.SearchKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun kindTitle(k: Int) = when (k) {
    SearchKind.MONSTER -> tr("Monstruos", "Monsters")
    SearchKind.ITEM -> tr("Objetos", "Items")
    SearchKind.WEAPON -> tr("Armas", "Weapons")
    SearchKind.ARMOR -> tr("Armaduras", "Armor")
    SearchKind.QUEST -> tr("Misiones", "Quests")
    SearchKind.LOCATION -> tr("Ubicaciones", "Locations")
    SearchKind.SKILL -> tr("Habilidades", "Skills")
    SearchKind.PALICO_WEAPON -> tr("Camaradas: armas", "Palicos: weapons")
    else -> tr("Camaradas: armaduras", "Palicos: armor")
}

/** Búsqueda general: monstruos, objetos, armas, armaduras, misiones, ubicaciones, habilidades y camaradas. */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpen: (SearchHit) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>?>(null) }
    val focus = remember { FocusRequester() }

    // El campo vive dentro de una lista: se espera a que exista antes de pedir el foco (evita un cierre inesperado).
    LaunchedEffect(Unit) {
        delay(200)
        runCatching { focus.requestFocus() }
    }
    // Cada letra cancela la búsqueda anterior: solo se consulta cuando el usuario deja de escribir.
    LaunchedEffect(q) {
        val t = q.trim()
        if (t.length < 2) {
            hits = null
            return@LaunchedEffect
        }
        delay(250)
        hits = withContext(Dispatchers.IO) { Repo3.search(t) }
    }

    Page(tr("Buscar", "Search"), false, onBack, showSearch = false) {
        // Los grupos se calculan una vez por resultado, no en cada recomposición.
        val groups = remember(hits) { hits?.groupBy { h -> h.kind }?.toSortedMap()?.entries?.toList().orEmpty() }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    modifier = Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus),
                    placeholder = { Text(tr("Buscar en toda la guía…", "Search the whole guide…")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
            }
            when {
                hits == null -> item { Note(tr("Escribe al menos 2 letras.", "Type at least 2 letters.")) }
                groups.isEmpty() -> item { Note(tr("Sin resultados.", "No results.")) }
                else -> groups.forEach { (kind, list) ->
                    item(key = "h$kind") { Header(kindTitle(kind)) }
                    items(list, key = { h -> "$kind-${h.id}" }) { h ->
                        val r = h.ref
                        ListRow(
                            h.title,
                            subtitle = h.sub.ifBlank { null },
                            onClick = { onOpen(h) },
                            leading = if (r != null) { { ItemIcon(r, 36.dp) } } else null,
                        )
                    }
                }
            }
        }
    }
}
