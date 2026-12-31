package s
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.*
import kotlin.math.*

class BoardView(x: Context, a: AttributeSet?) : View(x, a) {
    var onStatus: (String) -> Unit = {}
    var onEdit: (Part) -> Unit = {}
    var onSave: (String) -> Unit = {}
    var mode = "Move"
        set(v) { field = v; pending = null; invalidate() }
    private val caps = mutableMapOf<Int, DoubleArray>()
    private val undo = ArrayDeque<Circuit>(); private val redo = ArrayDeque<Circuit>()
    var c = Circuit(); private set
    private var res = solve(c)
    private var fresh = true; private var last = 0L; private var shown = 0L
    private var sel: Int? = null; private var wire = -1; private var pending: Int? = null
    private var zoom = resources.displayMetrics.density * 1.2f; private var ox = 0f; private var oy = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun col(id: Int) = resources.getColor(id, context.theme)
    private val tints = resources.getIntArray(R.array.led_tints)
    private fun str(id: Int) = context.getString(id)

    // solve, then blow any fuse carrying more than its rating and solve again
    private fun run(h: Double = 1e-7, restart: Boolean = true, steps: Int = 1, commit: Boolean = false): Sol {
        val first = solve(c, caps, h, restart, steps, commit)
        val blown = c.parts.indices.filter { c.parts[it].t == 13 && c.parts[it].s == 0.0 && abs(first.first[3 * it + 1]) > c.parts[it].v }.map { c.parts[it].id }
        if (blown.isEmpty()) return first
        c = c.copy(parts = c.parts.map { if (it.id in blown) it.copy(s = 1.0) else it })
        onSave(c.toJson())
        return solve(c, caps)
    }
    fun load(n: Circuit) { c = n; sel = null; wire = -1; pending = null; fresh = true; res = run(); onSave(c.toJson()); report(); invalidate() }
    fun change(n: Circuit) { if (n != c) { undo.addLast(c); if (undo.size > 100) undo.removeFirst(); redo.clear(); val s = sel; load(n); sel = s; report() } }
    fun undo() { undo.removeLastOrNull()?.let { redo.addLast(c); load(it) } }
    fun redo() { redo.removeLastOrNull()?.let { undo.addLast(c); load(it) } }
    fun discharge() { caps.clear(); load(c) }
    fun setValue(id: Int, v: Double) {
        val parts = c.parts.map { if (it.id == id) it.copy(v = v) else it }
        // drop wires on a pin that the new variety doesn't have
        fun exists(k: Int) = k / K != id || k % K < pins(parts.first { it.id == id })
        change(c.copy(parts = parts, wires = c.wires.filter { exists(it.first) && exists(it.second) }))
    }
    fun add(t: Int, v: Double) {
        if (c.parts.size >= 40) return
        val id = (c.parts.maxOfOrNull { it.id } ?: 0) + 1
        caps.remove(id)
        val x = ((width / 2 - ox) / zoom / 20).roundToInt() * 20f
        val y = (((height / 2 - oy) / zoom + (c.parts.size % 5 - 2) * 60) / 20).roundToInt() * 20f
        sel = id; wire = -1
        change(c.copy(parts = c.parts + Part(id, t, x, y, 0, v, if (t == 10) 0.5 else 0.0)))
    }
    private fun value(q: Part) = when (q.t) { 0 -> "${q.v} V"; 1 -> fmt(q.v, "Ω"); 2 -> resources.getStringArray(R.array.led_colors)[q.v.toInt()]; 3 -> fmt(q.v, "F"); 4 -> if (changeover(q)) "position ${q.v.toInt() % 2 + 1}" else str(if (q.v.toInt() % 2 == 1) R.string.state_closed else R.string.state_open); 5, 7, 8, 9, 11 -> nameOf(q.t, q.v); 10 -> "${fmt(q.v, "Ω")} · ${(q.s * 100).roundToInt()}%"; 12 -> "${q.v} V lamp"; 13 -> if (q.s > 0) "blown" else fmt(q.v, "A"); else -> fmt(q.v, "H") }
    private fun report() {
        val i = c.parts.indexOfFirst { it.id == sel }
        val k = if (wire >= 0 && wire < c.wires.size) c.parts.size + wire else i
        onStatus(when {
            res.second != 0 -> context.getString(R.string.solver_error, res.second)
            k < 0 -> ""
            else -> (if (wire >= 0) str(R.string.wire_title) else "${resources.getStringArray(R.array.part_names)[c.parts[i].t]} · ${value(c.parts[i])}") +
                (if (wire < 0) res.seg[c.parts[i].id]?.let { cur -> "\nlit: " + segments(c.parts[i].t).filterIndexed { n, _ -> cur[n] > 1e-4 }.joinToString(" ") } ?: "" else "") +
                "\n${fmt(res.first[3 * k], "V")}    ${fmt(res.first[3 * k + 1], "A")}    ${fmt(res.first[3 * k + 2], "W")}"
        })
    }

