package dz.beziousoft.mawaqit
import android.app.Activity
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.LinearLayout
class WidgetPreview : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 90, 20, 0) }
        val was = Lang.current
        for (l in listOf("ar", "fr", "en")) for ((w, h) in listOf(326 to 226, 250 to 110)) {
            Prefs(this).lang = l
            val f = FrameLayout(this)
            f.addView(PrayerWidget.build(this, System.currentTimeMillis(), w, h).apply(applicationContext, f))
            col.addView(f, LinearLayout.LayoutParams((w * d).toInt(), (h * d).toInt()).apply { bottomMargin = 14 })
        }
        Prefs(this).lang = was
        setContentView(col)
        col.scaleX = .72f; col.scaleY = .72f; col.pivotX = 0f; col.pivotY = 0f
        col.layoutParams = FrameLayout.LayoutParams((340 * d).toInt(), (1200 * d).toInt())
    }
}
