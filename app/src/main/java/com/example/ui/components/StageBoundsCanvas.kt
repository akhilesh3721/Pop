package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.NormalizedBounds
import com.example.model.PairLayoutMode
import com.example.system.WindowLauncher
import kotlin.math.roundToInt

/**
 * Interactive mini-screen stage with instant 1:1 finger dragging and smooth spring
 * interpolation when snapping between window presets.
 */
@Composable
fun InteractiveWindowStage(
    bounds: NormalizedBounds,
    onBoundsChange: (NormalizedBounds) -> Unit,
    screenAspectRatio: Float,
    previewLabel: String,
    modifier: Modifier = Modifier
) {
    val latestBounds by rememberUpdatedState(bounds)
    val latestOnChange by rememberUpdatedState(onBoundsChange)
    var isUserDragging by remember { mutableStateOf(false) }

    val clean = bounds.sanitized()
    val snapSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val animLeft by animateFloatAsState(clean.left, snapSpring, label = "stage_l")
    val animTop by animateFloatAsState(clean.top, snapSpring, label = "stage_t")
    val animRight by animateFloatAsState(clean.right, snapSpring, label = "stage_r")
    val animBottom by animateFloatAsState(clean.bottom, snapSpring, label = "stage_b")

    val displayBounds = if (isUserDragging) {
        clean
    } else {
        NormalizedBounds(animLeft, animTop, animRight, animBottom).sanitized()
    }

    val safeAspect = screenAspectRatio.coerceIn(0.45f, 1.35f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLowest
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(safeAspect)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(surfaceLow, surfaceHigh.copy(alpha = 0.7f))
                )
            )
            .border(1.5.dp, outlineColor.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
            .testTag("interactive_window_stage")
            .semantics { contentDescription = "Interactive screen stage for positioning and resizing pop-up window" }
    ) {
        val density = LocalDensity.current
        val stageWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cols = 6
            val rows = 10
            val gridColor = outlineColor.copy(alpha = 0.22f)
            for (c in 1 until cols) {
                val x = size.width * (c / cols.toFloat())
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            }
            for (r in 1 until rows) {
                val y = size.height * (r / rows.toFloat())
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            drawLine(
                primaryColor.copy(alpha = 0.18f),
                Offset(size.width / 2f, 0f),
                Offset(size.width / 2f, size.height),
                strokeWidth = 1.5f
            )
            drawLine(
                primaryColor.copy(alpha = 0.18f),
                Offset(0f, size.height / 2f),
                Offset(size.width, size.height / 2f),
                strokeWidth = 1.5f
            )
            val pillW = size.width * 0.28f
            val pillH = 4.dp.toPx()
            drawRoundRect(
                color = outlineColor.copy(alpha = 0.6f),
                topLeft = Offset((size.width - pillW) / 2f, size.height - 10.dp.toPx()),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f)
            )
        }

        val winLeftPx = (displayBounds.left * stageWidthPx).roundToInt()
        val winTopPx = (displayBounds.top * stageHeightPx).roundToInt()
        val winWidthDp = with(density) { (displayBounds.widthFraction * stageWidthPx).toDp() }
        val winHeightDp = with(density) { (displayBounds.heightFraction * stageHeightPx).toDp() }

        Box(
            modifier = Modifier
                .offset { IntOffset(winLeftPx, winTopPx) }
                .size(width = winWidthDp, height = winHeightDp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.22f),
                            primaryColor.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(2.dp, primaryColor, RoundedCornerShape(16.dp))
                .pointerInput(stageWidthPx, stageHeightPx) {
                    detectDragGestures(
                        onDragStart = { isUserDragging = true },
                        onDragEnd = { isUserDragging = false },
                        onDragCancel = { isUserDragging = false }
                    ) { change, dragAmount ->
                        change.consume()
                        val dx = dragAmount.x / stageWidthPx
                        val dy = dragAmount.y / stageHeightPx
                        val cur = latestBounds.sanitized()
                        val w = cur.widthFraction
                        val h = cur.heightFraction
                        val newLeft = (cur.left + dx).coerceIn(0f, 1f - w)
                        val newTop = (cur.top + dy).coerceIn(0f, 1f - h)
                        latestOnChange(
                            NormalizedBounds(
                                left = newLeft,
                                top = newTop,
                                right = newLeft + w,
                                bottom = newTop + h
                            )
                        )
                    }
                }
                .testTag("stage_draggable_window")
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                val dotRadius = 3.dp.toPx()
                drawCircle(primaryColor, dotRadius, Offset(dotRadius, dotRadius))
                drawCircle(secondaryColor, dotRadius, Offset(dotRadius * 3.8f, dotRadius))
                drawCircle(outlineColor.copy(alpha = 0.8f), dotRadius, Offset(dotRadius * 6.6f, dotRadius))

                val barY = dotRadius * 3.5f
                drawLine(
                    color = primaryColor.copy(alpha = 0.35f),
                    start = Offset(0f, barY),
                    end = Offset(size.width, barY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            Text(
                text = previewLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .pointerInput(stageWidthPx, stageHeightPx) {
                        detectDragGestures(
                            onDragStart = { isUserDragging = true },
                            onDragEnd = { isUserDragging = false },
                            onDragCancel = { isUserDragging = false }
                        ) { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x / stageWidthPx
                            val dy = dragAmount.y / stageHeightPx
                            val cur = latestBounds.sanitized()
                            val newRight = (cur.right + dx).coerceIn(
                                cur.left + NormalizedBounds.MIN_SIZE_FRACTION,
                                1f
                            )
                            val newBottom = (cur.bottom + dy).coerceIn(
                                cur.top + NormalizedBounds.MIN_SIZE_FRACTION,
                                1f
                            )
                            latestOnChange(
                                cur.copy(right = newRight, bottom = newBottom).sanitized()
                            )
                        }
                    }
                    .testTag("stage_resize_handle")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(secondaryColor)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Drag to resize pop-up window",
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPresetGlyph(
    bounds: NormalizedBounds,
    active: Boolean,
    width: Dp = 24.dp,
    height: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val frameColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
    val fillColor = if (active) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
    }
    val outerStroke = if (active) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outline
    }

    Canvas(modifier = modifier.size(width = width, height = height)) {
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        drawRoundRect(
            color = outerStroke,
            cornerRadius = corner,
            style = Stroke(width = 1.2.dp.toPx())
        )
        val clean = bounds.sanitized()
        val inset = 2.dp.toPx()
        val innerW = (size.width - inset * 2).coerceAtLeast(2f)
        val innerH = (size.height - inset * 2).coerceAtLeast(2f)
        val rectTopLeft = Offset(inset + clean.left * innerW, inset + clean.top * innerH)
        val rectSize = Size(clean.widthFraction * innerW, clean.heightFraction * innerH)
        val winCorner = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())

        drawRoundRect(color = fillColor, topLeft = rectTopLeft, size = rectSize, cornerRadius = winCorner)
        drawRoundRect(
            color = frameColor,
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = winCorner,
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
}

@Composable
fun PairPreviewGlyph(
    layoutMode: PairLayoutMode,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = if (active) primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline

    Canvas(modifier = modifier.size(width = 28.dp, height = 40.dp)) {
        drawRoundRect(
            color = outline,
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = 1.2.dp.toPx())
        )
        val (first, second) = WindowLauncher.pairBoundsFor(layoutMode)
        val inset = 2.5.dp.toPx()
        val w = (size.width - inset * 2).coerceAtLeast(2f)
        val h = (size.height - inset * 2).coerceAtLeast(2f)

        fun drawWindow(b: NormalizedBounds, color: Color) {
            val tl = Offset(inset + b.left * w, inset + b.top * h)
            val sz = Size(b.widthFraction * w, b.heightFraction * h)
            drawRoundRect(color = color.copy(alpha = 0.28f), topLeft = tl, size = sz, cornerRadius = CornerRadius(2.dp.toPx()))
            drawRoundRect(color = color, topLeft = tl, size = sz, cornerRadius = CornerRadius(2.dp.toPx()), style = Stroke(1.2.dp.toPx()))
        }

        drawWindow(first, primary)
        drawWindow(second, secondary)
    }
}
