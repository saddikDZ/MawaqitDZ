package dz.beziousoft.mawaqit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import java.io.File

/** بطاقة معايدة العيد: تُرسم داخل الهاتف وتُشارَك كصورة. */
object EidCard {
    const val WIDTH = 1080
    const val HEIGHT = 1350

    fun messages(): List<String> = listOf(
        tr("تقبّل الله منا ومنكم صالح الأعمال", "Qu'Allah accepte nos bonnes œuvres et les vôtres", "May Allah accept our good deeds and yours"),
        tr("صحّ عيدكم، وكل عام وأنتم بخير", "Saha Aïdkoum, bonne fête à toute la famille", "Saha Eidkoum, best wishes to you and your family"),
        tr("جعل الله أيامكم أفراحًا ومسرّات", "Que vos jours soient remplis de joie", "May your days be filled with joy"),
    )

    fun title(eid: Eid.Kind): String = when (eid) {
        Eid.Kind.FITR -> tr("عيد فطر مبارك", "Aïd el-Fitr moubarak", "Eid al-Fitr Mubarak")
        Eid.Kind.ADHA -> tr("عيد أضحى مبارك", "Aïd el-Adha moubarak", "Eid al-Adha Mubarak")
    }

    fun draw(context: Context, background: String, eid: Eid.Kind, message: String, name: String): Bitmap {
        val out = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val item = Backgrounds.item(context, background)
        val photo = Backgrounds.bitmap(context, background)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(photo, Backgrounds.cover(photo, item, WIDTH, HEIGHT), p)
        // أغمق في الوسط والأسفل حيث النص
        val veil = (item.veil * 255).toInt() shl 24
        p.shader = LinearGradient(
            0f, 0f, 0f, HEIGHT.toFloat(), intArrayOf(0x0B1725 or veil, 0xB80B1725.toInt(), 0xE60B1725.toInt()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), p)
        p.shader = null
        p.color = GOLD
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        c.drawRoundRect(RectF(36f, 36f, WIDTH - 36f, HEIGHT - 36f), 36f, 36f, p)

        val bold = ResourcesCompat.getFont(context, R.font.plex_bold) ?: Typeface.DEFAULT_BOLD
        val medium = ResourcesCompat.getFont(context, R.font.plex_medium) ?: Typeface.DEFAULT
        val display = if (Lang.rtl) ResourcesCompat.getFont(context, R.font.ruqaa_bold) ?: bold else bold

        /** يرسم نصًا موسّطًا يصغر حتى يتسع في lines سطر، ويعيد نهايته. */
        fun block(s: String, top: Float, size: Float, lines: Int, color: Int, face: Typeface): Float {
            val t = TextPaint(Paint.ANTI_ALIAS_FLAG)
            t.color = color
            t.typeface = face
            t.textSize = size
            fun layout() = StaticLayout.Builder.obtain(s, 0, s.length, t, WIDTH - 180)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            var l = layout()
            while (l.lineCount > lines && t.textSize > 24f) {
                t.textSize *= 0.93f
                l = layout()
            }
            c.save()
            c.translate(90f, top)
            l.draw(c)
            c.restore()
            return top + l.height
        }

        var y = block(title(eid), 500f, if (Lang.rtl) 170f else 104f, if (Lang.rtl) 1 else 2, GOLD, display)
        y = block(message, y + 30f, 54f, 2, WHITE, medium)
        if (name.isNotBlank()) {
            y = block(tr("مع تحيات", "De la part de", "With best wishes from"), maxOf(y + 50f, 960f), 38f, 1, SOFT, medium)
            block(name.trim(), y + 6f, 76f, 2, WHITE, bold)
        }
        block(tr("تطبيق مواقيت الجزائر", "Application Mawaqit Algérie", "Mawaqit Algeria app"), 1240f, 28f, 1, SOFT, medium)
        return out
    }

    fun share(context: Context, card: Bitmap) {
        val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, "eid.jpg")
        file.outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        shareFile(context, file, "image/jpeg", tr("مشاركة المعايدة", "Partager les vœux", "Share the greeting"))
    }

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val GOLD = 0xFFF2C866.toInt()
    private const val SOFT = 0xFFD5DEE9.toInt()
}
