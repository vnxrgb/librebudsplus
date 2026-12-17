// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.IndirectLight
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import io.github.librebuds.R
import io.github.librebuds.state.AppPreferences
import java.nio.ByteBuffer

internal enum class ProductScene(val file: String) {
    HOME("home"), POPUP("popup"), LEFT("left"), RIGHT("right")
}

/**
 * One Filament engine per visible preview. The model renders only while loading, during
 * its bounded intro animation, and while the user interacts. No Bluetooth changes.
 * ModelViewer owns its native resources and destroys them on TextureView detach.
 */
internal class RealtimeProductView(
    context: Context,
    private val productScene: ProductScene,
    private val background: Int,
    fallbackResources: List<Int>
) : FrameLayout(context) {
    private val choreographer = Choreographer.getInstance()
    private var viewer: ModelViewer? = null
    private var texture: TextureView? = null
    private var ambient: IndirectLight? = null
    private var posted = false
    private var stopped = false
    private var failed = false
    private var attachNanos = 0L
    private var animationStart = 0L
    private var interactUntil = 0L
    private var previousFrame = 0L
    private var firstReady = false
    private val visibleRect = android.graphics.Rect()

    init {
        val fallback = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            fallbackResources.forEach { id ->
                addView(ImageView(context).apply {
                    setImageResource(id)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            }
        }
        addView(fallback, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private val frameCallback = Choreographer.FrameCallback { frameNanos ->
        posted = false
        drawFrame(frameNanos)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (failed || texture != null) return
        stopped = false
        attachNanos = System.nanoTime()
        animationStart = 0L
        firstReady = false
        previousFrame = 0L
        try {
            Utils.init()
            val bytes = context.assets.open("models/freebuds_6i_${productScene.file}.glb").use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); rewind() }
            val surface = TextureView(context).apply {
                isOpaque = true
                alpha = 0f
                contentDescription = context.getString(R.string.realtime_product_label)
            }
            texture = surface
            // This listener runs before ModelViewer's detach listener so our extra light
            // is destroyed while the engine is still alive.
            surface.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    pauseRendering()
                    viewer?.let { model ->
                        ambient?.let { light ->
                            runCatching { model.scene.indirectLight = null; model.engine.destroyIndirectLight(light) }
                        }
                    }
                    ambient = null
                    viewer = null
                    texture = null
                }
            })
            addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            val model = ModelViewer(surface)
            viewer = model
            model.view.isShadowingEnabled = false
            model.renderer.clearOptions = model.renderer.clearOptions.apply {
                clear = true
                clearColor = floatArrayOf(Color.red(background)/255f, Color.green(background)/255f,
                    Color.blue(background)/255f, 1f)
            }
            val lightManager = model.engine.lightManager
            val key = lightManager.getInstance(model.light)
            lightManager.setDirection(key, -.45f, -.65f, -1f)
            lightManager.setIntensity(key, 105_000f)
            ambient = IndirectLight.Builder().irradiance(1, floatArrayOf(.55f, .55f, .55f))
                .intensity(30_000f).build(model.engine)
            model.scene.indirectLight = ambient
            model.loadModelGlb(buffer)
            if (model.asset == null) { fallback("Model load returned no asset"); return }
            model.transformToUnitCube()
            surface.setOnTouchListener { _, event ->
                val active = viewer ?: return@setOnTouchListener false
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                active.onTouchEvent(event)
                interactUntil = System.nanoTime() + 350_000_000L
                requestFrame()
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    surface.performClick()
                }
                true
            }
            requestFrame()
        } catch (e: Exception) {
            fallback(e.javaClass.simpleName)
        } catch (e: LinkageError) {
            fallback(e.javaClass.simpleName)
        }
    }

    private fun requestFrame() {
        if (!posted && !stopped && !failed && isAttachedToWindow && windowVisibility == VISIBLE) {
            posted = true
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun drawFrame(now: Long) {
        val model = viewer ?: return
        val surface = texture ?: return
        if (stopped || !isAttachedToWindow || windowVisibility != VISIBLE) return
        if (now - attachNanos > 8_000_000_000L && !firstReady) {
            fallback("Surface/model loading timeout")
            return
        }
        if (!getGlobalVisibleRect(visibleRect) || !surface.isAvailable || surface.height == 0) {
            if (!firstReady) requestFrame()
            return
        }
        try {
            // Cap at about 60 Hz even on high-refresh displays.
            if (previousFrame != 0L && now - previousFrame < 15_000_000L) { requestFrame(); return }
            previousFrame = now
            val aspect = surface.width.toFloat() / surface.height.coerceAtLeast(1)
            val focal = 33f * aspect.coerceAtLeast(1f)
            if (model.cameraFocalLength != focal) model.cameraFocalLength = focal
            val anim = model.animator
            val ready = model.progress >= 0.999f
            val duration = if (anim != null && anim.animationCount > 0) anim.getAnimationDuration(0) else 0f
            if (ready && animationStart == 0L) animationStart = now
            val time = if (animationStart == 0L) 0f else ((now-animationStart)/1_000_000_000.0).toFloat()
            val animated = ValueAnimator.areAnimatorsEnabled() && duration > 0f
            if (anim != null && duration > 0f) {
                anim.applyAnimation(0, if (animated) time.coerceIn(0f, duration) else duration)
                anim.updateBoneMatrices()
            }
            model.render(now)
            if (ready && !firstReady) {
                firstReady = true
                surface.alpha = 1f
            }
            if (!ready || (animated && time <= duration) || now < interactUntil) requestFrame()
        } catch (e: Exception) {
            fallback(e.javaClass.simpleName)
        } catch (e: LinkageError) {
            fallback(e.javaClass.simpleName)
        }
    }

    private fun fallback(reason: String) {
        Log.w("Product3D", "Using bundled product artwork: " + reason)
        failed = true
        pauseRendering()
        texture?.let { if (it.parent === this) removeView(it) }
    }

    fun pauseRendering() {
        stopped = true
        choreographer.removeFrameCallback(frameCallback)
        posted = false
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && !failed && viewer != null) {
            stopped = false
            requestFrame()
        } else if (visibility != VISIBLE) {
            choreographer.removeFrameCallback(frameCallback)
            posted = false
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && viewer != null) requestFrame()
    }

    override fun onDetachedFromWindow() {
        pauseRendering()
        super.onDetachedFromWindow()
    }
}

@Composable
internal fun Product3DPreview(profileId: String?, scene: ProductScene, fallback: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val enabled = remember(context) { AppPreferences(context).realtimeProductPreview }
    if (profileId != "freebuds-6i" || !enabled) {
        Image(painterResource(fallback), null, modifier)
        return
    }
    val color = MaterialTheme.colorScheme.surfaceContainerLow.toArgb()
    androidx.compose.runtime.key(scene, color) {
        AndroidView(
            factory = { RealtimeProductView(it, scene, color, listOf(fallback)) },
            modifier = modifier
        )
    }
}
