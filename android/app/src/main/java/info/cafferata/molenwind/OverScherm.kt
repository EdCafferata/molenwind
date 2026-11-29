package info.cafferata.molenwind

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Over de app: steunen (fooien in molenstijl), beoordelen, bronnen en open source. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverScherm(modifier: Modifier) {
    val context = LocalContext.current
    val pot = remember { FooiPot(context) }
    DisposableEffect(Unit) { pot.start(); onDispose { pot.stop() } }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.tab_over)) }, windowInsets = WindowInsets(0))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Blok {
                Text("Molenwind", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Oranje)
                Text(stringResource(R.string.over_tekst), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Sectie(stringResource(R.string.trakteer), stringResource(R.string.fooi_vrijwillig)) {
                if (pot.laden) {
                    CircularProgressIndicator(Modifier.padding(8.dp))
                } else if (pot.producten.isEmpty()) {
                    // Nog geen producten in Google Play: toon de fooien alvast, zonder prijs.
                    FooiPot.soorten.forEach { s ->
                        FooiRij(s.symbool, stringResource(s.titel), stringResource(s.uitleg), stringResource(R.string.binnenkort), null)
                    }
                } else {
                    pot.producten.forEach { p ->
                        val s = FooiPot.soorten.firstOrNull { it.id == p.productId }
                        FooiRij(
                            s?.symbool ?: "❤️", s?.let { stringResource(it.titel) } ?: p.name,
                            s?.let { stringResource(it.uitleg) } ?: p.description,
                            p.oneTimePurchaseOfferDetails?.formattedPrice ?: "",
                            if (pot.bezig == null) ({ (context as? Activity)?.let { pot.geef(it, p) } }) else null,
                            bezig = pot.bezig == p.productId,
                        )
                    }
                }
            }

            Sectie(null, stringResource(R.string.steun_molens_uitleg)) {
                Link(Icons.Filled.AccountBalance, stringResource(R.string.steun_molens)) { open(FooiPot.MOLENS_STEUNEN_URL) }
            }

            Sectie(stringResource(R.string.beoordelen), stringResource(R.string.review_helpt)) {
                Link(Icons.Filled.RateReview, stringResource(R.string.schrijf_review)) {
                    open("https://play.google.com/store/apps/details?id=${context.packageName}")
                }
            }

            Sectie(stringResource(R.string.bronnen), null) {
                Bron(stringResource(R.string.bron_molens), stringResource(R.string.bron_molens_tekst),
                    listOf("https://www.cultureelerfgoed.nl", "https://www.molens.nl"), ::open)
                Bron(stringResource(R.string.bron_fotos), stringResource(R.string.bron_fotos_tekst),
                    listOf("https://beeldbank.cultureelerfgoed.nl", "https://creativecommons.org/licenses/by-sa/4.0/"), ::open)
                Bron(stringResource(R.string.wind), stringResource(R.string.bron_wind_tekst),
                    listOf("https://open-meteo.com", "https://www.knmi.nl"), ::open)
                Bron(stringResource(R.string.openingstijden), stringResource(R.string.bron_tijden_tekst),
                    listOf("https://www.openstreetmap.org/copyright"), ::open)
                Bron(stringResource(R.string.bron_kaarten), stringResource(R.string.bron_kaarten_tekst),
                    listOf("https://www.openstreetmap.org/copyright", "https://www.esri.com"), ::open)
                Bron("Open source", "github.com/EdCafferata/molenwind", listOf("https://github.com/EdCafferata/molenwind"), ::open)
            }

            Text(stringResource(R.string.hulpmiddel), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    pot.melding?.let { tekst ->
        AlertDialog(
            onDismissRequest = { pot.melding = null },
            title = { Text("Molenwind") }, text = { Text(tekst) },
            confirmButton = { TextButton({ pot.melding = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun Blok(inhoud: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { inhoud() }
    }
}

@Composable
private fun Sectie(kop: String?, voet: String?, inhoud: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        kop?.let { Text(it.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
        Blok(inhoud)
        voet?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun FooiRij(symbool: String, titel: String, uitleg: String, prijs: String, tik: (() -> Unit)?, bezig: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().then(if (tik != null) Modifier.clickable(onClick = tik) else Modifier).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(symbool, fontSize = 24.sp, modifier = Modifier.width(40.dp))
        Column(Modifier.weight(1f)) {
            Text(titel)
            Text(uitleg, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (bezig) CircularProgressIndicator(Modifier.width(20.dp))
        else Text(prijs, Modifier.background(Oranje.copy(alpha = 0.15f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
            fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun Link(icoon: androidx.compose.ui.graphics.vector.ImageVector, tekst: String, tik: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = tik).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icoon, null, tint = Oranje)
        Spacer(Modifier.width(12.dp))
        Text(tekst, color = Oranje)
    }
}

@Composable
private fun Bron(kop: String, tekst: String, links: List<String>, open: (String) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(kop, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(tekst, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        links.forEach { url ->
            val weergave = Uri.parse(url).let { u ->
                (u.host ?: url).removePrefix("www.") + (u.path?.trim('/')?.takeIf { it.isNotEmpty() }?.let { "/$it" } ?: "")
            }
            Row(Modifier.clickable { open(url) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.width(14.dp), tint = Oranje)
                Text(" $weergave", fontSize = 12.sp, color = Oranje)
            }
        }
    }
}
