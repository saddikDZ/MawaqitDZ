package dz.beziousoft.mawaqit

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
private fun rememberNow(): ZonedDateTime {
    val now by produceState(ZonedDateTime.now(ALGIERS)) {
        while (true) {
            delay(1000L - System.currentTimeMillis() % 1000L)
            value = ZonedDateTime.now(ALGIERS)
        }
    }
    return now
}

private fun countdown(seconds: Long): String =
    String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)

private fun ZonedDateTime.secondOfDay(): Long = toLocalTime().toSecondOfDay().toLong()

/** ألوان السماء حسب الفترة من اليوم. كلها داكنة بما يكفي للنص الأبيض. */
private fun sky(minute: Int, t: DayTimes): List<Color> = when {
    minute < t[Prayer.FAJR] -> listOf(Color(0xFF0B1725), Color(0xFF1B3354))
    minute < t[Prayer.SUNRISE] -> listOf(Color(0xFF1A2F5A), Color(0xFF8A4B62))
    minute < t[Prayer.ASR] -> listOf(Color(0xFF174A84), Color(0xFF2B6CA8))
    minute < t.maghrib -> listOf(Color(0xFF1F4A78), Color(0xFF8A5A2B))
    minute < t[Prayer.ISHA] -> listOf(Color(0xFF2A2550), Color(0xFF9A4530))
    else -> listOf(Color(0xFF0B1725), Color(0xFF1B3354))
}

