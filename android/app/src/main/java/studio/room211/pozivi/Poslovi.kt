package studio.room211.pozivi

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object Poslovi {
    internal val aktivniPrepisi = AtomicInteger()
    private const val ODRZAVANJE = "odrzavanje"

    /** Prepis čeka internet u redu poslova, pa dugme radi i bez mreže. */
    fun prepisi(context: Context, id: String) {
        Pozivi.izmeni(context, id) { it.copy(status = Poziv.STATUS_CEKA, greska = "") }
        val posao = OneTimeWorkRequestBuilder<PrepisPosao>()
            .setInputData(workDataOf("id" to id, "trazeno" to System.currentTimeMillis()))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("prepis-$id", ExistingWorkPolicy.REPLACE, posao)
    }

    fun otkazi(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork("prepis-$id")
        Pozivi.izmeni(context, id) { if (it.status == Poziv.STATUS_GOTOVO) it else it.copy(status = Poziv.STATUS_NIJE) }
    }

    /** Svakog sata: novi sistemski snimci. */
    fun zakaziOdrzavanje(context: Context) {
        val posao = PeriodicWorkRequestBuilder<OdrzavanjePosao>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(ODRZAVANJE, ExistingPeriodicWorkPolicy.KEEP, posao)
    }

    fun skenirajUskoro(context: Context) {
        val posao = OneTimeWorkRequestBuilder<OdrzavanjePosao>()
            .setInitialDelay(15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sken", ExistingWorkPolicy.REPLACE, posao)
    }

    /** Novi sistemski snimci idu na spisak; prepis kreće samo na dugme. */
    fun skeniraj(context: Context): List<Poziv> =
        Pozivi.dodaj(context, SistemskiSnimci.pronadji(context))
}

class OdrzavanjePosao(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Poslovi.skeniraj(applicationContext)
        return Result.success()
    }
}

