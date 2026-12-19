package com.fatih.fatixvid

import java.io.OutputStream
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Gaya irama yang bisa dihasilkan otomatis. Semua suara disintesis langsung di perangkat
 * (tanpa berkas sampel), jadi tidak ada masalah hak cipta dan tidak menambah ukuran aplikasi.
 */
enum class RhythmStyle(val label: String, val defaultBpm: Int, val minBpm: Int, val maxBpm: Int) {
    POP("Pop", 108, 80, 140),
    HIPHOP("Hip-hop", 90, 70, 110),
    LOFI("Lo-fi", 78, 60, 100),
    EDM("EDM", 126, 110, 150),
    DANGDUT("Dangdut", 118, 90, 150),
}

// ---------------------------------------------------------------------------------------------
// Konfigurasi gaya
// ---------------------------------------------------------------------------------------------

private enum class KickKind { PUNCH, BOOM, SOFT, FOUR, DUNG }
private enum class SnareKind { SNARE, CLAP, SOFT, TAK }
private enum class BassKind { SUB808, SAW, PLUCK, SOFT }
private enum class ChordKind { EP, ARP, STRUM, STAB }
private enum class LeadKind { SOFT, PLUCK, SAW, FLUTE, EP }

private val MAJOR = intArrayOf(0, 2, 4, 5, 7, 9, 11)
private val MINOR = intArrayOf(0, 2, 3, 5, 7, 8, 10)
private val HARMONIC_MINOR = intArrayOf(0, 2, 3, 5, 7, 8, 11)

/** Satu "mode" musik: tangga nada + daftar urutan akor (derajat tangga nada, 0 = I). */
private class Mode(val scale: IntArray, val seventh: Boolean, val progs: List<IntArray>)

/**
 * Pola 16 langkah (satu birama 4/4 dalam not 1/16):
 * '.' kosong, 'X' keras, 'x' sedang, 'o' pelan. Pola bass memakai 'r' (nada dasar), '5' (kuint), 't' (terts), 'o' (oktaf).
 */
private class Cfg(
    val modes: List<Mode>,
    val swing: Float,
    val kickKind: KickKind, val kick: String, val ghostKick: IntArray,
    val snareKind: SnareKind, val snare: String, val ghostSnare: IntArray,
    val hat: String, val openHat: String,
    val bassKind: BassKind, val bass: String,
    val chordKind: ChordKind, val chords: String, val pad: Float,
    val leadKind: LeadKind, val leadDensity: Float, val leadBase: Int,
    val duck: Float,
    val echo: Float,
    val lowpassHz: Float,
    val crackle: Float,
    val fillProb: Float,
    val jitterMs: Float,
    // keras relatif tiap bagian
    val gDrums: Float, val gHat: Float, val gBass: Float, val gChords: Float, val gLead: Float,
    val master: Float,
)

private fun mode(scale: IntArray, seventh: Boolean, vararg progs: IntArray) = Mode(scale, seventh, progs.toList())

private fun cfgFor(style: RhythmStyle): Cfg = when (style) {
    RhythmStyle.POP -> Cfg(
        modes = listOf(
            mode(MAJOR, false, intArrayOf(0, 4, 5, 3), intArrayOf(5, 3, 0, 4), intArrayOf(0, 5, 3, 4), intArrayOf(0, 3, 5, 4)),
        ),
        swing = 0f,
        kickKind = KickKind.PUNCH, kick = "X.......x.x.....", ghostKick = intArrayOf(14),
        snareKind = SnareKind.SNARE, snare = "....X.......X...", ghostSnare = intArrayOf(),
        hat = "x.o.x.o.x.o.x.o.", openHat = "..............x.",
        bassKind = BassKind.PLUCK, bass = "r..r..r.r..r..5.",
        chordKind = ChordKind.ARP, chords = "x.x.x.x.x.x.x.x.", pad = 0.5f,
        leadKind = LeadKind.SOFT, leadDensity = 0.6f, leadBase = 72,
        duck = 0f, echo = 0.3f, lowpassHz = 0f, crackle = 0f,
        fillProb = 0.5f, jitterMs = 3f,
        gDrums = 1f, gHat = 0.45f, gBass = 0.6f, gChords = 0.5f, gLead = 0.5f,
        master = 0.45f,
    )

    RhythmStyle.HIPHOP -> Cfg(
        modes = listOf(
            mode(MINOR, true, intArrayOf(0, 5, 2, 6), intArrayOf(0, 3, 6, 2), intArrayOf(0, 2, 5, 6)),
        ),
        swing = 0.12f,
        kickKind = KickKind.BOOM, kick = "X......x..x.....", ghostKick = intArrayOf(14),
        snareKind = SnareKind.SNARE, snare = "....X.......X...", ghostSnare = intArrayOf(7, 15),
        hat = "x.o.x.o.x.o.x.o.", openHat = "..............o.",
        bassKind = BassKind.SUB808, bass = "r......r..r.....",
        chordKind = ChordKind.EP, chords = "x.....x...x.....", pad = 0.3f,
        leadKind = LeadKind.PLUCK, leadDensity = 0.45f, leadBase = 72,
        duck = 0f, echo = 0.35f, lowpassHz = 0f, crackle = 0f,
        fillProb = 0.4f, jitterMs = 4f,
        gDrums = 1f, gHat = 0.45f, gBass = 0.42f, gChords = 0.8f, gLead = 0.6f,
        master = 0.42f,
    )

    RhythmStyle.LOFI -> Cfg(
        modes = listOf(
            mode(MAJOR, true, intArrayOf(1, 4, 0, 5), intArrayOf(0, 5, 1, 4), intArrayOf(3, 2, 1, 0)),
            mode(MINOR, true, intArrayOf(0, 3, 6, 2), intArrayOf(0, 5, 3, 6), intArrayOf(5, 6, 0, 0)),
        ),
        swing = 0.2f,
        kickKind = KickKind.SOFT, kick = "X.....x...x.....", ghostKick = intArrayOf(14),
        snareKind = SnareKind.SOFT, snare = "....x.......x...", ghostSnare = intArrayOf(7, 15),
        hat = "o.o.o.o.o.o.o.o.", openHat = "................",
        bassKind = BassKind.SOFT, bass = "r......r.....5..",
        chordKind = ChordKind.EP, chords = "x.....x.......x.", pad = 0.35f,
        leadKind = LeadKind.EP, leadDensity = 0.4f, leadBase = 69,
        duck = 0f, echo = 0.35f, lowpassHz = 5500f, crackle = 0.02f,
        fillProb = 0.2f, jitterMs = 6f,
        gDrums = 0.9f, gHat = 0.5f, gBass = 0.55f, gChords = 0.9f, gLead = 0.6f,
        master = 0.42f,
    )

    RhythmStyle.EDM -> Cfg(
        modes = listOf(
            mode(MINOR, false, intArrayOf(0, 5, 2, 6), intArrayOf(0, 2, 5, 6), intArrayOf(0, 6, 5, 4)),
        ),
        swing = 0f,
        kickKind = KickKind.FOUR, kick = "X...X...X...X...", ghostKick = intArrayOf(),
        snareKind = SnareKind.CLAP, snare = "....X.......X...", ghostSnare = intArrayOf(),
        hat = "x.x.x.x.x.x.x.x.", openHat = "..x...x...x...x.",
        bassKind = BassKind.SAW, bass = "..r...r...r...r.",
        chordKind = ChordKind.STAB, chords = "x..x..x...x.x...", pad = 0.45f,
        leadKind = LeadKind.SAW, leadDensity = 0.7f, leadBase = 67,
        duck = 0.6f, echo = 0.35f, lowpassHz = 0f, crackle = 0f,
        fillProb = 0.5f, jitterMs = 0f,
        gDrums = 1f, gHat = 0.45f, gBass = 0.7f, gChords = 0.45f, gLead = 0.45f,
        master = 0.58f,
    )

    RhythmStyle.DANGDUT -> Cfg(
        modes = listOf(
            mode(HARMONIC_MINOR, false, intArrayOf(0, 3, 4, 0), intArrayOf(0, 5, 4, 0), intArrayOf(0, 0, 3, 4)),
        ),
        swing = 0f,
        kickKind = KickKind.DUNG, kick = "X.......x..o....", ghostKick = intArrayOf(),
        snareKind = SnareKind.TAK, snare = "....x.x.....x.x.", ghostSnare = intArrayOf(2, 10),
        hat = "o.o.o.o.o.o.o.o.", openHat = "................",
        bassKind = BassKind.PLUCK, bass = "r..5..r.r..5..o.",
        chordKind = ChordKind.STRUM, chords = "..x...x...x...x.", pad = 0.25f,
        leadKind = LeadKind.FLUTE, leadDensity = 0.8f, leadBase = 72,
        duck = 0f, echo = 0.2f, lowpassHz = 0f, crackle = 0f,
        fillProb = 0.6f, jitterMs = 3f,
        gDrums = 1f, gHat = 0.45f, gBass = 0.7f, gChords = 0.5f, gLead = 0.5f,
        master = 0.5f,
    )
}

