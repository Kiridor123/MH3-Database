package com.mh4u.database.data

import android.database.Cursor

/** Reference to an item (id, name and what is needed to draw its icon). */
data class Ref(val id: Long, val name: String, val icon: String, val color: Int, val rarity: Int)

/** Fila de la lista de objetos: [alt] es el nombre en inglés (se muestra en los objetos de los DLC japoneses). */
data class ItemRow(val ref: Ref, val alt: String)

data class Mon(val id: Long, val name: String, val icon: String, val small: Boolean)
data class Weak(val state: String, val v: Map<String, Int>)
/** Zona de un monstruo. [cond] es el estado (Enfurecido, Parte rota…); [v] = corte, impacto, disparo, fuego, agua, hielo, rayo, dragón, KO. */
data class Dmg(val part: String, val cond: String, val v: List<Int>)

/** Resistencia a un estado: [key] = Poison, Sleep, Para, KO, Exhaust, Mount, Jump o Blast. */
data class Tolerance(val key: String, val initial: Int, val increase: Int, val max: Int, val duration: Int, val damage: Int)
data class Habitat(val location: String, val start: Int, val move: String, val rest: Int)
data class Drop(val item: Ref, val cond: String, val stack: Int, val pct: Int)
data class QuestRow(val id: Long, val name: String, val hub: String, val stars: Int, val rank: String, val extra: String)
data class ItemFull(val ref: Ref, val desc: String, val carry: Int, val buy: String, val sell: Int, val type: String)
data class Combo(val result: Ref, val pct: Int, val qty: Int, val a: Ref, val b: Ref)
data class MonDrop(val monId: Long, val name: String, val icon: String, val rank: String, val cond: String, val stack: Int, val pct: Int)
data class GatherRow(val location: String, val area: String, val site: String, val rank: String, val fixed: Boolean, val rare: Boolean, val qty: Int, val pct: Int)
data class Family(val id: Long, val name: String, val rarity: Int, val hunter: Int)
data class Piece(
    val ref: Ref, val slot: String, val slots: Int, val def: Int, val maxDef: Int,
    val fire: Int, val water: Int, val thunder: Int, val ice: Int, val dragon: Int,
)
data class SkillPts(val treeId: Long, val name: String, val pts: Int)
data class Comp(val type: String, val item: Ref, val qty: Int, val key: Boolean)
data class FamComp(val pieceId: Long, val comp: Comp)
data class SkillRow(val name: String, val req: Int, val desc: String)
data class SkillArmor(val piece: Piece, val pts: Int)
data class SkillDeco(val ref: Ref, val slots: Int, val pts: Int)

object Repo {
    internal fun ref(a: String = "i") =
        "$a._id, ${Db.loc("$a.name")}, $a.icon_name, $a.icon_color, $a.rarity"

    internal fun Cursor.ref(o: Int = 0) =
        Ref(getLong(o), str(o + 1), str(o + 2), getInt(o + 3), getInt(o + 4))

    // ---------- Monsters ----------
    fun monsters(): List<Mon> = Db.query(
        "SELECT _id, ${Db.loc("name")}, icon_name, class FROM monsters ORDER BY 2"
    ) { Mon(it.getLong(0), it.str(1), it.str(2), it.str(3) == "1") }

    fun monster(id: Long): Mon? = Db.query(
        "SELECT _id, ${Db.loc("name")}, icon_name, class FROM monsters WHERE _id=?", id
    ) { Mon(it.getLong(0), it.str(1), it.str(2), it.str(3) == "1") }.firstOrNull()

    val weakKeys = listOf(
        "fire", "water", "thunder", "ice", "dragon", "poison", "paralysis", "sleep",
        "pitfall_trap", "shock_trap", "flash_bomb", "sonic_bomb", "dung_bomb", "meat",
    )

    fun weaknesses(id: Long): List<Weak> = Db.query(
        "SELECT state, ${weakKeys.joinToString(",")} FROM monster_weakness WHERE monster_id=? ORDER BY _id", id
    ) { c -> Weak(c.str(0), weakKeys.withIndex().associate { (i, k) -> k to c.getInt(i + 1) }) }

