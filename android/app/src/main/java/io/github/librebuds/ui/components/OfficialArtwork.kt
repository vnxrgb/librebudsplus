// LibreBuds - SPDX-License-Identifier: GPL-3.0-or-later
package io.github.librebuds.ui.components

import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.librebuds.R
import io.github.librebuds.media.HuaweiMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun OfficialArtwork(profile: String?,address: String?,name: String,fallback: Int?,modifier: Modifier=Modifier,
                    contentDescription: String?=null,alpha: Float=1f,colorFilter: ColorFilter?=null) {
    val c=LocalContext.current
    val revision by HuaweiMedia.revisions.collectAsState()
    val color=remember(profile,address,revision) { HuaweiMedia.color(c,profile,address) }
    val bitmap by produceState<android.graphics.Bitmap?>(null,profile,color,name,revision) {
        value=withContext(Dispatchers.IO) { HuaweiMedia.bitmap(c,profile,color,name) ?: if(name=="tablet.png" || name=="media.png" || name=="bar.png") HuaweiMedia.bitmap(c,profile,color,"product.png") else null }
    }
    if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription,modifier,alpha=alpha,contentScale=ContentScale.Fit)
    else if(fallback!=null) Image(painterResource(fallback),contentDescription,modifier,alpha=alpha,contentScale=ContentScale.Fit,colorFilter=colorFilter)
}

@Composable
internal fun OfficialAudioSamples(profile: String?,address: String?) {
    val c=LocalContext.current
    val revision by HuaweiMedia.revisions.collectAsState()
    val color=remember(profile,address,revision) { HuaweiMedia.color(c,profile,address) }
    val samples by produceState<List<Pair<Int,java.io.File>>>(emptyList(),profile,color,revision) {
        value=withContext(Dispatchers.IO) {
            listOf(R.string.huawei_audio_a to "gesture_a.mp3",R.string.huawei_audio_b to "gesture_b.mp3",R.string.huawei_audio_detect to "detect.ogg")
                .mapNotNull { (label,name) -> HuaweiMedia.audio(c,profile,color,name)?.let { label to it } }
        }
    }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var active by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(profile,color) { onDispose { player?.release(); player=null; active=null } }
    if(samples.isNotEmpty()) {
        Text(stringResource(R.string.huawei_audio_samples))
        samples.forEach { (label,file) ->
            TextButton(onClick={
                player?.release(); player=null
                if(active==label) active=null else {
                    active=label
                    val next=MediaPlayer(); player=next
                    runCatching {
                        next.setDataSource(file.absolutePath)
                        next.setOnPreparedListener { if(player===it) it.start() }
                        next.setOnCompletionListener { if(player===it) { active=null; player=null; it.release() } }
                        next.setOnErrorListener { mp,_,_ -> if(player===mp) { player=null; active=null; mp.release() }; true }
                        next.prepareAsync()
                    }.onFailure { next.release(); player=null; active=null }
                }
            }) { Text(stringResource(if(active==label) R.string.huawei_audio_stop else label)) }
        }
    }
}