// ---------------------------------------------------------------------------------------------
// Alat bantu DSP
// ---------------------------------------------------------------------------------------------

private val SIN_TAB = FloatArray(4098) { sin(2.0 * PI * it / 4096.0).toFloat() }
private val TWO_PI_F = (2.0 * PI).toFloat()

/** Sinus dari fase dalam satuan siklus (periode 1), tabel + interpolasi linear. */
private fun fsin(cycles: Float): Float {
    val x = cycles - floor(cycles)
    val p = x * 4096f
    val i = p.toInt()
    val f = p - i
    return SIN_TAB[i] + (SIN_TAB[i + 1] - SIN_TAB[i]) * f
}

/** Aproksimasi tanh yang murah, terpotong tepat di +-1. */
private fun ftanh(x: Float): Float {
    if (x >= 3f) return 1f
    if (x <= -3f) return -1f
    val x2 = x * x
    return x * (27f + x2) / (27f + 9f * x2)
}

/** Saw dengan koreksi PolyBLEP (mengurangi aliasing). t = fase 0..1, dt = frekuensi / laju sampel. */
private fun blepSaw(t: Float, dt: Float): Float {
    var v = 2f * t - 1f
    if (t < dt) {
        val x = t / dt
        v -= x + x - x * x - 1f
    } else if (t > 1f - dt) {
        val x = (t - 1f) / dt
        v -= x * x + x + x + 1f
    }
    return v
}

private fun midiHz(m: Int): Float = 440f * 2f.pow((m - 69) / 12f)

/** Penahan di ujung: knee lunak mulai 0.7, mendekati 1.0 tanpa memotong keras. */
private fun softLimit(x: Float): Float {
    val a = abs(x)
    if (a <= 0.7f) return x
    val y = 0.7f + 0.3f * ftanh((a - 0.7f) / 0.3f)
    return if (x < 0f) -y else y
}

// ---------------------------------------------------------------------------------------------
// Sintesis
// ---------------------------------------------------------------------------------------------

/**
 * Penghasil irama otomatis. Satu instans = satu lagu: tangga nada, nada dasar, urutan akor, melodi, dan variasi
 * semuanya ditentukan oleh [seed], jadi seed berbeda menghasilkan irama berbeda, seed yang sama selalu sama.
 *
 * Penyintesis bekerja per birama dengan jendela dua birama sehingga memori konstan berapa pun durasinya.
 * Keluaran: WAV PCM 16-bit stereo 44,1 kHz yang ditulis bertahap ke [OutputStream].
 */
class RhythmSynth(private val style: RhythmStyle, bpm: Int, seed: Long) {

