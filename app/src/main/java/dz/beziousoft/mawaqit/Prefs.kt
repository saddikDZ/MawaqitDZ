package dz.beziousoft.mawaqit

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("mawaqit", Context.MODE_PRIVATE)

    init {
        Lang.current = lang
    }

    /** لغة الواجهة. العربية ما لم يختر المستخدم غيرها. */
    var lang: String
        get() = sp.getString("lang", null) ?: "ar"
        set(v) {
            sp.edit().putString("lang", v).apply()
            Lang.current = v
        }

    /** خلفية الرأس والويدجت (انظر Backgrounds). */
    var background: String
        get() = sp.getString("background", null) ?: "mosque"
        set(v) = sp.edit().putString("background", v).apply()

    var eidName: String
        get() = sp.getString("eidName", null).orEmpty()
        set(v) = sp.edit().putString("eidName", v).apply()

    var eidAlert: Boolean
        get() = sp.getBoolean("eidAlert", true)
        set(v) = sp.edit().putBoolean("eidAlert", v).apply()

    val wilayaId: Int get() = sp.getInt("wilaya", 16)

    /** رمز البلدية المختارة؛ 0 = مقر الولاية. */
    val communeCode: Int get() = sp.getInt("commune", 0)

    fun select(c: Commune) {
        val e = sp.edit().putInt("wilaya", c.wilayaId)
        if (c.isSeat) {
            e.putInt("commune", 0)
        } else {
            e.putInt("commune", c.code).putString("commune_ar", c.ar).putString("commune_fr", c.fr)
                .putString("commune_lat", c.lat.toString()).putString("commune_lon", c.lon.toString())
        }
        e.apply()
    }

    /** المكان الذي تُحسب له المواقيت: البلدية المختارة أو مقر الولاية. */
    val place: Wilaya
        get() {
            val lat = sp.getString("commune_lat", null)?.toDoubleOrNull()
            val lon = sp.getString("commune_lon", null)?.toDoubleOrNull()
            if (communeCode == 0 || lat == null || lon == null) return wilaya
            return Wilaya(
                wilayaId, sp.getString("commune_ar", null).orEmpty(), sp.getString("commune_fr", null).orEmpty(), lat, lon,
            )
        }

    val placeLabel: String
        get() = if (communeCode == 0) tr("ولاية ${wilaya.label}", "Wilaya : ${wilaya.label}", "${wilaya.label} Province") else tr("بلدية ${place.label}، ولاية ${wilaya.label}", "${place.label}, wilaya : ${wilaya.label}", "${place.label}, ${wilaya.label} Province")

    var wilayaChosen: Boolean
        get() = sp.getBoolean("chosen", false)
        set(v) = sp.edit().putBoolean("chosen", v).apply()

    /** +1: رمضان بدأ بعد الحساب بيوم، -1: قبله بيوم. */
    var hijriShift: Int
        get() = sp.getInt("hijriShift", 0)
        set(v) = sp.edit().putInt("hijriShift", v).apply()

    /** 30 حتى تثبت رؤية هلال شوال ليلة الثلاثين. */
    var ramadanDays: Int
        get() = sp.getInt("ramadanDays", 30)
        set(v) = sp.edit().putInt("ramadanDays", v).apply()

    fun ramadan(date: LocalDate): Ramadan = Hijri.nextRamadan(date, hijriShift, ramadanDays)
    fun hijri(date: LocalDate): String = Hijri.format(date, hijriShift, ramadanDays)

    /** دقائق التنبيه قبل الإمساك في رمضان؛ 0 = بلا تنبيه. */
    var imsakAlert: Int
        get() = sp.getInt("imsakAlert", 15)
        set(v) = sp.edit().putInt("imsakAlert", v).apply()

    fun notify(p: Prayer): Boolean = sp.getBoolean("notify_${p.name}", p != Prayer.SUNRISE)
    fun setNotify(p: Prayer, on: Boolean) = sp.edit().putBoolean("notify_${p.name}", on).apply()

    fun offset(p: Prayer): Int = sp.getInt("offset_${p.name}", 0)
    fun setOffset(p: Prayer, v: Int) = sp.edit().putInt("offset_${p.name}", v.coerceIn(-15, 15)).apply()

    // ---- الإضافات

    /** هل تظهر الإضافة في التطبيق: qibla، adhkar، iqama، night، fasts. */
    fun shows(key: String): Boolean = sp.getBoolean("show_$key", true)
    fun setShows(key: String, on: Boolean) = sp.edit().putBoolean("show_$key", on).apply()

    /** دقائق التنبيه قبل الأذان؛ 0 = بلا تنبيه. */
    fun soon(p: Prayer): Int = sp.getInt("soon_${p.name}", 0)
    fun setSoon(p: Prayer, v: Int) = sp.edit().putInt("soon_${p.name}", v.coerceIn(0, 30)).apply()

    /** الدقائق بين الأذان والإقامة. */
    fun iqama(p: Prayer): Int = sp.getInt(
        "iqama_${p.name}",
        when (p) {
            Prayer.FAJR -> 20
            Prayer.MAGHRIB -> 5
            else -> 15
        },
    )
    fun setIqama(p: Prayer, v: Int) = sp.edit().putInt("iqama_${p.name}", v.coerceIn(5, 45)).apply()

    /** دقائق تذكير الأذكار بعد الفجر أو بعد العصر؛ 0 = بلا تذكير. */
    fun dhikrAlert(morning: Boolean): Int = sp.getInt(if (morning) "dhikr_morning" else "dhikr_evening", 0)
    fun setDhikrAlert(morning: Boolean, v: Int) =
        sp.edit().putInt(if (morning) "dhikr_morning" else "dhikr_evening", v.coerceIn(0, 60)).apply()

    /** دقائق منبّه السحور قبل الإمساك في رمضان؛ 0 = بلا منبّه. */
    var suhoor: Int
        get() = sp.getInt("suhoor", 0)
        set(v) = sp.edit().putInt("suhoor", v.coerceIn(0, 120)).apply()

    var qiyamAlert: Boolean
        get() = sp.getBoolean("qiyam", false)
        set(v) = sp.edit().putBoolean("qiyam", v).apply()

    /** وقت إعادة الرنين بعد الصامت؛ 0 = الرنين ليس موقوفًا من التطبيق. */
    var silentUntil: Long
        get() = sp.getLong("silentUntil", 0)
        set(v) = sp.edit().putLong("silentUntil", v).apply()

    /** أيام رمضان التي لم تُقضَ بعد. */
    var owedFasts: Int
        get() = sp.getInt("owedFasts", 0)
        set(v) = sp.edit().putInt("owedFasts", v.coerceIn(0, 999)).apply()

    var tasbih: Int
        get() = sp.getInt("tasbih", 0)
        set(v) = sp.edit().putInt("tasbih", v).apply()

    /** معرّف الأذان المختار للفجر أو لبقية الصلوات؛ فارغ = لا شيء. */
    fun adhanId(fajr: Boolean): String =
        if (fajr) sp.getString("adhan_fajr", null) ?: Adhan.DEFAULT_FAJR
        else sp.getString("adhan_main", null) ?: Adhan.DEFAULT_MAIN
    fun setAdhanId(fajr: Boolean, id: String) =
        sp.edit().putString(if (fajr) "adhan_fajr" else "adhan_main", id).apply()

    fun adhanName(id: String): String = sp.getString("adhan_name_$id", null) ?: tr("ملف صوتي", "Fichier audio", "Audio file")
    fun setAdhanName(id: String, name: String?) = sp.edit().putString("adhan_name_$id", name).apply()

    val wilaya: Wilaya get() = WILAYAS.first { it.id == wilayaId }
    fun times(date: LocalDate): DayTimes =
        PrayerCalculator.compute(date, place, Prayer.entries.map { offset(it) })
}
