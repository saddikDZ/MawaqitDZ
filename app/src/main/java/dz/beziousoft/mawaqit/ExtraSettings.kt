package dz.beziousoft.mawaqit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** إعدادات الإضافات: كل واحدة في مجموعة تُفتح بالضغط. الصامت وقت الصلاة ليس له زر إيقاف، بقرار صاحب التطبيق. */
@Composable
fun ExtraSettings(prefs: Prefs, changed: () -> Unit) {
    Fold(tr("اتجاه القبلة", "Direction de la qibla", "Qibla direction")) { Show(prefs, "qibla", changed) }
    Fold(tr("تنبيه قبل الأذان", "Alerte avant l'adhan", "Alert before adhan")) {
        for (p in Extras.FIVE) Minutes(p.label, prefs.soon(p), 0..30) {
            prefs.setSoon(p, it)
            changed()
        }
    }
    Fold(tr("الأذكار والتسبيح", "Adhkar et tasbih", "Adhkar and tasbih")) {
        Show(prefs, "adhkar", changed)
        Minutes(tr("تذكير الصباح بعد الفجر", "Rappel du matin, après Fajr", "Morning reminder, after Fajr"), prefs.dhikrAlert(true), 0..60) {
            prefs.setDhikrAlert(true, it)
            changed()
        }
        Minutes(tr("تذكير المساء بعد العصر", "Rappel du soir, après Asr", "Evening reminder, after Asr"), prefs.dhikrAlert(false), 0..60) {
            prefs.setDhikrAlert(false, it)
            changed()
        }
    }
    Fold(tr("وقت الإقامة", "Heure de l'iqama", "Iqama time")) {
        Show(prefs, "iqama", changed, tr("العدّ التنازلي للإقامة", "Compte à rebours de l'iqama", "Iqama countdown"))
        for (p in Extras.FIVE) Minutes(p.label, prefs.iqama(p), 5..45) {
            prefs.setIqama(p, it)
            changed()
        }
        Note(tr("الدقائق بين الأذان والإقامة في مسجدك. يبدأ الصامت مع الإقامة.", "Minutes entre l'adhan et l'iqama dans votre mosquée. Le mode silencieux commence avec l'iqama.", "Minutes between adhan and iqama at your mosque. Silent mode starts with the iqama."))
    }
    Fold(tr("الصامت وقت الصلاة", "Silencieux pendant la prière", "Silent during prayer")) {
        Note(
            tr("يعمل دائمًا: يتحول الهاتف إلى الاهتزاز من الإقامة ربع ساعة، ويوم الجمعة ساعة من بعد الأذان بخمس دقائق، ثم يعود الرنين وحده. ", "Toujours actif : le téléphone passe en vibreur pendant un quart d'heure dès l'iqama, et le vendredi pendant une heure, cinq minutes après l'adhan. La sonnerie revient ensuite d'elle-même. ", "Always on: the phone switches to vibrate for 15 minutes from the iqama, and on Fridays for one hour starting five minutes after the adhan. The ringer then comes back on its own. ") +
                tr("تبقى المكالمات تهتز، ويبقى المنبّه مسموعًا. إن انتظرت مكالمة مهمة، أعد الرنين بزر الصوت ولن يُسكته التطبيق حتى الصلاة التالية.", "Les appels vibrent et le réveil reste audible. Si vous attendez un appel important, remettez la sonnerie avec le bouton de volume : l'application n'y touchera plus jusqu'à la prière suivante.", "Calls still vibrate and alarms still sound. If you are expecting an important call, turn the ringer back on with the volume button; the app will leave it alone until the next prayer."),
        )
    }
    Fold(tr("منبّه السحور", "Réveil du s'hour", "Suhoor alarm")) {
        Minutes(tr("قبل الإمساك", "Avant l'imsak", "Before imsak"), prefs.suhoor, 0..120) {
            prefs.suhoor = it
            changed()
        }
        Note(tr("في رمضان فقط. يرن بنغمة منبّه الهاتف ولو كان صامتًا، حتى توقفه أو تمر ثلاث دقائق.", "Pendant le Ramadan seulement. Il sonne même si le téléphone est en silencieux, jusqu'à ce que vous l'arrêtiez ou pendant trois minutes.", "During Ramadan only. It rings even if the phone is silent, until you stop it or for three minutes."))
    }
    Fold(tr("الضحى والثلث الأخير", "Doha et dernier tiers de la nuit", "Duha and last third of the night")) {
        Show(prefs, "night", changed, tr("عرض الوقتين مع المواقيت", "Afficher ces heures", "Show these times"))
        var alert by remember { mutableStateOf(prefs.qiyamAlert) }
        SettingRow(tr("تنبيه عند الثلث الأخير", "Alerte au dernier tiers", "Alert at the last third")) {
            Switch(checked = alert, onCheckedChange = {
                alert = it
                prefs.qiyamAlert = it
                changed()
            })
        }
    }
    Fold(tr("معايدة العيد", "Vœux de l'Aïd", "Eid greeting")) {
        Show(prefs, "eid", changed)
        var alert by remember { mutableStateOf(prefs.eidAlert) }
        SettingRow(tr("تذكير ليلة العيد", "Rappel la veille de l'Aïd", "Reminder on the eve of Eid")) {
            Switch(checked = alert, onCheckedChange = {
                alert = it
                prefs.eidAlert = it
                changed()
            })
        }
    }
    Fold(tr("قضاء الصيام", "Jeûnes à rattraper", "Fasts to make up")) { Show(prefs, "fasts", changed) }
}

@Composable
private fun Fold(title: String, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, Modifier.weight(1f), color = scheme.onBackground, style = MaterialTheme.typography.titleMedium)
            Text(if (open) tr("إغلاق", "Fermer", "Close") else tr("ضبط", "Régler", "Set up"), color = scheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (open) Column(Modifier.padding(start = 8.dp, bottom = 12.dp)) { content() }
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

@Composable
private fun Show(prefs: Prefs, key: String, changed: () -> Unit, label: String = tr("إظهارها في التطبيق", "Afficher dans l'application", "Show in the app")) {
    var on by remember { mutableStateOf(prefs.shows(key)) }
    SettingRow(label) {
        Switch(checked = on, onCheckedChange = {
            on = it
            prefs.setShows(key, it)
            changed()
        })
    }
}

/** خطوة 5 دقائق. الصفر يعني بلا تنبيه. */
@Composable
private fun Minutes(label: String, value: Int, range: IntRange, save: (Int) -> Unit) {
    var v by remember { mutableIntStateOf(value) }
    SettingRow(label) {
        Stepper(if (v == 0) tr("بلا", "Non", "Off") else tr("$v د", "$v min", "$v min"), { v > range.first }, { v < range.last }) {
            v = (v + it * 5).coerceIn(range)
            save(v)
        }
    }
}

@Composable
private fun Note(text: String) = Text(
    text, Modifier.padding(vertical = 4.dp),
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
)
