package com.mh4u.database.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mh4u.database.data.Db

/** Selector persistente de idioma de la aplicación. */
@Composable
fun LanguagesScreen(onMenu: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    Page(tr("Lenguajes", "Languages"), true, onMenu) {
        Column(
            Modifier.fillMaxSize().padding(top = 8.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Note(
                tr(
                    "Elige el idioma de MH3 Database. Esta selección se guarda y no depende del idioma del teléfono.",
                    "Choose the language for MH3 Database. Your choice is saved and does not depend on your phone language.",
                ),
            )
            ListRow(
                title = "Español",
                subtitle = tr("Idioma de la aplicación", "App language"),
                onClick = {
                    if (!Db.isEs) {
                        Db.setLanguage(context, "es")
                        activity?.recreate()
                    }
                },
                leading = { DbIcon("icon_book", size = 36.dp) },
                trailing = {
                    if (Db.isEs) Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                },
            )
            ListRow(
                title = "English",
                subtitle = tr("Idioma de la aplicación", "App language"),
                onClick = {
                    if (!Db.isEn) {
                        Db.setLanguage(context, "en")
                        activity?.recreate()
                    }
                },
                leading = { DbIcon("icon_book", size = 36.dp) },
                trailing = {
                    if (Db.isEn) Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                },
            )
        }
    }
}
