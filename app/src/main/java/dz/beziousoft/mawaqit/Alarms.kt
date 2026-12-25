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
                    Kind.SILENCE -> Silence.begin(context, prefs, e.deadline, e.prayer!!.label)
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
        val city = prefs.place.label
        val fasting = date in prefs.ramadan(date)
        fun at(m: Int) = date.atStartOfDay(ALGIERS).toInstant().toEpochMilli() + m * 60_000L
        val list = mutableListOf<Event>()
        for (p in Prayer.entries) {
            if (p == Prayer.SUNRISE && !prefs.notify(p)) continue
            val title = when {
                !prefs.notify(p) -> ""
                p == Prayer.MAGHRIB && fasting -> tr("حان وقت الإفطار", "C'est l'heure de l'iftar", "It is time for iftar")
                p == Prayer.SUNRISE -> tr("شروق الشمس", "Lever du soleil", "Sunrise")
                else -> tr("حان وقت صلاة ${p.label}", "C'est l'heure de la prière : ${p.label}", "It is time for ${p.label}")
            }
            list += Event(at(t[p]), Kind.PRAYER, title, tr("${hhmm(t[p])} بتوقيت $city", "${hhmm(t[p])} à $city", "${hhmm(t[p])} in $city"), p)
        }
        for (p in Extras.FIVE) {
            val (start, end) = Extras.silence(t, p, prefs.iqama(p))
            if (end > start) list += Event(at(start), Kind.SILENCE, "", "", p, deadline = at(end))
            val soon = prefs.soon(p)
            if (soon > 0) {
                val name = if (p == Prayer.MAGHRIB && fasting) tr("الإفطار", "Iftar", "Iftar") else tr("أذان ${p.label}", "${p.label}", "${p.label}")
                list += Event(
                    at(t[p] - soon), Kind.NOTICE, tr("بقي ${Extras.minutes(soon)} على $name", "$name dans ${Extras.minutes(soon)}", "$name in ${Extras.minutes(soon)}"), tr("${hhmm(t[p])} بتوقيت $city", "${hhmm(t[p])} à $city", "${hhmm(t[p])} in $city"), deadline = at(t[p]),
                )
            }
        }
        if (fasting && prefs.imsakAlert > 0) {
            list += Event(
                at(t.imsak - prefs.imsakAlert), Kind.NOTICE,
                tr("بقي ${Extras.minutes(prefs.imsakAlert)} على الإمساك", "Imsak dans ${Extras.minutes(prefs.imsakAlert)}", "Imsak in ${Extras.minutes(prefs.imsakAlert)}"),
                tr("الإمساك ${hhmm(t.imsak)} بتوقيت $city", "Imsak ${hhmm(t.imsak)} à $city", "Imsak ${hhmm(t.imsak)} in $city"), deadline = at(t.imsak),
            )
        }
        if (fasting && prefs.suhoor > 0) {
            list += Event(
                at(t.imsak - prefs.suhoor), Kind.SUHOOR, tr("وقت السحور", "L'heure du s'hour", "Time for suhoor"), tr("الإمساك ${hhmm(t.imsak)} بتوقيت $city", "Imsak ${hhmm(t.imsak)} à $city", "Imsak ${hhmm(t.imsak)} in $city"),
                deadline = at(t.imsak),
            )
        }
        if (prefs.shows("adhkar")) {
            val morning = prefs.dhikrAlert(true)
            val evening = prefs.dhikrAlert(false)
            if (morning > 0) {
                list += Event(at(t[Prayer.FAJR] + morning), Kind.NOTICE, tr("أذكار الصباح", "Adhkar du matin", "Morning adhkar"), tr("اضغط لفتحها", "Appuyez pour les ouvrir", "Tap to open"), page = "M")
            }
            if (evening > 0) {
                list += Event(at(t[Prayer.ASR] + evening), Kind.NOTICE, tr("أذكار المساء", "Adhkar du soir", "Evening adhkar"), tr("اضغط لفتحها", "Appuyez pour les ouvrir", "Tap to open"), page = "E")
            }
        }
        if (prefs.shows("eid") && prefs.eidAlert) {
            val eid = Eid.next(date, prefs.hijriShift, prefs.ramadanDays)
            if (date == eid.date.minusDays(1)) {
                list += Event(
                    at(t[Prayer.ISHA] + 30), Kind.NOTICE,
                    if (eid.kind == Eid.Kind.FITR) {
                        tr("العيد غدًا إن ثبت الهلال", "L'Aïd est demain, si le croissant est confirmé", "Eid is tomorrow, if the crescent is confirmed")
                    } else {
                        tr("غدًا عيد الأضحى إن شاء الله", "Demain, c'est l'Aïd el-Adha", "Tomorrow is Eid al-Adha")
                    },
                    tr("اضغط لتحضير معايدتك باسمك", "Appuyez pour préparer vos vœux", "Tap to prepare your greeting"), page = "G",
                )
            }
        }
        if (prefs.qiyamAlert) {
            val next = prefs.times(date.plusDays(1))
            list += Event(
                at(Extras.lastThird(t, next)), Kind.NOTICE, tr("بدأ الثلث الأخير من الليل", "Le dernier tiers de la nuit commence", "The last third of the night has begun"), tr("الفجر ${hhmm(next[Prayer.FAJR])} بتوقيت $city", "Fajr ${hhmm(next[Prayer.FAJR])} à $city", "Fajr ${hhmm(next[Prayer.FAJR])} in $city"),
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
        val channel = NotificationChannel("prayer", tr("أوقات الصلاة", "Heures de prière", "Prayer times"), NotificationManager.IMPORTANCE_HIGH)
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
                context, Prefs(context), at, now, tr("التنبيه يعمل", "L'alerte fonctionne", "The alert works"), tr("هذا تنبيه تجريبي من مواقيت الجزائر", "Ceci est une alerte d'essai de Mawaqit Algérie", "This is a test alert from Mawaqit Algeria"), Prayer.DHUHR,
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
