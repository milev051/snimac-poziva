package studio.room211.pozivi

import kotlin.math.abs
import kotlin.math.sqrt

/** Jedna prepoznata reč; vreme je u sekundama od početka snimka. */
internal data class Rec(val tekst: String, val od: Double, val kraj: Double, val govornik: String)

/** Glasnoća snimka po desetinkama sekunde (RMS, 16-bit). */
internal class Glasnoca(val okviri: FloatArray) {
    fun reci(reci: List<Rec>): Float {
        var zbir = 0.0
        var n = 0
        reci.forEach { r ->
            for (i in (r.od * 10).toInt()..(r.kraj * 10).toInt()) if (i in okviri.indices) {
                zbir += okviri[i].toDouble() * okviri[i]
                n++
            }
        }
        return if (n == 0) 0f else sqrt(zbir / n).toFloat()
    }

    /** Koliko sekundi zvuka glasnijeg od [prag] ima između dva trenutka. */
    fun zvucno(od: Double, kraj: Double, prag: Float): Double =
        ((od * 10).toInt() until (kraj * 10).toInt()).count { it in okviri.indices && okviri[it] > prag } / 10.0
}

/** Od reči sa oznakama glasova pravi prepis „[mm:ss] Ja: …“. */
internal object Razgovor {
    const val BEZ_GOVORA = "(nema govora)"

    /** Koliko puta glas vlasnika mora biti jači da bi glasnoća sama odlučila (oko 4 dB). */
    private const val JASNO_GLASNIJI = 1.6f
    private const val NAJVISE_BEZ_RECI_S = 30.0

    /**
     * @param dolazni smer poziva iz dnevnika: ko prvi progovori je onaj ko se
     *   javio. Koristi se samo kad su glasovi podjednako glasni.
     */
    fun slozi(sve: List<Rec>, glasnoca: Glasnoca?, dolazni: Boolean?): String {
        val reci = bezSlucajnih(sve)
        if (reci.isEmpty()) return BEZ_GOVORA
        val ja = vlasnik(reci, glasnoca, dolazni)
        val ostali = reci.map { it.govornik }.distinct().filter { it != ja }
        val oznaka = ostali.mapIndexed { i, g ->
            g to if (ostali.size == 1) "Sagovornik" else "Sagovornik ${i + 1}"
        }.toMap() + (ja to "Ja")
        val redovi = mutableListOf<MutableList<Rec>>()
        reci.forEach { r ->
            if (redovi.lastOrNull()?.last()?.govornik == r.govornik) redovi.last() += r else redovi += mutableListOf(r)
        }
        return redovi.joinToString("\n") { red ->
            val s = red.first().od.toInt()
            "[%02d:%02d] %s: %s".format(s / 60, s % 60, oznaka[red.first().govornik],
                latinica(red.joinToString(" ") { it.tekst.trim() }))
        }
    }

    internal fun vlasnik(reci: List<Rec>, glasnoca: Glasnoca?, dolazni: Boolean?): String {
        val poGlasu = reci.groupBy { it.govornik }
        val prvi = reci.first().govornik
        if (poGlasu.size == 1) return prvi
        val jacina = poGlasu.mapValues { glasnoca?.reci(it.value) ?: 0f }
        val redom = jacina.entries.sortedByDescending { it.value }
        if (redom[0].value > 0 && redom[0].value >= redom[1].value * JASNO_GLASNIJI) return redom[0].key
        return when (dolazni) {
            true -> prvi
            false -> redom.first { it.key != prvi }.key
            null -> if (redom[0].value > 0) redom[0].key else prvi
        }
    }

    /** Glas sa par reči u dugom razgovoru je greška razdvajanja, ne treća osoba. */
    private fun bezSlucajnih(reci: List<Rec>): List<Rec> {
        val broj = reci.groupingBy { it.govornik }.eachCount()
        if (broj.size < 3) return reci
        val stvarni = broj.filter { it.value > 5 || it.value > reci.size * 0.02 }.keys
        if (stvarni.isEmpty()) return reci
        var prethodni = reci.first { it.govornik in stvarni }.govornik
        return reci.map { r ->
            if (r.govornik in stvarni) r.also { prethodni = it.govornik } else r.copy(govornik = prethodni)
        }
    }

