package dz.beziousoft.mawaqit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun TripScreen(prefs: Prefs, onClose: () -> Unit) {
    val context = LocalContext.current
    val communes = remember { Communes.all(context) }
    val home = remember {
        communes.first { if (prefs.communeCode == 0) it.wilayaId == prefs.wilayaId && it.isSeat else it.code == prefs.communeCode }
    }
    var fromCode by rememberSaveable { mutableIntStateOf(home.code) }
    var toCode by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableIntStateOf(0) } // 1 = الانطلاق، 2 = الوصول
    if (picking != 0) {
        WilayaScreen(prefs, title = if (picking == 1) "من أين تنطلق؟" else "إلى أين تسافر؟", onClose = { picking = 0 }) {
            if (picking == 1) fromCode = it.code else toCode = it.code
            picking = 0
        }
        return
    }
    BackHandler { onClose() }

    val today = LocalDate.now(ALGIERS)
    val ramadan = remember(today) { prefs.ramadan(today) }
    val first = if (today in ramadan) today else ramadan.start
    val from = communes.first { it.code == fromCode }
    val to = communes.firstOrNull { it.code == toCode }
    var day by rememberSaveable { mutableIntStateOf(0) }
    var depart by rememberSaveable { mutableIntStateOf(15 * 60) }
    var duration by rememberSaveable(fromCode, toCode) {
        mutableIntStateOf(if (to == null) 60 else Trip.suggestedDuration(from, to))
    }
    val date = first.plusDays(day.toLong())
    val lastDay = (ramadan.end.toEpochDay() - first.toEpochDay()).toInt()
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().background(scheme.background)) {
        TitleBar("إفطار المسافر")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = { picking = 1 }, modifier = Modifier.fillMaxWidth()) { Text("من: ${label(from)}") }
            OutlinedButton(onClick = { picking = 2 }, modifier = Modifier.fillMaxWidth()) {
                Text(if (to == null) "إلى: اختر الوجهة" else "إلى: ${label(to)}")
            }
            SettingRow("اليوم") {
                Stepper(date.shortAr(), { day > 0 }, { day < lastDay }) { day += it }
            }
            SettingRow("ساعة الانطلاق") {
                Stepper("${depart / 60}", { depart >= 60 }, { depart < 23 * 60 }) { depart += it * 60 }
            }
            SettingRow("دقائق الانطلاق") {
                Stepper("${depart % 60}", { depart % 60 > 0 }, { depart % 60 < 45 }) { depart += it * 15 }
            }
            SettingRow("مدة الطريق") {
                Stepper(span(duration), { duration > 15 }, { duration < 36 * 60 }) { duration += it * 15 }
            }

            if (to != null && to != from) {
                val offsets = Prayer.entries.map { prefs.offset(it) }
                val r = remember(from, to, date, depart, duration) {
                    Trip.iftar(from, to, date, depart, duration, communes, offsets)
                }
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(20.dp))
                        .background(scheme.secondaryContainer).padding(18.dp),
                ) {
                    val title = when (r.where) {
                        Trip.Where.AT_START -> "تفطر قبل الانطلاق"
                        Trip.Where.ON_ROAD -> "تفطر في الطريق"
                        Trip.Where.AT_END -> "تصل قبل الإفطار"
                    }
                    val detail = when (r.where) {
                        Trip.Where.AT_START -> "في ${r.near.ar}"
                        Trip.Where.ON_ROAD -> "قرب ${label(r.near)}، بعد ${span(r.elapsed)} من السير"
                        Trip.Where.AT_END -> "تفطر في ${r.near.ar}"
                    }
                    Text(title, color = scheme.onSecondaryContainer, style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (r.where == Trip.Where.ON_ROAD) "نحو " else "") + hhmm(r.minute),
                        color = scheme.onSecondaryContainer, style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(detail, color = scheme.onSecondaryContainer, style = MaterialTheme.typography.bodyLarge)
                    val a = remember(from, date) { seatIftar(from, date, offsets) }
                    val b = remember(to, date) { seatIftar(to, date, offsets) }
                    Text(
                        "للمقارنة: ${from.ar} ${hhmm(a)}، ${to.ar} ${hhmm(b)}",
                        Modifier.padding(top = 8.dp), color = scheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(
                "تقدير على خط مستقيم بين البلديتين وبسير منتظم، والمدة المقترحة تقريبية فعدّلها حسب طريقك. " +
                    "المعتبر هو غروب الشمس في المكان الذي أنت فيه، فتأكد من مواقيت أقرب بلدية أو من أذانها. حضّر تمرًا وماءً، ولا تسرع لتدرك الإفطار.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onClose) { Text("رجوع") }
        }
    }
}

private fun seatIftar(c: Commune, date: LocalDate, offsets: List<Int>): Int =
    PrayerCalculator.compute(date, Wilaya(0, "", "", c.lat, c.lon), offsets).maghrib

private fun span(m: Int): String = "${m / 60} سا ${m % 60} د"

private fun label(c: Commune): String {
    val w = WILAYAS.first { it.id == c.wilayaId }.ar
    return if (c.isSeat) c.ar else "${c.ar} ($w)"
}
