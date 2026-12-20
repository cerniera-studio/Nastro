package com.fergusonconsultancy.nastro

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowManager
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {
    private lateinit var stage: StageView
    private lateinit var sheet: SettingsSheet
    private lateinit var mix: MixtapeSheet

    private val audioPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Crash.install(this)
        Deck.init(this)
        // Full-bleed: the player's metal runs under the status and navigation bars
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        window.setDecorFitsSystemWindows(false)
        @Suppress("DEPRECATION") window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        stage = StageView(this)
        stage.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        stage.onAskPermission = { requestPermissions(arrayOf(audioPermission), 1) }
        // Settings that change the shelf rebuild it; the tape in the deck stays where it is
        sheet = SettingsSheet(this) {
            Library.reload(this) { Deck.relink(); stage.libraryChanged() }
        }
        stage.onOpenSettings = { sheet.show() }
        // Mixtapes: the blank at the head of the shelf makes one; holding one writes on it again
        mix = MixtapeSheet(this) { id, deleted ->
            Library.refreshMixtapes(id, deleted)
            stage.libraryChanged()
        }
        stage.onNewMixtape = { if (Library.loaded) mix.open(null) }
        stage.onEditMixtape = { t -> if (Library.loaded) mix.open(t) }
        mix.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            v.setPadding(b.left, b.top, b.right, maxOf(b.bottom, ime.bottom)); insets
        }
        sheet.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom); insets
        }
        val root = android.widget.FrameLayout(this)
        root.addView(stage)
        root.addView(sheet)
        root.addView(mix)
        setContentView(root)
        immersive()

        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                if (mix.showing) mix.cancel() else if (sheet.showing) sheet.hide() else if (!stage.back()) finish()
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // Asked alongside music access on first run, so the tape can carry on with the screen off
        }
        start()
        Crash.report(this)
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) testHooks(root)
    }

    /**
     * 5 Dec 2026, Mechack: no notification bar over the player. The status bar is hidden while Nastro is in
     * front; a swipe down from the top edge shows it for a moment and it hides again by itself.
     */
    private fun immersive() {
        window.insetsController?.let {
            it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.statusBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    // ---- Debug builds only, for the windows test (19 Nov 2026) ----------------------------------

    private val testLoop = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * --es play first: once the library is in, put its first tape in the deck and press play.
     * Every half second, files/deck.json records the deck's mode, whether sound is playing, where
     * in the track it is, and the window's size, so the test can see playback carry on through a
     * turn, a resize and another app taking focus.
     */
    private fun testHooks(root: android.view.View) {
        var wantPlay = intent?.getStringExtra("play") == "first"
        intent?.removeExtra("play")
        // --es eject 1: once a tape is in, set it back on the shelf (11 Dec 2026), for the emptied deck's picture
        var wantEject = intent?.getStringExtra("eject") == "1"
        intent?.removeExtra("eject")
        // --es tilt <x>,<y>: the light as if the phone were tilted (20 Dec 2026); the emulator's sensors don't move it
        intent?.getStringExtra("tilt")?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 }?.let { (tx, ty) -> root.postDelayed({ Light.pose(tx, ty) }, 1500) }
        var said = ""
        val tick = object : Runnable {
            override fun run() {
                val now = "loaded=${Library.loaded} tapes=${Library.tapes.size} songs=${Library.songs.size} " +
                    "permission=${checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED} deck=${Deck.tape?.album} mode=${Deck.mode} playing=${Audio.isPlaying()}"
                if (now != said) { said = now; android.util.Log.i("NastroTest", now) }
                if (wantPlay && Library.loaded) {
                    val t = Library.tapes.firstOrNull { it !== Library.BLANK }
                    when {
                        t == null -> {}
                        Deck.tape?.albumId != t.albumId -> Deck.load(t, true)
                        Deck.mode == Deck.Mode.STOP -> Deck.press(Deck.Key.PLAY)
                        else -> wantPlay = false
                    }
                }
                if (wantEject && !wantPlay && Deck.tape != null && Deck.pending == null) { Deck.eject(); wantEject = false }
                runCatching {
                    java.io.File(filesDir, "deck.json").writeText("{\"mode\": \"${Deck.mode}\", \"playing\": ${Audio.isPlaying()}, " +
                        "\"pos\": ${Audio.positionSecs()}, \"held\": ${Deck.held}, \"clock\": ${android.os.SystemClock.uptimeMillis()}, " +
                        "\"track\": ${Deck.current().index}, \"start\": ${Audio.track?.start ?: -1.0}, \"side\": \"${Deck.sideLetter}\", " +
                        "\"tapes\": ${Library.tapes.count { it !== Library.BLANK }}, \"view\": [${root.width}, ${root.height}]}")
                }
                testLoop.postDelayed(this, 500)
            }
        }
        testLoop.post(tick)
    }

    override fun onDestroy() { testLoop.removeCallbacksAndMessages(null); super.onDestroy() }

    @Deprecated("Pre-33 back handling")
    override fun onBackPressed() {
        if (mix.showing) mix.cancel() else if (sheet.showing) sheet.hide() else if (!stage.back()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun start() {
        if (checkSelfPermission(audioPermission) != PackageManager.PERMISSION_GRANTED) {
            stage.needsPermission = true; stage.invalidate(); return
        }
        stage.needsPermission = false
        if (Library.loaded) { Deck.restore(); stage.libraryChanged(); return }
        Library.load(this) {
            Deck.restore()
            stage.libraryChanged()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            }
            start()
        }
    }

    override fun onResume() { super.onResume(); stage.invalidate() }
    override fun onPause() { Deck.save(); super.onPause() }
}
