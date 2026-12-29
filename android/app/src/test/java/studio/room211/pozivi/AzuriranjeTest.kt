package studio.room211.pozivi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import studio.room211.pozivi.KorakAzuriranja.*
import studio.room211.pozivi.StanjeAzuriranja.*

class AzuriranjeTest {
    @Test
    fun objavaJeNovijaOdJavneILokalne() {
        assertTrue(Azuriranje.novije("1.4", "v1.6"))
        assertTrue(Azuriranje.novije("1.5", "v1.6"))
        assertFalse(Azuriranje.novije("1.6", "v1.6"))
        assertTrue(Azuriranje.novije("1.9", "v1.10"))
        assertFalse(Azuriranje.novije("1.10", "v1.9"))
    }

    @Test
    fun dugmePrikazujeInstaliranuVerzijuIStanje() {
        fun dugme(stanje: StanjeAzuriranja, dozvola: Boolean = true, posao: Boolean = false) =
            tekstAzuriranja("1.5", stanje, "v1.6", 42, dozvola, posao, false)

        assertEquals("Verzija 1.5\nProveri ažuriranja", dugme(POCETNO))
        assertEquals("Verzija 1.5\nProveravam…", dugme(PROVERA))
        assertEquals("Verzija 1.5\nImaš najnoviju verziju", dugme(AZURNO))
        assertEquals("Verzija 1.5\nDostupna verzija v1.6", dugme(NOVO))
        assertTrue(dugme(NOVO, dozvola = false).contains("dozvoli instalaciju"))
        assertTrue(dugme(SPREMNO, posao = true).contains("čeka kraj snimanja ili prepisa"))
        assertTrue(dugme(PREUZIMANJE).endsWith("42%"))
        assertTrue(dugme(GRESKA_PROVERE).contains("Provera nije uspela"))
        assertTrue(dugme(GRESKA_PREUZIMANJA).contains("Preuzimanje nije uspelo"))
        assertTrue(dugme(GRESKA_INSTALACIJE).contains("Instalacija nije uspela"))
    }

    @Test
    fun dozvolaSeOtvaraNaDodir() {
        assertEquals(PROVERI, korakAzuriranja(POCETNO, false, false, false, rucno = true))
        assertEquals(CEKAJ, korakAzuriranja(NOVO, false, false, false))
        assertEquals(DOZVOLA, korakAzuriranja(NOVO, false, false, false, rucno = true))
        assertEquals(PREUZMI, korakAzuriranja(NOVO, true, false, false))
    }

    @Test
    fun snimanjeIliPrepisOdlazeOtvaranjeInstalateraICekaSePonovnaDozvola() {
        assertEquals(CEKAJ, korakAzuriranja(NOVO, true, true, false))
        assertEquals(CEKAJ, korakAzuriranja(SPREMNO, true, true, true))
        assertEquals(CEKAJ, korakAzuriranja(SPREMNO, true, true, true, rucno = true))
        assertEquals(CEKAJ, korakAzuriranja(SPREMNO, false, false, true))
        assertEquals(INSTALIRAJ, korakAzuriranja(SPREMNO, true, false, true))
    }

    @Test
    fun otvaranjePonovoProveravaGitHubBezPrekidanjaAktivnogAzuriranja() {
        assertTrue(proveraPriOtvaranju(POCETNO, null, 0))
        assertFalse(proveraPriOtvaranju(PONOVI, 10_000, 12_000))
        assertTrue(proveraPriOtvaranju(PONOVI, 10_000, 70_000))
        assertFalse(proveraPriOtvaranju(PREUZIMANJE, 10_000, 70_000))
        assertFalse(proveraPriOtvaranju(SPREMNO, 10_000, 70_000))
        assertFalse(proveraPriOtvaranju(INSTALACIJA, 10_000, 70_000))
    }

    @Test
    fun pokusanoSeNePonavljaAutomatskiAliDugmeRadi() {
        assertEquals(CEKAJ, korakAzuriranja(PREUZIMANJE, true, false, true, rucno = true))
        assertEquals(CEKAJ, korakAzuriranja(INSTALACIJA, true, false, true))
        assertEquals(CEKAJ, korakAzuriranja(PONOVI, true, false, true))
        assertEquals(CEKAJ, korakAzuriranja(NOVO, true, false, true))
        assertEquals(CEKAJ, korakAzuriranja(GRESKA_PREUZIMANJA, true, false, true))
        assertEquals(INSTALIRAJ, korakAzuriranja(PONOVI, true, false, true, rucno = true))
        assertEquals(PREUZMI, korakAzuriranja(GRESKA_PREUZIMANJA, true, false, true, rucno = true))
    }
}
