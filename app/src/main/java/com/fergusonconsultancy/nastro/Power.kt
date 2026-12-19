package com.fergusonconsultancy.nastro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock

/**
 * The phone's own battery, as Nastro's (3 Dec 2026). Mechack: show the phone's charge on Nastro's
 * battery, and how long it has left to play.
 *
 * The playing time is learned, not guessed from a spec: each time the charge falls a step while a tape
 * has played the whole time on battery, that step's rate is folded into a running average, kept
 * between sessions. Until enough has been learned, a starting rate stands in (an estimate, not a
 * measurement), and the time is shown as approximate either way.
 */
object Power {
    /** Charge, 0 to 1; negative until the phone has said. */
    var level = -1f; private set
    var charging = false; private set

    // a starting rate, in charge per hour, before any has been learned (estimate: a phone playing
    // music with its screen mostly off; refined by what this phone actually does)
    private const val START_RATE = 0.06f
    private var rate = START_RATE
    private var learned = 0             // steps folded in so far
    private var lastLevel = -1f
    private var lastAt = 0L
    private var playedThrough = false   // a tape played the whole time since the last step

    private var started = false
    private val listeners = mutableListOf<() -> Unit>()
    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = take(c, i)
    }

    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        val sp = app.getSharedPreferences("nastro_power", Context.MODE_PRIVATE)
        rate = sp.getFloat("rate", START_RATE); learned = sp.getInt("learned", 0)
        app.registerReceiver(rx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { take(app, it) }
        Deck.listen { if (Deck.mode != Deck.Mode.PLAY || Deck.held) playedThrough = false }
    }

    private fun take(c: Context, i: Intent) {
        val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (l < 0 || sc <= 0) return
        val lv = l.toFloat() / sc
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val ch = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        val now = SystemClock.elapsedRealtime()
        if (lv < lastLevel && !ch && !charging && playedThrough && lastAt > 0L) {
            val h = (now - lastAt) / 3_600_000f
            if (h > 0.01f && h < 3f) {
                val r = (lastLevel - lv) / h
                if (r in 0.005f..0.6f) {
                    // a running average that settles after a few dozen steps but keeps following the phone
                    val w = 1f / minOf(learned + 2, 24)
                    rate += (r - rate) * w; learned++
                    c.applicationContext.getSharedPreferences("nastro_power", Context.MODE_PRIVATE).edit()
                        .putFloat("rate", rate).putInt("learned", learned).apply()
                }
            }
        }
        if (lv != lastLevel || ch != charging) {
            lastLevel = lv; lastAt = now
            playedThrough = Deck.mode == Deck.Mode.PLAY && !Deck.held
        }
        val changed = lv != level || ch != charging
        level = lv; charging = ch
        if (changed) listeners.toList().forEach { it() }
    }

    /** Hours of play left at the learned rate, or null before the charge is known. */
    fun hoursLeft(): Float? = if (level < 0f) null else level / rate.coerceAtLeast(0.005f)

    /** "about 14h 20m of play"; rounded to ten minutes, as it is an estimate. */
    fun playText(): String? {
        val h = hoursLeft() ?: return null
        val mins = ((h * 60f) / 10f).toInt() * 10
        return if (mins >= 60) "≈ ${mins / 60}h ${"%02d".format(mins % 60)}m of play" else "≈ ${mins}m of play"
    }
}
