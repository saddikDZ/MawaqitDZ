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
            notify(context, tr("وقت صلاة $prayer", "Prière en cours : $prayer", "Prayer time: $prayer"), tr("ضع هاتفك على الصامت", "Mettez votre téléphone en silencieux", "Please silence your phone"), until)
            return
        }
        val z = Instant.ofEpochMilli(until).atZone(ALGIERS)
        notify(context, tr("الهاتف على الاهتزاز وقت صلاة $prayer", "Vibreur pendant la prière ($prayer)", "On vibrate during $prayer"), tr("يعود الرنين وحده ${hhmm(z.hour * 60 + z.minute)}", "La sonnerie revient seule à ${hhmm(z.hour * 60 + z.minute)}", "The ringer returns on its own at ${hhmm(z.hour * 60 + z.minute)}"), until)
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
                Alarms.show(context, tr("أعد رنين الهاتف", "Remettez la sonnerie", "Turn the ringer back on"), tr("انتهى وقت الصلاة ولم يسمح الهاتف بإعادة الرنين", "La prière est finie, mais le téléphone n'a pas laissé rétablir la sonnerie", "Prayer time is over, but the phone did not allow the ringer to be restored"))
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
            NotificationChannel("silence", tr("الصامت وقت الصلاة", "Silencieux pendant la prière", "Silent during prayer"), NotificationManager.IMPORTANCE_LOW),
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
