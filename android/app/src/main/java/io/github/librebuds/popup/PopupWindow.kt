/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
    Modified for LibreBuds (2026): adapted to FreeBuds; see NOTICE.
*/


package io.github.librebuds.popup

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.graphics.drawable.Animatable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ProgressBar
import android.graphics.drawable.GradientDrawable
import io.github.librebuds.ui.components.ProductArt
import io.github.librebuds.ui.components.ProductScene
import io.github.librebuds.ui.components.RealtimeProductView
import io.github.librebuds.ui.theme.SurfacePalette
import androidx.core.graphics.get
import io.github.librebuds.LibreBudsApp
import io.github.librebuds.R
import io.github.librebuds.ui.model.Battery
import io.github.librebuds.ui.model.BatteryComponent
import io.github.librebuds.ui.model.BatteryStatus
import io.github.librebuds.state.BudsState
import io.github.librebuds.ui.model.NoiseControlMode
import io.github.librebuds.ui.model.quickNoiseButtons
import io.github.librebuds.ui.model.quickNoiseModes
import io.github.librebuds.ui.model.matchesNoiseTarget
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The case-open popup: a card at the bottom of the screen with the model name, its artwork and the
 * left/right/case battery and noise controls for an existing connection. It never connects to or takes over the earbuds.
 * All calls must come from the main thread.
 */
