package s
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MainActivity : AppCompatActivity() {
    private fun pick(t: Int, done: (Double) -> Unit): Unit {
        if (t in numeric) return done(mapOf(0 to 9.0, 1 to 330.0, 3 to 0.001, 6 to 0.1, 10 to 10000.0, 12 to 6.0, 13 to 0.1).getValue(t))
        val own = catalog.filter { it.t == t }
        MaterialAlertDialogBuilder(this).setItems(own.map { it.name }.toTypedArray()) { _, i -> done(own[i].v) }.show()
    }
    private lateinit var board: BoardView
    private val exporter = registerForActivityResult(CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) toast(runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(board.c.toJson().toByteArray()) } }.fold({ R.string.exported }, { R.string.export_failed }))
    }
    private val importer = registerForActivityResult(OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val n = runCatching { contentResolver.openInputStream(uri)!!.use { s ->
                val buf = CharArray(100_000); val r = s.reader(); var len = 0
                while (len < buf.size) { val k = r.read(buf, len, buf.size - len); if (k < 0) break; len += k }
                String(buf, 0, len) } }.getOrNull()?.let(::fromJson)
            if (n != null) board.change(n) else toast(R.string.invalid_file)
        }
    }
    private fun toast(s: Int) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        board = findViewById(R.id.board)
        val status = findViewById<TextView>(R.id.status)
        val card = findViewById<View>(R.id.statusCard)
        val prefs = getPreferences(MODE_PRIVATE)
        board.onStatus = { status.text = it; card.visibility = if (it.isEmpty()) View.GONE else View.VISIBLE }
        board.load(fromJson(prefs.getString("json", "")!!) ?: Circuit())
        board.onSave = { prefs.edit().putString("json", it).apply() }
        board.onEdit = { edit(it) }
        val modes = mapOf(R.id.tMove to "Move", R.id.tWire to "Wire", R.id.tEdit to "Edit", R.id.tRotate to "Rotate", R.id.tErase to "Erase")
        findViewById<ChipGroup>(R.id.tools).setOnCheckedStateChangeListener { _, ids ->
            ids.firstOrNull()?.let { board.mode = modes[it] ?: "Move" }
        }
        val parts = findViewById<LinearLayout>(R.id.parts)
        for (i in 0 until parts.childCount) parts.getChildAt(i).setOnClickListener { pick(i) { v -> board.add(i, v) } }
        findViewById<MaterialToolbar>(R.id.bar).setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.undo -> board.undo()
                R.id.redo -> board.redo()
                R.id.importFile -> importer.launch(arrayOf("*/*"))
                R.id.exportFile -> exporter.launch("circuit.json")
                R.id.discharge -> board.discharge()
                R.id.theme -> AppCompatDelegate.setDefaultNightMode(if (resources.configuration.uiMode and 48 == 32) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES)
                R.id.clear -> board.change(Circuit())
            }
            true
        }
    }
    private val numeric = listOf(0, 1, 3, 6, 10, 12, 13)
    private fun edit(p: Part) {
        if (p.t !in numeric) return pick(p.t) { board.setValue(p.id, it) }
        val v = layoutInflater.inflate(R.layout.dialog_value, null)
        val input = v.findViewById<EditText>(R.id.input)
        val unit = if (p.t == 3) 1e-6 else 1.0
        input.setText((p.v / unit).toString())
        val title = mapOf(0 to R.string.title_volts, 1 to R.string.title_ohms, 3 to R.string.title_microfarads, 6 to R.string.title_henries,
            10 to R.string.title_ohms, 12 to R.string.title_rated_volts, 13 to R.string.title_amps).getValue(p.t)
        MaterialAlertDialogBuilder(this).setTitle(title).setView(v).setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.apply) { _, _ ->
                val n = input.text.toString().toDoubleOrNull()
                if (n != null && n.isFinite()) board.setValue(p.id, (n * unit).coerceIn(ranges[p.t]))
            }.show()
    }
}
