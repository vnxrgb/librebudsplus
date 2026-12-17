// LibreBuds - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components

import android.animation.ValueAnimator
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import android.view.View
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import io.github.librebuds.media.HuaweiMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun OfficialArtwork(profile: String?,address: String?,name: String,fallback: Int?,modifier: Modifier=Modifier,
                    contentDescription: String?=null,alpha: Float=1f,colorFilter: ColorFilter?=null) {
    val c=LocalContext.current
    val revision by HuaweiMedia.revisions.collectAsState()
    val color=remember(profile,address,revision) { HuaweiMedia.color(c,profile,address) }
    key(profile, color, name) {
        val bitmap by produceState<android.graphics.Bitmap?>(null,profile,color,name,revision) {
            value=withContext(Dispatchers.IO) { HuaweiMedia.bitmap(c,profile,color,name) ?: if(name=="tablet.png" || name=="media.png" || name=="bar.png") HuaweiMedia.bitmap(c,profile,color,"product.png") else null }
        }
        if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription,modifier,alpha=alpha,contentScale=ContentScale.Fit)
        else if(fallback!=null) Image(painterResource(fallback),contentDescription,modifier,alpha=alpha,contentScale=ContentScale.Fit,colorFilter=colorFilter)
        else androidx.compose.foundation.layout.Box(modifier)
    }
}

/** Native animated WebP, generated losslessly from Huawei's original APNG frames. */
@Composable
internal fun OfficialGestureAnimation(profile: String, address: String?, gesture: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val revision by HuaweiMedia.revisions.collectAsState()
    val color = remember(profile, address, revision) { HuaweiMedia.color(context, profile, address) }
    key(profile, color, gesture) {
        val drawable by produceState<Drawable?>(null, profile, color, gesture) {
            value = withContext(Dispatchers.IO) { HuaweiMedia.drawable(context, profile, color, "$gesture.webp") }
        }
        val image = drawable
        if (image != null) {
            key(image) {
                AndroidView(
                    factory = { c ->
                        object : ImageView(c) {
                            override fun onAttachedToWindow() {
                                super.onAttachedToWindow()
                                syncPlayback()
                            }
                            override fun onDetachedFromWindow() {
                                (drawable as? AnimatedImageDrawable)?.stop()
                                super.onDetachedFromWindow()
                            }
                            override fun onWindowVisibilityChanged(visibility: Int) {
                                super.onWindowVisibilityChanged(visibility)
                                syncPlayback()
                            }
                            private fun syncPlayback() {
                                val animation = drawable as? AnimatedImageDrawable ?: return
                                if (isAttachedToWindow && windowVisibility == View.VISIBLE && ValueAnimator.areAnimatorsEnabled()) {
                                    animation.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                    animation.start()
                                } else animation.stop()
                            }
                        }.apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                            setImageDrawable(image)
                        }
                    },
                    modifier = modifier
                )
            }
        } else {
            OfficialArtwork(profile, address, "$gesture.png", null, modifier)
        }
    }
}
