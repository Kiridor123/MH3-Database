package com.mh4u.database.data

import android.database.Cursor
import com.mh4u.database.data.Repo.ref
import java.text.Normalizer

/** Valor "sin dato" para enteros que pueden ser negativos de verdad (afinidad, resistencias). */
const val NO_DATA = Int.MIN_VALUE

/** Origen de cada equipo de camarada (columna region_scope de palico_item_metadata). */
object PalicoScope {
    const val WESTERN = "MH4U_western_catalog"
    const val JAPANESE = "MH4G_Japanese_only_unconfirmed_in_western_MH4U"
    const val LEGACY = "legacy_app_version_unverified"
    fun rank(scope: String) = when (scope) { WESTERN -> 0; JAPANESE -> 1; else -> 2 }
}

/**
 * Arma de camarada. -1 significa desconocido en [melee], [ranged], [sharp], [balance], [blunt] (0 cortante, 1 contundente),
 * [cost], [attackGeneric] y [elementValue]; [NO_DATA] en [affMelee], [affRanged] y [defense].
 */
data class PalicoWeapon(
    val ref: Ref, val melee: Int, val ranged: Int, val affMelee: Int, val affRanged: Int,
    val sharp: Int, val balance: Int, val blunt: Int, val cost: Int, val desc: String,
    val attackGeneric: Int, val element: String, val elementValue: Int, val defense: Int,
    val scope: String, val status: String, val note: String,
)

/** Armadura de camarada. [NO_DATA] = pendiente (nunca se muestra como 0). [sub] es "Head" o "Body". */
data class PalicoArmor(
    val ref: Ref, val defense: Int, val res: List<Int>, val targetBias: String, val health: Int, val cost: Int,
    val sub: String, val scope: String, val status: String, val note: String, val materialsText: String,
)

/** Resultado de la búsqueda general. [kind] se lee con [SearchKind]. */
data class SearchHit(val kind: Int, val id: Long, val title: String, val sub: String, val ref: Ref?)

object SearchKind {
    const val MONSTER = 0
    const val ITEM = 1
    const val WEAPON = 2
    const val ARMOR = 3
    const val QUEST = 4
    const val LOCATION = 5
    const val SKILL = 6
    const val PALICO_WEAPON = 7
    const val PALICO_ARMOR = 8
}

private val diacritics = Regex("\\p{Mn}+")

/** Minúsculas y sin acentos, para buscar "pocion" y encontrar "Poción". */
fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(diacritics, "").lowercase()

object Repo3 {
    // ---------- Camaradas ----------
    // Lista: sin descripción ni notas (detail = false). Ficha: se piden por id (detail = true). Nunca una consulta por fila.
    private fun weaponSql(where: String, detail: Boolean) =
        "SELECT ${Repo.ref()}, " +
            "COALESCE(w.attack_melee,-1), COALESCE(w.attack_ranged,-1), COALESCE(w.affinity_melee,$NO_DATA), COALESCE(w.affinity_ranged,$NO_DATA), " +
            "COALESCE(w.sharpness,-1), COALESCE(w.balance,-1), COALESCE(w.blunt,-1), COALESCE(w.creation_cost,-1), " +
            (if (detail) Db.loc("i.description") else "''") + ", " +
            "COALESCE(w.attack_generic,-1), COALESCE(w.element,''), COALESCE(w.element_value,-1), COALESCE(w.defense,$NO_DATA), " +
            "COALESCE(m.region_scope,'${PalicoScope.LEGACY}'), COALESCE(m.stats_status,''), " +
            (if (detail) "COALESCE(m.verification_note,'')" else "''") + " " +
            "FROM palico_weapons w JOIN items i ON i._id=w._id LEFT JOIN palico_item_metadata m ON m.item_id=w._id " +
            "WHERE $where ORDER BY w._id"

    // Índices del Cursor: 0-4 ref, 5 melee, 6 ranged, 7 affMelee, 8 affRanged, 9 sharp, 10 balance, 11 blunt, 12 cost,
    // 13 desc, 14 attackGeneric, 15 element, 16 elementValue, 17 defense, 18 scope, 19 status, 20 note
    private fun Cursor.palicoWeapon() = PalicoWeapon(
        ref(0), getInt(5), getInt(6), getInt(7), getInt(8), getInt(9), getInt(10), getInt(11), getInt(12), str(13),
        getInt(14), str(15), getInt(16), getInt(17), str(18), str(19), str(20),
    )

    fun palicoWeapons(): List<PalicoWeapon> = Db.query(weaponSql("1=1", false)) { it.palicoWeapon() }
    fun palicoWeapon(id: Long): PalicoWeapon? = Db.query(weaponSql("w._id=?", true), id) { it.palicoWeapon() }.firstOrNull()

