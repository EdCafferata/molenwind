package info.cafferata.molenwind

import java.text.DateFormatSymbols
import java.time.LocalDateTime
import java.util.Locale

/**
 * Eenvoudige lezer voor de OpenStreetMap-notatie `opening_hours`
 * (bijv. "Apr-Oct Tu-Su 09:00-16:30; Mar Su 12:00-16:00; PH off").
 * Zelfde regels als de iOS-versie; wat niet te lezen is, tonen we als ruwe tekst.
 */
class Openingstijden(val ruw: String) {
    data class Regel(val maanden: Set<Int>?, val dagen: Set<Int>?, val tijden: List<IntRange>)

    val regels: List<Regel>
    val opmerking: String?
    val volledigGelezen: Boolean

    init {
        var opm: String? = null
        val lijst = mutableListOf<Regel>()
        var alles = true
        for (deel in ruw.split(";")) {
            var s = deel.trim()
            val q1 = s.indexOf('"')
            if (q1 >= 0) {
                val q2 = s.indexOf('"', q1 + 1)
                if (q2 > q1) {
                    opm = s.substring(q1 + 1, q2)
                    s = (s.substring(0, q1) + s.substring(q2 + 1)).trim()
                }
            }
            if (s.isEmpty() || s.startsWith("PH")) continue
            val r = leesRegel(s)
            if (r != null) lijst += r else alles = false
        }
        regels = lijst
        opmerking = opm
        volledigGelezen = alles && lijst.isNotEmpty()
    }

    /** Tijden voor een datum (latere regels overschrijven eerdere, zoals in OSM). 1 = maandag. */
    fun tijden(maand: Int, dag: Int): List<IntRange> {
        var resultaat = emptyList<IntRange>()
        for (r in regels) {
            if ((r.maanden?.contains(maand) ?: true) && (r.dagen?.contains(dag) ?: true)) resultaat = r.tijden
        }
        return resultaat
    }

    /** Nu open? null als de tijden niet (volledig) te lezen zijn. */
    fun isOpen(nu: LocalDateTime = LocalDateTime.now()): Boolean? {
        if (!volledigGelezen) return null
        val min = nu.hour * 60 + nu.minute
        return tijden(nu.monthValue, nu.dayOfWeek.value).any { min in it }
    }

    /** Leesbare regels in de taal van het toestel, bijv. "apr.–okt. · di–zo · 09:00–16:30". */
    fun leesbareRegels(gesloten: String, locale: Locale = Locale.getDefault()): List<String> {
        if (!volledigGelezen) return listOf(ruw.replace("\"", ""))
        val sym = DateFormatSymbols.getInstance(locale)
        val dagen = sym.shortWeekdays     // [_, zo, ma, ...] (index 1 = zondag)
        val maanden = sym.shortMonths
        fun dagNaam(d: Int) = dagen[if (d == 7) 1 else d + 1]
        fun reeks(set: Set<Int>, max: Int, naam: (Int) -> String): String {
            if (set.size == max) return ""
            val begin = set.sorted().firstOrNull { !set.contains(if (it == 1) max else it - 1) } ?: set.min()
            val gesorteerd = set.sortedBy { (it - begin + max) % max }
            val stukken = mutableListOf<String>()
            var start = gesorteerd[0]; var vorige = gesorteerd[0]
            for (x in gesorteerd.drop(1)) {
                if (x == vorige % max + 1) { vorige = x; continue }
                stukken += if (start == vorige) naam(start) else "${naam(start)}–${naam(vorige)}"
                start = x; vorige = x
            }
            stukken += if (start == vorige) naam(start) else "${naam(start)}–${naam(vorige)}"
            return stukken.joinToString(", ")
        }
        fun tijd(m: Int) = "%02d:%02d".format(m / 60, m % 60)
        return regels.map { r ->
            val delen = mutableListOf<String>()
            r.maanden?.let { delen += reeks(it, 12) { m -> maanden[m - 1] } }
            r.dagen?.let { delen += reeks(it, 7, ::dagNaam) }
            delen += if (r.tijden.isEmpty()) gesloten
            else r.tijden.joinToString(", ") { "${tijd(it.first)}–${tijd(it.last)}" }
            delen.filter { it.isNotEmpty() }.joinToString(" · ")
        }
    }

    companion object {
        private val dagCodes = mapOf("Mo" to 1, "Tu" to 2, "We" to 3, "Th" to 4, "Fr" to 5, "Sa" to 6, "Su" to 7)
        private val maandCodes = mapOf(
            "Jan" to 1, "Feb" to 2, "Mar" to 3, "Apr" to 4, "May" to 5, "Jun" to 6,
            "Jul" to 7, "Aug" to 8, "Sep" to 9, "Oct" to 10, "Nov" to 11, "Dec" to 12,
        )

        private fun leesRegel(s: String): Regel? {
            var maanden: Set<Int>? = null
            var dagen: Set<Int>? = null
            var tijden = mutableListOf<IntRange>()
            var gesloten = false
            for (token in s.replace(" - ", "-").split(" ").filter { it.isNotEmpty() }) {
                if (token == "off" || token == "closed") { gesloten = true; continue }
                leesTijden(token)?.let { tijden.addAll(it); continue }
                leesLijst(token, maandCodes, 12)?.let { maanden = (maanden ?: emptySet()) + it; continue }
                leesLijst(token, dagCodes, 7)?.let { dagen = (dagen ?: emptySet()) + it; continue }
                return null
            }
            if (gesloten) tijden = mutableListOf() else if (tijden.isEmpty()) return null
            return Regel(maanden, dagen, tijden)
        }

        private fun leesLijst(token: String, codes: Map<String, Int>, max: Int): Set<Int>? {
            val set = mutableSetOf<Int>()
            for (stuk in token.split(",")) {
                val delen = stuk.split("-")
                val a = codes[delen[0]] ?: return null
                if (delen.size == 1) { set += a; continue }
                if (delen.size != 2) return null
                val b = codes[delen[1]] ?: return null
                var i = a
                while (true) { set += i; if (i == b) break; i = i % max + 1 }
            }
            return set.ifEmpty { null }
        }

        private fun leesTijden(token: String): List<IntRange>? {
            val uit = mutableListOf<IntRange>()
            for (stuk in token.split(",")) {
                val d = stuk.split("-")
                if (d.size != 2) return null
                val a = minuten(d[0]) ?: return null
                val b = minuten(d[1]) ?: return null
                if (a >= b) return null
                uit += a..b
            }
            return uit.ifEmpty { null }
        }

        private fun minuten(s: String): Int? {
            val d = s.split(":")
            if (d.size != 2) return null
            val h = d[0].toIntOrNull() ?: return null
            val m = d[1].toIntOrNull() ?: return null
            if (h !in 0..24 || m !in 0..59) return null
            return h * 60 + m
        }
    }
}
