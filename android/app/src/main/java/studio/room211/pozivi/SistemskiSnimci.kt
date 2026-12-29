package studio.room211.pozivi

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlin.math.abs

/**
 * Snimci koje pravi telefonska aplikacija (Samsung „Snimanje poziva“ i slične).
 * Taj snimač dobija zvuk oba smera, što aplikacija van sistema ne može,
 * pa je ovo najpouzdaniji izvor kad ga telefon ima.
 */
object SistemskiSnimci {

    private val FOLDERI = listOf("Recordings/Call/%", "Call/%", "%/Call recordings/%", "Recordings/Call recordings/%")

    fun pronadji(context: Context): List<Poziv> {
        val kolone = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DURATION,
        )
        val uslov = FOLDERI.joinToString(" OR ") { "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?" }
        val izvor = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val nadjeni = mutableListOf<Poziv>()
        runCatching {
            context.contentResolver.query(izvor, kolone, uslov, FOLDERI.toTypedArray(), null)?.use { c ->
                val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val ime = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val datum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val trajanje = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (c.moveToNext()) {
                    val mediaId = c.getLong(id)
                    nadjeni += Poziv(
                        id = "sistem:$mediaId",
                        uri = ContentUris.withAppendedId(izvor, mediaId).toString(),
                        naziv = naziv(c.getString(ime).orEmpty()),
                        vreme = c.getLong(datum) * 1000,
                        trajanjeMs = c.getLong(trajanje),
                        izvor = Poziv.IZVOR_SISTEM,
                    )
                }
            }
        }
        return nadjeni
    }

    private val PREFIKSI = listOf(
        "call recording", "snimak poziva", "snimanje poziva", "снимак позива", "aufnahme", "zapis poziva",
    )
    private val DATUM_NA_KRAJU = Regex("[_ -]+\\d{6,8}[_ -]+\\d{4,6}$")

    private val VREME_U_IMENU = Regex("""[_ -]+(\d{6}|\d{8})[_ -]+(\d{6})$""")
    private val FORMAT_VREMENA = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
        .withResolverStyle(ResolverStyle.STRICT)

    internal fun vremeZaDnevnik(context: Context, poziv: Poziv): VremeSnimka? {
        val kolone = arrayOf(
            MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.DURATION,
        )
        return runCatching {
            context.contentResolver.query(Uri.parse(poziv.uri), kolone, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                val ime = c.getString(0).orEmpty()
                val upisano = c.getLong(1) * 1_000
                val izmenjeno = c.getLong(2) * 1_000
                val trajanje = c.getLong(3)
                vremeSistemskog(ime, upisano, izmenjeno, trajanje)
            }
        }.getOrNull()
    }

    internal fun vremeSistemskog(ime: String, upisano: Long, izmenjeno: Long, trajanje: Long): VremeSnimka? {
        if (trajanje <= 0) return null
        vremeIzImena(ime, trajanje)?.let { return it }
        // DATE_ADDED može biti vreme kasnijeg skeniranja. Uporedi ga sa poslednjim upisom.
        if (upisano <= 0 || izmenjeno <= 0 || abs(upisano - izmenjeno) > 5_000) return null
        return VremeSnimka(izmenjeno, trajanje, vremeZavrsetka = true)
    }

    internal fun vremeIzImena(
        imeFajla: String,
        trajanje: Long,
        zona: ZoneId = ZoneId.systemDefault(),
    ): VremeSnimka? {
        val osnova = imeFajla.substringBeforeLast('.')
        val prefiks = PREFIKSI.firstOrNull { osnova.startsWith(it, ignoreCase = true) } ?: return null
        if (osnova.getOrNull(prefiks.length) !in listOf(' ', '_', '-')) return null
        val kraj = VREME_U_IMENU.find(osnova) ?: return null
        val izImena = osnova.substring(prefiks.length, kraj.range.first.coerceAtLeast(prefiks.length))
            .trim(' ', '_', '-')
        val datum = kraj.groupValues[1].let { if (it.length == 6) "20" + it else it }
        return runCatching {
            val vreme = LocalDateTime.parse(datum + kraj.groupValues[2], FORMAT_VREMENA)
            val pomak = zona.rules.getValidOffsets(vreme).singleOrNull() ?: return@runCatching null
            VremeSnimka(vreme.toInstant(pomak).toEpochMilli(), trajanje, brojIzFajla = telefonskiBroj(izImena))
        }.getOrNull()
    }

    /** „Call recording Marko_241021_101500.m4a“ → „Marko“. */
    internal fun naziv(imeFajla: String): String {
        var s = imeFajla.substringBeforeLast('.')
        PREFIKSI.firstOrNull { s.lowercase().startsWith(it) }?.let { s = s.substring(it.length) }
        s = s.replace(DATUM_NA_KRAJU, "").trim(' ', '_', '-')
        return s.ifBlank { imeFajla.substringBeforeLast('.') }
    }
}
