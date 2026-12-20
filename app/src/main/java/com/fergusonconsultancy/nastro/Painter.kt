package com.fergusonconsultancy.nastro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Matrix
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Colour with alpha a (0..1) applied over its own. */
/** [a] to [b] by [t], channel by channel, alpha included. */
fun blend(a: Int, b: Int, t: Float): Int {
    val q = t.coerceIn(0f, 1f)
    fun ch(sh: Int) = ((((a ushr sh) and 0xFF) * (1 - q) + ((b ushr sh) and 0xFF) * q).toInt() and 0xFF) shl sh
    return ch(24) or ch(16) or ch(8) or ch(0)
}

fun Int.a(a: Float): Int {
    val base = (this ushr 24) / 255f
    return (((base * a).coerceIn(0f, 1f) * 255).toInt() shl 24) or (this and 0xFFFFFF)
}

/** A round key: its bounding square, centre and radius. */
class KeyR(val key: Deck.Key, val rect: RectF) {
    val cx get() = rect.centerX()
    val cy get() = rect.centerY()
    val r get() = rect.width() / 2
}
class Legend(val id: String, val text: String, val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Where everything sits. [FACE] is the player with its door shut (folded); [BAY] is the open
 * compartment (unfolded), where the tape is as large as the screen allows.
 */
class PlayerGeom private constructor(val kind: Kind, val x: Float, val w: Float) {
    enum class Kind { FACE, BAY }
    var y = 0f; var h = 0f
    lateinit var lcd: RectF
    lateinit var chan: RectF
    lateinit var keys: List<KeyR>
    /** The same keys in the reverse order along their channel: where they go when the row reads the other way. */
    var keysRev: List<KeyR> = emptyList()
    /** The keys run down the face, beside the window (6 Dec 2026), not across it. */
    var keysDown = false
    /** The touch area over the tape: the lens, or the compartment. */
    lateinit var win: RectF
    var k = 1f; var tx = 0f; var ty = 0f
    /** The open compartment: the largest scale it has room for, before any cap from the cover. */
    var kMax = 0f
    var legends: List<Legend> = emptyList()
    var lid: RectF? = null
    var lens: RectF? = null
    /** The window's corner radius; 0 for a pill (half its narrow side). */
    var lensR = 0f
    /** The lid's polished chamfer, its width (4 Dec 2026); 0 for none. */
    var chamfer = 0f
    var hold: RectF? = null
    /** Hold's door on the upright face (8 Dec 2026): the battery door's twin, the slot set in it. */
    var holdDoor: RectF? = null
    var battery: RectF? = null
    var wheel: RectF? = null
    var comp: RectF? = null
    /** The open body's battery bay. */
    var cell: RectF? = null
    /** Upright and open: mm of drive showing beyond each end of the tape (the motor, the gears). */
    var ends = 0f
    /** The compartment's floor above the tape when it reaches up to the lid's top edge (6 Dec 2026). */
    var endsTop = 0f
    var radius = 0f
    /** The player's body: the whole screen (or half) when it runs full-bleed, else its own shape. */
    var body = RectF()
    /**
     * How the tape is turned on screen: 90 stands it upright (portrait), 0 lays it flat
     * (landscape). Either way its open edge faces the hinge, as in a real player.
     */
    var rot = 90f
    /** The size the controls are drawn to: the width in portrait, the controls' column in landscape. */
    var u = w
    /** Fanale: the lamp's housing up the lid's hinge edge, the side's bar of light (folded face only). */
    var bar: RectF? = null
    /** The beads' stretch of the bar, between the lamps at its ends (4 Dec 2026). */
    var beads: RectF? = null
    /** The raised plate the keys are sunk into (open deck only). */
    var keyPlate: RectF? = null
    /** 5 Dec 2026: Fanale's beads sit inside the window's smoked glass, on its black print, not in a housing of their own. */
    var joined = false
    /** The band above the window that the wordmark's bridge stands in (5 Dec 2026, night). */
    var nameBand: RectF? = null
    /**
     * The bridge (6 Dec 2026), from the WM-J501: the lid's own metal pressed up along one edge, running off
     * that edge, NASTRO stamped into it. Upright it runs down the lid's right edge, opposite the hinge, where
     * a tape would go in, so on its side it is along the top. [bridgeTop]: its edge is the top, not the right.
     */
    var bridge: RectF? = null
    var bridgeTop = false
    val wide get() = rot == 0f

    /** A point in the cassette's own millimetres, on screen. */
    fun at(sx: Float, sy: Float): android.graphics.PointF =
        if (rot == 0f) android.graphics.PointF(tx + sx * k, ty + sy * k) else android.graphics.PointF(tx - sy * k, ty + sx * k)

    companion object {
        const val CW = 100.4f
        const val CH = 63.8f
        /**
         * The face's window, in the cassette's millimetres: across its height and along its length.
         * 28 Nov 2026, Mechack: the window onto the whole shell was far too big. Back to a pill over the
         * reels and their packs, as on the WM-10, while the tape behind it is now as big as the lid holds.
         */
        const val WIN_ACROSS = 20f
        /**
         * The upright cover's window (4 Dec 2026): a rounded rectangle like the lid, framed by brushed metal.
         * 5 Dec 2026 (evening), from the Kenwood CP-D7: a slot of smoked glass over the spindles, with Fanale's
         * lane inside the same pane. [WIN_ACROSS_TALL] is the tape's part, [WIN_LANE] the lights'.
         */
        const val WIN_ACROSS_TALL = 7.5f
        const val WIN_LANE = 4.6f
        /**
         * 8 Dec 2026, Mechack: the window narrowed to a slit, for sleekness. The slot over the spindles went
         * from 11 mm to 7.5 mm, still showing each hub's teeth turning on its spindle. The band the window
         * stands in keeps its width (the old pane's 15.6 mm), so the keys, the bridge and the tape's size
         * don't move: the slit sits centred in it, with more of the lid's metal either side.
         */
        const val WIN_BAND = 15.6f
        const val WIN_ALONG_TALL = 80f
        const val WIN_ALONG = 80f
        private const val REEL_Y = -2f

        /**
         * [x], [y], [w], [h] is the safe area for the parts (clear of the camera and system bars);
         * [bleed], when given, is the body: the whole screen, its corners the phone's own.
         * Wider than tall (the cover screen on its side), the face is laid out sideways.
         */
        fun face(x: Float, y: Float, w: Float, h: Float, bleed: RectF? = null, mm: Float = 0f, anchor: Pair<Float, Float>? = null): PlayerGeom =
            if (w > h * 1.05f) faceWide(x, y, w, h, bleed, mm) else faceTall(x, y, w, h, bleed, mm, anchor)

        /**
         * The cover screen on its side (11 Nov 2026): the lid with its lens takes the left, the
         * tape lying flat behind it; the readout, keys and switches stand in a column on the right.
         */
        private fun faceWide(x: Float, y: Float, w: Float, h: Float, bleed: RectF?, mm: Float): PlayerGeom = PlayerGeom(Kind.FACE, x, w).apply {
            // 5 Dec 2026 (night), Mechack: on its side the cover no longer shows the upright face turned. It is
            // laid out for the landscape screen, as the upright one is for the portrait: the wordmark's bridge
            // above the window, the window with its lights along its foot, the keys right underneath, and Hold
            // and the battery door standing in a column at the right, where the keys stood. The lid runs to a
            // thin black frame all round, as upright; [h], the short side, is the measure, as [w] is upright.
            this.y = y; this.h = h
            rot = 0f
            radius = if (bleed != null) 0f else h * 0.12f
            body = bleed?.let { RectF(it) } ?: RectF(x, y, x + w, y + h)
            lcd = RectF()
            u = h
            val fr = 0.03f * h
            val gapU = 0.045f * h
            chamfer = 0.014f * h
            val lidL = (bleed?.left ?: x) + fr; val lidR = (bleed?.right ?: (x + w)) - fr
            val lidT = (bleed?.top ?: y) + fr; val lidBot = (bleed?.bottom ?: (y + h)) - fr
            lid = RectF(lidL, lidT, lidR, lidBot)
            val cT = max(lidT, y) + chamfer; val cB = min(lidBot - chamfer, y + h)
            val cL = max(lidL, x) + chamfer; val cR = min(lidR - chamfer, x + w)
            // the column for Hold and the battery door
            val colR = cR - 0.04f * h; val colL = colR - 0.26f * h
            val mL = cL + 0.03f * h; val mR = colL - gapU
            val keyHalf = 0.125f * h
            val chanCy = cB - gapU - keyHalf
            val winBottom = chanCy - keyHalf - gapU
            val across = WIN_ACROSS_TALL + WIN_LANE
            k = minOf((mR - mL) * 0.94f / WIN_ALONG, (winBottom - cT - 0.2f * h) / across).let { if (mm > 0f) min(it, mm) else it }
            val along = min(WIN_ALONG, (mR - mL) * 0.94f / k)
            val mcx = (mL + mR) / 2
            val ln = RectF(mcx - along / 2 * k, winBottom - across * k, mcx + along / 2 * k, winBottom)
            lens = ln; win = RectF(ln)
            lensR = min((h * 0.079f - chamfer).coerceAtLeast(0.02f * h) * 0.9f, ln.height() * 0.3f)
            // the lights' lane along the window's foot, on the glass's black print; the slot over the spindles above it
            val bb = RectF(ln.left, ln.bottom - WIN_LANE * k, ln.right, ln.bottom)
            bar = bb; joined = true
            val bh = bb.height(); val kl = bh * 4.2f
            legends = listOf(
                Legend("megaBass", "MEGA BASS", bb.left, bb.top, kl, bh),
                Legend("autoRev", "AUTO REV", bb.right - kl, bb.top, kl, bh),
            )
            beads = RectF(bb.left + kl + bh * 0.35f, bb.top, bb.right - kl - bh * 0.35f, bb.bottom)
            // the reels are 2 mm above the shell's middle; lying flat, the slot sits over them
            tx = ln.centerX(); ty = ln.top + WIN_ACROSS_TALL / 2 * k - REEL_Y * k
            bridge = RectF(ln.left - 0.04f * h, lidT, ln.right + 0.04f * h, ln.top - gapU * 0.6f); bridgeTop = true
            // the keys, right under the window and as long as it
            chan = RectF(ln.left, chanCy - 0.095f * h, ln.right, chanCy + 0.095f * h)
            keys = keyRow(chan); keysRev = keyRow(chan, reversed = true)
            // the column: the battery door level with the window, Hold level with the keys
            battery = RectF(colL, ln.top, colR, ln.bottom)
            val hw = 0.22f * h; val hh = 0.051f * h
            val hcx = (colL + colR) / 2
            hold = RectF(hcx - hw / 2, chanCy - hh, hcx + hw / 2, chanCy)
            val wr = bleed?.right ?: (x + w)
            wheel = RectF(wr - 0.03f * h, cT + 0.02f * h, wr + 0.015f * h, cT + 0.38f * h)
        }

        /**
         * The tabletop deck (24 Nov 2026): the open phone on its side, stood half open on a table. The
         * upper half stands up as the compartment; the lower half lies flat as the front panel, as on
         * a hi-fi deck: the readout and the switches across the top, a full-width bank of keys below.
         */
        fun panel(x: Float, y: Float, w: Float, h: Float, bleed: RectF): PlayerGeom = PlayerGeom(Kind.FACE, x, w).apply {
            this.y = y; this.h = h
            rot = 0f; radius = 0f
            body = RectF(bleed)
            u = min(w * 0.5f, h * 1.2f)
            val padX = w * 0.045f
            val lh = h * 0.36f
            lcd = RectF(x + padX, y + h * 0.05f, x + padX + min(w * 0.52f, lh * 3.6f), y + h * 0.05f + lh)
            val sw = x + w - padX - (lcd.right + w * 0.06f)
            val sh = min(lcd.height(), sw * 0.3f)
            strip(RectF(lcd.right + w * 0.06f, lcd.centerY() - sh / 2, x + w - padX, lcd.centerY() + sh / 2))
            chan = RectF(x + padX, lcd.bottom + h * 0.07f, x + w - padX, y + h * 0.97f)
            keys = keyRow(chan)
            keysRev = keyRow(chan, reversed = true)
            win = RectF(); k = 1f
        }

        private fun PlayerGeom.strip(st: RectF, lamps: Boolean = false) {
            hold = RectF(st.left, st.top + st.height() * 0.18f, st.left + st.width() * 0.26f, st.top + st.height() * 0.52f)
            if (lamps) {
                // the switches are Fanale's lamps: the battery door takes the strip's other end, room for its meter
                battery = RectF(st.left + st.width() * 0.42f, st.top + st.height() * 0.04f, st.right, st.top + st.height() * 0.96f)
                return
            }
            legends = listOf(
                Legend("megaBass", "MEGA BASS", st.left + st.width() * 0.34f, st.top + st.height() * 0.36f, st.width() * 0.34f, st.height() * 0.4f),
                Legend("autoRev", "AUTO REV", st.left + st.width() * 0.34f, st.top + st.height() * 0.8f, st.width() * 0.34f, st.height() * 0.4f),
            )
            battery = RectF(st.left + st.width() * 0.72f, st.top + st.height() * 0.06f, st.right, st.top + st.height() * 0.94f)
        }

        private fun faceTall(x: Float, y: Float, w: Float, h: Float, bleed: RectF? = null, mm: Float = 0f, anchor: Pair<Float, Float>? = null): PlayerGeom {
            // Too squat for the whole face at this width (a split window): narrow it, centred, so nothing falls off the foot
            if (h < 1.45f * w) { val w2 = h / 1.45f; return faceTallFit(x + (w - w2) / 2, y, w2, h, bleed, mm) }
            return faceTallFit(x, y, w, h, bleed, mm, anchor)
        }

        private fun faceTallFit(x: Float, y: Float, w: Float, h: Float, bleed: RectF? = null, mm: Float = 0f, anchor: Pair<Float, Float>? = null): PlayerGeom = PlayerGeom(Kind.FACE, x, w).apply {
            // 27 Nov 2026, Mechack: the readout said again what the now-playing notification already
            // says, and it came from the WM-EX610's remote, not its body. It has gone; the lid takes the
            // whole height above the keys, and its window opens onto the whole cassette at its real size,
            // label and all, the same tape at the same size as the open compartment shows.
            val lidH = (h - 0.51f * w).coerceIn(0.8f * w, if (bleed != null) 2.6f * w else 1.7f * w)
            this.h = 0.51f * w + lidH
            this.y = y + (h - this.h) / 2
            radius = if (bleed != null) 0f else w * 0.12f
            body = bleed?.let { RectF(it) } ?: RectF(x, this.y, x + w, this.y + this.h)
            lcd = RectF()
            // 4 Dec 2026 (late), Mechack: the lid reaches closer to the player's top edge and to the keys
            // 4 Dec 2026 (night), Mechack: the player looked a tad bulky. The lid runs nearer the sides, so
            // the face reads wider
            // 5 Dec 2026 (later), Mechack: the foot of the face was untidy: the window ran almost into play's
            // ring, the keys sat tight on the lid's edge and the lid's edge on Hold and the battery door. The
            // face is laid out to one gap now, as a Bauhaus grid is: the same space between the window and the
            // keys, the keys and the lid's foot, and the lid and the switches below; the window's foot is
            // fixed by it and the wordmark takes the band left above the window.
            val gapU = 0.045f * w
            // 5 Dec 2026 (evening), Mechack: the body's edges are black, as the WM-F102's are, running on into
            // the black round the Fold's screen; the brushed lid sits inside an even black frame.
            // 5 Dec 2026 (night), Mechack's mockup: the lid runs to within that thin frame on every side, behind
            // the camera too, as a lid fills a Walkman's face. Top to foot: the wordmark's bridge, the window
            // with its lights, the keys right under it, and Hold and the battery door at the foot where the
            // keys were. The parts stay inside the safe area; only the metal reaches round the camera
            val fr = 0.03f * w
            val sb = this.y + this.h
            val lidT = (bleed?.top ?: this.y) + fr
            val lidBot = (bleed?.bottom ?: sb) - fr
            val faceTop = max(lidT, this.y)
            chamfer = 0.014f * w
            val stB = min(sb, lidBot - chamfer) - gapU * 0.5f
            val st = RectF(x + 0.08f * w, stB - 0.15f * w, x + 0.92f * w, stB)
            // 6 Dec 2026, Mechack's markup: three bands side by side, each running along the face's length:
            // the keys on the hinge side, the window in the middle of the lid, and the bridge along the right
            // edge, centred on the window and longer than it. Hold and the battery door stay at the foot. On
            // its side the face turns with the phone: bridge along the top, window, keys along the bottom.
            // One measure throughout: [gapU] between every part; the keys' band and the bridge's band are
            // each a third of the lid either side of the window.
            val ldL = x + fr; val ldR = x + w - fr
            val inL = ldL + chamfer
            val rT = faceTop + chamfer + gapU * 0.5f          // the length the bands may use
            val rB = st.top - gapU
            val ext = 0.17f * w                                // how far the bridge runs past the window at each end
            val across = WIN_ACROSS_TALL; val alongMax = WIN_ALONG_TALL
            k = min((rB - rT - ext * 2) / alongMax, 0.334f * w / 11f).let { if (mm > 0f) min(it, mm) else it }
            val along = min(alongMax, (rB - rT - ext * 2) / k)
            // the window: one pane of smoked glass (5 Dec, from the Kenwood CP-D7), centred on the lid both ways,
            // so it sits over the tape as the tape sits on the open screen
            // centred on the whole lid, as near as the bridge's ends and the foot allow
            val lcx = (ldL + ldR) / 2
            val halfRun = along * k / 2 + ext
            val lcy = ((lidT + lidBot) / 2).coerceIn(rT + halfRun, max(rT + halfRun, rB - halfRun))
            val paneW = (across + WIN_LANE) * k
            val ln = RectF(lcx - paneW / 2, lcy - along * k / 2, lcx + paneW / 2, lcy + along * k / 2)
            // the band the slit stands in: the keys and the bridge are laid out from its edges
            val band = RectF(lcx - WIN_BAND * k / 2, ln.top, lcx + WIN_BAND * k / 2, ln.bottom)
            lens = ln; win = RectF(ln)
            val ld = RectF(ldL, faceTop, ldR, rB)
            lensR = min((min(ld.width(), ld.height()) * 0.079f - chamfer).coerceAtLeast(0.02f * w) * 0.9f, ln.width() * 0.3f)
            // Fanale (28 Nov 2026): the lamp's lane runs the window's length, on the hinge side, the left when folded
            val bb = RectF(ln.left, ln.top, ln.left + WIN_LANE * k, ln.bottom)
            val bw = bb.width()
            bar = bb; joined = true
            // the slot sits over the reels, which are 2 mm above the shell's middle
            tx = bb.right + across / 2 * k + REEL_Y * k; ty = lcy
            // the bridge: from a gap beyond the window to the lid's right edge, running off it, and longer than
            // the window by [ext] at each end, its swept ends rising past the window's
            val brL = band.right + gapU * 1.6f
            bridge = RectF(brL, ln.top - ext, ldR, ln.bottom + ext); bridgeTop = false
            // the keys: a band as wide as the bridge's, on the hinge side, its keys spread along the window's
            // length, top to foot rewind, play, stop, fast forward (left to right, on its side)
            val kcx = (inL + band.left - gapU) / 2
            val half = min(0.125f * w, (band.left - gapU - inL) / 2)
            chan = RectF(kcx - half, ln.top, kcx + half, ln.bottom)
            keys = keyColumn(chan); keysRev = keyColumn(chan, reversed = true); keysDown = true
            lid = RectF(ldL, lidT, ldR, lidBot)
            // 8 Dec 2026, Mechack: the battery door and Hold were out of balance, the door a large frame and
            // Hold a bare slot set off its axis. They are a pair now, on one grid with the face: two doors of
            // the same make, the same depth, on the same centre line, each lined up with the band above it -
            // the battery door with the window, Hold with the keys - their slot and lamp at the same height
            // and their legends on the same line
            hold = null; holdDoor = null
            val bDoor = RectF(ln.left, st.top, ln.right, st.bottom)
            battery = bDoor
            val hDoor = RectF(chan.left, st.top, chan.right, st.bottom)
            holdDoor = hDoor
            val gh = 0.26f * st.height()
            val gy = st.top + st.height() * 0.42f
            val sw = hDoor.width() * 0.72f
            hold = RectF(hDoor.centerX() - sw / 2, gy - gh / 2, hDoor.centerX() + sw / 2, gy + gh / 2)
            // 4 Dec 2026, Mechack: Mega Bass and Auto Rev are lamps at the lane's two ends
            val kl = bw * 4.2f
            legends = listOf(
                Legend("megaBass", "MEGA BASS", bb.left, bb.top, bw, kl),
                Legend("autoRev", "AUTO REV", bb.left, bb.bottom - kl, bw, kl),
            )
            beads = RectF(bb.left, bb.top + kl + bw * 0.35f, bb.right, bb.bottom - kl - bw * 0.35f)
            // the volume wheel stands proud of the body's edge; full-bleed, it emerges from the screen's edge
            // 8 Dec 2026, Mechack: the wheel ran onto the bridge's end. It is a little smaller now and sits as
            // near the lid's end as it can, starting where the lid's corner straightens, and stops a full gap
            // short of the bridge, so the two never meet
            val wr = bleed?.right ?: (x + w)
            val lcr = min(ldR - ldL, lidBot - lidT) * 0.079f
            val wTop = lidT + lcr
            val wLen = min(0.29f * w, (bridge!!.top - gapU) - wTop).coerceAtLeast(0.16f * w)
            wheel = RectF(wr - 0.036f * w, wTop, wr + 0.01f * w, wTop + wLen)
        }

        /** [v] held between [lo] and [hi]; the middle of the two when there is no room between them. */
        private fun clampSafe(v: Float, lo: Float, hi: Float) = if (lo <= hi) v.coerceIn(lo, hi) else (lo + hi) / 2

        /**
         * The open body (13 Nov 2026, back to the Walkman): the face is the door, so its readout and
         * keys swing away with it and the body is all compartment, the tape at its foot's battery bay.
         * [mm] is the screen's pixels per millimetre: the tape is drawn at its real size where it fits,
         * so the phone itself becomes the Walkman.
         */
        fun bay(x: Float, y: Float, w: Float, h: Float, bleed: RectF? = null, mm: Float = 0f, cy: Float = -1f, lidTop: Float = -1f): PlayerGeom =
            if (w > h * 1.05f) bayWide(x, y, w, h, bleed, mm) else bayTall(x, y, w, h, bleed, mm, cy, lidTop)

        private fun PlayerGeom.noFace() {
            lcd = RectF(); chan = RectF(); keys = emptyList(); keyPlate = null; legends = emptyList(); hold = null; wheel = null; battery = null
        }

        // 14 Nov 2026, Mechack: the tape looked too small, with dead space round it. A real Walkman's
        // compartment is barely bigger than the cassette, so this one is too: the tape at its real size
        // (the screen's own pixels per millimetre) where it fits, the hole closing round it with the
        // head assembly along its open edge, the AA bay below, the pair centred in the body.
        // 24 Nov 2026, Mechack: still too small, room to spare. Upright, the half screen's width is all
        // that limits the tape, and the margins took a fifth of it. Now the head assembly tucks under the
        // shell's foot as a real one does (only the head, roller and plate edge show beyond it), the
        // clearance is a real deck's, and the hole runs edge to edge across the body: its lip only shows
        // above and below, running on under the hinge and the bezel at the sides.
        private const val CLEAR = 0.6f      // mm round the shell
        private const val HEADS = 3.8f      // mm of head plate, pinch roller and capstan beyond the shell's foot
        private const val CELL = 22f        // mm: the gumstick cell (16.7 wide) and its clearance
        private const val GAP = 3f          // mm of body between the two holes
        /**
         * mm: each hole's edge. 11 Dec 2026: no longer a raised lip screwed to the body but the lid's own
         * polished bevel, cut down into the hole as the cover's window is cut through its lid.
         */
        const val LIP = 1.0f
        /**
         * The bezel (11 Dec 2026), Mechack: the cover's black frame and polished lid, carried onto the open
         * screen, so the open Walkman is one clean object, not parts laid on metal. In mm: the black frame
         * round each half, the lid's polished chamfer inside it, and the lid's metal before a hole is cut.
         */
        const val FRAME = 1.0f
        const val CHAMF = 0.6f
        const val METAL = 0.5f
        const val INSET = FRAME + CHAMF + METAL
        /** mm either side of the tape's centre to each hinge knuckle: level with the shell's end screws (8 Dec 2026). */
        const val HINGE_SPAN = 46f
        /** mm: the corner radius of every hole cut through the lid (compartment and shelf tray), inside its lip. */
        const val HOLE_R = 3.2f

        private fun bayTall(x: Float, y: Float, w: Float, h: Float, bleed: RectF?, mm: Float, cy: Float = -1f, lidTop: Float = -1f): PlayerGeom = PlayerGeom(Kind.BAY, x, w).apply {
            this.y = y; this.h = h
            noFace()
            radius = if (bleed != null) 0f else w * 0.08f
            body = bleed?.let { RectF(it) } ?: RectF(x, y, x + w, y + h)
            val cwMm = CH + HEADS + CLEAR * 2
            val groupMm = CW + CLEAR * 2 + GAP + LIP * 4 + CELL
            // the width is what limits the tape upright, so the hole uses the body's whole width, edge to edge
            // 11 Dec 2026: inside the bezel. The hole is cut through the lid, a little of the lid's metal round it
            val bw = (bleed?.width() ?: w)
            var kk = min(bw / (cwMm + (INSET + LIP) * 2), (h * 0.97f) / groupMm)
            kMax = kk
            if (mm > 0f) kk = min(kk, mm)
            k = kk
            // 14 Nov 2026, Mechack: use the space at either end. The tape can't grow (the width holds it),
            // so the hole runs on past its ends and shows what a Walkman hides there: the motor and its
            // belt at one end, the reel gears at the other
            ends = ((h * 0.97f / k - groupMm) / 2f).coerceIn(0f, 26f)
            // 14 Nov 2026, Mechack: the AA bay down at the foot; the compartment centred in the rest
            val cx = bleed?.centerX() ?: (x + w / 2)
            val foot = min(y + h, (bleed?.bottom ?: (y + h)) - (INSET + LIP) * k)
            val cellTop = foot - CELL * k
            val room = cellTop - (GAP + LIP * 2) * k - y
            // 28 Nov 2026: the tape sits as far down the screen as it does behind the cover's window; the
            // drive showing at its ends shortens to make room
            val tapeHalf = (CW / 2 + CLEAR) * k
            val want = if (cy >= 0f) clampSafe(cy, y + LIP * k + tapeHalf, y + room - tapeHalf) else -1f
            if (want >= 0f) ends = min(ends, ((min(want - y - LIP * k, y + room - want) - tapeHalf) / k).coerceAtLeast(0f))
            val chMm = CW + CLEAR * 2 + ends * 2
            val top = if (want >= 0f) want - chMm * k / 2 else y + max(LIP * k, (room - chMm * k) / 2)
            val c = RectF(cx - cwMm * k / 2, top, cx + cwMm * k / 2, top + chMm * k)
            comp = c
            val cl = RectF(c.left, cellTop, c.right, cellTop + CELL * k)
            cell = cl; battery = RectF(cl)
            // the tape's open edge and the heads face the hinge (the crease), as in a real player
            tx = c.left + (CLEAR + HEADS + CH / 2) * k; ty = c.centerY()
            endsTop = ends
            // 6 Dec 2026, Mechack: the compartment's rim rises to where the cover's lid begins, so opening
            // the phone shows the hole the lid covered, edge for edge; the tape stays behind the window
            if (lidTop >= 0f) {
                val newTop = (lidTop + LIP * k).coerceAtLeast((bleed?.top ?: y) + (INSET + LIP) * k)
                if (newTop < c.top) { endsTop = ends + (c.top - newTop) / k; c.top = newTop }
            }
            win = RectF(c)
        }

        /**
         * The open body with the phone on its side: the crease runs across, so the body takes the top
         * half, the tape lying flat with its open edge down at the hinge, the battery bay beside it.
         */
        private fun bayWide(x: Float, y: Float, w: Float, h: Float, bleed: RectF?, mm: Float): PlayerGeom = PlayerGeom(Kind.BAY, x, w).apply {
            this.y = y; this.h = h
            rot = 0f
            noFace()
            u = h
            radius = if (bleed != null) 0f else h * 0.08f
            body = bleed?.let { RectF(it) } ?: RectF(x, y, x + w, y + h)
            // lying flat: the tape across, its foot and the heads down at the hinge, the AA bay standing beside it
            val cwMm = CW + CLEAR * 2; val chMm = CH + HEADS + CLEAR * 2
            val groupMm = cwMm + GAP + LIP * 4 + CELL
            val bh = bleed?.height() ?: h
            var kk = min(min((w * 0.97f) / groupMm, (h * 0.995f) / chMm), bh / (chMm + (INSET + LIP) * 2))
            if (mm > 0f) kk = min(kk, mm)
            k = kk
            val left = x + (w - (groupMm - LIP * 2) * k) / 2
            val cy = y + h / 2
            val c = RectF(left, cy - chMm * k / 2, left + cwMm * k, cy + chMm * k / 2)
            comp = c
            val cx0 = c.right + (GAP + LIP * 2) * k
            val cl = RectF(cx0, c.top, cx0 + CELL * k, c.bottom)
            cell = cl; battery = RectF(cl)
            tx = c.centerX(); ty = c.top + (CLEAR + CH / 2) * k
            win = RectF(c)
        }

        /** The satin plate the keys are sunk into: round-ended, just clear of the play key's bead ring. */
        private fun plateFor(keys: List<KeyR>): RectF {
            val play = keys.maxByOrNull { it.r }!!
            val half = play.r * 1.36f + play.r * 0.2f
            val l = keys.first(); val r = keys.last()
            return RectF(l.cx - l.r * 1.16f - play.r * 0.3f, play.cy - half, r.cx + r.r * 1.16f + play.r * 0.3f, play.cy + half)
        }

        /**
         * Four round keys, spaced to be found blind as the WM-EX610's were; play the largest,
         * with room round it for its ring of beads.
         */
        /** The keys down a band beside the window, top to foot (6 Dec 2026); spaced as [keyRow] spaces them. */
        fun keyColumn(chan: RectF, reversed: Boolean = false): List<KeyR> {
            val scale = floatArrayOf(1f, 1.22f, 1f, 1f).let { if (reversed) it.reversedArray() else it }
            val order = listOf(Deck.Key.REW, Deck.Key.PLAY, Deck.Key.STOP, Deck.Key.FF).let { if (reversed) it.reversed() else it }
            val d = minOf(chan.width() * 0.61f, chan.height() / 5.7f)
            val gap = (chan.height() - scale.sum() * d) / 5
            var ky = chan.top + gap
            val cx = chan.centerX()
            return order.mapIndexed { i, key ->
                val kd = d * scale[i]
                KeyR(key, RectF(cx - kd / 2, ky, cx + kd / 2, ky + kd)).also { ky += kd + gap }
            }
        }

        fun keyRow(chan: RectF, reversed: Boolean = false): List<KeyR> {
            val scale = floatArrayOf(1f, 1.22f, 1f, 1f).let { if (reversed) it.reversedArray() else it }
            val order = listOf(Deck.Key.REW, Deck.Key.PLAY, Deck.Key.STOP, Deck.Key.FF).let { if (reversed) it.reversed() else it }
            val d = minOf(chan.height() * 0.8f, chan.width() / 5.7f)
            val gap = (chan.width() - scale.sum() * d) / 5
            var kx = chan.left + gap
            val cy = chan.centerY()
            return order.mapIndexed { i, key ->
                val kd = d * scale[i]
                KeyR(key, RectF(kx, cy - kd / 2, kx + kd, cy + kd / 2)).also { kx += kd + gap }
            }
        }
    }
}

/**
 * Draws everything: cassettes in their own millimetres, the player around them, the shelf.
 * A straight port of the preview, so what Mechack saw there is what the phone draws.
 */
class Painter(ctx: Context) {
    private val dens = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = v * dens
    private val hand: Typeface = runCatching {
        Typeface.Builder(ctx.assets, "fonts/Caveat.ttf").setFontVariationSettings("'wght' 600").build()
    }.getOrNull() ?: Typeface.create("casual", Typeface.NORMAL)
    private val printM: Typeface = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/BarlowCondensed-Medium.ttf") }.getOrDefault(Typeface.SANS_SERIF)
    private val printS: Typeface = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/BarlowCondensed-SemiBold.ttf") }.getOrDefault(Typeface.DEFAULT_BOLD)
    val ui: Typeface = runCatching {
        Typeface.Builder(ctx.assets, "fonts/Jost.ttf").setFontVariationSettings("'wght' 450").build()
    }.getOrNull() ?: Typeface.SANS_SERIF

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val t = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val path = Path()
    private val r = RectF()

    private val CW = PlayerGeom.CW
    private val CH = PlayerGeom.CH
    // The pinch roller (24 Nov 2026): closing on the capstan (29.3, r 0.85) with the tape between,
    // backing off a little on stop, and kept within the head strip
    private val PINCH_R = 2.6f
    private val PINCH_Y = 32.85f
    private val PINCH_OFF = 0.8f
    private val HUB = Deck.HUB_R
    private val PACK = Deck.PACK_R
    private val RDX = 21.25f
    private val RY = -2f
    private val INK = 0xFF1F2C6B.toInt()     // a blue biro

    private fun fill(c: Int) { p.shader = null; p.color = c; p.clearShadowLayer() }

    // ---- shell outlines, built once per window shape --------------------------------------------
    private val seeCache = HashMap<String, Path>()
    private val bodyCache = HashMap<String, Path>()
    private val outline = Path().apply { addRoundRect(RectF(-CW / 2, -CH / 2, CW / 2, CH / 2), 3.2f, 3.2f, Path.Direction.CW) }

    private fun see(sh: Shell): Path = seeCache.getOrPut(sh.win + sh.clear) {
        Path().apply {
            if (sh.clear > 0f) { addRect(-CW / 2, -CH / 2, CW / 2, CH / 2, Path.Direction.CW); return@apply }
            val w = Path()
            when (sh.win) {
                "wide" -> w.addRoundRect(RectF(-28f, -9f, 28f, 8f), 2.5f, 2.5f, Path.Direction.CW)
                "oval" -> w.addOval(RectF(-37f, -17.5f, 37f, 13.5f), Path.Direction.CW)
                else -> w.addRoundRect(RectF(-13f, -7.5f, 13f, 4.5f), 2f, 2f, Path.Direction.CW)
            }
            val holes = Path().apply { addCircle(-RDX, RY, 8.5f, Path.Direction.CW); addCircle(RDX, RY, 8.5f, Path.Direction.CW) }
            w.op(holes, Path.Op.UNION)
            set(w)
        }
    }

    /** A see-through shell's face: the whole outline but for the two hub openings. */
    private val shellFace = Path(outline).apply {
        op(Path().apply { addCircle(-RDX, RY, 7.2f, Path.Direction.CW); addCircle(RDX, RY, 7.2f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
    }

    private fun body(sh: Shell): Path = bodyCache.getOrPut(sh.win + sh.clear) {
        Path(outline).apply { op(see(sh), Path.Op.DIFFERENCE) }
    }

    // ---- text ---------------------------------------------------------------------------------
    private fun print(c: Canvas, text: String, x: Float, y: Float, size: Float, color: Int, semi: Boolean = true,
                      align: Paint.Align = Paint.Align.LEFT, trackMm: Float = 0f, halo: Int = 0, haloR: Float = 0f) {
        t.typeface = if (semi) printS else printM
        t.textSize = size; t.color = color; t.textAlign = align
        t.letterSpacing = if (size > 0) trackMm / size else 0f
        t.shader = null; t.clearShadowLayer()
        // a halo, for print lit from behind (scaled with the text where small text is laid out larger)
        if (halo != 0 && haloR > 0f) t.setShadowLayer(if (size in 0.01f..24f) haloR * 48f / size else haloR, 0f, 0f, halo)
        drawSmall(c, text, x, y)
        t.clearShadowLayer()
        t.letterSpacing = 0f
    }

    /**
     * 4 Dec 2026: the tape's and the cell's print is set in millimetres, 2 to 4 units high, on a canvas
     * scaled up many times. Laid out at that size, thin glyphs (I, the full stop) collapsed and the spacing
     * broke ("POSITDN", "12V"). Small text is laid out at a proper size and scaled down instead.
     */
    private fun drawSmall(c: Canvas, text: String, x: Float, y: Float) {
        val size = t.textSize
        if (size >= 24f || size <= 0f) { c.drawText(text, x, y, t); return }
        val up = 48f / size
        t.textSize = size * up
        c.save(); c.translate(x, y); c.scale(1 / up, 1 / up); c.drawText(text, 0f, 0f, t); c.restore()
        t.textSize = size
    }

    internal fun handwrite(c: Canvas, text: String, x: Float, y: Float, size: Float, maxW: Float, color: Int,
                          align: Paint.Align = Paint.Align.LEFT) {
        t.typeface = hand; t.textSize = size; t.color = color; t.textAlign = align; t.letterSpacing = 0f
        t.shader = null; t.clearShadowLayer()
        val w = if (size in 0.01f..24f) { t.textSize = 48f; t.measureText(text) * size / 48f } else t.measureText(text)
        t.textSize = size
        val sc = if (w > maxW) maxW / w else 1f
        c.save(); c.translate(x, y); c.rotate(-0.7f); c.scale(sc, 1f); drawSmall(c, text, 0f, 0f); c.restore()
    }

    // ---- cassette --------------------------------------------------------------------------------
    /** One cassette, centred, label edge up, in millimetres. [live] uses the deck's reels and packs. */
    fun cassette(c: Canvas, tape: Tape, live: Boolean, detail: Float, facing: Char = 'A', spindle: Boolean = false, shadow: Float = 0f) {
        val sh = tape.shell
        val (rl, rr) = if (live) Deck.packs() else Pair(packR(0.62), packR(0.38))
        val aL = if (live) Deck.angL else 0f
        val aR = if (live) Deck.angR else 0f

        // 1 shadow and back. Opaque plastic casts a full shadow; see-through plastic lets most light
        // past, so its shadow is weaker and what it lies on stays visible under it
        val thru = sh.mat != Mat.OPAQUE
        fill(when (sh.mat) { Mat.OPAQUE -> sh.body; Mat.CLEAR -> 0x0D000000; Mat.SMOKED -> 0x1A000000 })
        p.setShadowLayer(if (shadow > 0) shadow else 6f, if (shadow > 0) 1.2f else 0f, if (shadow > 0) 2.2f else 2.2f,
            when (sh.mat) { Mat.OPAQUE -> 0x73000000; Mat.CLEAR -> 0x40000000; Mat.SMOKED -> 0x59000000 })
        c.drawPath(outline, p); p.clearShadowLayer()

        // 2 what shows through: packs and the tape path. Only an opaque shell has a dark inside behind
        // its window; clear and smoked shells have nothing behind but the floor or shelf they lie on
        val seeP = see(sh)
        c.save(); c.clipPath(seeP)
        if (!thru) { fill(0xFF0B0C0E.toInt()); c.drawRect(-CW / 2, -CH / 2, CW / 2, CH / 2, p) }
        fill(0xFF3A281E.toInt())
        path.reset()
        // as on the real thing: each pack's tape runs to the guide roller in its corner, round it, and along the open edge
        val gr = Deck.GUIDE_R
        path.moveTo(-RDX - rl * 0.55f, RY + rl * 0.84f); path.lineTo(-38f - gr, 26.9f); path.lineTo(-36.5f, 30.85f); path.lineTo(36.5f, 30.85f)
        path.lineTo(38f + gr, 26.9f); path.lineTo(RDX + rr * 0.55f, RY + rr * 0.84f)
        path.lineTo(RDX + rr * 0.55f - 0.35f, RY + rr * 0.84f - 0.3f); path.lineTo(38f + gr - 0.45f, 26.9f); path.lineTo(36.3f, 30.4f); path.lineTo(-36.3f, 30.4f)
        path.lineTo(-38f - gr + 0.45f, 26.9f); path.lineTo(-RDX - rl * 0.55f + 0.35f, RY + rl * 0.84f - 0.3f); path.close()
        c.drawPath(path, p)
        // 12 Dec 2026, Mechack's mockup: the packs read flat. A wound pack is a disc of oxide, satin and finely
        // grooved, layer on layer at slightly different tension; lit, it throws the two opposed sheens a turned
        // disc does, fixed to the light while the pack turns under them, and its outer turn catches a bright edge
        val (plx, ply) = if (turn == 90f) Light.y to -Light.x else Light.x to Light.y
        val sheenAt = -135f + plx * 35f + ply * 15f
        for ((px, rad) in listOf(-RDX to rl, RDX to rr)) {
            p.shader = RadialGradient(px - rad * 0.3f, RY - rad * 0.35f, rad * 1.25f,
                intArrayOf(0xFF5E4636.toInt(), 0xFF3B2A20.toInt(), 0xFF1E140D.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(px, RY, rad, p); p.shader = null
            // the winding: fine grooves, every third a little deeper where the tension changed
            var kk = HUB + 0.9f; var n = 0
            while (kk < rad - 0.2f) {
                s.strokeWidth = if (n % 3 == 0) 0.22f else 0.12f
                s.color = if (n % 3 == 0) 0x2E000000 else 0x14FFE6C8
                c.drawCircle(px, RY, kk, s); kk += 0.8f; n++
            }
            // the turned sheen: two lobes facing the light and away from it, standing still as the pack turns
            if (rad > HUB + 0.6f) {
                c.save(); path.reset(); path.addCircle(px, RY, rad, Path.Direction.CW); path.addCircle(px, RY, HUB + 0.3f, Path.Direction.CCW); c.clipPath(path)
                p.color = Color.BLACK
                val sw = SweepGradient(px, RY, intArrayOf(0, Color.WHITE.a(0.20f), 0, 0, Color.WHITE.a(0.09f), 0, 0),
                    floatArrayOf(0f, 0.07f, 0.16f, 0.43f, 0.5f, 0.59f, 1f))
                val m = Matrix(); m.setRotate(sheenAt - 25f, px, RY); sw.setLocalMatrix(m)
                p.shader = sw; c.drawCircle(px, RY, rad, p); p.shader = null
                c.restore()
            }
            // the pack's edge: the outer turn lit where it faces the light, a dark break just inside it
            s.strokeWidth = 0.3f; s.color = 0x66000000; c.drawCircle(px, RY, rad - 0.55f, s)
            s.strokeWidth = 0.45f; s.color = 0x80E2B890.toInt()
            r.set(px - rad + 0.25f, RY - rad + 0.25f, px + rad - 0.25f, RY + rad - 0.25f)
            c.drawArc(r, sheenAt - 60f, 120f, false, s)
            s.strokeWidth = 0.3f; s.color = 0x59000000; c.drawArc(r, sheenAt + 120f, 120f, false, s)
        }
        c.restore()

        // hubs, turning. Inside a see-through shell they sit behind its face, so they are drawn first and
        // seen through the tint; only the hub openings show them bare
        fun hubs() {
            // 12 Dec 2026, Mechack's mockup: moulded hubs with depth. A raised flange lit on the light's side, a groove
            // stepping down to the ribbed web, the bore sunk in shadow, and each drive tooth lit or shaded by where
            // it faces as the hub turns. The light stays put; only the moulding turns
            val (hlx, hly) = if (turn == 90f) Light.y to -Light.x else Light.x to Light.y
            val lightA = (-135f + hlx * 35f + hly * 15f) * (PI / 180f).toFloat()
            for ((px, ang) in listOf(-RDX to aL, RDX to aR)) {
                val deg = (ang * 180 / PI).toFloat()
                c.save(); c.translate(px, RY)
                fill(Color.BLACK.a(0.35f)); c.drawCircle(0.25f, 0.4f, HUB + 0.15f, p)
                fill(sh.hub); c.drawCircle(0f, 0f, HUB, p)
                val lo = cos(lightA) * HUB * 0.45f; val la = sin(lightA) * HUB * 0.45f
                shade(RadialGradient(lo, la, HUB * 1.7f, intArrayOf(Color.WHITE.a(0.34f), 0, Color.BLACK.a(0.32f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP))
                c.drawCircle(0f, 0f, HUB, p); p.shader = null
                // the flange's rim and the groove inside it
                val lDeg = lightA * 180f / PI.toFloat()
                r.set(-HUB + 0.2f, -HUB + 0.2f, HUB - 0.2f, HUB - 0.2f)
                s.strokeWidth = 0.32f; s.color = Color.WHITE.a(0.55f); c.drawArc(r, lDeg - 55f, 110f, false, s)
                s.color = Color.BLACK.a(0.45f); c.drawArc(r, lDeg + 125f, 110f, false, s)
                val gR = HUB - 1.5f
                s.strokeWidth = 0.4f; s.color = Color.BLACK.a(0.32f); c.drawCircle(0f, 0f, gR, s)
                r.set(-gR - 0.2f, -gR - 0.2f, gR + 0.2f, gR + 0.2f)
                s.strokeWidth = 0.18f; s.color = Color.WHITE.a(0.35f); c.drawArc(r, lDeg + 125f, 110f, false, s)
                c.save(); c.rotate(deg)
                // the web's ribs, each a moulded ridge: shadow on one flank, light on the other
                for (i in 0 until 12) {
                    val a = i * PI / 6
                    val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
                    val nx = -sa * 0.16f; val ny = ca * 0.16f
                    s.strokeWidth = 0.42f; s.color = 0x40000000
                    c.drawLine(ca * 6.3f + nx, sa * 6.3f + ny, ca * (gR - 0.4f) + nx, sa * (gR - 0.4f) + ny, s)
                    s.strokeWidth = 0.22f; s.color = 0x38FFFFFF
                    c.drawLine(ca * 6.3f - nx, sa * 6.3f - ny, ca * (gR - 0.4f) - nx, sa * (gR - 0.4f) - ny, s)
                }
                c.restore()
                // the bore, sunk in shadow, its lip lit on the far side
                shade(RadialGradient(-cos(lightA) * 1.4f, -sin(lightA) * 1.4f, 5.4f, intArrayOf(0xFF000000.toInt(), 0xFF101215.toInt(), 0xFF22262B.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP))
                c.drawCircle(0f, 0f, 4.6f, p); p.shader = null
                r.set(-4.6f, -4.6f, 4.6f, 4.6f); s.strokeWidth = 0.25f; s.color = Color.WHITE.a(0.28f); c.drawArc(r, lDeg + 125f, 110f, false, s)
                // the drive teeth, each lit by where it faces now
                for (i in 0 until 6) {
                    val ta = (deg + i * 60f) * (PI / 180f).toFloat()
                    val face = cos(ta - lightA)
                    c.save(); c.rotate(deg + i * 60f)
                    fill(lerpColor(sh.hub, if (face > 0) Color.WHITE else Color.BLACK, kotlin.math.abs(face) * 0.22f)); c.drawRect(3.1f, -0.75f, 4.8f, 0.75f, p)
                    s.strokeWidth = 0.14f; s.color = Color.BLACK.a(0.35f); c.drawRect(3.1f, -0.75f, 4.8f, 0.75f, s)
                    c.restore()
                }
                c.rotate(deg)
                if (spindle) {
                    p.shader = RadialGradient(-1f, -1f, 3.4f, intArrayOf(0xFFF4F6F8.toInt(), 0xFF8A9097.toInt()), null, Shader.TileMode.CLAMP)
                    c.drawCircle(0f, 0f, 2.5f, p)
                    for (q in 0 until 3) { c.save(); c.rotate(q * 120f + 28f); c.drawRect(2.1f, -0.55f, 3.7f, 0.55f, p); c.restore() }
                    p.shader = null
                }
                c.restore()
            }
        }
        if (thru) hubs()

        // 3 the body over it
        when (sh.mat) {
            Mat.OPAQUE -> {
                fill(sh.body); c.drawPath(body(sh), p)
                fill(0x0FFFFFFF)
                var yy = -CH / 2 + 40
                while (yy < CH / 2) { c.drawRect(-CW / 2 + 16, yy, CW / 2 - 16, yy + 0.35f, p); yy += 1.2f }
            }
            Mat.CLEAR -> {
                // barely a cast; the plastic is read by its moulding and its edges catching the light
                fill(sh.body.a(1 - sh.clear)); c.drawPath(shellFace, p)
                moulding(c, 1f)
            }
            Mat.SMOKED -> {
                // a coloured filter over everything inside, hubs included; its moulding shows only faintly
                fill(sh.body.a(1 - sh.clear)); c.drawPath(shellFace, p)
                moulding(c, 0.45f)
            }
        }
        // glazing: a soft highlight, and on see-through plastic a crisp streak of reflection, strongest on
        // smoke, where the dark tint makes the plastic act as a mirror
        c.save(); c.clipPath(seeP)
        val (lx, ly) = if (turn == 90f) Light.y to -Light.x else Light.x to Light.y
        val soft = when (sh.mat) { Mat.OPAQUE -> 0x29; Mat.CLEAR -> 0x1F; Mat.SMOKED -> 0x33 }
        p.shader = LinearGradient(-30f + 22f * lx, -12f + 12f * ly, 10f + 22f * lx, 10f + 12f * ly, intArrayOf(Color.WHITE.a(soft / 255f), Color.WHITE.a(soft / 640f), 0x00FFFFFF), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(-CW / 2, -CH / 2, CW / 2, CH / 2, p); p.shader = null
        if (thru) {
            val k = if (sh.mat == Mat.SMOKED) 0.42f else 0.30f
            val ox = 14f * lx; val oy = 8f * ly
            p.shader = LinearGradient(-26f + ox, -30f + oy, -6f + ox, 30f + oy,
                intArrayOf(0x00FFFFFF, 0x00FFFFFF, Color.WHITE.a(k), 0x00FFFFFF, Color.WHITE.a(k * 0.35f), 0x00FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.40f, 0.46f, 0.52f, 0.57f, 0.60f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(-CW / 2, -CH / 2, CW / 2, CH / 2, p); p.shader = null
        }
        c.restore()
        if (sh.mat == Mat.OPAQUE) {
            s.strokeWidth = 0.5f; s.color = 0x1FFFFFFF
            when (sh.win) {
                "wide" -> { r.set(-28f, -9f, 28f, 8f); c.drawRoundRect(r, 2.5f, 2.5f, s) }
                "oval" -> { r.set(-37f, -17.5f, 37f, 13.5f); c.drawOval(r, s) }
                else -> { r.set(-13f, -7.5f, 13f, 4.5f); c.drawRoundRect(r, 2f, 2f, s) }
            }
        }

        // 4 hubs on an opaque shell, in its holes
        if (!thru) hubs()

        // 5 label and printing
        label(c, tape, detail, facing)

        // 6 foot, screws, edge
        fill(0x12FFFFFF)
        path.reset(); path.moveTo(-31f, CH / 2); path.lineTo(-27f, 22f); path.lineTo(27f, 22f); path.lineTo(31f, CH / 2); path.close()
        c.drawPath(path, p)
        s.strokeWidth = 0.4f; s.color = 0x59000000; c.drawPath(path, s)
        // 12 Dec 2026, Mechack's mockup: the shell's screws as turned steel, domed, sunk in their bosses, each
        // cross cut with a lit edge, rather than flat grey discs
        for ((sx, sy) in listOf(-46f to -27.5f, 46f to -27.5f, -46f to 27.5f, 46f to 27.5f, 0f to 27f)) {
            fill(Color.BLACK.a(0.45f)); c.drawCircle(sx + 0.15f, sy + 0.25f, 1.85f, p)
            shade(RadialGradient(sx - 0.55f, sy - 0.6f, 2.3f, intArrayOf(0xFFF4F6F8.toInt(), 0xFFAEB4BA.toInt(), 0xFF5A6067.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP))
            c.drawCircle(sx, sy, 1.6f, p); p.shader = null
            s.strokeWidth = 0.14f; s.color = 0x66000000; c.drawCircle(sx, sy, 1.6f, s)
            s.strokeCap = Paint.Cap.ROUND
            s.strokeWidth = 0.42f; s.color = 0xFF2E3237.toInt()
            c.drawLine(sx - 0.95f, sy - 0.95f, sx + 0.95f, sy + 0.95f, s); c.drawLine(sx + 0.95f, sy - 0.95f, sx - 0.95f, sy + 0.95f, s)
            s.strokeWidth = 0.12f; s.color = Color.WHITE.a(0.5f)
            c.drawLine(sx - 0.8f, sy - 0.62f, sx + 0.62f, sy + 0.8f, s); c.drawLine(sx + 0.62f, sy - 0.8f, sx - 0.8f, sy + 0.62f, s)
            s.strokeCap = Paint.Cap.BUTT
        }
        fill(0xFF0A0A0A.toInt()); c.drawCircle(-13.6f, 29.3f, 1.15f, p); c.drawCircle(13.6f, 29.3f, 1.15f, p)
        if (live) transport(c, sh)
        s.strokeWidth = 0.5f; s.color = 0x24FFFFFF; c.drawPath(outline, s)
    }

    /**
     * The moulding a see-through shell shows: the wall's thickness round the edge (a bright inner edge
     * where light runs along it, a dark line where it bends away), the rings of the hub openings, the
     * screw bosses, the window's moulded frame and the posts the guide rollers stand on. [k] scales it:
     * full on clear plastic, faint through smoke.
     */
    private fun moulding(c: Canvas, k: Float) {
        s.strokeWidth = 0.55f; s.color = Color.WHITE.a(0.42f * k)
        r.set(-CW / 2 + 0.5f, -CH / 2 + 0.5f, CW / 2 - 0.5f, CH / 2 - 0.5f); c.drawRoundRect(r, 2.9f, 2.9f, s)
        s.strokeWidth = 0.35f; s.color = Color.BLACK.a(0.30f * k)
        r.set(-CW / 2 + 1.5f, -CH / 2 + 1.5f, CW / 2 - 1.5f, CH / 2 - 1.5f); c.drawRoundRect(r, 2.2f, 2.2f, s)
        s.strokeWidth = 0.3f; s.color = Color.WHITE.a(0.22f * k)
        r.set(-CW / 2 + 2.1f, -CH / 2 + 2.1f, CW / 2 - 2.1f, CH / 2 - 2.1f); c.drawRoundRect(r, 1.8f, 1.8f, s)
        for (px in floatArrayOf(-RDX, RDX)) {
            s.strokeWidth = 0.45f; s.color = Color.WHITE.a(0.30f * k); c.drawCircle(px, RY, 12.2f, s)
            s.strokeWidth = 0.3f; s.color = Color.BLACK.a(0.25f * k); c.drawCircle(px, RY, 12.9f, s)
        }
        for ((sx, sy) in listOf(-46f to -27.5f, 46f to -27.5f, -46f to 27.5f, 46f to 27.5f, 0f to 27f)) {
            fill(Color.WHITE.a(0.07f * k)); c.drawCircle(sx, sy, 3.0f, p)
            s.strokeWidth = 0.35f; s.color = Color.WHITE.a(0.30f * k); c.drawCircle(sx, sy, 3.0f, s)
        }
        // the window's frame, moulded in the gap between the hubs
        s.strokeWidth = 0.4f; s.color = Color.WHITE.a(0.20f * k)
        r.set(-9.6f, -7.5f, 9.6f, 4.5f); c.drawRoundRect(r, 2f, 2f, s)
        s.strokeWidth = 0.3f; s.color = Color.BLACK.a(0.18f * k)
        r.set(-9.0f, -6.9f, 9.0f, 3.9f); c.drawRoundRect(r, 1.6f, 1.6f, s)
        for (gx in floatArrayOf(-38f, 38f)) {
            fill(Color.WHITE.a(0.10f * k)); c.drawCircle(gx, 26.9f, 2.4f, p)
            s.strokeWidth = 0.3f; s.color = Color.WHITE.a(0.28f * k); c.drawCircle(gx, 26.9f, 2.4f, s)
        }
    }

    /** A tape lifted off the shelf in the hand: its place shows its open case. */
    var carried: Tape? = null

    /** How the tape being drawn is turned on screen, so its glazing follows the light. */
    private var turn = 0f

    private fun packR(f: Double) = kotlin.math.sqrt(HUB * HUB + f * (PACK * PACK - HUB * HUB)).toFloat()

    private fun label(c: Canvas, tape: Tape, detail: Float, side: Char) {
        val sh = tape.shell
        val title = tape.label
        val sideS = side.toString()
        fun small(text: String, x: Float, y: Float, col: Int, al: Paint.Align = Paint.Align.LEFT) =
            print(c, text, x, y, 2.6f, col.a(detail), true, al, 0.25f)
        when (sh.label) {
            "top" -> {
                fill(sh.labelBg); r.set(-44f, -28f, 44f, -13f); c.drawRoundRect(r, 1.2f, 1.2f, p)
                s.strokeWidth = 0.25f; s.color = 0x2E000000
                c.drawLine(-34f, -20.5f, 34f, -20.5f, s); c.drawLine(-34f, -15.5f, 34f, -15.5f, s)
                fill(0xFF111111.toInt()); c.drawRect(-43f, -27f, -36f, -20f, p)
                print(c, sideS, -39.5f, -21.6f, 6f, Color.WHITE, true, Paint.Align.CENTER)
                handwrite(c, title, -33f, -21.2f, 7.2f, 66f, INK)
                small("TYPE I  ·  NORMAL BIAS 120µs", -33f, -14.5f, 0xFF555555.toInt())
                s.strokeWidth = 0.4f; s.color = 0x40FFFFFF
                c.drawLine(-36f, -11f, 36f, -11f, s); c.drawLine(-36f, 11f, 36f, 11f, s)
                print(c, "NASTRO  FERRIC", -44f, 19f, 5.2f, sh.print, true, Paint.Align.LEFT, 0.6f)
                print(c, tape.length.toString(), 44f, 19.5f, 8f, sh.accent, true, Paint.Align.RIGHT)
            }
            "strip" -> {
                fill(sh.labelBg); r.set(-40f, -28.5f, 40f, -18f); c.drawRoundRect(r, 1f, 1f, p)
                fill(0x14000000); c.drawRect(-40f, -19f, 40f, -18.4f, p)
                print(c, sideS, -36.5f, -20.6f, 6f, sh.accent, true, Paint.Align.CENTER)
                handwrite(c, title, -31f, -20.8f, 7f, 68f, INK)
                when (sh.id) {
                    "clear" -> { small("NORMAL POSITION · 120µs EQ", -36f, 13.5f, 0xFFE4E7EA.toInt()); print(c, "C${tape.length}", 40f, 21f, 8f, sh.accent, true, Paint.Align.RIGHT) }
                    "oval" -> {
                        fill(sh.accent); c.drawCircle(-40f, -2f, 3.6f, p)
                        print(c, sideS, -40f, -0.2f, 5f, Color.WHITE, true, Paint.Align.CENTER)
                        small("TINTED OVAL WINDOW  ·  POSITION NORMAL", 0f, -14f, 0xFFD9DDE1.toInt(), Paint.Align.CENTER)
                        print(c, "C${tape.length}", 0f, 21f, 7f, sh.accent, true, Paint.Align.CENTER)
                    }
                    "yellow" -> {
                        fill(sh.accent)
                        path.reset(); path.moveTo(-48f, 9f); path.lineTo(-18f, 9f); path.lineTo(-18f, 15f); path.lineTo(-10f, 15f); path.lineTo(-10f, 22f); path.lineTo(-48f, 22f); path.close()
                        c.drawPath(path, p)
                        print(c, tape.length.toString(), -44f, 17.6f, 7f, Color.WHITE, true)
                        print(c, "NASTRO dB", -44f, 21.3f, 3.4f, Color.WHITE, true, Paint.Align.LEFT, 0.4f)
                        fill(sh.extra.getOrElse(0) { 0xFFB0177F.toInt() })
                        path.reset(); path.moveTo(40f, 20f); path.lineTo(48f, 20f); path.lineTo(46f, 8f); path.close(); c.drawPath(path, p)
                    }
                    "darkI" -> {
                        print(c, "TYPE I NORMAL BIAS", -30f, -10.5f, 3.6f, sh.print, true, Paint.Align.LEFT, 0.3f)
                        print(c, "C${tape.length}", 40f, -9f, 10f, sh.print, true, Paint.Align.RIGHT)
                        val gold = sh.extra.getOrElse(0) { 0xFFB59B5E.toInt() }
                        print(c, tape.length.toString(), 42f, 18.5f, 6f, gold, false, Paint.Align.RIGHT)
                        print(c, "MINUTES", 42f, 21.5f, 2.5f, gold.a(detail), false, Paint.Align.RIGHT, 0.4f)
                    }
                }
            }
            "band" -> {
                fill(sh.labelBg); c.drawRect(-48f, 8f, 48f, 17f, p)
                for (i in 0 until 3) { fill(sh.extra.getOrElse(i) { sh.accent }); c.drawRect(30f, 8f + i * 3, 48f, 11f + i * 3, p) }
                s.strokeWidth = 0.4f; s.color = sh.accent; c.drawRect(-46f, 9.3f, -40.4f, 15.7f, s)
                print(c, sideS, -43.2f, 14.6f, 5.2f, sh.accent, false, Paint.Align.CENTER)
                print(c, "C${tape.length}", -38.5f, 15f, 6f, 0xFF222222.toInt(), true)
                handwrite(c, title, -28f, 15.2f, 6.4f, 56f, INK)
                small("TYPE I (NORMAL) POSITION", -38.5f, 21.5f, 0xFFB9BCC4.toInt())
            }
            "full" -> {
                c.save()
                val lab = Path().apply { addRoundRect(RectF(-46f, -28.5f, 46f, 15.5f), 1.5f, 1.5f, Path.Direction.CW); op(see(sh), Path.Op.DIFFERENCE) }
                p.shader = LinearGradient(0f, -28f, 0f, 16f, 0xFFDFE2E6.toInt(), 0xFFA4A9B0.toInt(), Shader.TileMode.CLAMP)
                c.drawPath(lab, p); p.shader = null
                c.restore()
                fill(0xFFF6F6F4.toInt()); c.drawRect(-45f, -27.5f, 45f, -18.5f, p)
                fill(0xFF111111.toInt()); c.drawRect(-44.5f, -27f, -37.5f, -19f, p)
                print(c, sideS, -41f, -20.6f, 6.4f, Color.WHITE, true, Paint.Align.CENTER)
                handwrite(c, title, -35f, -20.6f, 7f, 70f, INK)
                fill(sh.accent); c.drawRect(-46f, 9f, 46f, 13.5f, p)
                print(c, "POSITION · NORMAL", 0f, 12.4f, 3.2f, Color.WHITE.a(detail), true, Paint.Align.CENTER, 0.6f)
                fill(0x8CD4202A.toInt().a(detail))
                for (i in 0 until 24) c.drawRect(-46f + i * 3.85f, 14f, -44.4f + i * 3.85f, 15.5f, p)
                print(c, "NASTRO", -42f, 4f, 4.4f, 0xFF2A2D31.toInt(), true, Paint.Align.LEFT, 0.4f)
                print(c, tape.length.toString(), 42f, 5f, 8f, sh.extra.getOrElse(0) { 0xFF6FA8DC.toInt() }, true, Paint.Align.RIGHT)
            }
            "index" -> {
                fill(sh.labelBg); c.drawRect(-46f, -28.5f, 46f, -6.5f, p)
                print(c, "C${tape.length}", -42f, -21f, 6.5f, 0xFF111111.toInt(), false)
                print(c, "INDEX", -30f, -22f, 3.4f, 0xFF333333.toInt(), true, Paint.Align.LEFT, 0.6f)
                s.strokeWidth = 0.25f; s.color = 0x40000000
                for (yy in floatArrayOf(-21.5f, -16f, -10.5f)) c.drawLine(-18f, yy, 43f, yy, s)
                handwrite(c, title, -17f, -16.6f, 6.6f, 60f, INK)
                handwrite(c, "side $sideS", -17f, -11.2f, 5f, 30f, INK.a(detail))
                fill(sh.accent); c.drawRect(-46f, -6.5f, 46f, -4.9f, p)
                fill(0xFF141414.toInt()); c.drawRect(-46f, 9f, 46f, 18f, p)
                print(c, "LOW NOISE  HIGH OUTPUT", -30f, 15.5f, 4f, 0xFFF3F3F3.toInt(), true, Paint.Align.LEFT, 0.5f)
                handwrite(c, "side ${sideS.lowercase()}1", 44f, 16f, 5f, 20f, 0xFFF3F3F3.toInt(), Paint.Align.RIGHT)
            }
            "tag" -> {
                print(c, sideS, -41f, -15f, 13f, sh.print, false, Paint.Align.CENTER)
                print(c, "CHROME", -33f, -20f, 6f, sh.print, true, Paint.Align.LEFT, 0.8f)
                print(c, "POSITION HIGH", -33f, -15.5f, 3.4f, sh.print.a(detail), true, Paint.Align.LEFT, 0.6f)
                print(c, tape.length.toString(), -33f, -3f, 13f, sh.print, true)
                print(c, "LOW-RESONANCE MECHANISM", 40f, -22f, 3f, sh.print.a(detail), true, Paint.Align.RIGHT, 0.4f)
                c.save(); c.translate(29f, 15f); c.rotate(-5.2f)
                fill(sh.labelBg); r.set(-20f, -5.2f, 18f, 4.8f); c.drawRoundRect(r, 1.2f, 1.2f, p)
                s.strokeWidth = 0.3f; s.color = 0x26000000; c.drawRoundRect(r, 1.2f, 1.2f, s)
                handwrite(c, tape.album, -1f, 2f, 6f, 34f, INK, Paint.Align.CENTER)
                c.restore()
            }
        }
    }

    /**
     * Heads, pinch roller, capstan and guides, in the cassette's millimetres (foot at +y). They
     * move with the transport (Deck.engage): on play the head slides up into the cassette's head
     * opening and the pinch roller closes on the capstan; on stop and while winding both fall back.
     */
    // 14 Nov 2026, Mechack: more of the mechanism, and its relationship to the tape: reels, guides,
    // roller. Drawn now in the shell's own millimetres (its foot edge at +31.9), so every part meets
    // the tape where a real one does: the head's face in the head opening, the capstan up through the
    // shell's capstan hole behind the tape, the pinch roller coming in through its notch to press the
    // tape against it, swung on a sprung arm; the head plate screwed down, its flex running away.
    fun mechanism(c: Canvas) {
        fun steel(x: Float, y: Float, rad: Float) {
            p.shader = RadialGradient(x - rad * 0.3f, y - rad * 0.3f, rad * 1.3f, 0xFFF2F4F6.toInt(), 0xFF7D848C.toInt(), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, p); p.shader = null
        }
        fun screwMm(x: Float, y: Float, rad: Float) {
            p.shader = RadialGradient(x - rad * 0.35f, y - rad * 0.4f, rad * 1.4f, intArrayOf(0xFFF1F3F5.toInt(), 0xFFA8AEB5.toInt(), 0xFF5D646C.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, p); p.shader = null
            s.strokeWidth = rad * 0.28f; s.color = 0xFF2A2E33.toInt(); c.drawLine(x - rad * 0.6f, y, x + rad * 0.6f, y, s); c.drawLine(x, y - rad * 0.6f, x, y + rad * 0.6f, s)
        }
        val e = Deck.engage
        val back = 1.0f * (1 - e)            // the head's travel, mm
        // 24 Nov 2026: the assembly packed close under the shell's foot (31.9), as a real deck's is, so the
        // hole can be cut close and the tape can grow. Everything stays within 4.4 mm of the foot.
        // The flex: the head's ribbon cable, amber with its copper traces, running away under the plate
        path.reset(); path.moveTo(-1.6f, 33.6f + back); path.lineTo(-1.6f, 34.6f); path.quadTo(-1.6f, 35.6f, -3.2f, 35.6f); path.lineTo(-27.5f, 35.6f)
        path.lineTo(-27.5f, 34.2f); path.lineTo(-3.4f, 34.2f); path.quadTo(1.6f, 34.2f, 1.6f, 33.6f + back); path.close()
        fill(0xFFB37A22.toInt()); p.setShadowLayer(0.6f, 0.2f, 0.4f, 0x80000000.toInt()); c.drawPath(path, p); p.clearShadowLayer()
        s.strokeWidth = 0.18f; s.color = 0xFFE2B15A.toInt()
        for (o in floatArrayOf(-0.8f, 0f, 0.8f)) { c.drawLine(-4.5f, 34.9f + o * 0.45f, -27f, 34.9f + o * 0.45f, s) }
        // The head plate, sliding in and out with the head
        p.shader = LinearGradient(0f, 32.4f + back, 0f, 35.0f + back, intArrayOf(0xFF6A737D.toInt(), 0xFF454D57.toInt(), 0xFF2E343B.toInt()), null, Shader.TileMode.CLAMP)
        p.setShadowLayer(0.9f, 0.3f, 0.6f, 0x99000000.toInt())
        r.set(-24f, 32.4f + back, 24f, 35.0f + back); c.drawRoundRect(r, 1.0f, 1.0f, p); p.clearShadowLayer(); p.shader = null
        s.strokeWidth = 0.2f; s.color = 0x33FFFFFF; c.drawLine(-23f, 32.6f + back, 23f, 32.6f + back, s)
        // slots it slides on, and its screws
        for (sx in floatArrayOf(-19f, 19f)) { fill(0xFF15181C.toInt()); r.set(sx - 1.8f, 33.9f + back - 0.4f, sx + 1.8f, 33.9f + back + 0.4f); c.drawRoundRect(r, 0.4f, 0.4f, p) }
        screwMm(-19f, 33.9f, 0.65f); screwMm(19f, 33.9f, 0.65f)
        // 12 Dec 2026, Mechack's mockup: the head as a machined part. It stands on a pressed bracket with ears,
        // screwed down at one side and on its azimuth screw at the other; the can is polished, chamfered at its
        // shoulders, its face a darker lapped band where the tape runs, the gap a hairline in it
        shade(LinearGradient(0f, 32.9f + back, 0f, 34.9f + back, intArrayOf(0xFFB9C0C7.toInt(), 0xFF6B737B.toInt()), null, Shader.TileMode.CLAMP))
        p.setShadowLayer(0.5f, 0.2f, 0.4f, 0x99000000.toInt())
        r.set(-8.4f, 32.9f + back, 8.4f, 34.9f + back); c.drawRoundRect(r, 1f, 1f, p); p.clearShadowLayer(); p.shader = null
        s.strokeWidth = 0.12f; s.color = Color.WHITE.a(0.45f); c.drawLine(-8f, 33.0f + back, 8f, 33.0f + back, s)
        screwMm(-7f, 33.9f + back, 0.55f)
        p.shader = LinearGradient(-5f, 0f, 5f, 0f, intArrayOf(0xFF7F878F.toInt(), 0xFFDDE1E5.toInt(), 0xFFFFFFFF.toInt(), 0xFFB9C0C7.toInt(), 0xFF6B737B.toInt()), floatArrayOf(0f, 0.3f, 0.42f, 0.7f, 1f), Shader.TileMode.CLAMP)
        p.setShadowLayer(0.5f, 0.2f, 0.4f, 0x99000000.toInt())
        r.set(-5f, 30.85f + back, 5f, 34.3f + back); c.drawRoundRect(r, 1.3f, 1.3f, p); p.clearShadowLayer(); p.shader = null
        // its shoulders, chamfered, and the lapped face where the tape runs
        p.shader = LinearGradient(0f, 30.85f + back, 0f, 32.4f + back, intArrayOf(0xFF4F565D.toInt(), 0xFF9AA1A8.toInt(), 0x00000000), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        r.set(-3.4f, 30.85f + back, 3.4f, 32.4f + back); c.drawRoundRect(r, 0.6f, 0.6f, p); p.shader = null
        s.strokeWidth = 0.12f; s.color = Color.WHITE.a(0.6f); c.drawLine(-4.4f, 31.2f + back, 4.4f, 31.2f + back, s)
        s.color = Color.BLACK.a(0.35f); c.drawLine(-5f, 34.2f + back, 5f, 34.2f + back, s)
        fill(0xFF1E2226.toInt()); c.drawRect(-0.09f, 30.85f + back, 0.09f, 32.2f + back, p)
        s.strokeWidth = 0.25f; s.color = 0xFF9AA1A8.toInt(); c.drawCircle(7f, 33.9f + back, 1.0f, s); c.drawCircle(7f, 33.9f + back, 0.65f, s)
        screwMm(7f, 33.9f + back, 0.55f)
        // the head's tape guides: forks either side that keep the tape at its height
        for (gx in floatArrayOf(-6.6f, 6.6f)) { fill(0xFF8D949B.toInt()); r.set(gx - 0.55f, 30.9f + back, gx + 0.55f, 33.6f + back); c.drawRect(r, p); fill(0xFFC9CED4.toInt()); r.set(gx - 0.9f, 30.75f + back, gx + 0.9f, 31.1f + back); c.drawRect(r, p) }
        // Pinch roller on its arm: the arm swings on a pivot screw, a spring pulling it in
        val off = PINCH_OFF * (1 - e)
        val px = 13.6f + off * 0.5f; val py = PINCH_Y + off
        val pvx = 22.5f; val pvy = 34.6f
        // 12 Dec 2026, Mechack's mockup: the arm as a pressed steel plate, not a bar: tapering from the roller to
        // its pivot, its edges rolled (lit along the top, dark beneath), with a lightening hole punched through it
        run {
            val dx = pvx - px; val dy = pvy - py; val L = kotlin.math.hypot(dx, dy)
            c.save(); c.translate(px, py); c.rotate(kotlin.math.atan2(dy, dx) * 57.2958f)
            path.reset()
            path.moveTo(0f, -1.7f); path.lineTo(L, -1.25f); path.arcTo(RectF(L - 1.25f, -1.25f, L + 1.25f, 1.25f), -90f, 180f)
            path.lineTo(0f, 1.7f); path.arcTo(RectF(-1.7f, -1.7f, 1.7f, 1.7f), 90f, 180f); path.close()
            fill(0xFF1B1F23.toInt()); p.setShadowLayer(0.6f, 0.2f, 0.5f, 0xAA000000.toInt()); c.drawPath(path, p); p.clearShadowLayer()
            p.shader = LinearGradient(0f, -1.7f, 0f, 1.7f, intArrayOf(0xFFC3CAD1.toInt(), 0xFF8E969F.toInt(), 0xFF5A626B.toInt(), 0xFF3A4148.toInt()), floatArrayOf(0f, 0.25f, 0.7f, 1f), Shader.TileMode.CLAMP)
            c.save(); c.translate(-0.12f, -0.12f); c.scale(0.96f, 0.9f, L / 2, 0f); c.drawPath(path, p); c.restore(); p.shader = null
            s.strokeWidth = 0.14f; s.color = Color.WHITE.a(0.55f); c.drawLine(0.6f, -1.55f, L - 0.4f, -1.15f, s)
            // the lightening hole, its far wall catching the light
            val hx = L * 0.52f
            fill(0xFF0E1013.toInt()); c.drawCircle(hx, 0f, 0.6f, p)
            r.set(hx - 0.6f, -0.6f, hx + 0.6f, 0.6f); s.strokeWidth = 0.14f; s.color = Color.WHITE.a(0.4f); c.drawArc(r, 20f, 140f, false, s)
            c.restore()
        }
        // the spring: from the arm to a post on the chassis
        val ax = px + (pvx - px) * 0.55f; val ay = py + (pvy - py) * 0.55f
        val sx0 = 28.5f; val sy0 = 33.4f
        s.strokeWidth = 0.22f; s.color = 0xFFC9CED4.toInt()
        path.reset(); path.moveTo(ax, ay)
        for (i in 1..9) { val t = i / 10f; val nx = -(sy0 - ay); val ny = sx0 - ax; val nl = kotlin.math.hypot(nx, ny); val w = if (i % 2 == 0) 0.55f else -0.55f
            path.lineTo(ax + (sx0 - ax) * t + nx / nl * w, ay + (sy0 - ay) * t + ny / nl * w) }
        path.lineTo(sx0, sy0); c.drawPath(path, s)
        steel(sx0, sy0, 0.6f)
        screwMm(pvx, pvy, 1.0f)
        // the roller: black rubber on a brass hub
        fill(0xFF121314.toInt()); p.setShadowLayer(0.7f, 0.25f, 0.5f, 0x99000000.toInt()); c.drawCircle(px, py, PINCH_R, p); p.clearShadowLayer()
        s.strokeWidth = 0.4f; s.color = 0x29FFFFFF; r.set(px - PINCH_R * 0.76f, py - PINCH_R * 0.76f, px + PINCH_R * 0.76f, py + PINCH_R * 0.76f); c.drawArc(r, 180f, 108f, false, s)
        spokes(c, px, py, PINCH_R * 0.72f, Deck.pinchAng, 3, 0x40FFFFFF)
        fill(0xFFB08A4E.toInt()); c.drawCircle(px, py, 0.8f, p)
        // The deck's tape guides, posts at either end of the head plate. 12 Dec 2026, Mechack's mockup: turned
        // parts, each a flanged steel collar with its polished post standing out of it, throwing a shadow
        for (gx in floatArrayOf(-28.5f, 28.5f)) {
            val gy = 32.8f + back * 0.4f
            fill(Color.BLACK.a(0.5f)); c.drawCircle(gx + 0.25f, gy + 0.45f, 1.55f, p)
            shade(RadialGradient(gx - 0.5f, gy - 0.5f, 2.2f, intArrayOf(0xFFB0B7BE.toInt(), 0xFF5D646C.toInt(), 0xFF2E343A.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP))
            c.drawCircle(gx, gy, 1.45f, p); p.shader = null
            s.strokeWidth = 0.1f; s.color = 0x40000000; c.drawCircle(gx, gy, 1.15f, s)
            steel(gx, gy, 0.85f)
            fill(Color.WHITE.a(0.85f)); c.drawCircle(gx - 0.28f, gy - 0.3f, 0.2f, p)
        }
    }

    /**
     * Marks on a turning part, so its turning is seen. Concentrato: the faster it spins, the more
     * the marks blur away, until a fast wind shows only the smooth part (no strobing spokes).
     */
    private fun spokes(c: Canvas, x: Float, y: Float, rad: Float, ang: Float, n: Int, col: Int) {
        val speed = kotlin.math.abs(Deck.tapeMmS) / rad
        val clear = 1f - ((speed - 40f) / 160f).coerceIn(0f, 1f)
        if (clear <= 0.02f) return
        s.strokeWidth = rad * 0.22f; s.color = col.a(clear * ((col ushr 24) / 255f)); s.strokeCap = Paint.Cap.ROUND
        for (i in 0 until n) {
            val a = ang + i * (2 * PI / n).toFloat()
            c.drawLine(x + cos(a) * rad * 0.25f, y + sin(a) * rad * 0.25f, x + cos(a) * rad * 0.85f, y + sin(a) * rad * 0.85f, s)
        }
        s.strokeCap = Paint.Cap.BUTT
    }

    /**
     * In the cassette's foot: its two tape guides (white rollers in the corners) turning with the
     * tape, and at the head opening the tape itself with the pressure pad on its spring behind it.
     * As the head comes in it presses the tape back into the pad and the spring flexes.
     */
    private fun transport(c: Canvas, sh: Shell) {
        val e = Deck.engage
        // The pinch roller notches either side, the tape running across them; on the deck's side the
        // capstan stands up behind the tape and the roller comes in to press it there
        for (side in floatArrayOf(-1f, 1f)) {
            val nx0 = side * 10.6f; val nx1 = side * 16.8f
            r.set(min(nx0, nx1), 30.0f, max(nx0, nx1), CH / 2 + 0.2f)
            fill(0xFF0A0A0B.toInt()); c.drawRoundRect(r, 0.5f, 0.5f, p)
            c.save(); c.clipRect(r)
            fill(0xFF3A281E.toInt()); c.drawRect(r.left, 30.4f, r.right, 30.85f, p)
            if (side > 0) {
                val off = PINCH_OFF * (1 - e)
                val px = 13.6f + off * 0.5f; val py = PINCH_Y + off
                fill(0xFF121314.toInt()); c.drawCircle(px, py, PINCH_R, p)
                spokes(c, px, py, PINCH_R * 0.72f, Deck.pinchAng, 3, 0x40FFFFFF)
            }
            c.restore()
        }
        // the deck's capstan up through the shell's hole, turning when it drives
        p.shader = RadialGradient(13.3f, 29.0f, 1.1f, 0xFFF2F4F6.toInt(), 0xFF7D848C.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(13.6f, 29.3f, 0.85f, p); p.shader = null
        if (e > 0.6f) spokes(c, 13.6f, 29.3f, 0.7f, Deck.capstanAng, 1, 0x99505860.toInt())
        // Tape guides
        for (gx in floatArrayOf(-38f, 38f)) {
            val gy = 26.9f
            p.shader = RadialGradient(gx - 0.4f, gy - 0.4f, 1.9f, 0xFFF4F4F2.toInt(), 0xFFB9BCBF.toInt(), Shader.TileMode.CLAMP)
            c.drawCircle(gx, gy, Deck.GUIDE_R, p); p.shader = null
            s.strokeWidth = 0.18f; s.color = 0x59000000; c.drawCircle(gx, gy, Deck.GUIDE_R, s)
            spokes(c, gx, gy, Deck.GUIDE_R * 0.95f, Deck.guideAng, 3, 0x8C5A5E63.toInt())
            fill(0xFF6E7378.toInt()); c.drawCircle(gx, gy, 0.35f, p)
        }
        // The head opening, cut into the foot edge below the centre screw (screw ends at 28.6 mm)
        val top = 28.9f; val bottom = CH / 2 + 0.2f
        fill(0xFF0A0A0B.toInt()); r.set(-6.5f, top, 6.5f, bottom); c.drawRoundRect(r, 0.6f, 0.6f, p)
        c.save(); r.set(-6.5f, top, 6.5f, bottom); c.clipRect(r)
        val push = 0.35f * e
        // Pressure pad spring: a bronze leaf anchored at its ends, flexing as the pad is pushed
        s.strokeWidth = 0.28f; s.color = 0xFFB08A4E.toInt()
        path.reset(); path.moveTo(-5.4f, 29.15f); path.quadTo(0f, 29.55f - push * 1.6f, 5.4f, 29.15f); c.drawPath(path, s)
        // The pad: felt, pressed back by the tape
        fill(0xFF6C6F68.toInt()); r.set(-2.1f, 29.75f - push, 2.1f, 30.35f - push); c.drawRoundRect(r, 0.2f, 0.2f, p)
        // The tape across the opening: straight while the head is back, pressed into the pad by it
        fill(0xFF3A281E.toInt())
        path.reset()
        path.moveTo(-6.5f, 30.4f); path.lineTo(-3f, 30.4f - push); path.lineTo(3f, 30.4f - push); path.lineTo(6.5f, 30.4f)
        path.lineTo(6.5f, 30.85f); path.lineTo(3f, 30.85f - push); path.lineTo(-3f, 30.85f - push); path.lineTo(-6.5f, 30.85f); path.close()
        c.drawPath(path, p)
        // The head's face, seen in the opening as it arrives and presses the tape into the pad
        val face = 30.85f - push + 1.7f * (1 - e)
        if (face < bottom) {
            p.shader = LinearGradient(-4f, 0f, 4f, 0f, intArrayOf(0xFF9AA1A8.toInt(), 0xFFF1F3F5.toInt(), 0xFF8D949B.toInt()), null, Shader.TileMode.CLAMP)
            r.set(-4f, face, 4f, bottom + 2f); c.drawRoundRect(r, 0.9f, 0.9f, p); p.shader = null
            fill(0xFF2B2F34.toInt()); c.drawRect(-0.12f, face, 0.12f, face + 1.2f, p)
        }
        c.restore()
    }

    // ---- the player ----------------------------------------------------------------------------------
    /** What the stage knows that the painter needs: the touch, the reach, the volume. */
    class Live(
        var pressed: Deck.Key? = null, var pressAge: Long = 9999, var proximity: Map<String, Float> = emptyMap(),
        var lifting: Boolean = false, var volume: Float = 0.7f, var volAge: Long = 9999,
        /** The open body's AA springing up for the settings: 0 seated, 1 up. */
        var cellPop: Float = 0f,
        /**
         * The keys adapting to how the phone is held (24 Nov 2026): [glyph] turns each key's symbol, in
         * degrees, so it reads upright whichever way the face is turned; [order], 0 to 1, slides the keys
         * along their channel into the reverse order, so the column always reads rewind, play, stop,
         * fast forward from the top.
         */
        var glyph: Float = 0f, var order: Float = 0f,
        /**
         * Keys that answer to what is going on (24 Nov 2026). [holdSink], 0 to 1: Hold sinks the keys
         * flush and dims them. [invite], 0 to 1: a tape waits, stopped, and play glows faintly, breathing.
         * [sideEnd], 0 to 1: the side's music is running out and auto reverse wakes.
         */
        var holdSink: Float = 0f, var invite: Float = 0f, var sideEnd: Float = 0f,
        /**
         * The room's light (24 Nov 2026): [dark], 0 to 1, backlights the keys' symbols like a car's
         * dashboard at night; [bright], 0 to 1, deepens their engraving in sunlight.
         */
        var dark: Float = 0f, var bright: Float = 0f,
        /** The J-card over the window while it is held (27 Nov 2026): 0 away, 1 over the glass. */
        var jcard: Float = 0f,
        /** Hold's slide, where the finger has it (3 Dec 2026): 0 off, 1 on. */
        var holdPos: Float = 0f,
        /** The AA's tester strip, how warm: 0 cold, 1 fully warmed by a finger (4 Dec 2026). */
        var tester: Float = 0f,
    )

    /**
     * Visconti is the default: Alfa Romeo's green as the Fold apps use it (an approximation; Alfa
     * publishes no value), as brushed anodised metal with champagne engraving, keys and coachline.
     * Light blue and grey were the WM-EX610's own; graphite, rosso and ocra (Alfa's ochre, 5 Dec 2026) are ours.
     * [aniso]: the brushing stretches the highlight into a streak across the grooves.
     */
    class Finish(val stops: IntArray, val lid: IntArray, val key: IntArray, val ink: Int, val deep: Int, val chan: Int,
                 val etchLight: Boolean = false, val sym: Int = 0xB81E242C.toInt(), val lacquer: Boolean = false,
                 val inside: IntArray = intArrayOf(0xFF45586C.toInt(), 0xFF2F3D4C.toInt()),
                 val aniso: Boolean = false, val coach: Boolean = false, val nero: Boolean = false)

    private fun col(v: Number) = v.toInt()
    val finishes = linkedMapOf(
        // 20 Dec 2026, Mechack: a pure black finish that blends seamlessly with the black round the Fold's screen.
        // Its metal is #000000, pixels off, as the bezel is; see [neroGloss] and [neroEdge]. Keys in turned steel,
        // so the lamps' amber is the only colour on the face
        "nero" to Finish(intArrayOf(Color.BLACK, Color.BLACK, Color.BLACK), intArrayOf(Color.BLACK, Color.BLACK),
            intArrayOf(col(0xFFD3D6D9), col(0xFF6C7177)), col(0xE0DCDFE2), col(0x99000000), col(0xFF08080A), true, col(0xEB0B0C0E), false,
            intArrayOf(col(0xFF070708), Color.BLACK), nero = true),
        "visconti" to Finish(intArrayOf(col(0xFF0D6A3C), col(0xFF043F25), col(0xFF01120A)), intArrayOf(col(0xFF0F7543), col(0xFF054528)),
            intArrayOf(col(0xFFF1E6CD), col(0xFFB49A6A)), col(0xEBD9BB86), col(0x8C000000), col(0xFF03150D), true, col(0xD9463216), false,
            intArrayOf(col(0xFF123A28), col(0xFF06180F)), aniso = true, coach = true),
        "blue" to Finish(intArrayOf(col(0xFFBFD4E8), col(0xFF9FBAD4), col(0xFF7593B3)), intArrayOf(col(0xFFC8DBED), col(0xFFA5BFD8)),
            intArrayOf(col(0xFFD9DDE2), col(0xFF8E959D)), col(0xC7FFFFFF), col(0x7316283E), col(0xFF5B6F84)),
        "grey" to Finish(intArrayOf(col(0xFFE2E5E9), col(0xFFC2C7CD), col(0xFF979EA6)), intArrayOf(col(0xFFE9ECEF), col(0xFFC9CED4)),
            intArrayOf(col(0xFFF0F2F4), col(0xFF9EA5AD)), col(0xB8282E36), col(0x591E242C), col(0xFF7C838C)),
        "graphite" to Finish(intArrayOf(col(0xFF61676F), col(0xFF41474E), col(0xFF2A2E33)), intArrayOf(col(0xFF6A7078), col(0xFF474D54)),
            intArrayOf(col(0xFF8A9097), col(0xFF3E444B)), col(0xB8EBEFF3), col(0x80000000), col(0xFF25292E), true, col(0xD9EBEFF3)),
        // 5 Dec 2026, Mechack: Alfa Romeo's ochre (Ocra GT Junior), for its richness: deep brushed ochre-gold
        // with dark keys, as those cars wear black wheels against it (colour values approximate)
        "ocra" to Finish(intArrayOf(col(0xFFDDA637), col(0xFFAB771C), col(0xFF5A3A09)), intArrayOf(col(0xFFE4B144), col(0xFFB07D21)),
            intArrayOf(col(0xFF4A443D), col(0xFF15130F)), col(0xE0F6E7C4), col(0x8C2A1700), col(0xFF4A2F07), true, col(0xE6F2E3C2), false,
            intArrayOf(col(0xFF3E2C10), col(0xFF1A1206)), aniso = true),
        "rosso" to Finish(intArrayOf(col(0xFFD2363E), col(0xFFA8141E), col(0xFF6E0A12)), intArrayOf(col(0xFFDC4048), col(0xFFB01A24)),
            intArrayOf(col(0xFFE9E4DC), col(0xFFA49C90)), col(0xCCFFF4E8), col(0x80320006), col(0xFF5E0910), true),
    )
    private fun finish() = finishes[Prefs.finish] ?: finishes.getValue("visconti")

    private var brushed: Bitmap? = null
    private fun brush(size: Int): Bitmap {
        brushed?.let { if (it.width >= size) return it }
        val n = max(1, size)
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); val pp = Paint()
        val rnd = java.util.Random(7)
        val step = max(1, dens.toInt())
        for (yy in 0 until n step step) {
            val a = 0.03f + rnd.nextFloat() * 0.07f
            pp.color = if (rnd.nextBoolean()) Color.WHITE.a(a) else 0xFF142846.toInt().a(a)
            cv.drawRect(0f, yy.toFloat(), n.toFloat(), (yy + step).toFloat(), pp)
        }
        brushed = b
        return b
    }

    /** Brushed anodised metal: horizontal on the body, vertical on the lid so it reads as its own panel. */
    private fun metal(c: Canvas, R: RectF, rad: Float, stops: IntArray, vertical: Boolean, lacquer: Boolean = false, aniso: Boolean = false) {
        if (finish().nero) { neroGloss(c, R, rad); return }
        if (lacquer) {
            // clear-coated lacquer: deep colour darkening towards the edges, and one broad reflection
            p.shader = RadialGradient(R.left + R.width() * 0.35f, R.top + R.height() * 0.3f, max(R.width(), R.height()) * 0.85f, stops, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(R, rad, rad, p)
            val d = Light.x * 0.16f + Light.y * 0.08f
            p.shader = LinearGradient(R.left, R.top, R.right, R.top + R.height() * 0.6f,
                intArrayOf(0, 0, 0x33E1FFEC, 0x42F0FFF4, 0, 0), floatArrayOf(0f, 0.24f + d, 0.33f + d, 0.35f + d, 0.45f + d, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(R, rad, rad, p); p.shader = null
            return
        }
        p.shader = LinearGradient(R.left, R.top, R.left + R.width() * 0.7f, R.bottom, stops, floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(R, rad, rad, p); p.shader = null
        c.save(); path.reset(); path.addRoundRect(R, rad, rad, Path.Direction.CW); c.clipPath(path)
        val bm = brush(max(R.width(), R.height()).toInt() + 2)
        p.alpha = if (aniso) 242 else 190
        if (vertical) { c.save(); c.translate(R.right, R.top); c.rotate(90f); c.drawBitmap(bm, Rect(0, 0, R.height().toInt() + 1, R.width().toInt() + 1), RectF(0f, 0f, R.height(), R.width()), p); c.restore() }
        else c.drawBitmap(bm, Rect(0, 0, R.width().toInt() + 1, R.height().toInt() + 1), R, p)
        p.alpha = 255
        if (aniso) {
            // brushed metal stretches its highlight into a soft streak across the grooves
            // it slides across the grooves as the phone tilts (14 Nov 2026)
            val d = (if (vertical) Light.y else Light.x) * 0.18f
            val glint = (0x33 + (kotlin.math.abs(d) * 90).toInt()).coerceAtMost(0x45) shl 24
            val streak = intArrayOf(0x00E6FFF0, 0x00E6FFF0, glint or 0xE6FFF0, 0x00E6FFF0, 0x00E6FFF0)
            val stops = floatArrayOf(0f, 0.2f + d, 0.3f + d, 0.4f + d, 1f)
            p.shader = if (vertical) LinearGradient(0f, R.top, 0f, R.bottom, streak, stops, Shader.TileMode.CLAMP)
            else LinearGradient(R.left, 0f, R.right, 0f, streak, stops, Shader.TileMode.CLAMP)
            c.drawRect(R, p); p.shader = null
        }
        c.restore()
    }

    /**
     * Nero (20 Dec 2026). Mechack: a pure black that blends seamlessly with the black bar round the Fold's
     * screen. On an OLED only #000000 does: the pixels are off, as the bezel is. So the metal is no colour at
     * all, and is seen only by what it reflects, as polished black lacquer is in a dark room: one window's
     * reflection with one crisp edge, sliding with the tilt. It always dies to nothing inside the panel, so
     * wherever it slides no light ever reaches the rim to show where the player ends and the phone begins.
     */
    private fun neroGloss(c: Canvas, R: RectF, rad: Float) {
        fill(Color.BLACK); c.drawRoundRect(R, rad, rad, p)
        val w = R.width(); val h = R.height()
        val cx = R.left + w * (0.42f + 0.14f * Light.x); val cy = R.top + h * (0.27f + 0.12f * Light.y)
        // the reflection's reach: never as far as the nearest edge
        val rx = min(cx - R.left, R.right - cx) * 0.96f; val ry = min(cy - R.top, R.bottom - cy) * 0.96f
        if (rx < 1f || ry < 1f) return
        val mask = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK.a(0.72f), Color.BLACK.a(0.2f), 0), floatArrayOf(0f, 0.45f, 0.8f, 1f), Shader.TileMode.CLAMP)
        mask.setLocalMatrix(android.graphics.Matrix().apply { setScale(rx, ry); postTranslate(cx, cy) })
        // the window's light, brightest at its crisp edge, which runs down the face on the slant
        val d = min(w, h) * 0.62f; val nx = 0.94f; val ny = 0.34f
        val ex = cx + w * 0.1f
        val light = 0xFFF1F4FA.toInt()
        val band = LinearGradient(ex - nx * d, cy - ny * d, ex + nx * d, cy + ny * d,
            intArrayOf(light.a(0.02f), light.a(0.17f), light.a(0.035f), 0), floatArrayOf(0f, 0.5f, 0.506f, 1f), Shader.TileMode.CLAMP)
        p.isDither = true
        shade(ComposeShader(mask, band, PorterDuff.Mode.SRC_IN)); c.drawRoundRect(R, rad, rad, p)
        p.shader = null; p.isDither = false
    }

    /**
     * Nero's lid edge (20 Dec 2026): the same chamfer, polished black. Held still it isn't drawn at all: any
     * line there outlines a panel inside the phone, the very seam this finish is there to lose, so the phone
     * itself is the player. Tilt it and the black edge catches the light at the corner facing the lamp, as
     * polished black does, then lets it go as the hand settles.
     */
    private fun neroEdge(c: Canvas, Ld: RectF, lr: Float, cw: Float) {
        val q = ((kotlin.math.hypot(Light.x, Light.y) - 0.05f) / 0.45f).coerceIn(0f, 1f)
        val turn = q * q * (3 - 2 * q)
        if (turn < 0.01f) return
        val In = RectF(Ld.left + cw, Ld.top + cw, Ld.right - cw, Ld.bottom - cw)
        val ir = max(lr - cw, lr * 0.35f)
        val dx = Ld.width() * 0.22f * Light.x; val dy = Ld.height() * 0.12f * Light.y
        fun lit(a: Float, far: Float) = LinearGradient(Ld.left + dx, Ld.top + dy, Ld.right + dx, Ld.bottom + dy,
            intArrayOf(Color.WHITE.a(a), Color.WHITE.a(a * 0.35f), 0, 0, Color.WHITE.a(far)), floatArrayOf(0f, 0.12f, 0.3f, 0.86f, 1f), Shader.TileMode.CLAMP)
        // the bevel's own width, polished
        r.set(Ld.left + cw / 2, Ld.top + cw / 2, Ld.right - cw / 2, Ld.bottom - cw / 2)
        s.color = Color.BLACK   // at full strength: the paint's own alpha would dim its shader
        s.strokeWidth = cw; s.shader = lit(0.2f * turn, 0f); c.drawRoundRect(r, max(0f, lr - cw / 2), max(0f, lr - cw / 2), s)
        // the cut, where the bevel meets the face
        s.strokeWidth = dp(0.8f); s.shader = lit(0.75f * turn, 0.16f * turn); c.drawRoundRect(In, ir, ir, s)
        s.shader = null
    }

    /** Light from the upper left catches the top and left edges; the rest falls into shade. */
    private fun bevel(c: Canvas, R: RectF, rad: Float, strength: Float = 1f) {
        s.strokeWidth = dp(0.9f)
        s.shader = LinearGradient(R.left, R.top, R.right, R.bottom,
            intArrayOf(Color.WHITE.a(0.75f * strength), Color.WHITE.a(0.12f * strength), Color.BLACK.a(0.35f * strength)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        r.set(R.left + dp(0.5f), R.top + dp(0.5f), R.right - dp(0.5f), R.bottom - dp(0.5f)); c.drawRoundRect(r, rad, rad, s)
        s.shader = null
    }

    /** A recess: shade falls from its upper edge, light catches its lower lip. */
    private fun recess(c: Canvas, R: RectF, rad: Float, fillCol: Int) {
        fill(fillCol); c.drawRoundRect(R, rad, rad, p)
        c.save(); path.reset(); path.addRoundRect(R, rad, rad, Path.Direction.CW); c.clipPath(path)
        p.shader = LinearGradient(0f, R.top, 0f, R.top + R.height() * 0.45f, Color.BLACK.a(0.45f), 0, Shader.TileMode.CLAMP); c.drawRect(R, p)
        p.shader = LinearGradient(R.left, 0f, R.left + R.width() * 0.12f, 0f, Color.BLACK.a(0.25f), 0, Shader.TileMode.CLAMP); c.drawRect(R, p)
        p.shader = null; c.restore()
        s.strokeWidth = dp(0.8f)
        s.shader = LinearGradient(0f, R.top, 0f, R.bottom, Color.BLACK.a(0.35f), Color.WHITE.a(0.55f), Shader.TileMode.CLAMP)
        r.set(R.left - dp(0.4f), R.top - dp(0.4f), R.right + dp(0.4f), R.bottom + dp(0.4f)); c.drawRoundRect(r, rad, rad, s)
        s.shader = null
    }

    /** Plain printed caps in the deck's type, for the stage's own labels. */
    fun label(c: Canvas, text: String, x: Float, y: Float, size: Float, color: Int) = print(c, text, x, y, size, color, true, Paint.Align.RIGHT, size * 0.2f)

    /** Engraved type: a dark cut with a lit lower edge, or, through dark anodising, bright metal. */
    private fun engrave(c: Canvas, text: String, x: Float, y: Float, size: Float, F: Finish, align: Paint.Align = Paint.Align.LEFT, track: Float = 0.14f) {
        if (F.etchLight) {
            print(c, text, x, y - dp(0.5f), size, Color.BLACK.a(0.45f), true, align, size * track)
            print(c, text, x, y, size, F.ink, true, align, size * track)
        } else {
            print(c, text, x, y + dp(0.5f), size, Color.WHITE.a(0.35f), true, align, size * track)
            print(c, text, x, y, size, F.deep, true, align, size * track)
        }
    }

    // ---- the readout, as on the WM-EX610's remote ------------------------------------------------
    // Warm grey reflective glass sunk in a black and silver surround; upright starburst characters
    // ("PLAY F", "FF F", "REW R"); every segment casts its shadow on the reflector behind.
    private val LCD_TOP = 0xFFA29B84.toInt()
    private val LCD_BOT = 0xFF8A8370.toInt()
    private val LCD_ON = 0xFF1F1C15.toInt()
    /** The keys' backlight after dark: warm, as a car's dashboard is at night. */
    private val GLOW = 0xFFFFB347.toInt()
    private val GLOW_CORE = 0xFFFFF3DC.toInt()
    private val LCD_SHADOW = 0x4228241A

    private fun lcd(c: Canvas, L: RectF, detail: Float, live: Live) {
        val rad = L.height() * 0.42f
        p.shader = LinearGradient(0f, L.top, 0f, L.bottom, 0xFF2A2B2E.toInt(), 0xFF0C0D0F.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(L, rad, rad, p); p.shader = null
        bevel(c, L, rad, 0.6f)
        val sb = L.height() * 0.07f
        val S0 = RectF(L.left + sb, L.top + sb, L.right - sb, L.bottom - sb)
        p.shader = LinearGradient(0f, S0.top, 0f, S0.bottom, intArrayOf(0xFFE9EBEE.toInt(), 0xFFA7ACB2.toInt(), 0xFF8E949B.toInt(), 0xFFD3D7DB.toInt()), floatArrayOf(0f, 0.45f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(S0, rad - sb, rad - sb, p); p.shader = null
        val ib = L.height() * 0.075f
        val I = RectF(S0.left + ib * 1.6f, S0.top + ib, S0.right - ib * 1.6f, S0.bottom - ib)
        val ir = min(I.height() * 0.3f, rad)
        fill(0xFF15161A.toInt()); c.drawRoundRect(I, ir, ir, p)
        val G = RectF(I.left + dp(0.8f), I.top + dp(0.8f), I.right - dp(0.8f), I.bottom - dp(0.8f))
        c.save(); path.reset(); path.addRoundRect(G, ir, ir, Path.Direction.CW); c.clipPath(path)
        p.shader = LinearGradient(0f, G.top, 0f, G.bottom, LCD_TOP, LCD_BOT, Shader.TileMode.CLAMP); c.drawRect(G, p)
        // depth: the glass sits above the reflector, so the rim shades it
        p.shader = LinearGradient(0f, G.top, 0f, G.top + G.height() * 0.3f, Color.BLACK.a(0.32f), 0, Shader.TileMode.CLAMP); c.drawRect(G, p)
        p.shader = LinearGradient(G.left, 0f, G.left + G.width() * 0.06f, 0f, Color.BLACK.a(0.22f), 0, Shader.TileMode.CLAMP); c.drawRect(G, p)
        p.shader = null

        // On its side (24 Nov 2026) the readout turns upright with the keys: as the symbols swivel, the
        // usual rows fade out and a stacked readout fades in across the strip, read the right way up.
        val tq = (kotlin.math.abs(live.glyph) / 90f).coerceIn(0f, 1f)
        if (tq < 0.999f) {
            if (tq > 0.001f) c.saveLayerAlpha(G, ((1 - tq) * 255).toInt())
            lcdRows(c, G, detail, live)
            if (tq > 0.001f) c.restore()
        }
        if (tq > 0.001f) {
            c.saveLayerAlpha(G, (tq * 255).toInt())
            lcdSide(c, G, detail, live)
            c.restore()
        }
        // one highlight across the glass
        p.shader = LinearGradient(G.left, G.top, G.left + G.width() * 0.5f, G.bottom, intArrayOf(Color.WHITE.a(0.2f), Color.WHITE.a(0.04f), 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(G, p); p.shader = null
        c.restore()
    }

    /** The readout's usual rows: icons, then what the deck is doing and the counter, then the title. */
    private fun lcdRows(c: Canvas, G: RectF, detail: Float, live: Live) {
        // icons along the top: the tape, auto reverse, Mega Bass, battery
        val ih = G.height() * 0.13f; val iy = G.top + G.height() * 0.1f
        val ix = G.left + G.width() * 0.06f; val rx = G.left + G.width() * 0.94f
        lcdInk(c, 1f) { col ->
            s.color = col; s.strokeWidth = ih * 0.18f; r.set(ix, iy, ix + ih * 1.7f, iy + ih); c.drawRoundRect(r, ih * 0.25f, ih * 0.25f, s)
            fill(col); c.drawCircle(ix + ih * 0.55f, iy + ih * 0.5f, ih * 0.18f, p); c.drawCircle(ix + ih * 1.15f, iy + ih * 0.5f, ih * 0.18f, p)
            s.strokeWidth = ih * 0.16f; c.drawRect(rx - ih * 1.9f, iy, rx - ih * 0.2f, iy + ih, s)
            c.drawRect(rx - ih * 0.2f, iy + ih * 0.3f, rx, iy + ih * 0.7f, p); c.drawRect(rx - ih * 1.75f, iy + ih * 0.18f, rx - ih * 0.75f, iy + ih * 0.82f, p)
        }
        if (Deck.megaBass) lcdInk(c, 1f) { col -> print(c, "MB", rx - ih * 2.4f, iy + ih * 0.98f, ih * 1.15f, col, true, Paint.Align.RIGHT) }
        if (Deck.autoRev) lcdInk(c, 1f) { col ->
            val ax = rx - ih * 5.2f
            s.color = col; s.strokeWidth = ih * 0.16f
            c.drawLine(ax, iy + ih * 0.3f, ax + ih * 1.5f, iy + ih * 0.3f, s); c.drawLine(ax + ih * 1.5f, iy + ih * 0.72f, ax, iy + ih * 0.72f, s)
            fill(col)
            path.reset(); path.moveTo(ax + ih * 1.8f, iy + ih * 0.3f); path.lineTo(ax + ih * 1.35f, iy); path.lineTo(ax + ih * 1.35f, iy + ih * 0.6f); path.close(); c.drawPath(path, p)
            path.reset(); path.moveTo(ax - ih * 0.3f, iy + ih * 0.72f); path.lineTo(ax + ih * 0.15f, iy + ih * 0.42f); path.lineTo(ax + ih * 0.15f, iy + ih * 1.02f); path.close(); c.drawPath(path, p)
        }

        // main row: what the deck is doing and which way the tape runs, then the counter
        val m = Deck.mode
        val mode = when {
            Deck.door > 0.5f -> "OPEN"
            Deck.hold && live.pressed != null && live.pressAge < 900 -> "HOLD"
            Deck.held -> "PAUSE"
            m == Deck.Mode.PLAY -> "PLAY"; m == Deck.Mode.FF -> "FF"; m == Deck.Mode.REW -> "REW"; m == Deck.Mode.AMS -> "AMS"
            else -> "STOP"
        }
        val ch = G.height() * 0.36f; val cw = ch * 0.6f; val cy = G.top + G.height() * 0.3f
        seg14text(c, mode, G.left + G.width() * 0.06f, cy, cw, ch, 5, 1f)
        seg14text(c, if (Deck.dir > 0) "F" else "R", G.left + G.width() * 0.06f + cw * 1.32f * 5.3f, cy, cw, ch, 1, 1f)
        seg14text(c, Deck.counter().toString().padStart(3, '0'), G.left + G.width() * 0.94f - cw * 1.32f * 3 + cw * 0.32f, cy, cw, ch, 3, 1f)
        // bottom row: the title stepping along like a real LCD's marquee, or the volume while the wheel turns
        val cur = Deck.current()
        val txt = if (live.volAge < 1300) "VOL " + "-".repeat((live.volume * 10).toInt().coerceIn(0, 10))
        else ((cur.track?.number ?: 0).toString().padStart(2, '0') + " " + (cur.track?.title ?: "")).uppercase()
        val th = G.height() * 0.17f; val tw = th * 0.6f
        val room = ((G.width() * 0.88f) / (tw * 1.32f)).toInt().coerceAtLeast(1)
        val shown = if (txt.length > room) {
            val run = "$txt    $txt    "
            val step = ((android.os.SystemClock.uptimeMillis() / 260) % (txt.length + 4)).toInt()
            run.substring(step, (step + room).coerceAtMost(run.length))
        } else txt
        seg14text(c, shown, G.left + G.width() * 0.06f, G.top + G.height() * 0.74f, tw, th, room, 0.25f + 0.75f * detail)
    }

    private fun modeWord(live: Live): String {
        val m = Deck.mode
        return when {
            Deck.door > 0.5f -> "OPEN"
            Deck.hold && live.pressed != null && live.pressAge < 900 -> "HOLD"
            Deck.held -> "PAUSE"
            m == Deck.Mode.PLAY -> "PLAY"; m == Deck.Mode.FF -> "FF"; m == Deck.Mode.REW -> "REW"; m == Deck.Mode.AMS -> "AMS"
            else -> "STOP"
        }
    }

    /**
     * The readout on its side (24 Nov 2026, second version). Mechack found the first, the whole readout
     * stood upright with the title broken into five-letter lines, clumsy. Now only what is read at a
     * glance turns upright, in a block at the strip's top end: a pictogram of what the deck is doing
     * and the counter, large. The title runs along the strip's length in one line, as the NASTRO
     * wordmark and the printed legends do, read like a spine. A fine rule divides the two.
     */
    private fun lcdSide(c: Canvas, G: RectF, detail: Float, live: Live) {
        val gh = G.height()
        val blen = gh * 1.3f
        // the screen's top end of the strip: the face's right end when turned anticlockwise, left when clockwise
        val atRight = live.glyph > 0
        val B = if (atRight) RectF(G.right - blen, G.top, G.right, G.bottom) else RectF(G.left, G.top, G.left + blen, G.bottom)
        val S = if (atRight) RectF(G.left, G.top, B.left - gh * 0.12f, G.bottom) else RectF(B.right + gh * 0.12f, G.top, G.right, G.bottom)
        // the rule between them
        val rx = if (atRight) B.left - gh * 0.06f else B.right + gh * 0.06f
        lcdInk(c, 0.55f) { col -> s.color = col; s.strokeWidth = max(dp(0.8f), gh * 0.012f); c.drawLine(rx, G.top + gh * 0.16f, rx, G.bottom - gh * 0.16f, s) }

        // the block, upright on screen
        c.save()
        c.rotate(if (atRight) 90f else -90f, B.centerX(), B.centerY())
        val w = gh; val Q = RectF(B.centerX() - w / 2, B.centerY() - blen / 2, B.centerX() + w / 2, B.centerY() + blen / 2)
        val ps = w * 0.4f
        pictogram(c, modeWord(live), Q.centerX() - w * 0.06f, Q.top + Q.height() * 0.1f + ps / 2, ps)
        // the tape's direction, small, beside it
        seg14text(c, if (Deck.dir > 0) "F" else "R", Q.right - w * 0.24f, Q.top + Q.height() * 0.1f + ps * 0.18f, w * 0.1f, w * 0.17f, 1, 0.8f)
        val cw = w * 0.78f / (3 * 1.32f) + w * 0.01f; val ch = cw / 0.62f
        seg14text(c, Deck.counter().toString().padStart(3, '0'), Q.centerX() - (cw * 1.32f * 3 - cw * 0.32f) / 2, Q.bottom - Q.height() * 0.1f - ch, cw, ch, 3, 1f)
        c.restore()

        // the title along the strip, one line, stepping like the readout's own marquee
        val cur = Deck.current()
        val txt = if (live.volAge < 1300) "VOL " + "-".repeat((live.volume * 10).toInt().coerceIn(0, 10))
            else ((cur.track?.number ?: 0).toString().padStart(2, '0') + " " + (cur.track?.title ?: "")).uppercase()
        val th = gh * 0.4f; val tw = th * 0.6f
        val room = ((S.width() * 0.92f) / (tw * 1.32f)).toInt().coerceAtLeast(1)
        val shown = if (txt.length > room) {
            val run = "$txt    $txt    "
            val step = ((android.os.SystemClock.uptimeMillis() / 260) % (txt.length + 4)).toInt()
            run.substring(step, (step + room).coerceAtMost(run.length))
        } else txt
        seg14text(c, shown, S.left + S.width() * 0.04f, S.centerY() - th / 2, tw, th, room, 0.25f + 0.75f * detail)
    }

    /** LCD pictograms for what the deck is doing, centred on [x], [y], [size] tall. */
    private fun pictogram(c: Canvas, mode: String, x: Float, y: Float, size: Float) {
        val h = size / 2
        lcdInk(c, 1f) { col ->
            fill(col); path.reset()
            fun tri(l: Float, r0: Float, right: Boolean) {
                if (right) { path.moveTo(l, y - h); path.lineTo(r0, y); path.lineTo(l, y + h) } else { path.moveTo(r0, y - h); path.lineTo(l, y); path.lineTo(r0, y + h) }
                path.close()
            }
            when (mode) {
                "PLAY" -> tri(x - h * 0.75f, x + h * 0.95f, true)
                "FF", "AMS" -> { tri(x - h * 1.1f, x, true); tri(x, x + h * 1.1f, true) }
                "REW" -> { tri(x - h * 1.1f, x, false); tri(x, x + h * 1.1f, false) }
                "OPEN" -> { path.moveTo(x - h, y + h * 0.1f); path.lineTo(x, y - h); path.lineTo(x + h, y + h * 0.1f); path.close()
                    path.addRect(x - h, y + h * 0.45f, x + h, y + h, Path.Direction.CW) }
                "HOLD" -> { path.addRect(x - h * 0.75f, y - h * 0.05f, x + h * 0.75f, y + h, Path.Direction.CW)
                    s.color = col; s.strokeWidth = h * 0.22f; r.set(x - h * 0.48f, y - h * 0.95f, x + h * 0.48f, y + h * 0.2f); c.drawArc(r, 180f, 180f, false, s) }
                "PAUSE" -> { path.addRect(x - h * 0.75f, y - h, x - h * 0.2f, y + h, Path.Direction.CW); path.addRect(x + h * 0.2f, y - h, x + h * 0.75f, y + h, Path.Direction.CW) }
                else -> path.addRect(x - h * 0.8f, y - h * 0.8f, x + h * 0.8f, y + h * 0.8f, Path.Direction.CW)
            }
            c.drawPath(path, p)
        }
    }

    /** LCD ink: draw twice, first as the segments' shadow on the reflector, then the segments. */
    private inline fun lcdInk(c: Canvas, alpha: Float, draw: (Int) -> Unit) {
        c.save(); c.translate(dp(0.55f), dp(0.75f)); draw(LCD_SHADOW.a(alpha)); c.restore()
        draw(LCD_ON.a(alpha))
    }

    // Starburst (14-segment) characters. G is the whole middle bar; "h2" is its right half alone.
    private val SEG14 = mapOf(
        '0' to "abcdef", '1' to "bc", '2' to "abdeG", '3' to "abcdg2", '4' to "bcfG", '5' to "acdfG", '6' to "acdefG", '7' to "abc",
        '8' to "abcdefG", '9' to "abcdfG",
        'A' to "abcefG", 'B' to "abcdilh2", 'C' to "adef", 'D' to "abcdil", 'E' to "adefg", 'F' to "aefg", 'G' to "acdefh2", 'H' to "bcefG",
        'I' to "adil", 'J' to "bcde", 'K' to "efgjm", 'L' to "def", 'M' to "bcefhj", 'N' to "bcefhm", 'O' to "abcdef", 'P' to "abefG",
        'Q' to "abcdefm", 'R' to "abefGm", 'S' to "acdfG", 'T' to "ail", 'U' to "bcdef", 'V' to "efkj", 'W' to "bcefkm", 'X' to "hjkm",
        'Y' to "hjl", 'Z' to "adjk", '-' to "G", '\'' to "i", '/' to "jk", '&' to "adehjkm", '+' to "Gil",
    )
    private val SEGS = mapOf(
        "a" to floatArrayOf(0f, 0f, 1f, 0f), "b" to floatArrayOf(1f, 0f, 1f, .5f), "c" to floatArrayOf(1f, .5f, 1f, 1f),
        "d" to floatArrayOf(0f, 1f, 1f, 1f), "e" to floatArrayOf(0f, .5f, 0f, 1f), "f" to floatArrayOf(0f, 0f, 0f, .5f),
        "g" to floatArrayOf(0f, .5f, .5f, .5f), "g2" to floatArrayOf(.5f, .5f, 1f, .5f),
        "h" to floatArrayOf(0f, 0f, .5f, .5f), "i" to floatArrayOf(.5f, 0f, .5f, .5f), "j" to floatArrayOf(1f, 0f, .5f, .5f),
        "k" to floatArrayOf(0f, 1f, .5f, .5f), "l" to floatArrayOf(.5f, 1f, .5f, .5f), "m" to floatArrayOf(1f, 1f, .5f, .5f),
    )

    private fun litSegments(ch: Char): Set<String> {
        val code = SEG14[ch.uppercaseChar()] ?: return emptySet()
        val out = HashSet<String>()
        var q = 0
        while (q < code.length) {
            val k = code[q]
            when {
                k == 'G' -> { out += "g"; out += "g2" }
                k == 'h' && q + 1 < code.length && code[q + 1] == '2' -> { out += "g2"; q++ }
                k == 'g' && q + 1 < code.length && code[q + 1] == '2' -> { out += "g2"; q++ }
                else -> out += k.toString()
            }
            q++
        }
        return out
    }

    private fun seg14text(c: Canvas, text: String, x: Float, y: Float, cw: Float, ch: Float, cells: Int, alpha: Float) {
        val lw = cw * 0.19f; val gp = lw * 0.62f
        s.strokeCap = Paint.Cap.SQUARE; s.strokeWidth = lw
        lcdInk(c, alpha) { col ->
            s.color = col
            for (i in 0 until cells) {
                val chr = text.getOrNull(i) ?: ' '
                val x0 = x + i * cw * 1.32f
                for (name in litSegments(chr)) {
                    val sg = SEGS[name] ?: continue
                    val ax = x0 + sg[0] * cw; val ay = y + sg[1] * ch; val bx = x0 + sg[2] * cw; val by = y + sg[3] * ch
                    val dx = bx - ax; val dy = by - ay; val len = kotlin.math.hypot(dx, dy); val ux = dx / len; val uy = dy / len
                    c.drawLine(ax + ux * gp, ay + uy * gp, bx - ux * gp, by - uy * gp, s)
                }
            }
        }
        s.strokeCap = Paint.Cap.BUTT
    }

    // ---- the keys: round, spun aluminium, each in its own well ------------------------------------
    // Around play, a ring of amber beads from the Alfa lamp: lit while the tape runs, a bright head
    // travelling at the take-up reel's speed and in its direction; unlit beads hold an ember.
    private fun keys(c: Canvas, G: PlayerGeom, F: Finish, live: Live) {
        val m = Deck.mode
        fun latched(k: Deck.Key) = when (k) {
            Deck.Key.PLAY -> m == Deck.Mode.PLAY
            Deck.Key.FF -> m == Deck.Mode.FF || (m == Deck.Mode.AMS && Deck.v * Deck.dir > 0)
            Deck.Key.REW -> m == Deck.Mode.REW || (m == Deck.Mode.AMS && Deck.v * Deck.dir < 0)
            Deck.Key.STOP -> false
        }
        for (K0 in G.keys) {
            // where this key sits in the forward row and in the reversed one; it glides between them
            val Ka = G.keys.first { it.key == K0.key }
            val Kb = G.keysRev.firstOrNull { it.key == K0.key } ?: Ka
            val o = live.order
            val K = K0
            val d = max(max(if (latched(K.key)) 0.55f else 0f, if (live.pressed == K.key) max(0f, 1 - live.pressAge / 170f) else 0f), live.holdSink * 0.9f)
            val cx = Ka.cx + (Kb.cx - Ka.cx) * o; val cy = Ka.cy + (Kb.cy - Ka.cy) * o
            val R = Ka.r + (Kb.r - Ka.r) * o
            // Sunk into the body, as on the WM-EX610: a deep round hole whose upper lip is in shadow
            // and whose lower lip catches the light; the wall falls away dark above and lit below.
            val wellR = if (K.key == Deck.Key.PLAY) R * 1.36f else R * 1.16f
            p.shader = LinearGradient(0f, cy - wellR, 0f, cy + wellR, intArrayOf(Color.BLACK.a(0.35f), 0, Color.WHITE.a(0.55f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, wellR + dp(1f), p)
            p.shader = LinearGradient(0f, cy - wellR, 0f, cy + wellR, intArrayOf(darken(F.chan, 0.55f), darken(F.chan, 0.2f), lighten(F.chan, 0.15f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, wellR, p); p.shader = null
            if (K.key == Deck.Key.PLAY) beads(c, cx, cy, R * 1.18f)
            c.save(); c.translate(cx, cy + d * R * 0.05f); val sc = 1 - d * 0.02f; c.scale(sc, sc)
            // a sunken key throws no shadow outwards: only a tight contact shadow where it meets the floor
            fill(F.key[1]); p.setShadowLayer(R * 0.08f, 0f, R * 0.03f, 0x8C000000.toInt()); c.drawCircle(0f, 0f, R, p); p.clearShadowLayer()
            // a convex cap: spun aluminium domed like a bead. Light from the upper left gathers in
            // one soft hotspot; the curve falls into shade towards the lower right; a thin rim of
            // light bounces back from the body along the lower edge.
            val fr = R
            val base = if (d > 0.3f) darken(F.key[0], 0.08f) else F.key[0]
            val low = darken(F.key[1], if (d > 0.3f) 0.3f else 0.2f)
            p.shader = RadialGradient(-R * 0.32f, -R * 0.38f, R * 1.25f, intArrayOf(lighten(base, 0.35f), base, F.key[1], low),
                floatArrayOf(0.04f, 0.45f, 0.85f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, R, p); p.shader = null
            // the lathe's sheen, following the dome
            val sheenHi = Color.WHITE.a(0.14f); val sheenLo = Color.BLACK.a(0.08f)
            val sweep = android.graphics.SweepGradient(0f, 0f, intArrayOf(sheenHi, sheenLo, sheenHi, sheenLo, sheenHi, sheenLo, sheenHi, sheenLo, sheenHi),
                floatArrayOf(0f, .125f, .25f, .375f, .5f, .625f, .75f, .875f, 1f))
            sweep.setLocalMatrix(android.graphics.Matrix().apply { setRotate(-45f) })
            p.shader = sweep; c.drawCircle(0f, 0f, R * 0.96f, p); p.shader = null
            s.strokeWidth = dp(0.4f); s.color = Color.WHITE.a(0.05f)
            var rr2 = R * 0.12f; while (rr2 < R * 0.9f) { c.drawCircle(0f, 0f, rr2, s); rr2 += R * 0.075f }
            // the hotspot
            p.shader = RadialGradient(-R * 0.34f, -R * 0.4f, R * 0.42f, Color.WHITE.a(0.55f - d * 0.25f), 0, Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, R, p); p.shader = null
            // the hole's upper lip shades the top of the cap
            p.shader = LinearGradient(0f, -R, 0f, -R * 0.15f, Color.BLACK.a(0.42f), 0, Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, R, p); p.shader = null
            // bounce light along the lower rim
            s.strokeWidth = R * 0.06f; s.color = Color.WHITE.a(0.28f); s.strokeCap = Paint.Cap.ROUND
            r.set(-R * 0.93f, -R * 0.93f, R * 0.93f, R * 0.93f); c.drawArc(r, 27f, 126f, false, s)
            s.strokeCap = Paint.Cap.BUTT
            // the edge where the dome turns away
            s.strokeWidth = dp(0.6f); s.color = Color.BLACK.a(0.28f); c.drawCircle(0f, 0f, R - dp(0.3f), s)
            // Hold: the caps sink flush and go dim, a lock you can see
            // After dark (24 Nov 2026, second version) the room's light has gone from the caps too: they dim,
            // so the backlit symbols read as light on a dark key rather than amber on cream
            val dim = max(0.34f * live.holdSink, 0.62f * live.dark)
            if (dim > 0.01f) { fill(Color.BLACK.a(dim)); c.drawCircle(0f, 0f, R, p) }
            // engraved symbol
            val q = fr * 0.34f
            path.reset()
            when (K.key) {
                Deck.Key.PLAY -> { path.moveTo(-q * 0.6f, -q); path.lineTo(q, 0f); path.lineTo(-q * 0.6f, q); path.close() }
                Deck.Key.STOP -> path.addRect(-q * 0.72f, -q * 0.72f, q * 0.72f, q * 0.72f, Path.Direction.CW)
                Deck.Key.FF -> { path.moveTo(-q, -q * 0.75f); path.lineTo(0f, 0f); path.lineTo(-q, q * 0.75f); path.close(); path.moveTo(0f, -q * 0.75f); path.lineTo(q, 0f); path.lineTo(0f, q * 0.75f); path.close() }
                Deck.Key.REW -> { path.moveTo(q, -q * 0.75f); path.lineTo(0f, 0f); path.lineTo(q, q * 0.75f); path.close(); path.moveTo(0f, -q * 0.75f); path.lineTo(-q, 0f); path.lineTo(0f, q * 0.75f); path.close() }
            }
            // the symbol turns to read upright however the phone is held
            c.save(); c.rotate(live.glyph)
            // in sunlight the engraving reads deeper: its lit edge brighter, the cut darker
            val br = live.bright
            c.save(); c.translate(0f, dp(0.5f) * (1 + br * 0.6f)); fill(Color.WHITE.a(0.5f + 0.3f * br)); c.drawPath(path, p); c.restore()
            val symCol = blend(F.sym, F.sym or 0xFF000000.toInt(), br)
            // after dark the symbol is lit from behind, a dashboard's warm glow; a waiting tape's play
            // key glows faintly, breathing, as if it were ready
            val glow = live.dark * (1 - live.holdSink * 0.7f)
            if (glow > 0.01f) {
                // lit from behind: a warm-white core in an amber halo
                p.setShadowLayer(R * 0.3f, 0f, 0f, GLOW.a(0.95f * glow))
                fill(blend(symCol, GLOW_CORE, glow)); c.drawPath(path, p)
                p.setShadowLayer(R * 0.08f, 0f, 0f, GLOW_CORE.a(0.7f * glow)); c.drawPath(path, p); p.clearShadowLayer()
            } else { fill(symCol); c.drawPath(path, p) }
            c.restore()
            // a waiting tape: play's cap is ringed with a faint breathing light, the symbol left clear
            if (K.key == Deck.Key.PLAY && live.invite > 0.01f) {
                val breath = 0.5f + 0.5f * sin(android.os.SystemClock.uptimeMillis() / 2400.0 * 2 * PI).toFloat()
                val a = live.invite * (0.3f + 0.7f * breath)
                s.strokeWidth = R * 0.07f; s.color = GLOW.a(0.75f * a)
                s.setShadowLayer(R * 0.18f, 0f, 0f, GLOW.a(a)); c.drawCircle(0f, 0f, R * 1.02f, s); s.clearShadowLayer()
            }
            c.restore()
        }
    }

    private fun beads(c: Canvas, cx: Float, cy: Float, R: Float) {
        val n = 18
        val m = Deck.mode
        val running = !Deck.held && (m == Deck.Mode.PLAY || m == Deck.Mode.AMS || m == Deck.Mode.FF || m == Deck.Mode.REW)
        val turns = (Deck.angR / (2 * PI)).toFloat()
        val head = ((turns % 1f) + 1f) % 1f * n
        val br = R * 0.055f
        for (i in 0 until n) {
            val a = -PI / 2 + i.toDouble() / n * PI * 2
            val bx = cx + (kotlin.math.cos(a) * R).toFloat(); val by = cy + (kotlin.math.sin(a) * R).toFloat()
            val dist = minOf(kotlin.math.abs(i - head), n - kotlin.math.abs(i - head))
            val lit = if (running) 0.35f + 0.65f * max(0f, 1 - dist / 2.2f) else 0.08f
            if (lit > 0.4f) { p.shader = RadialGradient(bx, by, br * 4, (0xFFFFA028.toInt()).a(0.45f * lit), 0, Shader.TileMode.CLAMP); c.drawCircle(bx, by, br * 4, p); p.shader = null }
            fill(Color.argb(((0.25f + 0.75f * lit) * 255).toInt(), 255, (150 + 60 * lit).toInt(), (40 + 40 * lit).toInt()))
            c.drawCircle(bx, by, br, p)
        }
    }


    private fun lighten(col: Int, amt: Float): Int {
        val r0 = (col shr 16) and 255; val g0 = (col shr 8) and 255; val b0 = col and 255
        fun f(v: Int) = (v + (255 - v) * amt).toInt().coerceIn(0, 255)
        return (col and 0xFF000000.toInt()) or (f(r0) shl 16) or (f(g0) shl 8) or f(b0)
    }

    private fun darken(col: Int, amt: Float): Int {
        val r0 = (col shr 16) and 255; val g0 = (col shr 8) and 255; val b0 = col and 255
        fun f(v: Int) = (v * (1 - amt)).toInt().coerceIn(0, 255)
        return (col and 0xFF000000.toInt()) or (f(r0) shl 16) or (f(g0) shl 8) or f(b0)
    }

    // ---- the face: the player with its door shut ---------------------------------------------------
    fun face(c: Canvas, G: PlayerGeom, live: Live) {
        val F = finish()
        val detail = 1 - Deck.conc
        val body = G.body
        val R = G.radius; val w = G.w
        // 5 Dec 2026 (evening), Mechack, from the WM-F102: the body's edges are black, the brushed lid set into
        // them, and on the Fold the black runs on into the black round the screen, so the player's edge and the
        // phone's are one. Satin black, not dead black: a faint grain and a sheen that follows the hand
        val black = G.lid != null
        // 5 Dec 2026 (night), Mechack: jet black, as deep as the black round the Fold's own screen, so the two
        // can't be told apart
        fill(if (black) Color.BLACK else F.stops[2]); if (R > 0) p.setShadowLayer(dp(24f), 0f, dp(10f), 0x99000000.toInt()); c.drawRoundRect(body, R, R, p); p.clearShadowLayer()
        G.wheel?.let { wheel(c, it, live.volume, F.nero) }
        if (!black) metal(c, body, R, F.stops, false, F.lacquer, F.aniso)
        if (!black && !F.lacquer && !F.aniso && !F.nero) {
            // one highlight over the shoulder (lacquer and anisotropic brushing carry their own)
            c.save(); path.reset(); path.addRoundRect(body, R, R, Path.Direction.CW); c.clipPath(path)
            p.shader = RadialGradient(body.left + w * (0.18f + 0.3f * Light.x), body.top + G.h * (0.02f + 0.12f * Light.y), w * 1.1f, Color.WHITE.a(0.32f), 0, Shader.TileMode.CLAMP)
            c.drawRect(body, p); p.shader = null
            c.restore()
        }
        if (!black && !F.nero) bevel(c, body, R)
        G.wheel?.let { fill(Color.BLACK.a(0.35f)); r.set(it.left - dp(0.6f), it.top - dp(1.2f), it.left + it.width() * 0.5f, it.bottom + dp(1.2f)); c.drawRoundRect(r, dp(2f), dp(2f), p) }

        // the tabletop deck's front panel keeps its readout; the face has none (27 Nov 2026)
        if (!G.lcd.isEmpty) lcd(c, G.lcd, detail, live)

        // the lid: the door you open by unfolding, brushed the other way, with a seam
        // (the tabletop deck's front panel has none: its tape stands in the upper half)
        val Ld = G.lid ?: run { keys(c, G, F, live); strip(c, G, F, detail, live); return }
        val lr = min(Ld.width(), Ld.height()) * 0.079f
        fill(F.lid[1]); p.setShadowLayer(dp(3f), 0f, dp(1f), 0x47000000); c.drawRoundRect(Ld, lr, lr, p); p.clearShadowLayer()
        // brushed along its length, upright or on its side
        metal(c, Ld, lr, intArrayOf(F.lid[0], F.lid[1], if (F.lacquer || F.aniso) F.stops[2] else F.stops[1]), !G.wide, F.lacquer, F.aniso)
        if (!F.lacquer && !F.aniso && !F.nero) {
            c.save(); path.reset(); path.addRoundRect(Ld, lr, lr, Path.Direction.CW); c.clipPath(path)
            p.shader = RadialGradient(Ld.left + Ld.width() * (0.4f + 0.3f * Light.x), Ld.top + Ld.height() * (0.32f + 0.2f * Light.y), Ld.height() * 0.85f,
                intArrayOf(Color.WHITE.a(0.22f), 0, Color.BLACK.a(0.14f)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(Ld, p); p.shader = null
            c.restore()
        }
        if (G.chamfer > 0f) chamferEdge(c, Ld, lr, G.chamfer, F)
        s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.42f); r.set(Ld.left - dp(0.5f), Ld.top - dp(0.5f), Ld.right + dp(0.5f), Ld.bottom + dp(0.5f)); c.drawRoundRect(r, lr, lr, s)
        // the seam's lit edge; on lacquer, a champagne coachline
        // (Nero has none: a line all round would draw the very edge it is there to lose)
        if (!F.nero) { s.strokeWidth = dp(0.6f); s.color = if (F.coach) 0x8CD9BB86.toInt() else Color.WHITE.a(0.5f); r.set(Ld.left + dp(0.4f), Ld.top + dp(0.4f), Ld.right - dp(0.4f), Ld.bottom - dp(0.4f)); c.drawRoundRect(r, lr, lr, s) }

        lens(c, G, detail, live)
        G.bar?.let { if (!G.joined) fanale(c, G, it, detail, live) }

        val Ln = G.lens
        // the wordmark: on the bridge where there is one (6 Dec 2026), else the earlier bar
        val Bq = G.bridge
        if (Bq != null) bridge(c, Bq, F, G.bridgeTop)
        else {
            val fw = min(G.u * 0.1f, dp(40f))
            val cy = Ld.bottom - Ld.height() * 0.075f - fw * 0.36f
            val pw = min(Ld.width() * 0.5f, fw * 8.4f)
            nameBar(c, RectF(Ld.centerX() - pw / 2, cy - fw * 0.95f, Ld.centerX() + pw / 2, cy + fw * 0.95f), fw, F)
        }
        // 28 Nov 2026: the pill is too narrow to read a card in, so the J-card slides up over the lid
        Deck.tape?.let { tape -> if (live.jcard > 0.001f) {
            c.save(); path.reset(); path.addRoundRect(Ld, lr, lr, Path.Direction.CW); c.clipPath(path)
            val L = RectF(Ld)
            val up = if (live.glyph > 45f) 90f else if (live.glyph < -45f) -90f else 0f
            if (up == 0f) jCard(c, L, tape, live.jcard)
            else {
                c.rotate(up, L.centerX(), L.centerY())
                val hw = L.height() / 2; val hh = L.width() / 2
                jCard(c, RectF(L.centerX() - hw, L.centerY() - hh, L.centerX() + hw, L.centerY() + hh), tape, live.jcard)
            }
            c.restore()
        } }

        keys(c, G, F, live)
        strip(c, G, F, detail, live)
    }

    /** The finish as it prints on the black body: light lettering, the keys' own knobs. */
    private fun onBlack(F: Finish) = Finish(F.stops, F.lid, F.key, 0xD9E6E0D4.toInt(), F.deep, F.chan, true, F.sym, F.lacquer, F.inside, F.aniso, F.coach, F.nero)

    /**
     * The wordmark's raised bar (5 Dec 2026, from the WM-J501): a bar of the lid's metal standing proud of
     * it, its ends rounded, its top edge catching the light and its shadow falling below, as the tilt moves
     * them. NASTRO is embossed into it: each letter lit on its upper edge and shaded on its lower.
     */
    /**
     * The wordmark's face (6 Dec 2026, evening), Mechack, after Luxman: Italiana, the studio's own naming
     * face, as every cerniera-studio app's name is set, so Nastro's name is one of the family's.
     */
    private val mark: Typeface = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/Italiana.ttf") }.getOrDefault(Typeface.SERIF)

    private var brBmp: Bitmap? = null
    private var brKey = ""

    /** The bridge is drawn once for its size and finish and kept, as it doesn't move (6 Dec 2026). */
    private fun bridge(c: Canvas, B: RectF, F: Finish, top: Boolean) {
        val pad = dp(28f)
        val key = "${B.left},${B.top},${B.width()},${B.height()},${F.lid[0]},${F.lid[1]},${F.aniso},${F.lacquer},$top"
        if (key != brKey || brBmp == null) {
            brBmp?.recycle()
            val bm = Bitmap.createBitmap((B.width() + pad * 2).toInt().coerceAtLeast(1), (B.height() + pad * 2).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val cc = Canvas(bm); cc.translate(pad - B.left, pad - B.top)
            drawBridge(cc, B, F, top)
            brBmp = bm; brKey = key
        }
        brBmp?.let { c.drawBitmap(it, B.left - pad, B.top - pad, null) }
    }

    private fun drawBridge(c: Canvas, B: RectF, F: Finish, top: Boolean) {
        c.save()
        val L: Float; val D: Float
        if (top) {
            // along the top: the lid's edge at the top, so the frame is flipped top to bottom
            L = B.width(); D = B.height(); c.translate(B.left, B.bottom); c.scale(1f, -1f)
        } else {
            L = B.height(); D = B.width(); c.translate(B.left, B.bottom); c.rotate(-90f)
        }
        // the outline: square where it runs off the lid's edge (y = D), curved where it rises out of the lid
        val e = min(D * 0.9f, L * 0.2f)       // the ends' sweep
        val sh = D * 0.3f                       // the shoulder's radius
        val bp = Path().apply {
            moveTo(0f, D)
            cubicTo(0f, D * 0.35f, e * 0.25f, 0f, e, 0f)
            lineTo(L - e, 0f)
            cubicTo(L - e * 0.25f, 0f, L, D * 0.35f, L, D)
            close()
        }
        // its shadow on the lid beside it
        fill(Color.BLACK.a(0.5f)); p.setShadowLayer(dp(12f), 0f, -dp(6f), Color.BLACK.a(0.6f)); c.drawPath(bp, p); p.clearShadowLayer()
        c.save(); c.clipPath(bp)
        // its flat top: the lid's own metal, brushed along its length (as the lid is, upright)
        val bb = RectF(0f, 0f, L, D)
        // the same along its whole length, end for end (6 Dec 2026: one end looked fuller than the other)
        shade(LinearGradient(0f, 0f, 0f, D, intArrayOf(lerpColor(F.lid[0], Color.WHITE, 0.06f), F.lid[0], F.lid[1]), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP))
        c.drawRect(bb, p); p.shader = null
        if (!F.nero) {
            val bm = brush(max(L, D).toInt() + 2)
            p.alpha = if (F.aniso) 242 else 190
            c.drawBitmap(bm, Rect(0, 0, L.toInt() + 1, D.toInt() + 1), bb, p); p.alpha = 255
        }
        // the shoulder rising out of the lid: lit along its crest, turning into shade where it meets the lid
        shade(LinearGradient(0f, 0f, 0f, sh * 1.4f, intArrayOf(Color.BLACK.a(0.28f), Color.WHITE.a(0.2f), Color.WHITE.a(0.04f), 0), floatArrayOf(0f, 0.3f, 0.65f, 1f), Shader.TileMode.CLAMP))
        c.drawRect(bb, p)
        if (F.nero) {
            // Nero: the shoulder's light is all there is of it, gone before the ends and before the lid's edge, so
            // the bridge rises out of the black and runs off into it
            shade(LinearGradient(0f, 0f, L, 0f, intArrayOf(Color.BLACK, 0, 0, Color.BLACK), floatArrayOf(0f, e / L * 1.3f, 1 - e / L * 1.3f, 1f), Shader.TileMode.CLAMP)); c.drawRect(bb, p)
            p.shader = null; c.restore()
            val crest = Path().apply { moveTo(0f, D); cubicTo(0f, D * 0.35f, e * 0.25f, 0f, e, 0f); lineTo(L - e, 0f); cubicTo(L - e * 0.25f, 0f, L, D * 0.35f, L, D) }
            s.color = Color.BLACK; s.strokeWidth = dp(1f); s.shader = LinearGradient(0f, 0f, 0f, D * 0.8f, intArrayOf(Color.WHITE.a(0.62f), Color.WHITE.a(0.3f), 0), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(crest, s); s.shader = null
            c.restore()
        } else {
        // the ends, sweeping down: shaded as they turn away
        shade(LinearGradient(0f, 0f, e, 0f, intArrayOf(Color.BLACK.a(0.34f), Color.WHITE.a(0.12f), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)); c.drawRect(0f, 0f, e, D, p)
        shade(LinearGradient(L, 0f, L - e, 0f, intArrayOf(Color.BLACK.a(0.34f), Color.WHITE.a(0.12f), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)); c.drawRect(L - e, 0f, L, D, p)
        // the lid's edge catching the light where the bridge runs off it
        shade(LinearGradient(0f, D - dp(3f), 0f, D, intArrayOf(0, Color.WHITE.a(0.35f)), null, Shader.TileMode.CLAMP)); c.drawRect(0f, D - dp(3f), L, D, p)
        p.shader = null
        c.restore()
        // the crisp crease along the crest and round the ends
        s.strokeWidth = dp(1.1f); s.color = Color.WHITE.a(0.4f)
        val crest = Path().apply { moveTo(0f, D); cubicTo(0f, D * 0.35f, e * 0.25f, 0f, e, 0f); lineTo(L - e, 0f); cubicTo(L - e * 0.25f, 0f, L, D * 0.35f, L, D) }
        c.save(); c.translate(0f, dp(1f)); c.drawPath(crest, s); c.restore()
        s.strokeWidth = dp(0.9f); s.color = Color.BLACK.a(0.4f); c.drawPath(crest, s)
        c.restore()
        }
        // NASTRO, stamped: big, bold, widely spaced, centred on the flat; in a frame of its own so that along
        // the top it reads the right way round
        c.save()
        val cyT: Float
        // down the right edge the name reads down the face, as a book's spine does, so that with the phone
        // on its side, the bridge along the top, it reads across the right way up
        if (top) { c.translate(B.left, B.top) } else { c.translate(B.right, B.top); c.rotate(90f) }
        cyT = D * 0.44f
        val fs0 = D * 0.56f
        t.typeface = mark; t.textAlign = Paint.Align.CENTER; t.shader = null; t.letterSpacing = 0.16f; t.textSize = fs0
        // Italiana is a fine-lined face: stamped, it is given a little more body, as a die's edge thickens a letter
        t.style = Paint.Style.FILL_AND_STROKE; t.strokeWidth = fs0 * 0.022f
        val maxW = (L - e * 2) * 0.86f
        val tw0 = t.measureText("NASTRO"); if (tw0 > maxW) t.textSize = fs0 * maxW / tw0
        // spaced out as WALKMAN is, the name spanning over half the bridge's length
        run { var ls = 0.16f; while (ls < 0.6f && t.measureText("NASTRO") < L * 0.56f) { ls += 0.02f; t.letterSpacing = ls } }
        val fs = t.textSize; val tw = t.measureText("NASTRO")
        // 8 Dec 2026, Mechack: the name read skewed to the left. It was: a 6 Dec nudge set it 3.5% of the bridge's
        // length towards its upper end (57 px on the Fold's cover, measured). It is centred on the bridge now, by
        // the ink of its letters rather than the text's box, since letter spacing leaves air after the O that
        // would otherwise count, and the N's and O's own side bearings differ
        val by = cyT + fs * 0.36f
        val inkB = RectF(); run { val ip = Path(); t.getTextPath("NASTRO", 0, 6, L / 2, by, ip); ip.computeBounds(inkB, true) }
        val bx = L / 2 + (L / 2 - inkB.centerX())
        // the stamping stands proud: its shadow on the outer side, its lit edge on the shoulder's side
        t.color = Color.BLACK.a(0.55f); c.drawText("NASTRO", bx, by + dp(2.2f), t)
        t.color = Color.WHITE.a(0.8f); c.drawText("NASTRO", bx, by - dp(1.1f), t)
        t.shader = LinearGradient(0f, by - fs * 0.75f, 0f, by, intArrayOf(0xFFF5F6F7.toInt(), 0xFFBFC4C9.toInt(), 0xFFE6E9EC.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawText("NASTRO", bx, by, t); t.shader = null
        // the fine lines of the stamping, across the letters on the slant
        val tp = Path(); t.getTextPath("NASTRO", 0, 6, bx, by, tp)
        c.save(); c.clipPath(tp)
        s.strokeWidth = max(dp(0.6f), fs * 0.012f); s.color = Color.BLACK.a(0.14f)
        val stp = max(dp(2f), fs * 0.05f)
        var lx = bx - tw / 2 - fs; while (lx < bx + tw / 2 + fs) { c.drawLine(lx, by + dp(2f), lx + fs, by - fs, s); lx += stp }
        c.restore()
        t.letterSpacing = 0f; t.textAlign = Paint.Align.LEFT; t.style = Paint.Style.FILL; t.strokeWidth = 0f
        c.restore()
    }

    private fun nameBar(c: Canvas, P: RectF, fw: Float, F: Finish, vertical: Boolean = true) {
        // 5 Dec 2026 (night), Mechack, the WM-J501 again: not a badge laid on the lid but the lid's own metal
        // pressed up into a bridge. Its top face is the lid's brushed metal, the same tone, flat; its front
        // face drops to the lid below, a darker band; a crisp lit crease runs along its top edge; its shadow
        // falls on the lid. The name is stamped into it big and bold, bright metal with fine stamping lines.
        val rad = P.height() * 0.42f
        val wall = P.height() * 0.16f
        val dx = -Light.x * dp(1.5f)
        // the shadow it throws on the lid
        r.set(P.left, P.top + wall, P.right, P.bottom + wall)
        fill(Color.BLACK.a(0.5f)); p.setShadowLayer(dp(10f), dx, dp(5f), Color.BLACK.a(0.55f)); c.drawRoundRect(r, rad, rad, p); p.clearShadowLayer()
        // its front face: the pressing's depth, the lid's metal turned away from the light
        metal(c, r, rad, intArrayOf(lerpColor(F.lid[1], Color.BLACK, 0.3f), lerpColor(F.lid[1], Color.BLACK, 0.45f), lerpColor(F.lid[1], Color.BLACK, 0.55f)), vertical, false, F.aniso)
        // its top face: the lid's own brushed metal
        metal(c, P, rad, intArrayOf(F.lid[0], F.lid[1], lerpColor(F.lid[1], F.lid[0], 0.5f)), vertical, F.lacquer, F.aniso)
        // the crease along its top edge, lit, and the softer turn into the front face
        s.strokeWidth = dp(1.1f); s.color = Color.WHITE.a(0.6f)
        r.set(P.left + dp(0.6f), P.top + dp(0.6f), P.right - dp(0.6f), P.bottom - dp(0.6f))
        c.save(); c.clipRect(P.left, P.top, P.right, P.centerY()); c.drawRoundRect(r, rad, rad, s); c.restore()
        s.strokeWidth = dp(0.9f); s.color = Color.BLACK.a(0.35f)
        c.save(); c.clipRect(P.left, P.centerY(), P.right, P.bottom + dp(1f)); c.drawRoundRect(P, rad, rad, s); c.restore()
        // the name, stamped: a shadow below each letter, a lit edge above, bright metal, fine stamping lines
        t.typeface = printS; t.textSize = fw; t.textAlign = Paint.Align.CENTER; t.shader = null; t.clearShadowLayer()
        t.letterSpacing = 0.16f
        val tw = t.measureText("NASTRO")
        if (tw > P.width() * 0.84f) { t.textSize = fw * P.width() * 0.84f / tw }
        val fs = t.textSize
        val bx = P.centerX(); val by = P.centerY() + fs * 0.36f
        t.color = Color.BLACK.a(0.5f); c.drawText("NASTRO", bx + dp(0.6f), by + dp(1.8f), t)
        t.color = Color.WHITE.a(0.85f); c.drawText("NASTRO", bx, by - dp(1f), t)
        t.color = Color.BLACK
        t.shader = LinearGradient(0f, by - fs * 0.75f, 0f, by, intArrayOf(0xFFF4F5F6.toInt(), 0xFFB9BEC3.toInt(), 0xFFE3E6E9.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawText("NASTRO", bx, by, t); t.shader = null
        val tp = Path(); t.getTextPath("NASTRO", 0, 6, bx, by, tp)
        c.save(); c.clipPath(tp)
        s.strokeWidth = dp(0.6f); s.color = Color.BLACK.a(0.13f)
        var ly = by - fs; while (ly < by + dp(2f)) { c.drawLine(bx - tw, ly, bx + tw, ly, s); ly += max(dp(1.8f), fs * 0.045f) }
        c.restore()
        t.letterSpacing = 0f; t.textAlign = Paint.Align.LEFT
    }

    // ---- Fanale (28 Nov 2026) ------------------------------------------------------------------------
    // Mechack chose it from five concepts that pushed the mandate. The Alfa rear lamp, a ring of beads
    // with a beaded bar running inboard, is play's bead ring running on into a bar of light up the lid's
    // hinge edge. The bar is the side, bottom to top: lit beads are what has played, one bright head
    // where the tape is now, unlit beads holding an ember. A bead is left out wherever a track changes,
    // so the music sensor's gaps can be seen, and beads past the end of the music (the blank tail) are
    // dark. It is the counter the readout took with it, returned as light.
    private fun fanale(c: Canvas, G: PlayerGeom, B: RectF, detail: Float, live: Live) {
        val tape = Deck.tape
        val upright = B.height() >= B.width()
        val th = min(B.width(), B.height())
        val rad = th / 2
        if (!G.joined) {
            fill(0xFF0B0C0D.toInt()); c.drawRoundRect(B, rad, rad, p)
            s.strokeWidth = dp(0.8f); s.color = Color.WHITE.a(0.10f); r.set(B.left + dp(0.4f), B.top + dp(0.4f), B.right - dp(0.4f), B.bottom - dp(0.4f)); c.drawRoundRect(r, rad, rad, s)
        }
        val br = th * 0.13f
        val Bd = G.beads ?: B
        // upright the bar fills from the foot up; lying along the window's foot, from left to right
        val top = if (upright) Bd.top + rad else Bd.left + rad; val bot = if (upright) Bd.bottom - rad else Bd.right - rad
        val n = max(12, ((bot - top) / (th * 0.55f)).toInt())
        val step = (bot - top) / (n - 1)
        val frac = if (tape != null) Deck.sideFrac().toFloat() else 0f
        val marks = if (tape != null) Deck.trackMarks() else emptyList()
        val end = if (tape != null) Deck.musicEnd().toFloat() else 1f
        val m = Deck.mode
        val moving = !Deck.held && (m == Deck.Mode.PLAY || m == Deck.Mode.AMS || m == Deck.Mode.FF || m == Deck.Mode.REW) || Deck.dragging
        val headI = (frac * (n - 1)).let { kotlin.math.round(it).toInt() }.coerceIn(0, n - 1)
        val glow = 0.55f + 0.45f * live.dark
        for (i in 0 until n) {
            val f = i / (n - 1f)
            if (marks.any { kotlin.math.abs(it - f) < 0.5f / (n - 1) }) continue
            val cy = if (upright) bot - i * step else B.centerY(); val cx = if (upright) B.centerX() else top + i * step
            val blank = f > end + 0.5f / (n - 1)
            when {
                i == headI -> {
                    p.shader = RadialGradient(cx, cy, br * 6, (0xFFFFAD33.toInt()).a(if (moving) 0.6f * glow else 0.3f * glow), 0, Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, br * 6, p); p.shader = null
                    fill(0xFFFFF3DC.toInt()); c.drawCircle(cx, cy, br * 1.25f, p)
                }
                i < headI -> {
                    p.shader = RadialGradient(cx, cy, br * 3, (0xFFFFA028.toInt()).a(0.32f * glow), 0, Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, br * 3, p); p.shader = null
                    fill(0xFFFFAD33.toInt()); c.drawCircle(cx, cy, br, p)
                }
                blank -> { fill(0xFF1C1A17.toInt()); c.drawCircle(cx, cy, br * 0.85f, p) }
                else -> { fill(0xFF4A3012.toInt()); c.drawCircle(cx, cy, br, p) }
            }
        }
        // the lamps at its ends: Mega Bass and Auto Rev
        for (T in G.legends) lampKey(c, T, if (T.id == "megaBass") Deck.megaBass else Deck.autoRev,
            live.proximity[T.id] ?: 0f, if (T.id == "autoRev") live.sideEnd else 0f, detail, live, G.joined)
        // 4 Dec 2026 (late), Mechack: the beaded trail from the bar's foot to play's ring cut across rewind.
        // It has gone: the bar ends at its Auto Rev lamp, and play keeps its own ring.
    }

    /**
     * A switch as a lamp in Fanale's housing (4 Dec 2026): a lens of smoked glass moulded with fine optic
     * ribs, its legend printed on the reflector behind, reading down the bar as the wordmark does. Off, the
     * legend holds an ember, as the unlit beads do. On, the lamp lights warm white through the ribs. A
     * finger nearing brightens it; Auto Rev's lamp pulses in a side's last seconds. Both keys are drawn by
     * this one function, so they always behave alike.
     */
    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        fun ch(sh: Int) = (((a shr sh) and 0xFF) + (((b shr sh) and 0xFF) - ((a shr sh) and 0xFF)) * u).toInt() shl sh
        return ch(24) or ch(16) or ch(8) or ch(0)
    }

    /**
     * The lid's chamfer (4 Dec 2026, from the HTC 10): a wide bevel cut round the brushed face and polished
     * bright, as a diamond-cut edge is. It is lit from the upper left, so its top and hinge sides shine and
     * the far sides fall darker; the light follows the hand as the phone tilts, and a glint runs along it.
     * Where it meets the face, a crisp bright cut line, the face's edge just inside it.
     */
    private fun chamferEdge(c: Canvas, Ld: RectF, lr: Float, cw: Float, F: Finish) {
        if (F.nero) { neroEdge(c, Ld, lr, cw); return }
        val In = RectF(Ld.left + cw, Ld.top + cw, Ld.right - cw, Ld.bottom - cw)
        val ir = max(lr - cw, lr * 0.35f)
        c.save()
        path.reset(); path.fillType = Path.FillType.EVEN_ODD
        path.addRoundRect(Ld, lr, lr, Path.Direction.CW); path.addRoundRect(In, ir, ir, Path.Direction.CW)
        c.clipPath(path); path.fillType = Path.FillType.WINDING
        val base = F.lid[0]
        // 5 Dec 2026: tinted to the finish. On the light finishes (silver, blue) a near-white edge read heavy,
        // so the lighter the metal, the less the polish is lifted towards white
        val lum = (0.299f * Color.red(base) + 0.587f * Color.green(base) + 0.114f * Color.blue(base)) / 255f
        val lift = if (lum > 0.55f) 0.2f else 0.42f
        val hi = lerpColor(base, Color.WHITE, lift); val mid = lerpColor(base, Color.WHITE, lift * 0.35f); val lo = lerpColor(F.lid[1], Color.BLACK, 0.25f)
        val lx = Light.x * 0.25f; val ly = Light.y * 0.25f
        shade(LinearGradient(Ld.left + Ld.width() * lx, Ld.top + Ld.height() * ly, Ld.right, Ld.bottom,
            intArrayOf(hi, mid, lo, mid), floatArrayOf(0f, 0.3f, 0.75f, 1f), Shader.TileMode.CLAMP))
        c.drawRect(Ld, p); p.shader = null
        // across the bevel: brighter towards the cut, as a polished facet reflects
        s.strokeWidth = cw * 0.45f; s.color = Color.WHITE.a(0.18f)
        r.set(In.left - cw * 0.22f, In.top - cw * 0.22f, In.right + cw * 0.22f, In.bottom + cw * 0.22f)
        c.drawRoundRect(r, ir + cw * 0.22f, ir + cw * 0.22f, s)
        // a glint along the top edge, following the tilt
        val gx = Ld.left + Ld.width() * (0.3f + 0.4f * Light.x.coerceIn(-1f, 1f))
        shade(RadialGradient(gx, Ld.top + cw * 0.5f, cw * 5f, Color.WHITE.a(0.75f), 0, Shader.TileMode.CLAMP))
        c.drawCircle(gx, Ld.top + cw * 0.5f, cw * 5f, p); p.shader = null
        c.restore()
        // the cut: a bright line, the face's edge a shade darker inside it
        s.strokeWidth = dp(0.9f); s.color = Color.WHITE.a(if (lum > 0.55f) 0.45f else 0.7f); c.drawRoundRect(In, ir, ir, s)
        s.strokeWidth = dp(0.7f); s.color = Color.BLACK.a(0.22f)
        r.set(In.left + dp(1.2f), In.top + dp(1.2f), In.right - dp(1.2f), In.bottom - dp(1.2f)); c.drawRoundRect(r, ir, ir, s)
    }

    /** A shader drawn at full strength: the paint's own alpha would otherwise dim it. */
    private fun shade(sh: Shader) { p.color = Color.BLACK; p.shader = sh }

    private fun lampKey(c: Canvas, T: Legend, on: Boolean, prox: Float, wakeEnd: Float, detail: Float, live: Live, glass: Boolean = false) {
        // 4 Dec 2026 (late), Mechack: Auto Rev was hard to see. The cause was a fault, not the design: the
        // lamp's glass and glow were drawn with whatever opacity the paint held from the last thing drawn,
        // so Auto Rev (drawn after the beads) came out nearly clear and Mega Bass didn't. Every gradient here
        // is now drawn at full strength. The legends are lit as the transport keys' symbols are: in daylight
        // a crisp cream, deeper in sun; after dark lit from behind in the keys' warm-white core and halo.
        val R = RectF(T.x, T.y, T.x + T.w, T.y + T.h)
        val upright = R.height() >= R.width()
        val bw = min(R.width(), R.height()); val ins = bw * 0.14f
        val Ln = RectF(R.left + ins, R.top + ins, R.right - ins, R.bottom - ins)
        val lr = min(Ln.width(), Ln.height()) / 2
        val pulse = if (wakeEnd > 0.01f) (0.5f + 0.5f * sin(android.os.SystemClock.uptimeMillis() / 700.0 * 2 * PI).toFloat()) * wakeEnd else 0f
        val light = max(if (on) 1f else 0f, max(prox * 0.45f, pulse * 0.8f))
        c.saveLayerAlpha(R.left - bw, R.top - bw, R.right + bw, R.bottom + bw, (max(0.25f, detail) * 255).toInt())
        // the glow it throws on the housing round it
        if (light > 0.01f) {
            shade(RadialGradient(R.centerX(), R.centerY(), R.height() * 0.75f, 0xFFFFC870.toInt().a(0.35f * light), 0, Shader.TileMode.CLAMP))
            c.drawRoundRect(R, bw / 2, bw / 2, p); p.shader = null
        }
        // the lens: dark smoked glass, lit warm from within when on (behind the window's glass, the pane is its lens)
        if (!glass) {
            shade(LinearGradient(Ln.left, 0f, Ln.right, 0f, intArrayOf(0xFF1E1913.toInt(), 0xFF2A2117.toInt(), 0xFF17130F.toInt()), null, Shader.TileMode.CLAMP))
            c.drawRoundRect(Ln, lr, lr, p); p.shader = null
        }
        if (light > 0.01f) {
            shade(RadialGradient(Ln.centerX(), Ln.centerY(), Ln.height() * 0.62f, intArrayOf(0xFFFFF1D6.toInt().a(0.95f * light), 0xFFFFB648.toInt().a(0.7f * light), 0xFFFF9A20.toInt().a(0.35f * light)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP))
            c.drawRoundRect(Ln, lr, lr, p); p.shader = null
        }
        // the legend, reading down the bar
        val fs = bw * 0.5f
        t.typeface = printS; t.letterSpacing = 0.14f; t.textSize = 48f
        val tw = t.measureText(T.text) * fs / 48f; t.letterSpacing = 0f
        val long = max(Ln.width(), Ln.height())
        val f2 = if (tw > long * 0.84f) fs * long * 0.84f / tw else fs
        c.save()
        if (upright) { c.translate(Ln.centerX() - f2 * 0.36f, Ln.centerY()); c.rotate(90f) } else c.translate(Ln.centerX(), Ln.centerY() + f2 * 0.36f)
        if (on) {
            // lit: the legend stands dark on the glowing lens
            print(c, T.text, 0f, 0f, f2, 0xFF2A1A08.toInt(), true, Paint.Align.CENTER, f2 * 0.14f)
        } else {
            val glow = live.dark
            val day = lerpColor(0xFFEDE3CF.toInt(), 0xFFFFFFFF.toInt(), live.bright)
            val ink = lerpColor(lerpColor(day, GLOW_CORE, glow), 0xFFFFF6E6.toInt(), prox)
            print(c, T.text, 0f, 0f, f2, ink, true, Paint.Align.CENTER, f2 * 0.14f,
                halo = if (glow > 0.01f) GLOW.a(0.9f * glow) else 0, haloR = f2 * 0.5f)
        }
        c.restore()
        if (glass) {
            // behind the window's glass: only a fine printed outline marks the key
            s.strokeWidth = dp(0.7f); s.color = Color.WHITE.a(0.12f + 0.2f * light); c.drawRoundRect(Ln, lr, lr, s)
            c.restore(); return
        }
        // optic ribs moulded across the lens, catching the light
        c.save(); path.reset(); path.addRoundRect(Ln, lr, lr, Path.Direction.CW); c.clipPath(path)
        val step = max(dp(2.2f), bw * 0.09f)
        var yy = Ln.top + step / 2
        while (yy < Ln.bottom) {
            fill(Color.WHITE.a(0.04f + 0.1f * light)); c.drawRect(Ln.left, yy, Ln.right, yy + dp(0.6f), p)
            yy += step
        }
        // the glass's own highlight down its lit side
        shade(LinearGradient(Ln.left, 0f, Ln.right, 0f, intArrayOf(Color.WHITE.a(0.2f), 0, 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP))
        c.drawRect(Ln, p); p.shader = null
        c.restore()
        s.strokeWidth = dp(0.8f); s.color = Color.WHITE.a(0.22f); c.drawRoundRect(Ln, lr, lr, s)
        c.restore()
    }

    private fun lens(c: Canvas, G: PlayerGeom, detail: Float, live: Live) {
        val lifting = live.lifting
        val L = G.lens ?: return
        val rad = if (G.lensR > 0f) G.lensR else min(L.width(), L.height()) / 2
        if (G.chamfer > 0f) {
            // 5 Dec 2026 (later), Mechack: the window as sleek as integrity allows. It is cut through the lid
            // with the lid's own polished bevel, tinted to the finish and lit as the lid's chamfer is, so
            // window and lid share one edge: one fluid line, as an Alfa's light signatures are cut into its body
            val Fn = finish()
            val bv = G.chamfer * 0.6f
            val base = Fn.lid[0]
            val lum = (0.299f * Color.red(base) + 0.587f * Color.green(base) + 0.114f * Color.blue(base)) / 255f
            val lift = if (lum > 0.55f) 0.2f else 0.42f
            r.set(L.left - bv, L.top - bv, L.right + bv, L.bottom + bv)
            shade(LinearGradient(r.left + r.width() * Light.x * 0.25f, r.top + r.height() * Light.y * 0.1f, r.right, r.bottom,
                intArrayOf(lerpColor(base, Color.WHITE, lift), lerpColor(base, Color.WHITE, lift * 0.35f), lerpColor(Fn.lid[1], Color.BLACK, 0.3f)), null, Shader.TileMode.CLAMP))
            c.drawRoundRect(r, rad + bv, rad + bv, p); p.shader = null
            s.strokeWidth = dp(0.8f); s.color = Color.WHITE.a(if (lum > 0.55f) 0.4f else 0.6f)
            if (Fn.nero) { s.color = Color.BLACK; s.shader = LinearGradient(r.left, r.top, r.right, r.bottom, Color.WHITE.a(0.75f), Color.WHITE.a(0.26f), Shader.TileMode.CLAMP) }
            c.drawRoundRect(r, rad + bv, rad + bv, s); s.shader = null
        } else {
            r.set(L.left - dp(2f), L.top - dp(2f), L.right + dp(2f), L.bottom + dp(2f))
            shade(LinearGradient(L.left, L.top, L.right, L.bottom, intArrayOf(0xFFF4F6F8.toInt(), 0xFF8B939C.toInt(), 0xFFD9DEE3.toInt()), null, Shader.TileMode.CLAMP))
            c.drawRoundRect(r, rad + dp(2f), rad + dp(2f), p); p.shader = null
        }
        // 14 Nov 2026, Mechack: one tape, seen two ways. Behind the window is the open compartment exactly as
        // unfolding shows it: the same floor, the tape on the same spindles, through clear glass
        p.shader = LinearGradient(L.left, L.top, L.right, L.bottom, 0xFF3A424B.toInt(), 0xFF1D2329.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(L, rad, rad, p); p.shader = null
        c.save(); path.reset(); path.addRoundRect(L, rad, rad, Path.Direction.CW); c.clipPath(path)
        val tape = Deck.tape
        if (tape != null && !lifting) {
            c.save(); c.translate(G.tx, G.ty)
            val fl = if (Deck.flipping) cos(Deck.flip * PI).toFloat() else 1f
            c.rotate(G.rot); c.scale(G.k, G.k * max(0.02f, kotlin.math.abs(fl)))
            val facing = if (Deck.flipping && Deck.flip > 0.5f) (if (Deck.facing == 'A') 'B' else 'A') else Deck.facing
            turn = G.rot; cassette(c, tape, true, detail, facing, spindle = true, shadow = 5f); turn = 0f
            c.restore()
        } else if (tape == null) {
            c.save(); c.translate(G.tx, G.ty); c.rotate(G.rot); c.scale(G.k, G.k); bareSpindles(c); c.restore()
        }
        // 5 Dec 2026 (evening), Mechack, from the Kenwood CP-D7: smoked glass. The spindles and the hubs show
        // through it dimly, bronze-dark, as through a car's tinted glass
        fill(0xFF0B0907.toInt().a(0.74f)); c.drawRect(L, p)
        G.bar?.let { B -> if (G.joined) {
            // the lights' lane: the glass's black print on its hinge side, Fanale's beads and its two lamps
            // lit behind it, so tape and light read as one window
            fill(0xFF070708.toInt().a(0.94f))
            if (B.height() >= B.width()) {
                c.drawRect(L.left, L.top, B.right, L.bottom, p)
                s.strokeWidth = dp(0.7f); s.color = Color.WHITE.a(0.07f); c.drawLine(B.right, L.top, B.right, L.bottom, s)
            } else {
                c.drawRect(L.left, B.top, L.right, L.bottom, p)
                s.strokeWidth = dp(0.7f); s.color = Color.WHITE.a(0.07f); c.drawLine(L.left, B.top, L.right, B.top, s)
            }
            fanale(c, G, B, detail, live)
        } }
        // the glass's glare slides as the phone tilts
        val gd = (if (G.wide) Light.y else Light.x) * 0.2f
        p.shader = if (G.wide) LinearGradient(0f, L.top, 0f, L.bottom, intArrayOf(0, Color.WHITE.a(0.2f), 0), floatArrayOf(0f, 0.22f + gd, 0.34f + gd), Shader.TileMode.CLAMP)
            else LinearGradient(L.left, 0f, L.right, 0f, intArrayOf(0, Color.WHITE.a(0.2f), 0), floatArrayOf(0f, 0.22f + gd, 0.34f + gd), Shader.TileMode.CLAMP)
        c.drawRect(L, p)
        p.shader = RadialGradient(L.centerX(), L.centerY(), max(L.width(), L.height()) * 0.6f, intArrayOf(0, Color.BLACK.a(0.22f)), floatArrayOf(0.3f, 1f), Shader.TileMode.CLAMP); c.drawRect(L, p)
        p.shader = null
        c.restore()
    }

    // ---- the J-card (27 Nov 2026) -----------------------------------------------------------------
    // Mechack: what's playing, without the readout. The window shows the tape's own label; hold the
    // window and the J-card slides up over the glass, the side's tracks written out in biro as anyone
    // dubbing a tape wrote them, a pencil tick by the one playing. Let go and it slides away.
    private val CARD = 0xFFF3EEE2.toInt()
    private val PENCIL = 0xFF5B5E63.toInt()

    private fun jCard(c: Canvas, L: RectF, tape: Tape, prog: Float) {
        val e = prog * prog * (3 - 2 * prog)
        val inset = L.width() * 0.035f
        val cardR = RectF(L.left + inset, L.top + inset, L.right - inset, L.bottom - inset)
        val dy = (1 - e) * (cardR.height() + inset * 2)
        c.save(); c.translate(0f, dy)
        // the card, a soft shadow above its leading edge
        fill(CARD); p.setShadowLayer(dp(8f), 0f, -dp(2f), Color.BLACK.a(0.45f))
        val cr = dp(3f)
        c.drawRoundRect(cardR, cr, cr, p); p.clearShadowLayer()
        // its spine across the top, in the album's colour; the cover in its corner when there is one
        val spineH = cardR.height() * 0.13f
        val spine = RectF(cardR.left, cardR.top, cardR.right, cardR.top + spineH)
        c.save(); path.reset(); path.addRoundRect(cardR, cr, cr, Path.Direction.CW); c.clipPath(path)
        fill(tape.card); c.drawRect(spine, p)
        val art = tape.art
        if (art != null && !tape.mix) {
            val a = spineH - dp(6f)
            r.set(spine.right - dp(3f) - a, spine.top + dp(3f), spine.right - dp(3f), spine.top + dp(3f) + a)
            c.drawBitmap(art, null, r, p)
        }
        // the fold line under the spine
        fill(Color.BLACK.a(0.12f)); c.drawRect(cardR.left, spine.bottom, cardR.right, spine.bottom + dp(1f), p)
        c.restore()
        val padX = cardR.width() * 0.07f
        val textR = spine.right - padX - (if (art != null && !tape.mix) spineH else 0f)
        // the album, or the mixtape's name, written along the spine
        val head = if (tape.mix) tape.album else tape.label
        fitWrite(c, head, spine.left + padX, spine.bottom - spineH * 0.3f, spineH * 0.5f, textR - spine.left - padX, Color.WHITE)

        val now = Deck.current()
        val side = Deck.sideLetter
        val tracks = if (side == 'A') tape.a else tape.b
        val top = spine.bottom + cardR.height() * 0.035f
        // SIDE A, printed, then the tracks; the size shrinks for a long side but never below easy reading
        val sideH = dp(13f)
        print(c, "SIDE $side", cardR.left + padX, top + sideH, sideH, Color.BLACK.a(0.55f), true, Paint.Align.LEFT, sideH * 0.3f)
        s.strokeWidth = dp(0.7f); s.color = Color.BLACK.a(0.14f)
        val listTop = top + sideH * 1.7f
        val avail = cardR.bottom - cardR.height() * 0.03f - listTop
        val n = max(1, tracks.size)
        var lineH = min(dp(30f), avail / n)
        val minLine = dp(17f)
        var shown = tracks.size
        if (lineH < minLine) { lineH = minLine; shown = max(1, (avail / lineH).toInt()) }
        // with more tracks than lines, the list starts so the one playing is in view
        val first = if (shown < tracks.size) (now.index - shown / 3).coerceIn(0, tracks.size - shown) else 0
        val numX = cardR.left + padX + lineH * 0.55f
        for (i in first until first + shown) {
            val tr = tracks.getOrNull(i) ?: break
            val base = listTop + (i - first + 0.78f) * lineH
            c.drawLine(cardR.left + padX, base + lineH * 0.16f, cardR.right - padX, base + lineH * 0.16f, s)
            val playing = i == now.index && tracks.isNotEmpty()
            if (playing) tick(c, cardR.left + padX * 0.55f, base - lineH * 0.22f, lineH * 0.42f)
            handwrite(c, "${i + 1}.", numX, base, lineH * 0.72f, lineH * 1.2f, INK.a(if (playing) 1f else 0.8f), Paint.Align.RIGHT)
            fitWrite(c, tr.title, numX + lineH * 0.25f, base, lineH * 0.72f, cardR.right - padX - (numX + lineH * 0.25f), INK.a(if (playing) 1f else 0.8f))
        }
        c.restore()
    }

    /** A pencil tick, its foot at ([x], [y]) roughly, [size] tall. */
    private fun tick(c: Canvas, x: Float, y: Float, size: Float, minW: Float = dp(1.4f)) {
        path.reset()
        path.moveTo(x - size * 0.45f, y + size * 0.05f)
        path.quadTo(x - size * 0.25f, y + size * 0.25f, x - size * 0.1f, y + size * 0.5f)
        path.quadTo(x + size * 0.15f, y - size * 0.1f, x + size * 0.6f, y - size * 0.55f)
        s.strokeWidth = max(minW, size * 0.13f); s.color = PENCIL; s.strokeCap = Paint.Cap.ROUND; s.strokeJoin = Paint.Join.ROUND
        c.drawPath(path, s)
        s.strokeCap = Paint.Cap.BUTT; s.strokeJoin = Paint.Join.MITER
        s.strokeWidth = dp(0.7f); s.color = Color.BLACK.a(0.14f)
    }

    /** Handwriting held to [maxW]: squeezed a little if need be, then cut short, never crushed. */
    private fun fitWrite(c: Canvas, text: String, x: Float, y: Float, size: Float, maxW: Float, color: Int) {
        t.typeface = hand; t.textSize = size; t.letterSpacing = 0f
        var str = text
        if (t.measureText(str) > maxW * 1.25f) {
            while (str.length > 1 && t.measureText("$str…") > maxW * 1.25f) str = str.dropLast(1)
            str = str.trimEnd() + "…"
        }
        handwrite(c, str, x, y, size, maxW, color)
    }

    /** A knurled wheel standing proud of the body edge; its ribs move with the volume. */
    /**
     * The volume wheel (6 Dec 2026), Mechack: flat and cheap. Now a machined wheel as on Luxman's and the
     * best Walkmen: a satin champagne-aluminium drum, diamond-knurled for the thumb, the knurl rolling
     * with the volume; polished bevels at its two faces, a bright line along the drum's crown and its
     * curve darkening away from it, a glint that moves with the tilt, a dark slot where it leaves the body.
     */
    private fun wheel(c: Canvas, Wl: RectF, volume: Float, nero: Boolean = false) {
        val rad = Wl.width() * 0.3f
        // its slot in the body
        fill(Color.BLACK); r.set(Wl.left - dp(1.5f), Wl.top - dp(2f), Wl.right, Wl.bottom + dp(2f)); c.drawRoundRect(r, rad, rad, p)
        c.save(); path.reset(); path.addRoundRect(Wl, rad, rad, Path.Direction.CW); c.clipPath(path)
        // the drum: satin champagne aluminium, lit along its crown
        p.shader = LinearGradient(Wl.left, 0f, Wl.right, 0f,
            // in Nero, the same drum in black chrome: a bright crown, its sides gone into the black
            if (nero) intArrayOf(0xFF050506.toInt(), 0xFF3C3F43.toInt(), 0xFFB4B8BD.toInt(), 0xFF4A4D52.toInt(), Color.BLACK)
            else intArrayOf(0xFF3A3631.toInt(), 0xFF9C9284.toInt(), 0xFFEDE5D6.toInt(), 0xFFB9AE9C.toInt(), 0xFF4A443C.toInt()),
            floatArrayOf(0f, 0.25f, 0.5f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(Wl, p); p.shader = null
        // the knurl: two sets of fine ridges crossing, closing up towards the ends as the drum turns away
        val n = 34
        val off = (volume * 3.2f) % 1f
        s.strokeWidth = max(dp(0.7f), Wl.height() / n * 0.32f)
        fun yAt(t: Float): Float = Wl.top + Wl.height() * (0.5f - 0.5f * cos(t.coerceIn(0f, 1f) * PI).toFloat())
        for (dir in intArrayOf(1, -1)) {
            for (i in -1..n + 1) {
                val tt = (i + off) / n
                val ya = yAt(tt); val yb = yAt(tt + dir * 0.06f)
                s.color = Color.BLACK.a(0.42f); c.drawLine(Wl.left, ya, Wl.right, yb, s)
                s.color = Color.WHITE.a(0.22f); c.drawLine(Wl.left, ya + s.strokeWidth, Wl.right, yb + s.strokeWidth, s)
            }
        }
        // the curve of the drum: light at the middle of its run, darkening to each end
        p.shader = LinearGradient(0f, Wl.top, 0f, Wl.bottom, intArrayOf(Color.BLACK.a(0.75f), 0, 0, Color.BLACK.a(0.75f)), floatArrayOf(0f, 0.32f, 0.68f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(Wl, p); p.shader = null
        // a glint that moves with the tilt
        val gy = Wl.top + Wl.height() * (0.42f + 0.12f * Light.y)
        p.shader = LinearGradient(0f, gy - Wl.height() * 0.08f, 0f, gy + Wl.height() * 0.08f, intArrayOf(0, Color.WHITE.a(0.35f), 0), null, Shader.TileMode.CLAMP)
        c.drawRect(Wl, p); p.shader = null
        c.restore()
        // polished bevels at its two faces, and its edge
        s.strokeWidth = dp(1f); s.color = Color.WHITE.a(0.5f); c.drawLine(Wl.left + rad * 0.5f, Wl.top + dp(0.6f), Wl.right - rad * 0.5f, Wl.top + dp(0.6f), s)
        s.color = Color.BLACK.a(0.6f); c.drawLine(Wl.left + rad * 0.5f, Wl.bottom - dp(0.6f), Wl.right - rad * 0.5f, Wl.bottom - dp(0.6f), s)
        s.strokeWidth = dp(0.8f); s.color = Color.BLACK.a(0.55f); c.drawRoundRect(Wl, rad, rad, s)
    }

    /** The AA's tester, in the cell's millimetres: dots to press, the strip, its scale, the hidden ink. */
    private fun tester(c: Canvas, heat: Float) {
        val lv = Power.level.coerceAtLeast(0f)
        val ink = 0xFF1E1E1E.toInt()
        val h = heat * heat * (3 - 2 * heat)
        // the two dots, printed in gold, and what to do with them
        // 12 Dec 2026, Mechack's mockup: the contacts are domed, embossed through the label, each sitting in a
        // pressed ring with its own catch of light
        for (dx in floatArrayOf(1.6f, 4.6f)) {
            s.strokeWidth = 0.14f; s.color = 0x40000000; c.drawCircle(dx + 0.05f, -0.52f, 1.2f, s)
            s.strokeWidth = 0.1f; s.color = Color.WHITE.a(0.7f); c.drawCircle(dx - 0.05f, -0.68f, 1.2f, s)
            fill(Color.BLACK.a(0.3f)); c.drawCircle(dx + 0.12f, -0.45f, 0.98f, p)
            shade(RadialGradient(dx - 0.35f, -0.95f, 1.4f, intArrayOf(0xFFFFF1C2.toInt(), 0xFFE0BC5C.toInt(), 0xFF8A6A22.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP))
            c.drawCircle(dx, -0.6f, 0.95f, p); p.shader = null
            s.strokeWidth = 0.1f; s.color = 0x66000000; c.drawCircle(dx, -0.6f, 0.95f, s)
            fill(Color.WHITE.a(0.85f)); c.drawCircle(dx - 0.32f, -0.95f, 0.18f, p)
        }
        print(c, "PRESS", 3.1f, 2.6f, 1.35f, ink, true, Paint.Align.CENTER, 0.12f)
        // the strip: black when cold; warmed, it shows the charge from the left
        val x0 = 7f; val x1 = 21.6f; val t0 = -1.9f; val t1 = 0.7f
        fill(0xFF161616.toInt()); r.set(x0, t0, x1, t1); c.drawRoundRect(r, 0.3f, 0.3f, p)
        val reach = x0 + (x1 - x0) * lv * h
        if (reach > x0 + 0.05f) {
            c.save(); c.clipRect(x0, t0, reach, t1)
            p.shader = LinearGradient(x0, 0f, x1, 0f, intArrayOf(0xFFD9442A.toInt(), 0xFFF0C23A.toInt(), 0xFF5DB14C.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            r.set(x0, t0, x1, t1); c.drawRoundRect(r, 0.3f, 0.3f, p); p.shader = null
            // the warm front, soft where the colour is still coming through
            p.shader = LinearGradient(reach - 1.2f, 0f, reach, 0f, 0, 0xFF161616.toInt().a(0.85f), Shader.TileMode.CLAMP)
            c.drawRect(reach - 1.2f, t0, reach, t1, p); p.shader = null
            c.restore()
        }
        // its cells, ten of them, and the strip's glazing: a window set into the label, shadowed under its top edge
        // and glassed over with a bright line along the top
        s.strokeWidth = 0.1f; s.color = 0xCC0E0E0E.toInt()
        for (i in 1 until 10) { val tx = x0 + (x1 - x0) * i / 10f; c.drawLine(tx, t0, tx, t1, s) }
        shade(LinearGradient(0f, t0, 0f, t1, intArrayOf(Color.BLACK.a(0.45f), 0, Color.WHITE.a(0.10f)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP))
        r.set(x0, t0, x1, t1); c.drawRoundRect(r, 0.3f, 0.3f, p); p.shader = null
        shade(LinearGradient(0f, t0, 0f, t0 + (t1 - t0) * 0.45f, Color.WHITE.a(0.28f), 0, Shader.TileMode.CLAMP))
        r.set(x0 + 0.15f, t0 + 0.1f, x1 - 0.15f, t0 + (t1 - t0) * 0.45f); c.drawRoundRect(r, 0.2f, 0.2f, p); p.shader = null
        s.strokeWidth = 0.18f; s.color = 0x66000000; r.set(x0, t0, x1, t1); c.drawRoundRect(r, 0.3f, 0.3f, s)
        s.strokeWidth = 0.1f; s.color = Color.WHITE.a(0.8f); r.set(x0 - 0.12f, t0 - 0.12f, x1 + 0.12f, t1 + 0.12f); c.drawRoundRect(r, 0.4f, 0.4f, s)
        // the scale printed under it
        for (i in 0..4) { val tx = x0 + (x1 - x0) * i / 4f; fill(ink); c.drawRect(tx - 0.06f, t1 + 0.2f, tx + 0.06f, t1 + 0.75f, p) }
        print(c, "REPLACE", x0, 2.75f, 1.3f, 0xFFB0281A.toInt(), true, Paint.Align.LEFT, 0.08f)
        print(c, "GOOD", (x0 + x1) / 2, 2.75f, 1.3f, ink, true, Paint.Align.CENTER, 0.08f)
        print(c, "FULL", x1, 2.75f, 1.3f, ink, true, Paint.Align.RIGHT, 0.08f)
        // above it, cold: what it is; warmed: the play time left, or that it is charging
        print(c, "BATTERY TESTER", x0, -2.75f, 1.45f, ink.a(0.75f * (1 - h)), true, Paint.Align.LEFT, 0.12f)
        if (h > 0.01f) {
            val line = if (Power.charging) "CHARGING · ${kotlin.math.round(lv * 100f).toInt()}%" else Power.playText() ?: ""
            print(c, line, x0, -2.75f, 1.9f, 0xFF3A2A10.toInt().a(h), false, Paint.Align.LEFT, 0.06f)
        }
    }

    /** A touch key's glass (3 Dec 2026): round-ended, round its light bar and legend. Touches use it too. */
    fun legendPad(G: PlayerGeom, T: Legend): RectF {
        // on the folded face upright, the keys are Fanale's lamps: the lamp is the key
        if (G.bar != null) return RectF(T.x, T.y, T.x + T.w, T.y + T.h)
        val fs = max(dp(9f), G.u * 0.032f)
        t.typeface = printS; t.textSize = fs; t.letterSpacing = 0.2f
        val tw = t.measureText(T.text); t.letterSpacing = 0f
        val h = fs * 1.75f
        val cy = T.y - fs * 0.36f
        return RectF(T.x - fs * 0.25f, cy - h / 2, T.x + fs * 1.1f + tw + fs * 0.45f, cy + h / 2)
    }

    private fun strip(c: Canvas, G: PlayerGeom, F0: Finish, detail: Float, live: Live) {
        val Hd = G.hold ?: return
        // on the face, the switches sit on the black body (5 Dec 2026): their print is light
        val F = if (G.lid != null && G.lid?.contains(Hd) != true) onBlack(F0) else F0
        // its door, the battery door's twin (8 Dec 2026)
        G.holdDoor?.let { D -> doorEdge(c, D, doorRadius(G, D), F.nero) }
        // HOLD: a real slide; orange shows in the slot when it is on, as on the real thing
        recess(c, Hd, Hd.height() / 2, 0x99141820.toInt())
        val kw = Hd.width() * 0.44f
        // 3 Dec 2026, Mechack: a hold switch slides. The knob follows the finger along its slot; the
        // orange is painted on the slot's floor and shows as the knob uncovers it
        val kx = Hd.left + Hd.width() * (0.04f + 0.48f * live.holdPos.coerceIn(-0.1f, 1.1f))
        fill(0xFFFF8A1F.toInt()); r.set(Hd.left + Hd.width() * 0.08f, Hd.top + Hd.height() * 0.3f, Hd.left + Hd.width() * 0.48f, Hd.top + Hd.height() * 0.7f); c.drawRoundRect(r, Hd.height() * 0.2f, Hd.height() * 0.2f, p)
        r.set(kx, Hd.top + Hd.height() * 0.08f, kx + kw, Hd.top + Hd.height() * 0.92f)
        p.shader = LinearGradient(0f, Hd.top, 0f, Hd.bottom, F.key[0], F.key[1], Shader.TileMode.CLAMP)
        p.setShadowLayer(dp(2f), 0f, dp(0.6f), 0x66000000); c.drawRoundRect(r, Hd.height() * 0.42f, Hd.height() * 0.42f, p); p.clearShadowLayer(); p.shader = null
        fill(Color.BLACK.a(0.25f)); for (i in 0 until 3) c.drawRect(kx + kw * (0.32f + i * 0.16f), Hd.top + Hd.height() * 0.28f, kx + kw * (0.32f + i * 0.16f) + dp(0.6f), Hd.top + Hd.height() * 0.72f, p)
        val fs = max(dp(9f), G.u * 0.032f)
        val HD = G.holdDoor
        if (HD != null) engrave(c, "HOLD", HD.centerX(), HD.top + HD.height() * 0.86f, fs * 0.82f, F, Paint.Align.CENTER, 0.24f)
        else engrave(c, "HOLD", Hd.centerX(), Hd.bottom + fs * 1.25f, fs, F, Paint.Align.CENTER, 0.24f)
        // 3 Dec 2026, Mechack: the printed switches gave no sign they could be touched. They are touch keys
        // now, as a 00s player's were: a pad of smoked glass set flush in a polished ring, its legend lit
        // from behind, a light bar at its head that glows while the function is on. They still wake as
        // the finger nears.
        if (G.bar == null) for (T in G.legends) {
            val onT = if (T.id == "megaBass") Deck.megaBass else Deck.autoRev
            val prox = live.proximity[T.id] ?: 0f
            val wakeEnd = if (T.id == "autoRev") live.sideEnd else 0f
            val lift = max(prox, wakeEnd)
            val P = legendPad(G, T); val rad = P.height() / 2
            c.saveLayerAlpha(P.left - dp(8f), P.top - dp(8f), P.right + dp(8f), P.bottom + dp(8f), (max(0.2f, detail) * 255).toInt())
            // the ring, polished, dark above and catching the light below
            s.strokeWidth = dp(1.2f)
            s.shader = LinearGradient(0f, P.top, 0f, P.bottom, Color.BLACK.a(0.45f), Color.WHITE.a(0.6f), Shader.TileMode.CLAMP)
            r.set(P.left - dp(0.7f), P.top - dp(0.7f), P.right + dp(0.7f), P.bottom + dp(0.7f)); c.drawRoundRect(r, rad + dp(0.7f), rad + dp(0.7f), s); s.shader = null
            // the glass: near black, with a sheen across its upper half that brightens as the finger nears
            p.shader = LinearGradient(0f, P.top, 0f, P.bottom, 0xF21A1E24.toInt(), 0xF20A0C0F.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(P, rad, rad, p)
            p.shader = LinearGradient(0f, P.top, 0f, P.centerY(), Color.WHITE.a(0.14f + 0.12f * lift), 0, Shader.TileMode.CLAMP)
            c.drawRoundRect(P, rad, rad, p); p.shader = null
            // on, or touched: light leaks round the glass's edge
            val glow = (if (onT) 0.5f else 0f) + 0.35f * lift
            if (glow > 0.01f) { s.strokeWidth = dp(1f); s.color = 0xFFFFAD33.toInt().a(min(1f, glow)); r.set(P.left + dp(0.8f), P.top + dp(0.8f), P.right - dp(0.8f), P.bottom - dp(0.8f)); c.drawRoundRect(r, rad - dp(0.8f), rad - dp(0.8f), s) }
            // the light bar
            val bx = T.x + fs * 0.42f
            val bar = RectF(bx - dp(1.3f), P.centerY() - fs * 0.4f, bx + dp(1.3f), P.centerY() + fs * 0.4f)
            if (onT || wakeEnd > 0.01f) {
                // the side is running out: auto reverse's bar pulses, ready to turn the tape
                val pulse = if (wakeEnd > 0.01f) 0.5f + 0.5f * sin(android.os.SystemClock.uptimeMillis() / 700.0 * 2 * PI).toFloat() else 1f
                p.setShadowLayer(fs * 0.5f, 0f, 0f, 0xFFFFAD33.toInt().a(max(if (onT) 0.8f else 0f, wakeEnd * pulse)))
            }
            fill(if (onT) 0xFFFFAD33.toInt() else Color.WHITE.a(0.14f + 0.2f * lift)); c.drawRoundRect(bar, dp(1.3f), dp(1.3f), p); p.clearShadowLayer()
            // the legend, lit from behind
            print(c, T.text, T.x + fs * 1.1f, T.y, fs, if (onT) 0xFFFFE6C0.toInt() else Color.WHITE.a(0.5f + 0.4f * lift), true, Paint.Align.LEFT, fs * 0.2f)
            c.restore()
        }
        // the battery door: the settings live behind it
        val B = G.battery ?: return
        doorEdge(c, B, doorRadius(G, B), F.nero)
        // 4 Dec 2026 (later), Mechack: the needle meter was interesting but didn't belong on the face. The
        // charge is shown in the face's own language now: a fine slot machined across the door, as Hold's
        // slot is, with a light pipe in it lit to the charge, the bead bar's amber with its bright head. E
        // and F are engraved at its ends. Charging, light runs along it to the head; nearly flat, it
        // turns red.
        gauge(c, B, fs, F, live)
        engrave(c, "1.2V NI-MH", B.centerX(), B.top + B.height() * 0.86f, fs * 0.82f, F, Paint.Align.CENTER, 0.12f)
    }

    /** 5 Dec 2026: a door's corners in the window's radius, one family across the face. */
    private fun doorRadius(G: PlayerGeom, B: RectF) = if (G.lensR > 0f) min(G.lensR, B.height() * 0.4f) else B.height() * 0.18f

    /** A door's parting line in the body: a dark cut, its far lip catching the light. */
    private fun doorEdge(c: Canvas, B: RectF, br0: Float, nero: Boolean = false) {
        s.strokeWidth = dp(0.9f); s.color = Color.BLACK.a(0.35f); c.drawRoundRect(B, br0, br0, s)
        s.strokeWidth = dp(0.6f); s.color = Color.WHITE.a(if (nero) 0.3f else 0.45f); r.set(B.left + dp(0.6f), B.top + dp(0.6f), B.right - dp(0.6f), B.bottom - dp(0.6f)); c.drawRoundRect(r, br0, br0, s)
    }

    /**
     * The battery door's gauge (4 Dec 2026, late): a lamp of the same make as Fanale's, laid across the
     * door: a smoked lens with optic ribs in a black housing, lit from E to the charge. Its light is set by
     * how much is left, as a dashboard's is: above half, the lamps' warm white; from half to a fifth, amber;
     * below a fifth, red. The unlit length holds an ember. Charging, light runs along it to the charge.
     * After dark the lit length glows into the door round it, as the keys do.
     */
    private fun gauge(c: Canvas, B: RectF, fs: Float, F: Finish, live: Live) {
        val lv = Power.level
        val gh = max(dp(9f), B.height() * 0.26f)   // the same height as Hold's slot beside it (8 Dec 2026)
        val gy = B.top + B.height() * 0.42f
        val H = RectF(B.left + B.width() * 0.2f, gy - gh / 2, B.right - B.width() * 0.2f, gy + gh / 2)
        // the housing, sunk into the door
        fill(0xFF0B0C0D.toInt()); c.drawRoundRect(H, gh / 2, gh / 2, p)
        s.strokeWidth = dp(0.7f); s.color = Color.WHITE.a(0.35f)
        r.set(H.left, H.top + dp(0.6f), H.right, H.bottom + dp(0.6f)); c.drawRoundRect(r, gh / 2, gh / 2, s)
        val ins = gh * 0.16f
        val Ln = RectF(H.left + ins, H.top + ins, H.right - ins, H.bottom - ins)
        val lr = Ln.height() / 2
        shade(LinearGradient(0f, Ln.top, 0f, Ln.bottom, intArrayOf(0xFF1E1913.toInt(), 0xFF2A2117.toInt(), 0xFF17130F.toInt()), null, Shader.TileMode.CLAMP))
        c.drawRoundRect(Ln, lr, lr, p); p.shader = null
        if (lv >= 0f) {
            val col = when { lv > 0.5f -> 0xFFFFF1D6.toInt(); lv > 0.2f -> 0xFFFFAD33.toInt(); else -> 0xFFFF4A2A.toInt() }
            val edge = when { lv > 0.5f -> 0xFFFFC870.toInt(); lv > 0.2f -> 0xFFFF9A20.toInt(); else -> 0xFFD8281A.toInt() }
            val head = Ln.left + Ln.width() * lv.coerceIn(0.04f, 1f)
            c.save(); path.reset(); path.addRoundRect(Ln, lr, lr, Path.Direction.CW); c.clipPath(path)
            // the unlit length's ember
            fill(0xFF3A2610.toInt().a(0.8f)); c.drawRect(head, Ln.top, Ln.right, Ln.bottom, p)
            // the lit length: bright down its middle, the colour deepening to its edges
            shade(LinearGradient(0f, Ln.top, 0f, Ln.bottom, intArrayOf(edge, col, edge), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP))
            c.drawRect(Ln.left, Ln.top, head, Ln.bottom, p); p.shader = null
            if (Power.charging) {
                val ph = (android.os.SystemClock.uptimeMillis() % 1600L) / 1600f
                val px = Ln.left + (head - Ln.left) * ph
                shade(RadialGradient(px, Ln.centerY(), gh * 1.4f, Color.WHITE.a(0.8f * (1 - ph * 0.5f)), 0, Shader.TileMode.CLAMP))
                c.drawRect(Ln.left, Ln.top, head, Ln.bottom, p); p.shader = null
            }
            // optic ribs across the lens
            val step = max(dp(2.2f), gh * 0.22f)
            var xx = Ln.left + step / 2
            while (xx < Ln.right) {
                fill(Color.WHITE.a(if (xx < head) 0.14f else 0.05f)); c.drawRect(xx, Ln.top, xx + dp(0.6f), Ln.bottom, p)
                xx += step
            }
            shade(LinearGradient(0f, Ln.top, 0f, Ln.bottom, intArrayOf(Color.WHITE.a(0.22f), 0, 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP))
            c.drawRect(Ln, p); p.shader = null
            c.restore()
            // after dark the lit length glows into the door
            val dark = live.dark
            if (dark > 0.01f) {
                shade(RadialGradient((Ln.left + head) / 2, Ln.centerY(), (head - Ln.left) * 0.7f + gh, edge.a(0.3f * dark), 0, Shader.TileMode.CLAMP))
                c.drawRect(H.left - gh, H.top - gh, H.right + gh, H.bottom + gh, p); p.shader = null
            }
        }
        s.strokeWidth = dp(0.8f); s.color = Color.WHITE.a(0.22f); c.drawRoundRect(Ln, lr, lr, s)
        // E and F at its ends
        engrave(c, "E", H.left - fs * 0.6f, gy + fs * 0.3f, fs * 0.72f, F, Paint.Align.CENTER, 0f)
        engrave(c, "F", H.right + fs * 0.6f, gy + fs * 0.3f, fs * 0.72f, F, Paint.Align.CENTER, 0f)
    }

    // ---- the open compartment: the tape in all its glory --------------------------------------------
    // 11 Nov 2026, Mechack: the open deck read flat, a "paper copy" round a beautiful tape. A real
    // compartment is a hole in a machine: the hole is cut through a raised, chamfered lip; its walls
    // fall away, dark where they face from the light and lit where they face it; the floor is a pressed
    // steel chassis with its screws; the cassette stands on its spindles above it and casts a shadow.
    // The keys sit in a satin plate screwed to the body, and the body darkens towards its edges as a
    // curved, lit object does.
    fun bay(c: Canvas, G: PlayerGeom, live: Live) {
        val F = finish()
        val detail = 1 - Deck.conc
        val body = G.body
        val R = G.radius
        val u = G.u
        // 11 Dec 2026, Mechack: the open screen looked a mishmash beside the cover's clean outline. The body is
        // the cover's now: jet black, the brushed lid set into it within an even frame, its polished chamfer
        // running round it, and the compartment and battery bay cut through the lid, not plates screwed on
        bezel(c, body, G.k, F, !G.wide)

        // The readout and keys are on the face, which is the door: open, they have swung away with it

        val C = G.comp ?: return
        // in the tape's millimetres, now the hole is cut to the tape (14 Nov 2026)
        val cr = PlayerGeom.HOLE_R * G.k
        val lip = PlayerGeom.LIP * G.k
        // 1 the cut: the lid's polished bevel turning down into the hole
        val O = RectF(C.left - lip, C.top - lip, C.right + lip, C.bottom + lip)
        cut(c, O, cr + lip, F)

        // 2 the hole: four walls between the lip and the floor
        val d = lip * 1.1f
        val Fl = RectF(C.left + d, C.top + d * 1.15f, C.right - d, C.bottom - d * 0.85f)
        c.save(); path.reset(); path.addRoundRect(C, cr, cr, Path.Direction.CW); c.clipPath(path)
        val wall = 0xFF2B323A.toInt()
        // 12 Dec 2026: the hole's own dark first. The walls run to the floor's square corners and the floor is
        // rounded, so the bevel's tint showed through in a small sharp triangle at each corner
        fill(darken(wall, 0.5f)); c.drawRect(C, p)
        fun quad(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float, col: Int) {
            path.reset(); path.moveTo(ax, ay); path.lineTo(bx, by); path.lineTo(cx, cy); path.lineTo(dx, dy); path.close(); fill(col); c.drawPath(path, p)
        }
        quad(C.left, C.top, C.right, C.top, Fl.right, Fl.top, Fl.left, Fl.top, darken(wall, 0.72f))            // faces down, away from the light
        quad(C.left, C.top, Fl.left, Fl.top, Fl.left, Fl.bottom, C.left, C.bottom, darken(wall, 0.55f))         // faces right
        quad(C.right, C.top, C.right, C.bottom, Fl.right, Fl.bottom, Fl.right, Fl.top, lighten(wall, 0.06f))    // faces left, towards the light
        quad(C.left, C.bottom, Fl.left, Fl.bottom, Fl.right, Fl.bottom, C.right, C.bottom, lighten(wall, 0.2f)) // faces up, catching it

        // 3 the floor: pressed steel, with the chassis plate the mechanism is built on
        val fr = cr * 0.6f
        c.save(); path.reset(); path.addRoundRect(Fl, fr, fr, Path.Direction.CW); c.clipPath(path)
        p.shader = LinearGradient(Fl.left, Fl.top, Fl.right, Fl.bottom, 0xFF3A424B.toInt(), 0xFF1D2329.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(Fl, p)
        p.shader = BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); p.alpha = 70
        c.drawRect(Fl, p); p.alpha = 255; p.shader = null
        drive(c, G)
        chassis(c, G)
        // the deck's ambient darkness gathering towards the corners of the hole
        p.shader = RadialGradient(Fl.centerX(), Fl.centerY(), max(Fl.width(), Fl.height()) * 0.72f, intArrayOf(0, 0, Color.BLACK.a(0.4f)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(Fl, p)
        // the lip's shadow falls into the hole from above and from the left
        p.shader = LinearGradient(0f, Fl.top, 0f, Fl.top + d * 2.6f, Color.BLACK.a(0.62f), 0, Shader.TileMode.CLAMP); c.drawRect(Fl, p)
        p.shader = LinearGradient(Fl.left, 0f, Fl.left + d * 2f, 0f, Color.BLACK.a(0.45f), 0, Shader.TileMode.CLAMP); c.drawRect(Fl, p)
        p.shader = null
        c.restore()

        // 4 the mechanism and the tape on its spindles
        val m = G.at(0f, 0f)
        c.save(); c.translate(m.x, m.y); c.rotate(G.rot); c.scale(G.k, G.k); mechanism(c); c.restore()
        val tape = Deck.tape
        if (tape != null && tape !== carried) {
            c.save(); c.translate(G.tx, G.ty)
            val fl = if (Deck.flipping) cos(Deck.flip * PI).toFloat() else 1f
            c.rotate(G.rot); c.scale(G.k, G.k * max(0.02f, kotlin.math.abs(fl)))
            val facing = if (Deck.flipping && Deck.flip > 0.5f) (if (Deck.facing == 'A') 'B' else 'A') else Deck.facing
            turn = G.rot; cassette(c, tape, true, detail, facing, spindle = true, shadow = 5f); turn = 0f
            c.restore()
        } else {
            // 11 Dec 2026: the deck empty (its tape back on the shelf, or in the hand): its bare spindles
            c.save(); c.translate(G.tx, G.ty); c.rotate(G.rot); c.scale(G.k, G.k); bareSpindles(c); c.restore()
        }
        c.restore()
        // where the bevel meets the hole's wall: a fine dark line, the wall falling away beneath it
        s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.55f)
        c.drawRoundRect(C, cr, cr, s)

        // 5 the battery bay at the foot, its AA in place
        G.cell?.let { cellBay(c, G, it, F, live.cellPop, live.tester) }
    }

    /**
     * The battery bay (13 Nov 2026): one AA, matching the face's 1.5V AA battery door. A smaller hole through
     * the same lip, its contacts at either end (a coil spring at the negative, a plate at the
     * positive) and the cell lying between them, drawn to the tape's scale.
     */
    private fun cellBay(c: Canvas, G: PlayerGeom, B: RectF, F: Finish, pop: Float = 0f, heat: Float = 0f) {
        val lip = PlayerGeom.LIP * G.k
        val cr = 3f * G.k
        val O = RectF(B.left - lip, B.top - lip, B.right + lip, B.bottom + lip)
        cut(c, O, cr + lip, F)
        // the hole
        p.shader = LinearGradient(B.left, B.top, B.right, B.bottom, 0xFF1A1F25.toInt(), 0xFF0A0D10.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(B, cr, cr, p); p.shader = null
        c.save(); path.reset(); path.addRoundRect(B, cr, cr, Path.Direction.CW); c.clipPath(path)
        p.shader = LinearGradient(0f, B.top, 0f, B.top + lip * 2.4f, Color.BLACK.a(0.7f), 0, Shader.TileMode.CLAMP); c.drawRect(B, p)
        p.shader = LinearGradient(B.left, 0f, B.left + lip * 2f, 0f, Color.BLACK.a(0.5f), 0, Shader.TileMode.CLAMP); c.drawRect(B, p); p.shader = null
        // 12 Dec 2026: the bay's far walls, facing the light, catch it, so the hole has depth as the compartment's does
        p.shader = LinearGradient(0f, B.bottom, 0f, B.bottom - lip * 1.6f, Color.WHITE.a(0.12f), 0, Shader.TileMode.CLAMP); c.drawRect(B, p)
        p.shader = LinearGradient(B.right, 0f, B.right - lip * 1.4f, 0f, Color.WHITE.a(0.07f), 0, Shader.TileMode.CLAMP); c.drawRect(B, p); p.shader = null
        // the cell, in millimetres, lying along the bay
        val k = G.k
        c.save(); c.translate(B.centerX(), B.centerY()); if (!G.wide) c.rotate(0f) else c.rotate(90f); c.scale(k, k)
        // 14 Nov 2026, Mechack: the Walkman's own battery, the flat "gumstick" NiMH (about 67 × 16.7 × 6 mm)
        val L = 66.8f; val D = 16.7f
        // contacts: a coil spring at the negative end, a plate at the positive
        // 12 Dec 2026, Mechack's mockup: the contacts as the pressed and wound steel they are. The negative coil
        // is seen side on, each turn a loop whose far half sits dark behind and near half bright in front; the
        // positive plate is stamped with a dimple where the cell's cap bears on it
        s.shader = null
        val sx0 = -L / 2 - 2.8f; val cr0 = D * 0.24f
        for (i in 0 until 6) {
            val xx = sx0 + i * 0.44f
            r.set(xx - 0.3f, -cr0, xx + 0.3f, cr0)
            s.strokeWidth = 0.32f; s.color = 0xFF5D646C.toInt(); c.drawArc(r, 90f, 180f, false, s)
            s.strokeWidth = 0.36f; s.shader = LinearGradient(0f, -cr0, 0f, cr0, intArrayOf(0xFFF4F6F8.toInt(), 0xFFB9BEC4.toInt(), 0xFF6B7178.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            c.drawArc(r, -90f, 180f, false, s); s.shader = null
        }
        shade(LinearGradient(L / 2 + 0.2f, 0f, L / 2 + 1.3f, 0f, intArrayOf(0xFFE9ECEF.toInt(), 0xFF9AA1A8.toInt(), 0xFF5D646C.toInt()), null, Shader.TileMode.CLAMP))
        r.set(L / 2 + 0.2f, -D * 0.27f, L / 2 + 1.3f, D * 0.27f); c.drawRoundRect(r, 0.2f, 0.2f, p); p.shader = null
        fill(0xFF6B7178.toInt()); c.drawCircle(L / 2 + 0.6f, 0f, 0.4f, p); fill(Color.WHITE.a(0.6f)); c.drawCircle(L / 2 + 0.5f, -0.12f, 0.15f, p)
        // its shadow on the floor, spreading and falling away as the spring lifts it
        fill(Color.BLACK.a(0.5f - 0.15f * pop)); p.setShadowLayer(2.2f + 3.5f * pop, 0.6f + 1.4f * pop, 1.2f + 2.6f * pop, Color.BLACK.a(0.8f - 0.2f * pop))
        r.set(-L / 2, -D / 2, L / 2, D / 2); c.drawRoundRect(r, 1.5f, 1.5f, p); p.clearShadowLayer()
        // risen: nearer the eye, so a little larger and up the screen
        c.translate(-0.8f * pop, -1.6f * pop); c.scale(1f + 0.06f * pop, 1f + 0.06f * pop)
        // the pack: flat, its long edges rounded over, in the lime green these packs wear, lit along its upper edge
        // 12 Dec 2026: drawn at full strength. It had kept the shadow's opacity, so the pack showed half see-through,
        // a dull olive over the bay's dark rather than the lime these packs wear
        p.color = Color.BLACK
        p.shader = LinearGradient(0f, -D / 2, 0f, D / 2, intArrayOf(0xFFC6EC7A.toInt(), 0xFF9BD14B.toInt(), 0xFF86BE3A.toInt(), 0xFF4F7A1C.toInt()), floatArrayOf(0f, 0.18f, 0.8f, 1f), Shader.TileMode.CLAMP)
        r.set(-L / 2, -D / 2, L / 2, D / 2); c.drawRoundRect(r, 2.2f, 2.2f, p); p.shader = null
        // 12 Dec 2026, Mechack's mockup: the pack read flat. It is a cell in a shrink wrap now: the wrap's ends
        // crimped over the cell's shoulders, fine creases running in, and the label printed under the wrap,
        // a warm white that rounds with the pack, its gloss laid over everything (below)
        for (sgn in floatArrayOf(-1f, 1f)) {
            val ex = sgn * L / 2
            shade(LinearGradient(ex, 0f, ex - sgn * 1.8f, 0f, Color.BLACK.a(0.38f), 0, Shader.TileMode.CLAMP))
            r.set(min(ex, ex - sgn * 1.8f), -D / 2, max(ex, ex - sgn * 1.8f), D / 2); c.drawRect(r, p); p.shader = null
            s.strokeWidth = 0.1f
            for (i in 0 until 7) {
                val yy = -D / 2 + D * (i + 0.5f) / 7f
                s.color = Color.BLACK.a(0.28f); c.drawLine(ex, yy, ex - sgn * (0.9f + (i % 2) * 0.5f), yy + 0.2f, s)
                s.color = Color.WHITE.a(0.18f); c.drawLine(ex, yy + 0.18f, ex - sgn * (0.7f + (i % 2) * 0.4f), yy + 0.38f, s)
            }
        }
        r.set(-L / 2 + 6.5f, -D / 2 + 2f, L / 2 - 5.5f, D / 2 - 2f)
        shade(LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0xFFFBFBF7.toInt(), 0xFFF1F0E9.toInt(), 0xFFDAD8CE.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP))
        c.drawRoundRect(r, 0.6f, 0.6f, p); p.shader = null
        s.strokeWidth = 0.18f; s.color = 0x22000000; c.drawRoundRect(r, 0.6f, 0.6f, s)
        // the label's printed rule round its edge, as these labels carry
        s.strokeWidth = 0.1f; s.color = 0x30000000; r.inset(0.6f, 0.6f); c.drawRoundRect(r, 0.4f, 0.4f, s)
        print(c, "+", -L / 2 + 9f, 1.4f, 4.4f, 0xFF1E1E1E.toInt(), true, Paint.Align.CENTER, 0f)
        print(c, "Ni-MH", -L / 2 + 17.5f, -0.6f, 2.6f, 0xFF1E1E1E.toInt(), true, Paint.Align.CENTER, 0.2f)
        print(c, "1.2V  1400mAh", -L / 2 + 17.5f, 2.6f, 2f, 0xFF1E1E1E.toInt(), false, Paint.Align.CENTER, 0.1f)
        // 4 Dec 2026, Mechack: the e-paper panel felt lazy. The cell carries a battery tester, as the
        // 90s cells did: press its two dots and the thermochromic strip warms and fills to the charge, red
        // through yellow to green, and the play time left rises out of the heat-revealed ink above it. Let
        // go and, after a few seconds, it cools away again.
        tester(c, heat)
        fill(0xFF1E1E1E.toInt()); c.drawRect(L / 2 - 8.5f, -2.4f, L / 2 - 8f, 2.4f, p)   // the "−" bar, as printed on the real thing
        // the wrap's gloss, over the label and the tester as the film lies over them: a crisp specular band
        // along the upper shoulder, a soft reflected one along the lower, the edges rolling away into shade, and
        // a streak that slides along the pack as the phone tilts
        c.save(); path.reset(); r.set(-L / 2, -D / 2, L / 2, D / 2); path.addRoundRect(r, 2.2f, 2.2f, Path.Direction.CW); c.clipPath(path)
        val gy = Light.y.coerceIn(-1f, 1f) * 0.04f
        shade(LinearGradient(0f, -D / 2, 0f, D / 2,
            intArrayOf(Color.BLACK.a(0.30f), Color.WHITE.a(0.62f), Color.WHITE.a(0.10f), 0, 0, Color.BLACK.a(0.16f), Color.WHITE.a(0.14f), Color.BLACK.a(0.40f)),
            floatArrayOf(0f, 0.09f + gy, 0.17f + gy, 0.3f, 0.62f, 0.8f, 0.88f, 1f), Shader.TileMode.CLAMP))
        c.drawRect(r, p)
        val gx = -L / 2 + L * (0.32f + 0.28f * Light.x.coerceIn(-1f, 1f))
        shade(LinearGradient(gx - 7f, 0f, gx + 7f, 0f, intArrayOf(0, Color.WHITE.a(0.16f), 0), null, Shader.TileMode.CLAMP))
        c.drawRect(r, p); p.shader = null
        c.restore()
        // the nickel caps at each end, each with the two weld dots that hold its tab
        p.shader = LinearGradient(0f, -3f, 0f, 3f, intArrayOf(0xFFF4F5F6.toInt(), 0xFF8D949B.toInt(), 0xFF4D5258.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        r.set(-L / 2 - 0.2f, -D * 0.26f, -L / 2 + 0.9f, D * 0.26f); c.drawRoundRect(r, 0.3f, 0.3f, p)
        r.set(L / 2 - 0.9f, -D * 0.2f, L / 2 + 0.2f, D * 0.2f); c.drawRoundRect(r, 0.3f, 0.3f, p); p.shader = null
        for (ex in floatArrayOf(-L / 2 + 0.35f, L / 2 - 0.35f)) for (dy in floatArrayOf(-1.3f, 1.3f)) {
            fill(0xFF4D5258.toInt()); c.drawCircle(ex, dy, 0.22f, p); fill(Color.WHITE.a(0.5f)); c.drawCircle(ex - 0.06f, dy - 0.07f, 0.08f, p)
        }
        c.restore()
        c.restore()
        s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.55f); c.drawRoundRect(B, cr, cr, s)
    }

    /**
     * The bezel (11 Dec 2026), as the cover's: [area] jet black, the brushed lid set into it within an even
     * frame, its polished chamfer round it. In the tape's scale [k] (px per mm), so both halves of the open
     * screen, and the cover, share one frame and one chamfer. Returns the lid's flat face, inside the chamfer.
     */
    private fun bezel(c: Canvas, area: RectF, k: Float, F: Finish, vertical: Boolean): RectF {
        fill(Color.BLACK); c.drawRect(area, p)
        val fr = PlayerGeom.FRAME * k; val cw = PlayerGeom.CHAMF * k
        val Ld = RectF(area.left + fr, area.top + fr, area.right - fr, area.bottom - fr)
        val lr = 5.4f * k
        fill(F.lid[1]); c.drawRoundRect(Ld, lr, lr, p)
        metal(c, Ld, lr, intArrayOf(F.lid[0], F.lid[1], if (F.lacquer || F.aniso) F.stops[2] else F.stops[1]), vertical, F.lacquer, F.aniso)
        if (!F.nero) falloff(c, Ld, lr)
        chamferEdge(c, Ld, lr, cw, F)
        s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.42f); r.set(Ld.left - dp(0.5f), Ld.top - dp(0.5f), Ld.right + dp(0.5f), Ld.bottom + dp(0.5f)); c.drawRoundRect(r, lr, lr, s)
        // 12 Dec 2026: the seam's lit edge (a champagne coachline on the coachlined finishes), exactly as the cover's
        // lid has it, so the lid's edge is one treatment on both screens
        if (!F.nero) {
            s.strokeWidth = dp(0.6f); s.color = if (F.coach) 0x8CD9BB86.toInt() else Color.WHITE.a(0.5f)
            r.set(Ld.left + dp(0.4f), Ld.top + dp(0.4f), Ld.right - dp(0.4f), Ld.bottom - dp(0.4f)); c.drawRoundRect(r, lr, lr, s)
        }
        return RectF(Ld.left + cw, Ld.top + cw, Ld.right - cw, Ld.bottom - cw)
    }

    /**
     * A hole's edge cut through the lid (11 Dec 2026): the lid's own polished bevel turning down into it,
     * tinted to the finish and lit as the chamfer is, as the cover's window is cut. [O] is its outer edge;
     * the hole drawn after covers its middle.
     */
    private fun cut(c: Canvas, O: RectF, rad: Float, F: Finish) {
        if (F.nero) {
            // polished black, turning down into the hole: lit only on its far side, which faces the lamp
            shade(LinearGradient(O.left + O.width() * Light.x * 0.2f, O.top + O.height() * Light.y * 0.1f, O.right, O.bottom,
                intArrayOf(0xFF000000.toInt(), 0xFF0E0F10.toInt(), 0xFF3A3C3F.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP))
            c.drawRoundRect(O, rad, rad, p); p.shader = null
            s.color = Color.BLACK; s.strokeWidth = dp(0.8f); s.shader = LinearGradient(O.left, O.top, O.right, O.bottom, Color.WHITE.a(0.16f), Color.WHITE.a(0.5f), Shader.TileMode.CLAMP)
            c.drawRoundRect(O, rad, rad, s); s.shader = null
            return
        }
        val base = F.lid[0]
        val lum = (0.299f * Color.red(base) + 0.587f * Color.green(base) + 0.114f * Color.blue(base)) / 255f
        val lift = if (lum > 0.55f) 0.2f else 0.42f
        // a bevel facing in: its far side faces the light, its near side away
        shade(LinearGradient(O.left + O.width() * Light.x * 0.2f, O.top + O.height() * Light.y * 0.1f, O.right, O.bottom,
            intArrayOf(lerpColor(F.lid[1], Color.BLACK, 0.35f), lerpColor(base, Color.WHITE, lift * 0.3f), lerpColor(base, Color.WHITE, lift)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP))
        c.drawRoundRect(O, rad, rad, p); p.shader = null
        s.strokeWidth = dp(0.9f); s.color = Color.WHITE.a(if (lum > 0.55f) 0.45f else 0.65f); c.drawRoundRect(O, rad, rad, s)
    }

    /**
     * The empty deck's spindles (11 Dec 2026), in the shell's millimetres: two reel tables, each a brass
     * disc with its spined spindle standing up from it (six splines, as a cassette hub's teeth take), and
     * the capstan's steel pin by the heads. Seen when the tape is back on the shelf or in the hand.
     */
    private fun bareSpindles(c: Canvas) {
        for (bx in floatArrayOf(-RDX, RDX)) {
            val ang = if (bx < 0) Deck.angL else Deck.angR
            fill(Color.BLACK.a(0.5f)); c.drawCircle(bx + 0.4f, RY + 0.7f, 6.4f, p)
            p.shader = RadialGradient(bx - 2f, RY - 2f, 8f, intArrayOf(0xFFF6DDA6.toInt(), 0xFFC08A43.toInt(), 0xFF6E4A1F.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(bx, RY, 6f, p); p.shader = null
            // the table's turned rings
            s.strokeWidth = 0.15f; s.color = 0x33000000
            for (rr in floatArrayOf(5.2f, 4.2f, 3.4f)) c.drawCircle(bx, RY, rr, s)
            // the spindle and its six splines, turning with the reel
            c.save(); c.translate(bx, RY); c.rotate(ang * 57.3f)
            fill(0xFFE9ECEF.toInt())
            for (i in 0 until 6) { c.save(); c.rotate(i * 60f); r.set(-0.45f, -2.9f, 0.45f, -1.6f); c.drawRoundRect(r, 0.2f, 0.2f, p); c.restore() }
            p.shader = RadialGradient(-0.5f, -0.5f, 2.4f, intArrayOf(0xFFF7F8F9.toInt(), 0xFF9AA1A8.toInt(), 0xFF4D5258.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, 1.8f, p); p.shader = null
            fill(0xFF2A2E33.toInt()); c.drawCircle(0f, 0f, 0.45f, p)
            c.restore()
        }
        // the capstan's pin, polished steel, by the heads
        fill(Color.BLACK.a(0.5f)); c.drawCircle(13.8f, 29.7f, 1.3f, p)
        p.shader = RadialGradient(13.3f, 29.0f, 1.6f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFA8AEB5.toInt(), 0xFF4D5258.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(13.6f, 29.3f, 0.85f, p); p.shader = null
    }

    /**
     * The door's hinge on the crease (13 Nov 2026): two chrome knuckles on their pin, each with a
     * leaf screwed to the door and one to the body, so the phone's own fold is the Walkman's hinge.
     * [x], [y0], [y1] place a crease running down the screen; [across] turns it to run across.
     */
    fun hinge(c: Canvas, at: Float, from: Float, to: Float, across: Boolean, alpha: Float = 1f, at2: FloatArray? = null) {
        if (alpha < 0.01f) return
        val F = finish()
        val len = to - from
        // with the knuckles placed by the tape, each stays within the compartment's rim: 46 mm out, it may reach 6.4 mm further
        val kl = if (at2 != null) min(dp(78f), (at2[1] - at2[0]) * 0.135f) else min(dp(78f), len * 0.12f)
        // 11 Dec 2026: the knuckles alone, in the black between the two lids' frames. Their leaves lay over
        // the battery bay's edge and the lids' chamfers; hidden under the lids, as a coachbuilt hinge's are
        // 12 Dec 2026, Mechack: the knuckles were wider than that black and lay over both lids' chamfers. In the
        // bezel they are sized to it: the gap between the two lids is two frames, and each barrel fills most of it,
        // the same black showing either side, so they sit in the frame and touch neither lid
        val bw = if (bezelK > 0f) PlayerGeom.FRAME * 2f * bezelK * 0.7f else dp(10f)
        val sh = min(1f, bw / dp(10f))
        c.save()
        if (across) { c.translate(0f, at); c.rotate(-90f); c.translate(-at, 0f) }
        // and their shadows stay in the black too, never reaching a lid
        if (bezelK > 0f) { val g = PlayerGeom.FRAME * bezelK; c.clipRect(at - g, from, at + g, to) }
        for (cy in at2 ?: floatArrayOf(from + len * 0.2f, from + len * 0.8f)) {
            val x = if (across) at else at
            // the barrel: a polished cylinder, its pin showing at each end
            r.set(x - bw / 2, cy - kl / 2, x + bw / 2, cy + kl / 2)
            fill(Color.BLACK.a(0.6f * alpha)); p.setShadowLayer(dp(4f) * sh, dp(1f) * sh, dp(2f) * sh, Color.BLACK.a(0.8f * alpha)); c.drawRoundRect(r, bw / 2, bw / 2, p); p.clearShadowLayer()
            p.shader = LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(0xFF4D5258.toInt().a(alpha), 0xFFF4F5F6.toInt().a(alpha), 0xFFB9BEC4.toInt().a(alpha), 0xFF6B7178.toInt().a(alpha), 0xFF2A2E33.toInt().a(alpha)), floatArrayOf(0f, 0.3f, 0.45f, 0.75f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(r, bw / 2, bw / 2, p); p.shader = null
            // where door knuckle meets body knuckle
            s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.6f * alpha); c.drawLine(r.left, cy, r.right, cy, s)
            s.color = Color.WHITE.a(0.3f * alpha); c.drawLine(r.left, cy + dp(1f), r.right, cy + dp(1f), s)
            fill(0xFF8D949B.toInt().a(alpha)); c.drawCircle(x, r.top + bw * 0.25f, bw * 0.16f, p); c.drawCircle(x, r.bottom - bw * 0.25f, bw * 0.16f, p)
        }
        c.restore()
    }

    /**
     * The body's edge where it meets the bezel (14 Nov 2026). Mechack: the player and the phone's
     * bezel met artificially, a picture laid on glass. A unibody's metal doesn't stop at the glass:
     * it rolls over a chamfer and turns down out of sight. So round the whole screen, following
     * the screen's own rounded corners [rad], the metal darkens as it turns away, and a thin
     * machined chamfer just inside catches the light on the side the light comes from.
     */
    fun edge(c: Canvas, w: Float, h: Float, rad: Float, alpha: Float = 1f) {
        if (finish().nero) return   // Nero is the bezel's own black: there is no edge to turn down
        if (alpha < 1f) { c.saveLayerAlpha(0f, 0f, w, h, (alpha * 255).toInt()); edge(c, w, h, rad); c.restore(); return }
        val e = dp(9f)
        // the turn-down: a soft shade gathering at the edge
        s.shader = null; s.color = Color.BLACK.a(0.62f); s.strokeWidth = e
        s.maskFilter = BlurMaskFilter(e * 0.9f, BlurMaskFilter.Blur.NORMAL)
        r.set(0f, 0f, w, h); c.drawRoundRect(r, rad, rad, s)
        s.maskFilter = null
        // the chamfer: bright where it faces the light, gone where it faces away
        val ins = dp(2.6f)
        val lx = -0.62f + Light.x * 0.7f; val ly = -0.78f + Light.y * 0.7f
        val cx = w / 2; val cy = h / 2; val reach = max(w, h) * 0.6f
        s.strokeWidth = dp(1.3f)
        s.shader = LinearGradient(cx + lx * reach, cy + ly * reach, cx - lx * reach, cy - ly * reach,
            intArrayOf(Color.WHITE.a(0.42f), Color.WHITE.a(0.08f), Color.BLACK.a(0.4f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        r.set(ins, ins, w - ins, h - ins); c.drawRoundRect(r, max(0f, rad - ins), max(0f, rad - ins), s)
        // and the dark break just outside it, where the chamfer meets the turn-down
        s.shader = null; s.strokeWidth = dp(0.8f); s.color = Color.BLACK.a(0.45f)
        val o = ins - dp(1.1f)
        r.set(o, o, w - o, h - o); c.drawRoundRect(r, max(0f, rad - o), max(0f, rad - o), s)
    }

    /** The light falls off towards the body's edges, as on any curved, lit object. */
    private fun falloff(c: Canvas, R0: RectF, rad: Float) {
        c.save(); path.reset(); path.addRoundRect(R0, rad, rad, Path.Direction.CW); c.clipPath(path)
        p.shader = RadialGradient(R0.left + R0.width() * (0.42f + 0.14f * Light.x), R0.top + R0.height() * (0.38f + 0.12f * Light.y), kotlin.math.hypot(R0.width(), R0.height()) * 0.62f,
            intArrayOf(Color.WHITE.a(0.05f), 0, Color.BLACK.a(0.32f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(R0, p); p.shader = null
        c.restore()
    }

    /** The body's machined edge at the hinge: a bright chamfer, then a dark break where the door meets it. */
    private fun hingeEdge(c: Canvas, G: PlayerGeom) {
        val b = G.body
        if (G.wide) {
            fill(Color.BLACK.a(0.5f)); c.drawRect(b.left, b.bottom - dp(1.2f), b.right, b.bottom, p)
            p.shader = LinearGradient(0f, b.bottom - dp(5f), 0f, b.bottom - dp(1.2f), 0, Color.WHITE.a(0.22f), Shader.TileMode.CLAMP)
            c.drawRect(b.left, b.bottom - dp(5f), b.right, b.bottom - dp(1.2f), p); p.shader = null
        } else {
            fill(Color.BLACK.a(0.5f)); c.drawRect(b.left, b.top, b.left + dp(1.2f), b.bottom, p)
            p.shader = LinearGradient(b.left + dp(1.2f), 0f, b.left + dp(5f), 0f, Color.WHITE.a(0.24f), 0, Shader.TileMode.CLAMP)
            c.drawRect(b.left + dp(1.2f), b.top, b.left + dp(5f), b.bottom, p); p.shader = null
        }
    }

    /**
     * A satin plate standing on the body: the lid's metal brushed the other way, a soft shadow on
     * the body beneath, its top edge catching the light and a fine dark line where it meets the body.
     */
    private fun raisedPlate(c: Canvas, R0: RectF, rad: Float, F: Finish, vertical: Boolean) {
        fill(F.lid[1]); p.setShadowLayer(dp(7f), dp(1.2f), dp(3.5f), 0x99000000.toInt()); c.drawRoundRect(R0, rad, rad, p); p.clearShadowLayer()
        metal(c, R0, rad, intArrayOf(F.lid[0], F.lid[1], F.stops[1]), vertical, F.lacquer, F.aniso)
        // a soft sheen across the plate, brighter towards the light
        c.save(); path.reset(); path.addRoundRect(R0, rad, rad, Path.Direction.CW); c.clipPath(path)
        p.shader = LinearGradient(R0.left, R0.top, R0.right, R0.bottom, intArrayOf(Color.WHITE.a(0.12f), 0, Color.BLACK.a(0.16f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(R0, p); p.shader = null
        c.restore()
        s.strokeWidth = dp(0.8f); s.color = Color.BLACK.a(0.5f)
        r.set(R0.left - dp(0.4f), R0.top - dp(0.4f), R0.right + dp(0.4f), R0.bottom + dp(0.4f)); c.drawRoundRect(r, rad + dp(0.4f), rad + dp(0.4f), s)
        bevel(c, R0, rad, 0.85f)
        if (F.coach) { s.strokeWidth = dp(0.5f); s.color = 0x59D9BB86; r.set(R0.left + dp(2.2f), R0.top + dp(2.2f), R0.right - dp(2.2f), R0.bottom - dp(2.2f)); c.drawRoundRect(r, max(0f, rad - dp(2.2f)), max(0f, rad - dp(2.2f)), s) }
    }

    /** A cross-head screw, countersunk: a dished head lit from the upper left, its slots cut dark. */
    private fun screw(c: Canvas, x: Float, y: Float, rad: Float, turn: Float) {
        fill(Color.BLACK.a(0.45f)); c.drawCircle(x, y, rad * 1.18f, p)
        p.shader = RadialGradient(x - rad * 0.35f, y - rad * 0.4f, rad * 1.4f, intArrayOf(0xFFF1F3F5.toInt(), 0xFFA8AEB5.toInt(), 0xFF5D646C.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, p); p.shader = null
        c.save(); c.translate(x, y); c.rotate(turn)
        s.strokeWidth = rad * 0.26f; s.color = 0xFF2A2E33.toInt()
        c.drawLine(-rad * 0.62f, 0f, rad * 0.62f, 0f, s); c.drawLine(0f, -rad * 0.62f, 0f, rad * 0.62f, s)
        s.strokeWidth = rad * 0.08f; s.color = Color.WHITE.a(0.4f)
        c.drawLine(-rad * 0.62f, rad * 0.17f, rad * 0.62f, rad * 0.17f, s)
        c.restore()
    }

    private var grainBmp: Bitmap? = null
    /** Fine moulding grain for the deck's floor. */
    private fun grain(): Bitmap = grainBmp ?: run {
        val n = 96
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val rnd = java.util.Random(11)
        val px = IntArray(n * n) { val v = rnd.nextInt(256); if (rnd.nextBoolean()) Color.argb(v / 6, 255, 255, 255) else Color.argb(v / 4, 0, 0, 0) }
        b.setPixels(px, 0, n, 0, 0, n, n)
        grainBmp = b; b
    }

    /**
     * The chassis under the tape, in the cassette's millimetres: a pressed plate with a raised rib
     * round it, the spindle bosses the reels sit on, locating posts and the plate's screws. Most of
     * it is hidden by the tape; what shows round the edges is what makes the hole a machine.
     */
    private fun chassis(c: Canvas, G: PlayerGeom) {
        c.save(); c.translate(G.tx, G.ty); c.rotate(G.rot); c.scale(G.k, G.k)
        r.set(-CW / 2 - 5f, -CH / 2 - 5f, CW / 2 + 5f, CH / 2 + 12f)
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, 0xFF4A535D.toInt(), 0xFF262C33.toInt(), Shader.TileMode.CLAMP)
        p.setShadowLayer(1.6f, 0.4f, 0.8f, 0x80000000.toInt()); c.drawRoundRect(r, 4f, 4f, p); p.clearShadowLayer(); p.shader = null
        // the pressed rib: lit on its upper edge, shaded below
        s.strokeWidth = 0.5f; s.color = Color.WHITE.a(0.18f); r.inset(1.6f, 1.6f); c.drawRoundRect(r, 3f, 3f, s)
        s.color = Color.BLACK.a(0.35f); r.offset(0.35f, 0.5f); c.drawRoundRect(r, 3f, 3f, s)
        // lightening holes stamped in the plate, either side
        for (hx in floatArrayOf(-CW / 2 - 1.5f, CW / 2 + 1.5f)) {
            r.set(hx - 1.6f, -14f, hx + 1.6f, 10f); fill(0xFF0E1114.toInt()); c.drawRoundRect(r, 1.6f, 1.6f, p)
            s.strokeWidth = 0.3f; s.color = Color.WHITE.a(0.2f); r.offset(0f, 0.3f); c.drawRoundRect(r, 1.6f, 1.6f, s)
        }
        // spindle bosses under the hubs, and the locating posts the shell drops onto
        for (bx in floatArrayOf(-RDX, RDX)) {
            p.shader = RadialGradient(bx - 2f, RY - 2f, 9f, 0xFF6B747E.toInt(), 0xFF2A3036.toInt(), Shader.TileMode.CLAMP)
            c.drawCircle(bx, RY, 7.5f, p); p.shader = null
        }
        for ((qx, qy) in listOf(-44f to 24f, 44f to 24f)) {
            p.shader = RadialGradient(qx - 0.5f, qy - 0.5f, 2.2f, 0xFFDDE1E5.toInt(), 0xFF6E757C.toInt(), Shader.TileMode.CLAMP)
            c.drawCircle(qx, qy, 1.5f, p); p.shader = null
        }
        c.restore()
        // the plate's screws, drawn upright whatever the tape's turn
        for ((sx, sy) in listOf(-CW / 2 - 2.6f to -CH / 2 - 2.6f, CW / 2 + 2.6f to -CH / 2 - 2.6f, -CW / 2 - 2.6f to CH / 2 + 9f, CW / 2 + 2.6f to CH / 2 + 9f)) {
            val q = G.at(sx, sy)
            screw(c, q.x, q.y, 1.5f * G.k, sx * 3 + sy)
        }
    }

    /**
     * The drive beyond the tape's ends, on the compartment floor (14 Nov 2026): at the top the motor,
     * a steel can on its bracket with its wires, its brass pulley and the flat belt running under the
     * chassis to the capstan's flywheel; at the foot the reel gear train, nylon and brass, and the
     * bronze leaf spring that holds a cassette down. In the shell's millimetres, turned with the tape.
     */
    private fun drive(c: Canvas, G: PlayerGeom) {
        val e = G.ends
        val eT = max(G.endsTop, e)
        if (max(e, eT) < 6f) return
        val end = CW / 2 + 1.2f
        c.save(); c.translate(G.tx, G.ty); c.rotate(G.rot); c.scale(G.k, G.k)
        // ---- the motor, in the floor above the tape (which may run on up to the lid's edge)
        // 8 Dec 2026, Mechack: the motor sat 4 mm off the line through the two spindles, so it read as placed rather
        // than built. It is on that line now, square to the tape, as the chassis's slot already was
        val mx = -end - min(eT, 26f) * 0.5f; val my = RY; val mr = min(min(eT, 26f) * 0.42f, 8.5f)
        fill(0xFF15191D.toInt()); r.set(mx - mr - 1.6f, my - mr * 0.5f, mx + mr + 1.6f, my + mr * 0.5f); c.drawRoundRect(r, 0.8f, 0.8f, p)   // its bracket
        for (bx in floatArrayOf(mx - mr - 0.6f, mx + mr + 0.6f)) { p.shader = RadialGradient(bx - 0.3f, my - 0.3f, 1.2f, 0xFFDDE1E5.toInt(), 0xFF5D646C.toInt(), Shader.TileMode.CLAMP); c.drawCircle(bx, my, 0.75f, p); p.shader = null }
        p.setShadowLayer(1.6f, 0.5f, 1f, 0xAA000000.toInt())
        p.shader = RadialGradient(mx - mr * 0.35f, my - mr * 0.35f, mr * 1.5f, intArrayOf(0xFFE3E7EB.toInt(), 0xFF8E969F.toInt(), 0xFF3B4148.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(mx, my, mr, p); p.clearShadowLayer(); p.shader = null
        s.strokeWidth = 0.3f; s.color = 0x55000000; c.drawCircle(mx, my, mr * 0.82f, s); c.drawCircle(mx, my, mr * 0.4f, s)
        s.color = 0x40FFFFFF; r.set(mx - mr * 0.82f, my - mr * 0.82f, mx + mr * 0.82f, my + mr * 0.82f); c.drawArc(r, 200f, 70f, false, s)
        // its wires: red and black from the tabs, away round the end
        s.strokeWidth = 0.55f; s.strokeCap = Paint.Cap.ROUND
        for ((dx, col) in listOf(-1.4f to 0xFFB3261E.toInt(), 1.4f to 0xFF1A1A1A.toInt())) {
            s.color = col; path.reset(); path.moveTo(mx + dx, my - mr + 0.6f)
            // 11 Dec 2026: to their pads on the motor board, past the solenoid
            if (min(eT, 26f) >= 9f) path.cubicTo(mx + dx + 3.2f, my - mr - 3f, mx + dx * 2.4f + 3.6f, -24f, mx + dx, -29.5f)
            else path.quadTo(mx + dx, my - mr - 4f, mx + dx * 3f - 6f, -CH / 2 - 0.5f)
            c.drawPath(path, s)
        }
        s.strokeCap = Paint.Cap.BUTT
        // 11 Dec 2026, Mechack: more detail in the compartment, from photographs of clear-shelled players with
        // their copper drive wheels showing. The strip above the tape is the deck's engine room now, each part
        // doing a job: the motor's pulley drives a copper idler by a flat belt, and a second belt runs on from
        // the idler under the chassis to the capstan's flywheel; across the spindles' line from it, the auto
        // reverse solenoid, its coil wound in copper, and the motor board with its speed trim.
        val px = mx; val py = my
        val room = min(eT, 26f)
        val ir = min(room * 0.36f, 6.2f); val ix = mx; val iy = 19.5f
        val spin = Deck.capstanAng
        // the belts: flat black rubber, a faint sheen along one edge
        fun belt(ax: Float, ay: Float, ar: Float, bx: Float, by: Float, br: Float) {
            val dx = bx - ax; val dy = by - ay; val d = kotlin.math.hypot(dx, dy)
            if (d < 0.1f) return
            val nx = -dy / d; val ny = dx / d
            s.strokeWidth = 0.75f; s.color = 0xFF0B0B0B.toInt()
            c.drawLine(ax + nx * ar, ay + ny * ar, bx + nx * br, by + ny * br, s); c.drawLine(ax - nx * ar, ay - ny * ar, bx - nx * br, by - ny * br, s)
            s.strokeWidth = 0.18f; s.color = 0x2EFFFFFF
            c.drawLine(ax + nx * ar, ay + ny * ar, bx + nx * br, by + ny * br, s)
        }
        if (room >= 9f) {
            belt(px, py, 1.9f, ix, iy, ir * 0.55f)
            // on from the idler's small pulley, under the chassis to the capstan's flywheel
            s.strokeWidth = 0.75f; s.color = 0xFF0B0B0B.toInt()
            c.drawLine(ix - ir * 0.3f, iy + ir * 0.2f, -end + 0.5f, 26f, s); c.drawLine(ix + ir * 0.3f, iy + ir * 0.25f, -end + 0.5f, 30f, s)
            // the copper idler: spun copper, its turned rings and a brass boss, lit from the upper left
            fill(Color.BLACK.a(0.5f)); c.drawCircle(ix + 0.5f, iy + 0.9f, ir + 0.3f, p)
            p.shader = RadialGradient(ix - ir * 0.4f, iy - ir * 0.4f, ir * 1.6f, intArrayOf(0xFFF8D9B0.toInt(), 0xFFD08A4C.toInt(), 0xFF8A4A20.toInt(), 0xFF4A2610.toInt()), floatArrayOf(0f, 0.35f, 0.75f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(ix, iy, ir, p); p.shader = null
            s.strokeWidth = 0.12f; s.color = 0x40000000
            var rr = ir * 0.92f; while (rr > ir * 0.45f) { c.drawCircle(ix, iy, rr, s); rr -= 0.45f }
            s.strokeWidth = 0.3f; s.color = 0x66FFE9C9; r.set(ix - ir * 0.8f, iy - ir * 0.8f, ix + ir * 0.8f, iy + ir * 0.8f); c.drawArc(r, 200f, 60f, false, s)
            spokes(c, ix, iy, ir * 0.7f, spin * 0.3f, 3, 0x40000000)
            // its small pulley, where the second belt runs
            p.shader = RadialGradient(ix - 0.4f, iy - 0.4f, ir * 0.5f, 0xFFF3D99B.toInt(), 0xFF8A6A2E.toInt(), Shader.TileMode.CLAMP); c.drawCircle(ix, iy, ir * 0.32f, p); p.shader = null
            fill(0xFF2A2E33.toInt()); c.drawCircle(ix, iy, 0.5f, p)

            // the auto reverse solenoid, across the spindles' line from the idler: a copper-wound coil in its
            // steel frame, the plunger standing out of it on its return spring, pulled in as a side turns over
            val sw = min(room * 0.46f, 6.5f); val sl0 = -27.5f; val sl1 = -15.5f
            val pull = if (Deck.flipping) 1.2f else 0f
            fill(Color.BLACK.a(0.45f)); r.set(mx - sw / 2 + 0.4f, sl0 + 0.7f, mx + sw / 2 + 0.4f, sl1 + 0.7f); c.drawRoundRect(r, 0.6f, 0.6f, p)
            p.shader = LinearGradient(mx - sw / 2, 0f, mx + sw / 2, 0f, intArrayOf(0xFF6B737B.toInt(), 0xFFD2D7DC.toInt(), 0xFF5A6168.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            r.set(mx - sw / 2, sl0, mx + sw / 2, sl1); c.drawRoundRect(r, 0.6f, 0.6f, p); p.shader = null
            // the winding, seen through the frame's window
            val wi = RectF(mx - sw / 2 + 0.7f, sl0 + 1.6f, mx + sw / 2 - 0.7f, sl1 - 2.2f)
            p.shader = LinearGradient(wi.left, 0f, wi.right, 0f, intArrayOf(0xFF7A3A14.toInt(), 0xFFE39A5E.toInt(), 0xFFB5652E.toInt(), 0xFF5E2A0C.toInt()), floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(wi, p); p.shader = null
            s.strokeWidth = 0.08f; s.color = 0x55000000
            var wy = wi.top + 0.2f; while (wy < wi.bottom) { c.drawLine(wi.left, wy, wi.right, wy, s); wy += 0.28f }
            // the plunger and its spring
            p.shader = LinearGradient(mx - 0.9f, 0f, mx + 0.9f, 0f, intArrayOf(0xFF8D949B.toInt(), 0xFFF4F5F6.toInt(), 0xFF6B7178.toInt()), null, Shader.TileMode.CLAMP)
            r.set(mx - 0.9f, sl1 - 1.4f + pull, mx + 0.9f, sl1 + 3.6f - pull); c.drawRoundRect(r, 0.4f, 0.4f, p); p.shader = null
            s.strokeWidth = 0.16f; s.color = 0xFFC9CED4.toInt()
            path.reset(); path.moveTo(mx - 1.2f, sl1 + 0.2f)
            for (i in 0..6) path.lineTo(if (i % 2 == 0) mx + 1.2f else mx - 1.2f, sl1 + 0.2f + (i + 1) * (2.8f - pull) / 7f)
            c.drawPath(path, s)

            // the motor board: green, gold traces, a few parts, the trim pot that sets the speed, the motor's
            // wires landing on its pads
            val bx0 = mx - min(room * 0.42f, 6f); val bx1 = mx + min(room * 0.42f, 6f)
            val by0 = -32f; val by1 = -28.6f
            fill(0xFF0F3B2A.toInt()); p.setShadowLayer(0.5f, 0.2f, 0.4f, 0x80000000.toInt()); r.set(bx0, by0, bx1, by1); c.drawRoundRect(r, 0.3f, 0.3f, p); p.clearShadowLayer()
            s.strokeWidth = 0.14f; s.color = 0xFFC9A24A.toInt()
            c.drawLine(bx0 + 0.6f, by0 + 0.9f, bx1 - 0.6f, by0 + 0.9f, s); c.drawLine(bx0 + 0.6f, by1 - 0.9f, bx1 - 3.6f, by1 - 0.9f, s)
            c.drawLine(bx1 - 3.6f, by1 - 0.9f, bx1 - 3f, by0 + 0.9f, s)
            for (i in 0 until 3) { val qx = bx0 + 1.2f + i * 1.6f; fill(0xFF202020.toInt()); r.set(qx, by0 + 1.4f, qx + 1f, by0 + 2.0f); c.drawRect(r, p)
                fill(0xFFB9BEC4.toInt()); c.drawRect(qx - 0.15f, by0 + 1.4f, qx + 0.1f, by0 + 2.0f, p); c.drawRect(qx + 0.9f, by0 + 1.4f, qx + 1.15f, by0 + 2.0f, p) }
            fill(0xFF2D5BA8.toInt()); r.set(bx1 - 2.6f, by0 + 0.5f, bx1 - 0.6f, by1 - 0.5f); c.drawRoundRect(r, 0.2f, 0.2f, p)
            p.shader = RadialGradient(bx1 - 1.7f, by0 + 1.5f, 1f, 0xFFF3D99B.toInt(), 0xFF8A6A2E.toInt(), Shader.TileMode.CLAMP); c.drawCircle(bx1 - 1.6f, (by0 + by1) / 2, 0.6f, p); p.shader = null
            s.strokeWidth = 0.14f; s.color = 0xFF3B2E17.toInt(); c.drawLine(bx1 - 2f, (by0 + by1) / 2, bx1 - 1.2f, (by0 + by1) / 2, s)
            for (qx in floatArrayOf(mx - 1.4f, mx + 1.4f)) { fill(0xFFD9C08A.toInt()); c.drawCircle(qx, by1 - 0.9f, 0.35f, p) }
        }
        p.shader = RadialGradient(px - 0.5f, py - 0.5f, 2.2f, 0xFFF3D99B.toInt(), 0xFF8A6A2E.toInt(), Shader.TileMode.CLAMP); c.drawCircle(px, py, 1.7f, p); p.shader = null
        fill(0xFF3B2E17.toInt()); c.drawCircle(px, py, 0.5f, p)
        // ---- the reel gear train
        if (e < 6f) { c.restore(); return }
        val gx = end + e * 0.5f
        fun gear(x: Float, y: Float, rad: Float, teeth: Int, body: Int, rim: Int, ang: Float) {
            c.save(); c.translate(x, y); c.rotate(ang * 57.3f)
            fill(Color.BLACK.a(0.45f)); c.drawCircle(0.4f, 0.7f, rad + 0.4f, p)
            fill(rim)
            for (i in 0 until teeth) { c.save(); c.rotate(i * 360f / teeth); c.drawRect(-0.35f, -rad - 0.5f, 0.35f, -rad + 0.3f, p); c.restore() }
            p.shader = RadialGradient(-rad * 0.3f, -rad * 0.3f, rad * 1.3f, body, rim, Shader.TileMode.CLAMP); c.drawCircle(0f, 0f, rad, p); p.shader = null
            s.strokeWidth = 0.22f; s.color = 0x33000000; c.drawCircle(0f, 0f, rad * 0.62f, s)
            for (i in 0 until 3) { c.save(); c.rotate(i * 120f); c.drawLine(0f, rad * 0.25f, 0f, rad * 0.6f, s); c.restore() }
            fill(0xFF6E757C.toInt()); c.drawCircle(0f, 0f, 0.55f, p)
            c.restore()
        }
        val gr = min(e * 0.26f, 5.2f)
        gear(gx, -14f, gr, 22, 0xFFF1EFE8.toInt(), 0xFFBDB8AA.toInt(), Deck.angL)
        gear(gx + gr * 0.25f, -14f + gr + gr * 0.62f + 0.6f, gr * 0.62f, 14, 0xFFF0D392.toInt(), 0xFF9A7A3A.toInt(), -Deck.angL * 1.6f)
        gear(gx, 12f, gr, 22, 0xFFF1EFE8.toInt(), 0xFFBDB8AA.toInt(), Deck.angR)
        // the leaf spring that presses a cassette down, screwed to the floor
        s.strokeWidth = 1.4f; s.color = 0xFFB08A4E.toInt(); s.strokeCap = Paint.Cap.ROUND
        path.reset(); path.moveTo(end + 0.6f, 24f); path.quadTo(gx, 30f, end + e * 0.85f, 27f); c.drawPath(path, s)
        s.strokeWidth = 0.3f; s.color = 0x66FFF1C9; c.drawPath(path, s); s.strokeCap = Paint.Cap.BUTT
        c.restore()
        // the screws, upright on screen
        val q1 = G.at(end + e * 0.85f, 27f); screw(c, q1.x, q1.y, 1.2f * G.k, 30f)
        val q2 = G.at(mx - mr - 0.6f, my); val q3 = G.at(mx + mr + 0.6f, my)
        screw(c, q2.x, q2.y, 0.9f * G.k, 10f); screw(c, q3.x, q3.y, 0.9f * G.k, 50f)
    }

    private val SEG = mapOf('0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc", '5' to "afgcd",
        '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg")

    private fun seg7(c: Canvas, ch: Char, x: Float, y: Float, w: Float, h: Float, on: Int, off: Int) {
        val th = w * 0.17f; val hh = h / 2
        val segs = mapOf(
            'a' to floatArrayOf(x + th * 0.6f, y, w - th * 1.2f, th), 'd' to floatArrayOf(x + th * 0.6f, y + h - th, w - th * 1.2f, th),
            'g' to floatArrayOf(x + th * 0.6f, y + hh - th / 2, w - th * 1.2f, th),
            'f' to floatArrayOf(x, y + th * 0.6f, th, hh - th * 0.9f), 'b' to floatArrayOf(x + w - th, y + th * 0.6f, th, hh - th * 0.9f),
            'e' to floatArrayOf(x, y + hh + th * 0.3f, th, hh - th * 0.9f), 'c' to floatArrayOf(x + w - th, y + hh + th * 0.3f, th, hh - th * 0.9f),
        )
        val lit = SEG[ch] ?: ""
        c.save(); c.skew(-0.08f, 0f); c.translate(h * 0.04f + y * 0.08f, 0f)
        for ((k, v) in segs) { fill(if (lit.contains(k)) on else off); r.set(v[0], v[1], v[0] + v[2], v[1] + v[3]); c.drawRoundRect(r, th * 0.45f, th * 0.45f, p) }
        c.restore()
    }

    // ---- the shelf -----------------------------------------------------------------------------------
    class Slot(val tape: Tape, val index: Int, val rect: RectF)

    /**
     * Inside of the door when the phone is open: the shelf is kept here. Full-bleed (13 Nov 2026),
     * it is the back of the face: the face's own brushed metal runs round the rim, and inside it a
     * moulded panel, chamfered where it steps down, screwed at its corners, with the moulded groove
     * along the hinge side where the index lives.
     */
    /** The tape's scale on the open screen (px per mm), so the door's bezel matches the body's; 0 for none. */
    var bezelK = 0f

    fun doorInside(c: Canvas, area: RectF, hingeRight: Boolean, rad: Float = dp(18f), hingeBottom: Boolean = false) {
        val F = finish()
        // 11 Dec 2026: the door's inside wears the body's bezel, frame for frame, so the open Walkman is one
        // outline: two lids in one black frame either side of the crease, the shelf's tray cut into the door's
        if (rad == 0f && bezelK > 0f) { bezel(c, area, bezelK, F, !hingeBottom); return }
        val inside = F.inside
        if (rad > 0f) {
            p.shader = LinearGradient(area.left, area.top, area.right, area.bottom, inside[0], inside[1], Shader.TileMode.CLAMP)
            c.drawRoundRect(area, rad, rad, p); p.shader = null
        } else {
            // the rim: the face's metal, brushed as the lid is
            fill(F.lid[1]); c.drawRect(area, p)
            metal(c, area, 0f, intArrayOf(F.lid[0], F.lid[1], F.stops[2]), !hingeBottom, F.lacquer, F.aniso)
        }
        val rimO = if (rad > 0f) 0f else dp(12f); val rimH = if (rad > 0f) 0f else dp(5f)
        // [hingeBottom]: the phone on its side, the door below the crease, so its hinge edge is its top
        val P = RectF(
            area.left + (if (!hingeBottom && !hingeRight) rimH else rimO),
            area.top + (if (hingeBottom) rimH else rimO),
            area.right - (if (hingeRight && !hingeBottom) rimH else rimO),
            area.bottom - rimO)
        val pr = if (rad > 0f) rad else dp(14f)
        if (rad == 0f) {
            // the step down from rim to panel: dark where it faces away from the light, lit where it faces it
            fill(Color.BLACK.a(0.55f)); r.set(P.left - dp(1.5f), P.top - dp(1.5f), P.right + dp(1f), P.bottom + dp(1f)); c.drawRoundRect(r, pr + dp(1.5f), pr + dp(1.5f), p)
        }
        p.shader = LinearGradient(P.left, P.top, P.right, P.bottom, inside[0], inside[1], Shader.TileMode.CLAMP)
        c.drawRoundRect(P, pr, pr, p); p.shader = null
        c.save(); path.reset(); path.addRoundRect(P, pr, pr, Path.Direction.CW); c.clipPath(path)
        // fine moulding ribs
        s.strokeWidth = 1f; s.color = 0x09FFFFFF
        var yy = P.top + dp(14f); val step = dp(7f)
        while (yy < P.bottom) { c.drawLine(P.left, yy, P.right, yy, s); yy += step }
        if (rad == 0f) {
            // the rim's shadow falling onto the panel
            p.shader = LinearGradient(0f, P.top, 0f, P.top + dp(16f), Color.BLACK.a(0.45f), 0, Shader.TileMode.CLAMP); c.drawRect(P, p)
            p.shader = LinearGradient(P.left, 0f, P.left + dp(12f), 0f, Color.BLACK.a(0.35f), 0, Shader.TileMode.CLAMP); c.drawRect(P, p)
            p.shader = null
        }
        // The trim along the hinge edge: one moulded groove, where the index lives
        if (!hingeBottom) {
            val gx = if (hingeRight) P.right - dp(14f) else P.left + dp(14f)
            s.strokeWidth = dp(1f); s.color = 0x33000000; c.drawLine(gx, P.top + dp(20f), gx, P.bottom - dp(20f), s)
            s.color = 0x14FFFFFF; c.drawLine(gx + dp(1f), P.top + dp(20f), gx + dp(1f), P.bottom - dp(20f), s)
        }
        c.restore()
        if (rad == 0f) {
            s.strokeWidth = dp(1f); s.shader = LinearGradient(P.left, P.top, P.right, P.bottom, intArrayOf(Color.BLACK.a(0.6f), Color.WHITE.a(0.28f)), null, Shader.TileMode.CLAMP)
            c.drawRoundRect(P, pr, pr, s); s.shader = null
            // the panel's screws, in the outer rim, clear of the screen's rounded corners and the camera
            val q = dp(6f)
            val pts = if (hingeBottom) listOf(area.left + area.width() * 0.25f to area.bottom - q, area.left + area.width() * 0.75f to area.bottom - q)
                else { val ox = if (hingeRight) area.left + q else area.right - q; listOf(ox to area.top + area.height() * 0.25f, ox to area.top + area.height() * 0.75f) }
            for ((sx, sy) in pts) screw(c, sx, sy, dp(3f), (sx + sy) % 90f)
        }
    }

    /**
     * The index in the door's trim (Giulietta): letters only appear as the thumb reaches the edge,
     * the one under it swelling, and blend back when the touch is broken.
     */
    fun indexRail(c: Canvas, rail: RectF, letters: List<Char>, wake: Float, current: Char?) {
        if (wake < 0.01f || letters.isEmpty()) return
        fill(0xFF0D1014.toInt().a(0.5f * wake)); c.drawRoundRect(rail, rail.width() / 2, rail.width() / 2, p)
        val step = rail.height() / letters.size
        val size = min(dp(13f), step * 0.86f)
        for ((i, ch) in letters.withIndex()) {
            val cy = rail.top + step * (i + 0.5f)
            val on = ch == current
            val sz = if (on) size * 1.9f else size
            val cx = rail.centerX() - if (on) dp(26f) * wake else 0f
            print(c, ch.toString(), cx, cy + sz * 0.35f, sz, (if (on) 0xFFFFAD33.toInt() else 0xFFDCE4EC.toInt()).a(wake), true, Paint.Align.CENTER)
        }
    }

    /** While the index is held, the letter you are on, written large across the shelf. */
    fun bigLetter(c: Canvas, area: RectF, ch: Char, a: Float) {
        if (a < 0.01f) return
        fill(0xFF0D1014.toInt().a(0.55f * a)); r.set(area.centerX() - dp(64f), area.centerY() - dp(64f), area.centerX() + dp(64f), area.centerY() + dp(64f))
        c.drawRoundRect(r, dp(24f), dp(24f), p)
        handwrite(c, ch.toString(), area.centerX(), area.centerY() + dp(30f), dp(96f), dp(200f), 0xFFF2EFE6.toInt().a(a), Paint.Align.CENTER)
    }

    /** [area] holds the tapes; [bg], when given, is the full-bleed panel behind them (square-cornered). */
    /**
     * The empty case (8 Dec 2026), in the cassette's millimetres, centred: a clear Norelco box lying on the shelf
     * with its tray side up. Through the tray shows the J-card inside, the very card the cover's window slides up
     * (the spine in the album's colour, the name and both sides' tracks in biro, a pencil tick by the one playing),
     * and over it the tray's moulding: the rails the shell lay between and the two hub posts it was locked on,
     * now holding nothing, their shadows on the card, with the box's hinge along its top edge.
     */
    private fun emptyCase(c: Canvas, tape: Tape, fade: Float) {
        val a = (fade * 255).toInt().coerceIn(0, 255)
        if (a < 255) c.saveLayerAlpha(-CW / 2 - 4f, -CH / 2 - 4f, CW / 2 + 4f, CH / 2 + 4f, a) else c.save()
        val box = RectF(-CW / 2 - 1.5f, -CH / 2 - 1f, CW / 2 + 1.5f, CH / 2 + 1f)
        val br = 2.4f
        // the box's shadow on the shelf, faint, as clear plastic throws
        fill(0x2E9FB0BF); p.setShadowLayer(3f, 0.4f, 1.6f, 0x80000000.toInt()); c.drawRoundRect(box, br, br, p); p.clearShadowLayer()
        // the J-card, folded into the box, inside the box's moulded rim
        val card = RectF(box.left + 2.6f, box.top + 2.6f, box.right - 2.6f, box.bottom - 2.6f)
        fill(CARD); c.drawRect(card, p)
        val spineH = card.height() * 0.13f
        val spine = RectF(card.left, card.top, card.right, card.top + spineH)
        fill(tape.card); c.drawRect(spine, p)
        val art = tape.art
        val hasArt = art != null && !tape.mix
        if (hasArt) { val q = spineH - 1.4f; r.set(spine.right - 0.7f - q, spine.top + 0.7f, spine.right - 0.7f, spine.top + 0.7f + q); c.drawBitmap(art!!, null, r, p) }
        fill(Color.BLACK.a(0.12f)); c.drawRect(card.left, spine.bottom, card.right, spine.bottom + 0.25f, p)
        val padX = card.width() * 0.04f
        handwrite(c, if (tape.mix) tape.album else tape.label, spine.left + padX, spine.bottom - spineH * 0.28f, spineH * 0.56f,
            spine.width() - padX * 2 - (if (hasArt) spineH else 0f), Color.WHITE)
        // both sides, a column each, ruled; the side and track in the deck ticked
        val now = if (tape === Deck.tape) Deck.current() else null
        val colW = (card.width() - padX * 3) / 2
        for ((ci, side) in listOf('A', 'B').withIndex()) {
            val x0 = card.left + padX + ci * (colW + padX)
            val top = spine.bottom + 1.6f
            print(c, "SIDE $side", x0, top + 2.6f, 2.4f, Color.BLACK.a(0.55f), true, Paint.Align.LEFT, 0.7f)
            val tracks = if (side == 'A') tape.a else tape.b
            val listTop = top + 4.4f
            val lineH = 5.2f
            val shown = min(tracks.size, ((card.bottom - 1.2f - listTop) / lineH).toInt())
            s.strokeWidth = 0.18f; s.color = Color.BLACK.a(0.14f)
            for (li in 0 until ((card.bottom - 1.2f - listTop) / lineH).toInt()) {
                val base = listTop + (li + 0.78f) * lineH
                c.drawLine(x0, base + lineH * 0.16f, x0 + colW, base + lineH * 0.16f, s)
            }
            for (ti in 0 until shown) {
                val tr = tracks[ti]
                val base = listTop + (ti + 0.78f) * lineH
                val playing = now != null && Deck.sideLetter == side && now.index == ti
                if (playing) tick(c, x0 - padX * 0.55f, base - lineH * 0.22f, lineH * 0.42f, 0f)
                handwrite(c, "${ti + 1}.", x0 + lineH * 0.5f, base, lineH * 0.62f, lineH, INK.a(if (playing) 1f else 0.8f), Paint.Align.RIGHT)
                handwrite(c, tr.title, x0 + lineH * 0.72f, base, lineH * 0.62f, colW - lineH * 0.72f, INK.a(if (playing) 1f else 0.8f))
            }
        }
        // the tray's plastic lies over the card: a cool film, so the card reads as behind it
        fill(0x1FC9D6E2); c.drawRect(card, p)
        // the tray's moulding over the card: the rails along the shell's long edges, the bar between the hubs
        for (ry in floatArrayOf(-CH / 2 + 1.2f, CH / 2 - 1.2f)) {
            r.set(-CW / 2 + 8f, ry - 0.7f, CW / 2 - 8f, ry + 0.7f)
            fill(Color.WHITE.a(0.10f)); c.drawRoundRect(r, 0.7f, 0.7f, p)
            s.strokeWidth = 0.22f; s.color = Color.WHITE.a(0.32f); c.drawLine(r.left, r.top, r.right, r.top, s)
            s.color = Color.BLACK.a(0.18f); c.drawLine(r.left, r.bottom, r.right, r.bottom, s)
        }
        r.set(-RDX + 6.5f, RY - 1.6f, RDX - 6.5f, RY + 1.6f)
        fill(Color.BLACK.a(0.10f)); c.save(); c.translate(0.5f, 1f); c.drawRoundRect(r, 1.6f, 1.6f, p); c.restore()
        fill(Color.WHITE.a(0.10f)); c.drawRoundRect(r, 1.6f, 1.6f, p)
        s.strokeWidth = 0.22f; s.color = Color.WHITE.a(0.3f); c.drawRoundRect(r, 1.6f, 1.6f, s)
        // the two hub posts, where the tape's hubs were held: clear, splined, standing off the card
        for (hx in floatArrayOf(-RDX, RDX)) {
            // its shadow on the card, crisp, as a post standing a few millimetres off it throws
            fill(Color.BLACK.a(0.22f)); c.drawCircle(hx + 0.9f, RY + 1.6f, 4.3f, p)
            // the post's top, clear, its rim catching the light above and dark below
            p.shader = RadialGradient(hx - 1.2f, RY - 1.2f, 5f, intArrayOf(Color.WHITE.a(0.35f), Color.WHITE.a(0.08f)), null, Shader.TileMode.CLAMP)
            c.drawCircle(hx, RY, 4.2f, p); p.shader = null
            r.set(hx - 4.2f, RY - 4.2f, hx + 4.2f, RY + 4.2f)
            s.strokeWidth = 0.4f; s.color = Color.WHITE.a(0.75f); c.drawArc(r, 190f, 140f, false, s)
            s.strokeWidth = 0.35f; s.color = Color.BLACK.a(0.45f); c.drawArc(r, 10f, 140f, false, s)
            // the splines that locked into the hub's teeth
            fill(Color.WHITE.a(0.55f))
            for (k in 0 until 6) { c.save(); c.translate(hx, RY); c.rotate(k * 60f + 30f); c.drawRect(2.4f, -0.35f, 3.6f, 0.35f, p); c.restore() }
            s.strokeWidth = 0.25f; s.color = Color.BLACK.a(0.3f); c.drawCircle(hx, RY, 2.2f, s)
        }
        // the box's hinge along its top edge: two knuckles moulded into its ends
        for (hx in floatArrayOf(-CW / 2 + 5f, CW / 2 - 5f)) {
            r.set(hx - 4f, box.top - 1.1f, hx + 4f, box.top + 1.5f)
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Color.WHITE.a(0.75f), Color.WHITE.a(0.25f), Color.WHITE.a(0.45f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(r, 1.3f, 1.3f, p); p.shader = null
            s.strokeWidth = 0.25f; s.color = Color.BLACK.a(0.45f); c.drawRoundRect(r, 1.3f, 1.3f, s)
            c.drawLine(hx, r.top + 0.3f, hx, r.bottom - 0.3f, s)   // where the lid's knuckle meets the tray's
        }
        // the clear plastic: a sheen across it, the box's edges lit above and dark below
        p.shader = LinearGradient(box.left, box.top, box.right, box.bottom, intArrayOf(Color.WHITE.a(0.16f), 0, Color.WHITE.a(0.07f), 0), floatArrayOf(0f, 0.3f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, br, br, p); p.shader = null
        s.strokeWidth = 0.6f; s.shader = LinearGradient(0f, box.top, 0f, box.bottom, Color.WHITE.a(0.7f), Color.WHITE.a(0.25f), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, br, br, s); s.shader = null
        // the rim's inner wall, where the tray steps down to the card: dark above, lit below
        r.set(card.left - 0.3f, card.top - 0.3f, card.right + 0.3f, card.bottom + 0.3f)
        s.strokeWidth = 0.45f; s.shader = LinearGradient(0f, r.top, 0f, r.bottom, Color.BLACK.a(0.45f), Color.WHITE.a(0.4f), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, 0.8f, 0.8f, s); s.shader = null
        c.restore()
    }

    private val SUEDE = 0xFF17171A.toInt()
    private var suedeBmp: Bitmap? = null
    private var suedeNero = false
    /** Nero's case is lined in black suede, its nap just short of the lid's black. */
    private val SUEDE_NERO = 0xFF080809.toInt()
    /** Charcoal suede (11 Dec 2026): a fine, random nap, matt, the light catching it only softly. */
    private fun suedeTex(): Bitmap = suedeBmp?.takeIf { suedeNero == finish().nero } ?: run {
        suedeNero = finish().nero
        val n = 128
        val rnd = java.util.Random(11)
        val px = IntArray(n * n) {
            val v = if (suedeNero) 0x08 + (rnd.nextGaussian() * 2.6).toInt().coerceIn(-8, 8) else 0x17 + (rnd.nextGaussian() * 3.2).toInt().coerceIn(-9, 9)
            Color.rgb(v, v, (v + if (suedeNero) 1 else 3).coerceAtMost(255))
        }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).also { suedeBmp = it }
    }

    private fun suede(c: Canvas, R0: RectF, rad: Float) {
        p.color = Color.BLACK; p.shader = BitmapShader(suedeTex(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        c.drawRoundRect(R0, rad, rad, p)
        // a soft sheen where the nap meets the light, the rest falling into shade
        p.shader = RadialGradient(R0.left + R0.width() * (0.3f + 0.2f * Light.x), R0.top + R0.height() * (0.2f + 0.1f * Light.y), max(R0.width(), R0.height()) * 0.9f,
            intArrayOf(Color.WHITE.a(0.05f), 0, Color.BLACK.a(0.3f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(R0, rad, rad, p); p.shader = null
        // the bevel's shadow on the lining
        p.shader = LinearGradient(0f, R0.top, 0f, R0.top + dp(10f), Color.BLACK.a(0.55f), 0, Shader.TileMode.CLAMP); c.drawRoundRect(R0, rad, rad, p)
        p.shader = LinearGradient(R0.left, 0f, R0.left + dp(8f), 0f, Color.BLACK.a(0.4f), 0, Shader.TileMode.CLAMP); c.drawRoundRect(R0, rad, rad, p)
        p.shader = null
    }

    /**
     * A tape's pocket in the suede (11 Dec 2026): pressed in, a little bigger than the shell, its upper and
     * left walls in shade, its lower lip catching the light, the nap darker where it is pressed.
     */
    private fun pocket(c: Canvas, rc: RectF) {
        val o = dp(4f)
        val P = RectF(rc.left - o, rc.top - o, rc.right + o, rc.bottom + o)
        val pr = dp(7f)
        fill(Color.BLACK.a(0.38f)); c.drawRoundRect(P, pr, pr, p)
        c.save(); path.reset(); path.addRoundRect(P, pr, pr, Path.Direction.CW); c.clipPath(path)
        p.color = Color.BLACK; p.shader = LinearGradient(0f, P.top, 0f, P.top + dp(9f), Color.BLACK.a(0.6f), 0, Shader.TileMode.CLAMP); c.drawRect(P, p)
        p.shader = LinearGradient(P.left, 0f, P.left + dp(7f), 0f, Color.BLACK.a(0.4f), 0, Shader.TileMode.CLAMP); c.drawRect(P, p)
        p.shader = null
        c.restore()
        s.strokeWidth = dp(1f); s.color = Color.WHITE.a(0.07f)
        r.set(P.left + dp(1f), P.top + dp(1.2f), P.right - dp(1f), P.bottom + dp(0.6f)); c.drawRoundRect(r, pr, pr, s)
    }

    /** Text in the studio's naming face, Italiana. */
    private fun markText(c: Canvas, text: String, x: Float, y: Float, size: Float, color: Int) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = mark; textSize = size; this.color = color; letterSpacing = 0.06f }
        c.drawText(text, x, y, tp)
    }

    fun shelf(c: Canvas, area: RectF, slots: List<Slot>, lean: FloatArray, header: Boolean, onDoor: Boolean, count: Int, scroll: Float = 0f, bg: RectF? = null, hingeBottom: Boolean = false, well: RectF? = null) {
        val fade = 1 - Deck.conc * 0.75f
        val panel = bg ?: area
        val rad = if (bg != null) 0f else dp(18f)
        if (onDoor) doorInside(c, panel, true, rad, hingeBottom) else { fill(0xFF13171C.toInt()); c.drawRoundRect(panel, rad, rad, p) }
        // 4 Dec 2026 (night), Mechack: scrolling, the tapes ran past the chassis, under the status bar and off
        // the door's foot, which looked like a fault. The shelf is a tray sunk into the door now, as tall as
        // the compartment and the battery bay opposite, top to top and foot to foot, and the tapes stay in it
        val clipR = well ?: panel
        val lux = well != null && bezelK > 0f
        // 12 Dec 2026: in the bezel, the tray's corners are the compartment's, so the two cuts match corner for corner
        val clipRad = if (lux) PlayerGeom.HOLE_R * bezelK else if (well != null) dp(10f) else rad
        if (well != null) {
            if (lux) {
                // 11 Dec 2026, Mechack: the shelf looked cheap. It is a case now, as a watchmaker lines one: the
                // tray cut through the door's lid with the lid's own polished bevel, as the compartment opposite
                // is, and lined in charcoal suede, soft and matt, the tapes each resting in a pocket of their own
                val lip = PlayerGeom.LIP * bezelK
                val O = RectF(well.left - lip, well.top - lip, well.right + lip, well.bottom + lip)
                cut(c, O, clipRad + lip, finish())
                suede(c, well, clipRad)
            } else {
                fill(0xFF0E1216.toInt()); c.drawRoundRect(well, clipRad, clipRad, p)
                shade(LinearGradient(0f, well.top, 0f, well.top + dp(14f), Color.BLACK.a(0.5f), 0, Shader.TileMode.CLAMP))
                c.drawRoundRect(well, clipRad, clipRad, p); p.shader = null
                s.strokeWidth = dp(1.2f); s.color = Color.WHITE.a(0.3f)
                r.set(well.left, well.top + dp(0.8f), well.right, well.bottom + dp(0.8f)); c.drawRoundRect(r, clipRad, clipRad, s)
                s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.6f); c.drawRoundRect(well, clipRad, clipRad, s)
            }
        }
        c.save(); path.reset(); path.addRoundRect(clipR, clipRad, clipRad, Path.Direction.CW); c.clipPath(path)
        if (header) {
            // The heading scrolls away with the tapes rather than sliding under them
            val pad = dp(18f)
            c.save(); c.translate(0f, -scroll)
            if (lux) {
                // set as the case's maker would: the name in the studio's Italiana, the count in tracked capitals,
                // both in champagne, a hairline between them
                val gold = 0xFFD9BB86.toInt()
                markText(c, "The Shelf", area.left + pad, area.top + dp(40f), dp(26f), gold.a(fade))
                s.strokeWidth = dp(0.7f); s.color = gold.a(0.45f * fade)
                c.drawLine(area.left + pad, area.top + dp(50f), area.left + pad + dp(64f), area.top + dp(50f), s)
                print(c, "$count ${if (count == 1) "TAPE" else "TAPES"}", area.left + pad, area.top + dp(64f), dp(10f),
                    gold.a(0.8f * fade), true, Paint.Align.LEFT, dp(10f) * 0.3f)
            } else {
                print(c, "THE SHELF", area.left + pad, area.top + dp(30f), dp(13f),
                    (if (onDoor) 0xFFB9C8D6.toInt() else 0xFF8D98A5.toInt()).a(fade), true, Paint.Align.LEFT, dp(13f) * 0.24f)
                handwrite(c, "$count ${if (count == 1) "tape" else "tapes"}", area.left + pad, area.top + dp(56f), dp(22f), area.width(), 0xFFC9D1D9.toInt().a(fade))
            }
            c.restore()
        }
        // each tape's pocket, pressed into the suede
        if (lux) for (sl in slots) {
            val rc = sl.rect
            if (rc.top > area.bottom || rc.bottom < area.top) continue
            pocket(c, rc)
        }
        val inDeck = Deck.tape
        val pending = Deck.pending
        for (sl in slots) {
            val rc = sl.rect
            if (rc.top > area.bottom || rc.bottom < area.top) continue
            c.save()
            c.translate(rc.centerX(), rc.centerY() + lean.getOrElse(sl.index) { 0f })
            if (sl.tape === inDeck || sl.tape === pending || sl.tape === carried) {
                // 8 Dec 2026, Mechack: the playing tape's place on the shelf was a bare card in a dashed outline, an
                // afterthought with no tie to the tape. It is the tape's own case now, left where the tape was taken
                // from: the empty clear box, seen through its tray, holding the same J-card the cover's window shows
                val kk = rc.width() / (CW + 4)
                c.save(); c.scale(kk, kk)
                emptyCase(c, sl.tape, fade)
                c.restore()
            } else if (sl.tape === Library.BLANK) {
                // a blank, still in its cellophane: clear shell, a label waiting for a name
                val kk = rc.width() / (CW + 4)
                c.save(); c.scale(kk, kk)
                cassette(c, sl.tape, false, fade)
                c.restore()
                if (!lux) {
                    s.strokeWidth = dp(1f); s.color = 0x47FFFFFF; s.pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
                    r.set(-rc.width() / 2 - dp(3f), -rc.height() / 2 - dp(3f), rc.width() / 2 + dp(3f), rc.height() / 2 + dp(3f)); c.drawRoundRect(r, dp(8f), dp(8f), s); s.pathEffect = null
                }
                p.shader = LinearGradient(-rc.width() / 2, -rc.height() / 2, rc.width() / 2, rc.height() / 2,
                    intArrayOf(Color.WHITE.a(0.14f), 0, Color.WHITE.a(0.06f), 0), floatArrayOf(0f, 0.3f, 0.55f, 1f), Shader.TileMode.CLAMP)
                r.set(-rc.width() / 2, -rc.height() / 2, rc.width() / 2, rc.height() / 2); c.drawRoundRect(r, dp(5f), dp(5f), p); p.shader = null
            } else {
                val kk = rc.width() / (CW + 4)
                c.scale(kk, kk)
                cassette(c, sl.tape, false, fade)
            }
            c.restore()
        }
        // 6 Dec 2026, Mechack: scrolling, the tapes ran under the tray's edges as if cut off. The tray's
        // lips now overhang them: a shadow cast down from the top lip and up from the foot, over the tapes,
        // so they slide under the lips into the tray, as into a real drawer
        if (well != null) {
            val sh = dp(26f)
            val ground = if (lux) (if (finish().nero) SUEDE_NERO else SUEDE) else 0xFF0E1216.toInt()
            shade(LinearGradient(0f, well.top, 0f, well.top + sh, intArrayOf(ground, ground.a(0.55f), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP))
            c.drawRect(well.left, well.top, well.right, well.top + sh, p)
            shade(LinearGradient(0f, well.bottom, 0f, well.bottom - sh, intArrayOf(ground, ground.a(0.55f), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP))
            c.drawRect(well.left, well.bottom - sh, well.right, well.bottom, p); p.shader = null
        }
        c.restore()
        if (well != null && lux) {
            // the bevel's foot over the suede: a fine dark line
            s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.6f); c.drawRoundRect(well, clipRad, clipRad, s)
        } else if (well != null) {
            // the lips themselves, drawn over: a lit top edge and a shaded foot
            s.strokeWidth = dp(1.2f); s.color = Color.WHITE.a(0.3f)
            r.set(well.left, well.top + dp(0.8f), well.right, well.bottom + dp(0.8f)); c.drawRoundRect(r, dp(10f), dp(10f), s)
            s.strokeWidth = dp(1f); s.color = Color.BLACK.a(0.6f); c.drawRoundRect(well, dp(10f), dp(10f), s)
        }
    }
}