/** رأس الشاشة. مع photo تظهر صورة المسجد تحت ألوان السماء، أغمق في الأسفل ليبقى النص واضحًا. */
@Composable
private fun Hero(colors: List<Color>, photo: Pair<Backgrounds.Item, ImageBitmap>? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))) {
        val tint = if (photo != null) {
            val base = lerp(colors.last(), Color(0xFF0B1725), 0.55f)
            listOf(colors.first().copy(alpha = photo.first.veil), base.copy(alpha = maxOf(0.80f, photo.first.veil + 0.15f)))
        } else {
            colors
        }
        if (photo != null) {
            Image(
                photo.second, contentDescription = null, modifier = Modifier.matchParentSize(),
                alignment = BiasAlignment(0f, photo.first.top * 2 - 1), contentScale = ContentScale.Crop,
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(tint))
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun rememberBackground(prefs: Prefs, version: Int): Pair<Backgrounds.Item, ImageBitmap> {
    val context = LocalContext.current
    return remember(version) {
        val id = prefs.background
        Backgrounds.item(context, id) to Backgrounds.bitmap(context, id).asImageBitmap()
    }
}

@Composable
private fun WilayaButton(prefs: Prefs, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(prefs.place.label, color = Color.White, style = MaterialTheme.typography.headlineSmall)
            if (prefs.communeCode != 0) {
                Text(tr("ولاية ${prefs.wilaya.label}", "Wilaya : ${prefs.wilaya.label}", "${prefs.wilaya.label} Province"), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
        TextButton(onClick = onPick) { Text(tr("تغيير المكان", "Changer de lieu", "Change place"), color = Gold) }
    }
}

// ---------------------------------------------------------------- المواقيت

@Composable
fun TodayScreen(prefs: Prefs, version: Int, open: (String) -> Unit, onPick: () -> Unit) {
    val now = rememberNow()
    val today = now.toLocalDate()
    val t = remember(today, version) { prefs.times(today) }
    val tomorrow = remember(today, version) { prefs.times(today.plusDays(1)) }
    val ramadan = remember(today, version) { prefs.ramadan(today) }
    val second = now.secondOfDay()
    val next = Prayer.entries.firstOrNull { it != Prayer.SUNRISE && t[it] * 60L > second }
    val left = if (next != null) t[next] * 60L - second else tomorrow[Prayer.FAJR] * 60L + 86_400L - second
    val shown = next ?: Prayer.FAJR
    val fasting = today in ramadan
    val waiting = if (prefs.shows("iqama")) Extras.waitingIqama(t, second, prefs::iqama) else null

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Hero(sky((second / 60).toInt(), t), photo = rememberBackground(prefs, version)) {
            WilayaButton(prefs, onPick)
            SunArc(t, (second / 60f))
            Text(
                when {
                    waiting != null -> tr("بقي على إقامة ${waiting.label}", "Iqama de ${waiting.label} dans", "${waiting.label} iqama in")
                    fasting && shown == Prayer.MAGHRIB -> tr("بقي على الإفطار", "Iftar dans", "Iftar in")
                    else -> tr("بقي على ${shown.label}", "${shown.label} dans", "${shown.label} in")
                },
                color = Color.White, style = MaterialTheme.typography.titleMedium,
            )
            Text(
                countdown(if (waiting != null) (t[waiting] + prefs.iqama(waiting)) * 60L - second else left),
                color = Color.White, fontSize = 46.sp, lineHeight = 58.sp,
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall,
            )
            Text(today.longText(), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            Text(prefs.hijri(today), color = Color.White, style = MaterialTheme.typography.bodyLarge)
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            val eid = remember(today, version) { Eid.next(today, prefs.hijriShift, prefs.ramadanDays) }
            if (prefs.shows("eid") && eid.near(today)) {
                Button(onClick = { open("G") }, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(tr("أرسل معايدة العيد باسمك", "Envoyer mes vœux de l'Aïd", "Send my Eid greeting"))
                }
            }
            if (fasting) TimeRow(tr("الإمساك", "Imsak", "Imsak"), t.imsak, false)
            for (p in Prayer.entries) {
                val name = if (fasting && p == Prayer.MAGHRIB) tr("المغرب والإفطار", "Maghreb et iftar", "Maghrib and iftar") else p.label
                TimeRow(name, t[p], p == next)
                if (p == Prayer.SUNRISE && prefs.shows("night")) TimeRow(tr("الضحى", "Doha", "Duha"), Extras.duha(t), false)
            }
            if (prefs.shows("night")) TimeRow(tr("الثلث الأخير من الليل", "Dernier tiers de la nuit", "Last third of the night"), Extras.lastThird(t, tomorrow), false)
        }
    }
}

@Composable
private fun TimeRow(name: String, minute: Int, active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) scheme.secondaryContainer else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val weight = if (active) FontWeight.Bold else FontWeight.Medium
        val color = if (active) scheme.onSecondaryContainer else scheme.onSurface
        Text(name, color = color, fontWeight = weight, style = MaterialTheme.typography.titleMedium)
        Text(hhmm(minute), color = color, fontWeight = weight, fontSize = 20.sp, style = MaterialTheme.typography.titleMedium)
    }
}

/** قوس الشمس من الشروق إلى المغرب في اتجاه القراءة؛ تختفي الشمس ليلًا. */
@Composable
private fun SunArc(t: DayTimes, minute: Float) {
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 28.dp)) {
        val pad = 10.dp.toPx()
        val rx = size.width / 2 - pad
        val ry = size.height - 2 * pad
        val cx = size.width / 2
        val cy = size.height - pad
        drawArc(
            color = Color.White.copy(alpha = 0.45f), startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(cx - rx, cy - ry), size = Size(rx * 2, ry * 2), style = Stroke(2.dp.toPx()),
        )
        drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, cy), Offset(size.width, cy), 1.dp.toPx())
        val side = if (Lang.rtl) 1 else -1
        fun point(m: Float): Offset {
            val a = (m - t[Prayer.SUNRISE]) / (t.maghrib - t[Prayer.SUNRISE]) * PI
            return Offset(cx + side * rx * cos(a).toFloat(), cy - ry * sin(a).toFloat())
        }
        for (p in listOf(Prayer.DHUHR, Prayer.ASR)) drawCircle(Color.White, 3.dp.toPx(), point(t[p].toFloat()))
        if (minute >= t[Prayer.SUNRISE] && minute <= t.maghrib) drawCircle(Gold, 9.dp.toPx(), point(minute))
    }
}

// ---------------------------------------------------------------- رمضان

