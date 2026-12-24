package dz.beziousoft.mawaqit

/** تصميم ورقة الإمساكية (A4 بالنقاط) كقائمة عناصر، ليُرسم في PDF ويُختبر خارج أندرويد. */
object PrintLayout {
    const val WIDTH = 595
    const val HEIGHT = 842

    enum class Align { RIGHT, CENTER }
    sealed interface Item
    class Text(
        val s: String, val x: Float, val y: Float, val size: Float, val bold: Boolean,
        val align: Align = Align.CENTER, val gray: Boolean = false,
    ) : Item
    class Box(val x: Float, val y: Float, val w: Float, val h: Float, val dark: Boolean) : Item

    fun build(ramadan: Ramadan, place: String, institution: String, days: List<DayTimes>): List<Item> {
        val out = mutableListOf<Item>()
        val mid = WIDTH / 2f
        out += Text("إمساكية شهر رمضان ${ramadan.year}", mid, 58f, 27f, true)
        out += Text(place, mid, 84f, 16f, false)
        if (institution.isNotEmpty()) out += Text(institution, mid, 109f, 18f, true)

        val left = 34f
        val right = WIDTH - 34f
        val top = 122f
        val head = 24f
        val row = if (days.size > 29) 20.6f else 21.3f
        // مراكز الأعمدة من اليمين إلى اليسار
        val times = listOf(372f, 320f, 268f, 216f, 164f, 112f, 60f)
        out += Box(left, top, right - left, head, true)
        out += Text("رمضان", 541f, top + 16.5f, 11f, true)
        out += Text("اليوم والتاريخ", 512f, top + 16.5f, 11f, true, Align.RIGHT)
        listOf("الإمساك", "الفجر", "الشروق", "الظهر", "العصر", "الإفطار", "العشاء").forEachIndexed { i, s ->
            out += Text(s, times[i], top + 16.5f, 11f, true)
        }
        days.forEachIndexed { i, d ->
            val y = top + head + i * row
            if (i % 2 == 1) out += Box(left, y, right - left, row, false)
            val base = y + 14.6f
            out += Text("${i + 1}", 541f, base, 12f, true)
            out += Text("${d.date.dayName()} ${d.date.shortAr()}", 512f, base, 12f, false, Align.RIGHT)
            val cells = listOf(d.imsak, d[Prayer.FAJR], d[Prayer.SUNRISE], d[Prayer.DHUHR], d[Prayer.ASR], d.maghrib, d[Prayer.ISHA])
            cells.forEachIndexed { k, m -> out += Text(hhmm(m), times[k], base, 12.5f, k == 0 || k == 5) }
        }
        out += Text("تثبت بداية الشهر ونهايته برؤية الهلال. الإمساك احتياط قبل الفجر بـ${PrayerCalculator.IMSAK_BEFORE_FAJR} دقائق.", mid, 790f, 10.5f, false)
        out += Text("المواقيت محسوبة فلكيًا، والمرجع عند الاختلاف رزنامة وزارة الشؤون الدينية والأوقاف.", mid, 806f, 10.5f, false)
        out += Text("صدقة جارية · تطبيق مواقيت الجزائر", mid, 823f, 10.5f, false, gray = true)
        return out
    }
}
