package s
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class ShopActivity : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_shop)
        val wallet = Wallet(this)
        val list = findViewById<LinearLayout>(R.id.list)
        val coins = findViewById<TextView>(R.id.coins)
        val pick = findViewById<Spinner>(R.id.category)
        fun show() {
            coins.text = getString(R.string.coins, wallet.coins)
            list.removeAllViews()
            for (i in catalog.filter { it.t == pick.selectedItemPosition }) {
                val row: View = layoutInflater.inflate(R.layout.item_shop, list, false)
                row.findViewById<TextView>(R.id.name).text = i.name
                row.findViewById<TextView>(R.id.info).text = i.info
                row.findViewById<Button>(R.id.buy).apply {
                    text = if (wallet.owns(i)) getString(R.string.owned) else getString(R.string.price, i.price)
                    isEnabled = !wallet.owns(i) && wallet.coins >= i.price
                    setOnClickListener { if (wallet.buy(i)) show() }
                }
                list.addView(row)
            }
        }
        pick.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = show()
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }
}