    /**
     * Nastavlja [pre] rečima sledećeg dela istog snimka. Delovi se preklapaju,
     * pa se isti glas prepoznaje po rečima u isto vreme; oznake govornika su u
     * svakom delu nove. Ako se glas u preklopu ne čuje, odlučuje glasnoća.
     */
    fun nastavi(pre: List<Rec>, deo: List<Rec>, odSek: Double, doSek: Double, glasnoca: Glasnoca?): List<Rec> {
        val staro = pre.filter { it.kraj > odSek }
        val pogoci = mutableMapOf<Pair<String, String>, Int>()
        deo.filter { it.od < doSek }.forEach { n ->
            staro.filter { it.od < n.kraj && n.od < it.kraj }
                .forEach { s -> pogoci.merge(n.govornik to s.govornik, 1, Int::plus) }
        }
        val mapa = mutableMapOf<String, String>()
        pogoci.entries.sortedByDescending { it.value }.forEach { (par, _) ->
            if (par.first !in mapa && par.second !in mapa.values) mapa[par.first] = par.second
        }
        val stari = pre.groupBy { it.govornik }
        deo.groupBy { it.govornik }.filterKeys { it !in mapa }.forEach { (g, reci) ->
            val slobodni = stari.filterKeys { it !in mapa.values }
            val jacina = glasnoca?.reci(reci) ?: 0f
            mapa[g] = slobodni.minByOrNull { abs((glasnoca?.reci(it.value) ?: 0f) - jacina) }?.key
                ?: "$g od ${odSek.toInt()}"
        }
        val rez = (odSek + doSek) / 2
        return pre.filter { it.od < rez } + deo.filter { it.od >= rez }.map { it.copy(govornik = mapa.getValue(it.govornik)) }
    }

    /**
     * Prepis bez reči na dugom delu gde se čuje zvuk jačine govora je odsečen
     * i ne sme da prođe kao ceo.
     */
    fun izgledaOdseceno(reci: List<Rec>, glasnoca: Glasnoca): Boolean {
        val kraj = glasnoca.okviri.size / 10.0
        val prag = if (reci.isEmpty()) 800f else glasnoca.reci(reci) * 0.4f
        var poslednje = 0.0
        (reci.map { it.od to it.kraj } + (kraj to kraj)).forEach { (od, doKraja) ->
            if (od - poslednje > NAJVISE_BEZ_RECI_S && glasnoca.zvucno(poslednje, od, prag) > NAJVISE_BEZ_RECI_S) return true
            poslednje = maxOf(poslednje, doKraja)
        }
        return false
    }

    private val PAROVI = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'ђ' to "đ", 'е' to "e", 'ж' to "ž", 'з' to "z",
        'и' to "i", 'ј' to "j", 'к' to "k", 'л' to "l", 'љ' to "lj", 'м' to "m", 'н' to "n", 'њ' to "nj", 'о' to "o",
        'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'ћ' to "ć", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c",
        'ч' to "č", 'џ' to "dž", 'ш' to "š",
    )

    /** Srpska ćirilica u latinicu; tekst sa ruskim i sličnim slovima ostaje kakav jeste. */
    internal fun latinica(tekst: String): String {
        if (tekst.none { it in '\u0400'..'\u04FF' }) return tekst
        if (tekst.any { it in '\u0400'..'\u04FF' && it.lowercaseChar() !in PAROVI }) return tekst
        return buildString {
            tekst.forEach { c ->
                val l = PAROVI[c.lowercaseChar()]
                append(if (l == null) c else if (c.isUpperCase()) l.replaceFirstChar(Char::uppercase) else l)
            }
        }
    }
}