@Composable
fun RamadanScreen(prefs: Prefs, version: Int, onTrip: () -> Unit, onPick: () -> Unit) {
    val context = LocalContext.current
    val now = rememberNow()
    val today = now.toLocalDate()
    val ramadan = remember(today, version) { prefs.ramadan(today) }
    val days = remember(ramadan, version) {
        List(ramadan.length) { prefs.times(ramadan.start.plusDays(it.toLong())) }
    }

    var printing by remember { mutableStateOf(false) }
    if (printing) PrintDialog(prefs, ramadan) { printing = false }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Hero(listOf(Color(0xFF0B1725), Color(0xFF2A2550)), photo = rememberBackground(prefs, version)) {
                WilayaButton(prefs, onPick)
                RamadanCounter(prefs, version, ramadan, now)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { ShareImage.share(context, prefs, ramadan) }) { Text(tr("مشاركة الإمساكية كصورة", "Partager le calendrier en image", "Share the timetable as an image")) }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onTrip, modifier = Modifier.weight(1f)) { Text(tr("إفطار المسافر", "Iftar en voyage", "Traveller's iftar")) }
                OutlinedButton(onClick = { printing = true }, modifier = Modifier.weight(1f)) { Text(tr("ورقة للطباعة", "Feuille à imprimer", "Printable sheet")) }
            }
            Text(
                tr("الإمساك احتياط قبل الفجر بـ${PrayerCalculator.IMSAK_BEFORE_FAJR} دقائق. ", "L'imsak est fixé ${PrayerCalculator.IMSAK_BEFORE_FAJR} minutes avant Fajr, par précaution. ", "Imsak is set ${PrayerCalculator.IMSAK_BEFORE_FAJR} minutes before Fajr, as a precaution. ") +
                    tr("تثبت بداية الشهر برؤية الهلال، ويمكن تعديلها من الإعدادات.", "Le début du mois dépend de l'observation du croissant et se modifie dans les réglages.", "The start of the month depends on the crescent sighting; you can adjust it in the settings."),
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            ImsakiyaRow("", tr("اليوم", "Jour", "Day"), tr("الإمساك", "Imsak", "Imsak"), tr("الفجر", "Fajr", "Fajr"), tr("الإفطار", "Iftar", "Iftar"), header = true, active = false)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        items(days.size) { i ->
            val d = days[i]
            ImsakiyaRow(
                "${i + 1}", "${d.date.dayName()} ${d.date.shortText()}",
                hhmm(d.imsak), hhmm(d[Prayer.FAJR]), hhmm(d.maghrib),
                header = false, active = d.date == today,
            )
        }
    }
}

@Composable
private fun PrintDialog(prefs: Prefs, ramadan: Ramadan, onClose: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("إمساكية للتعليق", "Calendrier à afficher", "Timetable to put up")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("ورقة A4 لـ${prefs.placeLabel}.", "Feuille A4. ${prefs.placeLabel}.", "A4 sheet. ${prefs.placeLabel}."))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(45) }, singleLine = true,
                    label = { Text(tr("اسم المسجد أو المؤسسة (اختياري)", "Nom de la mosquée ou de l'établissement (facultatif)", "Name of the mosque or institution (optional)")) },
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                PrintImsakiya.print(context, prefs, ramadan, name.trim())
                onClose()
            }) { Text(tr("طباعة", "Imprimer", "Print")) }
        },
        dismissButton = {
            TextButton(onClick = {
                PrintImsakiya.share(context, prefs, ramadan, name.trim())
                onClose()
            }) { Text(tr("مشاركة PDF", "Partager le PDF", "Share PDF")) }
        },
    )
}

