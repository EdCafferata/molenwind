package info.cafferata.molenwind

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

private val tijdFormaat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())

/** Molenaarsstand: wind voor precies de eigen molen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MijnMolenScherm(modifier: Modifier) {
    val context = LocalContext.current
    val store = remember { MolenStore.van(context) }
    var kiezerOpen by remember { mutableStateOf(false) }
    val molen = store.mijnMolen

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(molen?.naam ?: stringResource(R.string.tab_mijn_molen), maxLines = 1) },
            windowInsets = WindowInsets(0),
            actions = {
                IconButton({ kiezerOpen = true }) {
                    Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.andere_molen))
                }
            },
        )
        if (molen != null) {
            WindPaneel(molen)
        } else {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Air, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.kies_je_molen), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.kies_uitleg), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Button({ kiezerOpen = true }) { Text(stringResource(R.string.molen_kiezen)) }
            }
        }
    }
    if (kiezerOpen) {
        MolenKiezer(onSluit = { kiezerOpen = false }) { store.kies(it); kiezerOpen = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WindPaneel(molen: Molen) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nu by remember(molen.id) { mutableStateOf<WindMoment?>(null) }
    var verwachting by remember(molen.id) { mutableStateOf<List<WindMoment>>(emptyList()) }
    var fout by remember(molen.id) { mutableStateOf<String?>(null) }
    var laden by remember { mutableStateOf(false) }
    var meldingenAan by remember { mutableStateOf(WindMeldingen.aan(context)) }
    var meldingGeweigerd by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    suspend fun laad() {
        if (laden) return
        laden = true
        try {
            val r = withContext(Dispatchers.IO) { WindService.haal(molen.lat, molen.lon) }
            nu = r.nu; verwachting = r.verwachting; fout = null
            WindMeldingen.plan(context, molen, r.nu, r.verwachting)
        } catch (_: Exception) {
            fout = context.getString(R.string.wind_fout)
        } finally {
            laden = false
        }
    }
    LaunchedEffect(molen.id) { laad() }

    val toestemming = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ja ->
        if (ja) {
            meldingenAan = true
            WindMeldingen.zetAan(context, true)
            nu?.let { WindMeldingen.plan(context, molen, it, verwachting) }
        } else {
            meldingenAan = false
            meldingGeweigerd = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = laden && nu != null, onRefresh = { scope.launch { laad() } }) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text("${molen.plaats} · ${molen.type}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val n = nu
                if (n != null) {
                    WindKompas(n.richting, Modifier.size(260.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.wind_uit, n.windstreek), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.graden_kruien, Math.round(n.richting).toInt(), n.windstreek),
                            fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Tegel(stringResource(R.string.wind), stringResource(R.string.bft, n.beaufort),
                            String.format(Locale.getDefault(), "%.1f m/s · %s", n.snelheid, stringResource(Beaufort.namen[n.beaufort])),
                            Modifier.weight(1f))
                        Tegel(stringResource(R.string.stoten), stringResource(R.string.bft, n.stotenBeaufort),
                            String.format(Locale.getDefault(), "%.1f m/s", n.stoten), Modifier.weight(1f))
                    }
                    MolenZoomKaart(molen, n.richting)

                    val oordeel = Maalweer.oordeel(n)
                    Row(
                        Modifier.fillMaxWidth().background(oordeel.kleur, RoundedCornerShape(14.dp)).padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            when (oordeel) {
                                Maalweer.TE_WEINIG_WIND -> Icons.Filled.Air
                                Maalweer.MAALWEER -> Icons.Filled.CheckCircle
                                Maalweer.STEVIG -> Icons.Filled.Warning
                                Maalweer.STILZETTEN -> Icons.Filled.Dangerous
                            }, null, tint = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(oordeel.titel), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }

                    eersteOmslag(n, verwachting)?.let { o ->
                        Row(
                            Modifier.fillMaxWidth().background(Oranje.copy(alpha = 0.15f), RoundedCornerShape(12.dp)).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Autorenew, null)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.omslag_hint, tijdFormaat.format(o.tijd), o.windstreek))
                        }
                    }

                    Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.NotificationsActive, null, tint = Oranje)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.meldingen))
                                Text(stringResource(R.string.meldingen_uitleg), fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(meldingenAan, { aan ->
                                if (aan && !WindMeldingen.magMelden(context) && Build.VERSION.SDK_INT >= 33) {
                                    toestemming.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    meldingenAan = aan
                                    WindMeldingen.zetAan(context, aan)
                                    if (aan) WindMeldingen.plan(context, molen, n, verwachting)
                                }
                            })
                        }
                    }

                    VerwachtingLijst(verwachting, n.richting)
                } else if (fout != null) {
                    Column(Modifier.padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.WifiOff, null, Modifier.size(44.dp))
                        Text(stringResource(R.string.geen_winddata), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(fout!!, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Column(Modifier.padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.wind_ophalen))
                    }
                }
                Text(stringResource(R.string.wind_bron), fontSize = 11.sp, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Zwevende hint onderaan; verdwijnt zodra er gescrold is. Tikken scrolt naar kaart en verwachting.
        AnimatedVisibility(nu != null && scroll.value < 40, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) {
            Button({ scope.launch { scroll.animateScrollTo(scroll.maxValue.coerceAtMost(1100)) } }) {
                Icon(Icons.Filled.KeyboardArrowDown, null)
                Text(stringResource(R.string.meer_kaart), fontWeight = FontWeight.Bold)
            }
        }
    }

    if (meldingGeweigerd) {
        AlertDialog(
            onDismissRequest = { meldingGeweigerd = false },
            title = { Text(stringResource(R.string.meldingen_uit_titel)) },
            text = { Text(stringResource(R.string.meldingen_uit_tekst)) },
            confirmButton = {
                TextButton({
                    meldingGeweigerd = false
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text(stringResource(R.string.instellingen)) }
            },
            dismissButton = { TextButton({ meldingGeweigerd = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** Eerste uur in de komende 12 uur waarop de wind meer dan 45° van nu afwijkt. */
