package com.mh4u.database.ui

import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private class Credit(val name: String, val who: String, val url: String)

private val CREDITS = listOf(
    Credit("MH4uDatabase (UI base · GPLv3)", "@Jesuito241", "https://github.com/Jesuito241/MH4uDatabase"),
    Credit("Project Moga (MH3 Port)", "@Kiridor123", "https://github.com/Kiridor123/Project-Moga"),
    Credit("Guías Nintendo (MH3 Wii)", "Nintendo", "https://www.guiasnintendo.com/2a_WII/monster_hunter/monster_hunter_sp/welcome.html"),
    Credit("Gathering Hall Studios", "", "https://github.com/gatheringhallstudios"),
    Credit("The Calculating Palico", "mrmin123 · MIT", "https://github.com/mrmin123/the-calculating-palico"),
    Credit("MH4U Effective Power Calc", "Jordan Ranson · MIT", "https://github.com/jordanranson/mh4u-effective-power-calc"),
)

private fun versionName(ctx: Context): String = try {
    @Suppress("DEPRECATION")
    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
} catch (e: Exception) {
    ""
}

@Composable
fun AboutScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember { versionName(ctx) }
    val uriHandler = LocalUriHandler.current
    val cs = MaterialTheme.colorScheme
    Page(tr("Acerca de", "About"), true, onMenu, showSearch = false) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "card") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainer).padding(20.dp)) {
                    Text("MH3 Database", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(16.dp))
                    Text(tr("Versión ", "Version ") + version, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .clickable { uriHandler.openUri("https://github.com/Kiridor123/MH3-Database") }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Fork MH3", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text("@Kiridor123", style = MaterialTheme.typography.bodyLarge, color = cs.primary)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tr(
                            "MH3 Database es una enciclopedia 100% offline para Monster Hunter Tri (Wii · RMHP08): monstruos, hitzones, armas, piezas de ballesta, sets de armaduras, misiones de Aldea Moga y Ciudad Loc Lac (con guía de avance de RC), mapas de recolección, habilidades, adornos, combinaciones, constructor de sets, lista de deseos y calculadora de daño.",
                            "MH3 Database is a 100% offline encyclopedia for Monster Hunter Tri (Wii · RMHP08): monsters, hitzones, weapons, bowgun parts, armor sets, Moga Village & Loc Lac quests (with HR progression guide), gathering maps, skills, decorations, combining, armor set builder, wishlists, and damage calculator.",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tr(
                            "Basado en la interfaz Jetpack Compose de MH4uDatabase (@Jesuito241, licencia GPLv3), con todos los datos extraídos directamente de los archivos oficiales de Monster Hunter Tri (RMHP08).",
                            "Based on the Jetpack Compose UI of MH4uDatabase (@Jesuito241, GPLv3), with all game tables extracted directly from official Monster Hunter Tri (RMHP08) files.",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item(key = "head") {
                Text(
                    tr("Créditos y recursos", "Credits and resources"),
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        .background(cs.primaryContainer).padding(horizontal = 16.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onPrimaryContainer,
                )
            }
            items(CREDITS.size, key = { i -> "c_$i" }) { i ->
                val c = CREDITS[i]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(cs.surfaceContainer)
                        .clickable { uriHandler.openUri(c.url) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DbIcon("icon_ticket", size = 36.dp, tint = cs.onSurface)
                    Spacer(Modifier.width(16.dp))
                    Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = cs.primary)
                    if (c.who.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(c.who, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
