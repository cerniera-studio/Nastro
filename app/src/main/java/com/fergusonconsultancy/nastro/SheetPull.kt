package com.fergusonconsultancy.nastro

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * A sheet that pulls down to close (3 Dec 2026, the same behaviour as the Cerniera Kit's sheets).
 * The full-screen frame holding the sheet hands every touch to [dispatch] from its own
 * dispatchTouchEvent, so the pull is seen before any child takes the touch: from the handle, the
 * title, blank space, or a list or body that is scrolled to its top. A body scrolled down hands on
 * to the pull once the finger brings it back to the top. Released past a third of the sheet's height,
 * or flicked, it closes; otherwise it settles back.
 *
 * [mayPull] gets the touch in screen coordinates and says whether a downward pull there should move
 * the sheet (false over anything still able to scroll up).
 */
class SheetPull(
    private val frame: View,
    private val sheet: () -> View,
    private val mayPull: (rawX: Float, rawY: Float) -> Boolean,
    private val close: () -> Unit,
) {
    private val slop = ViewConfiguration.get(frame.context).scaledTouchSlop
    private val flingMin = ViewConfiguration.get(frame.context).scaledMinimumFlingVelocity * 6
    private var downX = 0f
    private var downY = 0f
    private var startY = 0f
    private var inside = false
    private var allowed = false
    private var dragging = false
    private var vt: VelocityTracker? = null

    private fun within(x: Float, y: Float): Boolean {
        val s = sheet(); val at = IntArray(2); s.getLocationOnScreen(at)
        return x >= at[0] && x <= at[0] + s.width && y >= at[1] && y <= at[1] + s.height
    }

    private fun track(e: MotionEvent) {
        val raw = MotionEvent.obtain(e); raw.setLocation(e.rawX, e.rawY); vt?.addMovement(raw); raw.recycle()
    }

    /** The scrim fades as the sheet goes down. */
    private fun dim(f: Float) { frame.background?.alpha = (255 * f.coerceIn(0f, 1f)).toInt() }

    fun dispatch(e: MotionEvent, pass: (MotionEvent) -> Boolean): Boolean {
        val s = sheet()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; dragging = false
                inside = within(e.rawX, e.rawY)
                allowed = inside && mayPull(e.rawX, e.rawY)
                vt?.recycle(); vt = VelocityTracker.obtain(); track(e)
            }
            MotionEvent.ACTION_MOVE -> {
                track(e)
                if (dragging) {
                    val d = e.rawY - startY
                    s.translationY = if (d >= 0f) d else d / 6f
                    dim(1f - s.translationY.coerceAtLeast(0f) / s.height.coerceAtLeast(1))
                    return true
                }
                if (inside && !allowed && mayPull(e.rawX, e.rawY)) { allowed = true; downX = e.rawX; downY = e.rawY }
                val dy = e.rawY - downY
                if (allowed && dy > slop && dy > abs(e.rawX - downX)) {
                    dragging = true; startY = e.rawY
                    s.animate().cancel()
                    val cancel = MotionEvent.obtain(e); cancel.action = MotionEvent.ACTION_CANCEL
                    pass(cancel); cancel.recycle()
                    frame.parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> if (dragging) {
                vt?.computeCurrentVelocity(1000)
                val v = vt?.yVelocity ?: 0f
                vt?.recycle(); vt = null; dragging = false
                if (s.translationY > s.height / 3f || v > flingMin) { frame.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); close() }
                else { s.animate().translationY(0f).setDuration(260).start(); dim(1f) }
                return true
            }
            MotionEvent.ACTION_CANCEL -> if (dragging) {
                vt?.recycle(); vt = null; dragging = false
                s.animate().translationY(0f).setDuration(260).start(); dim(1f)
                return true
            }
        }
        return pass(e)
    }

    /** Ready for the next opening: the scrim at full strength. */
    fun reset() = dim(1f)

    companion object {
        /** The handle: a short rounded bar at the top of the sheet; a tap on it closes the sheet too. */
        fun handle(frame: View, colour: Int, close: () -> Unit): View {
            val d = frame.resources.displayMetrics.density
            return FrameLayout(frame.context).apply {
                contentDescription = "Close"
                setOnClickListener { close() }
                addView(View(context).apply { background = GradientDrawable().apply { setColor(colour); cornerRadius = 2 * d } },
                    FrameLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt(), Gravity.CENTER))
            }
        }

        /** Whether a view under the touch can still scroll up; a pull there scrolls it instead. */
        fun scrollsUp(v: View, rawX: Float, rawY: Float): Boolean {
            if (!v.isShown) return false
            val at = IntArray(2); v.getLocationOnScreen(at)
            val over = rawX >= at[0] && rawX <= at[0] + v.width && rawY >= at[1] && rawY <= at[1] + v.height
            return over && v.canScrollVertically(-1)
        }
    }
}