private fun eersteOmslag(nu: WindMoment, verwachting: List<WindMoment>): WindMoment? =
    verwachting.take(12).firstOrNull { it.tijd.isAfter(Instant.now()) && Kompas.verschil(it.richting, nu.richting) > 45 }

/** Kompasroos met een pijl die aangeeft waar de wind VANDAAN komt (daar moet de kap naartoe). */
@Composable
fun WindKompas(richting: Double, modifier: Modifier = Modifier) {
    val tekst = rememberTextMeasurer()
    val lijn = MaterialTheme.colorScheme.onSurfaceVariant
    val vlak = MaterialTheme.colorScheme.surfaceVariant
    val label = stringResource(R.string.kompas_label, Kompas.streek(richting), richting.toInt())
    val letters = (0 until 4).map { Kompas.streek(it * 90.0) }
    val letterKleur = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.semantics { contentDescription = label }) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(vlak, r)
        drawCircle(lijn.copy(alpha = 0.4f), r, style = Stroke(2.dp.toPx()))
        for (i in 0 until 16) {
            rotate(i * 22.5f, c) {
                val lang = i % 4 == 0
                drawLine(lijn.copy(alpha = if (lang) 0.8f else 0.35f),
                    Offset(c.x, c.y - r + 4.dp.toPx()), Offset(c.x, c.y - r + (if (lang) 18 else 11).dp.toPx()),
                    strokeWidth = 2.dp.toPx())
            }
        }
        letters.forEachIndexed { i, l ->
            val hoek = Math.toRadians(i * 90.0)
            val afstand = r - 34.dp.toPx()
            val m = tekst.measure(l, TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = letterKleur))
            drawText(m, topLeft = Offset(
                (c.x + afstand * Math.sin(hoek)).toFloat() - m.size.width / 2,
                (c.y - afstand * Math.cos(hoek)).toFloat() - m.size.height / 2))
        }
        // Wieken in het midden.
        for (i in 0 until 4) {
            rotate(i * 90f + 45f, c) {
                val p = Path().apply {
                    moveTo(c.x - 5.dp.toPx(), c.y)
                    lineTo(c.x - 9.dp.toPx(), c.y - 30.dp.toPx())
                    lineTo(c.x + 9.dp.toPx(), c.y - 30.dp.toPx())
                    lineTo(c.x + 5.dp.toPx(), c.y)
                    close()
                }
                drawPath(p, Oranje)
            }
        }
        drawCircle(Oranje, 6.dp.toPx(), c)
        // Pijl vanaf de windrichting naar het midden.
        rotate(richting.toFloat(), c) {
            val top = c.y - r * 0.62f
            val p = Path().apply {
                moveTo(c.x - 11.dp.toPx(), top - 16.dp.toPx())
                lineTo(c.x, top - 9.dp.toPx())
                lineTo(c.x + 11.dp.toPx(), top - 16.dp.toPx())
                lineTo(c.x, top + 18.dp.toPx())
                close()
            }
            drawPath(p, Color(0xFF007AFF))
        }
    }
}

