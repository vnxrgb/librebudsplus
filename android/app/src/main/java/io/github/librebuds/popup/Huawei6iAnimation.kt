// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.popup

import io.github.librebuds.media.HuaweiMedia
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.librebuds.R
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Huawei's 000153 manifest: white=01, black=02, purple=07. */
internal fun huawei6iColor(subModelId: Int?): String = when (subModelId) {
    0x01 -> "01"
    0x07 -> "07"
    else -> "02"
}

/** Original Huawei frames decoded as animated WebP. No GPU model, audio focus or runtime network.
 * State changes cancel old decode jobs; the native drawable stops when the popup closes.
 */
internal class Huawei6iAnimation(private val context: Context, slot: FrameLayout, private val profile: String, private val fallback: Int, private val partViews: List<ImageView> = emptyList()) {
    private val handler = Handler(Looper.getMainLooper())
    private val image = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setImageResource(fallback)
    }
    private var generation = 0
    private var job: Future<*>? = null
    private var partJob: Future<*>? = null
    private var closed = false
    private var color: String? = null
    private var subModel: Int? = null
    private var connectedState: Boolean? = null
    private var playing: AnimatedImageDrawable? = null
    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "official_media_revision" && !closed) {
            loadParts(generation)
            if (playing != null) return@OnSharedPreferenceChangeListener
            val token = generation
            val state = connectedState ?: return@OnSharedPreferenceChangeListener
            val c = color ?: return@OnSharedPreferenceChangeListener
            job?.cancel(true)
            if (ValueAnimator.areAnimatorsEnabled()) load(token,c,if(state) "connected" else "detect",true) else loadStatic(token,c)
        }
    }

    init {
        slot.addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        context.getSharedPreferences("settings",Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(listener)
    }

    fun show(connected: Boolean, subModelId: Int?) {
        if (closed) return
        val nextColor = HuaweiMedia.colorCode(profile,subModelId)
        subModel = subModelId
        HuaweiMedia.request(context,profile,subModelId)
        if (connectedState == connected && color == nextColor) return
        connectedState = connected
        color = nextColor
        val token = ++generation
        partViews.forEach { it.setImageDrawable(null); it.visibility = View.GONE }
        loadParts(token)
        job?.cancel(true)
        stopDrawable()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            loadStatic(token, nextColor)
            return
        }
        // Use Huawei’s persistent product rotation, not the long first-pairing reveal.
        load(token, nextColor, if (connected) "connected" else "detect", true)
    }

    // The animation is a product preview, not a positional battery diagram.
    // Give each readout a separate, color-matched component icon.
    private fun loadParts(token: Int) {
        if (partViews.size != 3) return
        partJob?.cancel(true)
        val id = subModel
        partJob = worker.submit {
            val images = listOf("left.png", "right.png", "case.png").map { name ->
                HuaweiMedia.bitmap(context, profile, id, name, 96)
                    ?: when (name) {
                        "left.png" -> HuaweiMedia.bitmap(context, profile, id, "find_left.png", 96)
                        "right.png" -> HuaweiMedia.bitmap(context, profile, id, "find_right.png", 96)
                        else -> null
                    }
            }
            handler.post {
                if (closed || token != generation) return@post
                val complete = images.all { it != null }
                partViews.zip(images).forEach { (view, bitmap) ->
                    view.setImageBitmap(bitmap)
                    view.visibility = if (complete) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun load(token: Int, color: String, state: String, repeat: Boolean) {
        val suffix = if (repeat) "_repeat" else ""
        val id = subModel
        job = worker.submit {
            val drawable = HuaweiMedia.drawable(context,profile,id,"$state$suffix.webp")
            handler.post {
                if (closed || token != generation) return@post
                if (drawable == null) {
                    loadStatic(token, color)
                    return@post
                }
                stopDrawable()
                image.setImageDrawable(drawable)
                if (drawable is AnimatedImageDrawable) {
                    playing = drawable
                    drawable.repeatCount = if (repeat) AnimatedImageDrawable.REPEAT_INFINITE else 0
                    if (!repeat) {
                        drawable.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                            override fun onAnimationEnd(d: Drawable?) {
                                if (!closed && token == generation && playing === drawable) {
                                    load(token, color, state, true)
                                }
                            }
                        })
                    }
                    drawable.start()
                }
            }
        }
    }

    private fun loadStatic(token: Int, color: String) {
        val id = subModel
        job = worker.submit {
            val drawable = HuaweiMedia.drawable(context,profile,id,"product.png")
            handler.post {
                if (closed || token != generation) return@post
                if (drawable != null) image.setImageDrawable(drawable)
                else image.setImageResource(fallback)
            }
        }
    }

    private fun decode(path: String): Drawable? = runCatching {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.assets, path))
    }.onFailure { Log.w("Huawei6iAnimation", "Media unavailable: $path", it) }.getOrNull()

    private fun stopDrawable() {
        playing?.clearAnimationCallbacks()
        playing?.stop()
        playing = null
    }

    fun close() {
        closed = true
        context.getSharedPreferences("settings",Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(listener)
        generation++
        job?.cancel(true)
        job = null
        partJob?.cancel(true)
        partJob = null
        partViews.forEach { it.setImageDrawable(null); it.visibility = View.GONE }
        stopDrawable()
        handler.removeCallbacksAndMessages(null)
    }

    private companion object {
        val worker = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "huawei6i-media").apply { isDaemon = true }
        }
    }
}
