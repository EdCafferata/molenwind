package info.cafferata.molenwind

import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningstijdenTest {
    private val t = Openingstijden("Apr-Oct Tu-Su 09:00-16:30; Mar Su 12:00-16:00; PH off")

    @Test fun leestAlles() = assertTrue(t.volledigGelezen)

    @Test fun openInZomerOpDinsdag() =
        assertEquals(true, t.isOpen(LocalDateTime.of(2026, 6, 2, 10, 0)))   // dinsdag

    @Test fun dichtOpMaandag() =
        assertEquals(false, t.isOpen(LocalDateTime.of(2026, 6, 1, 10, 0)))  // maandag

    @Test fun maartAlleenZondag() {
        assertEquals(true, t.isOpen(LocalDateTime.of(2026, 3, 1, 13, 0)))   // zondag
        assertEquals(false, t.isOpen(LocalDateTime.of(2026, 3, 3, 13, 0)))  // dinsdag
    }

    @Test fun omloopNovMrt() {
        val w = Openingstijden("Nov-Mar Sa 10:00-12:00")
        assertEquals(true, w.isOpen(LocalDateTime.of(2026, 1, 3, 11, 0)))   // zaterdag januari
        // Eén reeks over de jaargrens (de punt achter de afkorting verschilt per Java-versie).
        assertTrue(w.leesbareRegels("gesloten", Locale("nl")).first().matches(Regex("nov\\.?–mrt\\.? · za · 10:00–12:00")))
    }

    @Test fun opmerkingApart() {
        val o = Openingstijden("Sa 10:00-16:00 \"bij voldoende wind\"")
        assertEquals("bij voldoende wind", o.opmerking)
        assertTrue(o.volledigGelezen)
    }

    @Test fun onleesbaarGeeftNull() {
        val o = Openingstijden("op afspraak")
        assertFalse(o.volledigGelezen)
        assertNull(o.isOpen())
    }

    @Test fun beaufortGrenzen() {
        assertEquals(0, Beaufort.van(0.2)); assertEquals(3, Beaufort.van(3.8)); assertEquals(12, Beaufort.van(40.0))
    }

    @Test fun kompasVerschil() {
        assertEquals(20.0, Kompas.verschil(350.0, 10.0), 0.001)
        assertEquals(180.0, Kompas.verschil(0.0, 180.0), 0.001)
    }
}