@SuppressLint("InflateParams", "ClickableViewAccessibility")
class PopupWindow(
    context: Context,
    private val onCloseCallback: () -> Unit = {}
) : CasePopup {
    // A receiver's context is a restricted wrapper; the application context outlives it.
    private val context: Context = context.applicationContext
    private val mView: View
    private var isClosing = false
    private var autoCloseHandler = Handler(Looper.getMainLooper())
    private var autoCloseRunnable: Runnable? = null
    private var stateCollector: Job? = null
    private var model: PopupModel? = null
    private var clip: ClipPlayer? = null
    private val productAnimators = mutableListOf<ObjectAnimator>()
    private var switchingMode = false

    override val isOpen: Boolean
        get() = mView.parent != null && !isClosing

    /** The profile of the earbuds this popup shows, once opened. */
    override val profileId: String?
        get() = model?.profileId

    @Suppress("DEPRECATION")
    private val mParams: WindowManager.LayoutParams = WindowManager.LayoutParams().apply {
        height = WindowManager.LayoutParams.WRAP_CONTENT
        val displayMetrics = this@PopupWindow.context.resources.displayMetrics
        val screenWidthDp = displayMetrics.widthPixels / displayMetrics.density
        width = if (screenWidthDp >= 600) {
            (400 * displayMetrics.density).toInt()
        } else {
            WindowManager.LayoutParams.MATCH_PARENT
        }
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        dimAmount = 0.18f
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or
            // The clip plays on a TextureView, which draws nothing without hardware acceleration.
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
    }

    private val mWindowManager: WindowManager

    init {
        val layoutInflater = this.context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        mView = layoutInflater.inflate(R.layout.popup_window, null)
        mParams.x = 0
        mParams.y = (12 * this.context.resources.displayMetrics.density).toInt()

        mView.setOnClickListener {
            close()
        }

        mView.findViewById<ImageButton>(R.id.close_button).setOnClickListener {
            close()
        }

        // A tap on the dimmed area above the card arrives as ACTION_OUTSIDE (FLAG_WATCH_OUTSIDE_TOUCH).
        mView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                close()
                true
            } else {
                false
            }
        }
        mWindowManager = this.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    /** Shows the popup; returns false when the window could not be added (for example, the overlay permission was revoked). */
    fun open(model: PopupModel, art: PopupArt): Boolean {
        try {
            if (mView.windowToken == null && mView.parent == null && !isClosing) {
                this.model = model
                mView.findViewById<TextView>(R.id.name).text = model.title
                showStatus(model.connected)
                showBatteries(model.batteries)
                applyPalette()
                showProduct(model)
                mView.findViewById<View>(R.id.quick_noise_row).visibility = View.GONE

                // Off screen until the slide-in starts, so the first frame never shows the card in place.
                mView.translationY = mView.resources.displayMetrics.heightPixels.toFloat()
                mView.alpha = 0f
                mWindowManager.addView(mView, mParams)
                slideInOnFirstDraw()
                startProductMotion()

                collectState()

                restartAutoClose()
                return true
            }
            return false
        } catch (e: Exception) {
            Log.e("PopupWindow", "Error opening popup: ${e.message}", e)
            LibreBudsApp.from(context).eventLog.record("PopupWindow", "open failed: ${e.javaClass.simpleName}")
            removeView()
            onCloseCallback()
            return false
        }
    }

    /**
     * LibrePods' slide-in (500 ms, decelerating), started once the card is laid out and about to draw
     * its first frame, from just below the screen edge by the card's own height. LibrePods starts at
     * the screen height, so on a tall phone about the first third of the animation runs off screen
     * and the card then rushes in; starting at the card height shows the whole deceleration. Starting
     * on the first draw keeps the window's first, most expensive frame out of the animation.
     */
    private fun slideInOnFirstDraw() {
        mView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                mView.viewTreeObserver.removeOnPreDrawListener(this)
                if (isClosing) return true
                val from = (mView.height * 0.22f).coerceAtLeast(24f)
                mView.translationY = from
                ObjectAnimator.ofPropertyValuesHolder(mView, PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, from, 0f), PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f), PropertyValuesHolder.ofFloat(View.SCALE_X, 0.98f, 1f), PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.98f, 1f)).apply {
                    duration = SLIDE_IN_MILLIS
                    interpolator = DecelerateInterpolator()
                    start()
                }
                return true
            }
        })
    }

    /** Replaces the shown model, for example with the exact battery once the earbuds connected. */
    fun update(model: PopupModel) {
        this.model = model
        if (!isOpen) return
        mView.findViewById<TextView>(R.id.name).text = model.title
        showStatus(model.connected)
        showBatteries(model.batteries)
    }

    private fun showStatus(connected: Boolean) {
        mView.findViewById<TextView>(R.id.status).apply {
            setText(if (connected) R.string.popup_connected else R.string.connecting)
            setTextColor(if (connected) SurfacePalette(context).accent else SurfacePalette(context).secondary)
        }
    }

    /** Follows the live connection while open; the beacon values stay until the earbuds connect. */
    private fun collectState() {
        val app = LibreBudsApp.from(context)
        stateCollector?.cancel()
        stateCollector = app.appScope.launch {
            app.repository.state.collect { state ->
                model?.let { update(it.withState(state)) }
                renderNoiseControls(state)
            }
        }
    }

    private fun restartAutoClose() {
        autoCloseRunnable?.let { autoCloseHandler.removeCallbacks(it) }
        autoCloseRunnable = Runnable { close() }
        val seconds = io.github.librebuds.state.AppPreferences(context).popupDurationSeconds
        autoCloseHandler.postDelayed(autoCloseRunnable!!, if (seconds == 0) POPUP_AUTO_CLOSE_MILLIS else seconds * 1000L)
    }

    private fun renderNoiseControls(state: BudsState) {
        if (!isOpen) return
        val row = mView.findViewById<View>(R.id.quick_noise_row)
        val modes = quickNoiseModes(context, state).takeIf { model?.profileId == state.profileId }.orEmpty()
        row.visibility = if (modes.isEmpty()) View.GONE else View.VISIBLE
        if (modes.isEmpty()) return
        val selected = NoiseControlMode.of(state.anc)
        val app = LibreBudsApp.from(context)
        quickNoiseButtons.forEach { button ->
            val target = mView.findViewById<LinearLayout>(button.container)
            target.visibility = if (button.mode in modes) View.VISIBLE else View.GONE
            val active = selected == button.mode
            target.isSelected = active
            val palette = SurfacePalette(context)
            target.background = if (active) GradientDrawable().apply {
                setColor((palette.accent and 0x00FFFFFF) or 0x30000000)
                cornerRadius = 28 * context.resources.displayMetrics.density
            } else null
            val color = if (active) palette.accent else palette.text
            target.findViewById<ImageView>(button.icon).setColorFilter(color)
            target.findViewById<TextView>(button.label).setTextColor(color)
            target.isEnabled = !switchingMode
            target.setOnClickListener {
                if (switchingMode || !matchesNoiseTarget(app.repository.state.value, state.address, state.profileId)) return@setOnClickListener
                restartAutoClose()
                if (active) return@setOnClickListener
                if (io.github.librebuds.state.AppPreferences(context).noiseHaptics) target.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                switchingMode = true
                autoCloseRunnable?.let { autoCloseHandler.removeCallbacks(it) }
                renderNoiseControls(app.repository.state.value)
                app.appScope.launch {
                    try {
                        if (matchesNoiseTarget(app.repository.state.value, state.address, state.profileId)) {
                            app.repository.setAnc(button.mode.anc).onFailure { Log.w("PopupWindow", "Noise control command failed", it) }
                        }
                    } finally {
                        switchingMode = false
                        if (isOpen) {
                            renderNoiseControls(app.repository.state.value)
                            restartAutoClose()
                        }
                    }
                }
            }
        }
    }

    private fun applyPalette() {
        val palette = SurfacePalette(context)
        val card = mView.findViewById<View>(R.id.popup_card)
        card.background = GradientDrawable().apply {
            setColor(palette.surface)
            cornerRadius = 32 * context.resources.displayMetrics.density
        }
        mView.findViewById<TextView>(R.id.name).setTextColor(palette.text)
        mView.findViewById<ImageButton>(R.id.close_button).setColorFilter(palette.secondary)
    }

    private fun showProduct(model: PopupModel) {
        releasePlayer()
        stopProductMotion()
        val slot = mView.findViewById<FrameLayout>(R.id.popup_art)
        slot.removeAllViews()
        if (ProductArt.useTextOnlyBatteryArt(model.profileId)) {
            slot.visibility = View.GONE
            return
        }
        slot.visibility = View.VISIBLE
        if (model.profileId == "freebuds-6i" && io.github.librebuds.state.AppPreferences(context).realtimeProductPreview) {
            slot.addView(RealtimeProductView(context, ProductScene.POPUP, SurfacePalette(context).surface,
                listOf(ProductArt.bud(true, model.art, model.profileId), ProductArt.bud(false, model.art, model.profileId), ProductArt.case(model.profileId))),
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            return
        }
        // Each image lines up with its own battery reading below.
        val density = context.resources.displayMetrics.density
        val parts = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
            clipChildren = false
            clipToPadding = false
        }
        val resources = listOf(
            ProductArt.bud(true, model.art, model.profileId),
            ProductArt.bud(false, model.art, model.profileId),
            ProductArt.case(model.profileId)
        )
        resources.forEachIndexed { index, resource ->
            val image = ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageResource(resource)
                setPadding((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
                cameraDistance = 1000f * density
            }
            parts.addView(image, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            // A bounded perspective tilt is appropriate for the transparent 2D artwork;
            // never turn it edge-on or show a mirrored, fabricated rear surface.
            if (index < 2) {
                val direction = if (index == 0) 1f else -1f
                productAnimators += ObjectAnimator.ofPropertyValuesHolder(image,
                    PropertyValuesHolder.ofFloat(View.ROTATION_Y, -24f * direction, 24f * direction),
                    PropertyValuesHolder.ofFloat(View.ROTATION, -5f * direction, 5f * direction)
                ).apply {
                    duration = 1400L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = AccelerateDecelerateInterpolator()
                }
            }
        }
        slot.addView(parts, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun startProductMotion() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        productAnimators.forEach { it.start() }
    }

    private fun stopProductMotion() {
        productAnimators.forEach { it.cancel() }
        productAnimators.clear()
    }

    private fun showArt(art: PopupArt) {
        val slot = mView.findViewById<FrameLayout>(R.id.popup_art)
        val video = if (art.variant == ArtVariant.VIDEO) videoFor(art) else null
        if (video != null) showVideo(slot, video, art.avdRes) else showAnimation(slot, art.avdRes)
    }

    /** The clip matching the current light or dark mode. */
    private fun videoFor(art: PopupArt): Int? {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return if (night) art.videoDark else art.videoLight
    }

    /**
     * While a clip plays the card takes the clip's background colour, so there is no seam around the
     * video: first the nominal fixed value, then the colour the decoder actually rendered (see
     * [cardColorFor]). The drawing keeps the dynamic system colours.
     */
    private fun matchCardToVideo(color: Int?) {
        mView.findViewById<View>(R.id.popup_card).backgroundTintList = color?.let { ColorStateList.valueOf(it) }
    }

    private fun showAnimation(slot: FrameLayout, avdRes: Int) {
        releasePlayer()
        matchCardToVideo(null)
        slot.removeAllViews()
        val image = ImageView(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            scaleType = ImageView.ScaleType.FIT_CENTER
            imageTintList = context.getColorStateList(R.color.popup_text)
            setImageResource(avdRes)
        }
        slot.addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        (image.drawable as? Animatable)?.start()
    }

    /**
     * Plays the clip once, muted and without audio focus, so the user's music keeps playing; the last
     * frame (the open case) stays on screen. A TextureView, unlike VideoView's SurfaceView, moves with
     * the card's slide-in and can be read back, which [matchCardToFrame] needs. The player is prepared
     * off the main thread while the window is still being added ([ClipPlayer]) and starts on the first
     * frame the surface allows. The view stays invisible until the first frame is drawn, so the slot
     * never shows an empty or black square.
     */
    private fun showVideo(slot: FrameLayout, videoRes: Int, fallbackAvdRes: Int) {
        releasePlayer()
        val nominal = context.getColor(R.color.popup_video_background)
        matchCardToVideo(nominal)
        slot.removeAllViews()
        val player = ClipPlayer(context, videoRes) {
            Log.w("PopupWindow", "Popup clip failed; showing the drawing")
            showAnimation(slot, fallbackAvdRes)
        }
        clip = player
        player.prepare()
        val texture = TextureView(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isOpaque = false
            alpha = 0f
        }
        texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            private var sampled = false

            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                player.attach(surface)
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                if (sampled) return
                sampled = true
                matchCardToFrame(texture, nominal)
                texture.alpha = 1f
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                // The player owns the Surface made from this texture and releases both on its thread.
                player.release()
                if (clip === player) clip = null
                return true
            }
        }
        // Square like the clips (720x720): as wide as the slot is tall.
        val size = context.resources.getDimensionPixelSize(R.dimen.popup_art_height)
        slot.addView(texture, FrameLayout.LayoutParams(size, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
    }

    /** Tints the card to the corner of the first rendered frame, which is pure clip background. */
    private fun matchCardToFrame(texture: TextureView, nominal: Int) {
        // Downscaled, so the corner pixel averages a patch of background instead of one decoded pixel.
        val corner = runCatching { texture.getBitmap(16, 16)?.let { bitmap -> bitmap[0, 0].also { bitmap.recycle() } } }.getOrNull()
        matchCardToVideo(cardColorFor(nominal, corner))
    }

    private fun releasePlayer() {
        clip?.release()
        clip = null
    }

    private fun showBatteries(batteryList: List<Battery>) {
        showBattery(R.id.left_battery, R.string.left, batteryList.find { it.component == BatteryComponent.LEFT })
        showBattery(R.id.right_battery, R.string.right, batteryList.find { it.component == BatteryComponent.RIGHT })
        showBattery(R.id.case_battery, R.string.case_short, batteryList.find { it.component == BatteryComponent.CASE })
    }

    private fun showBattery(viewId: Int, labelRes: Int, battery: Battery?) {
        val known = battery != null && battery.status != BatteryStatus.DISCONNECTED
        val level = if (known) context.getString(R.string.percent, battery.level) else context.getString(R.string.battery_unknown)
        val text = mView.findViewById<TextView>(viewId)
        val palette = SurfacePalette(context)
        text.text = context.getString(R.string.popup_battery, context.getString(labelRes), level)
        text.setTextColor(palette.text)
        val barId = when (viewId) { R.id.left_battery -> R.id.elite_left_progress; R.id.right_battery -> R.id.elite_right_progress; else -> R.id.elite_case_progress }
        mView.findViewById<ProgressBar>(barId).apply {
            progress = if (known) battery!!.level.coerceIn(0, 100) else 0
            progressTintList = ColorStateList.valueOf(if (known && battery!!.level <= 20) 0xFFE76B70.toInt() else 0xFF44B87D.toInt())
            progressBackgroundTintList = ColorStateList.valueOf(palette.track)
        }
        val charging = known && battery.status == BatteryStatus.CHARGING
        text.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (charging) R.drawable.ic_charging else 0, 0)
    }

    override fun close() {
        try {
            if (isClosing || mView.parent == null) return
            isClosing = true
            stopProductMotion()
            (mView.findViewById<FrameLayout>(R.id.popup_art).getChildAt(0) as? RealtimeProductView)?.pauseRendering()

            autoCloseRunnable?.let { autoCloseHandler.removeCallbacks(it) }
            stateCollector?.cancel()
            stateCollector = null

            ObjectAnimator.ofPropertyValuesHolder(mView, PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, mView.translationY, mView.height * 0.32f), PropertyValuesHolder.ofFloat(View.ALPHA, mView.alpha, 0f)).apply {
                duration = SLIDE_IN_MILLIS
                interpolator = AccelerateInterpolator()
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        removeView()
                        isClosing = false
                        onCloseCallback()
                    }
                })
                start()
            }
        } catch (e: Exception) {
            Log.e("PopupWindow", "Error closing popup: ${e.message}")
            removeView()
            isClosing = false
            onCloseCallback()
        }
    }

    private fun removeView() {
        autoCloseRunnable?.let { autoCloseHandler.removeCallbacks(it) }
        stopProductMotion()
        releasePlayer()
        stateCollector?.cancel()
        stateCollector = null
        try {
            if (mView.parent != null) {
                mWindowManager.removeView(mView)
            }
        } catch (e: Exception) {
            Log.e("PopupWindow", "Error removing view: ${e.message}")
        }
    }

    private companion object {
        /** LibrePods' popup slides in and out in 500 ms. */
        const val SLIDE_IN_MILLIS = 260L
    }
}
