package info.cafferata.molenwind

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import kotlin.math.floor

/** Toeristenstand: alle windmolens op de kaart, geclusterd bij uitzoomen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KaartScherm(modifier: Modifier) {
    val context = LocalContext.current
    val store = remember { MolenStore.van(context) }
    val locatie = remember { Locatie.van(context) }
    var geselecteerd by remember { mutableStateOf<Molen?>(null) }
    var ingezoomd by remember { mutableStateOf(false) }

    val kaart = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 6.0
            controller.setZoom(7.6)
            controller.setCenter(GeoPoint(52.2, 5.3))
        }
    }
    val clusters = remember { MolenClusters(context, kaart, store.windmolens) { geselecteerd = it } }

    val vraag = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) locatie.ververs() }
    LaunchedEffect(Unit) {
        if (locatie.heeftToestemming) locatie.ververs() else vraag.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    // Toon eerst heel Nederland; zodra de locatie bekend is (en na 2,5 s) inzoomen op de 5 dichtstbijzijnde molens.
    LaunchedEffect(Unit) {
        delay(2500)
        snapshotFlow { locatie.plek }.collect { plek ->
            if (plek == null || ingezoomd) return@collect
            ingezoomd = true
            if (locatie.heeftToestemming) {
                kaart.overlays += MyLocationNewOverlay(GpsMyLocationProvider(context), kaart).apply { enableMyLocation() }
            }
            val dichtbij = store.windmolens.sortedBy { locatie.afstand(it) ?: Float.MAX_VALUE }.take(5)
            val punten = dichtbij.map { GeoPoint(it.lat, it.lon) } + GeoPoint(plek.latitude, plek.longitude)
            kaart.zoomToBoundingBox(BoundingBox.fromGeoPoints(punten).increaseByScale(1.4f), true, 80)
        }
    }
    DisposableEffect(Unit) { onDispose { kaart.onDetach() } }

    // Debug: `--es toonMolen <TBGC-nummer>` opent direct een molenpagina (screenshots/tests).
    val activiteit = context as? android.app.Activity
    LaunchedEffect(Unit) {
        activiteit?.intent?.getStringExtra("toonMolen")?.let { id -> geselecteerd = store.molens.firstOrNull { it.id == id } }
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.ontdek_molens)) }, windowInsets = WindowInsets(0))
        Box(Modifier.fillMaxSize()) {
            AndroidView({ kaart.also { clusters.toon() } }, Modifier.fillMaxSize().clipToBounds())
            Text("© OpenStreetMap", Modifier.align(Alignment.BottomEnd).padding(6.dp), fontSize = 10.sp)
        }
    }

    geselecteerd?.let { molen ->
        ModalBottomSheet(
            onDismissRequest = { geselecteerd = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            MolenDetail(molen, onSluit = { geselecteerd = null })
        }
    }
}


/**
 * Eenvoudige rasterclustering: osmdroid heeft zelf geen clustering (zoals MKMapView wel).
 * Na elke zoom/verschuiving worden de molens in beeld per rastervak samengevoegd.
 */
private class MolenClusters(
    private val context: Context,
    private val kaart: MapView,
    private val molens: List<Molen>,
    private val tik: (Molen) -> Unit,
) {
    private val markers = mutableListOf<Marker>()
    private val enkelPin by lazy { molenPin(context) }
    private val clusterIconen = mutableMapOf<Int, Drawable>()
    private var gepland = false

    init {
        kaart.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean { plan(); return false }
            override fun onZoom(event: ZoomEvent?): Boolean { plan(); return false }
        })
    }

    private fun plan() {
        if (gepland) return
        gepland = true
        kaart.postDelayed({ gepland = false; toon() }, 120)
    }

    fun toon() {
        if (kaart.width == 0) { kaart.post { toon() }; return }
        val box = kaart.boundingBox
        val zoom = kaart.zoomLevelDouble
        // Rastervak ~ 64 dp op het scherm, zodat de clusterbollen (40–46 dp) elkaar niet overlappen.
        val graadPerPixel = (box.lonEast - box.lonWest) / kaart.width.coerceAtLeast(1)
        val vak = (graadPerPixel * 64 * context.resources.displayMetrics.density).coerceAtLeast(1e-6)
        val marge = vak
        val inBeeld = molens.filter {
            it.lat in (box.latSouth - marge)..(box.latNorth + marge) && it.lon in (box.lonWest - marge)..(box.lonEast + marge)
        }
        val groepen = if (zoom >= 14.5) inBeeld.map { listOf(it) }
        else inBeeld.groupBy { Pair(floor(it.lat / vak).toLong(), floor(it.lon / vak).toLong()) }.values.toList()

        kaart.overlays.removeAll(markers)
        markers.clear()
        for (groep in groepen) {
            val m = Marker(kaart)
            if (groep.size == 1) {
                val molen = groep[0]
                m.position = GeoPoint(molen.lat, molen.lon)
                m.icon = enkelPin
                m.title = molen.naam
                m.setOnMarkerClickListener { _, _ -> tik(molen); true }
            } else {
                m.position = GeoPoint(groep.map { it.lat }.average(), groep.map { it.lon }.average())
                m.icon = clusterIconen.getOrPut(groep.size) { clusterIcoon(context, groep.size) }
                m.setOnMarkerClickListener { _, kv ->
                    // Inzoomen op het cluster.
                    kv.zoomToBoundingBox(BoundingBox.fromGeoPoints(groep.map { GeoPoint(it.lat, it.lon) }).increaseByScale(1.5f), true)
                    true
                }
            }
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            m.infoWindow = null
            markers += m
        }
        kaart.overlays.addAll(0.coerceAtMost(kaart.overlays.size), markers)
        kaart.invalidate()
    }
}

/** Oranje rondje met wieken (molenpin). */
fun molenPin(context: Context): Drawable {
    val d = context.resources.displayMetrics.density
    val s = (34 * d).toInt()
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt(); c.drawCircle(s / 2f, s / 2f, s / 2f, p)
    p.color = 0xFFFF9500.toInt(); c.drawCircle(s / 2f, s / 2f, s / 2f - 2 * d, p)
    p.color = 0xFFFFFFFF.toInt()
    for (i in 0 until 4) {
        c.save(); c.rotate(i * 90f + 45f, s / 2f, s / 2f)
        val pad = Path().apply {
            moveTo(s / 2f - 2 * d, s / 2f); lineTo(s / 2f - 4 * d, s / 2f - 11 * d)
            lineTo(s / 2f + 4 * d, s / 2f - 11 * d); lineTo(s / 2f + 2 * d, s / 2f); close()
        }
        c.drawPath(pad, p); c.restore()
    }
    return BitmapDrawable(context.resources, bmp)
}

/** Oranje cluster-bol met het aantal molens. */
private fun clusterIcoon(context: Context, aantal: Int): Drawable {
    val d = context.resources.displayMetrics.density
    val s = ((if (aantal >= 100) 46 else 40) * d).toInt()
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt(); c.drawCircle(s / 2f, s / 2f, s / 2f, p)
    p.color = 0xFFFF9500.toInt(); c.drawCircle(s / 2f, s / 2f, s / 2f - 2.5f * d, p)
    p.color = 0xFFFFFFFF.toInt(); p.textAlign = Paint.Align.CENTER; p.textSize = 14 * d; p.typeface = Typeface.DEFAULT_BOLD
    c.drawText("$aantal", s / 2f, s / 2f - (p.descent() + p.ascent()) / 2, p)
    return BitmapDrawable(context.resources, bmp)
}
