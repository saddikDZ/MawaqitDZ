package dz.beziousoft.mawaqit

/** طريقة الاستعمال، من res/raw/guide.txt: ‏@لغة ثم # عنوان ثم سطر لكل نقطة. صفحة docs/guide.html مولّدة من الملف نفسه. */
object Guide {
    fun parse(lines: Sequence<String>, lang: String): List<Pair<String, List<String>>> {
        val out = mutableListOf<Pair<String, MutableList<String>>>()
        var here = false
        for (line in lines) when {
            line.isBlank() -> Unit
            line.startsWith("@") -> here = line.drop(1) == lang
            !here -> Unit
            line.startsWith("# ") -> out += line.drop(2) to mutableListOf()
            else -> out.last().second += line
        }
        return out
    }
}
