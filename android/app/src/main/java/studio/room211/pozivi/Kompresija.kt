package studio.room211.pozivi

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Rad sa našim WAV-om (16 kHz, mono, 16 bita, zaglavlje od 44 bajta). */
internal object Kompresija {
    const val HZ = 16_000
    const val ZAGLAVLJE = 44L
    const val BAJTOVA_U_SEKUNDI = HZ * 2
    private const val BITA = 32_000

    fun sekundi(wav: File): Double = (wav.length() - ZAGLAVLJE).coerceAtLeast(0) / BAJTOVA_U_SEKUNDI.toDouble()

    /** AAC u m4a, oko osam puta manje od WAV-a. Vraća false ako koder ne radi. */
    fun uM4a(wav: File, odSek: Double, doSek: Double, izlaz: File): Boolean {
        var koder: MediaCodec? = null
        var pakovanje: MediaMuxer? = null
        return runCatching {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, HZ, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BITA)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }
            val k = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also { koder = it }
            k.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            k.start()
            val m = MediaMuxer(izlaz.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { pakovanje = it }
            RandomAccessFile(wav, "r").use { ulaz ->
                val pocetak = bajt(odSek)
                val kraj = minOf(bajt(doSek), wav.length())
                ulaz.seek(pocetak)
                var procitano = 0L
                var traka = -1
                var ulazGotov = false
                var gotovo = false
                val info = MediaCodec.BufferInfo()
                val rok = System.nanoTime() + 120_000_000_000L
                while (!gotovo) {
                    check(System.nanoTime() < rok) { "koder stoji" }
                    if (!ulazGotov) {
                        val i = k.dequeueInputBuffer(5_000)
                        if (i >= 0) {
                            val bafer = k.getInputBuffer(i)!!
                            val komad = ByteArray(minOf(bafer.remaining().toLong(), 8_192L, kraj - pocetak - procitano).coerceAtLeast(0).toInt())
                            ulaz.readFully(komad)
                            bafer.put(komad)
                            val vreme = procitano * 1_000_000 / BAJTOVA_U_SEKUNDI
                            procitano += komad.size
                            ulazGotov = komad.isEmpty()
                            k.queueInputBuffer(i, 0, komad.size, vreme, if (ulazGotov) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        }
                    }
                    val o = k.dequeueOutputBuffer(info, if (ulazGotov) 5_000 else 0)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        traka = m.addTrack(k.outputFormat)
                        m.start()
                    } else if (o >= 0) {
                        val podesavanje = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (info.size > 0 && !podesavanje) m.writeSampleData(traka, k.getOutputBuffer(o)!!, info)
                        gotovo = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        k.releaseOutputBuffer(o, false)
                    }
                }
            }
            m.stop()
            izlaz.length() > 0
        }.getOrDefault(false).also {
            runCatching { koder?.release() }
            runCatching { pakovanje?.release() }
        }
    }

    /** Isečak istog WAV-a, kad koder ne radi. */
    fun isecak(wav: File, odSek: Double, doSek: Double, izlaz: File): File {
        RandomAccessFile(wav, "r").use { ulaz ->
            val od = bajt(odSek)
            var ostalo = minOf(bajt(doSek), wav.length()) - od
            ulaz.seek(od)
            izlaz.outputStream().use { out ->
                out.write(WavPretvarac.zaglavlje(ostalo.toInt(), HZ))
                val bafer = ByteArray(64 * 1024)
                while (ostalo > 0) {
                    val n = ulaz.read(bafer, 0, minOf(ostalo, bafer.size.toLong()).toInt())
                    if (n <= 0) break
                    out.write(bafer, 0, n)
                    ostalo -= n
                }
            }
        }
        return izlaz
    }

    fun glasnoca(wav: File): Glasnoca = wav.inputStream().buffered(256 * 1024).use { ulaz ->
        ulaz.skip(ZAGLAVLJE)
        val okvir = ByteArray(BAJTOVA_U_SEKUNDI / 10)
        val sve = ArrayList<Float>()
        while (true) {
            var n = 0
            while (n < okvir.size) { val k = ulaz.read(okvir, n, okvir.size - n); if (k <= 0) break; n += k }
            if (n < 2) break
            val uzorci = ByteBuffer.wrap(okvir, 0, n - n % 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            var zbir = 0.0
            val broj = uzorci.remaining()
            while (uzorci.hasRemaining()) { val u = uzorci.get().toDouble(); zbir += u * u }
            sve += sqrt(zbir / broj).toFloat()
        }
        Glasnoca(sve.toFloatArray())
    }

    private fun bajt(sek: Double): Long = ZAGLAVLJE + (sek * HZ).toLong() * 2
}
