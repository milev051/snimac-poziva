package studio.room211.pozivi

internal object OznakeGovornika {
    private val oznaka = Regex(
        """^[\t ]*(?:\*\*)?(?:\[\d{2,}:[0-5]\d\][\t ]*(?:\*\*)?)?(Sagovornik)(?:[\t ]+(\d+))?(?:\*\*)?[\t ]*:""",
        setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE),
    )

    fun prikazi(tekst: String, imeIliBroj: String?): String {
        val ime = bezbednaOznaka(imeIliBroj) ?: return tekst
        if (oznaka.findAll(tekst).any { it.groups[2] != null }) return tekst
        return oznaka.replace(tekst) { red ->
            val opseg = requireNotNull(red.groups[1]).range
            val pocetak = opseg.first - red.range.first
            red.value.replaceRange(pocetak, pocetak + opseg.count(), ime)
        }
    }

    private val ja = Regex("""^(\[\d{2,}:[0-5]\d][\t ]*)(Ja|Sagovornik):""", RegexOption.MULTILINE)

    /** Da li prepis ima tačno dve strane, pa oznake mogu da zamene mesta. */
    fun moguDaSeZamene(tekst: String) =
        ja.containsMatchIn(tekst) && oznaka.findAll(tekst).none { it.groups[2] != null }

    fun zameni(tekst: String): String = ja.replace(tekst) {
        it.groupValues[1] + (if (it.groupValues[2] == "Ja") "Sagovornik" else "Ja") + ":"
    }

    fun bezbednaOznaka(vrednost: String?): String? = vrednost?.trim()?.takeIf { oznaka ->
        oznaka.isNotEmpty() && oznaka.none { it.isISOControl() || it == '\u2028' || it == '\u2029' }
    }
}
