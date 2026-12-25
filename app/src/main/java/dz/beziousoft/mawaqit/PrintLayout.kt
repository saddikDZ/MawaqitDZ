package dz.beziousoft.mawaqit

/** تصميم ورقة الإمساكية (A4 بالنقاط) كقائمة عناصر، ليُرسم في PDF ويُختبر خارج أندرويد. */
object PrintLayout {
    const val WIDTH = 595
    const val HEIGHT = 842

    enum class Align { RIGHT, CENTER, LEFT }
    sealed interface Item
    class Text(
        val s: String, val x: Float, val y: Float, val size: Float, val bold: Boolean,
        val align: Align = Align.CENTER, val gray: Boolean = false,
    ) : Item
    class Box(val x: Float, val y: Float, val w: Float, val h: Float, val dark: Boolean) : Item

    fun build(ramadan: Ramadan, place: String, institution: String, days: List<DayTimes>): List<Item> {
        val out = mutableListOf<Item>()
        val mid = WIDTH / 2f
        out += Text(tr("إمساكية شهر رمضان ${ramadan.year}", "Calendrier du Ramadan ${ramadan.year}", "Ramadan ${ramadan.year} timetable"), mid, 58f, 27f, true)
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
        out += Text(tr("رمضان", "Ramadan", "Ramadan"), 541f, top + 16.5f, 11f, true)
        out += Text(tr("اليوم والتاريخ", "Date", "Date"), 512f, top + 16.5f, 11f, true, Align.RIGHT)
        listOf(tr("الإمساك", "Imsak", "Imsak"), tr("الفجر", "Fajr", "Fajr"), tr("الشروق", "Chourouk", "Sunrise"), tr("الظهر", "Dhouhr", "Dhuhr"), tr("العصر", "Asr", "Asr"), tr("الإفطار", "Iftar", "Iftar"), tr("العشاء", "Icha", "Isha")).forEachIndexed { i, s ->
            out += Text(s, times[i], top + 16.5f, 11f, true)
        }
        days.forEachIndexed { i, d ->
            val y = top + head + i * row
            if (i % 2 == 1) out += Box(left, y, right - left, row, false)
            val base = y + 14.6f
            out += Text("${i + 1}", 541f, base, 12f, true)
            out += Text("${d.date.dayName()} ${d.date.shortText()}", 512f, base, 12f, false, Align.RIGHT)
            val cells = listOf(d.imsak, d[Prayer.FAJR], d[Prayer.SUNRISE], d[Prayer.DHUHR], d[Prayer.ASR], d.maghrib, d[Prayer.ISHA])
            cells.forEachIndexed { k, m -> out += Text(hhmm(m), times[k], base, 12.5f, k == 0 || k == 5) }
        }
        out += Text(tr("تثبت بداية الشهر ونهايته برؤية الهلال. الإمساك احتياط قبل الفجر بـ${PrayerCalculator.IMSAK_BEFORE_FAJR} دقائق.", "Début et fin du mois selon l'observation du croissant. Imsak : ${PrayerCalculator.IMSAK_BEFORE_FAJR} min avant Fajr, par précaution.", "The month starts and ends with the crescent sighting. Imsak is ${PrayerCalculator.IMSAK_BEFORE_FAJR} min before Fajr, as a precaution."), mid, 790f, 10.5f, false)
        out += Text(tr("المواقيت محسوبة فلكيًا، والمرجع عند الاختلاف رزنامة وزارة الشؤون الدينية والأوقاف.", "Horaires calculés. En cas de différence, le calendrier du ministère des Affaires religieuses fait foi.", "Calculated times. If they differ, follow the Ministry of Religious Affairs calendar."), mid, 806f, 10.5f, false)
        out += Text(tr("صدقة جارية · تطبيق مواقيت الجزائر", "Sadaqa jariya · Application Mawaqit Algérie", "Sadaqah jariyah · Mawaqit Algeria app"), mid, 823f, 10.5f, false, gray = true)
        if (Lang.rtl) return out
        // بالفرنسية والإنجليزية تُعكس الورقة لتُقرأ من اليسار
        return out.map {
            when (it) {
                is Box -> Box(WIDTH - it.x - it.w, it.y, it.w, it.h, it.dark)
                is Text -> Text(
                    it.s, WIDTH - it.x, it.y, it.size, it.bold, if (it.align == Align.RIGHT) Align.LEFT else it.align, it.gray,
                )
            }
        }
    }
}
