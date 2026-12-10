package com.mh4u.database.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.util.Locale
import java.util.zip.ZipInputStream

/** Opens the bundled MH3 database (assets/databases/mh3.db.zip) read-only. */
object Db {
    private const val NAME = "mh3.db"
    private const val VERSION = 3
    private var db: SQLiteDatabase? = null

    var suffix = ""
        private set
    private var languageCode: String = Locale.getDefault().language
    val isEs: Boolean get() = languageCode == "es"
    val isEn: Boolean get() = languageCode != "es"

    /** Idioma elegido manualmente; null conserva la detección automática anterior. */
    fun setLanguage(context: Context, code: String) {
        require(code == "es" || code == "en") { "Unsupported language: $code" }
        context.applicationContext.getSharedPreferences("mh3db", Context.MODE_PRIVATE)
            .edit().putString("app_language", code).commit()
        languageCode = code
        suffix = if (code == "es") "_es" else ""
    }

    fun init(context: Context) {
        if (db != null) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("mh3db", Context.MODE_PRIVATE)
        val file = app.getDatabasePath(NAME)
        if (!file.exists() || prefs.getInt("db_version", 0) != VERSION) {
            file.parentFile?.mkdirs()
            // Extract to a temp file first so a failed copy never leaves a half-written database marked as valid.
            val tmp = java.io.File(file.path + ".tmp")
            tmp.delete()
            app.assets.open("databases/mh3.db.zip").use { raw ->
                ZipInputStream(raw).use { zip ->
                    check(zip.nextEntry != null) { "mh3.db.zip is empty" }
                    tmp.outputStream().use { out -> zip.copyTo(out) }
                }
            }
            file.delete()
            check(tmp.renameTo(file)) { "Could not move the extracted database into place" }
            prefs.edit().putInt("db_version", VERSION).apply()
        }
        db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        // La selección manual tiene prioridad. Si nunca se eligió, se conserva el comportamiento
        // anterior basado en el idioma del teléfono (incluidos alemán, francés, italiano y japonés).
        languageCode = prefs.getString("app_language", null) ?: Locale.getDefault().language
        suffix = when (languageCode) {
            "es" -> "_es"
            "de" -> "_de"
            "fr" -> "_fr"
            "it" -> "_it"
            "ja" -> "_ja"
            else -> ""
        }
    }

    /** Column translated to the device language, falling back to English when empty. */
    fun loc(col: String): String =
        if (suffix.isEmpty()) col else "COALESCE(NULLIF($col$suffix,''),$col)"

    fun <T> query(sql: String, vararg args: Any, map: (Cursor) -> T): List<T> {
        val out = ArrayList<T>()
        val params = Array(args.size) { args[it].toString() }
        db!!.rawQuery(sql, params).use { c ->
            while (c.moveToNext()) out.add(map(c))
        }
        return out
    }
}

fun Cursor.str(i: Int): String = getString(i) ?: ""