class PrepisPosao(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Poslovi.aktivniPrepisi.incrementAndGet()
        return try {
            uradiPrepis()
        } finally {
            Poslovi.aktivniPrepisi.decrementAndGet()
        }
    }

    private fun uradiPrepis(): Result {
        val ctx = applicationContext
        val id = inputData.getString("id") ?: return Result.failure()
        val poziv = Pozivi.nadji(ctx, id) ?: return Result.failure()
        Pozivi.izmeni(ctx, id) { it.copy(status = Poziv.STATUS_RADI, greska = "") }
        val privremeni = mutableListOf<File>()
        return try {
            val pocetak = System.currentTimeMillis()
            val red = if (runAttemptCount == 0) pocetak - inputData.getLong("trazeno", pocetak) else 0L
            val kljuc = Podesavanja(ctx).geminiKljuc
            var model = Gemini.MODEL_ZA_PREPIS
            val tekst = try {
                brzi(ctx, poziv, kljuc, privremeni)
            } catch (e: Exception) {
                if (e is IOException || kljuc.isBlank()) throw e
                // Kvota, model ili odsečen prepis: opšti model je sporiji, ali nezavisan.
                model = "${Gemini.PODRAZUMEVANI_MODEL} (${e.message})"
                val (zvuk, mime) = pripremi(ctx, Uri.parse(poziv.uri), privremeni)
                Gemini.prepisi(kljuc, Gemini.PODRAZUMEVANI_MODEL, zvuk, mime)
            }
            Dnevnik.upisi(ctx, "Prepis: snimak ${poziv.trajanjeMs / 1000} s, čekanje u redu ${red / 1000} s, " +
                "obrada ${(System.currentTimeMillis() - pocetak) / 1000} s, $model")
            Pozivi.izmeni(ctx, id) { it.copy(status = Poziv.STATUS_GOTOVO, tekst = tekst, greska = "") }
            javi(ctx, poziv, "Prepis je gotov")
            Result.success()
        } catch (e: Exception) {
            val ponovi = (e is IOException || (e is Gemini.GreskaGemini && e.ponovi)) && runAttemptCount < 5
            val poruka = e.message ?: e.javaClass.simpleName
            Pozivi.izmeni(ctx, id) {
                it.copy(status = if (ponovi) Poziv.STATUS_CEKA else Poziv.STATUS_GRESKA, greska = poruka)
            }
            if (!ponovi) javi(ctx, poziv, "Prepis nije uspeo: $poruka")
            if (ponovi) Result.retry() else Result.failure()
        } finally {
            privremeni.forEach { it.delete() }
        }
    }

    private fun brzi(ctx: Context, poziv: Poziv, kljuc: String, privremeni: MutableList<File>): String {
        val uri = Uri.parse(poziv.uri)
        val fajl = uri.takeIf { it.scheme == "file" }?.path?.let(::File)
        if (fajl != null && !fajl.exists()) throw IllegalStateException("Snimak više ne postoji.")
        val prepis = Prepis(ctx.cacheDir, { zvuk, mime -> Gemini.prepoznaj(kljuc, zvuk, mime) })
        val dolazni = Sagovornici.zapis(ctx, poziv)?.dolazni
        if (poziv.izvor == Poziv.IZVOR_APLIKACIJA && fajl?.extension == "wav") {
            return prepis.uradi(null, { fajl }, dolazni)
        }
        val mime = Gemini.zaSlanje(vrsta(ctx, uri))
        val kratak = poziv.trajanjeMs in 1..(Prepis.DEO_S * 1000).toLong()
        val original = if (mime != null && kratak) {
            val f = fajl ?: File(ctx.cacheDir, "prepis-${System.nanoTime()}").also { kopija ->
                privremeni += kopija
                ctx.contentResolver.openInputStream(uri)?.use { ulaz -> kopija.outputStream().use { ulaz.copyTo(it) } }
                    ?: throw IllegalStateException("Snimak više ne postoji.")
            }
            f.takeIf { it.length() <= NAJVISE_ORIGINAL }?.let { it to mime }
        } else null
        val wav = File(ctx.cacheDir, "prepis-${System.nanoTime()}.wav").also { privremeni += it }
        return prepis.uradi(original, { WavPretvarac.pretvori(ctx, uri, wav) }, dolazni)
    }

    private fun pripremi(ctx: Context, uri: Uri, privremeni: MutableList<File>): Pair<File, String> {
        val mime = vrsta(ctx, uri)
        if (mime in Gemini.PODRZANI) {
            if (uri.scheme == "file") return File(uri.path!!) to mime
            val kopija = File(ctx.cacheDir, "prepis-${System.nanoTime()}").also { privremeni += it }
            ctx.contentResolver.openInputStream(uri)?.use { ulaz -> kopija.outputStream().use { ulaz.copyTo(it) } }
                ?: throw IOException("Snimak više ne postoji.")
            return kopija to mime
        }
        val wav = File(ctx.cacheDir, "prepis-${System.nanoTime()}.wav").also { privremeni += it }
        return WavPretvarac.pretvori(ctx, uri, wav) to "audio/wav"
    }

    private fun vrsta(ctx: Context, uri: Uri): String {
        val tip = if (uri.scheme == "content") ctx.contentResolver.getType(uri) else null
        if (!tip.isNullOrBlank() && tip != "application/octet-stream") return tip
        return when (uri.lastPathSegment.orEmpty().substringAfterLast('.').lowercase()) {
            "aac" -> "audio/aac"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "audio/mp4"
        }
    }

    private companion object {
        /** Veći original je brže sažeti nego poslati. */
        const val NAJVISE_ORIGINAL = 6L * 1024 * 1024
    }

    private fun javi(ctx: Context, poziv: Poziv, poruka: String) {
        val otvori = PendingIntent.getActivity(
            ctx, poziv.id.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_POZIV, poziv.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, Obavestenja.KANAL_PREPIS)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle(poziv.naziv)
            .setContentText(poruka)
            .setContentIntent(otvori)
            .setAutoCancel(true)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java)?.notify(poziv.id.hashCode(), n) }
    }
}
