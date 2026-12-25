package dz.beziousoft.mawaqit

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** حسابات الإضافات، دون أي اعتماد على أندرويد لتُختبر وحدها. */
object Extras {
    val FIVE = Prayer.entries.filter { it != Prayer.SUNRISE }

    /** أول الضحى: ربع ساعة بعد الشروق. */
    fun duha(t: DayTimes): Int = t[Prayer.SUNRISE] + 15

    /** بداية الثلث الأخير من الليل، بالدقائق منذ منتصف ليل يوم t؛ قد تتجاوز 1440. الليل من المغرب إلى الفجر. */
    fun lastThird(t: DayTimes, tomorrow: DayTimes): Int {
        val night = tomorrow[Prayer.FAJR] + 1440 - t.maghrib
        return t.maghrib + (night * 2 + 2) / 3
    }

    fun isJumua(date: LocalDate, p: Prayer) = p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY

    /** بداية الصامت ونهايته: من الإقامة ربع ساعة، ويوم الجمعة ساعة من بعد الأذان بخمس دقائق. لا يمتد إلى الصلاة التالية. */
    fun silence(t: DayTimes, p: Prayer, iqama: Int): Pair<Int, Int> {
        val jumua = isJumua(t.date, p)
        val start = t[p] + if (jumua) 5 else iqama
        val next = FIVE.getOrNull(FIVE.indexOf(p) + 1)?.let { t[it] - 1 } ?: Int.MAX_VALUE
        return start to minOf(start + if (jumua) 60 else 15, next)
    }

    /** الصلاة التي أُذّن لها ولم تُقَم بعد. */
    fun waitingIqama(t: DayTimes, second: Long, iqama: (Prayer) -> Int): Prayer? = FIVE.firstOrNull {
        !isJumua(t.date, it) && second >= t[it] * 60L && second < (t[it] + iqama(it)) * 60L
    }

    /** اتجاه القبلة بالدرجات من الشمال الجغرافي مع عقارب الساعة. */
    fun qibla(lat: Double, lon: Double): Double {
        val f = Math.toRadians(lat)
        val k = Math.toRadians(21.4225)
        val d = Math.toRadians(39.8262 - lon)
        return Math.toDegrees(atan2(sin(d), cos(f) * tan(k) - sin(f) * cos(d))).mod(360.0)
    }

    /** سمت الشمس وارتفاعها بالدرجات في لحظة معيّنة. */
    fun sun(epochMillis: Long, lat: Double, lon: Double): Pair<Double, Double> {
        val (dec, eq) = PrayerCalculator.sun(epochMillis / 86_400_000.0 - 10957.5)
        val utc = (epochMillis / 3_600_000.0).mod(24.0)
        val h = Math.toRadians((utc + lon / 15 + eq - 12) * 15)
        val f = Math.toRadians(lat)
        val d = Math.toRadians(dec)
        val altitude = asin(sin(f) * sin(d) + cos(f) * cos(d) * cos(h))
        val azimuth = atan2(-sin(h) * cos(d), sin(d) * cos(f) - cos(d) * sin(f) * cos(h))
        return Math.toDegrees(azimuth).mod(360.0) to Math.toDegrees(altitude)
    }

    /** «10 دقائق» و«15 دقيقة». */
    fun minutes(n: Int): String = if (n in 3..10) tr("$n دقائق", "$n min", "$n min") else tr("$n دقيقة", "$n min", "$n min")

    /** الفرق بين اتجاهين، من -180 إلى 180. موجب = إلى اليمين. */
    fun turn(from: Double, to: Double): Double = (to - from + 540).mod(360.0) - 180
}

/** العيد القادم أو الجاري (حتى ثالث أيامه). التاريخ منتظر، ويثبت برؤية الهلال. */
data class Eid(val kind: Kind, val date: LocalDate) {
    enum class Kind { FITR, ADHA }

    /** من ثلاثة أيام قبل العيد إلى ثالث أيامه. */
    fun near(today: LocalDate): Boolean = today in date.minusDays(3)..date.plusDays(2)

    companion object {
        fun next(today: LocalDate, shift: Int, ramadanDays: Int): Eid {
            val from = today.minusDays(2)
            // رمضان الذي ينتهي بعد from بقليل أو قبله بيوم
            val fitr = Hijri.nextRamadan(from.minusDays(1), shift, ramadanDays).end.plusDays(1)
            // الأضحى يتبع إعلان السعودية، أي أم القرى دون إزاحة
            var year = HijrahDate.from(from).get(ChronoField.YEAR)
            var adha = LocalDate.from(HijrahDate.of(year, 12, 10))
            if (adha < from) adha = LocalDate.from(HijrahDate.of(++year, 12, 10))
            return if (fitr <= adha) Eid(Kind.FITR, fitr) else Eid(Kind.ADHA, adha)
        }
    }
}

/** ذكر واحد من res/raw/adhkar.txt: القسم|العدد|ملاحظة|المصدر|النص. */
class Dhikr(val section: String, val count: Int, val note: String, val source: String, val text: String) {
    companion object {
        fun parse(lines: Sequence<String>): List<Dhikr> = lines.filter { it.isNotBlank() }.map {
            val f = it.split('|')
            Dhikr(f[0], f[1].toInt(), f[2], f[3], f[4].replace("\\n", "\n"))
        }.toList()
    }
}