    private fun line(g: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, w: Float = 2.5f) {
        p.color = color; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND; p.style = Paint.Style.STROKE
        g.drawLine(x1, y1, x2, y2, p); p.style = Paint.Style.FILL
    }
    private fun flow(g: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, i: Double) {
        val len = hypot(x2 - x1, y2 - y1)
        if (abs(i) < 1e-6 || len < 1) return
        var k = ((System.nanoTime() / 1e9 * 12 * log10(abs(i) / 1e-6)) % 16).toFloat()
        if (i < 0) k = 16 - k
        p.color = col(R.color.accent)
        while (k < len) { g.drawCircle(x1 + (x2 - x1) * k / len, y1 + (y2 - y1) * k / len, 2.2f, p); k += 16 }
        postInvalidateOnAnimation()
    }

    override fun onDraw(g: Canvas) {
        val now = System.nanoTime()
        if (c.parts.any { it.t == 3 || it.t == 6 }) {
            // solve about 30 times a second, not on every screen refresh
            val dt = (now - last) / 1e9
            if (fresh || dt >= 1.0 / 32) {
                res = run(dt.coerceIn(1e-4, .05) / 4, fresh, 4, true); fresh = false; last = now
                if (now - shown > 200_000_000) { shown = now; post { report() } }
            }
            postInvalidateOnAnimation()
        } else last = now
        val fg = col(R.color.fg)
        g.drawColor(col(R.color.bg))
        g.translate(ox, oy); g.scale(zoom, zoom)
        p.color = col(R.color.dot)
        val gx = floor(-ox / zoom / 20) * 20; val gy = floor(-oy / zoom / 20) * 20
        for (i in 0..(width / zoom / 20).toInt() + 1) for (j in 0..(height / zoom / 20).toInt() + 1) g.drawCircle(gx + i * 20, gy + j * 20, 1f, p)
        c.wires.forEachIndexed { j, w ->
            val a = c.pos(w.first); val b = c.pos(w.second)
            line(g, a.x, a.y, b.x, b.y, if (j == wire) col(R.color.accent) else col(R.color.wire), 4f)
            flow(g, a.x, a.y, b.x, b.y, res.first[3 * (c.parts.size + j) + 1])
        }
        c.parts.forEachIndexed { n, q ->
            val v = res.first[3 * n]; val i = res.first[3 * n + 1]; val w = res.first[3 * n + 2]
            if (q.t == 8 || q.t == 9) { display(g, q); return@forEachIndexed }
            g.save(); g.translate(q.x, q.y); g.save(); g.rotate(q.r * 90f)
            p.color = col(R.color.surface); g.drawRoundRect(-29f, -23f, 29f, 23f, 16f, 16f, p)
            if (q.id == sel) { p.color = col(R.color.accent); p.style = Paint.Style.STROKE; p.strokeWidth = 2f; g.drawRoundRect(-29f, -23f, 29f, 23f, 16f, 16f, p); p.style = Paint.Style.FILL }
            if (q.t == 2 && i > 1e-5) { p.color = tints[q.v.toInt()]; p.alpha = (50 + 200 * min(1.0, i / .02)).toInt(); g.drawCircle(0f, 0f, 21f, p) }
            val gap = when (q.t) { 0, 3 -> 5f; 2, 5 -> 12f; 6 -> 20f; 10 -> 17f; 12 -> 13f; 13 -> 16f; else -> 15f }
            if (q.t == 12 && w > 0.02) { p.color = tints[3]; p.alpha = (40 + 215 * min(1.0, w)).toInt(); g.drawCircle(0f, 0f, 21f, p) }
            if (q.t != 7 && q.t != 11 && !changeover(q)) { line(g, -40f, 0f, -gap, 0f, fg); line(g, gap, 0f, 40f, 0f, fg) }
            when (q.t) {
                0 -> { line(g, -5f, -15f, -5f, 15f, fg); line(g, 5f, -7f, 5f, 7f, fg, 5f) }
                1 -> { p.color = col(R.color.resistor_body); g.drawRoundRect(-17f, -8f, 17f, 8f, 8f, 8f, p); for (k in -1..1) line(g, k * 7f, -5f, k * 7f, 5f, col(R.color.resistor_band), 3f) }
                2 -> { p.color = tints[q.v.toInt()]; g.drawCircle(0f, 0f, 12f, p); line(g, 13f, -9f, 13f, 9f, fg) }
                3 -> { line(g, -5f, -13f, -5f, 13f, fg, 4f); line(g, 5f, -13f, 5f, 13f, fg, 4f) }
                4 -> if (changeover(q)) {
                    val up = if (q.v.toInt() % 2 == 1) 20f else -20f
                    line(g, -40f, 0f, -15f, 0f, fg); line(g, -15f, 0f, 15f, up, fg, 4f)
                    p.color = fg; g.drawCircle(-15f, 0f, 4f, p)
                    for (s in listOf(-20f, 20f)) { line(g, 15f, s, 40f, s, fg); p.color = fg; g.drawCircle(15f, s, 4f, p) }
                } else { line(g, -15f, 0f, if (q.v.toInt() % 2 == 1) 15f else 11f, if (q.v.toInt() % 2 == 1) 0f else -15f, fg, 4f); p.color = fg; g.drawCircle(-15f, 0f, 4f, p); g.drawCircle(15f, 0f, 4f, p) }
                5 -> { for (k in 0..10) line(g, -11f + k * 2, -(10f - k), -11f + k * 2, 10f - k, fg, 3f); line(g, 12f, -10f, 12f, 10f, fg, 4f)
                    when (q.v.toInt()) {
                        16 -> { line(g, 12f, -10f, 17f, -14f, fg); line(g, 12f, 10f, 7f, 14f, fg) }
                        17 -> { line(g, 12f, -10f, -12f, 10f, fg) ; line(g, -12f, -10f, -12f, 10f, fg, 4f) }
                        18 -> { p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = fg; g.drawCircle(0f, 0f, 17f, p); p.style = Paint.Style.FILL }
                    } }
                7 -> { line(g, -40f, 0f, -8f, 0f, fg); line(g, -8f, -14f, -8f, 14f, fg, 4f)
                    for (s in listOf(-1f, 1f)) { line(g, -8f, s * 6f, 20f, s * 24f, fg); line(g, 20f, s * 24f, 20f, s * 40f, fg) }
                    if (q.v > 0) { line(g, 12f, 19f, 3f, 19f, fg); line(g, 12f, 19f, 9f, 11f, fg) } else { line(g, -4f, 9f, 6f, 9f, fg); line(g, -4f, 9f, 0f, 17f, fg) } }
                10 -> { p.color = col(R.color.resistor_body); g.drawRoundRect(-17f, -8f, 17f, 8f, 3f, 3f, p)
                    val wx = -13f + 26f * q.s.toFloat()
                    line(g, 0f, -40f, 0f, -20f, fg); line(g, 0f, -20f, wx, -10f, fg); line(g, wx, -10f, wx - 4f, -16f, fg); line(g, wx, -10f, wx + 4f, -15f, fg) }
                11 -> { line(g, -40f, 0f, -10f, 0f, fg); line(g, -10f, -14f, -10f, 14f, fg, 4f); line(g, -3f, -16f, -3f, 16f, fg, 4f)
                    for (s in listOf(-1f, 1f)) { line(g, -3f, s * 12f, 20f, s * 12f, fg); line(g, 20f, s * 12f, 20f, s * 40f, fg) }
                    line(g, -3f, 0f, 20f, 0f, fg); line(g, 20f, 0f, 20f, 12f, fg)
                    val tip = if (q.v > 0) -1f else 16f; val back = if (q.v > 0) 6f else 9f
                    line(g, tip, 0f, back, -5f, fg); line(g, tip, 0f, back, 5f, fg) }
                12 -> { p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = fg; g.drawCircle(0f, 0f, 13f, p); p.style = Paint.Style.FILL
                    line(g, -9f, -9f, 9f, 9f, fg); line(g, -9f, 9f, 9f, -9f, fg) }
                13 -> { p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = fg; g.drawRect(-16f, -7f, 16f, 7f, p); p.style = Paint.Style.FILL
                    if (q.s > 0) { line(g, -16f, 0f, -5f, -4f, col(R.color.warning)); line(g, 5f, 4f, 16f, 0f, col(R.color.warning)) } else line(g, -16f, 0f, 16f, 0f, fg) }
                else -> { p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = fg; for (k in 0..2) g.drawArc(-20f + 13.4f * k, -7f, -6.6f + 13.4f * k, 7f, 180f, 180f, false, p); p.style = Paint.Style.FILL }
            }
            if (q.t != 7 && q.t != 11) flow(g, -40f, 0f, 40f, 0f, if (q.t == 0) -i else i)
            g.restore()
            val warn = when { q.t == 2 && i > .03 -> str(R.string.warn_overcurrent); q.t == 2 && v < -5 -> str(R.string.warn_reverse); q.t == 12 && v > 1.3 * q.v -> "overvoltage"; q.t == 1 && w > .25 -> str(R.string.warn_power); q.t == 0 && q.v > 0 && i > 1.8 * q.v -> str(R.string.warn_short); else -> null }
            p.textAlign = Paint.Align.CENTER; p.textSize = 10f
            p.color = if (warn != null) col(R.color.warning) else col(R.color.muted)
            g.drawText(warn ?: value(q), 0f, if (q.r % 2 == 0) 36f else 54f, p)
            g.restore()
            for (t in 0 until pins(q)) { val m = term(q, t); p.color = if (pending == q.id * K + t) col(R.color.pending) else col(R.color.wire); g.drawCircle(m.x, m.y, 5f, p) }
        }
    }

