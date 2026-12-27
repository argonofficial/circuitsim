package s

import android.graphics.Paint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlin.math.*

object M {
    init { System.loadLibrary("sim") }
    external fun sim(n: Int, m: Int, c: DoubleArray, out: DoubleArray): Int
    external fun tran(n: Int, m: Int, c: DoubleArray, s: DoubleArray, out: DoubleArray, h: Double, steps: Int, restart: Int): Int
}
data class Part(val id: Int, val t: Int, val x: Float, val y: Float, val r: Int, val v: Double)
data class Circuit(val parts: List<Part> = listOf(), val wires: List<Pair<Int, Int>> = listOf()) {
    fun index(k: Int) = parts.indexOfFirst { it.id == k / 2 }
    fun pos(k: Int) = term(parts[index(k)], k % 2)
    override fun toString() = parts.joinToString("") { "P ${it.id} ${it.t} ${it.x} ${it.y} ${it.r} ${it.v}\n" } +
        wires.joinToString("") { "W ${it.first} ${it.second}\n" }
}
fun term(p: Part, t: Int): Offset {
    val s = if (t == 0) -40f else 40f
    val a = p.r * PI / 2
    return Offset(p.x + (s * cos(a)).roundToInt(), p.y + (s * sin(a)).roundToInt())
}
fun parse(s: String): Circuit? = runCatching {
    val rows = s.trim().lines().filter { it.isNotBlank() }.map { it.split(" ") }
    val c = Circuit(
        rows.filter { it[0] == "P" }.map { Part(it[1].toInt(), it[2].toInt(), it[3].toFloat(), it[4].toFloat(), it[5].toInt(), it[6].toDouble()) },
        rows.filter { it[0] == "W" }.map { it[1].toInt() to it[2].toInt() })
    require(c.parts.size <= 40 && c.wires.size <= 80)
    require(c.parts.all { it.t in 0..6 && (it.t != 6 || it.v in 1e-6..100.0) && (it.t != 3 || it.v in 1e-9..1.0) && it.v >= 0 && it.v <= 1e7 && (it.t != 1 || it.v >= 1) && (it.t != 2 || it.v <= 5) })
    require(c.wires.all { c.index(it.first) >= 0 && c.index(it.second) >= 0 })
    c
}.getOrNull()
fun solve(c: Circuit, st: MutableMap<Int, DoubleArray> = mutableMapOf(), h: Double = 1e-7, restart: Boolean = true, steps: Int = 1, commit: Boolean = false): Pair<DoubleArray, Int> {
    val np = c.parts.size
    val m = np + c.wires.size
    val gnd = c.parts.firstOrNull { it.t == 0 }?.let { it.id * 2 + 1 }
    fun node(k: Int) = if (k == gnd) 0.0 else (1 + 2 * c.index(k) + k % 2).toDouble()
    val a = DoubleArray(m * 5)
    c.parts.forEachIndexed { i, p ->
        doubleArrayOf(p.t.toDouble(), node(p.id * 2), node(p.id * 2 + 1), p.v, 0.5).copyInto(a, i * 5)
    }
    c.wires.forEachIndexed { j, w ->
        doubleArrayOf(1.0, node(w.first), node(w.second), 1e-3, 0.0).copyInto(a, (np + j) * 5)
    }
    val out = DoubleArray(m * 3)
    val x = DoubleArray(m * 2)
    c.parts.forEachIndexed { i, p -> st[p.id]?.copyInto(x, i * 2) }
    val code = if (c.parts.none { it.t == 3 || it.t == 6 }) M.sim(2 * np + 1, m, a, out)
        else M.tran(2 * np + 1, m, a, x, out, h, steps, if (restart) 1 else 0)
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
val names = listOf("Red", "Green", "Blue", "Yellow", "White", "Orange")
val tints = listOf(Color.Red, Color.Green, Color(0xFF4080FF), Color.Yellow, Color.White, Color(0xFFFF9020))

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getPreferences(MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf<Boolean?>(null) }
            val d = dark ?: isSystemInDarkTheme()
            MaterialTheme(if (d) darkColorScheme(primary = Color(0xFF7DD3FC), background = Color(0xFF0B1020), surface = Color(0xFF111831), surfaceVariant = Color(0xFF1F2A4D))
                else lightColorScheme(primary = Color(0xFF3557C9), background = Color(0xFFF4F6FF), surfaceVariant = Color(0xFFDFE6FA))) {
                App(parse(prefs.getString("c", "")!!) ?: Circuit(), { prefs.edit().putString("c", it).apply() }) { dark = !d }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(start: Circuit, save: (String) -> Unit, theme: () -> Unit) {
    var c by remember { mutableStateOf(start) }
    var undo by remember { mutableStateOf(listOf<Circuit>()) }
    var redo by remember { mutableStateOf(listOf<Circuit>()) }
    var mode by remember { mutableStateOf("Move") }
    var sel by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<Part?>(null) }
    var info by remember { mutableStateOf("") }
    val density = LocalDensity.current.density
    var zoom by remember { mutableStateOf(density) }
    var off by remember { mutableStateOf(Offset.Zero) }
    var view by remember { mutableStateOf(Size.Zero) }
    var time by remember { mutableStateOf(0L) }
    val caps = remember { mutableMapOf<Int, DoubleArray>() }
    var resets by remember { mutableStateOf(0) }
    var live by remember { mutableStateOf(c to solve(c)) }
    fun res() = if (live.first == c) live.second else solve(c, caps)
    LaunchedEffect(c, resets) {
        live = c to solve(c, caps)
        var last = withFrameNanos { it }
        var first = true
        while (c.parts.any { it.t == 3 || it.t == 6 }) {
            val now = withFrameNanos { it }
            val h = ((now - last) / 1e9).coerceIn(1e-4, .05) / 20
            last = now
            live = c to solve(c, caps, h, first, 20, true)
            first = false
        }
    }
    val clip = LocalClipboardManager.current
    LaunchedEffect(c) { save(c.toString()) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { time = it } }
    fun record() { undo = (undo + c).takeLast(100); redo = listOf() }
    fun change(n: Circuit) { if (n != c) { record(); c = n; info = "" } }
    fun update(p: Part) { c = c.copy(parts = c.parts.map { if (it.id == p.id) p else it }) }
    fun partAt(w: Offset) = c.parts.lastOrNull { (Offset(it.x, it.y) - w).getDistance() < 28 }
    fun wireAt(w: Offset) = c.wires.indexOfFirst {
        val a = c.pos(it.first); val b = c.pos(it.second)
        (w - a).getDistance() + (w - b).getDistance() - (a - b).getDistance() < 3
    }
    fun add(t: Int) {
        if (c.parts.size >= 40) return
        val id = (c.parts.maxOfOrNull { it.id } ?: 0) + 1
        val mid = (Offset(view.width / 2, view.height / 2) - off) / zoom
        val y = mid.y + (c.parts.size % 5 - 2) * 60
        change(c.copy(parts = c.parts + Part(id, t, (mid.x / 20).roundToInt() * 20f, (y / 20).roundToInt() * 20f, 0, listOf(9.0, 330.0, 0.0, 0.001, 0.0, 0.0, 0.1)[t])))
        sel = id
        caps.remove(id)
    }
    fun tap(w: Offset) {
        if (mode == "Wire") {
            val k = c.parts.flatMap { listOf(it.id * 2, it.id * 2 + 1) }.firstOrNull { (c.pos(it) - w).getDistance() < 20 } ?: return
            val from = pending
            if (from == null) pending = k else {
                if (from != k && c.wires.size < 80 && (from to k) !in c.wires && (k to from) !in c.wires) change(c.copy(wires = c.wires + (from to k)))
                pending = null
            }
            return
        }
        val p = partAt(w)
        sel = p?.id
        val j = wireAt(w)
        if (p != null && p.t == 4 && (mode == "Move" || mode == "Edit")) change(c.copy(parts = c.parts.map { if (it.id == p.id) p.copy(v = 1 - p.v) else it }))
        else if (p != null) when (mode) {
            "Edit" -> if (p.t != 5) editing = p
            "Rotate" -> change(c.copy(parts = c.parts.map { if (it.id == p.id) p.copy(r = (p.r + 1) % 4) else it }))
            "Erase" -> change(Circuit(c.parts - p, c.wires.filter { it.first / 2 != p.id && it.second / 2 != p.id }))
        } else if (j >= 0) {
            if (mode == "Erase") change(c.copy(wires = c.wires.filterIndexed { i, _ -> i != j }))
            else (c.parts.size + j).let { info = "Wire 1 mΩ  ${fmt(res().first[3 * it], "V")}  ${fmt(res().first[3 * it + 1], "A")}" }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("CircuitSim") }, actions = {
                TextButton({ undo.lastOrNull()?.let { redo = redo + c; c = it; undo = undo.dropLast(1); pending = null } }) { Text("Undo") }
                TextButton({ redo.lastOrNull()?.let { undo = undo + c; c = it; redo = redo.dropLast(1); pending = null } }) { Text("Redo") }
                TextButton(theme) { Text("Theme") }
            })
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                Column(Modifier.navigationBarsPadding().padding(12.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Move", "Wire", "Edit", "Rotate", "Erase").forEach { m ->
                            FilterChip(mode == m, { mode = m; pending = null }, { Text(m) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("+ Battery", "+ Resistor", "+ LED", "+ Capacitor", "+ Switch", "+ Diode", "+ Inductor").forEachIndexed { i, s -> FilledTonalButton({ add(i) }) { Text(s) } }
                        TextButton({ caps.clear(); resets++ }) { Text("Discharge") }
                        TextButton({ clip.setText(AnnotatedString(c.toString())) }) { Text("Export") }
                        TextButton({ val n = clip.getText()?.text?.let(::parse); if (n != null) change(n) else info = "Invalid circuit" }) { Text("Import") }
                        TextButton({ change(Circuit()); pending = null }) { Text("Clear") }
                    }
                }
            }
        }
    ) { pad ->
        val fg = MaterialTheme.colorScheme.onSurface
        val accent = MaterialTheme.colorScheme.primary
        val card = MaterialTheme.colorScheme.surfaceVariant
        Box(Modifier.padding(pad).fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = (down.position - off) / zoom
                    var drag = if (mode == "Move") partAt(start) else null
                    var travel = Offset.Zero
                    var moved = false
                    do {
                        val e = awaitPointerEvent()
                        val pan = e.calculatePan()
                        travel += pan
                        if (e.changes.size > 1) {
                            val z = (zoom * e.calculateZoom()).coerceIn(.5f, 10f)
                            val f = e.calculateCentroid()
                            if (f != Offset.Unspecified) off = f - (f - off) * (z / zoom) + pan
                            zoom = z; drag = null; moved = true
                        } else if (moved || travel.getDistance() > viewConfiguration.touchSlop) {
                            val p = drag
                            if (p != null) {
                                if (!moved) record()
                                val w = Offset(p.x, p.y) + travel / zoom
                                update(p.copy(x = (w.x / 20).roundToInt() * 20f, y = (w.y / 20).roundToInt() * 20f))
                            } else if (mode == "Move") off += pan
                            moved = true
                        }
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    if (!moved) tap(start)
                }
            }) {
                view = size
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg.toArgb(); textSize = 11f }
                fun text(s: String, x: Float, y: Float) = drawContext.canvas.nativeCanvas.drawText(s, x, y, paint)
                fun line(a: Offset, b: Offset, col: Color = fg) = drawLine(col, a, b, 2f, StrokeCap.Round)
                fun flow(a: Offset, b: Offset, i: Double) {
                    if (abs(i) < 1e-6) return
                    val len = (b - a).getDistance()
                    var k = ((time / 1000.0 * 12 * log10(abs(i) / 1e-6)) % 16).toFloat()
                    if (i < 0) k = 16 - k
                    while (k < len) { drawCircle(accent, 2.5f, a + (b - a) * (k / len)); k += 16 }
                }
                withTransform({ translate(off.x, off.y); scale(zoom, zoom, Offset.Zero) }) {
                    val gx = (-off.x / zoom / 20).toInt() * 20
                    val gy = (-off.y / zoom / 20).toInt() * 20
                    for (x in 0..(size.width / zoom / 20).toInt() + 1) for (y in 0..(size.height / zoom / 20).toInt() + 1)
                        drawCircle(fg.copy(alpha = .15f), 1f, Offset(gx + x * 20f, gy + y * 20f))
                    c.wires.forEachIndexed { j, w ->
                        val a = c.pos(w.first); val b = c.pos(w.second)
                        val i = res().first[3 * (c.parts.size + j) + 1]
                        drawLine(Color(0xFF2DD4BF), a, b, 4f, StrokeCap.Round); flow(a, b, i)
                        text(fmt(i, "A"), (a.x + b.x) / 2, (a.y + b.y) / 2 - 4)
                    }
                    c.parts.forEachIndexed { n, p ->
                        val v = res().first[3 * n]; val i = res().first[3 * n + 1]; val w = res().first[3 * n + 2]
                        val o = Offset(p.x, p.y)
                        val col = if (p.id == sel) accent else fg
                        fun at(x: Float, y: Float) = o + Offset(x, y)
                        drawRoundRect(card.copy(alpha = .85f), at(-28f, -22f), Size(56f, 44f), CornerRadius(16f))
                        if (p.id == sel) drawRoundRect(accent, at(-28f, -22f), Size(56f, 44f), CornerRadius(16f), style = Stroke(2f))
                        rotate(p.r * 90f, o) {
                            if (p.t == 2 && i > 1e-5) drawCircle(tints[p.v.toInt()].copy(alpha = (.15 + .8 * min(1.0, i / .02)).toFloat()), 24f, o)
                            val gap = if (p.t == 0 || p.t == 3) 5f else if (p.t == 2 || p.t == 5) 13f else if (p.t == 6) 21f else 15f
                            line(at(-40f, 0f), at(-gap, 0f), col); line(at(gap, 0f), at(40f, 0f), col)
                            when (p.t) {
                                0 -> { line(at(-5f, -18f), at(-5f, 18f), col); line(at(5f, -9f), at(5f, 9f), col) }
                                1 -> {
                                    drawRoundRect(Color(0xFFE8C99B), at(-17f, -9f), Size(34f, 18f), CornerRadius(9f))
                                    var digits = p.v.roundToLong(); var exp = 0
                                    while (digits >= 100) { digits = (digits + 5) / 10; exp++ }
                                    val bands = listOf(Color.Black, Color(0xFF7B4A12), Color.Red, Color(0xFFFF8800), Color.Yellow, Color(0xFF22AA44), Color.Blue, Color(0xFF8844CC), Color.Gray, Color.White)
                                    val tenths = (p.v * 10).roundToInt().coerceAtMost(99)
                                    val code = if (p.v < 10) listOf(bands[tenths / 10], bands[tenths % 10], Color(0xFFD4AF37)) else listOf(bands[(digits / 10).toInt()], bands[(digits % 10).toInt()], bands[exp.coerceIn(0, 9)])
                                    code.forEachIndexed { k, color -> drawLine(color, at(-9f + 7 * k, -7f), at(-9f + 7 * k, 7f), 4f, StrokeCap.Round) }
                                }
                                3 -> { drawLine(col, at(-5f, -14f), at(-5f, 14f), 4f, StrokeCap.Round); drawLine(col, at(5f, -14f), at(5f, 14f), 4f, StrokeCap.Round) }
                                5 -> {
                                    val tri = Path().apply { moveTo(p.x - 12, p.y - 11); lineTo(p.x + 11, p.y); lineTo(p.x - 12, p.y + 11); close() }
                                    drawPath(tri, col); drawPath(tri, col, style = Stroke(4f, join = StrokeJoin.Round))
                                    drawLine(col, at(13f, -11f), at(13f, 11f), 4f, StrokeCap.Round)
                                }
                                6 -> for (k in 0..2) drawArc(col, 180f, 180f, false, at(-21f + 14 * k, -7f), Size(14f, 14f), style = Stroke(3f, cap = StrokeCap.Round))
                                4 -> {
                                    drawCircle(col, 4f, at(-15f, 0f)); drawCircle(col, 4f, at(15f, 0f))
                                    drawLine(col, at(-15f, 0f), if (p.v > .5) at(15f, 0f) else at(11f, -16f), 4f, StrokeCap.Round)
                                }
                                else -> {
                                    drawCircle(tints[p.v.toInt()], 13f, o)
                                    drawCircle(col, 13f, o, style = Stroke(2f))
                                    drawLine(col, at(13f, -10f), at(13f, 10f), 4f, StrokeCap.Round)
                                }
                            }
                            flow(at(-40f, 0f), at(40f, 0f), if (p.t == 0) -i else i)
                        }
                        for (t in 0..1) drawCircle(if (pending == p.id * 2 + t) Color(0xFFFFC040) else Color(0xFF30A080), 5f, term(p, t))
                        val warn = when {
                            p.t == 2 && i > .03 -> " OVERCURRENT"
                            p.t == 2 && v < -5 -> " REVERSE LIMIT"
                            p.t == 1 && w > .25 -> " OVER 0.25W"
                            p.t == 0 && p.v > 0 && i > 1.8 * p.v -> " SHORT"
                            else -> ""
                        }
                        val label = when (p.t) { 0 -> "+ ${p.v} V"; 1 -> fmt(p.v, "Ω"); 2 -> names[p.v.toInt()]; else -> "" }
                        val tag = when (p.t) { 3 -> "${fmt(p.v, "F")}"; 4 -> if (p.v > .5) "closed" else "open"; 5 -> "1N4148"; 6 -> fmt(p.v, "H"); else -> null }
                        text((tag ?: label) + warn, p.x - 30, p.y + 32)
                        text("${fmt(v, "V")}  ${fmt(i, "A")}", p.x - 40, p.y - 25)
                    }
                }
            }
            val s = c.parts.indexOfFirst { it.id == sel }
            val status = when {
                res().second != 0 -> "Solver error ${res().second}"
                info.isNotEmpty() -> info
                s >= 0 -> "P = ${fmt(res().first[3 * s + 2], "W")}" + if (c.parts[s].t == 0) "  Rint 0.5 Ω" else ""
                else -> ""
            }
            if (status.isNotEmpty()) ElevatedCard(Modifier.padding(12.dp), shape = RoundedCornerShape(20.dp)) { Text(status, Modifier.padding(10.dp)) }
        }
    }
    editing?.let { p ->
        var s by remember(p) { mutableStateOf(if (p.t == 3) (p.v * 1e6).toString() else p.v.toString()) }
        fun done(v: Double) { change(c.copy(parts = c.parts.map { if (it.id == p.id) p.copy(v = v) else it })); editing = null }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(listOf("Volts (0–100)", "Ohms (1–10M)", "LED color", "Microfarads", "Switch", "Diode", "Henries")[p.t]) },
            text = {
                if (p.t == 2) Column { names.forEachIndexed { i, n -> TextButton({ done(i.toDouble()) }) { Text(n) } } }
                else OutlinedTextField(s, { s = it }, singleLine = true, shape = RoundedCornerShape(16.dp))
            },
            confirmButton = {
                if (p.t != 2) TextButton({
                    s.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { done(if (p.t == 3) (it / 1e6).coerceIn(1e-9, 1.0) else if (p.t == 0) it.coerceIn(0.0, 100.0) else if (p.t == 6) it.coerceIn(1e-6, 100.0) else it.coerceIn(1.0, 1e7)) }
                }) { Text("OK") }
            })
    }
}
