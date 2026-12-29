package studio.room211.pozivi

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var pod: Podesavanja
    private lateinit var dozvole: LinearLayout
    private lateinit var lista: LinearLayout
    private lateinit var azuriranjeDugme: MaterialButton
    private val azuriranjeHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val instalater = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        tokAzuriranja.stanje = StanjeAzuriranja.PONOVI
        osveziAzuriranje()
    }
    private val azuriranjeTick = object : Runnable {
        override fun run() {
            osveziAzuriranje()
            azuriranjeHandler.postDelayed(this, 1000)
        }
    }
    private var ucitavaPrepis = false
    private lateinit var dnevnikTekst: TextView
    private val promena: () -> Unit = { runOnUiThread { osveziListu(); osveziDnevnik() } }

    private val traziDozvole = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        osveziDozvole()
        skeniraj()
    }
    private val traziKontakte = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        osveziDozvole()
    }
    private val izaberiSnimak = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) thread {
            val ok = runCatching { Uvoz.kopiraj(applicationContext, uri) }.isSuccess
            runOnUiThread { if (!ok) poruka("Snimak nije mogao da se uveze") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        pod = Podesavanja(this)
        Obavestenja.kanali(this)
        Poslovi.zakaziOdrzavanje(this)

        val koren = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(32))
        }
        koren.addView(dugmeAzuriranja())
        koren.addView(TextView(this).apply {
            text = "Pozivi"
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium)
            setPadding(dp(4), 0, 0, dp(12))
        })
        dozvole = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        koren.addView(dozvole)
        koren.addView(karticaPoziva())
        koren.addView(karticaPodesavanja())
        koren.addView(karticaDnevnika())
        setContentView(ScrollView(this).apply { addView(koren); isFillViewport = true })

        if (savedInstanceState == null) {
            val nedostaju = runtimeDozvole().filter { !ima(it) }
            if (nedostaju.isNotEmpty()) traziDozvole.launch(nedostaju.toTypedArray())
        }
        otvoriIzObavestenja(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        otvoriIzObavestenja(intent)
    }

    override fun onResume() {
        super.onResume()
        Pozivi.slusaj(promena)
        osveziDozvole()
        osveziListu()
        skeniraj()
        osveziDnevnik()
        if (proveraPriOtvaranju(tokAzuriranja.stanje, tokAzuriranja.poslednjaProvera, android.os.SystemClock.elapsedRealtime())) {
            proveriAzuriranje()
        }
        azuriranjeHandler.post(azuriranjeTick)
    }

    override fun onPause() {
        azuriranjeHandler.removeCallbacks(azuriranjeTick)
        Pozivi.prestani(promena)
        super.onPause()
    }

    private fun otvoriIzObavestenja(intent: Intent?) {
        val id = intent?.getStringExtra(EXTRA_POZIV) ?: return
        Pozivi.nadji(this, id)?.takeIf { it.tekst.isNotBlank() }?.let { prikaziPrepis(it) }
    }

    private fun skeniraj() {
        if (!ima(dozvolaAudio())) return
        val app = applicationContext
        thread { Poslovi.skeniraj(app) }
    }

    // ---------- dozvole ----------

    private fun dozvolaAudio() =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun runtimeDozvole() = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.READ_CALL_LOG)
        add(dozvolaAudio())
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun ima(d: String) = checkSelfPermission(d) == PackageManager.PERMISSION_GRANTED

    private fun pristupacnostUkljucena(): Boolean {
        val ime = ComponentName(this, SnimacServis::class.java).flattenToString()
        val ukljuceni = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return ukljuceni.split(':').any { it.equals(ime, ignoreCase = true) }
    }

    private fun osveziDozvole() {
        dozvole.removeAllViews()
        val stavke = mutableListOf<Triple<String, String, () -> Unit>>()
        val traziSve = { traziDozvole.launch(runtimeDozvole().toTypedArray()) }
        if (!ima(Manifest.permission.RECORD_AUDIO)) stavke += Triple("Mikrofon", "za sopstveno snimanje poziva", traziSve)
        if (!ima(Manifest.permission.READ_PHONE_STATE) || !ima(Manifest.permission.READ_CALL_LOG))
            stavke += Triple("Telefon i dnevnik poziva", "da zna kad poziv počinje i ko je zvao", traziSve)
        if (!ima(dozvolaAudio())) stavke += Triple("Audio fajlovi", "da pronađe snimke telefonskog snimača poziva", traziSve)
        if (Build.VERSION.SDK_INT >= 33 && !ima(Manifest.permission.POST_NOTIFICATIONS))
            stavke += Triple("Obaveštenja", "za gotov prepis i ažuriranje", traziSve)
        if (pod.snimajSam && !pristupacnostUkljucena()) stavke += Triple(
            "Pristupačnost: Pozivi",
            "bez ovoga Android ne daje mikrofon tokom poziva. Ako je prekidač siv: Podešavanja → Aplikacije → Pozivi → ⋮ → Dozvoli ograničena podešavanja.",
        ) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        if (pod.snimajSam && !getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) stavke += Triple(
            "Baterija bez ograničenja",
            "da Samsung ne uspava aplikaciju pa propusti početak poziva",
        ) {
            runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }.onFailure { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        if (!ima(Manifest.permission.READ_CONTACTS)) stavke += Triple(
            "Kontakti (opciono)",
            "Da u prepisu vidiš ime i kad ga nema u dnevniku poziva. Imena iz kontakata ostaju na telefonu. Bez dozvole prepis i dalje radi.",
        ) { traziKontakte.launch(Manifest.permission.READ_CONTACTS) }
        if (stavke.isEmpty()) return
        val (kartica, sadrzaj) = kartica("Nedostaju dozvole")
        stavke.forEach { (naslov, opis, akcija) ->
            sadrzaj.addView(TextView(this).apply { text = naslov; setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(8), 0, 0) })
            sadrzaj.addView(telo(opis))
            sadrzaj.addView(dugme("Dozvoli") { akcija() })
        }
        dozvole.addView(kartica)
    }

    // ---------- pozivi ----------

    private fun karticaPoziva(): View {
        val (kartica, sadrzaj) = kartica("Snimljeni pozivi")
        sadrzaj.addView(red(
            dugme("Dodaj snimak", tonal = true) { izaberiSnimak.launch(arrayOf("audio/*")) },
            dugme("Osveži", tonal = true) { skeniraj(); osveziListu() },
        ))
        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sadrzaj.addView(lista)
        return kartica
    }

    private fun osveziListu() {
        if (!::lista.isInitialized) return
        lista.removeAllViews()
        val svi = Pozivi.svi(this)
        if (svi.isEmpty()) {
            lista.addView(telo("Još nema snimaka. Posle prvog poziva snimak se pojavljuje ovde. Ako telefon ima svoje snimanje poziva (Samsung: Telefon → ⋮ → Podešavanja → Snimanje poziva), i ti snimci se pojavljuju sami."))
            return
        }
        val format = SimpleDateFormat("d.M. HH:mm", Locale("sr"))
        svi.forEach { p ->
            val stavka = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12), 0, dp(4))
            }
            stavka.addView(TextView(this).apply {
                text = p.naziv
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
            })
            val izvor = when (p.izvor) {
                Poziv.IZVOR_SISTEM -> "snimač telefona"
                Poziv.IZVOR_APLIKACIJA -> "mikrofon"
                else -> "uvezen"
            }
            val status = when (p.status) {
                Poziv.STATUS_CEKA -> if (p.greska.isNotBlank()) " · ponovo kasnije: ${p.greska}" else " · čeka internet"
                Poziv.STATUS_RADI -> " · prepisuje se…"
                Poziv.STATUS_GOTOVO -> " · prepisan"
                Poziv.STATUS_GRESKA -> " · greška: ${p.greska}"
                else -> ""
            }
            stavka.addView(telo("${format.format(Date(p.vreme))} · ${trajanje(p.trajanjeMs)} · $izvor$status"))
            val dugmad = mutableListOf(dugme("Pusti", tonal = true) { pusti(p) })
            when (p.status) {
                Poziv.STATUS_GOTOVO -> {
                    dugmad += dugme("Prepis") { prikaziPrepis(p) }
                }
                Poziv.STATUS_CEKA, Poziv.STATUS_RADI -> dugmad += dugme("Otkaži", tonal = true) { Poslovi.otkazi(this, p.id) }
                else -> dugmad += dugme("Prepiši") { prepisi(p) }
            }
            stavka.addView(red(*dugmad.toTypedArray()))
            stavka.setOnLongClickListener { meni(p); true }
            lista.addView(stavka)
        }
    }

    private fun prepisi(p: Poziv) {
        if (pod.geminiKljuc.isBlank()) {
            poruka("Prvo upiši Gemini API ključ u podešavanjima")
            return
        }
        Poslovi.prepisi(this, p.id)
    }

    private fun meni(p: Poziv) {
        val stavke = mutableListOf<Pair<String, () -> Unit>>()
        if (p.status == Poziv.STATUS_GOTOVO) stavke += "Prepiši ponovo" to { prepisi(p) }
        if (p.status == Poziv.STATUS_GOTOVO && OznakeGovornika.moguDaSeZamene(p.tekst)) stavke += "Zameni govornike" to {
            Pozivi.izmeni(this, p.id) { it.copy(tekst = OznakeGovornika.zameni(it.tekst)) }
            poruka("Govornici su zamenjeni")
        }
        stavke += "Podeli snimak" to { podeliSnimak(p) }
        if (p.izvor != Poziv.IZVOR_SISTEM) stavke += "Obriši snimak" to {
            MaterialAlertDialogBuilder(this).setTitle("Obrisati snimak i prepis?")
                .setPositiveButton("Obriši") { _, _ ->
                    Uri.parse(p.uri).path?.let { File(it).delete() }
                    Pozivi.ukloni(this, p.id)
                }
                .setNegativeButton("Ne", null).show()
        } else if (p.tekst.isNotBlank()) stavke += "Obriši prepis" to {
            Pozivi.izmeni(this, p.id) { it.copy(tekst = "", status = Poziv.STATUS_NIJE) }
        }
        MaterialAlertDialogBuilder(this).setTitle(p.naziv)
            .setItems(stavke.map { it.first }.toTypedArray()) { _, i -> stavke[i].second() }
            .show()
    }

    private fun adresa(p: Poziv): Uri {
        val uri = Uri.parse(p.uri)
        return if (uri.scheme == "file") FileProvider.getUriForFile(this, "$packageName.fajlovi", File(uri.path!!)) else uri
    }

    private fun pusti(p: Poziv) = runCatching {
        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(adresa(p), "audio/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.onFailure { poruka("Nema aplikacije za puštanje zvuka") }

    private fun podeliSnimak(p: Poziv) = runCatching {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("audio/*")
            .putExtra(Intent.EXTRA_STREAM, adresa(p)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), p.naziv))
    }

    private fun prikaziPrepis(p: Poziv) {
        if (ucitavaPrepis) return
        ucitavaPrepis = true
        val app = applicationContext
        thread {
            val izDnevnika = Sagovornici.imeIliBroj(app, p)
            val izNaslova = SistemskiSnimci.imeIzNaslova(p)
            val ime = OznakeGovornika.bezbednaOznaka(izDnevnika) ?: izNaslova
            val prepis = OznakeGovornika.prikazi(p.tekst, ime)
            if (izNaslova == null && ime != null) Pozivi.izmeni(app, p.id) { it.copy(naziv = ime) }
            runOnUiThread {
                ucitavaPrepis = false
                if (!isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    otvoriPrepis(ime ?: p.naziv, prepis)
                }
            }
        }
    }

    private fun otvoriPrepis(naziv: String, prepis: String) {
        val tekst = TextView(this).apply {
            text = prepis
            setTextIsSelectable(true)
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        MaterialAlertDialogBuilder(this).setTitle(naziv)
            .setView(ScrollView(this).apply { addView(tekst) })
            .setPositiveButton("Kopiraj") { _, _ ->
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(naziv, prepis))
            }
            .setNeutralButton("Podeli") { _, _ ->
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, naziv).putExtra(Intent.EXTRA_TEXT, prepis), naziv))
            }
            .setNegativeButton("Zatvori", null)
            .show()
    }

    // ---------- podešavanja ----------

    private fun karticaPodesavanja(): View {
        val (kartica, s) = kartica("Podešavanja")
        val kljuc = TextInputEditText(this).apply {
            setText(pod.geminiKljuc)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        s.addView(TextInputLayout(this).apply {
            hint = "Gemini API ključ"
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            addView(kljuc)
        })
        s.addView(telo("Besplatan ključ se pravi na aistudio.google.com/apikey. Snimak ide Google-u samo kad izabereš prepis."))
        s.addView(dugme("Sačuvaj") {
            pod.geminiKljuc = kljuc.text?.toString().orEmpty()
            poruka("Sačuvano")
        })

        s.addView(TextView(this).apply {
            text = "Način snimanja"
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(12), 0, 0)
        })
        val nacini = listOf(
            Podesavanja.NACIN_INTERNO to "Zvuk poziva iz telefona, pa mikrofon",
            Podesavanja.NACIN_MIKROFON to "Samo mikrofon",
            Podesavanja.NACIN_TELEFON to "Samo ugrađeno snimanje telefona",
        )
        s.addView(RadioGroup(this).apply {
            nacini.forEach { (kljuc, opis) ->
                addView(RadioButton(context).apply {
                    id = View.generateViewId()
                    text = opis
                    minHeight = dp(48)
                    isChecked = pod.nacin == kljuc
                    setOnCheckedChangeListener { _, c -> if (c) { pod.nacin = kljuc; osveziDozvole() } }
                })
            }
        })
        s.addView(telo("Zvuk poziva čuje oba smera, ali ga mnogi telefoni ne puštaju aplikacijama; tada snimanje samo pređe na mikrofon. Mikrofon jasno čuje tebe, a sagovornika samo na zvučniku. Ugrađeno snimanje (Samsung: Telefon → ⋮ → Podešavanja → Snimanje poziva) čuje oba smera, a aplikacija njegove snimke pronalazi sama."))
        s.addView(dugme("Otvori podešavanja poziva u Telefonu", tonal = true) {
            runCatching { startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }
                .onFailure { poruka("Telefon ne nudi ova podešavanja spolja") }
        })
        s.addView(telo("Prepis kreće samo na dugme „Prepiši“ kod poziva. Bez interneta čeka i kreće čim se veza vrati."))
        return kartica
    }

    // ---------- ažuriranje ----------

    private fun dugmeAzuriranja(): View {
        azuriranjeDugme = dugme("", tonal = true) { osveziAzuriranje(rucno = true) }.apply {
            minHeight = dp(64)
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            }
        }
        return azuriranjeDugme
    }

    private val podaciAzuriranja by lazy { getSharedPreferences("azuriranje", MODE_PRIVATE) }
    private val verzijaAplikacije by lazy { Azuriranje.trenutnaVerzija(this) }

    private fun pozivIliPrepisUToku(): Boolean {
        if (SnimacServis.snimanjeIliObradaUToku || Poslovi.aktivniPrepisi.get() > 0) return true
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return false
        return runCatching { getSystemService(TelecomManager::class.java)?.isInCall ?: true }.getOrDefault(true)
    }

    private fun osveziAzuriranje(rucno: Boolean = false) {
        val dozvola = Azuriranje.smeDaInstalira(this)
        val zauzeto = pozivIliPrepisUToku()
        val oznaka = tokAzuriranja.izdanje?.oznaka.orEmpty()
        val pokusano = podaciAzuriranja.getString("pokusano", null) == oznaka
        if (!isFinishing && !isDestroyed && hasWindowFocus()) {
            when (korakAzuriranja(tokAzuriranja.stanje, dozvola, zauzeto, pokusano, rucno)) {
                KorakAzuriranja.CEKAJ -> Unit
                KorakAzuriranja.PROVERI -> proveriAzuriranje()
                KorakAzuriranja.DOZVOLA -> startActivity(Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"),
                ))
                KorakAzuriranja.PREUZMI -> tokAzuriranja.izdanje?.let(::preuzmiIzdanje)
                KorakAzuriranja.INSTALIRAJ -> otvoriInstalater()
            }
        }
        val stanje = tokAzuriranja.stanje
        azuriranjeDugme.text = tekstAzuriranja(
            verzijaAplikacije, stanje, oznaka, tokAzuriranja.napredak, dozvola, zauzeto, pokusano,
        )
        azuriranjeDugme.isEnabled = korakAzuriranja(stanje, dozvola, zauzeto, pokusano, rucno = true) != KorakAzuriranja.CEKAJ
    }

    private fun proveriAzuriranje() {
        val prethodnoStanje = tokAzuriranja.stanje
        val prethodnoIzdanje = tokAzuriranja.izdanje
        tokAzuriranja.poslednjaProvera = android.os.SystemClock.elapsedRealtime()
        tokAzuriranja.stanje = StanjeAzuriranja.PROVERA
        val verzija = verzijaAplikacije
        thread {
            val rezultat = runCatching { Azuriranje.poslednje() }
            runOnUiThread {
                val izdanje = rezultat.getOrNull()?.takeIf { Azuriranje.novije(verzija, it.oznaka) }
                if (rezultat.isFailure && prethodnoIzdanje != null) {
                    // Ponovni ručni pokušaj ostaje dostupan i ako GitHub privremeno nije dostupan.
                    tokAzuriranja.stanje = prethodnoStanje
                } else {
                    tokAzuriranja.izdanje = izdanje
                    val isto = izdanje != null && izdanje == prethodnoIzdanje
                    if (!isto) tokAzuriranja.apk = null
                    tokAzuriranja.stanje = when {
                        rezultat.isFailure -> StanjeAzuriranja.GRESKA_PROVERE
                        isto -> prethodnoStanje.let {
                            if (it == StanjeAzuriranja.GRESKA_PROVERE) StanjeAzuriranja.NOVO else it
                        }
                        izdanje != null -> StanjeAzuriranja.NOVO
                        else -> StanjeAzuriranja.AZURNO
                    }
                }
            }
        }
    }

    private fun preuzmiIzdanje(izdanje: Azuriranje.Izdanje) {
        podaciAzuriranja.edit().putString("pokusano", izdanje.oznaka).apply()
        tokAzuriranja.napredak = null
        tokAzuriranja.stanje = StanjeAzuriranja.PREUZIMANJE
        val app = applicationContext
        thread {
            val rezultat = runCatching {
                Azuriranje.preuzmi(app, izdanje.adresaApk) { procenat ->
                    runOnUiThread { tokAzuriranja.napredak = procenat }
                }
            }
            runOnUiThread {
                tokAzuriranja.apk = rezultat.getOrNull()
                tokAzuriranja.stanje = if (rezultat.isSuccess) StanjeAzuriranja.SPREMNO else StanjeAzuriranja.GRESKA_PREUZIMANJA
            }
        }
    }

    private fun otvoriInstalater() {
        val apk = tokAzuriranja.apk
        if (apk == null || !apk.isFile) {
            tokAzuriranja.stanje = StanjeAzuriranja.GRESKA_PREUZIMANJA
            return
        }
        tokAzuriranja.stanje = StanjeAzuriranja.INSTALACIJA
        runCatching { instalater.launch(Azuriranje.instalacija(this, apk)) }
            .onFailure { tokAzuriranja.stanje = StanjeAzuriranja.GRESKA_INSTALACIJE }
    }

    // ---------- dnevnik ----------

    private fun karticaDnevnika(): View {
        val (kartica, s) = kartica("Dnevnik snimanja")
        s.addView(telo("Šta se dešavalo tokom poslednjih poziva, najnovije gore. Ako poziv nije snimljen, kopiraj ovo i pošalji."))
        dnevnikTekst = TextView(this).apply {
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(0, dp(6), 0, dp(6))
        }
        s.addView(dnevnikTekst)
        s.addView(red(
            dugme("Kopiraj", tonal = true) {
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Dnevnik", Dnevnik.procitaj(this)))
                poruka("Kopirano")
            },
            dugme("Obriši", tonal = true) { Dnevnik.obrisi(this); osveziDnevnik() },
        ))
        return kartica
    }

    private fun osveziDnevnik() {
        if (!::dnevnikTekst.isInitialized) return
        dnevnikTekst.text = Dnevnik.procitaj(this).ifBlank {
            if (pristupacnostUkljucena()) "Još nema zapisa. Pozovi nekoga, pa se vrati ovde."
            else "Još nema zapisa. Pristupačnost → Pozivi nije uključena."
        }
    }

    // ---------- gradivni elementi ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun kartica(naslov: String): Pair<MaterialCardView, LinearLayout> {
        val unutra = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
            addView(TextView(context).apply {
                text = naslov
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
            })
        }
        val k = MaterialCardView(this).apply {
            radius = dp(20).toFloat()
            cardElevation = 0f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) }
            addView(unutra)
        }
        return k to unutra
    }

    private fun telo(t: String) = TextView(this).apply {
        text = t
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
        alpha = 0.75f
        setPadding(0, dp(2), 0, dp(4))
    }

    private fun dugme(t: String, tonal: Boolean = false, akcija: () -> Unit) =
        MaterialButton(this, null, if (tonal) com.google.android.material.R.attr.materialButtonOutlinedStyle else com.google.android.material.R.attr.materialButtonStyle).apply {
            text = t
            setOnClickListener { akcija() }
        }

    private fun red(vararg dugmad: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        dugmad.forEach {
            addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        }
    }

    private fun poruka(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun trajanje(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    companion object {
        const val EXTRA_POZIV = "poziv"
        private val tokAzuriranja = TokAzuriranja()
    }
}
