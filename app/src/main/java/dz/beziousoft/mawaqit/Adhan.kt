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
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.File

/** ملفا الأذان اللذان يختارهما المستخدم من هاتفه: أذان عام وأذان خاص بالفجر. */
object Adhan {
    private const val MAX_BYTES = 20L * 1024 * 1024

    private fun file(context: Context, fajr: Boolean) =
        File(context.filesDir, if (fajr) "adhan_fajr" else "adhan")

    fun has(context: Context, fajr: Boolean): Boolean = file(context, fajr).exists()

    fun delete(context: Context, fajr: Boolean) {
        file(context, fajr).delete()
    }

    /** أذان الفجر إن وُجد وإلا الأذان العام؛ null = لا يوجد ملف. */
    fun source(context: Context, fajr: Boolean): Uri? = when {
        fajr && has(context, true) -> Uri.fromFile(file(context, true))
        has(context, false) -> Uri.fromFile(file(context, false))
        else -> null
    }

    /** ينسخ الملف إلى داخل التطبيق. يعيد اسمه، أو null إن لم يكن ملفًا صوتيًا صالحًا. */
    fun import(context: Context, uri: Uri, fajr: Boolean): String? {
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
                        if (total > MAX_BYTES) return null
                        output.write(buffer, 0, n)
                    }
                }
            } ?: return null
            if (!isAudio(tmp)) return null
            tmp.copyTo(file(context, fajr), overwrite = true)
            return displayName(context, uri)
        } catch (e: Exception) {
            return null
        } finally {
            tmp.delete()
        }
    }

    private fun isAudio(f: File): Boolean {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
        } catch (e: RuntimeException) {
            false
        } finally {
            r.release()
        }
    }

    private fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { return it }
        }
        return "ملف صوتي"
    }
}

/** يشغّل الأذان كاملًا مع إشعار فيه زر إيقاف. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent.getStringExtra("title").orEmpty()
        val text = intent.getStringExtra("text").orEmpty()
        ServiceCompat.startForeground(
            this, ID, notification(title, text, true), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        release()
        if (!play(intent.getBooleanExtra("fajr", false), title, text)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            Alarms.show(this, title, text)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun play(fajr: Boolean, title: String, text: String): Boolean {
        val source = Adhan.source(this, fajr) ?: return false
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
            p.prepare()
            p.start()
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
        val channel = NotificationChannel("adhan", "الأذان", NotificationManager.IMPORTANCE_HIGH)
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
                .addAction(R.drawable.ic_moon, "إيقاف الأذان", stop)
        }
        return b.build()
    }

    companion object {
        private const val STOP = "stop"
        private const val ID = 2

        /** يعيد false إن وجب الاكتفاء بالإشعار العادي (لا ملف، هاتف صامت، إذن ناقص). */
        fun start(context: Context, fajr: Boolean, title: String, text: String, preview: Boolean = false): Boolean {
            if (Adhan.source(context, fajr) == null || !Alarms.canNotify(context)) return false
            val audio = context.getSystemService(AudioManager::class.java)
            if (!preview && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
            val intent = Intent(context, AdhanService::class.java)
                .putExtra("fajr", fajr).putExtra("title", title).putExtra("text", text)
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
