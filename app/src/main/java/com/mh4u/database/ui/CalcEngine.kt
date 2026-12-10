package com.mh4u.database.ui

import android.content.Context
import kotlin.math.floor
import org.json.JSONArray

/*
 * Motor de la calculadora de daño. Las fórmulas, los valores de movimiento y los modificadores vienen de
 * The Calculating Palico (mrmin123, MIT) y de MH4U Effective Power Calculator (Jordan Ranson, MIT).
 * Ver assets/calc/LICENSES.txt. Todo es aritmética pura: no toca la base de datos ni la interfaz.
 */

/** Un movimiento: valores de movimiento por golpe, tipo de daño de cada golpe (0 corte, 1 impacto, 2 bala). */
internal class Motion(
    val name: String,
    val power: DoubleArray,
    val type: IntArray,
    val emod: DoubleArray?,
    val element: IntArray?,
)

/** Tipo de arma: multiplicador de clase (ataque mostrado / modifier = ataque real) y sus movimientos. */
internal class WType(val id: Int, val modifier: Double, val motions: List<Motion>)

/** Habilidad u objeto: suma/multiplica ataque, afinidad o elemento. Los que comparten grupo no se acumulan. */
internal class Mod(
    val key: String,
    val nameEn: String,
    val groups: List<String>,
    val dAdd: Double,
    val dMul: Double,
    val eAdd: Double,
    val eMul: Double,
    val eType: Int,
    val aff: Int,
)

internal class ModGroup(val title: String, val keys: List<String>)

internal class CalcData(val types: Map<Int, WType>, val mods: Map<String, Mod>, val groups: List<ModGroup>)

private fun JSONArray.ints(): IntArray = IntArray(length()) { i -> getInt(i) }
private fun JSONArray.doubles(): DoubleArray = DoubleArray(length()) { i -> getDouble(i) }

/** Lee los JSON de assets/calc. Llamar fuera del hilo principal (se hace dentro de rememberCached). */
internal fun loadCalcData(ctx: Context): CalcData {
    fun read(n: String): String = ctx.assets.open("calc/$n").bufferedReader().use { it.readText() }

    val types = LinkedHashMap<Int, WType>()
    val ta = JSONArray(read("weapon_types.json"))
    for (i in 0 until ta.length()) {
        val o = ta.getJSONObject(i)
        val ms = o.getJSONArray("motions")
        val list = ArrayList<Motion>(ms.length())
        for (j in 0 until ms.length()) {
            val m = ms.getJSONObject(j)
            list.add(
                Motion(
                    m.getString("name"),
                    m.getJSONArray("power").doubles(),
                    m.getJSONArray("type").ints(),
                    if (m.has("emod")) m.getJSONArray("emod").doubles() else null,
                    if (m.has("element")) m.getJSONArray("element").ints() else null,
                ),
            )
        }
        types[o.getInt("id")] = WType(o.getInt("id"), o.getDouble("modifier"), list)
    }

    val mods = LinkedHashMap<String, Mod>()
    val ma = JSONArray(read("modifiers.json"))
    for (i in 0 until ma.length()) {
        val o = ma.getJSONObject(i)
        val g = o.getJSONArray("effectGroups")
        val groups = ArrayList<String>(g.length())
        for (k in 0 until g.length()) groups.add(g.getString(k))
        mods[o.getString("key")] = Mod(
            o.getString("key"), o.getString("name"), groups,
            o.getDouble("dAdd"), o.getDouble("dMul"), o.getDouble("eAdd"), o.getDouble("eMul"),
            o.getInt("eType"), o.getInt("aff"),
        )
    }

    val groups = ArrayList<ModGroup>()
    val ga = JSONArray(read("modifier_groups.json"))
    for (c in 0 until ga.length()) {
        val col = ga.getJSONArray(c)
        for (i in 0 until col.length()) {
            val o = col.getJSONObject(i)
            val ks = o.getJSONArray("modifiers")
            val keys = ArrayList<String>(ks.length())
            for (k in 0 until ks.length()) keys.add(ks.getString(k))
            groups.add(ModGroup(o.getString("displayName"), keys))
        }
    }
    return CalcData(types, mods, groups)
}

// ---------- Entradas ----------

/** Un elemento del arma. id: 1 fuego, 2 agua, 3 hielo, 4 rayo, 5 dragón, 6+ estados (no suman daño). */
internal class CElem(val id: Int, val attack: Int, val awakenRequired: Boolean)

