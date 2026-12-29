package studio.room211.pozivi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SagovorniciTest {
    private val zapis = ZapisPoziva(100_000, 55_000, "Kontakt A", "5550100")

    @Test
    fun menjaSamoOznakuNaPocetkuRedaICuvaVremeIZnake() {
        val original = "[00:00] Ja: Moj sagovornik kaže „Sagovornik: ćao“.\r\n" +
            "[00:02] Sagovornik: Da.\r\n[00:04] **Sagovornik:** Čujem.\n" +
            "**[01:05] Sagovornik:** Evo.\nSagovornik: Dobro.\nSagovornik, javi se."
        val ime = "Željka O’Test & " + '$' + "\\"
        val ocekivano = "[00:00] Ja: Moj sagovornik kaže „Sagovornik: ćao“.\r\n" +
            "[00:02] $ime: Da.\r\n[00:04] **$ime:** Čujem.\n" +
            "**[01:05] $ime:** Evo.\n$ime: Dobro.\nSagovornik, javi se."
        assertEquals(ocekivano, OznakeGovornika.prikazi(original, ime))
    }

    @Test
    fun viseSagovornikaOstavljaSveOznake() {
        val original = "[00:01] Sagovornik 1: Halo.\n[00:02] **Sagovornik 2:** Halo.\nSagovornik: Da."
        assertEquals(original, OznakeGovornika.prikazi(original, "Kontakt A"))
    }

    @Test
    fun nepoznatIliNeispravanIdentitetOstavljaOriginal() {
        val original = "[00:01] Sagovornik: Halo."
        assertEquals(original, OznakeGovornika.prikazi(original, null))
        assertEquals(original, OznakeGovornika.prikazi(original, "Kontakt\nJa"))
        assertNull(zapis.copy(ime = null, broj = "-1").oznakaImeIliBroj { error("Nema broja za pretragu") })
        assertNull(zapis.copy(prikazDozvoljen = false).oznakaImeIliBroj { error("Prikaz je zabranjen") })
    }

    @Test
    fun kontaktIzDnevnikaPaImenikaPaBroj() {
        assertEquals("Kontakt A", zapis.oznakaImeIliBroj { error("Ime postoji u dnevniku") })
        val bezImena = zapis.copy(ime = " ")
        assertEquals("Kontakt B", bezImena.oznakaImeIliBroj { broj ->
            assertEquals("5550100", broj)
            "Kontakt B"
        })
        val broj = bezImena.oznakaImeIliBroj { null }
        assertEquals("5550100", broj)
        assertEquals("[00:01] 5550100: Halo.", OznakeGovornika.prikazi("[00:01] Sagovornik: Halo.", broj))
    }

    @Test
    fun jedanBlizakPozivSaOdgovarajucimTrajanjem() {
        val snimak = VremeSnimka(102_000, 56_000)
        val pogresnoTrajanje = zapis.copy(pocetak = 102_000, trajanje = 15_000, ime = "Kontakt B")
        assertEquals(zapis, Sagovornici.poklapanje(snimak, listOf(pogresnoTrajanje, zapis)))
        assertNull(Sagovornici.poklapanje(snimak, listOf(pogresnoTrajanje)))
    }

    @Test
    fun dvaPribliznaPozivaOstavljajuSagovornikaCakIKadJeJedanBlizi() {
        val snimak = VremeSnimka(100_000, 55_000)
        val drugi = zapis.copy(pocetak = 103_000, ime = null, broj = null)
        assertNull(Sagovornici.poklapanje(snimak, listOf(zapis, drugi)))
    }

    @Test
    fun krajSistemskogSnimkaSeNeTumaciKaoPocetakPoziva() {
        val snimak = VremeSnimka(157_000, 55_000, vremeZavrsetka = true)
        val naredni = zapis.copy(pocetak = 157_000, ime = "Kontakt B")
        assertEquals(zapis, Sagovornici.poklapanje(snimak, listOf(naredni, zapis)))
        assertNull(Sagovornici.poklapanje(snimak.copy(vreme = 166_000), listOf(zapis)))
    }

    @Test
    fun samoPrepoznatljivoImeFajlaDajeVremeZaPovezivanje() {
        val zona = ZoneId.of("UTC")
        val vreme = Instant.parse("2024-10-21T10:15:00Z").toEpochMilli()
        assertEquals(VremeSnimka(vreme, 55_000),
            SistemskiSnimci.vremeIzImena("Call recording Kontakt A_241021_101500.m4a", 55_000, zona))
        assertEquals(VremeSnimka(vreme, 55_000, brojIzFajla = "5550100"),
            SistemskiSnimci.vremeIzImena("Snimak poziva 5550100_20241021_101500.m4a", 55_000, zona))
        assertNull(SistemskiSnimci.vremeIzImena("Kontakt A_241021_101500.m4a", 55_000, zona))
        assertNull(SistemskiSnimci.vremeIzImena("Call recording Kontakt A_241032_101500.m4a", 55_000, zona))
        assertNull(SistemskiSnimci.vremeIzImena("Call recording Kontakt A_241027_023000.m4a", 55_000, ZoneId.of("Europe/Belgrade")))
    }

    @Test
    fun brojIzFajlaMoraDaSeSlazeSaDnevnikom() {
        val snimak = VremeSnimka(100_000, 55_000, brojIzFajla = "5550100")
        assertEquals(zapis, Sagovornici.poklapanje(snimak, listOf(zapis)))
        assertNull(Sagovornici.poklapanje(snimak, listOf(zapis.copy(broj = "5550101"))))
    }

    @Test
    fun nepoznatoImeSistemskogFajlaTraziUskladjeneDatumeIRealnoTrajanje() {
        assertEquals(VremeSnimka(155_000, 55_000, vremeZavrsetka = true),
            SistemskiSnimci.vremeSistemskog("audio.m4a", 157_000, 155_000, 55_000))
        assertNull(SistemskiSnimci.vremeSistemskog("audio.m4a", 170_000, 155_000, 55_000))
        assertNull(SistemskiSnimci.vremeSistemskog("audio.m4a", 157_000, 155_000, 0))
    }

    @Test
    fun stariPrepisSePrikazujeSaImenomSaSacuvanimOriginalom() {
        val json = """[{"id":"app:stari","izvor":"aplikacija","tekst":"[00:12] Sagovornik: Halo."}]"""
        val stari = Pozivi.izTeksta(json).single()
        assertEquals("[00:12] Kontakt A: Halo.", OznakeGovornika.prikazi(stari.tekst, "Kontakt A"))
        assertEquals("[00:12] Sagovornik: Halo.", Pozivi.izTeksta(Pozivi.uTekst(listOf(stari))).single().tekst)
    }
}
