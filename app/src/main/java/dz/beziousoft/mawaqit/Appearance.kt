package dz.beziousoft.mawaqit

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
fun LanguagePicker(prefs: Prefs, modifier: Modifier = Modifier) {
    val activity = LocalContext.current as? Activity
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((code, name) in Lang.ALL) {
            FilterChip(
                selected = Lang.current == code,
                onClick = {
                    if (Lang.current != code) {
                        prefs.lang = code
                        activity?.recreate()
                    }
                },
                label = { Text(name) },
            )
        }
    }
}

/** صور الخلفيات، ثم زر لاختيار صورة من الهاتف عبر منتقي النظام (لا يحتاج إذنًا للصور). */
@Composable
fun BackgroundPicker(selected: String, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var version by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            failed = !Backgrounds.import(context, uri)
            if (!failed) {
                version++
                onSelect(Backgrounds.OWN)
            }
        }
    }
    val current = Backgrounds.item(context, selected).id

    @Composable
    fun Tile(id: String, picture: @Composable (Modifier) -> Unit) {
        val shape = RoundedCornerShape(12.dp)
        Column(
            Modifier.clip(shape).clickable { onSelect(id) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            picture(
                Modifier.size(84.dp, 104.dp).clip(shape)
                    .border(3.dp, if (current == id) scheme.primary else Color.Transparent, shape),
            )
            Text(
                Backgrounds.name(id), color = if (current == id) scheme.primary else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Backgrounds.hasOwn(context)) {
                val own = remember(version) { Backgrounds.bitmap(context, Backgrounds.OWN).asImageBitmap() }
                Tile(Backgrounds.OWN) { Image(own, null, it, contentScale = ContentScale.Crop) }
            }
            for (b in Backgrounds.ALL) Tile(b.id) {
                Image(painterResource(b.res), null, it, contentScale = ContentScale.Crop)
            }
        }
        OutlinedButton(
            onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("صورة من هاتفي", "Une photo de mon téléphone", "A photo from my phone")) }
        if (failed) {
            Text(
                tr("تعذّرت قراءة هذه الصورة. جرّب صورة أخرى.", "Impossible de lire cette photo. Essayez-en une autre.", "This photo could not be read. Try another one."),
                color = scheme.error, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
