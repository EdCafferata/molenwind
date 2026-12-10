package info.cafferata.molenwind

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.text.Collator

/** Eén molen uit de RCE-molendataset (publiek domein), voorbewerkt naar molens.json (gedeeld met iOS). */
data class Molen(
    val id: String,          // Ten Bruggencate-nummer
    val naam: String,
    val plaats: String,
    val categorie: String,   // windmolen, watermolen, ...
    val functie: String,     // korenmolen, poldermolen, ...
    val type: String,        // stellingmolen, grondzeiler, ...
    val bouwjaar: String,
    val lat: Double,
    val lon: Double,
    val foto: String,
    val fotograaf: String,
    val link: String,
    /** Openingstijden in OSM-notatie (alleen als ze in OpenStreetMap staan). */
    val open: String?,
    /** Eigen website van de molen (uit OpenStreetMap). */
    val web: String?,
    /** OpenStreetMap-object ("node/123"). */
    val osm: String?,
    /** Rijksmonumentnummer (RCE), voor een link naar het Rijksmonumentenregister bij de foto-credit. */
    val rm: String?,
) {
    val isWindmolen get() = categorie == "windmolen"
    val openingstijden get() = open?.let { Openingstijden(it) }
    val osmUrl get() = osm?.let { "https://www.openstreetmap.org/$it" }
    val monumentUrl get() = rm?.let { "https://monumentenregister.cultureelerfgoed.nl/monumenten/$it" }
}

/** Functie in de taal van het toestel (korenmolen → corn mill, ...). */
fun Molen.functieLokaal(context: Context): String {
    val res = when (functie) {
        "korenmolen" -> R.string.functie_korenmolen
        "poldermolen" -> R.string.functie_poldermolen
        "zaagmolen" -> R.string.functie_zaagmolen
        "industriemolen" -> R.string.functie_industriemolen
        "koren-/industriemolen" -> R.string.functie_koren_industriemolen
        "koren-/zaagmolen" -> R.string.functie_koren_zaagmolen
        "onbekend" -> R.string.functie_onbekend
        else -> return functie
    }
    return context.getString(res)
}

/** Alle molens + de gekozen "mijn molen" (bewaard tussen sessies). */
class MolenStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("molenwind", Context.MODE_PRIVATE)

    val molens: List<Molen> = laad(context)
    val windmolens: List<Molen> = molens.filter { it.isWindmolen }

    var mijnMolenId by mutableStateOf(prefs.getString(KEY_MIJN_MOLEN, null))
        private set

    fun kies(molen: Molen) {
        mijnMolenId = molen.id
        prefs.edit().putString(KEY_MIJN_MOLEN, molen.id).apply()
    }

    val mijnMolen: Molen? get() = molens.firstOrNull { it.id == mijnMolenId }

    companion object {
        private const val KEY_MIJN_MOLEN = "mijnMolenID"
        @Volatile private var instantie: MolenStore? = null
        fun van(context: Context): MolenStore =
            instantie ?: synchronized(this) { instantie ?: MolenStore(context.applicationContext).also { instantie = it } }

        private fun laad(context: Context): List<Molen> {
            val json = context.assets.open("molens.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            val collator = Collator.getInstance()
            fun org.json.JSONObject.optNull(k: String) = if (has(k) && !isNull(k)) getString(k) else null
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Molen(
                    id = o.getString("id"), naam = o.getString("naam"), plaats = o.getString("plaats"),
                    categorie = o.getString("categorie"), functie = o.getString("functie"), type = o.getString("type"),
                    bouwjaar = o.getString("bouwjaar"), lat = o.getDouble("lat"), lon = o.getDouble("lon"),
                    foto = o.getString("foto"), fotograaf = o.getString("fotograaf"), link = o.getString("link"),
                    open = o.optNull("open"), web = o.optNull("web"), osm = o.optNull("osm"), rm = o.optNull("rm"),
                )
            }.sortedWith { a, b -> collator.compare(a.naam, b.naam) }
        }
    }
}