/** Todo lo que cambia el resultado. Es inmutable: sirve tal cual para la comparativa. */
internal class CalcInput(
    val typeId: Int,
    val label: String,
    val attack: Int,
    val affinity: Int,
    val elems: List<CElem>,
    val sharp: Int,
    val mods: Set<String>,
    val lsSpirit: Int,
    val phialCount: Int,
    val phialType: String,
    val hitPhys: Int,
    val hitElem: Int,
)

internal class MoveResult(val name: String, val mv: Int, val phys: Int, val elem: Int) {
    val total: Int get() = phys + elem
}

internal class Effective(val phys: Int, val elem: Int, val affinity: Int) {
    val total: Int get() = phys + elem
}

private val SHARP_P = doubleArrayOf(0.5, 0.75, 1.0, 1.05, 1.2, 1.32, 1.45)
private val SHARP_E = doubleArrayOf(0.25, 0.5, 0.75, 1.0, 1.0625, 1.125, 1.2)

/** Resumen de las habilidades activas. */
private class ModSum(
    val pAdd: Double,
    val pMul: Double,
    val aff: Int,
    val vo: Boolean,
    val wex: Boolean,
    val awk: Boolean,
    val ec: Boolean,
    val eMul: DoubleArray,
    val eAdd: DoubleArray,
)

private fun summarize(data: CalcData, on: Set<String>): ModSum {
    var pAdd = 0.0
    var pMul = 0.0
    var aff = 0
    var vo = false
    var wex = false
    var awk = false
    var ec = false
    val eMul = DoubleArray(5)
    val eAdd = DoubleArray(5)
    // Se recorre en el orden del JSON: un modificador de un solo elemento pisa a uno general (igual que el original).
    for (m in data.mods.values) {
        if (m.key !in on) continue
        pAdd += m.dAdd
        pMul += m.dMul
        aff += m.aff
        if (m.eType in 1..5) {
            eAdd[m.eType - 1] = m.eAdd
            eMul[m.eType - 1] = m.eMul
        } else if (m.eType == 0) {
            for (i in 0 until 5) {
                eAdd[i] = m.eAdd
                eMul[i] = m.eMul
            }
        }
        for (g in m.groups) {
            when (g) {
                "groupVirus" -> vo = true
                "groupWeakEx" -> wex = true
                "groupAwaken" -> awk = true
                "groupElemC" -> ec = true
            }
        }
    }
    return ModSum(pAdd, pMul, aff, vo, wex, awk, ec, eMul, eAdd)
}

/** Cálculos ya preparados para una configuración: todo lo que no depende del movimiento. */
private class Prep(
    val t: WType,
    val inp: CalcInput,
    val s: ModSum,
    val aff: Int,
    val pwr: Int,
    val pwrSA: Int,
    val etypes: List<CElem>,
    val epwrs: IntArray,
)

private fun pPwr(attack: Double, affinity: Int, modifier: Double, sharp: Double, modmul: Double, modadd: Double): Int {
    val a = if (affinity > 100) 100 else affinity
    return floor(((attack / modifier) + modadd) * (1.0 + 0.25 * (a / 100.0)) * sharp * (1.0 + modmul)).toInt()
}

private fun ePwr(attack: Int, affinity: Int, ecmod: Double, sharp: Double): Int {
    val a = if (affinity > 100) 100 else affinity
    return floor((attack / 10.0) * (1.0 + ecmod * (a / 100.0)) * sharp).toInt()
}

private fun prepare(data: CalcData, inp: CalcInput): Prep? {
    val t = data.types[inp.typeId] ?: return null
    val s = summarize(data, inp.mods)
    val sharp = inp.sharp.coerceIn(0, 6)

    // Hojas largas: el Espíritu suma +10% por nivel.
    var pMul = s.pMul
    if (t.id == 2) pMul += 0.1 * inp.lsSpirit

    // Superar virus: +15% de afinidad.
    val aff = (if (s.vo) inp.affinity + 15 else inp.affinity) + s.aff

    val pwr = pPwr(inp.attack.toDouble(), aff, t.modifier, SHARP_P[sharp], pMul, s.pAdd)
    // Hacha espada con vial de poder: el modo espada carga +20%.
    val pwrSA = if (t.id == 9) pPwr(inp.attack.toDouble(), aff, t.modifier, SHARP_P[sharp], pMul + 0.2, s.pAdd) else pwr

    // Crítico elemental según el tipo de arma.
    val ecmod = if (s.ec) {
        when (t.id) {
            1 -> 0.2
            3, 4 -> 0.35
            else -> 0.25
        }
    } else {
        0.0
    }

    val etypes = ArrayList<CElem>(3)
    val epwrs = ArrayList<Int>(3)
    for (e in inp.elems) {
        if (e.id == 0) continue
        // Los elementos de Despertar solo cuentan con la habilidad Despertar activa.
        if (e.awakenRequired && !s.awk) continue
        epwrs.add(ePwr(e.attack, aff, ecmod, SHARP_E[sharp]))
        etypes.add(e)
    }
    return Prep(t, inp, s, aff, pwr, pwrSA, etypes, epwrs.toIntArray())
}

