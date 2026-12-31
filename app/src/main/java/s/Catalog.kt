package s

data class Item(val t: Int, val name: String, val v: Double, val info: String)
private fun table(t: Int, rows: String) = rows.trim().lines().map { val f = it.split("|"); Item(t, f[0], f[1].toDouble(), f[2]) }
val catalog: List<Item> =
    table(2, """
Red|0|about 2.0 V
Green|1|about 2.2 V
Blue|2|about 3.1 V
Yellow|3|about 2.1 V
White|4|about 3.2 V
Orange|5|about 2.05 V
Infrared|6|about 1.3 V, invisible on real parts
Ultraviolet|7|about 3.4 V
Pink|8|about 3.0 V
Amber|9|about 2.0 V
Deep red|10|about 1.9 V
Cyan|11|about 3.0 V
Lime|12|about 2.4 V
Warm white|13|about 3.05 V
Cool white|14|about 3.15 V
Royal blue|15|about 3.1 V""") +
    table(4, """
Toggle switch|0|Latching, 10 mΩ
Push button NO|2|Closes for about 1 second, 50 mΩ
Push button NC|5|Opens for about 1 second, 50 mΩ
Tactile button|6|Momentary, 100 mΩ
Slide switch|8|Latching, 30 mΩ
Rocker switch|10|Mains style, 5 mΩ
DIP switch|12|Board setting, 50 mΩ
Key switch|14|Security latch, 20 mΩ
Reed switch|16|Magnetic contact, 150 mΩ
Microswitch NC|19|Starts closed, 30 mΩ
Knife switch|20|Lab switch, 1 mΩ
Emergency stop|23|Starts closed, 10 mΩ
Latching push button|24|Push on, push off, 40 mΩ
Changeover (SPDT)|26|Routes one pin to either of two
Timer switch|28|Opens itself after 10 seconds
Delay-on switch|30|Closes 5 seconds after a tap""") +
    table(5, """
1N4148|0|Fast signal diode
1N4001|1|1 A rectifier, 50 V
1N4007|2|1 A rectifier, 1000 V
1N5408|3|3 A rectifier
1N5817|4|1 A Schottky, 20 V
1N5822|5|3 A Schottky, 40 V
BAT54|6|Small Schottky
1N34A|7|Germanium, radio detector
BAT85|8|Low-drop signal Schottky
UF4007|9|Ultrafast rectifier
1N4004|10|1 A rectifier, 400 V
1N5404|11|3 A rectifier, 400 V
1N5819|12|1 A Schottky, 40 V
BAT41|13|Small Schottky, 100 V
1N60|14|Germanium detector
UF4004|15|Ultrafast, 400 V
Zener 5.1 V|16|Holds 5.1 V in reverse
TVS 6.8 V|17|Clamps spikes in both directions
Constant current 10 mA|18|Limits forward current""") +
    table(7, """
2N3904|200|NPN, 40 V, 200 mA
2N3906|-180|PNP, 40 V, 200 mA
BC547|290|NPN, 45 V, 100 mA
BC557|-280|PNP, 45 V, 100 mA
2N2222|150|NPN switching, about 600 mA
BC337|250|NPN, 45 V, 800 mA
BC327|-240|PNP, 45 V, 800 mA
S8050|160|NPN, 25 V, output stages
S8550|-170|PNP, 25 V, output stages
BD139|100|NPN medium power, 80 V, 1.5 A
BD140|-90|PNP medium power, 80 V, 1.5 A
TIP31C|40|NPN power, 100 V, 3 A
TIP32C|-45|PNP power, 100 V, 3 A
S9012|-130|PNP, 25 V, 500 mA
S9013|130|NPN, 25 V, 500 mA
S9014|400|NPN low noise, 45 V
S9015|-350|PNP low noise, 45 V
BC548|420|NPN, 30 V, 100 mA
BC558|-420|PNP, 30 V, 100 mA
2N4401|220|NPN, 40 V, 600 mA
2N4403|-220|PNP, 40 V, 600 mA
2N5551|80|NPN high voltage, 160 V
2N5401|-70|PNP high voltage, 150 V
MPSA42|60|NPN, 300 V
TIP41C|35|NPN power, 100 V, 6 A
TIP42C|-35|PNP power, 100 V, 6 A""") +
    table(8, "Red, common cathode|0|Each segment is a red LED\nGreen, common cathode|1|Each segment is a green LED\nBlue, common cathode|2|Each segment is a blue LED\nYellow, common cathode|3|Each segment is a yellow LED\nWhite, common cathode|4|Each segment is a white LED\nRed, common anode|100|Each segment is a red LED\nGreen, common anode|101|Each segment is a green LED\nBlue, common anode|102|Each segment is a blue LED\nYellow, common anode|103|Each segment is a yellow LED\nWhite, common anode|104|Each segment is a white LED") +
    table(9, "Red, common cathode|0|Each segment is a red LED\nGreen, common cathode|1|Each segment is a green LED\nBlue, common cathode|2|Each segment is a blue LED\nYellow, common cathode|3|Each segment is a yellow LED\nWhite, common cathode|4|Each segment is a white LED\nRed, common anode|100|Each segment is a red LED\nGreen, common anode|101|Each segment is a green LED\nBlue, common anode|102|Each segment is a blue LED\nYellow, common anode|103|Each segment is a yellow LED\nWhite, common anode|104|Each segment is a white LED") +
    table(11, "N-channel|2.0|Turns on above 2 V gate to source\nP-channel|-2.0|Turns on below -2 V gate to source")
fun nameOf(t: Int, v: Double) = catalog.firstOrNull { it.t == t && if (t == 4) it.v.toInt() / 2 == v.toInt() / 2 else it.v == v }?.name ?: "custom"

