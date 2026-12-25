package dz.beziousoft.mawaqit

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews
import java.time.Instant

/** ويدجت: الصلاة القادمة مع عد تنازلي، ومواقيت اليوم الخمسة. */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // يحدّث كل الويدجت، ويضمن وجود منبّه يحدّثه عند الصلاة القادمة
        Alarms.scheduleNext(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        updateAll(context, System.currentTimeMillis())
    }

    companion object {
        private val PRAYERS = Prayer.entries.filter { it != Prayer.SUNRISE }
        private val NAMES = listOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4)
        private val TIMES = listOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4)

        fun updateAll(context: Context, after: Long) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val component = ComponentName(context, PrayerWidget::class.java)
            for (id in manager.getAppWidgetIds(component)) {
                val o = manager.getAppWidgetOptions(id)
                // أبعاد الوضع العمودي بوحدة dp؛ بعض الواجهات لا ترسلها
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 320
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: 130
                manager.updateAppWidget(id, build(context, after, w, h))
            }
        }

        /** صورة المسجد مقصوصة على مقاس الويدجت، بزوايا دائرية وطبقة داكنة ليبقى النص واضحًا. */
        private fun background(context: Context, w: Int, h: Int): Bitmap {
            val scale = 1.5f
            val bw = (w * scale).toInt().coerceIn(150, 900)
            val bh = (h * scale).toInt().coerceIn(80, 900)
            val out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val photo = BitmapFactory.decodeResource(context.resources, R.drawable.mosque)
            val k = maxOf(bw / photo.width.toFloat(), bh / photo.height.toFloat())
            val matrix = Matrix()
            matrix.setScale(k, k)
            // القبة والمئذنتان في النصف العلوي من الصورة
            matrix.postTranslate((bw - photo.width * k) / 2, (bh - photo.height * k) * 0.35f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val area = RectF(0f, 0f, bw.toFloat(), bh.toFloat())
            val radius = 22 * scale
            val canvas = Canvas(out)
            paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
            canvas.drawRoundRect(area, radius, radius, paint)
            paint.shader = LinearGradient(0f, 0f, 0f, bh.toFloat(), 0x9912263F.toInt(), 0xDB0B1725.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(area, radius, radius, paint)
            return out
        }

        private fun build(context: Context, after: Long, w: Int, h: Int): RemoteViews {
            val prefs = Prefs(context)
            val now = Instant.ofEpochMilli(after).atZone(ALGIERS)
            val second = now.toLocalTime().toSecondOfDay().toLong()
            val today = prefs.times(now.toLocalDate())
            val nextToday = PRAYERS.firstOrNull { today[it] * 60L > second }
            // بعد العشاء نعرض مواقيت الغد
            val day = if (nextToday != null) today else prefs.times(now.toLocalDate().plusDays(1))
            val next = nextToday ?: Prayer.FAJR
            val at = day.date.atStartOfDay(ALGIERS).toInstant().toEpochMilli() + day[next] * 60_000L
            val fasting = day.date in prefs.ramadan(day.date)

            val views = RemoteViews(context.packageName, if (h >= 200) R.layout.widget_tall else R.layout.widget)
            views.setImageViewBitmap(R.id.bg, background(context, w, h))
            val hijri = prefs.hijri(day.date).substringBeforeLast(' ')
            views.setTextViewText(R.id.date, "${day.date.dayName()} ${day.date.shortAr()} · $hijri")
            views.setTextViewText(R.id.city, prefs.place.ar)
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
