package info.cafferata.molenwind

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Windwaarde op één moment: snelheid en stoten in m/s, richting in graden (waar de wind VANDAAN komt). */
data class WindMoment(val tijd: Instant, val snelheid: Double, val richting: Double, val stoten: Double) {
    val beaufort get() = Beaufort.van(snelheid)
    val stotenBeaufort get() = Beaufort.van(stoten)
    val windstreek get() = Kompas.streek(richting)
}

object Beaufort {
    /** Bovengrenzen (m/s) per Beaufort-klasse 0...11; daarboven 12. */
    private val grenzen = doubleArrayOf(0.3, 1.6, 3.4, 5.5, 8.0, 10.8, 13.9, 17.2, 20.8, 24.5, 28.5, 32.7)
    fun van(ms: Double): Int = grenzen.indexOfFirst { ms < it }.let { if (it < 0) 12 else it }

    /** String-resource per klasse (zelfde indeling als iOS). */
    val namen = intArrayOf(
        R.string.bft_0, R.string.bft_1, R.string.bft_1, R.string.bft_3, R.string.bft_3, R.string.bft_5,
        R.string.bft_6, R.string.bft_7, R.string.bft_8, R.string.bft_9, R.string.bft_10, R.string.bft_11, R.string.bft_12,
    )
}

object Kompas {
    /** 16 windstreken per taal (Nederlands is de bron: N, O, Z, W). */
    private val streken = mapOf(
        "nl" to listOf("N", "NNO", "NO", "ONO", "O", "OZO", "ZO", "ZZO", "Z", "ZZW", "ZW", "WZW", "W", "WNW", "NW", "NNW"),
        "en" to listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"),
        "de" to listOf("N", "NNO", "NO", "ONO", "O", "OSO", "SO", "SSO", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"),
        "fr" to listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSO", "SO", "OSO", "O", "ONO", "NO", "NNO"),
        "es" to listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSO", "SO", "OSO", "O", "ONO", "NO", "NNO"),
    )

    fun streek(graden: Double): String {
        val i = (((graden % 360) + 360 + 11.25) / 22.5).toInt() % 16
        return (streken[Locale.getDefault().language] ?: streken.getValue("en"))[i]
    }

    /** Kleinste hoekverschil (0...180) tussen twee richtingen. */
    fun verschil(a: Double, b: Double): Double {
        val d = abs(a - b) % 360
        return if (d > 180) 360 - d else d
    }
}

/** Maalweer-oordeel (Gilde: malen tot ~Bft 7). Alleen een hulpmiddel — de molenaar beslist zelf. */
enum class Maalweer(val titel: Int, val kleur: Color) {
    TE_WEINIG_WIND(R.string.maal_te_weinig, Color(0xFF8E8E93)),
    MAALWEER(R.string.maal_goed, Color(0xFF34C759)),
    STEVIG(R.string.maal_stevig, Color(0xFFFF9500)),
    STILZETTEN(R.string.maal_stil, Color(0xFFFF3B30));

    companion object {
        fun oordeel(m: WindMoment): Maalweer = when (maxOf(m.beaufort, m.stotenBeaufort - 1)) {
            in Int.MIN_VALUE..1 -> TE_WEINIG_WIND
            in 2..5 -> MAALWEER
            in 6..7 -> STEVIG
            else -> STILZETTEN
        }
    }
}

/** Windvoorspelling bij Open-Meteo met het KNMI Harmonie-model (2 km), zonder API-sleutel. Data: CC-BY 4.0. */
object WindService {
    data class Resultaat(val nu: WindMoment, val verwachting: List<WindMoment>)

    private val zone = ZoneId.of("Europe/Amsterdam")
    private val formaat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    private fun tijd(s: String) = LocalDateTime.parse(s, formaat).atZone(zone).toInstant()

    /** Blokkerend: aanroepen vanaf een achtergrond-thread (Dispatchers.IO). */
    fun haal(lat: Double, lon: Double): Resultaat {
        val velden = "wind_speed_10m,wind_direction_10m,wind_gusts_10m"
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=$velden&hourly=$velden&wind_speed_unit=ms&forecast_hours=24" +
                "&timezone=Europe%2FAmsterdam&models=knmi_seamless"
        )
        val verbinding = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
        }
        val tekst = try {
            if (verbinding.responseCode != 200) error("HTTP ${verbinding.responseCode}")
            verbinding.inputStream.bufferedReader().use { it.readText() }
        } finally {
            verbinding.disconnect()
        }
        val a = JSONObject(tekst)
        val c = a.getJSONObject("current")
        val nu = WindMoment(
            tijd(c.getString("time")), c.getDouble("wind_speed_10m"),
            c.getDouble("wind_direction_10m"), c.getDouble("wind_gusts_10m"),
        )
        val h = a.getJSONObject("hourly")
        val t = h.getJSONArray("time")
        val s = h.getJSONArray("wind_speed_10m")
        val r = h.getJSONArray("wind_direction_10m")
        val g = h.getJSONArray("wind_gusts_10m")
        val verwachting = (0 until t.length()).mapNotNull { i ->
            if (s.isNull(i) || r.isNull(i) || g.isNull(i)) null
            else WindMoment(tijd(t.getString(i)), s.getDouble(i), r.getDouble(i), g.getDouble(i))
        }
        return Resultaat(nu, verwachting)
    }
}
