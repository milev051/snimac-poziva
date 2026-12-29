package studio.room211.pozivi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Naslov poziva nosi ime, a dnevnik poziva se ne poklapa: ime mora u prepis. */
class ImeUPrepisuTest {
    private fun poziv(naziv: String, izvor: String = Poziv.IZVOR_APLIKACIJA, id: String = "app:poziv_1.wav") =
        Poziv(id, "file:///x", naziv, 100_000, 169_000, izvor, Poziv.STATUS_GOTOVO,
            "[00:01] Sagovornik: Halo.\n[00:03] Ja: Zdravo.\n[00:05] Sagovornik: Kako si?")

    @Test
    fun imeIzNaslovaKadDnevnikNemaPoklapanje() {
        val p = poziv("Petar Probić")
        val daleko = ZapisPoziva(pocetak = 900_000, trajanje = 40_000, ime = "Neko Drugi", broj = "5550100")
        val izDnevnika = Sagovornici.poklapanje(VremeSnimka(p.vreme, p.trajanjeMs, izAplikacije = true), listOf(daleko))
        assertNull(izDnevnika)
        val ime = izDnevnika?.ime ?: SistemskiSnimci.imeIzNaslova(p)
        assertEquals("[00:01] Petar Probić: Halo.\n[00:03] Ja: Zdravo.\n[00:05] Petar Probić: Kako si?",
            OznakeGovornika.prikazi(p.tekst, ime))
    }

    @Test
    fun opstiNasloviNisuIme() {
        for (n in listOf("Poziv", "", " ", "snimak", "Snimak 12", "Call recording", "20241021_101500", "241021 101500",
            "2024-10-21 10.15", "20241021101500", "-1", "-2", "Nepoznat broj", "Privatan broj", "audio (3)", "Sagovornik", "Ja"))
            assertNull(n, SistemskiSnimci.imeIzNaslova(poziv(n)))
        for (n in listOf("Mama", "Petar Probić", "+381 60 0000000", "Petar 2", "Ћирило")) {
            assertEquals(n, SistemskiSnimci.imeIzNaslova(poziv(n)))
            assertEquals(n, SistemskiSnimci.imeIzNaslova(poziv(n, Poziv.IZVOR_SISTEM, "sistem:7")))
        }
    }

    @Test
    fun uvezenFajlSamoSaNazivomSnimaca() {
        fun uvoz(ime: String) = SistemskiSnimci.imeIzNaslova(
            poziv(SistemskiSnimci.naziv(ime), Poziv.IZVOR_UVOZ, "uvoz:uvoz_1700000000000_$ime"))
        assertEquals("Petar Probić", uvoz("Call recording Petar Probić_241021_101500.m4a"))
        assertNull(uvoz("Sastanak sa timom.m4a"))
        assertNull(uvoz("PTT-20241021-WA0001.opus"))
        assertNull(uvoz("Call recording_241021_101500.m4a"))
    }

    @Test
    fun nasSnimakSePoklapaIKadTelefonZvoni() {
        val snimak = VremeSnimka(100_000, 80_000, izAplikacije = true)
        val odlazni = ZapisPoziva(99_500, 55_000, "A", null, dolazni = false)      // zvonilo 25 s, u snimku
        assertEquals(odlazni, Sagovornici.poklapanje(snimak, listOf(odlazni)))
        val dolazni = ZapisPoziva(82_000, 79_000, "B", null, dolazni = true)        // zvonilo 18 s pre snimka
        assertEquals(dolazni, Sagovornici.poklapanje(snimak, listOf(dolazni)))
        assertNull(Sagovornici.poklapanje(snimak, listOf(dolazni.copy(trajanje = 40_000))))
        assertNull(Sagovornici.poklapanje(snimak, listOf(odlazni.copy(pocetak = 70_000))))
        assertNull("dva moguća poziva", Sagovornici.poklapanje(snimak, listOf(odlazni, dolazni)))
    }

    @Test
    fun zamenaGovornika() {
        val t = poziv("x").tekst
        assertTrue(OznakeGovornika.moguDaSeZamene(t))
        assertEquals("[00:01] Ja: Halo.\n[00:03] Sagovornik: Zdravo.\n[00:05] Ja: Kako si?", OznakeGovornika.zameni(t))
        assertEquals(t, OznakeGovornika.zameni(OznakeGovornika.zameni(t)))
        assertTrue(!OznakeGovornika.moguDaSeZamene("[00:01] Sagovornik 1: a\n[00:02] Ja: b"))
    }
}