    fun ailments(id: Long): List<String> = Db.query(
        "SELECT ailment FROM monster_ailment WHERE monster_id=? ORDER BY _id", id
    ) { it.str(0) }

    fun habitats(id: Long): List<Habitat> = Db.query(
        "SELECT ${Db.loc("l.name")}, h.start_area, h.move_area, h.rest_area " +
            "FROM monster_habitat h JOIN locations l ON l._id=h.location_id WHERE h.monster_id=? ORDER BY l._id", id
    ) { Habitat(it.str(0), it.getInt(1), it.str(2), it.getInt(3)) }

    /** Zonas sin estado primero y luego las de estado (como en la guía de referencia). */
    fun damage(id: Long): List<Dmg> {
        val part = if (Db.isEs) "part_es" else "part_en"
        val cond = if (Db.isEs) "cond_es" else "cond_en"
        return Db.query(
            "SELECT $part, $cond, cut, impact, shot, fire, water, ice, thunder, dragon, ko " +
                "FROM monster_damage WHERE monster_id=? ORDER BY (cond_en<>''), _id", id
        ) { c -> Dmg(c.str(0), c.str(1), (2..10).map { c.getInt(it) }) }
    }

    fun tolerances(id: Long): List<Tolerance> = Db.query(
        "SELECT status, initial, increase, \"max\", duration, damage FROM monster_status WHERE monster_id=? ORDER BY _id", id
    ) { Tolerance(it.str(0), it.getInt(1), it.getInt(2), it.getInt(3), it.getInt(4), it.getInt(5)) }

    fun drops(monId: Long, rank: String): List<Drop> = Db.query(
        "SELECT ${ref()}, h.condition, h.stack_size, h.percentage FROM hunting_rewards h " +
            "JOIN items i ON i._id=h.item_id WHERE h.monster_id=? AND h.rank=? ORDER BY h._id", monId, rank
    ) { Drop(it.ref(), it.str(5), it.getInt(6), it.getInt(7)) }

    fun monsterQuests(id: Long): List<QuestRow> = Db.query(
        "SELECT q._id, ${Db.loc("q.name")}, q.hub, q.stars, q.rank FROM monster_to_quest m " +
            "JOIN quests q ON q._id=m.quest_id WHERE m.monster_id=? ORDER BY q.hub, q.rank, q.stars", id
    ) { QuestRow(it.getLong(0), it.str(1), it.str(2), it.getInt(3), it.str(4), "") }

    // ---------- Items ----------
    /** Objetos de una sección: "" = normales, "quest" = de misión, "jp_dlc" = DLC de la versión japonesa. */
    fun itemRows(category: String): List<ItemRow> = Db.query(
        "SELECT ${ref()}, i.name FROM items i WHERE i.type='' AND i.category=? ORDER BY 2", category
    ) { ItemRow(it.ref(), it.str(5)) }

    fun item(id: Long): ItemFull? = Db.query(
        "SELECT ${ref()}, ${Db.loc("i.description")}, i.carry_capacity, i.buy, i.sell, i.type FROM items i WHERE i._id=?", id
    ) { ItemFull(it.ref(), it.str(5), it.getInt(6), it.str(7), it.getInt(8), it.str(9)) }.firstOrNull()

    internal fun comboSql(where: String, order: String = "c.percentage DESC") =
        "SELECT ${ref("r")}, c.percentage, c.amount_made_min, ${ref("a")}, ${ref("b")} FROM combining c " +
            "JOIN items r ON r._id=c.created_item_id JOIN items a ON a._id=c.item_1_id " +
            "JOIN items b ON b._id=c.item_2_id WHERE $where ORDER BY $order"

    private fun Cursor.combo() = Combo(ref(0), getInt(5), getInt(6), ref(7), ref(12))

