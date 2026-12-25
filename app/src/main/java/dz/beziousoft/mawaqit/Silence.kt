package dz.beziousoft.mawaqit

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.core.app.NotificationCompat
import java.time.Instant

/**
 * يحوّل الهاتف إلى الاهتزاز وقت الصلاة ثم يعيد الرنين وحده.
 * لا يمسّ هاتفًا كان صامتًا أصلًا، ولا يعيد الإسكات إن أعاد المستخدم الرنين بنفسه.
 */
object Silence {
    private const val ID = 6
    private const val LONGEST = 2 * 60 * 60_000L

    fun begin(context: Context, prefs: Prefs, until: Long, prayer: String) {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        prefs.silentUntil = until
        set(audio, AudioManager.RINGER_MODE_VIBRATE)
        if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            // أندرويد 17 فما فوق يمنع تغيير الرنين والتطبيق مغلق
            prefs.silentUntil = 0
            notify(context, "وقت صلاة $prayer", "ضع هاتفك على الصامت", until)
            return
        }
        val z = Instant.ofEpochMilli(until).atZone(ALGIERS)
        notify(context, "الهاتف على الاهتزاز وقت صلاة $prayer", "يعود الرنين وحده ${hhmm(z.hour * 60 + z.minute)}", until)
    }

    /** يعيد الرنين إن انتهى الوقت، ولو أُعيد تشغيل الهاتف في أثنائه أو تغيّرت ساعته. */
    fun check(context: Context, prefs: Prefs, now: Long) {
        val until = prefs.silentUntil
        if (until == 0L || (now < until && until - now < LONGEST)) return
        prefs.silentUntil = 0
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
            set(audio, AudioManager.RINGER_MODE_NORMAL)
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                Alarms.show(context, "أعد رنين الهاتف", "انتهى وقت الصلاة ولم يسمح الهاتف بإعادة الرنين")
            }
        }
        context.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    private fun set(audio: AudioManager, mode: Int) {
        try {
            audio.ringerMode = mode
        } catch (e: SecurityException) {
            // وضع «عدم الإزعاج» مفعّل: يبقى الهاتف كما هو
        }
    }

    private fun notify(context: Context, title: String, text: String, until: Long) {
        if (!Alarms.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("silence", "الصامت وقت الصلاة", NotificationManager.IMPORTANCE_LOW),
        )
        nm.notify(
            ID,
            NotificationCompat.Builder(context, "silence")
                .setSmallIcon(R.drawable.ic_moon)
                .setContentTitle(title)
                .setContentText(text)
                .setTimeoutAfter(maxOf(1L, until - System.currentTimeMillis()))
                .build(),
        )
    }
}
