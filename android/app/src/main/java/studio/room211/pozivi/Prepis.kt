package studio.room211.pozivi

import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread

/**
 * Prepis jednog snimka modelom za gotove snimke, koji sam vraća vreme i glas
 * za svaku reč. Ko je „Ja“ odlučuje telefon (vidi [Razgovor.vlasnik]).
 */
internal class Prepis(
    private val folder: File,
    private val prepoznaj: (File, String) -> List<Rec>,
    private val kodiraj: (File, Double, Double, File) -> Boolean = Kompresija::uM4a,
) {
    /**
     * @param original snimak koji sme da ide na server kakav jeste, i njegov tip
     * @param wav naš WAV; za original se pravi uporedo sa slanjem
     */
    fun uradi(original: Pair<File, String>?, wav: () -> File, dolazni: Boolean?): String {
        val zvuk = FutureTask(Callable { wav().let { it to Kompresija.glasnoca(it) } })
        if (original != null) {
            thread(name = "glasnoca") { zvuk.run() }
            val reci = try {
                prepoznaj(original.first, original.second)
            } catch (e: Gemini.GreskaGemini) {
                if (e.kod != 400) throw e       // 400: server ne čita baš taj fajl
                null
            }
            if (reci != null) return zavrsi(reci, runCatching { zvuk.get().second }.getOrNull(), dolazni)
        } else {
            zvuk.run()
        }
        val (fajl, glasnoca) = try {
            zvuk.get()
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        }
        val ukupno = Kompresija.sekundi(fajl)
        var sve = emptyList<Rec>()
        var od = 0.0
        while (true) {
            val kraj = minOf(od + DEO_S, ukupno)
            val deo = posaljiDeo(fajl, od, kraj, ukupno).map { it.copy(od = it.od + od, kraj = it.kraj + od) }
            sve = if (od == 0.0) deo else Razgovor.nastavi(sve, deo, od, od + PREKLOP_S, glasnoca)
            if (kraj >= ukupno) break
            od = kraj - PREKLOP_S
        }
        return zavrsi(sve, glasnoca, dolazni)
    }

    private fun posaljiDeo(wav: File, od: Double, kraj: Double, ukupno: Double): List<Rec> {
        val privremen = File(folder, "prepis-${System.nanoTime()}")
        try {
            if (kodiraj(wav, od, kraj, privremen)) return prepoznaj(privremen, "audio/m4a")
            if (od == 0.0 && kraj >= ukupno) return prepoznaj(wav, "audio/wav")
            return prepoznaj(Kompresija.isecak(wav, od, kraj, privremen), "audio/wav")
        } finally {
            privremen.delete()
        }
    }

    private fun zavrsi(reci: List<Rec>, glasnoca: Glasnoca?, dolazni: Boolean?): String {
        if (glasnoca != null && Razgovor.izgledaOdseceno(reci, glasnoca)) {
            throw Gemini.GreskaGemini("Prepis nije ceo: deo razgovora je ostao bez teksta.", ponovi = true)
        }
        return Razgovor.slozi(reci, glasnoca, dolazni)
    }

    companion object {
        /** Server razdvaja glasove do 15 minuta po zahtevu; duži snimak ide u delovima. */
        const val DEO_S = 870.0
        const val PREKLOP_S = 40.0
    }
}
