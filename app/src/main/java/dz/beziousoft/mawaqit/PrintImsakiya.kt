package dz.beziousoft.mawaqit

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File

object PrintImsakiya {
    private fun create(context: Context, prefs: Prefs, ramadan: Ramadan, institution: String): File {
        val days = List(ramadan.length) { prefs.times(ramadan.start.plusDays(it.toLong())) }
        val bold = ResourcesCompat.getFont(context, R.font.plex_bold) ?: Typeface.DEFAULT_BOLD
        val medium = ResourcesCompat.getFont(context, R.font.plex_medium) ?: Typeface.DEFAULT
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PrintLayout.WIDTH, PrintLayout.HEIGHT, 1).create())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (item in PrintLayout.build(ramadan, prefs.placeLabel, institution, days)) {
            when (item) {
                is PrintLayout.Box -> {
                    p.color = (if (item.dark) 0xFFD5DCE4 else 0xFFF1F4F7).toInt()
                    page.canvas.drawRect(item.x, item.y, item.x + item.w, item.y + item.h, p)
                }
                is PrintLayout.Text -> {
                    p.color = (if (item.gray) 0xFF55667B else 0xFF000000).toInt()
                    p.textSize = item.size
                    p.typeface = if (item.bold) bold else medium
                    p.textAlign = if (item.align == PrintLayout.Align.RIGHT) Paint.Align.RIGHT else Paint.Align.CENTER
                    page.canvas.drawText(item.s, item.x, item.y, p)
                }
            }
        }
        doc.finishPage(page)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "imsakiya-${ramadan.year}-${prefs.wilayaId}-${prefs.communeCode}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun share(context: Context, prefs: Prefs, ramadan: Ramadan, institution: String) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.files", create(context, prefs, ramadan, institution),
        )
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("", uri)
        context.startActivity(Intent.createChooser(send, "مشاركة الإمساكية"))
    }

    fun print(context: Context, prefs: Prefs, ramadan: Ramadan, institution: String) {
        val file = create(context, prefs, ramadan, institution)
        val attributes = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
        context.getSystemService(PrintManager::class.java).print("إمساكية رمضان", FileAdapter(file), attributes)
    }

    private class FileAdapter(private val file: File) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?, cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback, extras: Bundle?,
        ) {
            val info = PrintDocumentInfo.Builder(file.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build()
            callback.onLayoutFinished(info, oldAttributes != newAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>?, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(destination).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: java.io.IOException) {
                callback.onWriteFailed(e.message)
            }
        }
    }
}
