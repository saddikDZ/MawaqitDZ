package dz.beziousoft.mawaqit

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    /** الشاشة الفرعية المفتوحة: من قائمة «المزيد» أو من إشعار؛ فارغ = لا شيء. */
    private var page by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs(this) // يضبط اللغة قبل رسم أي شاشة
        page = savedInstanceState?.getString("page") ?: intent.getStringExtra("page").orEmpty()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        setContent {
            AppTheme {
                val direction = if (Lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides direction) { App(page) { page = it } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("page")?.let { page = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("page", page)
    }

    override fun onResume() {
        super.onResume()
        Alarms.scheduleNext(this)
    }
}

val Ink = Color(0xFF12263F)
val Gold = Color(0xFFF2B84B)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = Gold, onPrimary = Ink,
            secondaryContainer = Color(0xFF24405F), onSecondaryContainer = Color.White,
            background = Color(0xFF0B1725), onBackground = Color(0xFFE8EDF3),
            surface = Color(0xFF0B1725), onSurface = Color(0xFFE8EDF3),
            surfaceContainer = Color(0xFF12263F), onSurfaceVariant = Color(0xFFA9B8C9),
            outlineVariant = Color(0xFF24405F),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF1D4E89), onPrimary = Color.White,
            secondaryContainer = Color(0xFFD9E5F3), onSecondaryContainer = Ink,
            background = Color(0xFFFFFFFF), onBackground = Ink,
            surface = Color(0xFFFFFFFF), onSurface = Ink,
            surfaceContainer = Color(0xFFEEF2F7), onSurfaceVariant = Color(0xFF55667B),
            outlineVariant = Color(0xFFDCE3EB),
        )
    }
    val plex = FontFamily(
        Font(R.font.plex_regular, FontWeight.Normal),
        Font(R.font.plex_medium, FontWeight.Medium),
        Font(R.font.plex_bold, FontWeight.Bold),
    )
    fun style(size: Int, weight: FontWeight) =
        TextStyle(fontFamily = plex, fontSize = size.sp, lineHeight = (size * 1.5).sp, fontWeight = weight)
    MaterialTheme(
        colorScheme = colors,
        typography = Typography(
            headlineSmall = style(24, FontWeight.Bold),
            titleLarge = style(20, FontWeight.Bold),
            titleMedium = style(17, FontWeight.Medium),
            bodyLarge = style(16, FontWeight.Normal),
            bodyMedium = style(14, FontWeight.Normal),
            labelLarge = style(15, FontWeight.Medium),
            labelMedium = style(13, FontWeight.Medium),
        ),
        content = content,
    )
}

@Composable
fun App(page: String, open: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var version by remember { mutableIntStateOf(0) } // يتغير مع كل تعديل للإعدادات لإعادة الحساب
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(!prefs.wilayaChosen) }
    val changed: () -> Unit = {
        version++
        Alarms.scheduleNext(context)
    }

    if (picking) {
        WilayaScreen(prefs, onClose = { picking = false }) {
            prefs.select(it)
            prefs.wilayaChosen = true
            changed()
            picking = false
        }
        return
    }

    if (page.isNotEmpty()) {
        ExtraPage(page, prefs) { open("") }
        return
    }

    var trip by rememberSaveable { mutableStateOf(false) }
    if (trip) {
        TripScreen(prefs) { trip = false }
        return
    }

    val tabs = listOf(
        tr("المواقيت", "Horaires", "Times") to R.drawable.ic_clock,
        tr("رمضان", "Ramadan", "Ramadan") to R.drawable.ic_moon,
        tr("المزيد", "Plus", "More") to R.drawable.ic_grid,
        tr("الإعدادات", "Réglages", "Settings") to R.drawable.ic_tune,
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(painterResource(icon), contentDescription = null) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { inner: PaddingValues ->
        Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
            when (tab) {
                0 -> TodayScreen(prefs, version, open) { picking = true }
                1 -> RamadanScreen(prefs, version, onTrip = { trip = true }) { picking = true }
                2 -> MoreScreen(prefs, version, open)
                else -> SettingsScreen(prefs, version, changed)
            }
        }
    }
}
