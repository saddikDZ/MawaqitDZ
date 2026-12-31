package dz.beziousoft.mawaqit

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.File

/** مكتبة الأذان: تسجيلات مرفقة برخص مفتوحة (AUDIO_LICENSES.md)، وملفات يضيفها المستخدم من هاتفه. */
object Adhan {
    private const val MAX_BYTES = 20L * 1024 * 1024

    /** نغمة منبّه الهاتف، لمنبّه السحور. */
    const val ALARM = "alarm"

    const val DEFAULT_MAIN = "raw:khalaf_1"
    const val DEFAULT_FAJR = "raw:khalaf_fajr"

    private class BuiltIn(private val ar: String, private val latin: String, val res: Int) {
        val name: String get() = if (Lang.rtl) ar else latin
    }

    private val BUILT_IN = linkedMapOf(
        DEFAULT_MAIN to BuiltIn("أحمد خلف 1", "Ahmed Khalaf 1", R.raw.khalaf_1),
        "raw:khalaf_2" to BuiltIn("أحمد خلف 2", "Ahmed Khalaf 2", R.raw.khalaf_2),
        "raw:azeez" to BuiltIn("عاقب عزيز", "Aaqib Azeez", R.raw.azeez),
        "raw:adam" to BuiltIn("أذان (تسجيل آدم)", "Adam", R.raw.adam),
        "raw:andrewler" to BuiltIn("أذان (تسجيل أندرولر)", "Andrewler", R.raw.andrewler),
        DEFAULT_FAJR to BuiltIn("أحمد خلف (أذان الفجر)", "Ahmed Khalaf (Fajr)", R.raw.khalaf_fajr),
    )

    fun isBuiltIn(id: String): Boolean = id in BUILT_IN
    fun name(prefs: Prefs, id: String): String = BUILT_IN[id]?.name ?: prefs.adhanName(id)

    private fun dir(context: Context) = File(context.filesDir, "adhans").apply { mkdirs() }
    private fun file(context: Context, id: String) = File(dir(context), id)

    fun ids(context: Context): List<String> = BUILT_IN.keys.toList() + dir(context).list().orEmpty().sorted()

    fun uri(context: Context, id: String): Uri? {
        if (id.isEmpty()) return null
        if (id == ALARM) return Settings.System.DEFAULT_ALARM_ALERT_URI
        BUILT_IN[id]?.let { return Uri.parse("android.resource://${context.packageName}/${it.res}") }
        return file(context, id).takeIf { it.exists() }?.let { Uri.fromFile(it) }
    }

    /** المعرّف المستعمل فعلًا: أذان الفجر إن حُدد وإلا الأذان العام؛ فارغ = لا أذان. */
    fun chosen(prefs: Prefs, fajr: Boolean): String =
        if (fajr) prefs.adhanId(true).ifEmpty { prefs.adhanId(false) } else prefs.adhanId(false)

    fun delete(context: Context, prefs: Prefs, id: String) {
        if (isBuiltIn(id)) return
        file(context, id).delete()
        if (prefs.adhanId(false) == id) prefs.setAdhanId(false, DEFAULT_MAIN)
        if (prefs.adhanId(true) == id) prefs.setAdhanId(true, DEFAULT_FAJR)
        prefs.setAdhanName(id, null)
    }

