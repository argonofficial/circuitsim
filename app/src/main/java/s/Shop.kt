package s
import android.content.Context

data class Item(val t: Int, val name: String, val v: Double, val price: Int, val info: String) { val key = "$t:$v" }
private fun series(t: Int, unit: String, info: String, vararg v: Double) = v.mapIndexed { i, x -> Item(t, fmt(x, unit), x, if (i == 0) 0 else 5 + 5 * (i % 6), info) }
private fun table(t: Int, rows: String) = rows.trim().lines().map { val f = it.split("|"); Item(t, f[0], f[1].toDouble(), f[2].toInt(), f[3]) }
private val base: List<Item> =
    series(0, "V", "DC source, 0.5 Ω internal resistance", 9.0, 1.5, 3.0, 3.7, 4.5, 5.0, 6.0, 7.4, 12.0, 24.0) +
    series(1, "Ω", "Resistor, 0.25 W", 330.0, 10.0, 100.0, 220.0, 470.0, 1000.0, 4700.0, 10000.0, 100000.0, 1000000.0) +
    table(2, """
Red|0|0|about 2.0 V
Green|1|5|about 2.2 V
Blue|2|10|about 3.1 V
Yellow|3|10|about 2.1 V
White|4|15|about 3.2 V
Orange|5|15|about 2.05 V
Infrared|6|20|about 1.3 V, invisible on real parts
Ultraviolet|7|30|about 3.4 V
Pink|8|25|about 3.0 V
Amber|9|20|about 2.0 V
Deep red|10|15|about 1.9 V
Cyan|11|25|about 3.0 V
Lime|12|20|about 2.4 V
Warm white|13|20|about 3.05 V
Cool white|14|20|about 3.15 V
Royal blue|15|25|about 3.1 V""") +
    table(3, """
1000 µF electrolytic|0.001|0|Power smoothing, polarised
1 µF ceramic|1.0E-6|5|Decoupling, non-polarised
4.7 µF tantalum|4.7E-6|10|Compact, polarised
10 µF ceramic|1.0E-5|10|Regulator output
22 µF tantalum|2.2E-5|15|Stable filtering
47 µF electrolytic|4.7E-5|15|Audio coupling
100 µF electrolytic|1.0E-4|20|General filtering
220 µF low-ESR|2.2E-4|25|Switching supplies
470 µF electrolytic|4.7E-4|30|Bulk storage
2200 µF electrolytic|0.0022|40|Audio power supply
4700 µF electrolytic|0.0047|50|Large reservoir""") +
    table(4, """
Toggle switch|0|0|Latching, 10 mΩ
Push button NO|2|10|Closes for about 1 second, 50 mΩ
Push button NC|5|10|Opens for about 1 second, 50 mΩ
Tactile button|6|10|Momentary, 100 mΩ
Slide switch|8|5|Latching, 30 mΩ
Rocker switch|10|10|Mains style, 5 mΩ
DIP switch|12|10|Board setting, 50 mΩ
Key switch|14|20|Security latch, 20 mΩ
Reed switch|16|15|Magnetic contact, 150 mΩ
Microswitch NC|19|15|Starts closed, 30 mΩ
Knife switch|20|20|Lab switch, 1 mΩ
Emergency stop|23|25|Starts closed, 10 mΩ
Latching push button|24|15|Push on, push off, 40 mΩ""") +
    table(5, """
1N4148|0|0|Fast signal diode
1N4001|1|5|1 A rectifier, 50 V
1N4007|2|10|1 A rectifier, 1000 V
1N5408|3|15|3 A rectifier
1N5817|4|15|1 A Schottky, 20 V
1N5822|5|20|3 A Schottky, 40 V
BAT54|6|15|Small Schottky
1N34A|7|25|Germanium, radio detector
BAT85|8|20|Low-drop signal Schottky
UF4007|9|25|Ultrafast rectifier
1N4004|10|10|1 A rectifier, 400 V
1N5404|11|15|3 A rectifier, 400 V
1N5819|12|15|1 A Schottky, 40 V
BAT41|13|15|Small Schottky, 100 V
1N60|14|20|Germanium detector
UF4004|15|20|Ultrafast, 400 V""") +
    series(6, "H", "Ideal inductor", 0.1, 1.0E-5, 1.0E-4, 0.001, 0.0047, 0.01, 0.047, 0.22, 0.47, 1.0) +
    table(7, """
2N3904|200|0|NPN, 40 V, 200 mA
2N3906|-180|10|PNP, 40 V, 200 mA
BC547|290|10|NPN, 45 V, 100 mA
BC557|-280|10|PNP, 45 V, 100 mA
2N2222|150|15|NPN switching, about 600 mA
BC337|250|15|NPN, 45 V, 800 mA
BC327|-240|15|PNP, 45 V, 800 mA
S8050|160|20|NPN, 25 V, output stages
S8550|-170|20|PNP, 25 V, output stages
BD139|100|30|NPN medium power, 80 V, 1.5 A
BD140|-90|30|PNP medium power, 80 V, 1.5 A
TIP31C|40|40|NPN power, 100 V, 3 A
TIP32C|-45|40|PNP power, 100 V, 3 A
S9012|-130|10|PNP, 25 V, 500 mA
S9013|130|10|NPN, 25 V, 500 mA
S9014|400|10|NPN low noise, 45 V
S9015|-350|10|PNP low noise, 45 V
BC548|420|10|NPN, 30 V, 100 mA
BC558|-420|10|PNP, 30 V, 100 mA
2N4401|220|15|NPN, 40 V, 600 mA
2N4403|-220|15|PNP, 40 V, 600 mA
2N5551|80|20|NPN high voltage, 160 V
2N5401|-70|20|PNP high voltage, 150 V
MPSA42|60|20|NPN, 300 V
TIP41C|35|35|NPN power, 100 V, 6 A
TIP42C|-35|35|PNP power, 100 V, 6 A""")
private fun more(t: Int, unit: String, info: String, v: List<Double>) = v.mapIndexed { i, x -> Item(t, fmt(x, unit), x, 5 + 5 * (i % 6), info) }
private fun decades(steps: String, range: IntRange) = range.flatMap { e -> steps.split(" ").map { "${it}e$e".toDouble() } }
val catalog: List<Item> = (base +
    more(0, "V", "DC source, 0.5 Ω internal resistance", listOf(1.2, 2.4, 3.6, 4.8, 7.2, 9.6, 11.1, 14.4, 14.8, 18.0, 19.0, 36.0, 48.0)) +
    more(1, "Ω", "Resistor, 0.25 W", decades("1.0 1.2 1.5 1.8 2.2 2.7 3.3 3.9 4.7 5.6 6.8 8.2", 0..6) + 1e7) +
    more(3, "F", "Capacitor", decades("1.0 1.5 2.2 3.3 4.7 6.8", -9..-3)) +
    more(6, "H", "Ideal inductor", decades("1.0 1.5 2.2 3.3 4.7 6.8", -6..-1)))
    .distinctBy { it.key }.sortedWith(compareBy({ it.t }, { if (it.t in listOf(0, 1, 3, 6)) it.v else 0.0 }))
fun nameOf(t: Int, v: Double) = catalog.firstOrNull { it.t == t && if (t == 4) it.v.toInt() / 2 == v.toInt() / 2 else it.v == v }?.name ?: "custom"

class Wallet(x: Context) {
    private val s = x.getSharedPreferences("shop", Context.MODE_PRIVATE)
    val coins get() = s.getInt("coins", 0)
    fun owns(i: Item) = i.price == 0 || i.key in s.getStringSet("owned", emptySet())!!
    fun buy(i: Item): Boolean {
        if (owns(i) || coins < i.price) return false
        s.edit().putInt("coins", coins - i.price).putStringSet("owned", s.getStringSet("owned", emptySet())!! + i.key).apply()
        return true
    }
    // each hour of play: totals of 5, 10, 30 and 70 coins at 5, 10, 30 and 60 minutes
    fun tick() {
        val t = (s.getInt("secs", 0) + 1) % 3600
        s.edit().putInt("secs", t).putInt("coins", coins + when (t) { 300, 600 -> 5; 1800 -> 20; 0 -> 40; else -> 0 }).apply()
    }
}
