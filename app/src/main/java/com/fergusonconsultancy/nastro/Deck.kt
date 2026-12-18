package com.fergusonconsultancy.nastro

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * The machine. Tape position, transport, reels and audio live here, so the screen, the
 * notification and headset buttons all drive the same deck.
 *
 * [x] runs along side A: 0 is the start of side A. Side B plays from x = 1 back towards 0.
 * [facing] is the label turned to the window; it decides which reel holds which part of the tape.
 */
object Deck {
    // Compact cassette, IEC 60094
    const val TAPE_MM_S = 47.6          // 4.76 cm/s
    const val WIND_X = 30.0             // fast wind, times play speed
    const val HUB_R = 11f               // mm
    const val PACK_R = 24.5f            // mm, full pack (C60/C90/C120 alike: thinner tape for longer)
    const val FLIGHT_MS = 540L          // shelf to compartment

    enum class Mode { STOP, PLAY, FF, REW, AMS }
    enum class Key { PLAY, STOP, FF, REW }
    enum class Event { KEY, CLUNK, FLIP, REFUSED }

    var tape: Tape? = null; private set
    var facing = 'A'; private set
    var x = 0.0; private set
    var dir = 1; private set
    var mode = Mode.STOP; private set
    var v = 0.0; private set                 // speed in multiples of play speed, signed along x
    private var amsTarget: Double? = null
    private var blank = false
    var angL = 0f; private set
    var angR = 0f; private set
    // The transport (29 Oct 2026). The head and pinch roller come forward into the cassette on
    // play and fall back on stop and while winding, as a real deck's do; everything that touches
    // the tape turns at the tape's own speed, the same speed that turns the reels.
    /** How far the head is in: 0 back, 1 against the tape (the pressure pad gives as it arrives). */
    var engage = 0f; private set
    /** The tape's speed past the head, mm/s, positive left to right on screen. */
    var tapeMmS = 0f; private set
    /** The cassette's two tape guides (rollers in the foot corners), radians. */
    var guideAng = 0f; private set
    /** The pinch roller, turning with the tape while it presses it to the capstan. */
    var pinchAng = 0f; private set
    /** The capstan: driven by the motor while the head is in. */
    var capstanAng = 0f; private set
    const val GUIDE_R = 1.4f
    const val PINCH_R = 2.6f
    const val CAPSTAN_R = 0.85f
    var door = 0f; private set
    private var doorTarget = 0f
    var flip = 0f; private set
    var flipping = false; private set
    var conc = 0f; private set               // Concentrato 0..1
    var dragging = false

    // The printed switches
    var autoRev = true; private set
    var megaBass = false; private set
    var hold = false; private set

    // Loading: the tape travelling from the shelf
    var pending: Tape? = null; private set
    var pendingSince = 0L; private set
    private var swappedAt = 0L

