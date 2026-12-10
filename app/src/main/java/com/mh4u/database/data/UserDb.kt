package com.mh4u.database.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class WishRow(val id: Long, val name: String, val count: Int)
data class AsbRow(val id: Long, val name: String, val pieces: List<Long>, val weapon: Long)

/** Joya engastada en un set: 0-4 = armadura, [ASB_CHARM_SLOT] = amuleto y [ASB_WEAPON_SLOT] = arma. */
data class AsbDeco(val rowId: Long, val slot: Int, val itemId: Long)

/**
 * Amuleto 100% personalizado (el juego no trae tabla de amuletos): ranuras (0-3) y hasta dos habilidades.
 * [skill1]/[skill2] son ids de skill_trees (0 = vacío) y [pts1]/[pts2] sus puntos (pueden ser negativos).
 */
data class CharmRow(val slots: Int = 0, val skill1: Long = 0, val pts1: Int = 0, val skill2: Long = 0, val pts2: Int = 0)

/**
 * Arma personalizada (reliquia hecha a mano, versión 1.5.6). En un set se guarda con el id NEGATIVO (-[id]);
 * los ids positivos siguen siendo armas de la base del juego. [attack] es el ataque que muestra el juego (no el raw).
 */
data class CustomWeaponRow(
    val id: Long, val name: String, val wtype: String, val attack: Int, val affinity: Int,
    val element: String, val elemAtk: Int, val element2: String, val elem2Atk: Int,
    val sharp: String, val slots: Int,
)

/** Armadura personalizada (reliquia hecha a mano). En un set se guarda con el id NEGATIVO (-[id]). [slot] = 0..4 (cabeza..piernas). */
data class CustomArmorRow(
    val id: Long, val name: String, val slot: Int, val def: Int, val maxDef: Int,
    val fire: Int, val water: Int, val thunder: Int, val ice: Int, val dragon: Int, val slots: Int,
    val skill1: Long, val pts1: Int, val skill2: Long, val pts2: Int, val skill3: Long, val pts3: Int,
)

const val ASB_CHARM_SLOT = 5
/** Ranura adicional del arma dentro del constructor de sets. */
const val ASB_WEAPON_SLOT = 6

/** Writable database for what the user creates (wishlists and armor sets). The game data stays read-only. */
object UserDb {
    private var helper: SQLiteOpenHelper? = null
    private val slotCols = listOf("head", "body", "arms", "waist", "legs")

