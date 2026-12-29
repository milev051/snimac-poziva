package studio.room211.pozivi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog.Calls
import android.provider.ContactsContract.PhoneLookup
import kotlin.math.abs

internal data class VremeSnimka(
    val vreme: Long,
    val trajanje: Long,
    val vremeZavrsetka: Boolean = false,
    val brojIzFajla: String? = null,
) {
    val okvirniPocetak: Long get() = if (vremeZavrsetka) vreme - trajanje else vreme
}

internal data class ZapisPoziva(
    val pocetak: Long,
    val trajanje: Long,
    val ime: String?,
    val broj: String?,
    val prikazDozvoljen: Boolean = true,
) {
    fun oznakaImeIliBroj(izKontakata: (String) -> String?): String? {
        if (!prikazDozvoljen) return null
        val brojTelefona = telefonskiBroj(broj)
        return OznakeGovornika.bezbednaOznaka(ime)
            ?: brojTelefona?.let { OznakeGovornika.bezbednaOznaka(izKontakata(it)) ?: it }
    }
}

private val FORMAT_BROJA = Regex("""\+?\d[\d(). -]*""")

internal fun telefonskiBroj(vrednost: String?): String? =
    vrednost?.trim()?.takeIf { FORMAT_BROJA.matches(it) && it.count(Char::isDigit) >= 3 }

private fun cifreBroja(broj: String?): String? = telefonskiBroj(broj)
    ?.filter(Char::isDigit)?.removePrefix("00")

internal object Sagovornici {
    private const val ODSTUPANJE_POCETKA_MS = 4_000L
    private const val ODSTUPANJE_TRAJANJA_MS = 3_000L
    private const val KASNJENJE_UPISA_MS = 5_000L
    private const val PRETRAGA_MS = KASNJENJE_UPISA_MS + ODSTUPANJE_TRAJANJA_MS

    fun poklapanje(snimak: VremeSnimka, dnevnik: List<ZapisPoziva>): ZapisPoziva? =
        dnevnik.singleOrNull { poziv ->
            if (snimak.trajanje <= 0 || poziv.trajanje <= 0 ||
                abs(poziv.trajanje - snimak.trajanje) > ODSTUPANJE_TRAJANJA_MS
            ) {
                false
            } else if (snimak.vremeZavrsetka) {
                val kasnjenje = snimak.vreme - (poziv.pocetak + poziv.trajanje)
                kasnjenje in -1_500L..KASNJENJE_UPISA_MS
            } else {
                abs(poziv.pocetak - snimak.vreme) <= ODSTUPANJE_POCETKA_MS
            }
        }?.takeIf { poziv ->
            snimak.brojIzFajla == null || cifreBroja(poziv.broj) == cifreBroja(snimak.brojIzFajla)
        }

    fun imeIliBroj(context: Context, poziv: Poziv): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return null
        val snimak = when (poziv.izvor) {
            Poziv.IZVOR_APLIKACIJA -> VremeSnimka(poziv.vreme, poziv.trajanjeMs)
            Poziv.IZVOR_SISTEM -> SistemskiSnimci.vremeZaDnevnik(context, poziv)
            Poziv.IZVOR_UVOZ -> {
                val ime = poziv.id.removePrefix("uvoz:").substringAfter('_', "")
                SistemskiSnimci.vremeIzImena(ime, poziv.trajanjeMs)
            }
            else -> null
        } ?: return null
        if (snimak.okvirniPocetak <= 0 || snimak.trajanje <= 0) return null

        val zapisi = zapisiIzDnevnika(context, snimak.okvirniPocetak)
        return poklapanje(snimak, zapisi)?.oznakaImeIliBroj { imeIzKontakata(context, it) }
    }

    private fun zapisiIzDnevnika(context: Context, pocetak: Long): List<ZapisPoziva> = runCatching {
        val kolone = arrayOf(Calls.DATE, Calls.DURATION, Calls.CACHED_NAME, Calls.NUMBER, Calls.NUMBER_PRESENTATION)
        val uslov = "${Calls.DATE} BETWEEN ? AND ? AND ${Calls.TYPE} IN (?, ?) AND ${Calls.DURATION} > 0"
        val argumenti = arrayOf(
            (pocetak - PRETRAGA_MS).toString(), (pocetak + PRETRAGA_MS).toString(),
            Calls.INCOMING_TYPE.toString(), Calls.OUTGOING_TYPE.toString(),
        )
        context.contentResolver.query(Calls.CONTENT_URI, kolone, uslov, argumenti, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(ZapisPoziva(
                        pocetak = c.getLong(0),
                        trajanje = c.getLong(1) * 1_000,
                        ime = c.getString(2),
                        broj = c.getString(3),
                        prikazDozvoljen = c.getInt(4) == Calls.PRESENTATION_ALLOWED,
                    ))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    private fun imeIzKontakata(context: Context, broj: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(broj))
            context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                val imena = mutableSetOf<String>()
                while (c.moveToNext()) OznakeGovornika.bezbednaOznaka(c.getString(0))?.let { imena += it }
                imena.singleOrNull()
            }
        }.getOrNull()
    }
}
