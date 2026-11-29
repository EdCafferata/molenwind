package info.cafferata.molenwind

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Locale

/** Eenmalige, grove locatiebepaling (alleen tijdens gebruik), gedeeld door de schermen. Verlaat het toestel niet. */
class Locatie private constructor(private val context: Context) {
    var plek by mutableStateOf<Location?>(null)
        private set

    val heeftToestemming: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Vraag de huidige plek op (toestemming moet al gegeven zijn; anders gebeurt er niets). */
    @SuppressLint("MissingPermission")
    fun ververs() {
        if (!heeftToestemming) return
        val lm = context.getSystemService(LocationManager::class.java) ?: return
        val aanbieder = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) } ?: return
        lm.getLastKnownLocation(aanbieder)?.let { if (plek == null) plek = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lm.getCurrentLocation(aanbieder, null, ContextCompat.getMainExecutor(context)) { it?.let { l -> plek = l } }
        } else {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(aanbieder, { plek = it }, context.mainLooper)
        }
    }

    /** Afstand tot een molen in meters (null zonder locatie). */
    fun afstand(tot: Molen): Float? = plek?.let { p ->
        val uit = FloatArray(1)
        Location.distanceBetween(p.latitude, p.longitude, tot.lat, tot.lon, uit)
        uit[0]
    }

    companion object {
        @Volatile private var instantie: Locatie? = null
        fun van(context: Context): Locatie =
            instantie ?: synchronized(this) { instantie ?: Locatie(context.applicationContext).also { instantie = it } }
    }
}

fun Float.leesbaar(): String =
    if (this < 1000) "${(Math.round(this / 50.0) * 50)} m" else String.format(Locale.getDefault(), "%.1f km", this / 1000)