    private fun armorSql(where: String, detail: Boolean) =
        "SELECT ${Repo.ref()}, COALESCE(a.defense,$NO_DATA), COALESCE(a.fire_res,$NO_DATA), COALESCE(a.water_res,$NO_DATA), " +
            "COALESCE(a.thunder_res,$NO_DATA), COALESCE(a.ice_res,$NO_DATA), COALESCE(a.dragon_res,$NO_DATA), " +
            "COALESCE(a.target_bias,''), COALESCE(a.health_bonus,$NO_DATA), COALESCE(a.creation_cost,-1), i.sub_type, " +
            "COALESCE(m.region_scope,'${PalicoScope.LEGACY}'), COALESCE(m.stats_status,''), " +
            (if (detail) "COALESCE(m.verification_note,'')" else "''") + ", " +
            (if (detail) "COALESCE(m.materials_text,'')" else "''") + " " +
            "FROM palico_armor a JOIN items i ON i._id=a._id LEFT JOIN palico_item_metadata m ON m.item_id=a._id " +
            "WHERE $where ORDER BY a._id"

    // Índices: 0-4 ref, 5 defensa, 6 fuego, 7 agua, 8 rayo, 9 hielo, 10 dragón (orden de la interfaz), 11 target bias,
    // 12 health bonus, 13 coste, 14 sub_type, 15 scope, 16 status, 17 note, 18 materiales (texto de la fuente)
    private fun Cursor.palicoArmor() = PalicoArmor(
        ref(0), getInt(5), (6..10).map { getInt(it) }, str(11), getInt(12), getInt(13), str(14), str(15), str(16), str(17), str(18),
    )

    fun palicoArmors(): List<PalicoArmor> = Db.query(armorSql("1=1", false)) { it.palicoArmor() }
    fun palicoArmor(id: Long): PalicoArmor? = Db.query(armorSql("a._id=?", true), id) { it.palicoArmor() }.firstOrNull()

    // ---------- Búsqueda general ----------
    /** Texto de la columna sin acentos ni mayúsculas (solo las letras del español). */
    private fun fold(col: String): String {
        var e = "LOWER($col)"
        for ((a, b) in listOf("á" to "a", "é" to "e", "í" to "i", "ó" to "o", "ú" to "u", "ü" to "u", "ñ" to "n")) {
            e = "REPLACE($e,'$a','$b')"
        }
        return e
    }

    private fun like(cols: List<String>) = cols.joinToString(" OR ") { c -> "${fold(c)} LIKE ? ESCAPE '\\'" }

    private fun pattern(q: String) = "%" + plain(q).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    fun search(q: String): List<SearchHit> {
        val p = pattern(q)
        val out = ArrayList<SearchHit>()

        out += Db.query(
            "SELECT _id, ${Db.loc("name")}, icon_name FROM monsters WHERE ${like(listOf(Db.loc("name"), "name"))} ORDER BY 2 LIMIT 30",
            p, p,
        ) { SearchHit(SearchKind.MONSTER, it.getLong(0), it.str(1), "", Ref(it.getLong(0), it.str(1), it.str(2), 0, 0)) }

        // Objetos, armas, armaduras, adornos y camaradas viven en la misma tabla.
        val kinds = mapOf(
            "" to SearchKind.ITEM, "Decoration" to SearchKind.ITEM, "Palico" to SearchKind.ITEM, "Weapon" to SearchKind.WEAPON, "Armor" to SearchKind.ARMOR,
            "PalicoWeapon" to SearchKind.PALICO_WEAPON, "PalicoArmor" to SearchKind.PALICO_ARMOR,
        )
        val rows = Db.query(
            "SELECT ${Repo.ref()}, i.type FROM items i WHERE i.type IN ('','Decoration','Palico','Weapon','Armor','PalicoWeapon','PalicoArmor') " +
                "AND (${like(listOf(Db.loc("i.name"), "i.name"))}) ORDER BY i.type, 2 LIMIT 150",
            p, p,
        ) { c -> c.ref(0) to c.str(5) }
        for ((r, t) in rows) out += SearchHit(kinds[t] ?: SearchKind.ITEM, r.id, r.name, "", r)

        out += Db.query(
            "SELECT _id, ${Db.loc("name")}, hub, stars FROM quests WHERE ${like(listOf(Db.loc("name"), "name"))} ORDER BY 2 LIMIT 40",
            p, p,
        ) { SearchHit(SearchKind.QUEST, it.getLong(0), it.str(1), "${it.getInt(3)}★ ${it.str(2)}", null) }

        out += Db.query(
            "SELECT _id, ${Db.loc("name")} FROM locations WHERE ${like(listOf(Db.loc("name"), "name"))} ORDER BY 2 LIMIT 20",
            p, p,
        ) { SearchHit(SearchKind.LOCATION, it.getLong(0), it.str(1), "", null) }

        out += Db.query(
            "SELECT _id, ${Db.loc("name")} FROM skill_trees WHERE ${like(listOf(Db.loc("name"), "name"))} ORDER BY 2 LIMIT 30",
            p, p,
        ) { SearchHit(SearchKind.SKILL, it.getLong(0), it.str(1), "", null) }

        return out
    }
}
