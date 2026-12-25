package dz.beziousoft.mawaqit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

/** خلفيات الرأس والويدجت والمعايدة: صورة المسجد، ورسوم أصلية لـBeziouSoft، وصورة من هاتف المستخدم. */
object Backgrounds {
    const val OWN = "own"

    /** veil: شدة الطبقة الداكنة فوق الصورة ليبقى النص الأبيض واضحًا. top: موضع القص عموديًا، 0 أعلى و1 أسفل. */
    class Item(val id: String, val res: Int, val veil: Float, val top: Float)

    val ALL = listOf(
        Item("mosque", R.drawable.mosque, 0.40f, 0.2f),
        Item("night", R.drawable.bg_night, 0.22f, 0.5f),
        Item("dunes", R.drawable.bg_dunes, 0.34f, 0.5f),
        Item("dawn", R.drawable.bg_dawn, 0.42f, 0.7f),
        Item("green", R.drawable.bg_green, 0.50f, 0.5f),
        Item("zellige", R.drawable.bg_zellige, 0.70f, 0.5f),
    )
    private val own = Item(OWN, 0, 0.55f, 0.5f)

    private var cache: Pair<String, Bitmap>? = null

    fun name(id: String): String = when (id) {
        "mosque" -> tr("المسجد", "Mosquée", "Mosque")
        "night" -> tr("ليلة مقمرة", "Nuit", "Night")
        "dunes" -> tr("الصحراء", "Sahara", "Sahara")
        "dawn" -> tr("الفجر", "Aube", "Dawn")
        "green" -> tr("زخرفة", "Ornement", "Ornament")
        "zellige" -> tr("زليج", "Zellige", "Zellige")
        else -> tr("صورتي", "Ma photo", "My photo")
    }

    private fun file(context: Context) = File(context.filesDir, "background.jpg")
    fun hasOwn(context: Context) = file(context).exists()

    fun item(context: Context, id: String): Item =
        if (id == OWN && hasOwn(context)) own else ALL.firstOrNull { it.id == id } ?: ALL[0]

    @Synchronized
    fun bitmap(context: Context, id: String): Bitmap {
        val item = item(context, id)
        val f = file(context)
        val key = if (item.id == OWN) "$OWN${f.lastModified()}" else item.id
        cache?.let { if (it.first == key) return it.second }
        val b = (if (item.id == OWN) BitmapFactory.decodeFile(f.path) else null)
            ?: BitmapFactory.decodeResource(context.resources, if (item.res != 0) item.res else R.drawable.mosque)
        cache = key to b
        return b
    }

    /** ينسخ صورة المستخدم مصغّرة إلى داخل التطبيق. يعيد false إن تعذّرت قراءتها. */
    fun import(context: Context, uri: Uri): Boolean = try {
        fun open() = context.contentResolver.openInputStream(uri) ?: throw java.io.IOException()
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(size.outWidth, size.outHeight) / inSampleSize > 3000) inSampleSize *= 2
        }
        val raw = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw java.io.IOException()
        val turn = when (
            open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val k = minOf(1f, 1400f / maxOf(raw.width, raw.height))
        val m = Matrix().apply {
            postScale(k, k)
            postRotate(turn)
        }
        val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        file(context).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        cache = null
        true
    } catch (e: Exception) {
        false
    } catch (e: OutOfMemoryError) {
        false
    }

    /** مصفوفة تملأ مساحة w×h من الصورة دون تشويه. */
    fun cover(b: Bitmap, item: Item, w: Int, h: Int): Matrix {
        val k = maxOf(w / b.width.toFloat(), h / b.height.toFloat())
        return Matrix().apply {
            setScale(k, k)
            postTranslate((w - b.width * k) / 2, (h - b.height * k) * item.top)
        }
    }
}