private fun pDmg(pwr: Int, motionPower: Double, res: Int, wex: Boolean): Int {
    var r = res
    if (wex && r > 44) r += 5
    return floor(pwr * (motionPower / 100.0) * (r / 100.0)).toInt()
}

private fun eDmg(pwr: Int, res: Int, modmul: Double, modadd: Double, emod: Double): Int {
    val mm = if (modmul > 0.2) 0.2 else modmul
    return floor((pwr * (1.0 + mm) + (modadd / 10.0)) * (res / 100.0) * emod).toInt()
}

/** Explosión de viales del Hacha Cargada. */
private fun cbExpEq(
    attack: Double, modifier: Double, modmul: Double, modadd: Double, res: Double,
    phialMulti: Double, expCount: Int, phialCount: Int,
): Int {
    val base = floor(((attack / modifier) + (modadd / 10.0)) * (1.0 + modmul) * (res / 100.0))
    return floor(base * phialMulti).toInt() * expCount * phialCount
}

private fun cbExp(
    name: String, attack: Double, modifier: Double, modmul: Double, modadd: Double, res: Double,
    phialCount: Int, phialType: String,
): Int {
    val lo: Double
    val hi: Double
    when (phialType) {
        "Impact" -> {
            lo = 0.05
            hi = 0.1
        }
        "Element" -> {
            lo = 2.5
            hi = 3.5
        }
        else -> return 0
    }
    return when (name) {
        "Sword: Return Stroke", "Shield Attack",
        "Axe: Element Discharge 1", "Axe: Element Discharge 1 (Boost Mode)",
        "Axe: Dash Element Discharge 1", "Axe: Dash Element Discharge 1 (Boost Mode)",
        -> cbExpEq(attack, modifier, modmul, modadd, res, lo, 1, 1)
        "Axe: Element Discharge 2", "Axe: Element Discharge 2 (Boost Mode)",
        -> cbExpEq(attack, modifier, modmul, modadd, res, lo, 2, 1)
        "Axe: Amped Element Discharge", "Axe: Amped Element Discharge (Boost Mode)",
        -> cbExpEq(attack, modifier, modmul, modadd, res, hi, 3, 1)
        "Axe: Super Amped Element Discharge",
        -> cbExpEq(attack, modifier, modmul, modadd, res, hi, 3, phialCount)
        else -> 0
    }
}

private fun calcMove(p: Prep, m: Motion): MoveResult {
    val inp = p.inp
    val t = p.t
    var phys = 0
    val rawE = IntArray(p.epwrs.size)
    var mv = 0.0
    for (i in m.power.indices) {
        mv += m.power[i]
        var rawPower = p.pwr
        if (t.id == 9 && inp.phialType == "Power" && m.name.contains("Sword:")) rawPower = p.pwrSA
        phys += pDmg(rawPower, m.power[i], inp.hitPhys, p.s.wex)
        // Hacha cargada con vial de impacto.
        if (t.id == 10 && inp.phialType == "Impact") {
            phys += cbExp(m.name, inp.attack.toDouble(), t.modifier, 0.0, 0.0, 100.0, inp.phialCount, "Impact")
        }
        if (p.epwrs.isNotEmpty()) {
            var elementIndex = 0
            var emod = 1.0
            if (m.emod != null) {
                emod = m.emod[i]
                if (t.id == 9 && inp.phialType != "Element") emod = 1.0
            }
            // Espadas dobles: el índice del elemento sale de los datos del movimiento.
            if (m.element != null && p.epwrs.size > 1) elementIndex = m.element[i]
            if (elementIndex !in p.etypes.indices) continue
            val et = p.etypes[elementIndex].id - 1
            // Los estados (veneno, parálisis…) no suman daño.
            if (et >= 5) continue
            rawE[elementIndex] += eDmg(p.epwrs[elementIndex], inp.hitElem, p.s.eMul[et], p.s.eAdd[et], emod)
            val first = inp.elems.firstOrNull()
            if (t.id == 10 && inp.phialType == "Element" && first != null && first.id != 0) {
                rawE[elementIndex] += cbExp(
                    m.name, first.attack.toDouble(), 10.0, p.s.eMul[et], p.s.eAdd[et],
                    inp.hitElem.toDouble(), inp.phialCount, "Element",
                )
            }
        }
    }
    return MoveResult(m.name, floor(mv).toInt(), phys, rawE.sum())
}

