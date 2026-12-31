package s
import android.graphics.PointF
import org.json.*
import kotlin.math.*
object M {
    init { System.loadLibrary("sim") }
    external fun sim(n: Int, m: Int, c: DoubleArray, out: DoubleArray): Int
    external fun tran(n: Int, m: Int, c: DoubleArray, s: DoubleArray, out: DoubleArray, h: Double, steps: Int, restart: Int): Int
}
data class Part(val id: Int, val t: Int, val x: Float, val y: Float, val r: Int, val v: Double, val s: Double = 0.0)
const val K = 16   // pin key = part id * K + pin number
class Sol(val first: DoubleArray, val second: Int, val seg: Map<Int, DoubleArray> = mapOf())
data class Circuit(val parts: List<Part> = listOf(), val wires: List<Pair<Int, Int>> = listOf()) {
    fun index(k: Int) = parts.indexOfFirst { it.id == k / K }
    fun pos(k: Int) = term(parts[index(k)], k % K)
    fun toJson(): String = JSONObject().put("format", "circuitsim").put("version", 1)
        .put("parts", JSONArray(parts.map { JSONObject().put("id", it.id).put("type", kinds[it.t]).put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("rotation", it.r).put("value", it.v).put("setting", it.s) }))
        .put("wires", JSONArray(wires.map { JSONArray(listOf(it.first / K, it.first % K, it.second / K, it.second % K)) })).toString(2)
}
val contact = doubleArrayOf(.01, .05, .05, .1, .03, .005, .05, .02, .15, .03, .001, .01, .04, .02, .02, .02)
val kinds = listOf("battery", "resistor", "led", "capacitor", "switch", "diode", "inductor", "transistor", "seg7", "seg14", "potentiometer", "mosfet", "lamp", "fuse")
val ranges = listOf(0.0..100.0, 1.0..1e7, 0.0..15.0, 1e-9..1.0, 0.0..31.0, 0.0..18.0, 1e-6..100.0, -1000.0..1000.0, 0.0..104.0, 0.0..104.0, 1.0..1e7, -10.0..10.0, 1.0..100.0, 0.001..20.0)
// switch type 13 is the changeover: pin 0 is common, pins 1 and 2 are the throws
fun changeover(p: Part) = p.t == 4 && p.v.toInt() / 2 == 13
fun pins(p: Part) = when { p.t == 8 -> 10; p.t == 9 -> 16; p.t == 7 || p.t == 10 || p.t == 11 || changeover(p) -> 3; else -> 2 }
// 7-segment: pin numbers 1 to 10 of the common 5011 package (3 and 8 are both common)
val pins7 = listOf("e", "d", "COM", "c", "dp", "b", "a", "COM", "f", "g")
// 14-segment: segment names as used by HT16K33 boards
val pins14 = listOf("a", "b", "c", "d", "e", "f", "g1", "g2", "h", "j", "k", "l", "m", "n", "dp", "COM")
fun segments(t: Int) = if (t == 8) listOf("a", "b", "c", "d", "e", "f", "g", "dp") else pins14.dropLast(1)
fun fromJson(text: String): Circuit? = runCatching {
    val o = JSONObject(text)
    require(o.getString("format") == "circuitsim" && o.getInt("version") == 1)
    val p = o.getJSONArray("parts"); val w = o.getJSONArray("wires")
    require(p.length() <= 40 && w.length() <= 80)
    val parts = List(p.length()) { i -> val j = p.getJSONObject(i)
        Part(j.getInt("id"), kinds.indexOf(j.getString("type")), j.getDouble("x").toFloat(), j.getDouble("y").toFloat(), j.getInt("rotation"), j.getDouble("value"), j.optDouble("setting", if (j.getString("type") == "potentiometer") 0.5 else 0.0)) }
    require(parts.all { it.id in 1..100000 && it.t >= 0 && it.r in 0..3 && it.v in ranges[it.t] && it.x.isFinite() && it.y.isFinite() && it.s in 0.0..1.0 })
    require(parts.all { (it.t != 8 && it.t != 9) || (it.v % 1.0 == 0.0 && it.v.toInt() % 100 < 5) })
    require(parts.all { it.t != 11 || abs(it.v) >= 0.5 })
    require(parts.map { it.id }.toSet().size == parts.size)
    val c = Circuit(parts, List(w.length()) { i -> val a = w.getJSONArray(i)
        for (h in 0..2 step 2) require(a.getInt(h + 1) in 0 until pins(parts.first { it.id == a.getInt(h) }))
        (a.getInt(0) * K + a.getInt(1)) to (a.getInt(2) * K + a.getInt(3)) })
    require(c.wires.all { c.index(it.first) >= 0 && c.index(it.second) >= 0 })
    c
}.getOrNull()
fun term(p: Part, t: Int): PointF {
    val (u, v) = if (p.t == 8) (if (t < 5) -40f + 20 * t to 60f else 40f - 20 * (t - 5) to -60f)
        else if (p.t == 9) (-70f + 20 * (t % 8)) to (if (t < 8) -60f else 60f)
        else if (p.t == 10) listOf(-40f to 0f, 40f to 0f, 0f to -40f)[t]
        else if (p.t == 7 || p.t == 11) listOf(20f to -40f, -40f to 0f, 20f to 40f)[t] else if (changeover(p)) listOf(-40f to 0f, 40f to -20f, 40f to 20f)[t] else (if (t == 0) -40f else 40f) to 0f
    val a = p.r * PI / 2
    return PointF(p.x + (u * cos(a) - v * sin(a)).roundToInt(), p.y + (u * sin(a) + v * cos(a)).roundToInt())
}
fun solve(c: Circuit, st: MutableMap<Int, DoubleArray> = mutableMapOf(), h: Double = 1e-7, restart: Boolean = true, steps: Int = 1, commit: Boolean = false): Sol {
    val np = c.parts.size
    val total = np + c.wires.size
    // wires are ideal: all the pins they join are one node, which keeps the matrix small
    val root = HashMap<Int, Int>()
    fun find(k: Int): Int { var x = k; while (true) x = root[x] ?: return x }
    fun join(a: Int, b: Int) { val x = find(a); val y = find(b); if (x != y) root[x] = y }
    c.wires.forEach { join(it.first, it.second) }
    c.parts.filter { it.t == 8 }.forEach { join(it.id * K + 2, it.id * K + 7) }   // the two commons
    val gnd = c.parts.firstOrNull { it.t == 0 }?.let { find(it.id * K + 1) }
    val nodes = HashMap<Int, Int>()
    fun node(k: Int) = find(k).let { if (it == gnd) 0.0 else nodes.getOrPut(it) { nodes.size + 1 }.toDouble() }
    // the pins each row's current flows between, to work out the wire currents afterwards
    val ends = ArrayList<Pair<Int, Int>>()
    // a part can be several engine rows: {type, node a, node b, value, extra}
    val rows = ArrayList<DoubleArray>()
    val first = IntArray(np + 1)
    var junctions = 0
    c.parts.forEachIndexed { i, p ->
        first[i] = rows.size
        fun row(t: Int, a: Int, b: Int, value: Double, extra: Double = 0.5) {
            if (t == 2 || t == 5) junctions++
            rows.add(doubleArrayOf(t.toDouble(), node(p.id * K + a), node(p.id * K + b), value, extra))
            // transistor and MOSFET current runs from pin a to pin 2 (b is the base or gate)
            ends.add(p.id * K + a to p.id * K + (if (t == 7 || t == 8) 2 else b))
        }
        when (p.t) {
            8, 9 -> {
                val color = (p.v.toInt() % 100).toDouble()
                val names = if (p.t == 8) pins7 else pins14
                val com = names.indexOf("COM")
                for (seg in segments(p.t)) {
                    val pin = names.indexOf(seg)
                    // value 100 and up: common anode
                    if (p.v >= 100) row(2, com, pin, color) else row(2, pin, com, color)
                }
            }
            10 -> { row(1, 0, 2, p.v * p.s + 0.5); row(1, 2, 1, p.v * (1 - p.s) + 0.5) }
            11 -> {
                row(8, 0, 1, p.v, node(p.id * K + 2))
                if (p.v > 0) row(5, 2, 0, 1.0) else row(5, 0, 2, 1.0)   // body diode
            }
            12 -> row(9, 0, 1, p.v)
            13 -> if (p.s == 0.0) row(1, 0, 1, 0.05) else row(4, 0, 1, 0.0)
            // a changeover is always closed, to whichever throw is selected
            else -> row(p.t, 0, if (changeover(p) && p.v.toInt() % 2 == 1) 2 else 1, if (changeover(p)) 27.0 else p.v,
                if (p.t == 7) node(p.id * K + 2) else if (p.t == 4) contact[p.v.toInt() / 2] else 0.5)
        }
    }
    first[np] = rows.size
    val m = rows.size
    val n = nodes.size + 1
    if (m > 200 || n + junctions > 256) return Sol(DoubleArray(total * 3), 3)
    val a = DoubleArray(m * 5)
    rows.forEachIndexed { k, r -> r.copyInto(a, k * 5) }
    val raw = DoubleArray(m * 3)
    val x = DoubleArray(m * 2)
    c.parts.forEachIndexed { i, p -> st[p.id]?.copyInto(x, first[i] * 2) }
    val code = if (c.parts.none { it.t == 3 || it.t == 6 }) M.sim(n, m, a, raw)
        else M.tran(n, m, a, x, raw, h, steps, if (restart) 1 else 0)
    if (code != 0) return Sol(DoubleArray(total * 3), code)
    if (commit) c.parts.forEachIndexed { i, p -> if (p.t == 3 || p.t == 6) st[p.id] = doubleArrayOf(x[2 * first[i]], x[2 * first[i] + 1]) }
    // back to one {v, i, p} per part and per wire
    val out = DoubleArray(total * 3)
    val seg = HashMap<Int, DoubleArray>()
    c.parts.forEachIndexed { i, p ->
        val k = first[i] * 3
        when (p.t) {
            8, 9 -> {
                val rs = first[i] until first[i] + segments(p.t).size
                seg[p.id] = rs.map { raw[3 * it + 1] }.toDoubleArray()
                out[3 * i] = rs.maxOf { raw[3 * it] }
                out[3 * i + 1] = rs.sumOf { raw[3 * it + 1] }
                out[3 * i + 2] = rs.sumOf { raw[3 * it + 2] }
            }
            10 -> { out[3 * i] = raw[k] + raw[k + 3]; out[3 * i + 1] = raw[k + 1]; out[3 * i + 2] = raw[k + 2] + raw[k + 5] }
            else -> raw.copyInto(out, 3 * i, k, k + 3)
        }
    }
    wireCurrents(c, rows, ends, raw, out)
    return Sol(out, 0, seg)
}
// Kirchhoff's current law over each group of joined pins: a wire carries what the pins beyond it draw
private fun wireCurrents(c: Circuit, rows: List<DoubleArray>, ends: List<Pair<Int, Int>>, raw: DoubleArray, out: DoubleArray) {
    val drawn = HashMap<Int, Double>()
    ends.forEachIndexed { k, e ->
        // a battery row reports the current it delivers, the opposite direction to the others
        val i = if (rows[k][0] == 0.0) -raw[3 * k + 1] else raw[3 * k + 1]
        drawn[e.first] = (drawn[e.first] ?: 0.0) + i
        drawn[e.second] = (drawn[e.second] ?: 0.0) - i
    }
    val next = HashMap<Int, ArrayList<Pair<Int, Int>>>()   // pin -> (other pin, wire number)
    c.wires.forEachIndexed { j, w ->
        next.getOrPut(w.first) { ArrayList() }.add(w.second to j)
        next.getOrPut(w.second) { ArrayList() }.add(w.first to j)
    }
    // start each group at an emitter, else a base: those pins' own currents are not known here
    val transistors = c.parts.filter { it.t == 7 }.map { it.id }.toSet()
    fun rank(k: Int) = if (k / K !in transistors) 2 else if (k % K == 2) 0 else if (k % K == 1) 1 else 2
    val seen = HashSet<Int>()
    for (start in next.keys.sortedBy { rank(it) }) {
        if (!seen.add(start)) continue
        val order = arrayListOf(Triple(start, -1, -1))   // pin, parent pin, wire to parent
        var h = 0
        while (h < order.size) {
            val pin = order[h++].first
            next[pin]?.forEach { (other, j) -> if (seen.add(other)) order.add(Triple(other, pin, j)) }
        }
        for (n in order.size - 1 downTo 1) {
            val (pin, parent, j) = order[n]
            val i = drawn[pin] ?: 0.0
            out[3 * (c.parts.size + j) + 1] = if (c.wires[j].first == parent) i else -i
            drawn[parent] = (drawn[parent] ?: 0.0) + i
        }
    }
}

fun fmt(v: Double, u: String): String {
    val a = abs(v)
    return when {
        a < 1e-9 -> "0 $u"
        a < 1e-3 -> "%.2f µ$u".format(v * 1e6)
        a < 1 -> "%.2f m$u".format(v * 1e3)
        a < 1e3 -> "%.2f $u".format(v)
        a < 1e6 -> "%.2f k$u".format(v / 1e3)
        else -> "%.2f M$u".format(v / 1e6)
    }
}