/** Luchtfoto die vanaf de omgeving inzoomt op de eigen molen, met de windrichting erover. */
@Composable
private fun MolenZoomKaart(molen: Molen, windRichting: Double) {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().height(220.dp).background(Color.Black, RoundedCornerShape(14.dp))) {
        val kaart = remember(molen.id) {
            MapView(context).apply {
                setTileSource(EsriLuchtfoto)
                setMultiTouchControls(true)
                zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                isTilesScaledToDpi = true
                controller.setZoom(11.0)
                controller.setCenter(GeoPoint(molen.lat, molen.lon))
                overlays += Marker(this).apply {
                    position = GeoPoint(molen.lat, molen.lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = molenPin(context)
                    title = molen.naam
                }
            }
        }
        AndroidView({ kaart }, Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).clipToBounds())
        LaunchedEffect(molen.id) {
            kotlinx.coroutines.delay(1500)
            kaart.controller.animateTo(GeoPoint(molen.lat, molen.lon), 18.0, 2500L)
        }
        Column(
            Modifier.align(Alignment.TopEnd).padding(10.dp)
                .background(Color(0xD9007AFF), RoundedCornerShape(10.dp)).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Pijl wijst in de stroomrichting (wind uit ZW → pijl naar NO).
            Icon(Icons.Filled.ArrowUpward, null, Modifier.rotate((windRichting + 180).toFloat()), tint = Color.White)
            Text(stringResource(R.string.wind).lowercase(), color = Color.White, fontSize = 11.sp)
        }
        Text("© Esri", Modifier.align(Alignment.BottomStart).padding(6.dp), color = Color.White, fontSize = 9.sp)
    }
}


/** Esri World Imagery (luchtfoto's), net als de luchtfotolaag in de trackers. */
val EsriLuchtfoto: OnlineTileSourceBase = object : XYTileSource(
    "EsriWorldImagery", 0, 19, 256, ".jpg",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
    "© Esri",
) {
    override fun getTileURLString(index: Long): String =
        baseUrl + MapTileIndex.getZoom(index) + "/" + MapTileIndex.getY(index) + "/" + MapTileIndex.getX(index)
}

@Composable
private fun Tegel(titel: String, waarde: String, onder: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp) {
        Column(Modifier.padding(16.dp)) {
            Text(titel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(waarde, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(onder, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VerwachtingLijst(verwachting: List<WindMoment>, huidigeRichting: Double) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.komende_12), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Spacer(Modifier.height(8.dp))
            val grens = Instant.now().minusSeconds(3600)
            verwachting.filter { it.tijd.isAfter(grens) }.take(12).forEach { m ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tijdFormaat.format(m.tijd), Modifier.width(56.dp))
                    Icon(Icons.Filled.ArrowDownward, null, Modifier.rotate(m.richting.toFloat()),
                        tint = if (Kompas.verschil(m.richting, huidigeRichting) > 45) Oranje else Color(0xFF007AFF))
                    Text(m.windstreek, Modifier.width(48.dp).padding(start = 4.dp))
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.bft, m.beaufort), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.stoten_bft, m.stotenBeaufort), Modifier.width(72.dp),
                        fontSize = 12.sp, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(10.dp).background(Maalweer.oordeel(m).kleur, CircleShape))
                }
                HorizontalDivider()
            }
        }
    }
}