    var onEvent: ((Event) -> Unit)? = null
    private val listeners = mutableListOf<() -> Unit>()
    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }
    fun notifyChanged() = listeners.toList().forEach { it() }

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private var last = 0L
    private var lastSave = 0L

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        Prefs.init(app)
        Mixtapes.init(app)
        Sfx.init(app)
        val p = prefs()
        autoRev = p.getBoolean("autoRev", true)
        megaBass = p.getBoolean("megaBass", false)
    }

    private fun prefs() = app.getSharedPreferences("deck", Context.MODE_PRIVATE)

    /** After the library loads: put back the tape that was in the deck, where it was left. */
    fun restore() {
        if (tape != null) return
        val id = prefs().getLong("tape", -1L)
        // put back on the shelf when last seen: the deck stays empty
        if (id == EMPTY) { empty = true; notifyChanged(); return }
        val t = Library.find(id) ?: Library.tapes.firstOrNull() ?: return
        insert(t)
        notifyChanged()
    }

    // ---- Tape geometry ----------------------------------------------------------------------
    val sideLetter get() = if (dir > 0) 'A' else 'B'
    private fun sideList(): List<Track> = tape?.let { if (dir > 0) it.a else it.b } ?: emptyList()
    /** Seconds of music left on the side playing (the blank tail aside): auto reverse wakes as it runs out. */
    fun musicLeft(): Double = sideList().lastOrNull()?.let { it.start + it.durSecs - sidePos() } ?: 0.0
    private fun sidePos(): Double = (if (dir > 0) x else 1 - x) * (tape?.sideSecs ?: 1.0)
    private fun xFromSidePos(s: Double): Double { val L = tape?.sideSecs ?: 1.0; return if (dir > 0) s / L else 1 - s / L }
    private fun sideEnd(): Double = tape?.let { if (dir > 0) it.aEnd else it.bEnd } ?: 0.0

    /**
     * Fanale (28 Nov 2026): how far through the side the tape is, 0 to 1, as the bar of light shows it;
     * where each track after the first starts, and where the music ends (the blank tail beyond), as
     * fractions of the side.
     */
    fun sideFrac(): Double = if (dir > 0) x else 1 - x
    fun trackMarks(): List<Double> { val L = tape?.sideSecs ?: return emptyList(); return sideList().drop(1).map { it.start / L } }
    fun musicEnd(): Double = sideEnd()
    fun trackCount(): Int = sideList().size

    class Now(val track: Track?, val index: Int, val into: Double)
    fun current(): Now {
        val p = sidePos(); val L = sideList()
        for (i in L.indices.reversed()) if (p >= L[i].start - 0.01) return Now(L[i], i, p - L[i].start)
        return Now(L.firstOrNull(), 0, 0.0)
    }

    /** Radii of the left and right packs, mm. Equal areas: tape leaving one reel winds onto the other. */
    fun packs(): Pair<Float, Float> {
        val onLeft = if (facing == 'A') 1 - x else x
        fun r(f: Double) = sqrt(HUB_R * HUB_R + f * (PACK_R * PACK_R - HUB_R * HUB_R)).toFloat()
        return r(onLeft) to r(1 - onLeft)
    }

    /** The tape counter counts turns of the take-up reel, geared 2:1. */
    fun counter(): Int {
        val taken = if (dir > 0) x else 1 - x
        val r = sqrt(HUB_R * HUB_R + taken * (PACK_R * PACK_R - HUB_R * HUB_R))
        return (((r - HUB_R) / 0.0125) / 2).toInt() % 1000
    }

    // ---- Continuo: the tape held (18 Dec 2026) --------------------------------------------------
    // A phone call holds the tape instead of stopping it: play stays latched, the pinch roller lifts off
    // and the reels stand still, as with a deck's pause. When the call ends the music carries on from
    // the same place. Anything that takes the phone's sound for a moment (a spoken direction, the
    // assistant) holds it the same way; another player starting stops it, as before.
    private var heldNow = false
    /** The tape will carry on by itself: it is waiting for a call, or whatever has the sound, to finish. */
    val held get() = heldNow && running
    /** Play is down, whichever way it is going about it: playing, winding to a track, or past a side's blank end. */
    val running get() = mode == Mode.PLAY || mode == Mode.AMS || blank
    /** You pressed play during a call yourself: let it play if the phone allows it. */
    private var insist = false
    private var callSeen = false
    private var refusals = 0

    private fun inCall() = (app.getSystemService(AudioManager::class.java)?.mode ?: AudioManager.MODE_NORMAL) != AudioManager.MODE_NORMAL

    private val awake by lazy {
        app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nastro:held").apply { setReferenceCounted(false) }
    }

    /** Some calls take the sound for good rather than lending it back, so the call itself is watched too. */
    private val watch = object : Runnable {
        override fun run() {
            if (!held) return
            awake.acquire(3000)
            when {
                inCall() -> { callSeen = true; refusals = 0; main.postDelayed(this, 1000) }
                callSeen -> carryOn()
                else -> stop()      // no call: another player has taken over
            }
        }
    }

    private fun holdTape() {
        if (!running) { if (mode != Mode.STOP) stop(); return }
        insist = false
        if (heldNow) return
        heldNow = true
        Audio.pause(); Sfx.update(0.0, false)
        save(); wake(); notifyChanged()
    }

    private fun carryOn() {
        main.removeCallbacks(watch)
        if (!heldNow) return
        heldNow = false
        // the screen may be off: stay awake until the player is running and holds its own lock
        awake.acquire(5000)
        wake(); notifyChanged()
    }

    private fun letGo() { heldNow = false; callSeen = false; insist = false; refusals = 0; main.removeCallbacks(watch) }

    /** The sound has been taken: lent ([forGood] false) to come back, or given to something else. */
    internal fun soundTaken(forGood: Boolean) {
        holdTape()
        if (forGood && held) {
            // a call can take the sound a moment before the phone says it is in one
            callSeen = inCall()
            main.removeCallbacks(watch); main.postDelayed(watch, 1200)
        }
    }

    internal fun soundBack() {
        // a call taken with the phone open doesn't count towards the door having stood open too long
        if (compartmentOpen && resumeOnShut) openedAt = SystemClock.uptimeMillis()
        carryOn()
    }

    /** May the tape start sounding now? If a call is on it is held, to start when the call ends. */
    internal fun maySound(ask: () -> Boolean): Boolean {
        val call = inCall()
        if ((!call || insist) && ask()) { refusals = 0; return true }
        if (!call && ++refusals > 60) { stop(); return false }
        holdTape(); callSeen = true
        main.removeCallbacks(watch); main.postDelayed(watch, 1000)
        return false
    }

    // ---- Keys -----------------------------------------------------------------------------------
    /** [byHand] false where play only goes back to what it was doing: it won't play over a call. */
    fun press(key: Key, byHand: Boolean = true) {
        if (hold) { onEvent?.invoke(Event.REFUSED); return }
        // With the door open nothing runs (a play key pressed from the notification is remembered
        // for when the door shuts)
        if (compartmentOpen) { if (key == Key.PLAY) resumeOnShut = true; onEvent?.invoke(Event.REFUSED); return }
        onEvent?.invoke(Event.KEY)
        val t = tape ?: return
        when (key) {
            Key.PLAY -> {
                if (door > 0.05f || doorTarget > 0f) { doorTarget = 0f }
                startService()
                letGo(); insist = byHand
                mode = Mode.PLAY; amsTarget = null; blank = false
            }
            Key.STOP -> if (mode == Mode.STOP) openDoor() else stop()
            Key.FF, Key.REW -> {
                if (door > 0.05f) return
                val fwd = key == Key.FF
                if (mode == Mode.PLAY || mode == Mode.AMS) {
                    // Music sensor: wind to the next gap, or back to the start of this track, then play
                    val L = sideList(); val cur = current()
                    val target: Double? = if (fwd) L.getOrNull(cur.index + 1)?.start
                    else if (cur.into > 3 || cur.index == 0) cur.track?.start else L[cur.index - 1].start
                    if (target == null) { mode = Mode.FF; blank = true }
                    else { amsTarget = xFromSidePos(target); mode = Mode.AMS }
                } else {
                    mode = if (fwd) Mode.FF else Mode.REW; amsTarget = null
                }
            }
        }
        if (t.sideSecs > 0) wake()
        notifyChanged()
    }

    /** Stop without opening the door (notification, headset, audio focus loss). */
    fun stop() {
        letGo()
        mode = Mode.STOP; amsTarget = null; blank = false
        Sfx.update(0.0, false)
        save(); wake(); notifyChanged()
    }

    fun openDoor() { letGo(); mode = Mode.STOP; doorTarget = 1f; save(); wake(); notifyChanged() }
    fun closeDoor() { if (pending == null) { doorTarget = 0f; wake() } }
    val doorOpening get() = doorTarget > 0.5f

    fun toggle(which: String) {
        if (which != "hold" && hold) { onEvent?.invoke(Event.REFUSED); return }
        when (which) {
            "autoRev" -> autoRev = !autoRev
            "megaBass" -> { megaBass = !megaBass; Audio.bass(megaBass) }
            "hold" -> hold = !hold
        }
        prefs().edit().putBoolean("autoRev", autoRev).putBoolean("megaBass", megaBass).apply()
        onEvent?.invoke(Event.KEY)
        notifyChanged()
    }

    /** Swipe: take the tape out in your mind's eye and turn it over. */
    fun turnOver() {
        if (hold || flipping || tape == null || door > 0.05f) return
        letGo()
        mode = Mode.STOP; flipping = true; flip = 0f
        onEvent?.invoke(Event.KEY); wake()
    }

    /** Winding by hand: [mm] of tape pulled rightward (in the shell's own frame) by a reel turned under a finger. */
    fun windByHand(mm: Double) {
        val t = tape ?: return
        val L = t.sideSecs * TAPE_MM_S
        val dx = (if (facing == 'A') 1 else -1) * mm / L
        val nx = (x + dx).coerceIn(0.0, 1.0)
        if (nx == x) return
        val moved = ((nx - x) * L * (if (facing == 'A') 1 else -1)).toFloat()
        val (rl, rr) = packs()
        angL += moved / rl; angR += moved / rr; x = nx
        Audio.release()
    }

    var pendingDirect = false; private set

    /**
     * Choose a tape from the shelf. Folded ([direct] false): the door opens, the tapes swap, it
     * shuts and plays. Unfolded ([direct] true): the door is already open, so the tape flies
     * straight into the compartment, seats with a clunk and plays.
     */
    fun load(t: Tape, direct: Boolean) {
        if (t === Library.BLANK) return
        if (hold) { onEvent?.invoke(Event.REFUSED); return }
        if (t === tape && door < 0.05f) {
            if (compartmentOpen) { resumeOnShut = true; onEvent?.invoke(Event.KEY); notifyChanged() }
            else if (mode == Mode.STOP) press(Key.PLAY)
            return
        }
        save()
        mode = Mode.STOP
        pending = t; pendingDirect = direct; pendingSince = SystemClock.uptimeMillis(); swappedAt = 0L
        if (!direct) doorTarget = 1f
        wake(); notifyChanged()
    }

    /** Unfolding opens the whole compartment, so the cover screen's door has nothing left to do. */
    fun doorShutQuietly() { door = 0f; doorTarget = 0f }

    // ---- the phone is the door (13 Nov 2026) ---------------------------------------------------------
    // Mechack: tape playing with the door open looks terrible and has no logic. Unfolding opens the
    // Walkman's door, so the tape stops where it is, its play key popping up. With the door open you
    // can turn the tape over, wind it by hand or choose another, which drops in. Folding shuts the
    // door and plays, as Deck-Man does.
    /** True while the phone is unfolded: the Walkman's door stands open. */
    var compartmentOpen = false; private set
    /** Shutting the door will play: it was playing when opened, or a tape went in while it was open. */
    var resumeOnShut = false; private set
    private var openedAt = 0L

    /** The phone has been opened or shut; [open] true is unfolded. */
    fun setOpen(open: Boolean) {
        if (open == compartmentOpen) return
        compartmentOpen = open
        if (open) {
            openedAt = SystemClock.uptimeMillis()
            resumeOnShut = running
            letGo()
            if (mode != Mode.STOP) { mode = Mode.STOP; amsTarget = null; blank = false; Sfx.update(0.0, false); onEvent?.invoke(Event.KEY) }
            doorShutQuietly(); save(); wake(); notifyChanged()
        } else {
            // a door left open for hours and shut later shouldn't burst into song
            val fresh = SystemClock.uptimeMillis() - openedAt < 30 * 60_000L
            if (resumeOnShut && fresh && tape != null && pending == null && !hold) {
                resumeOnShut = false
                startService(); mode = Mode.PLAY; amsTarget = null; blank = false
                wake(); notifyChanged()
            }
            resumeOnShut = false
        }
    }

    /** The deck's tape was put back on the shelf (11 Dec 2026): the spindles stand bare. */
    var empty = false; private set
    private const val EMPTY = -2L

    /**
     * 11 Dec 2026, Mechack: a tape could be dragged from the shelf into the deck but not back. Open, lift the
     * tape out of the compartment and set it down on the shelf: it goes back to its place, in its case, where
     * it is left, and the deck stands empty until another goes in.
     */
    fun eject() {
        val t = tape ?: return
        if (hold || pending != null || flipping) return
        save(); letGo()
        mode = Mode.STOP; amsTarget = null; blank = false; v = 0.0; engage = 0f
        Audio.release(); Sfx.update(0.0, false)
        resumeOnShut = false
        tape = null; empty = true
        prefs().edit().putLong("tape", EMPTY).apply()
        onEvent?.invoke(Event.KEY)
        wake(); notifyChanged()
    }

    private fun insert(t: Tape) {
        letGo()
        tape = t; empty = false
        val p = prefs()
        // Every tape is where you left it
        x = p.getFloat("x_${t.albumId}", 0f).toDouble().coerceIn(0.0, 1.0)
        facing = if (p.getBoolean("b_${t.albumId}", false)) 'B' else 'A'
        dir = p.getInt("d_${t.albumId}", if (facing == 'A') 1 else -1)
        v = 0.0; amsTarget = null; blank = false
        Audio.release()
        p.edit().putLong("tape", t.albumId).apply()
    }

    /** Put [t] in the deck in place of what is there, stopped; [fromTop] forgets where it was left. */
    fun reseat(t: Tape, fromTop: Boolean) {
        mode = Mode.STOP; amsTarget = null; blank = false; pending = null
        if (fromTop) prefs().edit().remove("x_${t.albumId}").remove("b_${t.albumId}").remove("d_${t.albumId}").apply()
        insert(t)
        Sfx.update(0.0, false)
        wake(); notifyChanged()
    }

    /** The shelf was rebuilt (a setting changed): keep the same tape in the deck, where it is. */
    fun relink() {
        val t = tape ?: return
        Library.find(t.albumId)?.let { n ->
            tape = n
            Audio.track?.let { tr -> (n.a + n.b).firstOrNull { it.id == tr.id }?.let { Audio.relinkTrack(it) } }
        }
        notifyChanged()
    }

    fun save() {
        val t = tape ?: return
        prefs().edit()
            .putFloat("x_${t.albumId}", x.toFloat())
            .putBoolean("b_${t.albumId}", facing == 'B')
            .putInt("d_${t.albumId}", dir)
            .putLong("tape", t.albumId)
            .apply()
    }

    // ---- Time ----------------------------------------------------------------------------------
    private val ticker = object : Runnable {
        override fun run() {
            tick(SystemClock.uptimeMillis())
            if (animating()) main.postDelayed(this, 16) else if (mode == Mode.PLAY && !held) main.postDelayed(this, 250)
        }
    }
    fun wake() { main.removeCallbacks(ticker); main.post(ticker) }
    fun animating() = (engage > 0f && engage < 1f) || mode == Mode.FF || mode == Mode.REW || mode == Mode.AMS || abs(v) > 0.002 && (mode != Mode.PLAY || held) ||
        door != doorTarget || flipping || pending != null || conc > 0.002f || (mode == Mode.PLAY && !held && abs(v - dir) > 0.01)

    /** Advance the machine to [now] (uptime ms). Safe to call from every frame and from the ticker. */
    fun tick(now: Long) {
        val dt = if (last == 0L) 0.0 else ((now - last) / 1000.0).coerceIn(0.0, 0.05)
        last = now
        val t = tape ?: run { doorAndLoading(dt, now); return }
        val L = t.sideSecs

        var target = 0.0
        if (door < 0.02f && !flipping) target = when (mode) {
            Mode.PLAY -> if (held) 0.0 else dir.toDouble()
            Mode.FF -> dir * Prefs.windX.toDouble()
            Mode.REW -> -dir * Prefs.windX.toDouble()
            Mode.AMS -> amsTarget?.let { sign(it - x) * Prefs.windX.toDouble() } ?: 0.0
            Mode.STOP -> 0.0
        }
        // Motor: winding spins up over about a third of a second; play starts almost at once
        val tau = if (abs(target) > 2 || abs(v) > 2) 0.28 else 0.06
        v += (target - v) * (1 - exp(-dt / tau))
        if (abs(v) < 0.002 && target == 0.0) v = 0.0
        if (dragging) v = 0.0

        val audioMaster = Audio.isPlaying() && mode == Mode.PLAY
        val prevX = x
        x = if (audioMaster) {
            val tr = Audio.track
            if (tr != null) xFromSidePos(tr.start + Audio.positionSecs().coerceAtMost(tr.durSecs - JOIN)).coerceIn(0.0, 1.0) else x
        } else {
            val on = (x + v * dt / L).coerceIn(0.0, 1.0)
            // Until the player hands over, the tape stays on the track being played: running a hair past
            // its end would call for the next track, and cut off the one already lined up
            val tr = if (mode == Mode.PLAY && Audio.isActive() && v * dir > 0) Audio.track else null
            val end = tr?.let { xFromSidePos(it.start + it.durSecs - JOIN) }
            if (end == null || (on - end) * dir <= 0) on else if ((x - end) * dir > 0) x else end
        }

        // Music sensor arrival
        amsTarget?.let { a ->
            if (mode == Mode.AMS && (a - prevX) * (a - x) <= 0) { x = a; amsTarget = null; mode = Mode.PLAY; v = if (held) 0.0 else dir.toDouble(); notifyChanged() }
        }
        // End of what was recorded: wind past the blank
        if (mode == Mode.PLAY && !audioMaster && sidePos() >= sideEnd() * L - 0.05 && sidePos() < L - 0.5) { mode = Mode.FF; blank = true }
        // End of the side
        if ((x <= 0 && v < 0) || (x >= 1 && v > 0)) {
            val atSideEnd = (dir > 0 && x >= 1) || (dir < 0 && x <= 0)
            v = 0.0
            if (atSideEnd && (mode == Mode.PLAY || blank) && autoRev) { dir = -dir; mode = Mode.PLAY; blank = false }
            else { mode = Mode.STOP; blank = false }
            // silent while a call holds the tape
            if (!heldNow) onEvent?.invoke(Event.KEY)
            if (mode == Mode.STOP) letGo()
            notifyChanged()
        }

        // Reels: each turns at tape speed over its own radius
        val (rl, rr) = packs()
        val mmPerS = (x - prevX) / dt.coerceAtLeast(1e-6) * L * TAPE_MM_S
        val rightward = (if (facing == 'A') 1 else -1) * mmPerS
        if (!dragging && dt > 0) { angL += (rightward / rl * dt).toFloat(); angR += (rightward / rr * dt).toFloat() }

        // The transport follows the reels: the head is in only for play, out for stop and winding.
        // It travels in about a tenth of a second, the click of a real mechanism, never springing back
        val headIn = mode == Mode.PLAY && door < 0.02f && !flipping
        // held, the head stays in the cassette and the pinch roller lifts off the capstan, half way back
        val et = if (!headIn) 0f else if (held) 0.5f else 1f
        engage += (et - engage) * (1 - exp(-dt / if (headIn) 0.035 else 0.045)).toFloat()
        if (abs(engage - et) < 0.003f) engage = et
        tapeMmS = if (dt > 0) rightward.toFloat() else 0f
        if (dt > 0) {
            guideAng += (rightward / GUIDE_R * dt).toFloat()
            // The pinch roller only turns while it holds the tape against the capstan
            if (engage > 0.6f) {
                pinchAng -= (rightward / PINCH_R * dt).toFloat()
                capstanAng += (rightward / CAPSTAN_R * dt).toFloat()
            }
        }

        // Concentrato: emptier the faster it winds
        val sp = abs(v)
        val u = ((sp - 4) / 18).coerceIn(0.0, 1.0)
        val ct = if (Prefs.concentrato) (u * u * (3 - 2 * u)).toFloat() else 0f
        conc += (ct - conc) * (1 - exp(-dt / 0.12)).toFloat()

        // Door and turning over
        if (flipping) {
            flip += (dt / 0.55).toFloat()
            if (flip >= 1f) {
                flip = 0f; flipping = false
                facing = if (facing == 'A') 'B' else 'A'
                dir = if (facing == 'A') 1 else -1
                Audio.release(); onEvent?.invoke(Event.FLIP); save(); notifyChanged()
            }
        }
        doorAndLoading(dt, now)

        syncAudio()
        Sfx.update(if (heldNow) 0.0 else v, mode == Mode.PLAY && !heldNow)
        if (now - lastSave > 5000) { lastSave = now; save() }
    }

    /** The door swinging and a tape on its way in: these run whether or not the deck holds a tape. */
    private fun doorAndLoading(dt: Double, now: Long) {
        door += (doorTarget - door) * (1 - exp(-dt / 0.11)).toFloat()
        if (abs(door - doorTarget) < 0.002f) door = doorTarget
        // Loading
        pending?.let { p ->
            if (pendingDirect) {
                if (now - pendingSince > FLIGHT_MS) {
                    insert(p); pending = null; onEvent?.invoke(Event.CLUNK)
                    // dropped into an open Walkman, it waits for the door
                    if (compartmentOpen) resumeOnShut = true else { startService(); mode = Mode.PLAY }
                    notifyChanged()
                }
                return@let
            }
            if (door > 0.9f && swappedAt == 0L) { insert(p); swappedAt = now; notifyChanged() }
            if (swappedAt != 0L && now - swappedAt > 420) doorTarget = 0f
            if (swappedAt != 0L && door < 0.02f && now - swappedAt > 500) {
                pending = null; onEvent?.invoke(Event.CLUNK)
                startService(); mode = Mode.PLAY; notifyChanged()
            }
        }
    }

    // ---- Audio follows the tape -----------------------------------------------------------------
    private fun syncAudio() {
        val want = mode == Mode.PLAY && !held && abs(v - dir) < 0.08 && door < 0.02f && !flipping && !dragging
        if (want) {
            val cur = current()
            val tr = cur.track ?: return
            if (Audio.track?.id != tr.id || !Audio.isActive()) Audio.play(app, tr, cur.into)
            // Continuo: the next track on the side is threaded before this one ends, so it runs straight on
            else if (tr.durSecs - cur.into < LINE_UP_SECS) after(tr)?.let { Audio.lineUp(app, it) }
        } else if (Audio.isActive()) {
            Audio.pause()
        }
    }

    private const val LINE_UP_SECS = 30.0
    private const val JOIN = 0.06

    /** The track after [tr] on this side. By song and place: the shelf may have been rebuilt, and a mixtape can repeat a song. */
    private fun after(tr: Track): Track? {
        val L = sideList()
        val i = L.indexOfFirst { it.id == tr.id && abs(it.start - tr.start) < 0.5 }
        return L.getOrNull((if (i >= 0) i else L.indexOfFirst { it.id == tr.id }) + 1)
    }

    /** The player ran straight from one track into [next]; the tape is where the music is. */
    internal fun ranOn(next: Track) { x = xFromSidePos(next.start); wake(); notifyChanged() }

    /** A track finished with nothing lined up: the next one on the side, or the blank and the turn. */
    internal fun trackEnded(tr: Track) {
        val next = after(tr)
        if (next != null) { x = xFromSidePos(next.start); if (mode == Mode.PLAY && !held) Audio.play(app, next, 0.0) else Audio.release() }
        else if (mode != Mode.PLAY) { x = xFromSidePos(tr.start + tr.durSecs); Audio.release() }
        else { x = xFromSidePos(tr.start + tr.durSecs); Audio.release(); mode = Mode.FF; blank = true }
        wake(); notifyChanged()
    }

    private fun startService() {
        runCatching { app.startForegroundService(Intent(app, PlaybackService::class.java)) }
    }
}

