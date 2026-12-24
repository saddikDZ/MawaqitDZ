package dz.beziousoft.mawaqit

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.time.Instant
import java.time.LocalDate

/** يُجدول دائمًا الحدث القادم فقط، وعند إطلاقه يُجدول الذي بعده. عنوان فارغ = تحديث الويدجت بصمت. */
object Alarms {
    private class Event(val at: Long, val title: String, val text: String, val adhan: String? = null)

    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun scheduleNext(context: Context, after: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val next = nextEvent(Prefs(context), after)
        val intent = Intent(context, AlarmReceiver::class.java)
        if (next != null) {
            intent.putExtra("title", next.title).putExtra("text", next.text).putExtra("at", next.at)
                .putExtra("adhan", next.adhan)
        }
        val pi = PendingIntent.getBroadcast(
            context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            next == null -> am.cancel(pi)
            canBeExact(context) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
        }
        PrayerWidget.updateAll(context, after)
    }

    /** تنبيه تجريبي بعد دقيقة، يمر بالمسار نفسه الذي تمر به تنبيهات الصلاة. */
    fun scheduleTest(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + 60_000L
        val intent = Intent(context, AlarmReceiver::class.java)
            .putExtra("title", "التنبيه يعمل")
            .putExtra("text", "هذا تنبيه تجريبي من مواقيت الجزائر")
            .putExtra("at", at)
            .putExtra("adhan", Prayer.DHUHR.name)
        val pi = PendingIntent.getBroadcast(
            context, 4, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canBeExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun nextEvent(prefs: Prefs, after: Long): Event? {
        val today = Instant.ofEpochMilli(after).atZone(ALGIERS).toLocalDate()
        return (0L..2L).flatMap { events(prefs, today.plusDays(it)) }
            .filter { it.at > after }
            .minByOrNull { it.at }
    }

    private fun events(prefs: Prefs, date: LocalDate): List<Event> {
        val t = prefs.times(date)
        val city = prefs.wilaya.ar
        val fasting = date in Hijri.nextRamadan(date, prefs.hijriShift)
        fun at(m: Int) = date.atStartOfDay(ALGIERS).toInstant().toEpochMilli() + m * 60_000L
        val list = mutableListOf<Event>()
        for (p in Prayer.entries) {
            if (p == Prayer.SUNRISE && !prefs.notify(p)) continue
            val title = when {
                !prefs.notify(p) -> ""
                p == Prayer.MAGHRIB && fasting -> "حان وقت الإفطار"
                p == Prayer.SUNRISE -> "شروق الشمس"
                else -> "حان وقت صلاة ${p.ar}"
            }
            list += Event(at(t[p]), title, "${hhmm(t[p])} بتوقيت $city", p.name.takeIf { p != Prayer.SUNRISE })
        }
        if (fasting && prefs.imsakAlert > 0) {
            list += Event(
                at(t.imsak - prefs.imsakAlert),
                "بقي ${prefs.imsakAlert} دقيقة على الإمساك",
                "الإمساك ${hhmm(t.imsak)} بتوقيت $city",
            )
        }
        return list
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, title: String, text: String) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            1,
            NotificationCompat.Builder(context, channel(nm))
                .setSmallIcon(R.drawable.ic_moon)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun channel(nm: NotificationManager): String {
        val channel = NotificationChannel("prayer", "أوقات الصلاة", NotificationManager.IMPORTANCE_HIGH)
        channel.enableVibration(true)
        nm.createNotificationChannel(channel)
        return "prayer"
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val at = intent.getLongExtra("at", 0L)
        val now = System.currentTimeMillis()
        // تنبيه تأخر أكثر من 20 دقيقة (الهاتف كان مغلقًا مثلًا) لا يُعرض
        val title = intent.getStringExtra("title").orEmpty()
        if (title.isNotEmpty() && now - at < 20 * 60_000L) {
            val text = intent.getStringExtra("text").orEmpty()
            val adhan = intent.getStringExtra("adhan")
            // لا يُشغَّل الأذان إن تأخر المنبّه أكثر من 5 دقائق، ويُكتفى بالإشعار
            val played = adhan != null && now - at < 5 * 60_000L &&
                AdhanService.start(context, Adhan.chosen(Prefs(context), adhan == Prayer.FAJR.name), title, text)
            if (!played) Alarms.show(context, title, text)
        }
        Alarms.scheduleNext(context, maxOf(at, now))
    }
}

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Alarms.scheduleNext(context)
}
