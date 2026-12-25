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

/** يُجدول دائمًا أقرب لحظة فيها حدث، وعند إطلاقها ينفّذ أحداثها كلها ويُجدول التي بعدها. */
object Alarms {
    private enum class Kind { PRAYER, SILENCE, NOTICE, SUHOOR }

    /** عنوان فارغ = تحديث الويدجت بصمت. deadline: بعده لا فائدة من التنبيه. */
    private class Event(
        val at: Long, val kind: Kind, val title: String, val text: String,
        val prayer: Prayer? = null, val deadline: Long = at + 20 * 60_000L, val page: String = "",
    )

    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun scheduleNext(context: Context, after: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val prefs = Prefs(context)
        Silence.check(context, prefs, System.currentTimeMillis())
        val next = (eventsAround(prefs, after, after).map { it.at } + prefs.silentUntil).filter { it > after }.minOrNull()
        val pi = PendingIntent.getBroadcast(
            context, 1, Intent(context, AlarmReceiver::class.java).putExtra("at", next ?: 0L),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            next == null -> am.cancel(pi)
            canBeExact(context) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        }
        PrayerWidget.updateAll(context, after)
    }

    /** ينفّذ كل حدث حان بين اللحظة المجدولة والآن، ولم يفت أوانه. */
    fun fire(context: Context, at: Long, now: Long) {
        val prefs = Prefs(context)
        Silence.check(context, prefs, now)
        eventsAround(prefs, at, now)
            .filter { it.at in at..now && now < it.deadline }
            .sortedWith(compareBy({ it.at }, { it.kind }))
            .forEach { e ->
                when (e.kind) {
                    Kind.SILENCE -> Silence.begin(context, prefs, e.deadline, e.prayer!!.ar)
                    Kind.NOTICE -> show(context, e.title, e.text, e.page)
                    Kind.SUHOOR ->
                        if (!AdhanService.start(context, Adhan.ALARM, e.title, e.text, force = true)) show(context, e.title, e.text)
                    Kind.PRAYER -> if (e.title.isNotEmpty()) announce(context, prefs, e.at, now, e.title, e.text, e.prayer)
                }
            }
    }

    /** لا يُشغَّل الأذان إن تأخر المنبّه أكثر من 5 دقائق، ويُكتفى بالإشعار. */
    fun announce(context: Context, prefs: Prefs, at: Long, now: Long, title: String, text: String, prayer: Prayer?) {
        // تنبيه «بقي 10 دقائق» لم يعد صحيحًا
        context.getSystemService(NotificationManager::class.java).cancel(1)
        val played = prayer != null && prayer != Prayer.SUNRISE && now - at < 5 * 60_000L &&
            AdhanService.start(context, Adhan.chosen(prefs, prayer == Prayer.FAJR), title, text)
        if (!played) show(context, title, text)
    }

    /** تنبيه تجريبي بعد دقيقة، يمر بالمسار نفسه الذي تمر به تنبيهات الصلاة. */
    fun scheduleTest(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + 60_000L
        val intent = Intent(context, AlarmReceiver::class.java)
            .putExtra("at", at)
            .putExtra("test", true)
        val pi = PendingIntent.getBroadcast(
            context, 4, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canBeExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** أحداث الأيام المحيطة بالمدة. اليوم السابق مشمول لأن ثلث الليل الأخير قد يقع بعد منتصف الليل. */
    private fun eventsAround(prefs: Prefs, from: Long, to: Long): List<Event> {
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ALGIERS).toLocalDate()
        val first = day(from).minusDays(1)
        val days = (day(to).toEpochDay() - first.toEpochDay()).coerceIn(1, 4)
        return (0L..days + 2).flatMap { events(prefs, first.plusDays(it)) }
    }

    private fun events(prefs: Prefs, date: LocalDate): List<Event> {
        val t = prefs.times(date)
        val city = prefs.place.ar
        val fasting = date in prefs.ramadan(date)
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
            list += Event(at(t[p]), Kind.PRAYER, title, "${hhmm(t[p])} بتوقيت $city", p)
        }
        for (p in Extras.FIVE) {
            val (start, end) = Extras.silence(t, p, prefs.iqama(p))
            if (end > start) list += Event(at(start), Kind.SILENCE, "", "", p, deadline = at(end))
            val soon = prefs.soon(p)
            if (soon > 0) {
                val name = if (p == Prayer.MAGHRIB && fasting) "الإفطار" else "أذان ${p.ar}"
                list += Event(
                    at(t[p] - soon), Kind.NOTICE, "بقي ${Extras.minutes(soon)} على $name", "${hhmm(t[p])} بتوقيت $city", deadline = at(t[p]),
                )
            }
        }
        if (fasting && prefs.imsakAlert > 0) {
            list += Event(
                at(t.imsak - prefs.imsakAlert), Kind.NOTICE,
                "بقي ${Extras.minutes(prefs.imsakAlert)} على الإمساك",
                "الإمساك ${hhmm(t.imsak)} بتوقيت $city", deadline = at(t.imsak),
            )
        }
        if (fasting && prefs.suhoor > 0) {
            list += Event(
                at(t.imsak - prefs.suhoor), Kind.SUHOOR, "وقت السحور", "الإمساك ${hhmm(t.imsak)} بتوقيت $city",
                deadline = at(t.imsak),
            )
        }
        if (prefs.shows("adhkar")) {
            val morning = prefs.dhikrAlert(true)
            val evening = prefs.dhikrAlert(false)
            if (morning > 0) {
                list += Event(at(t[Prayer.FAJR] + morning), Kind.NOTICE, "أذكار الصباح", "اضغط لفتحها", page = "M")
            }
            if (evening > 0) {
                list += Event(at(t[Prayer.ASR] + evening), Kind.NOTICE, "أذكار المساء", "اضغط لفتحها", page = "E")
            }
        }
        if (prefs.qiyamAlert) {
            val next = prefs.times(date.plusDays(1))
            list += Event(
                at(Extras.lastThird(t, next)), Kind.NOTICE, "بدأ الثلث الأخير من الليل", "الفجر ${hhmm(next[Prayer.FAJR])} بتوقيت $city",
            )
        }
        return list
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** page: شاشة تُفتح عند الضغط على الإشعار (M أو E للأذكار)؛ فارغ = الشاشة الرئيسية. */
    fun show(context: Context, title: String, text: String, page: String = "") {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(
            context, if (page.isEmpty()) 2 else 20 + page[0].code,
            Intent(context, MainActivity::class.java).putExtra("page", page),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            if (page.isEmpty()) 1 else 3,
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
        val now = maxOf(at, System.currentTimeMillis())
        if (intent.getBooleanExtra("test", false)) {
            Alarms.announce(
                context, Prefs(context), at, now, "التنبيه يعمل", "هذا تنبيه تجريبي من مواقيت الجزائر", Prayer.DHUHR,
            )
        } else {
            Alarms.fire(context, at, now)
        }
        Alarms.scheduleNext(context, now)
    }
}

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Alarms.scheduleNext(context)
}