    companion object {
        const val SAMPLE_RATE = 44100

        /** Header WAV 44 byte untuk [frames] bingkai stereo 16-bit. */
        fun wavHeader(frames: Long): ByteArray {
            val dataBytes = frames * 4L
            val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray(Charsets.US_ASCII))
            h.putInt((36L + dataBytes).toInt())
            h.put("WAVE".toByteArray(Charsets.US_ASCII))
            h.put("fmt ".toByteArray(Charsets.US_ASCII))
            h.putInt(16)
            h.putShort(1) // PCM
            h.putShort(2) // stereo
            h.putInt(SAMPLE_RATE)
            h.putInt(SAMPLE_RATE * 4)
            h.putShort(4)
            h.putShort(16)
            h.put("data".toByteArray(Charsets.US_ASCII))
            h.putInt(dataBytes.toInt())
            return h.array()
        }
    }

    private val cfg = cfgFor(style)
    private val sr = SAMPLE_RATE.toFloat()
    private val bpmC = bpm.coerceIn(50, 200)
    private val spStep: Double = SAMPLE_RATE * 60.0 / bpmC / 4.0 // sampel per not 1/16
    private val barLen: Double = spStep * 16.0
    private val win: Int = ceil(barLen * 2.0).toInt() + 64

    private val rng = Random(seed)
    private val melRng = Random(seed * 31L + 7L)
    private var ns: Int = (seed.toInt() xor 0x2545F491) or 1

    // Bus keluaran (jendela dua birama): drum, musik (bass + akor), lead; duck = kurva sidechain.
    private val dL = FloatArray(win)
    private val dR = FloatArray(win)
    private val mL = FloatArray(win)
    private val mR = FloatArray(win)
    private val lL = FloatArray(win)
    private val lR = FloatArray(win)
    private val duck = FloatArray(win) { 1f }

    // Echo (ping-pong) untuk lead
    private val echoLen = max(1, (spStep * 3.0).roundToInt())
    private val outBuf = ByteArray((ceil(barLen).toInt() + 4) * 4) // dipakai ulang tiap birama (hindari tekanan GC)
    private val echoL = FloatArray(echoLen)
    private val echoR = FloatArray(echoLen)
    private var echoPos = 0

    // Penyaring master (lo-fi)
    private val lpA: Float = if (cfg.lowpassHz > 0f) 1f - exp(-TWO_PI_F * cfg.lowpassHz / sr) else 1f
    private var lpL = 0f
    private var lpR = 0f
    private var crackAmp = 0f

    // Nada lagu
    private val mode: Mode = cfg.modes[rng.nextInt(cfg.modes.size)]
    private val tonic: Int = rng.nextInt(12).let { if (it >= 6) it - 12 else it } // -6..5 semiton dari C
    private val progOrder: List<Int> = mode.progs.indices.toList().shuffled(rng)

    private var totalBars = 1
    private val phraseCache = HashMap<Int, List<List<LNote>>>()

    private class LNote(val step: Int, val len: Int, val idx: Int, val vel: Float)

    private fun noise(): Float {
        ns = ns xor (ns shl 13)
        ns = ns xor (ns ushr 17)
        ns = ns xor (ns shl 5)
        return ns * 4.656613e-10f
    }

    // ------------------------------------------------------------------ penjadwalan

    /** Menghasilkan [totalFrames] bingkai dan menulisnya (termasuk header WAV) ke [out]. */
    fun render(totalFrames: Long, out: OutputStream, checkCancel: () -> Unit = {}) {
        out.write(wavHeader(totalFrames))
        totalBars = ceil(totalFrames / barLen).toInt().coerceAtLeast(1)
        var written = 0L
        var barStart = 0L
        for (bar in 0 until totalBars) {
            checkCancel()
            scheduleBar(bar)
            val nextStart = Math.round((bar + 1) * barLen)
            val full = (nextStart - barStart).toInt()
            val len = min(full.toLong(), totalFrames - written).toInt().coerceAtLeast(0)
            emit(len, written, totalFrames, out)
            written += len
            shiftWindow(full)
            barStart = nextStart
        }
        if (written < totalFrames) { // pengaman: ukuran data harus sama dengan header
            val pad = ByteArray(((totalFrames - written) * 4).toInt())
            out.write(pad)
        }
        out.flush()
    }

    private fun stepOffset(step: Int): Int {
        val sw = if (step % 2 == 1) cfg.swing * spStep else 0.0
        return (step * spStep + sw).roundToInt()
    }

    private fun jit(): Int =
        if (cfg.jitterMs <= 0f) 0 else ((rng.nextFloat() - 0.5f) * 2f * cfg.jitterMs * sr / 1000f).toInt()

    private fun vel(base: Float): Float = base * (0.9f + rng.nextFloat() * 0.2f)

    private fun velOf(c: Char): Float = when (c) {
        'X' -> 1f
        'x' -> 0.8f
        'o' -> 0.45f
        else -> 0f
    }

    private fun pitchOfIndex(i: Int): Int = 12 * Math.floorDiv(i, 7) + mode.scale[Math.floorMod(i, 7)]

    private fun progFor(bar: Int): IntArray {
        val section = bar / 8
        return mode.progs[progOrder[section % progOrder.size]]
    }

    private fun chordMidi(degree: Int): IntArray {
        val n = if (mode.seventh) 4 else 3
        val notes = IntArray(n) { 60 + tonic + pitchOfIndex(degree + 2 * it) }
        var shift = 0
        while (notes[0] + shift > 61) shift -= 12
        while (notes[0] + shift < 50) shift += 12
        for (k in notes.indices) notes[k] += shift
        return notes
    }

    private fun bassRoot(degree: Int): Int {
        var m = 36 + tonic + pitchOfIndex(degree)
        while (m > 45) m -= 12
        while (m < 33) m += 12
        return m
    }

    private fun scheduleBar(bar: Int) {
        val prog = progFor(bar)
        val degree = prog[bar % prog.size]
        val chord = chordMidi(degree)
        val intro = totalBars >= 8 && bar < 2
        val fill = !intro && bar % 4 == 3 && rng.nextFloat() < cfg.fillProb

        scheduleDrums(intro, fill)
        scheduleBass(degree, chord)
        scheduleChords(chord)
        if (!intro) scheduleLead(bar)
    }

    private fun scheduleDrums(intro: Boolean, fill: Boolean) {
        for (s in 0 until 16) {
            val off = max(0, stepOffset(s) + jit())

            // --- kick
            var kc = cfg.kick[s]
            if (kc == '.' && !intro && s in cfg.ghostKick && rng.nextFloat() < 0.2f) kc = 'o'
            if (kc != '.') {
                val v = vel(velOf(kc)) * cfg.gDrums
                when (cfg.kickKind) {
                    KickKind.PUNCH -> kick(off, v, 130f, 48f, 0.38f, 0.25f, 1.2f)
                    KickKind.BOOM -> kick(off, v, 110f, 42f, 0.55f, 0.15f, 1.6f)
                    KickKind.SOFT -> kick(off, v * 0.9f, 95f, 50f, 0.32f, 0.05f, 0f)
                    KickKind.FOUR -> kick(off, v, 150f, 46f, 0.30f, 0.3f, 1.4f)
                    KickKind.DUNG -> dung(off, v)
                }
                if (cfg.duck > 0f) addDuck(off, cfg.duck)
            }

            // --- snare / clap / tak
            var sc = cfg.snare[s]
            if (intro && sc != '.') sc = '.'
            if (sc == '.' && !intro && s in cfg.ghostSnare && rng.nextFloat() < 0.35f) sc = 'o'
            val inFill = fill && s >= 12
            if (inFill) sc = if (s == 15) 'X' else 'x'
            if (sc != '.') {
                val v = vel(velOf(sc)) * cfg.gDrums * (if (inFill) 0.6f + 0.1f * (s - 12) else 1f)
                when (cfg.snareKind) {
                    SnareKind.SNARE -> snare(off, v, 190f, 0.20f, 0.55f, 0.55f)
                    SnareKind.CLAP -> clap(off, v)
                    SnareKind.SOFT -> snare(off, v * 0.85f, 175f, 0.16f, 0.4f, 0.5f)
                    SnareKind.TAK -> tak(off, v)
                }
            }

            // --- hat
            val oh = cfg.openHat[s]
            val ch = if (intro && s % 4 != 0) '.' else cfg.hat[s]
            if (oh != '.' && !intro && (oh != 'o' || rng.nextFloat() < 0.5f)) {
                hat(off, vel(max(velOf(oh), 0.55f)) * cfg.gHat, 0.2f, 0.3f)
            } else if (ch != '.' && !inFill) {
                hat(off, vel(velOf(ch)) * cfg.gHat, 0.045f, -0.25f)
            }
        }
    }

    private fun scheduleBass(degree: Int, chord: IntArray) {
        val root = bassRoot(degree)
        val third = chord[1] - chord[0]
        val fifth = chord[2] - chord[0]
        for (s in 0 until 16) {
            val c = cfg.bass[s]
            if (c == '.') continue
            var next = s + 1
            while (next < 16 && cfg.bass[next] == '.') next++
            val gateSteps = next - s
            val semis = when (c) {
                '5' -> fifth
                't' -> third
                'o' -> 12
                else -> 0
            }
            val hz = midiHz(root + semis)
            val off = max(0, stepOffset(s) + jit() / 2)
            val gate = (gateSteps * spStep * (if (cfg.bassKind == BassKind.SUB808) 1.0 else 0.9)).toInt()
            bassNote(off, gate, hz, vel(if (s == 0) 1f else 0.85f) * cfg.gBass)
        }
    }

    private fun scheduleChords(chord: IntArray) {
        // lapisan pad panjang
        if (cfg.pad > 0f) {
            for ((k, m) in chord.withIndex()) {
                val pan = if (k % 2 == 0) -0.5f else 0.5f
                padNote(0, (barLen * 1.02).toInt(), midiHz(m), cfg.pad * cfg.gChords, pan)
            }
        }
        var arp = 0
        val seq = if (chord.size == 4) intArrayOf(0, 1, 2, 3, 2, 1) else intArrayOf(0, 1, 2, 1)
        for (s in 0 until 16) {
            val c = cfg.chords[s]
            if (c == '.') continue
            var next = s + 1
            while (next < 16 && cfg.chords[next] == '.') next++
            val lenSamples = ((next - s) * spStep * 0.96).toInt()
            val off0 = max(0, stepOffset(s) + jit())
            val v = vel(velOf(c)) * cfg.gChords
            when (cfg.chordKind) {
                ChordKind.ARP -> {
                    val m = chord[seq[arp % seq.size]] + 12
                    arp++
                    pluckNote(off0, (spStep * 3.0).toInt(), midiHz(m), v * 0.8f, 0.2f, 5f, 0.1f)
                }
                ChordKind.EP -> for ((k, m) in chord.withIndex()) {
                    epNote(off0 + k * (0.007f * sr).toInt(), min(lenSamples, (barLen * 0.75).toInt()), midiHz(m), v * 0.7f, (k - 1) * 0.3f)
                }
                ChordKind.STRUM -> {
                    val notes = chord + (chord[0] + 12)
                    for ((k, m) in notes.withIndex()) {
                        pluckNote(off0 + k * (0.012f * sr).toInt(), lenSamples, midiHz(m), v * 0.7f, (k - 1.5f) * 0.2f, 7f, 0.5f)
                    }
                }
                ChordKind.STAB -> {
                    for ((k, m) in chord.withIndex()) {
                        stabNote(off0, min(lenSamples, (0.2f * sr).toInt()), midiHz(m), v * 0.55f, (k - 1) * 0.35f)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ melodi

    private val leadLo = 0
    private val leadHi = 9

    private fun nearestChordTone(idx: Int, degree: Int): Int {
        for (d in intArrayOf(0, 1, -1, 2, -2, 3, -3)) {
            val i = idx + d
            val r = Math.floorMod(i - degree, 7)
            if (r == 0 || r == 2 || r == 4) return i.coerceIn(leadLo, leadHi)
        }
        return idx.coerceIn(leadLo, leadHi)
    }

    private fun pickLen(): Int {
        val opts = when {
            cfg.leadDensity > 0.7f -> intArrayOf(1, 2, 2, 2, 2, 3, 4)
            cfg.leadDensity > 0.45f -> intArrayOf(2, 2, 3, 4, 4, 6)
            else -> intArrayOf(2, 4, 4, 6, 8)
        }
        return opts[melRng.nextInt(opts.size)]
    }

    private fun pickDelta(prev: Int): Int {
        val r = melRng.nextFloat()
        var d = when {
            r < 0.12f -> 0
            r < 0.40f -> 1
            r < 0.68f -> -1
            r < 0.78f -> 2
            r < 0.88f -> -2
            r < 0.94f -> 3
            else -> -3
        }
        if (prev >= 8 && d > 0) d = -d
        if (prev <= 1 && d < 0) d = -d
        return d
    }

    private fun genPhrase(prog: IntArray): List<List<LNote>> {
        val out = ArrayList<List<LNote>>(4)
        var prev = 3 + melRng.nextInt(4)
        for (b in 0 until 4) {
            val deg = prog[b % prog.size]
            val notes = ArrayList<LNote>()
            var step = 0
            while (step < 16) {
                val strong = step % 4 == 0
                val restP = (1f - cfg.leadDensity) * (if (strong) 0.35f else 1f)
                if (melRng.nextFloat() < restP) {
                    step += if (melRng.nextBoolean()) 1 else 2
                    continue
                }
                val len = min(pickLen(), 16 - step)
                var idx = prev + pickDelta(prev)
                if (step % 8 == 0 && melRng.nextFloat() < 0.6f) idx = nearestChordTone(idx, deg)
                idx = idx.coerceIn(leadLo, leadHi)
                notes += LNote(step, len, idx, if (strong) 1f else 0.78f)
                prev = idx
                step += len
            }
            if (b == 3) {
                // penutup frasa: bagian akhir diganti satu nada panjang pada nada akor
                notes.removeAll { it.step >= 8 }
                val from = notes.lastOrNull()?.idx ?: prev
                val tone = nearestChordTone(from, deg)
                notes += LNote(8, 8, tone, 1f)
                prev = tone
            }
            out += notes
        }
        return out
    }

    private fun mutate(src: List<List<LNote>>): List<List<LNote>> = src.mapIndexed { b, bar ->
        bar.map { n ->
            if (b != 3 && melRng.nextFloat() < 0.3f) {
                val d = (if (melRng.nextBoolean()) 1 else -1) * (1 + melRng.nextInt(2))
                LNote(n.step, n.len, (n.idx + d).coerceIn(leadLo, leadHi), n.vel)
            } else n
        }
    }

    private fun phrase(p: Int): List<List<LNote>> = phraseCache.getOrPut(p) {
        if (p % 2 == 0) genPhrase(progFor(p * 4)) else mutate(phrase(p - 1))
    }

    private fun scheduleLead(bar: Int) {
        val notes = phrase(bar / 4)[bar % 4]
        for (n in notes) {
            val m = cfg.leadBase + tonic + pitchOfIndex(n.idx)
            val off = max(0, stepOffset(n.step) + jit())
            val gate = (n.len * spStep * 0.92).toInt()
            leadNote(off, gate, midiHz(m), vel(n.vel) * cfg.gLead)
        }
    }

    // ------------------------------------------------------------------ keluaran

    private fun shiftWindow(by: Int) {
        val keep = win - by
        for (a in arrayOf(dL, dR, mL, mR, lL, lR)) {
            if (keep > 0) System.arraycopy(a, by, a, 0, keep)
            java.util.Arrays.fill(a, max(0, keep), win, 0f)
        }
        if (keep > 0) System.arraycopy(duck, by, duck, 0, keep)
        java.util.Arrays.fill(duck, max(0, keep), win, 1f)
    }

    private fun emit(len: Int, startFrame: Long, totalFrames: Long, out: OutputStream) {
        if (len <= 0) return
        val bytes = outBuf
        val fadeIn = (0.02f * sr).toLong().coerceAtLeast(1L)
        val fadeOut = min((1.6f * sr).toLong(), totalFrames / 3).coerceAtLeast(1L)
        val fadeOutStart = totalFrames - fadeOut
        val echoMix = cfg.echo
        val fb = 0.4f
        for (i in 0 until len) {
            // echo ping-pong pada lead
            val ll = lL[i]
            val lr = lR[i]
            val el = echoL[echoPos]
            val er = echoR[echoPos]
            echoL[echoPos] = (ll + lr) * 0.5f + er * fb
            echoR[echoPos] = el * fb
            echoPos++
            if (echoPos == echoLen) echoPos = 0

            val g = duck[i]
            var l = dL[i] + mL[i] * g + ll + el * echoMix * 0.7f
            var r = dR[i] + mR[i] * g + lr + er * echoMix * 0.7f
            l *= cfg.master
            r *= cfg.master

            if (cfg.lowpassHz > 0f) {
                lpL += lpA * (l - lpL)
                lpR += lpA * (r - lpR)
                l = lpL
                r = lpR
            }
            if (cfg.crackle > 0f) {
                if (abs(noise()) < 0.0002f) crackAmp = cfg.crackle * (0.4f + abs(noise()))
                l += noise() * crackAmp + noise() * cfg.crackle * 0.04f
                r += noise() * crackAmp + noise() * cfg.crackle * 0.04f
                crackAmp *= 0.5f
            }

            l = softLimit(l) * 0.95f
            r = softLimit(r) * 0.95f

            val f = startFrame + i
            var fade = 1f
            if (f < fadeIn) fade = f.toFloat() / fadeIn
            if (f > fadeOutStart) fade = min(fade, (totalFrames - f).toFloat() / fadeOut)
            val sl = (l * fade * 32767f).roundToInt().coerceIn(-32768, 32767)
            val sr2 = (r * fade * 32767f).roundToInt().coerceIn(-32768, 32767)
            val o = i * 4
            bytes[o] = sl.toByte()
            bytes[o + 1] = (sl shr 8).toByte()
            bytes[o + 2] = sr2.toByte()
            bytes[o + 3] = (sr2 shr 8).toByte()
        }
        out.write(bytes, 0, len * 4)
    }

    // ------------------------------------------------------------------ suara: drum

    private fun clipN(off: Int, n: Int): Int = if (off < 0 || off >= win) 0 else min(n, win - off)

    private fun addDuck(off: Int, depth: Float) {
        val n = clipN(off, (0.28f * sr).toInt())
        val mul = exp(-1f / (0.085f * sr))
        var d = depth
        for (i in 0 until n) {
            val g = 1f - d
            if (g < duck[off + i]) duck[off + i] = g
            d *= mul
        }
    }

    private fun kick(off: Int, vel: Float, f0: Float, f1: Float, decay: Float, click: Float, drive: Float) {
        val n = clipN(off, (decay * sr).toInt() + 64)
        if (n <= 0) return
        var phase = 0f
        var pitch = f0 - f1
        val pitchMul = exp(-1f / (0.03f * sr))
        val ampMul = exp(-6.9f / (decay * sr))
        var amp = vel
        var ck = click * vel
        val ckMul = exp(-1f / (0.0025f * sr))
        val norm = if (drive > 0f) 1f / ftanh(drive) else 1f
        for (i in 0 until n) {
            phase += (f1 + pitch) / sr
            var s = fsin(phase) * amp + noise() * ck
            if (drive > 0f) s = ftanh(s * drive) * norm
            dL[off + i] += s
            dR[off + i] += s
            amp *= ampMul
            pitch *= pitchMul
            ck *= ckMul
        }
    }

    private fun snare(off: Int, vel: Float, tone: Float, decay: Float, noiseAmt: Float, bodyAmt: Float) {
        val n = clipN(off, (decay * sr).toInt() + 64)
        if (n <= 0) return
        var phase = 0f
        var bend = 0.5f
        val bendMul = exp(-1f / (0.012f * sr))
        var body = bodyAmt * vel
        val bodyMul = exp(-6.9f / (0.1f * sr))
        var nz = noiseAmt * vel
        val nzMul = exp(-6.9f / (decay * sr))
        var lp = 0f
        for (i in 0 until n) {
            phase += tone * (1f + bend) / sr
            val x = noise()
            lp += 0.3f * (x - lp)
            val s = fsin(phase) * body + (x - lp) * nz
            dL[off + i] += s
            dR[off + i] += s
            bend *= bendMul
            body *= bodyMul
            nz *= nzMul
        }
    }

    private fun clap(off: Int, vel: Float) {
        val n = clipN(off, (0.25f * sr).toInt())
        if (n <= 0) return
        var lp1 = 0f
        var lp2 = 0f
        var tail = 1f
        val tailMul = exp(-26f / sr)
        for (i in 0 until n) {
            val t = i / sr
            val burst = if (t < 0.03f) 1f - (t % 0.01f) / 0.01f else 0f
            val env = max(burst * 0.9f, tail) * vel
            val x = noise()
            lp1 += 0.12f * (x - lp1)
            val hp = x - lp1
            lp2 += 0.55f * (hp - lp2)
            val s = lp2 * env * 1.1f
            dL[off + i] += s
            dR[off + i] += s
            tail *= tailMul
        }
    }

    private fun hat(off: Int, vel: Float, decay: Float, pan: Float) {
        val n = clipN(off, (decay * sr).toInt() + 32)
        if (n <= 0) return
        var p1 = 0f
        var lp = 0f
        var amp = vel
        val mul = exp(-6.9f / (decay * sr))
        val gl = if (pan > 0f) 1f - pan else 1f
        val gr = if (pan < 0f) 1f + pan else 1f
        for (i in 0 until n) {
            val x = noise()
            val y1 = x - p1
            p1 = x
            lp += 0.75f * (y1 - lp)
            val s = lp * 0.5f * amp
            dL[off + i] += s * gl
            dR[off + i] += s * gr
            amp *= mul
        }
    }

    /** Kendang rendah ("dung"). */
    private fun dung(off: Int, vel: Float) {
        val n = clipN(off, (0.32f * sr).toInt())
        if (n <= 0) return
        var ph1 = 0f
        var ph2 = 0f
        var pitch = 70f
        val pitchMul = exp(-1f / (0.03f * sr))
        var a1 = vel
        val m1 = exp(-6.9f / (0.3f * sr))
        var a2 = vel * 0.3f
        val m2 = exp(-6.9f / (0.12f * sr))
        var ck = vel * 0.2f
        val ckMul = exp(-1f / (0.004f * sr))
        var lp = 0f
        for (i in 0 until n) {
            val f = 108f + pitch
            ph1 += f / sr
            ph2 += f * 1.58f / sr
            val x = noise()
            lp += 0.15f * (x - lp)
            val s = fsin(ph1) * a1 + fsin(ph2) * a2 + lp * ck
            dL[off + i] += s
            dR[off + i] += s
            a1 *= m1
            a2 *= m2
            ck *= ckMul
            pitch *= pitchMul
        }
    }

    /** Kendang tinggi ("tak"). */
    private fun tak(off: Int, vel: Float) {
        val n = clipN(off, (0.1f * sr).toInt())
        if (n <= 0) return
        var ph1 = 0f
        var ph2 = 0f
        var pitch = 300f
        val pitchMul = exp(-1f / (0.01f * sr))
        var a1 = vel * 0.55f
        val m1 = exp(-6.9f / (0.07f * sr))
        var a2 = vel * 0.3f
        val m2 = exp(-6.9f / (0.035f * sr))
        var an = vel * 0.55f
        val mn = exp(-6.9f / (0.05f * sr))
        var lp = 0f
        for (i in 0 until n) {
            ph1 += (600f + pitch) / sr
            ph2 += 1500f / sr
            val x = noise()
            lp += 0.25f * (x - lp)
            val s = fsin(ph1) * a1 + fsin(ph2) * a2 + (x - lp) * an
            dL[off + i] += s
            dR[off + i] += s
            a1 *= m1
            a2 *= m2
            an *= mn
            pitch *= pitchMul
        }
    }

    // ------------------------------------------------------------------ suara: bass

    private fun bassNote(off: Int, gate: Int, hz: Float, vel: Float) {
        val rel = (0.04f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val atk = (0.003f * sr).coerceAtLeast(1f)
        var ph = 0f
        when (cfg.bassKind) {
            BassKind.SUB808 -> {
                var glide = 1f
                val glideMul = exp(-1f / (0.03f * sr))
                var amp = vel
                val decMul = exp(-1f / (0.9f * sr))
                for (i in 0 until n) {
                    ph += hz * (1f + 0.8f * glide) / sr
                    val s = ftanh(fsin(ph) * 1.6f) * 0.8f
                    val a = if (i < atk) i / atk else 1f
                    val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
                    val o = s * amp * a * fade
                    mL[off + i] += o
                    mR[off + i] += o
                    amp *= decMul
                    glide *= glideMul
                }
            }

            BassKind.SAW -> {
                val dt = hz / sr
                var t = 0f
                var lp = 0f
                var cEnv = 1f
                val cMul = exp(-1f / (0.18f * sr))
                var amp = vel
                val decMul = exp(-1f / (0.8f * sr))
                for (i in 0 until n) {
                    val fc = 150f + 1500f * cEnv
                    val a = min(0.9f, fc * TWO_PI_F / sr)
                    lp += a * (blepSaw(t, dt) - lp)
                    t += dt
                    if (t >= 1f) t -= 1f
                    ph += dt
                    val s = lp * 0.9f + fsin(ph) * 0.5f
                    val e = if (i < atk) i / atk else 1f
                    val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
                    val o = s * amp * e * fade
                    mL[off + i] += o
                    mR[off + i] += o
                    cEnv *= cMul
                    amp *= decMul
                }
            }

            BassKind.PLUCK -> {
                var amp = vel
                val decMul = exp(-1f / (0.4f * sr))
                for (i in 0 until n) {
                    ph += hz / sr
                    val s = fsin(ph) + 0.35f * fsin(ph * 2f) + 0.12f * fsin(ph * 3f)
                    val a = if (i < atk) i / atk else 1f
                    val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
                    val o = s * 0.6f * amp * a * fade
                    mL[off + i] += o
                    mR[off + i] += o
                    amp *= decMul
                }
            }

            BassKind.SOFT -> {
                val atk2 = 0.008f * sr
                var amp = vel
                val decMul = exp(-1f / (1.4f * sr))
                for (i in 0 until n) {
                    ph += hz / sr
                    val s = fsin(ph) + 0.18f * fsin(ph * 2f)
                    val a = if (i < atk2) i / atk2 else 1f
                    val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
                    val o = s * 0.8f * amp * a * fade
                    mL[off + i] += o
                    mR[off + i] += o
                    amp *= decMul
                }
            }
        }
    }

    // ------------------------------------------------------------------ suara: akor

    private fun padNote(off: Int, gate: Int, hz: Float, vel: Float, pan: Float) {
        val rel = (0.35f * sr).toInt()
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val atk = 0.18f * sr
        var p1 = 0f
        var p2 = 0f
        val gl = if (pan > 0f) 1f - pan else 1f
        val gr = if (pan < 0f) 1f + pan else 1f
        for (i in 0 until n) {
            p1 += hz * 1.003f / sr
            p2 += hz * 0.997f / sr
            val a = if (i < atk) i / atk else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val e = a * fade * vel * 0.35f
            val s1 = (fsin(p1) + 0.25f * fsin(p1 * 2f)) * e
            val s2 = (fsin(p2) + 0.25f * fsin(p2 * 2f)) * e
            mL[off + i] += (s1 + s2 * 0.4f) * gl
            mR[off + i] += (s2 + s1 * 0.4f) * gr
        }
    }

    /** Piano elektrik sederhana: nada dasar panjang + dua parsial lonceng yang cepat meredam. */
    private fun epNote(off: Int, gate: Int, hz: Float, vel: Float, pan: Float) {
        val rel = (0.25f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val gl = if (pan > 0f) 1f - pan else 1f
        val gr = if (pan < 0f) 1f + pan else 1f
        var ph = 0f
        var e1 = vel
        var e2 = vel * 0.45f
        var e3 = vel * 0.15f
        val m1 = exp(-1f / (0.9f * sr))
        val m2 = exp(-1f / (0.22f * sr))
        val m3 = exp(-1f / (0.1f * sr))
        val atk = 0.004f * sr
        for (i in 0 until n) {
            ph += hz / sr
            var s = fsin(ph) * e1
            if (e2 > 0.002f) s += fsin(ph * 2f) * e2
            if (e3 > 0.002f) s += fsin(ph * 4f) * e3
            val a = if (i < atk) i / atk else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = s * a * fade * 0.6f
            mL[off + i] += o * gl
            mR[off + i] += o * gr
            e1 *= m1
            e2 *= m2
            e3 *= m3
        }
    }

    /**
     * Petikan senar (gitar / kecapi): harmonik dengan peluruhan makin cepat ke atas.
     * [k0] = laju peluruhan dasar (1/detik), [pick] = banyaknya "bunyi pick" di awal.
     */
    private fun pluckNote(off: Int, gate: Int, hz: Float, vel: Float, pan: Float, k0: Float, pick: Float) {
        val rel = (0.08f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val gl = if (pan > 0f) 1f - pan else 1f
        val gr = if (pan < 0f) 1f + pan else 1f
        val nh = if (hz > 1500f) 2 else if (hz > 700f) 3 else 5
        val w = floatArrayOf(1f, 0.5f, 0.33f, 0.22f, 0.15f)
        val mul = FloatArray(nh) { exp(-k0 * (1f + 0.9f * it) / sr) }
        val amp = FloatArray(nh) { w[it] * vel }
        var ph = 0f
        var pk = pick * vel
        val pkMul = exp(-1f / (0.004f * sr))
        for (i in 0 until n) {
            ph += hz / sr
            var s = 0f
            for (h in 0 until nh) {
                s += fsin(ph * (h + 1)) * amp[h]
                amp[h] *= mul[h]
            }
            s += noise() * pk * 0.3f
            pk *= pkMul
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = s * 0.55f * fade
            mL[off + i] += o * gl
            mR[off + i] += o * gr
        }
    }

    /** Hentakan akor ala sintesa EDM: tiga saw yang digeser sedikit lalu disaring dengan penyapu frekuensi. */
    private fun stabNote(off: Int, gate: Int, hz: Float, vel: Float, pan: Float) {
        val rel = (0.03f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val gl = if (pan > 0f) 1f - pan else 1f
        val gr = if (pan < 0f) 1f + pan else 1f
        val dtA = hz * 0.994f / sr
        val dtB = hz / sr
        val dtC = hz * 1.006f / sr
        var tA = 0f
        var tB = 0.33f
        var tC = 0.66f
        var lp = 0f
        var cEnv = 1f
        val cMul = exp(-1f / (0.08f * sr))
        var amp = vel
        val ampMul = exp(-1f / (0.12f * sr))
        for (i in 0 until n) {
            val fc = 400f + 2600f * cEnv
            val a = min(0.9f, fc * TWO_PI_F / sr)
            val s = blepSaw(tA, dtA) + blepSaw(tB, dtB) + blepSaw(tC, dtC)
            tA += dtA
            if (tA >= 1f) tA -= 1f
            tB += dtB
            if (tB >= 1f) tB -= 1f
            tC += dtC
            if (tC >= 1f) tC -= 1f
            lp += a * (s * 0.33f - lp)
            val e = if (i < 0.002f * sr) i / (0.002f * sr) else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = lp * amp * e * fade
            mL[off + i] += o * gl
            mR[off + i] += o * gr
            cEnv *= cMul
            amp *= ampMul
        }
    }

    // ------------------------------------------------------------------ suara: lead

    private fun leadNote(off: Int, gate: Int, hz: Float, vel: Float) {
        when (cfg.leadKind) {
            LeadKind.SOFT -> softLead(off, gate, hz, vel)
            LeadKind.FLUTE -> fluteLead(off, gate, hz, vel)
            LeadKind.SAW -> sawLead(off, gate, hz, vel)
            LeadKind.PLUCK -> leadPluck(off, gate, hz, vel)
            LeadKind.EP -> leadEp(off, gate, hz, vel)
        }
    }

    private fun leadPluck(off: Int, gate: Int, hz: Float, vel: Float) {
        val rel = (0.1f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val nh = if (hz > 1500f) 2 else 4
        val w = floatArrayOf(1f, 0.45f, 0.25f, 0.12f)
        val k0 = 3.5f
        val mul = FloatArray(nh) { exp(-k0 * (1f + 1.2f * it) / sr) }
        val amp = FloatArray(nh) { w[it] * vel }
        var ph = 0f
        for (i in 0 until n) {
            ph += hz / sr
            var s = 0f
            for (h in 0 until nh) {
                s += fsin(ph * (h + 1)) * amp[h]
                amp[h] *= mul[h]
            }
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = s * 0.6f * fade
            lL[off + i] += o
            lR[off + i] += o
        }
    }

    private fun leadEp(off: Int, gate: Int, hz: Float, vel: Float) {
        val rel = (0.2f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        var ph = 0f
        var e1 = vel
        var e2 = vel * 0.4f
        val m1 = exp(-1f / (0.7f * sr))
        val m2 = exp(-1f / (0.18f * sr))
        val atk = 0.004f * sr
        for (i in 0 until n) {
            ph += hz / sr
            var s = fsin(ph) * e1
            if (e2 > 0.002f) s += fsin(ph * 2f) * e2 + fsin(ph * 4f) * e2 * 0.3f
            val a = if (i < atk) i / atk else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = s * a * fade * 0.6f
            lL[off + i] += o
            lR[off + i] += o
            e1 *= m1
            e2 *= m2
        }
    }

    private fun softLead(off: Int, gate: Int, hz: Float, vel: Float) {
        val rel = (0.09f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        var ph = 0f
        var vib = 0f
        val atk = 0.012f * sr
        for (i in 0 until n) {
            val depth = min(1f, i / (0.15f * sr)) * 0.003f
            vib += 5.2f / sr
            ph += hz * (1f + depth * fsin(vib)) / sr
            val s = fsin(ph) + 0.25f * fsin(ph * 2f) + 0.08f * fsin(ph * 3f)
            val a = if (i < atk) i / atk else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = s * vel * 0.7f * a * fade * (0.85f + 0.15f * (1f - min(1f, i / (0.6f * sr))))
            lL[off + i] += o
            lR[off + i] += o
        }
    }

    /** Suling bambu: nada sinus, desah napas, vibrato yang masuk perlahan, dan "scoop" kecil dari bawah. */
    private fun fluteLead(off: Int, gate: Int, hz: Float, vel: Float) {
        val rel = (0.08f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        var ph = 0f
        var vib = 0f
        var scoop = -0.05f
        val scoopMul = exp(-1f / (0.04f * sr))
        var lp = 0f
        val atk = 0.035f * sr
        for (i in 0 until n) {
            val depth = min(1f, max(0f, i - 0.12f * sr) / (0.2f * sr)) * 0.006f
            vib += 5.6f / sr
            ph += hz * (1f + scoop + depth * fsin(vib)) / sr
            val x = noise()
            lp += 0.35f * (x - lp)
            val breath = (x - lp) * 0.05f
            val s = fsin(ph) + 0.2f * fsin(ph * 2f) + 0.05f * fsin(ph * 3f) + breath
            val a = if (i < atk) i / atk else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = s * vel * 0.75f * a * fade
            lL[off + i] += o
            lR[off + i] += o
            scoop *= scoopMul
        }
    }

    private fun sawLead(off: Int, gate: Int, hz: Float, vel: Float) {
        val rel = (0.07f * sr).toInt().coerceAtLeast(1)
        val n = clipN(off, gate + rel)
        if (n <= 0) return
        val dtA = hz * 0.996f / sr
        val dtB = hz * 1.004f / sr
        var tA = 0f
        var tB = 0.5f
        var lp = 0f
        val a = min(0.9f, 2600f * TWO_PI_F / sr)
        val atk = 0.005f * sr
        for (i in 0 until n) {
            val s = blepSaw(tA, dtA) + blepSaw(tB, dtB)
            tA += dtA
            if (tA >= 1f) tA -= 1f
            tB += dtB
            if (tB >= 1f) tB -= 1f
            lp += a * (s * 0.5f - lp)
            val e = if (i < atk) i / atk else 1f
            val fade = if (i > n - rel) (n - i) / rel.toFloat() else 1f
            val o = lp * vel * 0.65f * e * fade
            lL[off + i] += o
            lR[off + i] += o
        }
    }
}
