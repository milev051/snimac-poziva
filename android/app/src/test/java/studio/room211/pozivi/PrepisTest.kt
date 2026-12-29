package studio.room211.pozivi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PrepisTest {
    @get:Rule val folder = TemporaryFolder()

    private fun rec(t: String, od: Double, g: String, traje: Double = 0.4) = Rec(t, od, od + traje, g)

    /** WAV čija je jačina po sekundama [jacine]. */
    private fun wav(jacine: List<Int>): File = folder.newFile().apply {
        outputStream().buffered().use { o ->
            o.write(WavPretvarac.zaglavlje(jacine.size * 32_000, 16_000))
            jacine.forEach { j ->
                val s = ByteArray(32_000)
                for (i in 0 until 16_000) {
                    val u = if (i % 2 == 0) j else -j
                    s[2 * i] = u.toByte(); s[2 * i + 1] = (u shr 8).toByte()
                }
                o.write(s)
            }
        }
    }

    private val razgovor = listOf(rec("Halo,", 0.1, "spk:0"), rec("dobar dan.", 0.5, "spk:0"), rec("Dobar", 1.1, "spk:1"), rec("dan.", 1.5, "spk:1"))

    @Test
    fun jaciGlasJeVlasnikTelefona() {
        val g = Kompresija.glasnoca(wav(listOf(1_000, 6_000)))
        assertEquals("[00:00] Sagovornik: Halo, dobar dan.\n[00:01] Ja: Dobar dan.", Razgovor.slozi(razgovor, g, true))
    }

    @Test
    fun kodJednakeGlasnocePrviSeJavljaOnajKogaZovu() {
        val g = Kompresija.glasnoca(wav(listOf(3_000, 3_300)))
        assertEquals("spk:0", Razgovor.vlasnik(razgovor, g, dolazni = true))
        assertEquals("spk:1", Razgovor.vlasnik(razgovor, g, dolazni = false))
        assertEquals("spk:1", Razgovor.vlasnik(razgovor, g, dolazni = null))
    }

    @Test
    fun viseSagovornikaDobijaBrojeveAliNeIZbogDveReci() {
        val troje = razgovor + List(8) { rec("reč", 2.0 + it * 0.1, "spk:2") }
        val tekst = Razgovor.slozi(troje, null, true)
        assertTrue(tekst, "Sagovornik 1:" in tekst && "Sagovornik 2:" in tekst)
        val slucajan = List(300) { rec("reč", it * 0.5, if (it / 10 % 2 == 0) "spk:0" else "spk:1") } + rec("a", 151.0, "spk:2")
        assertFalse("Sagovornik 1" in Razgovor.slozi(slucajan, null, true))
    }

    @Test
    fun cirilicaPostajeLatinicaAliRuskiOstaje() {
        assertEquals("Našao sam Ljubu.", Razgovor.latinica("Нашао сам Љубу."))
        assertEquals("Это мы", Razgovor.latinica("Это мы"))
    }

    @Test
    fun reciSeCitajuIzOdgovoraServera() {
        val json = """{"status":"completed","steps":[{"type":"model_output","content":[{"type":"text","text":"Halo, da",
            "annotations":[{"type":"word_info","text":"Halo,","start_offset":"1.400s","end_offset":"1.905s","speaker":"spk:0"},
            {"type":"word_info","text":"da","start_offset":"168s","end_offset":"168.2s","speaker":"spk:1"}]}]}]}"""
        assertEquals(listOf(Rec("Halo,", 1.4, 1.905, "spk:0"), Rec("da", 168.0, 168.2, "spk:1")), Gemini.reciIzOdgovora(json))
        assertEquals(emptyList<Rec>(), Gemini.reciIzOdgovora("""{"status":"completed","steps":[]}"""))
    }

    private fun greska(posao: () -> Unit) = runCatching(posao).exceptionOrNull() as? Gemini.GreskaGemini

    @Test
    fun nedovrsenOdgovorNijePrepis() {
        for (stanje in listOf("incomplete", "failed", "in_progress", "")) {
            assertTrue(greska { Gemini.reciIzOdgovora("""{"status":"$stanje","steps":[{"content":[{"text":"Halo"}]}]}""") }!!.ponovi)
        }
        assertTrue(greska { Gemini.reciIzOdgovora("""{"status":"completed","steps":[{"content":[{"text":"Halo"}]}]}""") }!!.ponovi)
        val unazad = """{"status":"completed","steps":[{"content":[{"text":"a b","annotations":[
            {"type":"word_info","text":"a","start_offset":"90s","end_offset":"91s","speaker":"spk:0"},
            {"type":"word_info","text":"b","start_offset":"30s","end_offset":"31s","speaker":"spk:0"}]}]}]}"""
        assertTrue(greska { Gemini.reciIzOdgovora(unazad) }!!.ponovi)
        for (razlog in listOf("MAX_TOKENS", "SAFETY", "OTHER")) {
            val json = """{"candidates":[{"content":{"parts":[{"text":"[00:00] Ja: Halo"}]},"finishReason":"$razlog"}]}"""
            assertTrue(greska { Gemini.tekstIzOdgovora(json) }!!.message!!.contains(razlog))
        }
    }

    @Test
    fun prepisKojiStanePreKrajaRazgovoraNijeCeo() {
        val zvuk = wav(List(90) { 4_000 })
        val p = Prepis(folder.root, { _, _ -> List(40) { rec("reč", it * 0.5, "spk:0") } }, { _, _, _, _ -> false })
        assertTrue(greska { p.uradi(null, { zvuk }, true) }!!.ponovi)
        // Tišina ili zvonjava bez reči nije odsečen prepis.
        val tiho = wav(List(20) { 4_000 } + List(70) { 20 })
        assertTrue(p.uradi(null, { tiho }, true).startsWith("[00:00] Ja:"))
        val nista = Prepis(folder.root, { _, _ -> emptyList() }, { _, _, _, _ -> false })
        assertEquals("(nema govora)", nista.uradi(null, { wav(List(90) { 30 }) }, null))
    }

    @Test
    fun dugSnimakIdeUDelovimaIGlasoviOstajuIsti() {
        val ukupno = 1_700
        // Vlasnik (jači) govori parne desetine sekundi, sagovornik neparne.
        val jacine = List(ukupno) { if (it / 10 % 2 == 0) 8_000 else 2_000 }
        val slanja = mutableListOf<Pair<Double, Double>>()
        val p = Prepis(folder.root, { f, mime ->
            assertEquals("audio/m4a", mime)
            val (od, kraj) = f.readText().split(' ').map { it.toDouble() }
            // Drugi deo namerno obrće oznake glasova.
            val oznake = if (slanja.size % 2 == 1) listOf("spk:0", "spk:1") else listOf("spk:1", "spk:0")
            (od.toInt() until kraj.toInt()).map { s -> rec("r$s", s - od + 0.2, oznake[s / 10 % 2]) }
        }, { _, od, kraj, izlaz -> slanja += od to kraj; izlaz.writeText("$od $kraj"); true })
        val redovi = p.uradi(null, { wav(jacine) }, null).lines()
        assertEquals(listOf(0.0 to 870.0, 830.0 to 1_700.0), slanja)
        assertEquals(ukupno / 10, redovi.size)
        redovi.forEachIndexed { i, red -> assertTrue(red, red.contains(if (i % 2 == 0) " Ja: " else " Sagovornik: ")) }
        assertEquals((0 until ukupno).map { "r$it" }, redovi.flatMap { it.substringAfter(": ").split(' ') })
        assertTrue(redovi.last().startsWith("[28:10]"))
        assertEquals(1, folder.root.listFiles()!!.size)     // privremeni delovi su obrisani
    }

    @Test
    fun originalKojiServerNeCitaSaljeSePretvoren() {
        val original = folder.newFile().apply { writeText("x") }
        val poslato = mutableListOf<String>()
        val p = Prepis(folder.root, { f, mime ->
            poslato += mime
            if (f == original) throw Gemini.GreskaGemini("odbijen", ponovi = false, kod = 400)
            razgovor
        }, { _, _, _, _ -> false })
        val zvuk = wav(listOf(6_000, 1_000))
        assertEquals("[00:00] Ja: Halo, dobar dan.\n[00:01] Sagovornik: Dobar dan.", p.uradi(original to "audio/m4a", { zvuk }, null))
        assertEquals(listOf("audio/m4a", "audio/wav"), poslato)
        // Kvota i pad servera se ne rešavaju drugim formatom.
        val pad = Prepis(folder.root, { _, _ -> throw Gemini.GreskaGemini("kvota", true, 429) }, { _, _, _, _ -> false })
        assertEquals(429, greska { pad.uradi(original to "audio/m4a", { zvuk }, null) }!!.kod)
        // Prepis originala važi i kad pretvaranje na telefonu ne uspe.
        val ok = Prepis(folder.root, { _, _ -> razgovor }, { _, _, _, _ -> false })
        assertEquals("[00:00] Ja: Halo, dobar dan.\n[00:01] Sagovornik: Dobar dan.", ok.uradi(original to "audio/m4a", { error("nema dekodera") }, true))
    }

    @Test
    fun tipZaSlanje() {
        assertEquals("audio/m4a", Gemini.zaSlanje("audio/mp4"))
        assertEquals("audio/mpeg", Gemini.zaSlanje("audio/mpeg"))
        assertNull(Gemini.zaSlanje("audio/3gpp"))
        assertNull(Gemini.zaSlanje("audio/amr"))
    }
}
