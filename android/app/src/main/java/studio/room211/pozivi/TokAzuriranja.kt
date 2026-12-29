package studio.room211.pozivi

internal enum class StanjeAzuriranja {
    POCETNO, PROVERA, AZURNO, NOVO, PREUZIMANJE, SPREMNO, INSTALACIJA, PONOVI,
    GRESKA_PROVERE, GRESKA_PREUZIMANJA, GRESKA_INSTALACIJE,
}

internal enum class KorakAzuriranja { CEKAJ, PREUZMI, INSTALIRAJ, DOZVOLA, PROVERI }

internal fun korakAzuriranja(
    stanje: StanjeAzuriranja,
    dozvola: Boolean,
    posaoUToku: Boolean,
    vecPokusano: Boolean,
    rucno: Boolean = false,
): KorakAzuriranja {
    if (stanje in setOf(StanjeAzuriranja.POCETNO, StanjeAzuriranja.AZURNO, StanjeAzuriranja.GRESKA_PROVERE)) {
        return if (rucno) KorakAzuriranja.PROVERI else KorakAzuriranja.CEKAJ
    }
    val saApk = stanje in setOf(StanjeAzuriranja.SPREMNO, StanjeAzuriranja.PONOVI, StanjeAzuriranja.GRESKA_INSTALACIJE)
    val zaPreuzimanje = stanje == StanjeAzuriranja.NOVO || stanje == StanjeAzuriranja.GRESKA_PREUZIMANJA
    if (!saApk && !zaPreuzimanje) return KorakAzuriranja.CEKAJ
    if (!dozvola) return if (rucno) KorakAzuriranja.DOZVOLA else KorakAzuriranja.CEKAJ
    if (posaoUToku) return KorakAzuriranja.CEKAJ
    if (!rucno && stanje != StanjeAzuriranja.SPREMNO && (stanje != StanjeAzuriranja.NOVO || vecPokusano)) {
        return KorakAzuriranja.CEKAJ
    }
    return if (saApk) KorakAzuriranja.INSTALIRAJ else KorakAzuriranja.PREUZMI
}

internal fun tekstAzuriranja(
    verzija: String, stanje: StanjeAzuriranja, izdanje: String, napredak: Int?,
    dozvola: Boolean, posaoUToku: Boolean, vecPokusano: Boolean,
): String {
    val cekaPosao = dozvola && posaoUToku &&
        (stanje == StanjeAzuriranja.SPREMNO || (stanje == StanjeAzuriranja.NOVO && !vecPokusano))
    val opis = if (cekaPosao) {
        "Ažuriranje čeka kraj snimanja ili prepisa"
    } else when (stanje) {
        StanjeAzuriranja.POCETNO -> "Proveri ažuriranja"
        StanjeAzuriranja.PROVERA -> "Proveravam…"
        StanjeAzuriranja.AZURNO -> "Imaš najnoviju verziju"
        StanjeAzuriranja.NOVO, StanjeAzuriranja.SPREMNO ->
            if (!dozvola) "Dostupna verzija $izdanje · dozvoli instalaciju" else "Dostupna verzija $izdanje"
        StanjeAzuriranja.PREUZIMANJE -> "Preuzimam $izdanje…" + (napredak?.let { " $it%" } ?: "")
        StanjeAzuriranja.INSTALACIJA -> "Potvrdi instalaciju verzije $izdanje"
        StanjeAzuriranja.PONOVI -> "Instaliraj $izdanje ponovo"
        StanjeAzuriranja.GRESKA_PROVERE -> "Provera nije uspela · pokušaj ponovo"
        StanjeAzuriranja.GRESKA_PREUZIMANJA -> "Preuzimanje nije uspelo · pokušaj ponovo"
        StanjeAzuriranja.GRESKA_INSTALACIJE -> "Instalacija nije uspela · pokušaj ponovo"
    }
    return "Verzija $verzija\n$opis"
}

internal fun proveraPriOtvaranju(stanje: StanjeAzuriranja, poslednja: Long?, sada: Long): Boolean {
    if (stanje in setOf(StanjeAzuriranja.PROVERA, StanjeAzuriranja.PREUZIMANJE,
            StanjeAzuriranja.SPREMNO, StanjeAzuriranja.INSTALACIJA)
    ) return false
    return poslednja == null || sada - poslednja >= 60_000
}

internal class TokAzuriranja {
    var poslednjaProvera: Long? = null
    var stanje = StanjeAzuriranja.POCETNO
    var izdanje: Azuriranje.Izdanje? = null
    var apk: java.io.File? = null
    var napredak: Int? = null
}