    /** ينسخ الملف إلى المكتبة. يعيد false إن لم يكن ملفًا صوتيًا صالحًا. */
    fun import(context: Context, prefs: Prefs, uri: Uri): Boolean {
        val tmp = File(context.cacheDir, "adhan_import")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return false
                        output.write(buffer, 0, n)
                    }
                }
            } ?: return false
            val (title, artist) = tags(tmp) ?: return false
            var stamp = System.currentTimeMillis()
            while (file(context, "$stamp").exists()) stamp++
            val id = "$stamp"
            tmp.copyTo(file(context, id))
            val name = when {
                artist.isNotEmpty() && "www." !in artist -> artist
                title.isNotEmpty() -> title
                else -> displayName(context, uri)
            }
            prefs.setAdhanName(id, name)
            return true
        } catch (e: Exception) {
            return false
        } finally {
            tmp.delete()
        }
    }

    /** العنوان والمؤذن من بيانات الملف؛ null = ليس ملفًا صوتيًا. */
    private fun tags(f: File): Pair<String, String>? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == null) return null
            fun tag(key: Int) = r.extractMetadata(key).orEmpty().trim()
            tag(MediaMetadataRetriever.METADATA_KEY_TITLE) to tag(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        } catch (e: RuntimeException) {
            null
        } finally {
            r.release()
        }
    }

    private fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { return it }
        }
        return tr("ملف صوتي", "Fichier audio", "Audio file")
    }
}

/** يشغّل الأذان كاملًا مع إشعار فيه زر إيقاف. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var alarm = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent.getStringExtra("title").orEmpty()
        val text = intent.getStringExtra("text").orEmpty()
        alarm = intent.getStringExtra("id") == Adhan.ALARM
        ServiceCompat.startForeground(
            this, ID, notification(title, text, true), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        release()
        if (!play(intent.getStringExtra("id").orEmpty(), title, text)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            Alarms.show(this, title, text)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun play(id: String, title: String, text: String): Boolean {
        val source = Adhan.uri(this, id) ?: return false
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                // مكالمة أو تطبيق آخر أخذ الصوت: يتوقف الأذان ولا يُستأنف
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) finish(title, text)
            }
            .build()
        val granted = getSystemService(AudioManager::class.java).requestAudioFocus(request)
        if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focus = request
        val p = MediaPlayer()
        player = p
        return try {
            p.setAudioAttributes(attributes)
            p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            p.setDataSource(this, source)
            p.setOnCompletionListener { finish(title, text) }
            p.isLooping = alarm
            p.prepare()
            p.start()
            // المنبّه يتكرر حتى يوقفه المستخدم، ثلاث دقائق على الأكثر
            if (alarm) handler.postDelayed({ finish(title, text) }, 3 * 60_000L)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** ينهي الصوت ويُبقي إشعار وقت الصلاة. */
    private fun finish(title: String, text: String) {
        getSystemService(NotificationManager::class.java).notify(ID, notification(title, text, false))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun notification(title: String, text: String, playing: Boolean): android.app.Notification {
        val channel = NotificationChannel("adhan", tr("الأذان", "Adhan", "Adhan"), NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(null, null)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val stop = PendingIntent.getService(
            this, 5, Intent(this, AdhanService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(this, "adhan")
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(!playing)
        if (playing) {
            b.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setDeleteIntent(stop)
                .addAction(R.drawable.ic_moon, if (alarm) tr("إيقاف المنبّه", "Arrêter le réveil", "Stop alarm") else tr("إيقاف الأذان", "Arrêter l'adhan", "Stop adhan"), stop)
        }
        return b.build()
    }

    companion object {
        private const val STOP = "stop"
        private const val ID = 2

        /** force: يعمل ولو كان الهاتف صامتًا (تجربة الصوت أو منبّه السحور). يعيد false إن وجب الاكتفاء بالإشعار العادي (لا ملف، هاتف صامت، إذن ناقص). */
        fun start(context: Context, id: String, title: String, text: String, force: Boolean = false): Boolean {
            if (Adhan.uri(context, id) == null || !Alarms.canNotify(context)) return false
            val audio = context.getSystemService(AudioManager::class.java)
            if (!force && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
            val intent = Intent(context, AdhanService::class.java)
                .putExtra("id", id).putExtra("title", title).putExtra("text", text)
            return try {
                context.startForegroundService(intent)
                true
            } catch (e: IllegalStateException) {
                // أندرويد 12+ يمنع التشغيل من الخلفية دون إذن المنبّه الدقيق
                false
            }
        }
    }
}
