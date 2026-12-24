package dz.beziousoft.mawaqit

import android.content.Context

data class Commune(
    val code: Int, val wilayaId: Int, val ar: String, val fr: String,
    val lat: Double, val lon: Double, val isSeat: Boolean,
)

/** البلديات الـ1541 من res/raw/communes.csv (انظر DATA_LICENSES.md). */
object Communes {
    private var cache: List<Commune>? = null

    fun all(context: Context): List<Commune> = cache ?: parse(
        context.resources.openRawResource(R.raw.communes).bufferedReader().use { it.readText() },
    ).also { cache = it }

    fun parse(text: String): List<Commune> = text.lineSequence().filter { it.isNotBlank() }.map { line ->
        val c = line.split(';')
        Commune(c[0].toInt(), c[1].toInt(), c[2], c[3], c[4].toDouble(), c[5].toDouble(), c[6] == "1")
    }.toList()
}
