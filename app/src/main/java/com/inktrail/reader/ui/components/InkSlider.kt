package com.inktrail.reader.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import kotlin.math.roundToInt

/**
 * Minimalist ink-style slider replacing Material 3 expressive chunky tracks.
 */
@Composable
fun InkSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color = activeTrackColor,
    thumbBorderColor: Color = Color.White,
    trackHeight: Dp = 3.dp,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val density = LocalDensity.current
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }

    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestRange by rememberUpdatedState(valueRange)
    val latestSteps by rememberUpdatedState(steps)

    val isEink = LocalInkDesignTokens.current.isEink
    val thumbRadiusTarget = if (isDragging) 9.5.dp else 7.5.dp
    val thumbRadius by animateDpAsState(
        targetValue = if (isEink) 7.5.dp else thumbRadiusTarget,
        label = "thumbRadius"
    )
    val effectiveThumbRadius = if (isEink) thumbRadiusTarget else thumbRadius

    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun mapOffsetToValue(x: Float): Float {
        val pad = with(density) { 10.dp.toPx() }
        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
        val rawFrac = ((x - pad) / usable).coerceIn(0f, 1f)
        val range = latestRange
        val rangeSpan = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
        val steppedFrac = if (latestSteps > 0) {
            val segments = latestSteps + 1
            (rawFrac * segments).roundToInt().toFloat() / segments.toFloat()
        } else {
            rawFrac
        }
        return (range.start + steppedFrac * rangeSpan).coerceIn(range.start, range.endInclusive)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(valueRange, steps) {
                detectTapGestures { pos ->
                    latestOnValueChange(mapOffsetToValue(pos.x))
                    latestOnFinished?.invoke()
                }
            }
            .pointerInput(valueRange, steps) {
                detectHorizontalDragGestures(
                    onDragStart = { pos ->
                        isDragging = true
                        latestOnValueChange(mapOffsetToValue(pos.x))
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnFinished?.invoke()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestOnValueChange(mapOffsetToValue(change.position.x))
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(32.dp)) {
            val pad = 10.dp.toPx()
            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val trackH = trackHeight.toPx()
            val radius = CornerRadius(trackH / 2f, trackH / 2f)

            // Inactive background track
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(pad, centerY - trackH / 2f),
                size = Size(usable, trackH),
                cornerRadius = radius
            )

            // Active filled track
            val activeW = usable * fraction
            if (activeW > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(pad, centerY - trackH / 2f),
                    size = Size(activeW, trackH),
                    cornerRadius = radius
                )
            }

            // Thumb halo while dragging
            val thumbX = pad + activeW
            val tRadiusPx = effectiveThumbRadius.toPx()
            if (isDragging) {
                drawCircle(
                    color = activeTrackColor.copy(alpha = 0.18f),
                    radius = tRadiusPx + 5.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }

            // Outer border & thumb core
            drawCircle(
                color = thumbBorderColor,
                radius = tRadiusPx,
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = thumbColor,
                radius = (tRadiusPx - 1.5.dp.toPx()).coerceAtLeast(2f),
                center = Offset(thumbX, centerY)
            )
        }
    }
}
