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
    Fold("اتجاه القبلة") { Show(prefs, "qibla", changed) }
    Fold("تنبيه قبل الأذان") {
        for (p in Extras.FIVE) Minutes(p.ar, prefs.soon(p), 0..30) {
            prefs.setSoon(p, it)
            changed()
        }
    }
    Fold("الأذكار والتسبيح") {
        Show(prefs, "adhkar", changed)
        Minutes("تذكير الصباح بعد الفجر", prefs.dhikrAlert(true), 0..60) {
            prefs.setDhikrAlert(true, it)
            changed()
        }
        Minutes("تذكير المساء بعد العصر", prefs.dhikrAlert(false), 0..60) {
            prefs.setDhikrAlert(false, it)
            changed()
        }
    }
    Fold("وقت الإقامة") {
        Show(prefs, "iqama", changed, "العدّ التنازلي للإقامة")
        for (p in Extras.FIVE) Minutes(p.ar, prefs.iqama(p), 5..45) {
            prefs.setIqama(p, it)
            changed()
        }
        Note("الدقائق بين الأذان والإقامة في مسجدك. يبدأ الصامت مع الإقامة.")
    }
    Fold("الصامت وقت الصلاة") {
        Note(
            "يعمل دائمًا: يتحول الهاتف إلى الاهتزاز من الإقامة ربع ساعة، ويوم الجمعة ساعة من بعد الأذان بخمس دقائق، ثم يعود الرنين وحده. " +
                "تبقى المكالمات تهتز، ويبقى المنبّه مسموعًا. إن انتظرت مكالمة مهمة، أعد الرنين بزر الصوت ولن يُسكته التطبيق حتى الصلاة التالية.",
        )
    }
    Fold("منبّه السحور") {
        Minutes("قبل الإمساك", prefs.suhoor, 0..120) {
            prefs.suhoor = it
            changed()
        }
        Note("في رمضان فقط. يرن بنغمة منبّه الهاتف ولو كان صامتًا، حتى توقفه أو تمر ثلاث دقائق.")
    }
    Fold("الضحى والثلث الأخير") {
        Show(prefs, "night", changed, "عرض الوقتين مع المواقيت")
        var alert by remember { mutableStateOf(prefs.qiyamAlert) }
        SettingRow("تنبيه عند الثلث الأخير") {
            Switch(checked = alert, onCheckedChange = {
                alert = it
                prefs.qiyamAlert = it
                changed()
            })
        }
    }
    Fold("قضاء الصيام") { Show(prefs, "fasts", changed) }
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
            Text(if (open) "إغلاق" else "ضبط", color = scheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (open) Column(Modifier.padding(start = 8.dp, bottom = 12.dp)) { content() }
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

@Composable
private fun Show(prefs: Prefs, key: String, changed: () -> Unit, label: String = "إظهارها في التطبيق") {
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
        Stepper(if (v == 0) "بلا" else "$v د", { v > range.first }, { v < range.last }) {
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
