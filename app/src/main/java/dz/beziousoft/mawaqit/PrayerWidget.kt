package dz.beziousoft.mawaqit

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import java.time.Instant

/** ويدجت: الصلاة القادمة مع عد تنازلي، ومواقيت اليوم الخمسة. */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // يحدّث كل الويدجت، ويضمن وجود منبّه يحدّثه عند الصلاة القادمة
        Alarms.scheduleNext(context)
    }

    companion object {
        private val PRAYERS = Prayer.entries.filter { it != Prayer.SUNRISE }
        private val NAMES = listOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4)
        private val TIMES = listOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4)

        fun updateAll(context: Context, after: Long) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val component = ComponentName(context, PrayerWidget::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            manager.updateAppWidget(component, build(context, after))
        }

        private fun build(context: Context, after: Long): RemoteViews {
            val prefs = Prefs(context)
            val now = Instant.ofEpochMilli(after).atZone(ALGIERS)
            val second = now.toLocalTime().toSecondOfDay().toLong()
            val today = prefs.times(now.toLocalDate())
            val nextToday = PRAYERS.firstOrNull { today[it] * 60L > second }
            // بعد العشاء نعرض مواقيت الغد
            val day = if (nextToday != null) today else prefs.times(now.toLocalDate().plusDays(1))
            val next = nextToday ?: Prayer.FAJR
            val at = day.date.atStartOfDay(ALGIERS).toInstant().toEpochMilli() + day[next] * 60_000L
            val fasting = day.date in Hijri.nextRamadan(day.date, prefs.hijriShift)

            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.city, prefs.wilaya.ar)
            views.setTextViewText(
                R.id.next, if (fasting && next == Prayer.MAGHRIB) "بقي على الإفطار" else "بقي على ${next.ar}",
            )
            val base = SystemClock.elapsedRealtime() + at - System.currentTimeMillis()
            views.setChronometerCountDown(R.id.left, true)
            views.setChronometer(R.id.left, base, null, true)
            PRAYERS.forEachIndexed { i, p ->
                val color = context.getColor(if (p == next) R.color.gold else R.color.white)
                views.setTextViewText(NAMES[i], p.ar)
                views.setTextViewText(TIMES[i], hhmm(day[p]))
                views.setTextColor(NAMES[i], color)
                views.setTextColor(TIMES[i], color)
            }
            views.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(
                    context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            return views
        }
    }
}
