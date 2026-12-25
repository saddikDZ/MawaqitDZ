package dz.beziousoft.mawaqit

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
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
            val id = Prefs(context).background
            val item = Backgrounds.item(context, id)
            val photo = Backgrounds.bitmap(context, id)
            val matrix = Backgrounds.cover(photo, item, bw, bh)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val area = RectF(0f, 0f, bw.toFloat(), bh.toFloat())
            val radius = 22 * scale
            val canvas = Canvas(out)
            paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
            canvas.drawRoundRect(area, radius, radius, paint)
            val top = (maxOf(0.45f, item.veil + 0.1f) * 255).toInt() shl 24 or 0x12263F
            paint.shader = LinearGradient(0f, 0f, 0f, bh.toFloat(), top, 0xDB0B1725.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(area, radius, radius, paint)
            return out
        }

        internal fun build(context: Context, after: Long, w: Int, h: Int): RemoteViews {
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
            views.setInt(R.id.root, "setLayoutDirection", if (Lang.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
            // الأحجام بوحدة dp ومحسوبة من عرض العمود: حجم خط الهاتف الكبير كان يقطع آخر رقم
            val tall = h >= 200
            val column = (w - if (tall) 32 else 24) / 5f
            val time = minOf(if (tall) 20f else 16f, column / 3.1f)
            val name = minOf(if (tall) 14f else 12f, column / 4.3f)
            views.setImageViewBitmap(R.id.bg, background(context, w, h))
            val hijri = prefs.hijri(day.date).substringBeforeLast(' ')
            views.setTextViewText(R.id.date, "${day.date.widgetText()} · $hijri")
            views.setTextViewText(R.id.city, prefs.place.label)
            views.setTextViewText(
                R.id.next, if (fasting && next == Prayer.MAGHRIB) tr("بقي على الإفطار", "Iftar dans", "Iftar in") else tr("بقي على ${next.label}", "${next.label} dans", "${next.label} in"),
            )
            val base = SystemClock.elapsedRealtime() + at - System.currentTimeMillis()
            views.setChronometerCountDown(R.id.left, true)
            views.setChronometer(R.id.left, base, null, true)
            PRAYERS.forEachIndexed { i, p ->
                val color = context.getColor(if (p == next) R.color.gold else R.color.white)
                views.setTextViewText(NAMES[i], p.label)
                views.setTextViewText(TIMES[i], hhmm(day[p]))
                views.setTextViewTextSize(NAMES[i], TypedValue.COMPLEX_UNIT_DIP, name)
                views.setTextViewTextSize(TIMES[i], TypedValue.COMPLEX_UNIT_DIP, time)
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