/** Daño de todos los movimientos del tipo de arma elegido. */
internal fun calcMoves(data: CalcData, inp: CalcInput): List<MoveResult> {
    val p = prepare(data, inp) ?: return emptyList()
    return p.t.motions.map { m -> calcMove(p, m) }
}

/**
 * "Daño real" por golpe de valor de movimiento 100: físico (con filo, afinidad, ataque y habilidades) más el
 * elemental, contra las zonas indicadas. Sirve para comparar armas entre sí.
 */
internal fun calcEffective(data: CalcData, inp: CalcInput): Effective {
    val p = prepare(data, inp) ?: return Effective(0, 0, 0)
    val phys = pDmg(p.pwr, 100.0, inp.hitPhys, p.s.wex)
    var elem = 0
    for (i in p.etypes.indices) {
        val et = p.etypes[i].id - 1
        if (et < 0 || et >= 5) continue
        elem += eDmg(p.epwrs[i], inp.hitElem, p.s.eMul[et], p.s.eAdd[et], 1.0)
    }
    return Effective(phys, elem, if (p.aff > 100) 100 else p.aff)
}

/** Al activar una habilidad se apagan las que comparten grupo con ella (no se acumulan). */
internal fun toggleMod(data: CalcData, on: Set<String>, key: String): Set<String> {
    if (key in on) return on - key
    val m = data.mods[key] ?: return on
    val keep = on.filter { k ->
        val o = data.mods[k]
        o == null || o.groups.none { g -> g in m.groups }
    }
    return keep.toSet() + key
}

// ---------- Raw "puro" (versión 1.5.5) ----------

/**
 * Raw de un arma sin habilidades ni objetos. El ataque que muestra el juego está multiplicado por el multiplicador de
 * clase del arma (el mismo [WType.modifier] de assets/calc/weapon_types.json); el raw puro es el ataque dividido entre
 * ese número. Las ballestas y el arco no están en la calculadora de daño, pero el juego les aplica sus propios
 * multiplicadores (ballesta ligera 1.3, pesada 1.5, arco 1.2), así que también tienen raw.
 * El raw efectivo suma además la afinidad y el color de filo base (sin Afilado +1), con la misma fórmula de [pPwr].
 */
internal object RawCalc {
    // Mismos valores que weapon_types.json (ids 1 a 11) más los tres tipos a distancia.
    private val CLASS_MOD = mapOf(
        "Great Sword" to 4.8, "Long Sword" to 3.3, "Sword and Shield" to 1.4, "Dual Blades" to 1.4,
        "Hammer" to 5.2, "Hunting Horn" to 5.2, "Lance" to 2.3, "Gunlance" to 2.3,
        "Switch Axe" to 5.4, "Charge Blade" to 3.6, "Insect Glaive" to 3.1,
        "Light Bowgun" to 1.3, "Heavy Bowgun" to 1.5, "Bow" to 1.2,
    )

    /** Multiplicador de clase de un tipo de arma tal como está en la base ("Great Sword"…). */
    fun modifier(type: String): Double? = CLASS_MOD[type]

    /** Raw puro (ataque ÷ multiplicador), redondeado; null si el tipo no se conoce. */
    fun pure(type: String, attack: Int): Int? {
        val m = CLASS_MOD[type] ?: return null
        return Math.round(attack / m).toInt()
    }

    /** Índice del color de filo más alto del primer grupo (el de base). null si el arma no tiene filo (a distancia). */
    private fun baseSharpIndex(sharp: String): Int? {
        val g = sharp.trim().split(" ").firstOrNull { it.isNotEmpty() } ?: return null
        val v = g.split(".").map { it.toIntOrNull() ?: 0 }
        var top = -1
        for (i in v.indices) if (v[i] > 0) top = i
        return if (top < 0) null else top.coerceIn(0, 6)
    }