    // the digit with its segments lit according to the current in each one
    private fun display(g: Canvas, q: Part) {
        val cur = res.seg[q.id]
        val half = if (q.t == 8) 48f else 84f
        val tint = tints[q.v.toInt() % 100]
        g.save(); g.translate(q.x, q.y); g.rotate(q.r * 90f)
        p.color = col(R.color.surface); g.drawRoundRect(-half, -52f, half, 52f, 8f, 8f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = col(if (q.id == sel) R.color.accent else R.color.muted)
        g.drawRoundRect(-half, -52f, half, 52f, 8f, 8f, p); p.style = Paint.Style.FILL
        val names = if (q.t == 8) pins7 else pins14
        p.textAlign = Paint.Align.CENTER; p.textSize = 7f
        names.forEachIndexed { t, name ->
            val m = term(q.copy(x = 0f, y = 0f, r = 0), t)
            line(g, m.x, m.y, m.x, if (m.y < 0) -52f else 52f, col(R.color.fg))
            p.color = col(R.color.muted); g.drawText(name, m.x, if (m.y < 0) -43f else 47f, p)
        }
        g.skew(-0.08f, 0f)   // real digits lean slightly
        segments(q.t).forEachIndexed { n, name ->
            val i = cur?.getOrNull(n) ?: 0.0
            val lit = i > 1e-4
            val color = if (lit) tint else col(R.color.muted)
            val alpha = if (lit) (90 + 165 * min(1.0, i / .01)).toInt() else 45
            fun bar(x1: Float, y1: Float, x2: Float, y2: Float) {
                p.color = color; p.alpha = alpha; p.strokeWidth = 5f; p.strokeCap = Paint.Cap.ROUND; p.style = Paint.Style.STROKE
                g.drawLine(x1, y1, x2, y2, p); p.style = Paint.Style.FILL; p.alpha = 255
            }
            when (name) {
                "a" -> bar(-14f, -32f, 14f, -32f)
                "b" -> bar(18f, -28f, 18f, -4f)
                "c" -> bar(18f, 4f, 18f, 28f)
                "d" -> bar(-14f, 32f, 14f, 32f)
                "e" -> bar(-18f, 4f, -18f, 28f)
                "f" -> bar(-18f, -28f, -18f, -4f)
                "g" -> bar(-14f, 0f, 14f, 0f)
                "g1" -> bar(-13f, 0f, -4f, 0f)
                "g2" -> bar(4f, 0f, 13f, 0f)
                "h" -> bar(-12f, -25f, -5f, -7f)
                "j" -> bar(0f, -25f, 0f, -7f)
                "k" -> bar(12f, -25f, 5f, -7f)
                "l" -> bar(-12f, 25f, -5f, 7f)
                "m" -> bar(0f, 7f, 0f, 25f)
                "n" -> bar(12f, 25f, 5f, 7f)
                else -> { p.color = color; p.alpha = alpha; g.drawCircle(27f, 32f, 3.5f, p); p.alpha = 255 }
            }
        }
        g.restore()
        if (cur != null && cur.any { it > .03 }) { p.color = col(R.color.warning); p.textSize = 10f; g.drawText(str(R.string.warn_overcurrent), q.x, q.y + 80f, p) }
        for (t in 0 until pins(q)) { val m = term(q, t); p.color = if (pending == q.id * K + t) col(R.color.pending) else col(R.color.wire); g.drawCircle(m.x, m.y, 5f, p) }
    }

    private val scale = ScaleGestureDetector(x, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val n = (zoom * d.scaleFactor).coerceIn(.8f, 10f); val k = n / zoom
            ox = d.focusX - (d.focusX - ox) * k; oy = d.focusY - (d.focusY - oy) * k; zoom = n; invalidate(); return true
        }
    })
    private var dx = 0f; private var dy = 0f; private var px = 0f; private var py = 0f
    private var drag: Part? = null; private var moved = false; private var multi = false
    override fun onTouchEvent(e: MotionEvent): Boolean {
        scale.onTouchEvent(e)
        val x = (e.x - ox) / zoom; val y = (e.y - oy) / zoom
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dx = e.x; dy = e.y; px = e.x; py = e.y; moved = false; multi = false; drag = if (mode == "Move") partAt(x, y) else null }
            MotionEvent.ACTION_POINTER_DOWN -> multi = true
            MotionEvent.ACTION_MOVE -> if (!multi && (moved || hypot(e.x - dx, e.y - dy) > ViewConfiguration.get(context).scaledTouchSlop)) {
                val d = drag
                if (d != null) {
                    if (!moved) { undo.addLast(c); redo.clear() }
                    val nx = ((d.x + (e.x - dx) / zoom) / 20).roundToInt() * 20f; val ny = ((d.y + (e.y - dy) / zoom) / 20).roundToInt() * 20f
                    load(c.copy(parts = c.parts.map { if (it.id == d.id) d.copy(x = nx, y = ny) else it })); sel = d.id
                } else { ox += e.x - px; oy += e.y - py }
                moved = true; px = e.x; py = e.y; invalidate()
            }
            MotionEvent.ACTION_UP -> if (!moved && !multi) tap(x, y)
        }
        return true
    }
    private val timers = mutableMapOf<Int, Runnable>()
    private fun later(q: Part, from: Double, to: Double, ms: Long) {
        val r = Runnable { load(c.copy(parts = c.parts.map { if (it.id == q.id && it.v == from) it.copy(v = to) else it })) }
        timers[q.id] = r; postDelayed(r, ms)
    }
    private fun flip(q: Part) {
        val waiting = timers.remove(q.id)
        waiting?.let { removeCallbacks(it) }
        val on = (q.v.toInt() xor 1).toDouble()
        // delay-on: a tap starts the countdown, a second tap during it restarts it
        if (q.v.toInt() == 30) return later(q, 30.0, 31.0, 5000)
        setValue(q.id, on)
        if (on.toInt() == 29) later(q, 29.0, 28.0, 10000)
        // momentary push buttons spring back
        if (q.v.toInt() / 2 in 1..3) postDelayed({ load(c.copy(parts = c.parts.map { if (it.id == q.id && it.v == on) it.copy(v = q.v) else it })) }, 1200)
    }
    private fun partAt(x: Float, y: Float) = c.parts.lastOrNull {
        if (it.t != 8 && it.t != 9) return@lastOrNull hypot(it.x - x, it.y - y) < 28
        val w = if (it.t == 8) 48f else 84f
        abs(x - it.x) < (if (it.r % 2 == 0) w else 52f) && abs(y - it.y) < (if (it.r % 2 == 0) 52f else w)
    }
    private fun tap(x: Float, y: Float) {
        if (mode == "Wire") {
            // the nearest pin, because display pins are close together
            val k = c.parts.flatMap { List(pins(it)) { t -> it.id * K + t } }.minByOrNull { val m = c.pos(it); hypot(m.x - x, m.y - y) }
                ?.takeIf { val m = c.pos(it); hypot(m.x - x, m.y - y) < 20 } ?: return
            val from = pending
            if (from == null) pending = k else {
                pending = null
                if (from != k && c.wires.size < 80 && (from to k) !in c.wires && (k to from) !in c.wires) change(c.copy(wires = c.wires + (from to k)))
            }
            invalidate(); return
        }
        val q = partAt(x, y)
        sel = q?.id
        wire = if (q != null) -1 else c.wires.indexOfFirst { val a = c.pos(it.first); val b = c.pos(it.second); hypot(a.x - x, a.y - y) + hypot(b.x - x, b.y - y) - hypot(a.x - b.x, a.y - b.y) < 3 }
        if (q != null) when {
            mode == "Erase" -> change(Circuit(c.parts - q, c.wires.filter { it.first / K != q.id && it.second / K != q.id }))
            mode == "Rotate" -> change(c.copy(parts = c.parts.map { if (it.id == q.id) q.copy(r = (q.r + 1) % 4) else it }))
            q.t == 4 -> flip(q)
            mode == "Edit" -> onEdit(q)
            // tap: turn the potentiometer by 10%, or replace a blown fuse
            q.t == 10 -> change(c.copy(parts = c.parts.map { if (it.id == q.id) q.copy(s = (((q.s * 10).roundToInt() + 1) % 11) / 10.0) else it }))
            q.t == 13 && q.s > 0 -> change(c.copy(parts = c.parts.map { if (it.id == q.id) q.copy(s = 0.0) else it }))
        } else if (wire >= 0 && mode == "Erase") { val j = wire; wire = -1; change(c.copy(wires = c.wires.filterIndexed { i, _ -> i != j })) }
        report(); invalidate()
    }
}
