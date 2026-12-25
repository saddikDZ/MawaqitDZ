package dz.beziousoft.mawaqit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** يكتب المستخدم اسمه، يرى البطاقة، ثم يشاركها. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EidPage(prefs: Prefs) {
    val context = LocalContext.current
    val next = remember { Eid.next(LocalDate.now(ALGIERS), prefs.hijriShift, prefs.ramadanDays) }
    var kind by rememberSaveable { mutableStateOf(next.kind) }
    var message by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(prefs.eidName) }
    var background by rememberSaveable { mutableStateOf(prefs.background) }
    var refresh by remember { mutableIntStateOf(0) }
    val messages = EidCard.messages()
    val card = remember(kind, message, name, background, refresh) {
        EidCard.draw(context, background, kind, messages[message], name)
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it.take(40)
                prefs.eidName = name
            },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(tr("اسمك أو اسم العائلة", "Votre nom ou celui de la famille", "Your name or family name")) },
        )
        Button(onClick = { EidCard.share(context, card) }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("مشاركة المعايدة", "Partager les vœux", "Share the greeting"))
        }
        Image(
            card.asImageBitmap(),
            contentDescription = "${EidCard.title(kind)}. ${messages[message]}. $name",
            modifier = Modifier.fillMaxWidth().aspectRatio(EidCard.WIDTH / EidCard.HEIGHT.toFloat()).clip(RoundedCornerShape(16.dp)),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in Eid.Kind.entries) FilterChip(kind == k, { kind = k }, { Text(k.label) })
        }
        Column {
            messages.forEachIndexed { i, m -> FilterChip(message == i, { message = i }, { Text(m) }) }
        }
        Text(
            tr("خلفية البطاقة", "Fond de la carte", "Card background"),
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium,
        )
        BackgroundPicker(background) {
            background = it
            refresh++
        }
    }
}

val Eid.Kind.label: String
    get() = when (this) {
        Eid.Kind.FITR -> tr("عيد الفطر", "Aïd el-Fitr", "Eid al-Fitr")
        Eid.Kind.ADHA -> tr("عيد الأضحى", "Aïd el-Adha", "Eid al-Adha")
    }
