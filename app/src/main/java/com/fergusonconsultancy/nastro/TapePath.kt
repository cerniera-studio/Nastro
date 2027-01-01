package com.fergusonconsultancy.nastro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Continuo (18 Dec 2026): the sound as one unbroken length of tape. Android's own "play this next" starts the
 * second player only once the first has run dry, which left about a third of a second of silence between
 * tracks when it was recorded and measured. So Nastro decodes the music itself into a single stream: the last
 * sample of one track is followed by the first of the next, with the padding their encoders added taken off.
 *
 * One TapePath plays from [first] at [offsetSecs] until it is released; [queue] says what follows. Made,
 * called and answered on the main thread; the decoding runs on its own.
 */
class TapePath(private val ctx: Context, first: Track, private val offsetSecs: Double, private val session: Int, following: Track?, private val says: Says) {
    interface Says {
        /** The music has run on from one track into [track]. */
        fun ranOn(track: Track)
        /** The last track has finished sounding, with nothing after it, or could not be played. */
        fun finished()
        /** The phone's sound system dropped the stream: start again from here. */
        fun lost()
    }

    /** [dry]: how often the sound system had run out of music by the time this was threaded. */
    private class Seg(val track: Track, val from: Long, val offset: Double, val dry: Int = 0)

    private val main = Handler(Looper.getMainLooper())
    private val lock = Object()
    @Volatile private var dead = false
    @Volatile private var wanted = false
    @Volatile private var following: Track? = following
    /** What has been threaded onto the stream after the track sounding, though not yet heard. */
    @Volatile var threaded: Track? = null; private set
    @Volatile private var rate = 0
    private var out: AudioTrack? = null

    private val awake = ctx.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nastro:tape").apply { setReferenceCounted(false) }

    // main thread: the piece being heard, and a clock that runs smoothly between the sound system's reports
    private var seg = Seg(first, 0, offsetSecs)
    private var clock = 0.0
    private var clockAt = 0L
    @Volatile private var heard = false

    private val thread = Thread({ run(first) }, "Nastro tape").apply { start() }

    // ---- from the deck (main thread) -------------------------------------------------------------
    fun play() {
        if (wanted || dead) return
        wanted = true; clockAt = System.nanoTime()
        awake.acquire()
        synchronized(lock) { if (heard) runCatching { out?.play() }; lock.notifyAll() }
    }

    fun pause() {
        if (!wanted) return
        position(); wanted = false
        synchronized(lock) { runCatching { out?.pause() } }
        if (awake.isHeld) awake.release()
    }

    /** What comes after the track being heard. False if something else is already on the stream behind it. */
    fun queue(t: Track?): Boolean = synchronized(lock) {
        val on = threaded
        if (on == null) { following = t; true } else on.id == t?.id
    }

    fun release() {
        dead = true; wanted = false
        // silence at once; the thread puts everything away
        synchronized(lock) { runCatching { out?.pause() }; lock.notifyAll() }
        if (awake.isHeld) awake.release()
    }

    val sounding get() = wanted && heard && !dead

    /** Seconds into the track being heard. */
    fun position(): Double {
        val r = rate
        if (r == 0 || !heard) return offsetSecs
        val now = System.nanoTime()
        if (wanted) {
            clock += (now - clockAt) / 1e9 * r
            // the sound system reports in steps of a buffer; ease onto it, so the reels turn evenly
            val head = played()
            val err = head - clock
            clock += if (abs(err) > r * 0.25) err else err * 0.04
        }
        clockAt = now
        return (seg.offset + (clock - seg.from) / r).coerceAtLeast(0.0)
    }

    /** Samples played so far. */
    private fun played(): Long = synchronized(lock) { runCatching { (out?.playbackHeadPosition ?: 0).toLong() and 0xFFFFFFFFL }.getOrDefault(0L) }

    private fun tell(f: () -> Unit) { main.post { if (!dead) f() } }

