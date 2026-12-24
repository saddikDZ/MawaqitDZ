package dz.beziousoft.mawaqit

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("mawaqit", Context.MODE_PRIVATE)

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
        get() = if (communeCode == 0) "ولاية ${wilaya.ar}" else "بلدية ${place.ar}، ولاية ${wilaya.ar}"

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

    /** معرّف الأذان المختار للفجر أو لبقية الصلوات؛ فارغ = لا شيء. */
    fun adhanId(fajr: Boolean): String =
        if (fajr) sp.getString("adhan_fajr", null) ?: Adhan.DEFAULT_FAJR
        else sp.getString("adhan_main", null) ?: Adhan.DEFAULT_MAIN
    fun setAdhanId(fajr: Boolean, id: String) =
        sp.edit().putString(if (fajr) "adhan_fajr" else "adhan_main", id).apply()

    fun adhanName(id: String): String = sp.getString("adhan_name_$id", null) ?: "ملف صوتي"
    fun setAdhanName(id: String, name: String?) = sp.edit().putString("adhan_name_$id", name).apply()

    val wilaya: Wilaya get() = WILAYAS.first { it.id == wilayaId }
    fun times(date: LocalDate): DayTimes =
        PrayerCalculator.compute(date, place, Prayer.entries.map { offset(it) })
}
