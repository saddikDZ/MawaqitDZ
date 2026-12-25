package dz.beziousoft.mawaqit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import java.io.File

/** يرسم إمساكية الشهر كصورة PNG ويفتح قائمة المشاركة. */
object ShareImage {
    fun share(context: Context, prefs: Prefs, ramadan: Ramadan) {
        val row = 50
        val top = 290
        val width = 1080
        val height = top + ramadan.length * row + 110
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(0xFFFFFFFF.toInt())
        val bold = ResourcesCompat.getFont(context, R.font.plex_bold) ?: Typeface.DEFAULT_BOLD
        val regular = ResourcesCompat.getFont(context, R.font.plex_medium) ?: Typeface.DEFAULT
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun text(s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface, align: Paint.Align) {
            p.color = color
            p.textSize = size
            p.typeface = face
            // بالفرنسية والإنجليزية يُعكس الجدول ليُقرأ من اليسار
            p.textAlign = if (align == Paint.Align.RIGHT && !Lang.rtl) Paint.Align.LEFT else align
            c.drawText(s, if (Lang.rtl) x else width - x, y, p)
        }

        val ink = 0xFF12263F.toInt()
        val gold = 0xFFF2B84B.toInt()
        val white = 0xFFFFFFFF.toInt()
        p.color = ink
        c.drawRect(0f, 0f, width.toFloat(), 220f, p)
        text(tr("إمساكية رمضان ${ramadan.year}", "Calendrier du Ramadan ${ramadan.year}", "Ramadan ${ramadan.year} timetable"), width / 2f, 100f, 60f, white, bold, Paint.Align.CENTER)
        text(prefs.placeLabel, width / 2f, 175f, 44f, gold, regular, Paint.Align.CENTER)

        val cols = listOf(1030f, 930f, 490f, 330f, 150f)
        val aligns = listOf(Paint.Align.RIGHT, Paint.Align.RIGHT, Paint.Align.CENTER, Paint.Align.CENTER, Paint.Align.CENTER)
        listOf(tr("رمضان", "Ramadan", "Ramadan"), "", tr("الإمساك", "Imsak", "Imsak"), tr("الفجر", "Fajr", "Fajr"), tr("الإفطار", "Iftar", "Iftar")).forEachIndexed { i, s ->
            text(s, cols[i], 270f, 32f, ink, bold, aligns[i])
        }
        for (i in 0 until ramadan.length) {
            val date = ramadan.start.plusDays(i.toLong())
            val t = prefs.times(date)
            val y = top + i * row
            if (i % 2 == 0) {
                p.color = 0xFFEEF2F7.toInt()
                c.drawRect(30f, y.toFloat(), width - 30f, (y + row).toFloat(), p)
            }
            val cells = listOf(
                "${i + 1}", "${date.dayName()} ${date.shortText()}",
                hhmm(t.imsak), hhmm(t[Prayer.FAJR]), hhmm(t.maghrib),
            )
            cells.forEachIndexed { k, s ->
                text(s, cols[k], y + 36f, 32f, ink, if (k == 2 || k == 4) bold else regular, aligns[k])
            }
        }
        text(
            tr("بداية الشهر ونهايته تثبتان برؤية الهلال · BeziouSoft", "Début et fin du mois selon l'observation du croissant · BeziouSoft", "The month starts and ends with the crescent sighting · BeziouSoft"),
            width / 2f, height - 45f, 28f, 0xFF5B6B80.toInt(), regular, Paint.Align.CENTER,
        )

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "imsakiya-${prefs.wilayaId}-${prefs.communeCode}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shareFile(context, file, "image/png", tr("مشاركة الإمساكية", "Partager le calendrier", "Share the timetable"))
    }
}