    // ---- the decoding thread -----------------------------------------------------------------------
    private fun run(first: Track) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var src: Source? = null
        var ahead: Future<Source>? = null
        var aheadOf: Track? = null
        try {
            src = Source(ctx, first, offsetSecs)
            val r = src.rate.coerceIn(8000, 192000)
            val o = open(r)
            synchronized(lock) { out = o }
            rate = r
            var fit = Fit.of(src.rate, r)
            var written = 0L                        // samples handed over so far
            val coming = ArrayDeque<Seg>()          // threaded, not yet heard
            var done = false                        // nothing more to play
            var endAt = 0L
            var told = false
            var buf: FloatArray? = null; var at = 0; var len = 0
            var rolling = false
            val quiet = FloatArray(r / 50 * 2)

            while (!dead) {
                // get the next piece of sound
                if (buf == null || at >= len) {
                    val s = src
                    if (s != null) {
                        val got = s.read()
                        if (got != null) { buf = fit?.run(got, s.count) ?: got; at = 0; len = (fit?.count ?: s.count) * 2 }
                        else {
                            // this track is all decoded: its last samples, then straight on to the next
                            val tail = fit?.finish(); if (tail != null) { buf = tail; at = 0; len = fit!!.count * 2 } else { buf = null; len = 0; at = 0 }
                            s.close(); src = null
                        }
                        // open the one after well before it is needed
                        val f = following
                        if (f != null && src != null && src.secsLeft() < 12 && (ahead == null || aheadOf !== f && aheadOf?.id != f.id)) {
                            discard(ahead); aheadOf = f; ahead = opener.submit<Source> { Source(ctx, f, 0.0) }
                        }
                    } else if (!done) {
                        val f = following
                        when {
                            f == null -> { done = true; endAt = written }
                            ahead == null || aheadOf?.id != f.id -> { discard(ahead); aheadOf = f; ahead = opener.submit<Source> { Source(ctx, f, 0.0) } }
                            ahead.isDone -> {
                                val n = runCatching { ahead!!.get() }.getOrNull()
                                ahead = null; aheadOf = null
                                if (n == null) { done = true; endAt = written }
                                else {
                                    src = n; fit = Fit.of(n.rate, r)
                                    coming.addLast(Seg(f, written, 0.0, o.underrunCount))
                                    // what follows this one is asked for once it is being heard
                                    synchronized(lock) { threaded = f; following = null }
                                }
                            }
                            else -> sleep(5)
                        }
                    } else { buf = quiet; at = 0; len = quiet.size }   // let the end play out
                }

                // hand it over
                val b = buf
                var took = 0
                if (b != null && at < len) {
                    took = synchronized(lock) { if (dead) 0 else o.write(b, at, len - at, AudioTrack.WRITE_NON_BLOCKING) }
                    if (took < 0) { tell { says.lost() }; return }
                    at += took; written += took / 2
                }
                // run or rest
                if (wanted != rolling) synchronized(lock) {
                    if (!dead) { if (wanted) o.play() else o.pause(); rolling = wanted }
                }
                // what is being heard
                val head = played()
                if (!heard && wanted && head > 0) { tell { clock = played().toDouble(); clockAt = System.nanoTime(); heard = true } }
                while (coming.isNotEmpty() && head >= coming.first().from) {
                    val n = coming.removeFirst()
                    // What tells a gap of Nastro's own from one the phone made: tools/windows.sh reads it (Job 40)
                    android.util.Log.i("Nastro", "ran on, dry ${o.underrunCount - n.dry}, ahead ${(written - head) * 1000 / r} ms")
                    tell { seg = n; threaded = null; says.ranOn(n.track) }
                }
                if (done && !told && head >= endAt) { told = true; tell { says.finished() } }
                if (took == 0 && b != null) sleep(if (wanted) 30 else 200)
            }
        } catch (e: Throwable) {
            android.util.Log.w("Nastro", "tape path: ${first.title}", e)
            tell { says.finished() }
        } finally {
            src?.close(); discard(ahead)
            synchronized(lock) { runCatching { out?.release() }; out = null }
        }
    }

    private fun sleep(ms: Long) = synchronized(lock) { if (!dead) lock.wait(ms) }

    private fun open(r: Int): AudioTrack {
        val min = AudioTrack.getMinBufferSize(r, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(r).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setSessionId(session)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
            // a second in hand: enough to open the next track's file behind it without the sound running dry
            .setBufferSizeInBytes(maxOf(min * 2, r * 8))
            .build().also {
                if (Build.VERSION.SDK_INT >= 31) runCatching { it.setStartThresholdInFrames(r / 10) }
            }
    }

    private companion object {
        val opener = Executors.newSingleThreadExecutor { Thread(it, "Nastro next track") }
        /** Put away a source opened ahead that isn't wanted after all. */
        fun discard(f: Future<Source>?) { if (f != null) opener.execute { runCatching { f.get().close() } } }
    }
}

/**
 * One track, decoded to stereo at its own rate. The encoder's padding is cut from both ends: by the file's own
 * figures where it carries them (LAME, iTunes), and otherwise, for MP3 and AAC, up to 60 ms of pure silence.
 */
