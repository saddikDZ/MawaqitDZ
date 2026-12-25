package dz.beziousoft.mawaqit

/** لغة الواجهة: ar أو fr أو en. تضبطها Prefs عند إنشائها، فتكون صحيحة في الشاشات والإشعارات والويدجت. */
object Lang {
    @Volatile var current = "ar"
    val rtl: Boolean get() = current == "ar"
    val ALL = listOf("ar" to "العربية", "fr" to "Français", "en" to "English")
}

fun tr(ar: String, fr: String, en: String): String = when (Lang.current) {
    "fr" -> fr
    "en" -> en
    else -> ar
}

val Prayer.label: String
    get() = when (this) {
        Prayer.FAJR -> tr(ar, "Fajr", "Fajr")
        Prayer.SUNRISE -> tr(ar, "Chourouk", "Sunrise")
        Prayer.DHUHR -> tr(ar, "Dhouhr", "Dhuhr")
        Prayer.ASR -> tr(ar, "Asr", "Asr")
        Prayer.MAGHRIB -> tr(ar, "Maghreb", "Maghrib")
        Prayer.ISHA -> tr(ar, "Icha", "Isha")
    }

val Wilaya.label: String get() = if (Lang.rtl) ar else fr
val Commune.label: String get() = if (Lang.rtl) ar else fr