    /** Índice del color más alto del grupo de filo indicado (0 = base, 1 = con Filo de cuchilla); si no existe usa el base. */
    private fun sharpIndexOf(sharp: String, group: Int): Int? {
        val groups = sharp.trim().split(" ").filter { it.isNotEmpty() }
        val g = groups.getOrNull(group) ?: groups.firstOrNull() ?: return null
        var top = -1
        val v = g.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in v.indices) if (v[i] > 0) top = i
        return if (top < 0) null else top.coerceIn(0, 6)
    }

    /**
     * Raw del set (versión 1.5.6): [pure] sin habilidades, [withSkills] con el bono de ataque sumado y [effective] con
     * afinidad (la del arma más Ojo crítico), el color de filo (el de Filo de cuchilla si lo hay) y el bono de ataque.
     * Solo entran las habilidades que SIEMPRE están activas; las de condición (Adrenalina, Espíritu…) no.
     */
    class SetRaw(val pure: Int, val withSkills: Int, val effective: Int, val affinity: Int)

    fun forSet(type: String, attack: Int, affinity: String, sharp: String, b: SkillBonus): SetRaw? {
        val m = CLASS_MOD[type] ?: return null
        val pure = Math.round(attack / m).toInt()
        val sm = sharpIndexOf(sharp, if (b.razorSharp) 1 else 0)?.let { SHARP_P[it] } ?: 1.0
        val aff = (affinity.toIntOrNull() ?: 0) + b.affinityAdd
        val eff = pPwr(attack.toDouble(), aff, m, sm, 0.0, b.attackAdd.toDouble())
        return SetRaw(pure, pure + b.attackAdd, eff, aff.coerceIn(-100, 100))
    }

    /** Raw efectivo: con afinidad y filo base, sin habilidades. Las armas sin filo usan multiplicador 1. */
    fun effective(type: String, attack: Int, affinity: String, sharp: String): Int? {
        val m = CLASS_MOD[type] ?: return null
        val sm = baseSharpIndex(sharp)?.let { SHARP_P[it] } ?: 1.0
        return pPwr(attack.toDouble(), affinity.toIntOrNull() ?: 0, m, sm, 0.0, 0.0)
    }
}

/** Raw puro de la configuración: ataque ÷ multiplicador de clase, sin habilidades ni afinidad (versión 1.5.5). */
internal fun calcRawPure(data: CalcData, inp: CalcInput): Int {
    val t = data.types[inp.typeId] ?: return 0
    return Math.round(inp.attack / t.modifier).toInt()
}

/** Raw efectivo: con afinidad, filo y habilidades activas, pero sin la zona de golpe del monstruo (versión 1.5.5). */
internal fun calcRawEffective(data: CalcData, inp: CalcInput): Int = prepare(data, inp)?.pwr ?: 0

// ---------- Habilidades fijas del set (versión 1.5.6) ----------

/** Bono de las habilidades siempre activas: ataque sumado, afinidad y Filo de cuchilla. */
internal class SkillBonus(val attackAdd: Int, val affinityAdd: Int, val razorSharp: Boolean)

/**
 * Convierte los puntos de habilidad del set (id del árbol → puntos) en bono. Los umbrales salen de la tabla `skills`:
 * Ataque (árbol 31): +10/+15/+20/+25 con 10/15/20/25 puntos; el negativo resta 5/10/15 (valores de modifiers.json).
 * Ojo crítico (árbol 37): ±10/15/20 de afinidad, y Dios crítico (30 puntos) +30. Filo (árbol 42): 10 puntos = Filo de cuchilla.
 */
internal fun skillBonusOf(points: Map<Long, Int>): SkillBonus {
    val atk = points[31L] ?: 0
    val attackAdd = when {
        atk >= 25 -> 25
        atk >= 20 -> 20
        atk >= 15 -> 15
        atk >= 10 -> 10
        atk <= -20 -> -15
        atk <= -15 -> -10
        atk <= -10 -> -5
        else -> 0
    }
    val eye = points[37L] ?: 0
    val affinityAdd = when {
        eye >= 30 -> 30
        eye >= 20 -> 20
        eye >= 15 -> 15
        eye >= 10 -> 10
        eye <= -20 -> -20
        eye <= -15 -> -15
        eye <= -10 -> -10
        else -> 0
    }
    return SkillBonus(attackAdd, affinityAdd, (points[42L] ?: 0) >= 10)
}
