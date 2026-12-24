package dz.beziousoft.mawaqit

import java.time.LocalDate
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** تقدير إفطار المسافر: سير منتظم على الخط بين البلديتين. الطريق الفعلي قد يبتعد عنه. */
object Trip {
    enum class Where { AT_START, ON_ROAD, AT_END }

    class Result(val where: Where, val minute: Int, val near: Commune, val elapsed: Int)

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p = Math.PI / 180
        val a = sin((lat2 - lat1) * p / 2).pow(2) +
            cos(lat1 * p) * cos(lat2 * p) * sin((lon2 - lon1) * p / 2).pow(2)
        return 2 * 6371 * asin(sqrt(a))
    }

    /** مدة أولية يعدّلها المستعمل: طول الطريق نحو 1.2 من الخط المستقيم، بمعدل 85 كم/سا، مقرّبة إلى ربع ساعة. */
    fun suggestedDuration(from: Commune, to: Commune): Int {
        val road = distanceKm(from.lat, from.lon, to.lat, to.lon) * 1.2
        return ((road / 85 * 60 / 15).roundToInt() * 15).coerceIn(15, 36 * 60)
    }

    fun iftar(
        from: Commune, to: Commune, date: LocalDate, depart: Int, duration: Int,
        communes: List<Commune>, offsets: List<Int> = List(6) { 0 },
    ): Result {
        fun maghrib(lat: Double, lon: Double) =
            PrayerCalculator.compute(date, Wilaya(0, "", "", lat, lon), offsets).maghrib

        val start = maghrib(from.lat, from.lon)
        if (depart >= start) return Result(Where.AT_START, start, from, 0)
        for (elapsed in 0..duration) {
            val f = elapsed.toDouble() / duration
            val lat = from.lat + (to.lat - from.lat) * f
            val lon = from.lon + (to.lon - from.lon) * f
            if (depart + elapsed >= maghrib(lat, lon)) {
                val near = communes.minBy { distanceKm(lat, lon, it.lat, it.lon) }
                return Result(Where.ON_ROAD, depart + elapsed, near, elapsed)
            }
        }
        return Result(Where.AT_END, maghrib(to.lat, to.lon), to, duration)
    }
}