@Composable
private fun RamadanCounter(prefs: Prefs, version: Int, ramadan: Ramadan, now: ZonedDateTime) {
    val today = now.toLocalDate()
    if (today !in ramadan) {
        val days = ramadan.start.toEpochDay() - today.toEpochDay()
        Text(tr("بقي على رمضان ${ramadan.year}", "Ramadan ${ramadan.year} dans", "Ramadan ${ramadan.year} in"), color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(tr("$days يومًا", "$days jours", "$days days"), color = Color.White, fontSize = 40.sp, lineHeight = 54.sp, style = MaterialTheme.typography.headlineSmall)
        Text(tr("المنتظر: ${ramadan.start.longText()}", "Date prévue : ${ramadan.start.longText()}", "Expected: ${ramadan.start.longText()}"), color = Color.White, style = MaterialTheme.typography.bodyLarge)
        return
    }
    val t = remember(today, version) { prefs.times(today) }
    val tomorrow = remember(today, version) { prefs.times(today.plusDays(1)) }
    val second = now.secondOfDay()
    val (label, left) = when {
        second < t.imsak * 60L -> tr("بقي على الإمساك", "Imsak dans", "Imsak in") to t.imsak * 60L - second
        second < t.maghrib * 60L -> tr("بقي على الإفطار", "Iftar dans", "Iftar in") to t.maghrib * 60L - second
        today == ramadan.end -> tr("تقبل الله صيامكم", "Qu'Allah accepte votre jeûne", "May Allah accept your fasting") to null
        else -> tr("بقي على الإمساك", "Imsak dans", "Imsak in") to tomorrow.imsak * 60L + 86_400L - second
    }
    Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium)
    if (left != null) {
        Text(countdown(left), color = Gold, fontSize = 46.sp, lineHeight = 58.sp, style = MaterialTheme.typography.headlineSmall)
    }
    Text(
        tr("الإمساك ${hhmm(t.imsak)}  ·  الإفطار ${hhmm(t.maghrib)}", "Imsak ${hhmm(t.imsak)}  ·  Iftar ${hhmm(t.maghrib)}", "Imsak ${hhmm(t.imsak)}  ·  Iftar ${hhmm(t.maghrib)}"),
        color = Color.White, style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun ImsakiyaRow(
    n: String, day: String, imsak: String, fajr: String, iftar: String, header: Boolean, active: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (active) scheme.secondaryContainer else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
        val color = if (header) scheme.onSurfaceVariant else scheme.onSurface
        Text(n, Modifier.width(28.dp), color = scheme.onSurfaceVariant, style = style)
        Text(day, Modifier.weight(1.9f), color = color, style = style)
        Text(imsak, Modifier.weight(1f), color = color, style = style, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(fajr, Modifier.weight(1f), color = color, style = style, textAlign = TextAlign.Center)
        Text(iftar, Modifier.weight(1f), color = color, style = style, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

// ---------------------------------------------------------------- اختيار الولاية

private fun normalize(s: String): String =
    java.text.Normalizer.normalize(s.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

/** آخر موقع تقريبي يعرفه الهاتف. لا يغادر الموقع الجهاز. */
private fun lastLocation(context: Context): Location? {
    if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
    val lm = context.getSystemService(LocationManager::class.java)
    return lm.getProviders(true)
        .mapNotNull { provider ->
            try {
                lm.getLastKnownLocation(provider)
            } catch (e: SecurityException) {
                null
            }
        }
        .maxByOrNull { it.time }
}

private fun nearest(l: Location, communes: List<Commune>): Commune = communes.minBy {
    val out = FloatArray(1)
    Location.distanceBetween(l.latitude, l.longitude, it.lat, it.lon, out)
    out[0]
}

/** اختيار الولاية ثم البلدية. البحث يشمل الولايات والبلديات معًا. */
@Composable
fun WilayaScreen(prefs: Prefs, title: String = tr("اختر ولايتك", "Choisissez votre wilaya", "Choose your province"), onClose: () -> Unit, onSelect: (Commune) -> Unit) {
    val context = LocalContext.current
    val communes = remember { Communes.all(context) }
    // الاسم المطبّع يُحسب مرة واحدة ليبقى البحث سريعًا
    val index = remember { communes.map { it to normalize(it.ar) + "|" + normalize(it.fr) } }
    var open by rememberSaveable { mutableIntStateOf(0) } // رقم الولاية المفتوحة؛ 0 = قائمة الولايات
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val locate = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val l = if (granted) lastLocation(context) else null
        when {
            !granted -> message = tr("لم يُمنح إذن الموقع. اختر ولايتك من القائمة.", "Localisation non autorisée. Choisissez votre wilaya dans la liste.", "Location was not allowed. Choose your province from the list.")
            l == null -> message = tr("الموقع غير متاح الآن. اختر ولايتك من القائمة.", "Position indisponible pour l'instant. Choisissez votre wilaya dans la liste.", "Location is not available right now. Choose your province from the list.")
            else -> onSelect(nearest(l, communes))
        }
    }
    BackHandler { if (open != 0) open = 0 else onClose() }

    val q = normalize(query.trim())
    val wilayas = WILAYAS.filter {
        open == 0 && (q.isEmpty() || it.id.toString() == q || normalize(it.ar).contains(q) || normalize(it.fr).contains(q))
    }
    val found = when {
        open != 0 -> index.filter { it.first.wilayaId == open && it.second.contains(q) }
        q.length >= 2 -> index.filter { !it.first.isSeat && it.second.contains(q) }
        else -> emptyList()
    }.map { it.first }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TitleBar(if (open == 0) title else tr("ولاية ${WILAYAS.first { it.id == open }.label}", "Wilaya : ${WILAYAS.first { it.id == open }.label}", "${WILAYAS.first { it.id == open }.label} Province"))
        Column(Modifier.weight(1f).navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            if (!prefs.wilayaChosen) LanguagePicker(prefs, Modifier.padding(top = 10.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                singleLine = true, label = { Text(if (open == 0) tr("ولاية أو بلدية أو رقم", "Wilaya, commune ou numéro", "Province, commune or number") else tr("اسم البلدية", "Nom de la commune", "Commune name")) },
            )
            if (open == 0) {
                OutlinedButton(
                    onClick = { locate.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                ) { Text(tr("أقرب بلدية إلى موقعي", "La commune la plus proche de moi", "Nearest commune to me")) }
            } else {
                TextButton(onClick = {
                    open = 0
                    query = ""
                }) { Text(tr("كل الولايات", "Toutes les wilayas", "All provinces")) }
            }
            if (message.isNotEmpty()) {
                Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            LazyColumn(Modifier.weight(1f)) {
                items(wilayas, key = { "w${it.id}" }) { w ->
                    PlaceRow("${w.id}", w.label, if (Lang.rtl) w.fr else w.ar, w.id == prefs.wilayaId) {
                        open = w.id
                        query = ""
                    }
                }
                items(found, key = { "c${it.code}" }) { c ->
                    val selected = c.wilayaId == prefs.wilayaId &&
                        (if (c.isSeat) prefs.communeCode == 0 else prefs.communeCode == c.code)
                    val note = when {
                        c.isSeat -> tr("مقر الولاية", "Chef-lieu", "Provincial capital")
                        open == 0 -> tr("بلدية، ${WILAYAS.first { it.id == c.wilayaId }.label}", "Commune, ${WILAYAS.first { it.id == c.wilayaId }.label}", "Commune, ${WILAYAS.first { it.id == c.wilayaId }.label}")
                        else -> if (Lang.rtl) c.fr else c.ar
                    }
                    PlaceRow("", c.label, note, selected) { onSelect(c) }
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(number: String, name: String, note: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) scheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number.isNotEmpty()) {
            Text(number, Modifier.width(36.dp), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
        Text(name, Modifier.weight(1f), color = scheme.onBackground, style = MaterialTheme.typography.titleMedium)
        Text(note, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------- الإعدادات

@Composable
fun SettingsScreen(prefs: Prefs, version: Int, changed: () -> Unit) {
    val context = LocalContext.current
    var check by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        // يعيد فحص الأذونات بعد الرجوع من إعدادات الهاتف
        while (true) {
            delay(1500)
            check++
        }
    }
    val exact = remember(check) { Alarms.canBeExact(context) }
    val canNotify = remember(check) { Alarms.canNotify(context) }
    val unrestricted = remember(check) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }
    var privacy by remember { mutableStateOf(false) }
    if (privacy) {
        AlertDialog(
            onDismissRequest = { privacy = false },
            confirmButton = { TextButton(onClick = { privacy = false }) { Text(tr("إغلاق", "Fermer", "Close")) } },
            title = { Text(tr("سياسة الخصوصية", "Politique de confidentialité", "Privacy policy")) },
            text = { Text(stringResource(when (Lang.current) {
                "fr" -> R.string.privacy_fr
                "en" -> R.string.privacy_en
                else -> R.string.privacy
            }), Modifier.verticalScroll(rememberScrollState())) },
        )
    }
    var credits by remember { mutableStateOf(false) }
    if (credits) {
        AlertDialog(
            onDismissRequest = { credits = false },
            confirmButton = { TextButton(onClick = { credits = false }) { Text(tr("إغلاق", "Fermer", "Close")) } },
            title = { Text(tr("مصادر الأصوات والبيانات", "Sources des sons et des données", "Sound and data sources")) },
            text = { Text(stringResource(R.string.audio_credits), Modifier.verticalScroll(rememberScrollState())) },
        )
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    val today = LocalDate.now(ALGIERS)
    val start = remember(version, today) { prefs.ramadan(today).start }

    Column(Modifier.fillMaxSize()) {
    TitleBar(tr("الإعدادات", "Réglages", "Settings"))
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!canNotify && Build.VERSION.SDK_INT >= 33) {
            Permission(tr("التنبيهات متوقفة. اسمح بها ليصلك وقت الصلاة.", "Les notifications sont bloquées. Autorisez-les pour être averti à l'heure de la prière.", "Notifications are off. Allow them to be told when it is time to pray."), tr("السماح بالتنبيهات", "Autoriser les notifications", "Allow notifications")) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (!exact && Build.VERSION.SDK_INT >= 31) {
            Permission(tr("قد تتأخر التنبيهات بضع دقائق ما لم تسمح بالمنبّه الدقيق.", "Les alertes peuvent avoir quelques minutes de retard sans l'alarme exacte.", "Alerts may be a few minutes late unless you allow exact alarms."), tr("السماح بالمنبّه الدقيق", "Autoriser l'alarme exacte", "Allow exact alarms")) {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                )
            }
        }

        if (!unrestricted) {
            Permission(
                tr("توفير البطارية قد يوقف التنبيهات والتطبيق مغلق. اختر «${stringResource(R.string.app_name)}» من القائمة واجعله «بلا قيود».\n", "L'économie de batterie peut bloquer les alertes quand l'application est fermée. Choisissez « ${stringResource(R.string.app_name)} » dans la liste et mettez « Sans restriction ».\n", "Battery saving can block alerts while the app is closed. Choose “${stringResource(R.string.app_name)}” in the list and set it to “Unrestricted”.\n") +
                    batteryTip(),
                tr("فتح إعدادات البطارية", "Ouvrir les réglages de batterie", "Open battery settings"),
            ) { openBatterySettings(context) }
        }

        Section(tr("اللغة", "Langue", "Language"))
        LanguagePicker(prefs)

        Section(tr("الخلفية", "Fond", "Background"))
        var background by remember { mutableStateOf(prefs.background) }
        BackgroundPicker(background) {
            background = it
            prefs.background = it
            changed()
        }

        Section(tr("التنبيهات", "Alertes", "Alerts"))
        for (p in Prayer.entries) {
            var on by remember(p) { mutableStateOf(prefs.notify(p)) }
            SettingRow(p.label) {
                Switch(checked = on, onCheckedChange = {
                    on = it
                    prefs.setNotify(p, it)
                    changed()
                })
            }
        }

        Section(tr("الإضافات", "Fonctions en plus", "Extras"))
        ExtraSettings(prefs, changed)

        Section(tr("صوت الأذان", "Son de l'adhan", "Adhan sound"))
        AdhanLibrary(prefs)
        TextButton(onClick = { credits = true }) { Text(tr("مصادر الأصوات والبيانات", "Sources des sons et des données", "Sound and data sources")) }
        Text(
            tr("ألغِ التحديد إن أردت إشعارًا دون أذان. إن لم تحدد أذانًا للفجر، يُستعمل أذان بقية الصلوات. في الوضع الصامت أو الاهتزاز يصلك إشعار دون أذان. مستوى الصوت هو مستوى صوت المنبّه.", "Désélectionnez pour recevoir une notification sans adhan. Si aucun adhan n'est choisi pour Fajr, celui des autres prières est utilisé. En mode silencieux ou vibreur, vous recevez une notification sans adhan. Le volume est celui du réveil.", "Deselect to get a notification without the adhan. If no adhan is chosen for Fajr, the one for the other prayers is used. In silent or vibrate mode you get a notification without the adhan. The volume is the alarm volume."),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )

        var testing by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = {
                Alarms.scheduleTest(context)
                testing = true
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { Text(tr("تجربة التنبيه بعد دقيقة", "Tester l'alerte dans une minute", "Test the alert in one minute")) }
        if (testing) {
            Text(
                tr("أغلق التطبيق وأطفئ الشاشة. إن لم يصلك التنبيه بعد دقيقة، راجع الأذونات وإعدادات البطارية.", "Fermez l'application et éteignez l'écran. Si rien n'arrive après une minute, vérifiez les autorisations et la batterie.", "Close the app and turn off the screen. If nothing arrives after a minute, check the permissions and battery settings."),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
        }

        Section(tr("رمضان", "Ramadan", "Ramadan"))
        var alert by remember { mutableIntStateOf(prefs.imsakAlert) }
        SettingRow(tr("تنبيه قبل الإمساك", "Alerte avant l'imsak", "Alert before imsak")) {
            Stepper(if (alert == 0) tr("بلا", "Non", "Off") else tr("$alert د", "$alert min", "$alert min"), { alert > 0 }, { alert < 60 }) {
                alert += it * 5
                prefs.imsakAlert = alert
                changed()
            }
        }
        var shift by remember { mutableIntStateOf(prefs.hijriShift) }
        SettingRow(tr("بداية رمضان", "Début du Ramadan", "Start of Ramadan")) {
            Stepper(start.shortText(), { shift > -1 }, { shift < 1 }) {
                shift += it
                prefs.hijriShift = shift
                changed()
            }
        }

        var length by remember { mutableIntStateOf(prefs.ramadanDays) }
        SettingRow(tr("عدد أيام رمضان", "Nombre de jours", "Number of days")) {
            Stepper("$length", { length > 29 }, { length < 30 }) {
                length += it
                prefs.ramadanDays = length
                changed()
            }
        }

        Section(tr("تعديل المواقيت بالدقائق", "Ajuster les horaires (minutes)", "Adjust the times (minutes)"))
        for (p in Prayer.entries) {
            var v by remember(p) { mutableIntStateOf(prefs.offset(p)) }
            SettingRow(p.label) {
                Stepper(if (v > 0) "+$v" else "$v", { v > -15 }, { v < 15 }) {
                    v += it
                    prefs.setOffset(p, v)
                    changed()
                }
            }
        }

        TextButton(onClick = { privacy = true }, modifier = Modifier.padding(top = 12.dp)) { Text(tr("سياسة الخصوصية", "Politique de confidentialité", "Privacy policy")) }
        Section(tr("صدقة جارية", "Sadaqa jariya", "Sadaqah jariyah"))
        Text(
            stringResource(when (Lang.current) {
                "fr" -> R.string.dedication_fr
                "en" -> R.string.dedication_en
                else -> R.string.dedication
            }),
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(16.dp),
            color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyLarge,
        )

        Text(
            tr("المواقيت محسوبة فلكيًا لمقر الولاية أو البلدية المختارة. الرزنامة الرسمية تُنشر حسب الولايات، فقد تختلف مواقيت البلدية عنها بدقائق. عند الاختلاف، المرجع هو رزنامة وزارة الشؤون الدينية والأوقاف وأذان مسجدك.\n", "Horaires calculés pour le chef-lieu ou la commune choisie. Le calendrier officiel est publié par wilaya : une commune peut donc différer de quelques minutes. En cas de différence, suivez le calendrier du ministère des Affaires religieuses et des Wakfs et l'adhan de votre mosquée.\n", "Times are calculated for the provincial capital or the commune you chose. The official calendar is published by province, so a commune may differ by a few minutes. If they differ, follow the calendar of the Ministry of Religious Affairs and your mosque's adhan.\n") +
                "BeziouSoft",
            Modifier.padding(bottom = 20.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
    }
    }
}

@Composable
private fun AdhanLibrary(prefs: Prefs) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var ids by remember { mutableStateOf(Adhan.ids(context)) }
    var main by remember { mutableStateOf(prefs.adhanId(false)) }
    var fajr by remember { mutableStateOf(prefs.adhanId(true)) }
    var failed by remember { mutableIntStateOf(0) }
    val refresh = {
        ids = Adhan.ids(context)
        main = prefs.adhanId(false)
        fajr = prefs.adhanId(true)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        failed = uris.count { !Adhan.import(context, prefs, it) }
        refresh()
    }
    for (id in ids) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(Adhan.name(prefs, id), color = scheme.onBackground, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = main == id,
                    onClick = {
                        prefs.setAdhanId(false, if (main == id) "" else id)
                        refresh()
                    },
                    label = { Text(tr("بقية الصلوات", "Autres prières", "Other prayers")) },
                )
                FilterChip(
                    selected = fajr == id,
                    onClick = {
                        prefs.setAdhanId(true, if (fajr == id) "" else id)
                        refresh()
                    },
                    label = { Text(tr("الفجر", "Fajr", "Fajr")) },
                )
            }
            Row {
                TextButton(onClick = {
                    AdhanService.start(context, id, tr("تجربة الأذان", "Essai de l'adhan", "Adhan preview"), Adhan.name(prefs, id), force = true)
                }) { Text(tr("استماع", "Écouter", "Listen")) }
                if (!Adhan.isBuiltIn(id)) {
                    TextButton(onClick = {
                        Adhan.delete(context, prefs, id)
                        refresh()
                    }) { Text(tr("إزالة", "Supprimer", "Remove")) }
                }
            }
        }
        HorizontalDivider(color = scheme.outlineVariant)
    }
    OutlinedButton(
        onClick = { pick.launch(arrayOf("audio/*")) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) { Text(tr("إضافة أذان من الهاتف (ملف أو عدة ملفات)", "Ajouter des adhans depuis le téléphone", "Add adhans from this phone")) }
    if (failed > 0) {
        Text(
            tr("تعذّرت إضافة $failed من الملفات. اختر ملفات صوتية أصغر من 20 ميغابايت.", "Fichiers non ajoutés : $failed. Choisissez des fichiers audio de moins de 20 Mo.", "Files not added: $failed. Choose audio files smaller than 20 MB."),
            color = scheme.error, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** نصيحة إضافية للهواتف التي توقف التطبيقات بإعدادات خاصة بها. */
private fun batteryTip(): String = when (Build.MANUFACTURER.lowercase(Locale.ROOT)) {
    "xiaomi", "redmi", "poco" -> tr("على Xiaomi: فعّل أيضًا «التشغيل التلقائي» من معلومات التطبيق.", "Sur Xiaomi : activez aussi le « démarrage automatique » dans les infos de l'application.", "On Xiaomi: also turn on “Autostart” in the app info.")
    "oppo", "realme", "oneplus", "vivo" -> tr("على هذا الهاتف: اسمح أيضًا بالتشغيل التلقائي والنشاط في الخلفية من معلومات التطبيق.", "Sur ce téléphone : autorisez aussi le lancement automatique et l'activité en arrière-plan dans les infos de l'application.", "On this phone: also allow auto-launch and background activity in the app info.")
    "samsung" -> tr("على Samsung: أبعد التطبيق أيضًا عن قائمة «التطبيقات في وضع السكون».", "Sur Samsung : retirez aussi l'application de la liste des « applications en veille ».", "On Samsung: also remove the app from the “Sleeping apps” list.")
    "huawei", "honor" -> tr("على هذا الهاتف: اجعل «تشغيل التطبيق» يدويًا وفعّل خياراته كلها.", "Sur ce téléphone : mettez le « lancement de l'application » en manuel et activez toutes ses options.", "On this phone: set “App launch” to manual and turn on all its options.")
    else -> ""
}

private fun openBatterySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
        )
    }
}

@Composable
fun TitleBar(title: String) = Hero(listOf(Ink, Ink)) {
    Text(title, Modifier.fillMaxWidth(), color = Color.White, style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun Section(title: String) {
    Text(
        title, Modifier.padding(top = 16.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
fun SettingRow(label: String, control: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyLarge)
        control()
    }
}

@Composable
fun Stepper(value: String, canLess: () -> Boolean, canMore: () -> Boolean, onStep: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onStep(1) }, enabled = canMore()) { Text("+", fontSize = 22.sp) }
        Text(
            value, Modifier.width(84.dp), textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge,
        )
        TextButton(onClick = { onStep(-1) }, enabled = canLess()) { Text("−", fontSize = 22.sp) }
    }
}

@Composable
private fun Permission(text: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onClick) { Text(action) }
    }
}
