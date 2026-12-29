package s
import android.graphics.PointF
import org.json.*
import kotlin.math.*
object M {
    init { System.loadLibrary("sim") }
    external fun sim(n: Int, m: Int, c: DoubleArray, out: DoubleArray): Int
    external fun tran(n: Int, m: Int, c: DoubleArray, s: DoubleArray, out: DoubleArray, h: Double, steps: Int, restart: Int): Int
}
data class Part(val id: Int, val t: Int, val x: Float, val y: Float, val r: Int, val v: Double)
data class Circuit(val parts: List<Part> = listOf(), val wires: List<Pair<Int, Int>> = listOf()) {
    fun index(k: Int) = parts.indexOfFirst { it.id == k / 3 }
    fun pos(k: Int) = term(parts[index(k)], k % 3)
    fun toJson(): String = JSONObject().put("format", "circuitsim").put("version", 1)
        .put("parts", JSONArray(parts.map { JSONObject().put("id", it.id).put("type", kinds[it.t]).put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("rotation", it.r).put("value", it.v) }))
        .put("wires", JSONArray(wires.map { JSONArray(listOf(it.first / 3, it.first % 3, it.second / 3, it.second % 3)) })).toString(2)
}
val contact = doubleArrayOf(.01, .05, .05, .1, .03, .005, .05, .02, .15, .03, .001, .01, .04, .02, .02, .02)
val kinds = listOf("battery", "resistor", "led", "capacitor", "switch", "diode", "inductor", "transistor")
val ranges = listOf(0.0..100.0, 1.0..1e7, 0.0..15.0, 1e-9..1.0, 0.0..31.0, 0.0..18.0, 1e-6..100.0, -1000.0..1000.0)
// switch type 13 is the changeover: pin 0 is common, pins 1 and 2 are the throws
fun changeover(p: Part) = p.t == 4 && p.v.toInt() / 2 == 13
fun pins(p: Part) = if (p.t == 7 || changeover(p)) 3 else 2
fun fromJson(text: String): Circuit? = runCatching {
    val o = JSONObject(text)
    require(o.getString("format") == "circuitsim" && o.getInt("version") == 1)
    val p = o.getJSONArray("parts"); val w = o.getJSONArray("wires")
    require(p.length() <= 40 && w.length() <= 80)
    val parts = List(p.length()) { i -> val j = p.getJSONObject(i)
        Part(j.getInt("id"), kinds.indexOf(j.getString("type")), j.getDouble("x").toFloat(), j.getDouble("y").toFloat(), j.getInt("rotation"), j.getDouble("value")) }
    require(parts.all { it.id in 1..100000 && it.t >= 0 && it.r in 0..3 && it.v in ranges[it.t] && it.x.isFinite() && it.y.isFinite() })
    require(parts.map { it.id }.toSet().size == parts.size)
    val c = Circuit(parts, List(w.length()) { i -> val a = w.getJSONArray(i)
        for (h in 0..2 step 2) require(a.getInt(h + 1) in 0 until pins(parts.first { it.id == a.getInt(h) }))
        (a.getInt(0) * 3 + a.getInt(1)) to (a.getInt(2) * 3 + a.getInt(3)) })
    require(c.wires.all { c.index(it.first) >= 0 && c.index(it.second) >= 0 })
    c
}.getOrNull()
fun term(p: Part, t: Int): PointF {
    val (u, v) = if (p.t == 7) listOf(20f to -40f, -40f to 0f, 20f to 40f)[t] else if (changeover(p)) listOf(-40f to 0f, 40f to -20f, 40f to 20f)[t] else (if (t == 0) -40f else 40f) to 0f
    val a = p.r * PI / 2
    return PointF(p.x + (u * cos(a) - v * sin(a)).roundToInt(), p.y + (u * sin(a) + v * cos(a)).roundToInt())
}
fun solve(c: Circuit, st: MutableMap<Int, DoubleArray> = mutableMapOf(), h: Double = 1e-7, restart: Boolean = true, steps: Int = 1, commit: Boolean = false): Pair<DoubleArray, Int> {
    val np = c.parts.size
    val m = np + c.wires.size
    val gnd = c.parts.firstOrNull { it.t == 0 }?.let { it.id * 3 + 1 }
    fun node(k: Int) = if (k == gnd) 0.0 else (1 + 3 * c.index(k) + k % 3).toDouble()
    val a = DoubleArray(m * 5)
    c.parts.forEachIndexed { i, p ->
        // a changeover is always closed, to whichever throw is selected
        val b = if (changeover(p) && p.v.toInt() % 2 == 1) 2 else 1
        doubleArrayOf(p.t.toDouble(), node(p.id * 3), node(p.id * 3 + b), if (changeover(p)) 27.0 else p.v, if (p.t == 7) node(p.id * 3 + 2) else if (p.t == 4) contact[p.v.toInt() / 2] else 0.5).copyInto(a, i * 5)
    }
    c.wires.forEachIndexed { j, w ->
        doubleArrayOf(1.0, node(w.first), node(w.second), 1e-3, 0.0).copyInto(a, (np + j) * 5)
    }
    val out = DoubleArray(m * 3)
    val x = DoubleArray(m * 2)
    c.parts.forEachIndexed { i, p -> st[p.id]?.copyInto(x, i * 2) }
    val code = if (c.parts.none { it.t == 3 || it.t == 6 }) M.sim(3 * np + 1, m, a, out)
        else M.tran(3 * np + 1, m, a, x, out, h, steps, if (restart) 1 else 0)
    if (commit && code == 0) c.parts.forEachIndexed { i, p -> if (p.t == 3 || p.t == 6) st[p.id] = doubleArrayOf(x[2 * i], x[2 * i + 1]) }
    return (if (code == 0) out else DoubleArray(m * 3)) to code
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
