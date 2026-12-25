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
        WilayaScreen(prefs, title = if (picking == 1) tr("من أين تنطلق؟", "D'où partez-vous ?", "Where are you leaving from?") else tr("إلى أين تسافر؟", "Où allez-vous ?", "Where are you going?"), onClose = { picking = 0 }) {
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
        TitleBar(tr("إفطار المسافر", "Iftar en voyage", "Traveller's iftar"))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = { picking = 1 }, modifier = Modifier.fillMaxWidth()) { Text(tr("من: ${label(from)}", "De : ${label(from)}", "From: ${label(from)}")) }
            OutlinedButton(onClick = { picking = 2 }, modifier = Modifier.fillMaxWidth()) {
                Text(if (to == null) tr("إلى: اختر الوجهة", "À : choisir la destination", "To: choose a destination") else tr("إلى: ${label(to)}", "À : ${label(to)}", "To: ${label(to)}"))
            }
            SettingRow(tr("اليوم", "Jour", "Day")) {
                Stepper(date.shortText(), { day > 0 }, { day < lastDay }) { day += it }
            }
            SettingRow(tr("ساعة الانطلاق", "Heure de départ", "Departure hour")) {
                Stepper("${depart / 60}", { depart >= 60 }, { depart < 23 * 60 }) { depart += it * 60 }
            }
            SettingRow(tr("دقائق الانطلاق", "Minutes de départ", "Departure minutes")) {
                Stepper("${depart % 60}", { depart % 60 > 0 }, { depart % 60 < 45 }) { depart += it * 15 }
            }
            SettingRow(tr("مدة الطريق", "Durée du trajet", "Travel time")) {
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
                        Trip.Where.AT_START -> tr("تفطر قبل الانطلاق", "Iftar avant le départ", "Iftar before you leave")
                        Trip.Where.ON_ROAD -> tr("تفطر في الطريق", "Iftar en route", "Iftar on the road")
                        Trip.Where.AT_END -> tr("تصل قبل الإفطار", "Vous arrivez avant l'iftar", "You arrive before iftar")
                    }
                    val detail = when (r.where) {
                        Trip.Where.AT_START -> tr("في ${r.near.label}", "À ${r.near.label}", "In ${r.near.label}")
                        Trip.Where.ON_ROAD -> tr("قرب ${label(r.near)}، بعد ${span(r.elapsed)} من السير", "Près de ${label(r.near)}, après ${span(r.elapsed)} de route", "Near ${label(r.near)}, after ${span(r.elapsed)} of travel")
                        Trip.Where.AT_END -> tr("تفطر في ${r.near.label}", "Iftar à ${r.near.label}", "Iftar in ${r.near.label}")
                    }
                    Text(title, color = scheme.onSecondaryContainer, style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (r.where == Trip.Where.ON_ROAD) tr("نحو ", "Vers ", "About ") else "") + hhmm(r.minute),
                        color = scheme.onSecondaryContainer, style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(detail, color = scheme.onSecondaryContainer, style = MaterialTheme.typography.bodyLarge)
                    val a = remember(from, date) { seatIftar(from, date, offsets) }
                    val b = remember(to, date) { seatIftar(to, date, offsets) }
                    Text(
                        tr("للمقارنة: ${from.label} ${hhmm(a)}، ${to.label} ${hhmm(b)}", "À titre de comparaison : ${from.label} ${hhmm(a)}, ${to.label} ${hhmm(b)}", "For comparison: ${from.label} ${hhmm(a)}, ${to.label} ${hhmm(b)}"),
                        Modifier.padding(top = 8.dp), color = scheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(
                tr("تقدير على خط مستقيم بين البلديتين وبسير منتظم، والمدة المقترحة تقريبية فعدّلها حسب طريقك. ", "Estimation en ligne droite et à vitesse constante. La durée proposée est approximative : adaptez-la à votre trajet. ", "Estimate based on a straight line at constant speed. The suggested duration is approximate, so adjust it to your route. ") +
                    tr("المعتبر هو غروب الشمس في المكان الذي أنت فيه، فتأكد من مواقيت أقرب بلدية أو من أذانها. حضّر تمرًا وماءً، ولا تسرع لتدرك الإفطار.", "Ce qui compte est le coucher du soleil là où vous êtes : vérifiez l'horaire ou l'adhan de la commune la plus proche. Prévoyez des dattes et de l'eau, et ne roulez pas plus vite pour l'iftar.", "What counts is sunset where you are, so check the times or the adhan of the nearest commune. Keep dates and water with you, and do not speed to make it for iftar."),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onClose) { Text(tr("رجوع", "Retour", "Back")) }
        }
    }
}

private fun seatIftar(c: Commune, date: LocalDate, offsets: List<Int>): Int =
    PrayerCalculator.compute(date, Wilaya(0, "", "", c.lat, c.lon), offsets).maghrib

private fun span(m: Int): String = tr("${m / 60} سا ${m % 60} د", "${m / 60} h ${m % 60} min", "${m / 60} h ${m % 60} min")

private fun label(c: Commune): String {
    val w = WILAYAS.first { it.id == c.wilayaId }.label
    return if (c.isSeat) c.label else "${c.label} ($w)"
}
