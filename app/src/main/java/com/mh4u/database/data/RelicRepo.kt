package com.mh4u.database.data

import com.mh4u.database.data.Repo.ref
import android.database.Cursor

/*
 * Datos de la versión 1.5.5: reliquias (armas y armaduras), misiones de expedición y trueques del Abuelo Verdurita.
 * Las tablas (relic_*, expedition_*, ve_*) viven dentro de la base principal mh4u.db. Los monstruos, objetos, zonas
 * y misiones se enlazan con las tablas de la app (app_monster_id, app_item_id, location_id, quest_id): así los
 * nombres salen en español y se puede abrir su ficha. Lo que no se pueda enlazar cae al nombre en inglés.
 */

/** Monstruo de una reliquia: [appId] es el id en la tabla monsters (0 si no hay enlace). */
data class RelicMon(val appId: Long, val name: String, val icon: String)

data class RelicType(val id: Long, val name: String, val en: String)
data class RelicWeapon(val typeId: Long, val name: String, val monsters: List<RelicMon>)

data class RelicArmorGroup(val id: Long, val order: Int, val monsters: List<RelicMon>)
data class RelicArmorModel(val seriesId: Long, val groupId: Long, val variant: String, val set1: String, val set2: String)
data class RelicArmorData(
    val series: List<Pair<Long, String>>,
    val groups: List<RelicArmorGroup>,
    val models: List<RelicArmorModel>,
)

data class RelicInfo(val section: String, val title: String, val text: String)

/** Desbloqueo de un monstruo en las expediciones: la misión que hay que completar. [questId] = 0 si no hay ficha. */
data class ExpUnlock(
    val rank: String, val monster: RelicMon, val source: String, val stars: String,
    val questName: String, val questId: Long,
)

/** Al cazar [hunted] en una expedición hay [pct]% de recibir una misión de gremio contra [received] (nivel inicial [level]). */
data class ExpGuild(
    val hunted: RelicMon, val condition: String, val received: RelicMon, val pct: Int, val level: Int,
)

data class VeArea(val id: Long, val name: String)

/** Un trueque: lo que se entrega, lo que se recibe y la cantidad. El id 0 significa que el objeto no está en la base de la app. */
data class VeTrade(
    val areaId: Long, val areaName: String,
    val give: Ref, val receive: Ref, val qty: Int,
)

object RelicRepo {
    private fun monSql(rm: String = "rm", m: String = "m") =
        "COALESCE($m._id, 0), COALESCE(${Db.loc("$m.name")}, $rm.name_en), COALESCE($m.icon_name, '')"

    private fun Cursor.relicMon(o: Int) = RelicMon(getLong(o), str(o + 1), str(o + 2))

    // ---------- Texto explicativo ----------
    fun info(): List<RelicInfo> = Db.query(
        if (Db.isEs) "SELECT section, COALESCE(title_es, ''), text_es FROM relic_info ORDER BY section, sort_order"
        else "SELECT section, COALESCE(title_en, ''), text_en FROM relic_info ORDER BY section, sort_order"
    ) { RelicInfo(it.str(0), it.str(1), it.str(2)) }

    // ---------- Armas reliquia ----------
    fun weaponTypes(): List<RelicType> = Db.query(
        "SELECT id, ${if (Db.isEs) "name_es" else "name_en"}, name_en FROM relic_weapon_types ORDER BY sort_order"
    ) { RelicType(it.getLong(0), it.str(1), it.str(2)) }

    /** Las 87 reliquias con los monstruos que las dan. Dos consultas pequeñas, agrupadas aquí. */
    fun weapons(): List<RelicWeapon> {
        val mons = HashMap<Long, MutableList<RelicMon>>()
        Db.query(
            "SELECT wm.weapon_id, ${monSql()} FROM relic_weapon_monsters wm " +
                "JOIN relic_monsters rm ON rm.id=wm.monster_id LEFT JOIN monsters m ON m._id=rm.app_monster_id " +
                "ORDER BY wm.weapon_id, 3"
        ) { c -> c.getLong(0) to c.relicMon(1) }.forEach { (w, m) -> mons.getOrPut(w) { ArrayList() }.add(m) }
        return Db.query(
            "SELECT w.id, w.weapon_type_id, ${if (Db.isEs) "COALESCE(NULLIF(w.name_es,''), w.name_en)" else "w.name_en"} " +
                "FROM relic_weapons w JOIN relic_weapon_types t ON t.id=w.weapon_type_id ORDER BY t.sort_order, w.sort_order"
        ) { c -> RelicWeapon(c.getLong(1), c.str(2), mons[c.getLong(0)].orEmpty()) }
    }

