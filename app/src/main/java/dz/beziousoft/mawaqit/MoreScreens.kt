package dz.beziousoft.mawaqit

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private val SECTIONS = linkedMapOf("M" to "أذكار الصباح", "E" to "أذكار المساء", "P" to "أذكار بعد الصلاة")

/** قائمة الإضافات. تختفي الإضافة التي أُخفيت من الإعدادات. */
@Composable
fun MoreScreen(prefs: Prefs, version: Int, open: (String) -> Unit) {
    val rows = remember(version) {
        buildList {
            if (prefs.shows("qibla")) add(Triple("Q", "اتجاه القبلة", "من ${prefs.place.ar}"))
            if (prefs.shows("adhkar")) {
                add(Triple("M", "أذكار الصباح", "بعد الفجر"))
                add(Triple("E", "أذكار المساء", "بعد العصر"))
                add(Triple("P", "أذكار بعد الصلاة", "بعد السلام من الفريضة"))
                add(Triple("T", "التسبيح", "عدّاد يحفظ العدد"))
            }
            if (prefs.shows("fasts")) add(Triple("F", "قضاء الصيام", "الأيام التي عليك من رمضان"))
        }
    }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        TitleBar("المزيد")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp)) {
            if (rows.isEmpty()) {
                Text(
                    "أخفيتَ كل الإضافات. يمكنك إظهارها من الإعدادات.", Modifier.padding(16.dp),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                )
            }
            for ((key, title, note) in rows) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open(key) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                ) {
                    Text(title, color = scheme.onBackground, style = MaterialTheme.typography.titleMedium)
                    Text(note, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.outlineVariant)
            }
        }
    }
}

/** الشاشة الفرعية المفتوحة من «المزيد» أو من إشعار. */
@Composable
fun ExtraPage(key: String, prefs: Prefs, close: () -> Unit) {
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TitleBar(
            SECTIONS[key] ?: when (key) {
                "Q" -> "اتجاه القبلة"
                "T" -> "التسبيح"
                else -> "قضاء الصيام"
            },
        )
        TextButton(onClick = close, modifier = Modifier.padding(horizontal = 8.dp)) { Text("رجوع") }
        when (key) {
            "Q" -> QiblaPage(prefs)
            "T" -> TasbihPage(prefs)
            "F" -> FastsPage(prefs)
            else -> AdhkarPage(key)
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
)

// ---------------------------------------------------------------- القبلة

/** اتجاه أعلى الهاتف بالدرجات من الشمال الجغرافي؛ null = لا بوصلة أو لا قراءة بعد. reliable = البوصلة لا تحتاج معايرة. */
private class Heading(val degrees: Float?, val reliable: Boolean)

private fun compass(context: Context): Pair<SensorManager, Sensor>? {
    val sm = context.getSystemService(SensorManager::class.java)
    if (sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) == null) return null
    return sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { sm to it }
}

@Suppress("DEPRECATION")
@Composable
private fun rememberHeading(sm: SensorManager, sensor: Sensor, declination: Float): Heading {
    val context = LocalContext.current
    var heading by remember { mutableStateOf(Heading(null, true)) }
    DisposableEffect(sensor, declination) {
        val display = context.getSystemService(WindowManager::class.java).defaultDisplay
        val listener = object : SensorEventListener {
            private val matrix = FloatArray(9)
            private val angles = FloatArray(3)
            private var x = 0.0
            private var y = 0.0
            private var started = false
            private var reliable = true

            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, e.values.copyOf(min(e.values.size, 4)))
                SensorManager.getOrientation(matrix, angles)
                val screen = when (display.rotation) {
                    Surface.ROTATION_90 -> 90
                    Surface.ROTATION_180 -> 180
                    Surface.ROTATION_270 -> 270
                    else -> 0
                }
                val a = angles[0] + Math.toRadians((screen + declination).toDouble())
                // تنعيم الاهتزاز: متوسط متحرك على الدائرة
                val k = if (started) 0.12 else 1.0
                started = true
                x += (cos(a) - x) * k
                y += (sin(a) - y) * k
                heading = Heading(Math.toDegrees(atan2(y, x)).mod(360.0).toFloat(), reliable)
            }

            override fun onAccuracyChanged(s: Sensor, accuracy: Int) {
                reliable = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
            }
        }
        val magnet = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        // دقة المغناطيس هي التي تكشف الحاجة إلى المعايرة
        val watcher = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) = listener.onAccuracyChanged(e.sensor, e.accuracy)
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) = Unit
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        sm.registerListener(watcher, magnet, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose {
            sm.unregisterListener(listener)
            sm.unregisterListener(watcher)
        }
    }
    return heading
}