/**
 * The tape's sound. One MediaPlayer plays; near the end of its track a second is prepared with the next
 * and handed to it (Continuo, 18 Dec 2026), so the phone's own player runs from one into the other with no
 * hole between them, trimming the padding the files' encoders left at the join.
 */
object Audio {
    private var mp: MediaPlayer? = null
    private var bass: BassBoost? = null
    var track: Track? = null; private set
    private var prepared = false
    private var wantPlaying = false
    private var seeking = false
    private var offset = 0.0
    private var focus: AudioFocusRequest? = null
    // the next track, threaded behind this one
    private var next: MediaPlayer? = null
    private var nextTrack: Track? = null
    private var nextReady = false
    private var unplayable = -1L

    fun isActive() = mp != null && wantPlaying
    fun isPlaying() = prepared && !seeking && runCatching { mp?.isPlaying == true }.getOrDefault(false)
    fun positionSecs(): Double = if (prepared && !seeking) runCatching { (mp?.currentPosition ?: 0) / 1000.0 }.getOrDefault(offset) else offset
    val sessionId get() = mp?.audioSessionId ?: 0

    fun play(ctx: Context, tr: Track, offsetSecs: Double) {
        if (!Deck.maySound { requestFocus(ctx) }) return
        if (track?.id == tr.id && mp != null) {
            track = tr
            wantPlaying = true; offset = offsetSecs
            if (prepared) {
                val p = mp!!
                // The tape may have been wound since this track paused: play from where it is now
                if (abs(p.currentPosition / 1000.0 - offsetSecs) > 0.8) { seeking = true; p.seekTo((offsetSecs * 1000).toLong(), MediaPlayer.SEEK_CLOSEST) }
                if (!p.isPlaying) p.start()
            }
            return
        }
        release()
        track = tr; wantPlaying = true; offset = offsetSecs
        val p = player(ctx)
        mp = p
        p.setOnPreparedListener {
            if (mp !== it) return@setOnPreparedListener
            prepared = true
            bass(Deck.megaBass)
            val ms = (offset * 1000).toInt()
            if (ms > 300) { seeking = true; it.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST) }
            if (wantPlaying) it.start()
        }
        runCatching {
            p.setDataSource(ctx, tr.uri)
            p.prepareAsync()
        }.onFailure { Deck.trackEnded(tr) }
    }

    private fun player(ctx: Context) = MediaPlayer().also { p ->
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        p.setWakeMode(ctx, android.os.PowerManager.PARTIAL_WAKE_LOCK)
        p.setOnSeekCompleteListener { if (mp === it) seeking = false }
        p.setOnCompletionListener { if (mp === it) ended() }
        p.setOnErrorListener { it, _, _ ->
            if (mp === it) ended()
            else if (next === it) { unplayable = nextTrack?.id ?: -1L; dropNext() }
            true
        }
    }

    /** Thread [tr] behind the track playing: prepared now, started by the player itself as this one ends. */
    fun lineUp(ctx: Context, tr: Track) {
        val p = mp ?: return
        if (!prepared || tr.id == unplayable || (next != null && nextTrack?.id == tr.id)) return
        dropNext()
        val n = player(ctx)
        next = n; nextTrack = tr
        n.setOnPreparedListener {
            if (next !== it || mp !== p) return@setOnPreparedListener
            runCatching { p.setNextMediaPlayer(it) }.onSuccess { nextReady = true }.onFailure { dropNext() }
        }
        runCatching {
            // one session for both, so the sound's path (and Mega Bass on it) is never rebuilt
            n.audioSessionId = p.audioSessionId
            n.setDataSource(ctx, tr.uri)
            n.prepareAsync()
        }.onFailure { unplayable = tr.id; dropNext() }
    }

    private fun dropNext() {
        val n = next ?: return
        if (nextReady) runCatching { mp?.setNextMediaPlayer(null) }
        next = null; nextTrack = null; nextReady = false
        runCatching { n.release() }
    }

    private fun ended() {
        val done = track ?: return
        val n = next; val t = nextTrack
        if (n == null || t == null || !nextReady) { Deck.trackEnded(done); return }
        val old = mp
        mp = n; track = t; prepared = true; seeking = false; offset = 0.0
        next = null; nextTrack = null; nextReady = false
        runCatching { old?.release() }
        // it is already playing; only a stop or a call that landed on the join itself differs
        runCatching { if (wantPlaying) { if (!n.isPlaying) n.start() } else if (n.isPlaying) n.pause() }
        Deck.ranOn(t)
    }

    internal fun relinkTrack(tr: Track) { track = tr; dropNext() }

    fun pause() {
        wantPlaying = false
        runCatching { if (prepared && mp?.isPlaying == true) mp?.pause() }
        runCatching { if (nextReady && next?.isPlaying == true) next?.pause() }
    }

    fun release() {
        dropNext()
        wantPlaying = false; prepared = false; seeking = false; track = null; unplayable = -1L
        runCatching { bass?.release() }; bass = null
        runCatching { mp?.release() }; mp = null
    }

    /** Mega Bass: the platform's bass boost on this player's session. */
    fun bass(on: Boolean) {
        val p = mp ?: return
        runCatching {
            if (bass == null) bass = BassBoost(0, p.audioSessionId)
            bass?.setStrength(if (on) 1000 else 0)
            bass?.enabled = on
        }
    }

    private fun requestFocus(ctx: Context): Boolean {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return true
        val req = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> Deck.soundTaken(forGood = true)
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> Deck.soundTaken(forGood = false)
                    AudioManager.AUDIOFOCUS_GAIN -> Deck.soundBack()
                }
            }.build().also { focus = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
}