    // ---------- Armaduras reliquia ----------
    fun armor(): RelicArmorData {
        val series = Db.query("SELECT id, name_en FROM relic_armor_series ORDER BY sort_order") { it.getLong(0) to it.str(1) }
        val gm = HashMap<Long, MutableList<RelicMon>>()
        Db.query(
            "SELECT gm.group_id, ${monSql()} FROM relic_armor_group_monsters gm " +
                "JOIN relic_monsters rm ON rm.id=gm.monster_id LEFT JOIN monsters m ON m._id=rm.app_monster_id ORDER BY gm.group_id, 3"
        ) { c -> c.getLong(0) to c.relicMon(1) }.forEach { (g, m) -> gm.getOrPut(g) { ArrayList() }.add(m) }
        val groups = Db.query("SELECT id, sort_order FROM relic_armor_groups ORDER BY sort_order") {
            RelicArmorGroup(it.getLong(0), it.getInt(1), gm[it.getLong(0)].orEmpty())
        }
        val models = Db.query(
            "SELECT series_id, group_id, variant, set_1, COALESCE(set_2, '') FROM relic_armor_models ORDER BY series_id, group_id, variant"
        ) { RelicArmorModel(it.getLong(0), it.getLong(1), it.str(2), it.str(3), it.str(4)) }
        return RelicArmorData(series, groups, models)
    }

    // ---------- Misiones de expedición ----------
    fun unlocks(): List<ExpUnlock> = Db.query(
        "SELECT e.expedition_rank, ${monSql()}, e.quest_source, e.quest_stars, " +
            "COALESCE(${Db.loc("q.name")}, e.quest_name), COALESCE(q._id, 0) " +
            "FROM expedition_unlocks e JOIN relic_monsters rm ON rm.id=e.monster_id " +
            "LEFT JOIN monsters m ON m._id=rm.app_monster_id LEFT JOIN quests q ON q._id=e.quest_id ORDER BY e.id"
    ) { c -> ExpUnlock(c.str(0), c.relicMon(1), c.str(4), c.str(5), c.str(6), c.getLong(7)) }

    fun guildQuests(): List<ExpGuild> = Db.query(
        "SELECT ${monSql("h", "hm")}, g.hunted_condition, ${monSql("r", "rmm")}, g.probability_pct, g.initial_level " +
            "FROM expedition_guild_quests g " +
            "JOIN relic_monsters h ON h.id=g.hunted_monster_id LEFT JOIN monsters hm ON hm._id=h.app_monster_id " +
            "JOIN relic_monsters r ON r.id=g.received_monster_id LEFT JOIN monsters rmm ON rmm._id=r.app_monster_id " +
            "ORDER BY 2, g.hunted_condition, g.probability_pct DESC, g.id"
    ) { c -> ExpGuild(c.relicMon(0), c.str(3), c.relicMon(4), c.getInt(7), c.getInt(8)) }

    // ---------- Abuelo Verdurita ----------
    fun veAreas(): List<VeArea> = Db.query(
        "SELECT id, ${if (Db.isEs) "COALESCE(NULLIF(name_es,''), name_en)" else "name_en"} FROM ve_areas ORDER BY sort_order"
    ) { VeArea(it.getLong(0), it.str(1)) }

    /** Todos los trueques (126). Los objetos salen de la tabla items con su icono y su nombre en español. */
    fun veTrades(): List<VeTrade> = Db.query(
        "SELECT a.id, ${if (Db.isEs) "COALESCE(NULLIF(a.name_es,''), a.name_en)" else "a.name_en"}, " +
            "${itemSql("ig", "gi")}, ${itemSql("ir", "ri")}, v.quantity " +
            "FROM ve_trades v JOIN ve_areas a ON a.id=v.area_id " +
            "JOIN ve_items gi ON gi.id=v.item_given_id LEFT JOIN items ig ON ig._id=gi.app_item_id " +
            "JOIN ve_items ri ON ri.id=v.item_received_id LEFT JOIN items ir ON ir._id=ri.app_item_id " +
            "ORDER BY a.sort_order, v.sort_order"
    ) { c -> VeTrade(c.getLong(0), c.str(1), c.ref(2), c.ref(7), c.getInt(12)) }

    /** Columnas de un objeto (5): id, nombre, icono, color, rareza. Si no hay enlace, el nombre cae al inglés de ve_items. */
    private fun itemSql(i: String, v: String) =
        "COALESCE($i._id, 0), COALESCE(${Db.loc("$i.name")}, $v.name_en), COALESCE($i.icon_name, ''), " +
            "COALESCE($i.icon_color, 0), COALESCE($i.rarity, 1)"
}