    fun combosMaking(id: Long): List<Combo> = Db.query(comboSql("c.created_item_id=?"), id) { it.combo() }
    fun combosUsing(id: Long): List<Combo> =
        Db.query(comboSql("(c.item_1_id=? OR c.item_2_id=?)"), id, id) { it.combo() }

    fun itemDrops(id: Long): List<MonDrop> = Db.query(
        "SELECT m._id, ${Db.loc("m.name")}, m.icon_name, h.rank, h.condition, h.stack_size, h.percentage " +
            "FROM hunting_rewards h JOIN monsters m ON m._id=h.monster_id WHERE h.item_id=? ORDER BY h.rank, m.name", id
    ) { MonDrop(it.getLong(0), it.str(1), it.str(2), it.str(3), it.str(4), it.getInt(5), it.getInt(6)) }

    fun itemQuests(id: Long): List<QuestRow> = Db.query(
        "SELECT q._id, ${Db.loc("q.name")}, q.hub, q.stars, q.rank, r.reward_slot || ' x' || r.stack_size || '  ' || r.percentage || '%' " +
            "FROM quest_rewards r JOIN quests q ON q._id=r.quest_id WHERE r.item_id=? ORDER BY q.hub, q.rank, q.stars", id
    ) { QuestRow(it.getLong(0), it.str(1), it.str(2), it.getInt(3), it.str(4), it.str(5)) }

    fun itemGathering(id: Long): List<GatherRow> = Db.query(
        "SELECT ${Db.loc("l.name")}, g.area, g.site, g.rank, g.fixed, g.rare, g.quantity, g.percentage " +
            "FROM gathering g JOIN locations l ON l._id=g.location_id WHERE g.item_id=? ORDER BY l._id, g.rank", id
    ) { GatherRow(it.str(0), it.str(1), it.str(2), it.str(3), it.getInt(4) == 1, it.getInt(5) == 1, it.getInt(6), it.getInt(7)) }

    fun decoSlots(id: Long): Int? =
        Db.query("SELECT num_slots FROM decorations WHERE _id=?", id) { it.getInt(0) }.firstOrNull()

    fun components(id: Long): List<Comp> = Db.query(
        "SELECT c.type, ${ref()}, c.quantity, c.\"key\" FROM components c " +
            "JOIN items i ON i._id=c.component_item_id WHERE c.created_item_id=? ORDER BY c.type, c._id", id
    ) { Comp(it.str(0), it.ref(1), it.getInt(6), it.str(7).let { k -> k == "1" || k.equals("true", true) }) }

    /** Materials of every piece of an armor family in one query (replaces one query per piece). */
    fun familyComponents(familyId: Long): List<FamComp> = Db.query(
        "SELECT c.created_item_id, c.type, ${ref()}, c.quantity, c.\"key\" FROM components c " +
            "JOIN items i ON i._id=c.component_item_id " +
            "WHERE c.created_item_id IN (SELECT _id FROM armor WHERE family=?) ORDER BY c.type, c._id", familyId
    ) {
        FamComp(it.getLong(0), Comp(it.str(1), it.ref(2), it.getInt(7), it.str(8).let { k -> k == "1" || k.equals("true", true) }))
    }

    /** Family of an armor piece, or -1 when the piece has no family row. */
    fun pieceFamily(id: Long): Long = Db.query(
        "SELECT f._id FROM armor a JOIN armor_families f ON f._id=a.family WHERE a._id=?", id
    ) { it.getLong(0) }.firstOrNull() ?: -1L

    fun itemSkills(ids: List<Long>): Map<Long, List<SkillPts>> {
        if (ids.isEmpty()) return emptyMap()
        val rows = Db.query(
            "SELECT its.item_id, st._id, ${Db.loc("st.name")}, its.point_value FROM item_to_skill_tree its " +
                "JOIN skill_trees st ON st._id=its.skill_tree_id WHERE its.item_id IN (${ids.joinToString(",")}) " +
                "ORDER BY its.point_value DESC"
        ) { Triple(it.getLong(0), it.getLong(1), SkillPts(it.getLong(1), it.str(2), it.getInt(3))) }
        return rows.groupBy({ it.first }, { it.third })
    }

