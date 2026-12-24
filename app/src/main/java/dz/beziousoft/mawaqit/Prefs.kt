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

    /** اسم ملف الأذان المختار، للعرض فقط. */
    fun adhanName(fajr: Boolean): String = sp.getString("adhan_$fajr", null).orEmpty()
    fun setAdhanName(fajr: Boolean, name: String) = sp.edit().putString("adhan_$fajr", name).apply()

    val wilaya: Wilaya get() = WILAYAS.first { it.id == wilayaId }
    fun times(date: LocalDate): DayTimes =
        PrayerCalculator.compute(date, wilaya, Prayer.entries.map { offset(it) })
}