internal class Source(ctx: Context, track: Track, offsetSecs: Double) {
    private val ex = MediaExtractor()
    private var codec: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var channels = 2
    private var encoding = AudioFormat.ENCODING_PCM_16BIT
    var rate = 44100; private set
    private var lead = 0                 // the encoder's padding at the start, and at the end, in samples
    private var trail = 0
    private var silent = false           // no figures: trim true silence instead
    private var durSecs = 0.0
    private var skip = 0L                // samples still to drop at the start
    private var started = false
    private var leading = false
    private var leadRoom = 0
    private var inputDone = false
    private var outputDone = false
    private var frames = 0L
    private val offset = offsetSecs
    // the last moment is held back until it is known not to be the end
    private var held = FloatArray(16384)
    private var heldN = 0
    /** Stereo samples in what [read] last returned. */
    var count = 0; private set
    private var first: FloatArray? = null
    private var firstN = 0

    init {
        try {
            ex.setDataSource(ctx, track.uri, null)
            val i = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            ex.selectTrack(i)
            val f = ex.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME)!!
            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            lead = if (f.containsKey(MediaFormat.KEY_ENCODER_DELAY)) f.getInteger(MediaFormat.KEY_ENCODER_DELAY) else 0
            trail = if (f.containsKey(MediaFormat.KEY_ENCODER_PADDING)) f.getInteger(MediaFormat.KEY_ENCODER_PADDING) else 0
            silent = lead == 0 && trail == 0 && (mime == MediaFormat.MIMETYPE_AUDIO_MPEG || mime == MediaFormat.MIMETYPE_AUDIO_AAC)
            // the cut is made here, once, rather than left to each phone's decoder
            f.removeKey(MediaFormat.KEY_ENCODER_DELAY); f.removeKey(MediaFormat.KEY_ENCODER_PADDING)
            durSecs = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1e6 else track.durSecs
            if (mime == MediaFormat.MIMETYPE_AUDIO_FLAC) f.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
            if (mime == MediaFormat.MIMETYPE_AUDIO_RAW && f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
            if (offset > 0.02) ex.seekTo((offset * 1e6).toLong(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            leading = silent && offset <= 0.02
            codec = MediaCodec.createDecoderByType(mime).apply { configure(f, null, null, 0); start() }
            // decode the first piece now: the true rate is known only then, and the wait is done with
            first = read(); firstN = count
        } catch (e: Throwable) { close(); throw e }
    }

    fun secsLeft() = durSecs - offset - frames.toDouble() / rate

    /** The next piece, [count] samples of interleaved stereo, or null at the end. */
    fun read(): FloatArray? {
        first?.let { first = null; count = firstN; return it }
        val c = codec ?: return null
        while (!outputDone) {
            if (!inputDone) {
                val i = c.dequeueInputBuffer(0)
                if (i >= 0) {
                    val n = ex.readSampleData(c.getInputBuffer(i)!!, 0)
                    if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                    else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = c.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = c.outputFormat
                val was = rate
                rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                if (was != rate && !started) { lead = (lead.toLong() * rate / was).toInt(); trail = (trail.toLong() * rate / was).toInt() }
                continue
            }
            if (o < 0) continue
            val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            if (info.size > 0) take(c.getOutputBuffer(o)!!.apply { position(info.offset); limit(info.offset + info.size) }, info.presentationTimeUs)
            c.releaseOutputBuffer(o, false)
            if (end) outputDone = true
            val back = if (outputDone) endCut() else if (trail > 0) trail else if (silent) rate * 60 / 1000 else 0
            val n = heldN - back
            if (n > 0) {
                val r = held.copyOf(n * 2)
                System.arraycopy(held, n * 2, held, 0, back * 2); heldN = back
                count = n; frames += n
                return r
            }
        }
        return null
    }

    /** How much to drop from the very end. */
    private fun endCut(): Int {
        if (trail > 0) return min(trail, heldN)
        if (!silent) return 0
        val most = min(heldN, rate * 60 / 1000)
        var n = 0
        while (n < most && quiet(heldN - 1 - n)) n++
        return n
    }

    private fun quiet(i: Int) = abs(held[i * 2]) < SILENT && abs(held[i * 2 + 1]) < SILENT

    private fun take(b: ByteBuffer, us: Long) {
        b.order(ByteOrder.nativeOrder())
        val bytes = when (encoding) { AudioFormat.ENCODING_PCM_FLOAT, 22 -> 4; 21 -> 3; AudioFormat.ENCODING_PCM_8BIT -> 1; else -> 2 }
        val n = b.remaining() / (bytes * channels)
        if (!started) {
            started = true
            leadRoom = rate * 60 / 1000
            // where the music should begin, against where this first piece lies
            skip = if (offset <= 0.02) lead.toLong() else (lead + offset * rate - us / 1e6 * rate).toLong().coerceAtLeast(0)
        }
        if ((heldN + n) * 2 > held.size) held = held.copyOf(maxOf(held.size * 2, (heldN + n) * 2))
        val base = b.position()
        fun s(i: Int, ch: Int): Float {
            val p = base + (i * channels + ch) * bytes
            return when (bytes) {
                4 -> if (encoding == AudioFormat.ENCODING_PCM_FLOAT) b.getFloat(p) else b.getInt(p) / 2147483648f
                3 -> ((b.get(p).toInt() and 255) or ((b.get(p + 1).toInt() and 255) shl 8) or (b.get(p + 2).toInt() shl 16)) / 8388608f
                1 -> ((b.get(p).toInt() and 255) - 128) / 128f
                else -> b.getShort(p) / 32768f
            }
        }
        for (i in 0 until n) {
            if (skip > 0) { skip--; continue }
            val l: Float; val r: Float
            when {
                channels == 1 -> { l = s(i, 0); r = l }
                channels >= 6 -> {
                    // front, centre and surrounds folded to two
                    val m = s(i, 2) * 0.707f
                    l = (s(i, 0) + m + s(i, 4) * 0.707f) * 0.414f; r = (s(i, 1) + m + s(i, 5) * 0.707f) * 0.414f
                }
                else -> { l = s(i, 0); r = s(i, 1) }
            }
            if (leading) {
                if (leadRoom > 0 && abs(l) < SILENT && abs(r) < SILENT) { leadRoom--; continue }
                leading = false
            }
            held[heldN * 2] = l; held[heldN * 2 + 1] = r; heldN++
        }
    }

    fun close() {
        runCatching { codec?.stop() }; runCatching { codec?.release() }; codec = null
        runCatching { ex.release() }
    }

    private companion object { const val SILENT = 1.5f / 32768f }
}

/**
 * Brings a track recorded at another rate to the stream's own, so a mixtape's songs run on too: a windowed
 * sinc, 16 crossings a side, its cut-off lowered when going down so nothing folds back.
 */
internal class Fit private constructor(from: Int, to: Int) {
    private val step = from.toDouble() / to
    private val cut = min(1.0, to.toDouble() / from) * 0.97
    private val half = ceil(16 / cut).toInt()
    private val table = FloatArray((PHASES + 1) * half * 2)
    private var buf = FloatArray(8192)
    private var n = half                      // silence before the first sample
    private var pos = half.toDouble()         // the next output, in samples of [buf]
    var count = 0; private set

    init {
        for (p in 0..PHASES) {
            var sum = 0.0
            val at = p * half * 2
            for (k in 0 until half * 2) {
                val d = k - (half - 1) - p.toDouble() / PHASES
                val x = PI * d * cut
                val w = 0.42 + 0.5 * cos(PI * d / half) + 0.08 * cos(2 * PI * d / half)
                val v = if (abs(d) >= half) 0.0 else (if (abs(x) < 1e-9) 1.0 else sin(x) / x) * w
                table[at + k] = v.toFloat(); sum += v
            }
            for (k in 0 until half * 2) table[at + k] = (table[at + k] / sum).toFloat()
        }
    }

    fun run(x: FloatArray, frames: Int): FloatArray {
        if ((n + frames) * 2 > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, (n + frames) * 2))
        System.arraycopy(x, 0, buf, n * 2, frames * 2); n += frames
        val o = FloatArray(((frames / step).toInt() + 4) * 2 + half * 4)
        var c = 0
        while (pos + half < n) {
            val i = floor(pos).toInt()
            val ph = (pos - i) * PHASES; val p = ph.toInt(); val t = (ph - p).toFloat()
            val a = p * half * 2; val b = a + half * 2
            var l = 0f; var r = 0f
            var j = (i - half + 1) * 2
            for (k in 0 until half * 2) {
                val w = table[a + k] + (table[b + k] - table[a + k]) * t
                l += buf[j] * w; r += buf[j + 1] * w; j += 2
            }
            o[c * 2] = l; o[c * 2 + 1] = r; c++
            pos += step
        }
        // keep what the next outputs still reach back to
        val drop = (floor(pos).toInt() - half).coerceIn(0, n)
        if (drop > 0) { System.arraycopy(buf, drop * 2, buf, 0, (n - drop) * 2); n -= drop; pos -= drop }
        count = c
        return o
    }

    /** The last few samples, once the track has ended. */
    fun finish(): FloatArray = run(FloatArray(half * 2), half)

    companion object {
        private const val PHASES = 256
        fun of(from: Int, to: Int): Fit? = if (from == to) null else Fit(from, to)
    }
}
