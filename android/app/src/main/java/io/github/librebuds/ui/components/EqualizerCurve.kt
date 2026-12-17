// LibreBuds - Copyright (C) 2026 LibreBuds contributors - SPDX-License-Identifier: GPL-3.0-or-later
// QuickBuds-inspired equalizer visualisation, independently implemented with Compose Canvas.
package io.github.librebuds.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Live equalizer curve; optional drag editing uses the same device-reported band gains. */
@Composable
fun EqualizerCurve(gains: List<Int>, minGain: Int, maxGain: Int, onEdit: ((Int, Int) -> Unit)? = null, onCommit: (() -> Unit)? = null) {
    if (gains.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val edit = rememberUpdatedState(onEdit)
    val commit = rememberUpdatedState(onCommit)
    val animated = gains.mapIndexed { index, gain ->
        androidx.compose.runtime.key(index) {
            animateFloatAsState(gain.toFloat(), animationSpec = tween(180), label = "EQ band $index").value
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(158.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .then(if (onEdit == null) Modifier else Modifier.pointerInput(gains.size, minGain, maxGain) {
                    var band = 0
                    fun update(y: Float) {
                        val inset = 7.dp.toPx()
                        val plotHeight = (size.height - 2 * inset).coerceAtLeast(1f)
                        val gain = (maxGain - (y - inset).coerceIn(0f, plotHeight) / plotHeight * (maxGain - minGain)).roundToInt().coerceIn(minGain, maxGain)
                        edit.value?.invoke(band, gain)
                    }
                    detectDragGestures(onDragStart = { point ->
                        val inset = 7.dp.toPx()
                        band = ((point.x - inset) / (size.width - 2 * inset).coerceAtLeast(1f) * (gains.size - 1)).roundToInt().coerceIn(0, gains.lastIndex)
                        update(point.y)
                    }, onDragEnd = { commit.value?.invoke() }, onDragCancel = { commit.value?.invoke() }) { change, _ ->
                        change.consume(); update(change.position.y)
                    }
                })
        ) {
            val width = size.width
            val height = size.height
            val span = (maxGain - minGain).coerceAtLeast(1).toFloat()
            val inset = 7.dp.toPx()
            val plotWidth = (width - 2 * inset).coerceAtLeast(1f)
            val plotHeight = (height - 2 * inset).coerceAtLeast(1f)
            fun x(i: Int) = if (animated.size <= 1) width / 2f else inset + plotWidth * i / (animated.size - 1)
            fun y(gain: Float) = inset + plotHeight * (1f - (gain - minGain) / span)
            val grid = colors.outlineVariant.copy(alpha = 0.38f)
            repeat(5) { step ->
                val gy = inset + plotHeight * step / 4f
                drawLine(grid, Offset(inset, gy), Offset(width - inset, gy), strokeWidth = 1.dp.toPx())
            }
            val line = Path().apply {
                moveTo(x(0), y(animated.first()))
                for (i in 1 until animated.size) {
                    val middle = (x(i - 1) + x(i)) / 2f
                    cubicTo(middle, y(animated[i - 1]), middle, y(animated[i]), x(i), y(animated[i]))
                }
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(x(animated.lastIndex), height - inset)
                lineTo(x(0), height - inset)
                close()
            }
            drawPath(
                fill,
                brush = Brush.verticalGradient(
                    colors = listOf(colors.primary.copy(alpha = 0.27f), colors.primary.copy(alpha = 0.01f))
                )
            )
            drawPath(line, color = colors.primary, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            animated.forEachIndexed { index, gain ->
                drawCircle(colors.surface, radius = 6.dp.toPx(), center = Offset(x(index), y(gain)))
                drawCircle(colors.primary, radius = 3.8.dp.toPx(), center = Offset(x(index), y(gain)))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("60", "250", "1k", "4k", "16k").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