    // ---------- Armor ----------
    fun families(rarity: Int, hunter: Int): List<Family> = Db.query(
        "SELECT _id, ${Db.loc("name")}, rarity, hunter_type FROM armor_families " +
            "WHERE rarity=? AND hunter_type IN (?,2) ORDER BY 2", rarity, hunter
    ) { Family(it.getLong(0), it.str(1), it.getInt(2), it.getInt(3)) }

    fun family(id: Long): Family? = Db.query(
        "SELECT _id, ${Db.loc("name")}, rarity, hunter_type FROM armor_families WHERE _id=?", id
    ) { Family(it.getLong(0), it.str(1), it.getInt(2), it.getInt(3)) }.firstOrNull()

    internal const val PIECE_COLS =
        "a.slot, a.num_slots, a.defense, a.max_defense, a.fire_res, a.water_res, a.thunder_res, a.ice_res, a.dragon_res"

    internal fun Cursor.piece(o: Int = 0) = Piece(
        ref(o), str(o + 5), getInt(o + 6), getInt(o + 7), getInt(o + 8),
        getInt(o + 9), getInt(o + 10), getInt(o + 11), getInt(o + 12), getInt(o + 13),
    )

    private const val SLOT_ORDER =
        "CASE a.slot WHEN 'Head' THEN 0 WHEN 'Body' THEN 1 WHEN 'Arms' THEN 2 WHEN 'Waist' THEN 3 ELSE 4 END"

    fun familyPieces(familyId: Long): List<Piece> = Db.query(
        "SELECT ${ref()}, $PIECE_COLS FROM armor a JOIN items i ON i._id=a._id WHERE a.family=? ORDER BY $SLOT_ORDER", familyId
    ) { it.piece() }

    fun piece(id: Long): Piece? = Db.query(
        "SELECT ${ref()}, $PIECE_COLS FROM armor a JOIN items i ON i._id=a._id WHERE a._id=?", id
    ) { it.piece() }.firstOrNull()

    // ---------- Skills ----------
    fun skillTrees(): List<Pair<Long, String>> = Db.query(
        "SELECT _id, ${Db.loc("name")} FROM skill_trees ORDER BY 2"
    ) { it.getLong(0) to it.str(1) }

    fun skillTreeName(id: Long): String = Db.query(
        "SELECT ${Db.loc("name")} FROM skill_trees WHERE _id=?", id
    ) { it.str(0) }.firstOrNull() ?: ""

    fun skillsOfTree(id: Long): List<SkillRow> = Db.query(
        "SELECT ${Db.loc("name")}, required_skill_tree_points, ${Db.loc("description")} FROM skills " +
            "WHERE skill_tree_id=? ORDER BY required_skill_tree_points", id
    ) { SkillRow(it.str(0), it.getInt(1), it.str(2)) }

    fun decorationsWithSkill(treeId: Long): List<SkillDeco> = Db.query(
        "SELECT ${ref()}, d.num_slots, its.point_value FROM item_to_skill_tree its " +
            "JOIN items i ON i._id=its.item_id JOIN decorations d ON d._id=i._id " +
            "WHERE its.skill_tree_id=? ORDER BY its.point_value DESC, i.rarity", treeId
    ) { SkillDeco(it.ref(), it.getInt(5), it.getInt(6)) }

    fun armorWithSkill(treeId: Long, slot: String): List<SkillArmor> = Db.query(
        "SELECT ${ref()}, $PIECE_COLS, its.point_value FROM item_to_skill_tree its " +
            "JOIN armor a ON a._id=its.item_id JOIN items i ON i._id=a._id " +
            "WHERE its.skill_tree_id=? AND a.slot=? ORDER BY its.point_value DESC, i.rarity DESC", treeId, slot
    ) { SkillArmor(it.piece(), it.getInt(14)) }
}