@Composable
private fun QiblaPage(prefs: Prefs) {
    val context = LocalContext.current
    val place = prefs.place
    val qibla = remember { Extras.qibla(place.lat, place.lon) }
    val found = remember { compass(context) }
    val scheme = MaterialTheme.colorScheme
    Page {
        if (found != null) {
            val declination = remember {
                GeomagneticField(place.lat.toFloat(), place.lon.toFloat(), 0f, System.currentTimeMillis()).declination
            }
            val heading = rememberHeading(found.first, found.second, declination)
            val degrees = heading.degrees
            if (degrees == null) {
                Text("انتظار البوصلة…", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            } else {
                val turn = Extras.turn(degrees.toDouble(), qibla).roundToInt()
                Text(
                    when {
                        abs(turn) <= 4 -> "أنت باتجاه القبلة"
                        turn > 0 -> "استدر يمينًا $turn درجة"
                        else -> "استدر يسارًا ${-turn} درجة"
                    },
                    color = if (abs(turn) <= 4) scheme.primary else scheme.onBackground,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Dial(degrees, qibla.toFloat(), abs(turn) <= 4)
            }
            Text(
                if (heading.reliable) "ضع الهاتف مستويًا، بعيدًا عن المعادن والمغناطيس."
                else "البوصلة غير دقيقة الآن. حرّك الهاتف في الهواء على شكل 8 بضع مرات.",
                color = if (heading.reliable) scheme.onSurfaceVariant else scheme.error,
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            Text(
                "هذا الهاتف بلا بوصلة، ويمكنك الاستدلال بالشمس.",
                textAlign = TextAlign.Center, color = scheme.onBackground, style = MaterialTheme.typography.titleMedium,
            )
        }
        SunGuide(place, qibla)
        Text(
            "القبلة من ${place.ar} على ${qibla.roundToInt()} درجة من الشمال باتجاه الشرق. " +
                "إن كنت في مكان آخر، غيّر المكان من شاشة المواقيت. محراب المسجد أدق من بوصلة الهاتف.",
            textAlign = TextAlign.Center, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** يصف اتجاه القبلة بالنسبة إلى الشمس، ما دامت ظاهرة. */
@Composable
private fun SunGuide(place: Wilaya, qibla: Double) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
        }
    }
    val (azimuth, altitude) = Extras.sun(now, place.lat, place.lon)
    val turn = Extras.turn(azimuth, qibla).roundToInt()
    Text(
        when {
            altitude < 2 -> "الشمس غائبة الآن. نهارًا تجد هنا اتجاه القبلة بالنسبة إليها."
            altitude > 70 -> "الشمس عالية جدًا الآن ولا تصلح للاستدلال."
            abs(turn) <= 4 -> "بالشمس: القبلة الآن في جهة الشمس نفسها. لا تنظر إليها مباشرة."
            else -> "بالشمس: قف ووجهك إلى جهة الشمس، ثم استدر ${if (turn > 0) "يمينًا" else "يسارًا"} ${abs(turn)} درجة. لا تنظر إليها مباشرة."
        },
        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun Dial(heading: Float, qibla: Float, aligned: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val ring = scheme.outlineVariant
    val ink = scheme.onSurfaceVariant
    val needle = if (aligned) scheme.primary else scheme.onBackground
    Canvas(Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f).padding(8.dp)) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(ring, r - 2.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        // علامة ثابتة لأعلى الهاتف
        drawLine(needle, Offset(c.x, c.y - r), Offset(c.x, c.y - r + 18.dp.toPx()), 4.dp.toPx())
        rotate(-heading, c) {
            for (i in 0 until 36) rotate(i * 10f, c) {
                val long = i % 9 == 0
                drawLine(
                    ink, Offset(c.x, c.y - r + 8.dp.toPx()), Offset(c.x, c.y - r + (if (long) 22 else 14).dp.toPx()),
                    (if (long) 3 else 1).dp.toPx(),
                )
            }
            // مثلث الشمال
            val north = Path().apply {
                moveTo(c.x, c.y - r + 26.dp.toPx())
                lineTo(c.x - 7.dp.toPx(), c.y - r + 40.dp.toPx())
                lineTo(c.x + 7.dp.toPx(), c.y - r + 40.dp.toPx())
                close()
            }
            drawPath(north, ink)
            rotate(qibla, c) {
                val tip = c.y - r * 0.68f
                drawLine(needle, Offset(c.x, c.y + r * 0.3f), Offset(c.x, tip + 14.dp.toPx()), 5.dp.toPx())
                drawPath(
                    Path().apply {
                        moveTo(c.x, tip - 6.dp.toPx())
                        lineTo(c.x - 13.dp.toPx(), tip + 18.dp.toPx())
                        lineTo(c.x + 13.dp.toPx(), tip + 18.dp.toPx())
                        close()
                    },
                    needle,
                )
            }
        }
        drawCircle(needle, 6.dp.toPx(), c)
    }
}

// ---------------------------------------------------------------- الأذكار

@Composable
private fun AdhkarPage(section: String) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val list = remember(section) {
        context.resources.openRawResource(R.raw.adhkar).bufferedReader().useLines { Dhikr.parse(it) }.filter { it.section == section }
    }
    val done = remember(section) { mutableStateMapOf<Int, Int>() }
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp)) {
        item {
            Text(
                "اضغط على الذكر كلما قرأته ليُحسب العدد.", Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
        }
        itemsIndexed(list) { i, d ->
            val left = d.count - (done[i] ?: 0)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (left == 0) scheme.surfaceContainer else scheme.secondaryContainer)
                    .clickable(enabled = left > 0) {
                        done[i] = (done[i] ?: 0) + 1
                        if (left == 1) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val ink = if (left == 0) scheme.onSurfaceVariant else scheme.onSecondaryContainer
                if (d.note.isNotEmpty()) Text(d.note, color = ink, style = MaterialTheme.typography.labelLarge)
                Text(d.text, color = ink, fontSize = 20.sp, lineHeight = 38.sp, style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.source, color = ink, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (left == 0) "تم" else "بقي $left",
                        color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun TasbihPage(prefs: Prefs) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var count by remember { mutableIntStateOf(prefs.tasbih) }
    fun set(v: Int) {
        count = v
        prefs.tasbih = v
    }
    Page {
        Text(
            "اضغط الدائرة. يهتز الهاتف عند كل 33.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
        )
        Box(
            Modifier.padding(vertical = 16.dp).size(240.dp).clip(CircleShape).background(scheme.primary).clickable {
                set(count + 1)
                if (count % 33 == 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            contentAlignment = Alignment.Center,
        ) {
            Text("$count", color = scheme.onPrimary, fontSize = 64.sp, lineHeight = 80.sp, style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedButton(onClick = { set(0) }, enabled = count > 0) { Text("من الصفر") }
    }
}

// ---------------------------------------------------------------- قضاء الصيام

@Composable
private fun FastsPage(prefs: Prefs) {
    val scheme = MaterialTheme.colorScheme
    var owed by remember { mutableIntStateOf(prefs.owedFasts) }
    fun set(v: Int) {
        prefs.owedFasts = v
        owed = prefs.owedFasts
    }
    Page {
        Text("الباقي عليك", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        Text("$owed", color = scheme.onBackground, fontSize = 64.sp, lineHeight = 80.sp, style = MaterialTheme.typography.headlineSmall)
        Button(onClick = { set(owed - 1) }, enabled = owed > 0, modifier = Modifier.fillMaxWidth()) { Text("قضيت يومًا") }
        OutlinedButton(onClick = { set(owed + 1) }, modifier = Modifier.fillMaxWidth()) { Text("أضف يومًا أفطرته") }
        Text(
            "يبقى العدد في هاتفك فقط. لأحكام القضاء والفدية اسأل إمام مسجدك.",
            textAlign = TextAlign.Center, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
    }
}
