package dz.beziousoft.mawaqit

import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

val ALGIERS: ZoneId = ZoneId.of("Africa/Algiers")

enum class Prayer(val ar: String) {
    FAJR("الفجر"), SUNRISE("الشروق"), DHUHR("الظهر"), ASR("العصر"), MAGHRIB("المغرب"), ISHA("العشاء")
}

/** كل القيم بالدقائق منذ منتصف الليل بتوقيت الجزائر. */
data class DayTimes(val date: LocalDate, val minutes: List<Int>) {
    operator fun get(p: Prayer): Int = minutes[p.ordinal]
    val maghrib: Int get() = this[Prayer.MAGHRIB]
    val imsak: Int get() = this[Prayer.FAJR] - PrayerCalculator.IMSAK_BEFORE_FAJR
}

/**
 * الفجر 18° والعشاء 17° والعصر بظل المثل، مع التقريب إلى الدقيقة الأعلى.
 * المغرب = الغروب + 3 دقائق، والإمساك = الفجر - 10 دقائق:
 * قاعدتان مستخرجتان من المواقيت الرسمية (انظر OfficialTimesTest).
 */
object PrayerCalculator {
    const val IMSAK_BEFORE_FAJR = 10
    private const val MAGHRIB_MARGIN = 3
    private const val HORIZON = 0.833

    fun compute(date: LocalDate, w: Wilaya, offsets: List<Int> = List(6) { 0 }): DayTimes {
        // أيام منذ J2000 عند الساعة 0 بالتوقيت العالمي
        val day0 = date.toEpochDay() - 10957.5
        fun up(h: Double) = ceil(h * 60 - 1e-6).toInt()
        val raw = listOf(
            up(solve(day0, w) { _ -> -18.0 to -1 }),
            floor(solve(day0, w) { _ -> -HORIZON to -1 } * 60).toInt(),
            up(solve(day0, w) { _ -> null }),
            up(solve(day0, w) { dec -> deg(atan(1 / (1 + tan(rad(abs(w.lat - dec)))))) to 1 }),
            up(solve(day0, w) { _ -> -HORIZON to 1 }) + MAGHRIB_MARGIN,
            up(solve(day0, w) { _ -> -17.0 to 1 }),
        )
        return DayTimes(date, raw.mapIndexed { i, m -> m + offsets.getOrElse(i) { 0 } })
    }

    /** يجد الساعة المحلية (UTC+1) التي تبلغ فيها الشمس الارتفاع المطلوب؛ null = الزوال. */
    private fun solve(day0: Double, w: Wilaya, target: (Double) -> Pair<Double, Int>?): Double {
        var t = 12.0
        repeat(5) {
            val (dec, eq) = sun(day0 + (t - 1) / 24)
            val noon = 13 - w.lon / 15 - eq
            val goal = target(dec)
            t = if (goal == null) noon else {
                val c = (sin(rad(goal.first)) - sin(rad(dec)) * sin(rad(w.lat))) / (cos(rad(dec)) * cos(rad(w.lat)))
                noon + goal.second * deg(acos(c.coerceIn(-1.0, 1.0))) / 15
            }
        }
        return t
    }

    /** ميل الشمس (بالدرجات) ومعادلة الزمن (بالساعات). */
    internal fun sun(d: Double): Pair<Double, Double> {
        val g = rad(357.529 + 0.98560028 * d)
        val q = 280.459 + 0.98564736 * d
        val l = rad(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = rad(23.439 - 0.00000036 * d)
        val ra = deg(atan2(cos(e) * sin(l), cos(l))) / 15
        val eq = (q / 15 - ra + 12).mod(24.0) - 12
        return deg(asin(sin(e) * sin(l))) to eq
    }

    private fun rad(x: Double) = Math.toRadians(x)
    private fun deg(x: Double) = Math.toDegrees(x)
}

data class Ramadan(val year: Int, val start: LocalDate, val length: Int) {
    val end: LocalDate get() = start.plusDays(length - 1L)
    operator fun contains(d: LocalDate) = d in start..end
}

/** تقويم أم القرى مع إزاحة: shift = 1 يعني أن الشهر يبدأ بعد الحساب بيوم. */
object Hijri {
    private val MONTHS = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    private val MONTHS_LATIN = listOf(
        "Mouharram", "Safar", "Rabi' I", "Rabi' II", "Joumada I", "Joumada II",
        "Rajab", "Chaabane", "Ramadan", "Chawwal", "Dhou al-Qi'da", "Dhou al-Hijja",
    )
    private val MONTHS_EN = listOf(
        "Muharram", "Safar", "Rabi' I", "Rabi' II", "Jumada I", "Jumada II",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah",
    )

    private fun month(m: Int) = tr(MONTHS[m - 1], MONTHS_LATIN[m - 1], MONTHS_EN[m - 1])

    /** days: عدد أيام رمضان المعتمد (29 أو 30)، وقد يخالف الحساب بيوم بعد رؤية الهلال. */
    fun format(date: LocalDate, shift: Int, days: Int = 30): String {
        val r = nextRamadan(date, shift, days)
        if (date in r) return "${date.toEpochDay() - r.start.toEpochDay() + 1} ${month(9)} ${r.year}"
        var h = HijrahDate.from(date.minusDays(shift.toLong()))
        val month = h.get(ChronoField.MONTH_OF_YEAR)
        if (month == 9 || month == 10) {
            // نهاية رمضان الفعلية تزيح شوال بالفارق نفسه
            val computed = HijrahDate.of(h.get(ChronoField.YEAR), 9, 1).lengthOfMonth()
            h = HijrahDate.from(date.minusDays(shift.toLong() + days - computed))
        }
        return "${h.get(ChronoField.DAY_OF_MONTH)} ${month(h.get(ChronoField.MONTH_OF_YEAR))} ${h.get(ChronoField.YEAR)}"
    }

    /** رمضان الجاري، أو القادم إن انتهى أو لم يبدأ. */
    fun nextRamadan(today: LocalDate, shift: Int, days: Int = 30): Ramadan {
        var year = HijrahDate.from(today).get(ChronoField.YEAR)
        while (true) {
            val first = HijrahDate.of(year, 9, 1)
            val r = Ramadan(year, LocalDate.from(first).plusDays(shift.toLong()), days)
            if (!today.isAfter(r.end)) return r
            year++
        }
    }
}

private val GREG_MONTHS = listOf(
    "جانفي", "فيفري", "مارس", "أفريل", "ماي", "جوان", "جويلية", "أوت", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
)
private val WEEK_DAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

private val GREG_FR = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)
private val GREG_EN = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)
private val DAYS_FR = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
private val DAYS_EN = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

fun LocalDate.dayName(): String = (dayOfWeek.value - 1).let { tr(WEEK_DAYS[it], DAYS_FR[it], DAYS_EN[it]) }
fun LocalDate.shortText(): String =
    "$dayOfMonth " + (monthValue - 1).let { tr(GREG_MONTHS[it], GREG_FR[it], GREG_EN[it]) }
fun LocalDate.longText(): String = "${dayName()} ${shortText()} $year"

/** للويدجت: يختصر اليوم والشهر باللاتينية لضيق المكان. */
fun LocalDate.widgetText(): String =
    if (Lang.rtl) "${dayName()} ${shortText()}"
    else "${dayName().take(3)} $dayOfMonth ${shortText().substringAfter(' ').let { if (it.length > 4) it.take(3) else it }}"

fun hhmm(m: Int): String = String.format(Locale.ROOT, "%02d:%02d", m.mod(1440) / 60, m.mod(1440) % 60)