    fun init(context: Context) {
        if (helper != null) return
        helper = object : SQLiteOpenHelper(context.applicationContext, "user.db", null, 5) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE wishlist(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
                db.execSQL("CREATE TABLE wishlist_item(_id INTEGER PRIMARY KEY AUTOINCREMENT, wishlist_id INTEGER NOT NULL, item_id INTEGER NOT NULL, qty INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_wishitem_list_item ON wishlist_item(wishlist_id, item_id)")
                db.execSQL(
                    "CREATE TABLE asb_set(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, " +
                        "head INTEGER NOT NULL DEFAULT 0, body INTEGER NOT NULL DEFAULT 0, arms INTEGER NOT NULL DEFAULT 0, " +
                        "waist INTEGER NOT NULL DEFAULT 0, legs INTEGER NOT NULL DEFAULT 0, " +
                        "weapon INTEGER NOT NULL DEFAULT 0)"
                )
                createAsbExtras(db)
                createCustomGear(db)
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
                // v2: index only. User data is never touched.
                if (oldVersion < 2) {
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_wishitem_list_item ON wishlist_item(wishlist_id, item_id)")
                }
                // v3: joyas en los sets y amuleto personalizado. Solo se añaden tablas nuevas; los sets existentes no cambian.
                if (oldVersion < 3) createAsbExtras(db)
                // v4: arma del set. El valor 0 conserva los sets antiguos sin arma seleccionada.
                if (oldVersion < 4) {
                    db.execSQL("ALTER TABLE asb_set ADD COLUMN weapon INTEGER NOT NULL DEFAULT 0")
                }
                // v5: armas y armaduras personalizadas (solo tablas nuevas; nada de lo anterior cambia).
                if (oldVersion < 5) createCustomGear(db)
            }

            private fun createCustomGear(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS custom_weapon(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, " +
                        "wtype TEXT NOT NULL, attack INTEGER NOT NULL DEFAULT 0, affinity INTEGER NOT NULL DEFAULT 0, " +
                        "element TEXT NOT NULL DEFAULT '', elem_atk INTEGER NOT NULL DEFAULT 0, " +
                        "element2 TEXT NOT NULL DEFAULT '', elem2_atk INTEGER NOT NULL DEFAULT 0, " +
                        "sharp TEXT NOT NULL DEFAULT '', slots INTEGER NOT NULL DEFAULT 0)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS custom_armor(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, " +
                        "slot INTEGER NOT NULL DEFAULT 0, def INTEGER NOT NULL DEFAULT 0, max_def INTEGER NOT NULL DEFAULT 0, " +
                        "fire INTEGER NOT NULL DEFAULT 0, water INTEGER NOT NULL DEFAULT 0, thunder INTEGER NOT NULL DEFAULT 0, " +
                        "ice INTEGER NOT NULL DEFAULT 0, dragon INTEGER NOT NULL DEFAULT 0, slots INTEGER NOT NULL DEFAULT 0, " +
                        "skill1 INTEGER NOT NULL DEFAULT 0, pts1 INTEGER NOT NULL DEFAULT 0, " +
                        "skill2 INTEGER NOT NULL DEFAULT 0, pts2 INTEGER NOT NULL DEFAULT 0, " +
                        "skill3 INTEGER NOT NULL DEFAULT 0, pts3 INTEGER NOT NULL DEFAULT 0)"
                )
            }

            private fun createAsbExtras(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS asb_deco(_id INTEGER PRIMARY KEY AUTOINCREMENT, set_id INTEGER NOT NULL, " +
                        "slot INTEGER NOT NULL, item_id INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_asbdeco_set ON asb_deco(set_id, slot)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS asb_charm(set_id INTEGER PRIMARY KEY, slots INTEGER NOT NULL DEFAULT 0, " +
                        "skill1 INTEGER NOT NULL DEFAULT 0, pts1 INTEGER NOT NULL DEFAULT 0, " +
                        "skill2 INTEGER NOT NULL DEFAULT 0, pts2 INTEGER NOT NULL DEFAULT 0)"
                )
            }
        }
    }

    private val db: SQLiteDatabase get() = helper!!.writableDatabase

    private fun <T> q(sql: String, vararg args: Any, map: (Cursor) -> T): List<T> {
        val out = ArrayList<T>()
        db.rawQuery(sql, Array(args.size) { args[it].toString() }).use { c ->
            while (c.moveToNext()) out.add(map(c))
        }
        return out
    }

    // ---------- Wishlists ----------
    fun wishlists(): List<WishRow> = q(
        "SELECT w._id, w.name, COALESCE(SUM(i.qty),0) FROM wishlist w " +
            "LEFT JOIN wishlist_item i ON i.wishlist_id=w._id GROUP BY w._id ORDER BY w._id"
    ) { WishRow(it.getLong(0), it.getString(1) ?: "", it.getInt(2)) }

    fun wishlistName(id: Long): String =
        q("SELECT name FROM wishlist WHERE _id=?", id) { it.getString(0) ?: "" }.firstOrNull() ?: ""

    fun createWishlist(name: String): Long =
        db.insert("wishlist", null, ContentValues().apply { put("name", name) })

    fun deleteWishlist(id: Long) {
        db.delete("wishlist_item", "wishlist_id=?", arrayOf(id.toString()))
        db.delete("wishlist", "_id=?", arrayOf(id.toString()))
    }

    fun wishlistItems(id: Long): List<Pair<Long, Int>> = q(
        "SELECT item_id, qty FROM wishlist_item WHERE wishlist_id=? ORDER BY _id", id
    ) { it.getLong(0) to it.getInt(1) }

    /** Adds [delta] units of an item; the row disappears when the quantity reaches zero. */
    fun addItem(listId: Long, itemId: Long, delta: Int) {
        val d = db
        d.beginTransaction()
        try {
            val cur = q("SELECT qty FROM wishlist_item WHERE wishlist_id=? AND item_id=?", listId, itemId) { it.getInt(0) }.firstOrNull()
            if (cur == null) {
                if (delta > 0) {
                    d.insert("wishlist_item", null, ContentValues().apply {
                        put("wishlist_id", listId); put("item_id", itemId); put("qty", delta)
                    })
                }
            } else {
                val n = cur + delta
                if (n <= 0) {
                    d.delete("wishlist_item", "wishlist_id=? AND item_id=?", arrayOf(listId.toString(), itemId.toString()))
                } else {
                    d.update("wishlist_item", ContentValues().apply { put("qty", n) }, "wishlist_id=? AND item_id=?", arrayOf(listId.toString(), itemId.toString()))
                }
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------- Armor sets ----------
    private fun asbMap(c: Cursor) = AsbRow(
        c.getLong(0), c.getString(1) ?: "", (2..6).map { c.getLong(it) }, c.getLong(7),
    )

    fun asbSets(): List<AsbRow> =
        q("SELECT _id, name, head, body, arms, waist, legs, weapon FROM asb_set ORDER BY _id") { asbMap(it) }

    fun asbSet(id: Long): AsbRow? =
        q("SELECT _id, name, head, body, arms, waist, legs, weapon FROM asb_set WHERE _id=?", id) { asbMap(it) }.firstOrNull()

    fun createAsb(name: String): Long =
        db.insert("asb_set", null, ContentValues().apply { put("name", name) })

    fun deleteAsb(id: Long) {
        val d = db
        d.beginTransaction()
        try {
            d.delete("asb_deco", "set_id=?", arrayOf(id.toString()))
            d.delete("asb_charm", "set_id=?", arrayOf(id.toString()))
            d.delete("asb_set", "_id=?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    /** Cambia la pieza de un hueco. Las joyas del hueco se quitan: la pieza nueva puede tener otras ranuras. */
    fun setAsbPiece(id: Long, slot: Int, itemId: Long) {
        val d = db
        d.beginTransaction()
        try {
            d.execSQL("UPDATE asb_set SET ${slotCols[slot]}=? WHERE _id=?", arrayOf<Any>(itemId, id))
            d.delete("asb_deco", "set_id=? AND slot=?", arrayOf(id.toString(), slot.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    /** Cambiar el arma elimina sus joyas anteriores: sus ranuras pueden tener otra capacidad. */
    fun setAsbWeapon(id: Long, weaponId: Long) {
        val d = db
        d.beginTransaction()
        try {
            val previous = q("SELECT weapon FROM asb_set WHERE _id=?", id) { it.getLong(0) }.firstOrNull()
            if (previous != weaponId) {
                d.execSQL("UPDATE asb_set SET weapon=? WHERE _id=?", arrayOf<Any>(weaponId, id))
                d.delete("asb_deco", "set_id=? AND slot=?", arrayOf(id.toString(), ASB_WEAPON_SLOT.toString()))
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------- Joyas y amuleto del set ----------
    fun asbDecos(setId: Long): List<AsbDeco> = q(
        "SELECT _id, slot, item_id FROM asb_deco WHERE set_id=? ORDER BY slot, _id", setId
    ) { AsbDeco(it.getLong(0), it.getInt(1), it.getLong(2)) }

    fun addAsbDeco(setId: Long, slot: Int, itemId: Long) {
        db.insert("asb_deco", null, ContentValues().apply {
            put("set_id", setId); put("slot", slot); put("item_id", itemId)
        })
    }

    fun removeAsbDeco(rowId: Long) {
        db.delete("asb_deco", "_id=?", arrayOf(rowId.toString()))
    }

    fun asbCharm(setId: Long): CharmRow = q(
        "SELECT slots, skill1, pts1, skill2, pts2 FROM asb_charm WHERE set_id=?", setId
    ) { CharmRow(it.getInt(0), it.getLong(1), it.getInt(2), it.getLong(3), it.getInt(4)) }.firstOrNull() ?: CharmRow()

    /** Guarda el amuleto. Si se reducen las ranuras, se quitan las joyas del amuleto (ya no caben). */
    fun saveAsbCharm(setId: Long, c: CharmRow) {
        val d = db
        d.beginTransaction()
        try {
            val before = asbCharm(setId)
            d.replace("asb_charm", null, ContentValues().apply {
                put("set_id", setId); put("slots", c.slots.coerceIn(0, 3))
                put("skill1", c.skill1); put("pts1", c.pts1); put("skill2", c.skill2); put("pts2", c.pts2)
            })
            if (c.slots < before.slots) d.delete("asb_deco", "set_id=? AND slot=?", arrayOf(setId.toString(), ASB_CHARM_SLOT.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------- Armas y armaduras personalizadas (1.5.6) ----------
    private fun cwMap(c: Cursor) = CustomWeaponRow(
        c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3), c.getInt(4),
        c.getString(5) ?: "", c.getInt(6), c.getString(7) ?: "", c.getInt(8), c.getString(9) ?: "", c.getInt(10),
    )

    private const val CW_COLS = "_id, name, wtype, attack, affinity, element, elem_atk, element2, elem2_atk, sharp, slots"

    fun customWeapons(): List<CustomWeaponRow> = q("SELECT $CW_COLS FROM custom_weapon ORDER BY _id") { cwMap(it) }

    fun customWeapon(id: Long): CustomWeaponRow? =
        q("SELECT $CW_COLS FROM custom_weapon WHERE _id=?", id) { cwMap(it) }.firstOrNull()

    /** Crea (id = 0) o actualiza el arma. Devuelve su id. Si se reducen las ranuras, se quitan las joyas de los sets que la usan. */
    fun saveCustomWeapon(w: CustomWeaponRow): Long {
        val d = db
        d.beginTransaction()
        try {
            val v = ContentValues().apply {
                put("name", w.name.trim().ifBlank { "Arma personalizada" }); put("wtype", w.wtype)
                put("attack", w.attack.coerceIn(0, 9999)); put("affinity", w.affinity.coerceIn(-100, 100))
                put("element", w.element); put("elem_atk", w.elemAtk.coerceIn(0, 9999))
                put("element2", w.element2); put("elem2_atk", w.elem2Atk.coerceIn(0, 9999))
                put("sharp", w.sharp); put("slots", w.slots.coerceIn(0, 3))
            }
            val id: Long
            if (w.id <= 0L) {
                id = d.insert("custom_weapon", null, v)
            } else {
                val before = customWeapon(w.id)
                d.update("custom_weapon", v, "_id=?", arrayOf(w.id.toString()))
                id = w.id
                if (before != null && w.slots < before.slots) {
                    d.execSQL(
                        "DELETE FROM asb_deco WHERE slot=? AND set_id IN (SELECT _id FROM asb_set WHERE weapon=?)",
                        arrayOf<Any>(ASB_WEAPON_SLOT, -id),
                    )
                }
            }
            d.setTransactionSuccessful()
            return id
        } finally {
            d.endTransaction()
        }
    }

    /** Borra el arma y la quita de los sets que la usaban (junto con sus joyas). */
    fun deleteCustomWeapon(id: Long) {
        val d = db
        d.beginTransaction()
        try {
            d.execSQL(
                "DELETE FROM asb_deco WHERE slot=? AND set_id IN (SELECT _id FROM asb_set WHERE weapon=?)",
                arrayOf<Any>(ASB_WEAPON_SLOT, -id),
            )
            d.execSQL("UPDATE asb_set SET weapon=0 WHERE weapon=?", arrayOf<Any>(-id))
            d.delete("custom_weapon", "_id=?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    private fun caMap(c: Cursor) = CustomArmorRow(
        c.getLong(0), c.getString(1) ?: "", c.getInt(2), c.getInt(3), c.getInt(4),
        c.getInt(5), c.getInt(6), c.getInt(7), c.getInt(8), c.getInt(9), c.getInt(10),
        c.getLong(11), c.getInt(12), c.getLong(13), c.getInt(14), c.getLong(15), c.getInt(16),
    )

    private const val CA_COLS =
        "_id, name, slot, def, max_def, fire, water, thunder, ice, dragon, slots, skill1, pts1, skill2, pts2, skill3, pts3"

    fun customArmors(): List<CustomArmorRow> = q("SELECT $CA_COLS FROM custom_armor ORDER BY slot, _id") { caMap(it) }

    fun customArmor(id: Long): CustomArmorRow? =
        q("SELECT $CA_COLS FROM custom_armor WHERE _id=?", id) { caMap(it) }.firstOrNull()

    fun customArmorsByIds(ids: List<Long>): Map<Long, CustomArmorRow> {
        if (ids.isEmpty()) return emptyMap()
        return q("SELECT $CA_COLS FROM custom_armor WHERE _id IN (${ids.joinToString(",")})") { caMap(it) }.associateBy { a -> a.id }
    }

    private val slotColNames get() = slotCols

    /** Crea (id = 0) o actualiza la pieza. Si cambia de hueco o se reducen las ranuras, se limpian los sets que la usan. */
    fun saveCustomArmor(a: CustomArmorRow): Long {
        val d = db
        d.beginTransaction()
        try {
            val v = ContentValues().apply {
                put("name", a.name.trim().ifBlank { "Armadura personalizada" }); put("slot", a.slot.coerceIn(0, 4))
                put("def", a.def.coerceIn(0, 9999)); put("max_def", maxOf(a.maxDef, a.def).coerceIn(0, 9999))
                put("fire", a.fire.coerceIn(-99, 99)); put("water", a.water.coerceIn(-99, 99))
                put("thunder", a.thunder.coerceIn(-99, 99)); put("ice", a.ice.coerceIn(-99, 99))
                put("dragon", a.dragon.coerceIn(-99, 99)); put("slots", a.slots.coerceIn(0, 3))
                put("skill1", a.skill1); put("pts1", a.pts1); put("skill2", a.skill2); put("pts2", a.pts2)
                put("skill3", a.skill3); put("pts3", a.pts3)
            }
            val id: Long
            if (a.id <= 0L) {
                id = d.insert("custom_armor", null, v)
            } else {
                val before = customArmor(a.id)
                d.update("custom_armor", v, "_id=?", arrayOf(a.id.toString()))
                id = a.id
                if (before != null) {
                    if (before.slot != a.slot) {
                        // Cambió de hueco: sale del hueco anterior de todos los sets.
                        clearCustomPiece(d, -id, before.slot)
                    } else if (a.slots < before.slots) {
                        d.execSQL(
                            "DELETE FROM asb_deco WHERE slot=? AND set_id IN (SELECT _id FROM asb_set WHERE ${slotColNames[a.slot]}=?)",
                            arrayOf<Any>(a.slot, -id),
                        )
                    }
                }
            }
            d.setTransactionSuccessful()
            return id
        } finally {
            d.endTransaction()
        }
    }

    private fun clearCustomPiece(d: SQLiteDatabase, pieceId: Long, slot: Int) {
        val col = slotColNames[slot]
        d.execSQL(
            "DELETE FROM asb_deco WHERE slot=? AND set_id IN (SELECT _id FROM asb_set WHERE $col=?)",
            arrayOf<Any>(slot, pieceId),
        )
        d.execSQL("UPDATE asb_set SET $col=0 WHERE $col=?", arrayOf<Any>(pieceId))
    }

    fun deleteCustomArmor(id: Long) {
        val d = db
        d.beginTransaction()
        try {
            val a = customArmor(id)
            if (a != null) clearCustomPiece(d, -id, a.slot)
            d.delete("custom_armor", "_id=?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }
}
