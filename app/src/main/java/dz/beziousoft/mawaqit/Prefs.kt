package dz.beziousoft.mawaqit

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("mawaqit", Context.MODE_PRIVATE)

    var wilayaId: Int
        get() = sp.getInt("wilaya", 16)
        set(v) = sp.edit().putInt("wilaya", v).apply()

    var wilayaChosen: Boolean
        get() = sp.getBoolean("chosen", false)
        set(v) = sp.edit().putBoolean("chosen", v).apply()

    /** +1: رمضان بدأ بعد الحساب بيوم، -1: قبله بيوم. */
    var hijriShift: Int
        get() = sp.getInt("hijriShift", 0)
        set(v) = sp.edit().putInt("hijriShift", v).apply()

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
        PrayerCalculator.compute(date, wilaya, Prayer.entries.map { offset(it) })
}
