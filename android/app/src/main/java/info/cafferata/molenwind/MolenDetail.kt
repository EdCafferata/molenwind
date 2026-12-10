package info.cafferata.molenwind

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MolenDetail(molen: Molen, onSluit: () -> Unit) {
    val context = LocalContext.current
    val store = remember { MolenStore.van(context) }
    var vandaag by remember(molen.id) { mutableStateOf<List<WindMoment>>(emptyList()) }
    LaunchedEffect(molen.id) {
        vandaag = runCatching { withContext(Dispatchers.IO) { WindService.haal(molen.lat, molen.lon).verwachting } }
            .getOrDefault(emptyList())
    }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (molen.foto.isNotEmpty()) {
            AsyncImage(
                model = molen.foto, contentDescription = molen.naam, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Text(stringResource(R.string.foto_credit, molen.fotograaf), fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Rijksmonument-pagina van deze molen (RCE, bron van de foto); linktekst = domein + pad (niet vertaald), issue #1.
            molen.monumentUrl?.let { url ->
                TextButton({ open(url) }) {
                    Text(url.removePrefix("https://"), fontSize = 11.sp)
                }
            }
        }
        Column {
            Text(molen.naam, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(molen.plaats, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            InfoRij(stringResource(R.string.type), molen.type)
            InfoRij(stringResource(R.string.functie), molen.functieLokaal(context))
            if (molen.bouwjaar.isNotEmpty() && molen.bouwjaar != "onbekend") InfoRij(stringResource(R.string.bouwjaar), molen.bouwjaar)
        }

        draaidag(vandaag)?.let { goed ->
            Row(
                Modifier.fillMaxWidth().background((if (goed) Color(0xFF34C759) else Color.Gray).copy(alpha = 0.15f),
                    RoundedCornerShape(12.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Air, null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(if (goed) R.string.draaidag_goed else R.string.draaidag_slecht))
            }
        }

        OpeningstijdenBlok(molen, ::open)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            molen.web?.let { web ->
                OutlinedButton({ open(web) }) { Icon(Icons.Filled.Language, null); Text(" " + stringResource(R.string.website)) }
            }
            if (molen.link.isNotEmpty()) {
                OutlinedButton({ open(molen.link) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null); Text(" allemolens.nl") }
            }
            OutlinedButton({
                open("geo:${molen.lat},${molen.lon}?q=${molen.lat},${molen.lon}(${Uri.encode(molen.naam)})")
            }) { Icon(Icons.Filled.DirectionsCar, null); Text(" " + stringResource(R.string.route)) }
        }
        val isMijn = store.mijnMolenId == molen.id
        Button({ store.kies(molen) }, enabled = !isMijn) {
            Icon(if (isMijn) Icons.Filled.Check else Icons.Filled.Star, null)
            Text(" " + stringResource(if (isMijn) R.string.dit_is_mijn_molen else R.string.maak_mijn_molen))
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** "Goede draaidag" als er overdag (9–17 u) minstens 3 uur maalweer is; null zonder data. */
private fun draaidag(verwachting: List<WindMoment>): Boolean? {
    if (verwachting.isEmpty()) return null
    val zone = ZoneId.of("Europe/Amsterdam")
    val overdag = verwachting.filter { it.tijd.atZone(zone).hour in 9..17 }.take(9)
    return overdag.count { Maalweer.oordeel(it) == Maalweer.MAALWEER } >= 3
}

@Composable
private fun InfoRij(k: String, v: String) {
    Row {
        Text(k, Modifier.width(96.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v)
    }
}

/** Openingstijden uit OpenStreetMap, met "nu open/gesloten" als de tijden te lezen zijn. */
@Composable
private fun OpeningstijdenBlok(molen: Molen, open: (String) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), tonalElevation = 2.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val tijden = molen.openingstijden
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, null)
                Text(" " + stringResource(R.string.openingstijden), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.weight(1f))
                tijden?.isOpen()?.let { isOpen ->
                    Text(
                        stringResource(if (isOpen) R.string.nu_open else R.string.nu_gesloten),
                        Modifier.background((if (isOpen) Color(0xFF34C759) else Color.Gray).copy(alpha = 0.25f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (tijden != null) {
                tijden.leesbareRegels(stringResource(R.string.gesloten)).forEach { Text(it) }
                tijden.opmerking?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(stringResource(R.string.tijden_bron), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(R.string.tijden_onbekend), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            molen.osmUrl?.let { url ->
                TextButton({ open(url) }) { Text(stringResource(R.string.openstreetmap_link), fontSize = 12.sp) }
            }
            Text(stringResource(R.string.wimpel_tip), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
