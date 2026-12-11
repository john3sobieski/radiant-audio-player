package com.example.localplayer

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Container for a list with fast scroll: on top of [content] (a LazyColumn with state [state]) a
 * thumb is drawn that you can drag to move the list. The thumb appears on scroll and fades out smoothly after
 * a couple of seconds; during dragging the item number is shown beside it.
 *
 * [headerCount] is how many items at the start of the list are not rows (headers, buttons): they are not counted in the number.
 */
@Composable
fun FastScrollContainer(
    state: LazyListState,
    modifier: Modifier = Modifier.fillMaxSize(),
    headerCount: Int = 0,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        content()
        FastScrollbar(state, headerCount, Modifier.matchParentSize())
    }
}

/** Whether the thumb is being dragged: during that time row animations (move/appear) are off, otherwise "ghosts" are visible. */
object FastScroll {
    var active by mutableStateOf(false)
}

private val THUMB_TOUCH_WIDTH = 20.dp   // narrow zone at the very edge: does not interfere with the "⋮" button in rows
private val THUMB_TOUCH_HEIGHT = 56.dp
private const val DRAG_SMOOTHING_MS = 70f

@Composable
private fun FastScrollbar(state: LazyListState, headerCount: Int, modifier: Modifier) {
    val density = LocalDensity.current
    val thumbPx = with(density) { THUMB_TOUCH_HEIGHT.toPx() }
    var heightPx by remember { mutableIntStateOf(0) }

    var dragging by remember { mutableStateOf(false) }
    var target by remember { mutableFloatStateOf(0f) }   // where the finger pulls (0..1)
    var smooth by remember { mutableFloatStateOf(0f) }   // smoothed position during dragging

    val scrollable by remember { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    val listFraction by remember { derivedStateOf { scrollFraction(state, headerCount) } }
    val animatedFraction by animateFloatAsState(
        listFraction,
        mspring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "thumbPos",
    )

    // Show: while scrolling and for a bit after
    var shown by remember { mutableStateOf(false) }
    val scrolling = state.isScrollInProgress
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) shown = true else {
            delay(1500)
            shown = false
        }
    }
    val alpha by animateFloatAsState(
        if (shown && scrollable) 1f else 0f,
        mtween(if (shown) 120 else 350),
        label = "thumbAlpha",
    )
    val barWidth by animateDpAsState(if (dragging) 8.dp else 4.dp, mtween(120), label = "thumbWidth")

    LaunchedEffect(dragging) { FastScroll.active = dragging }
    DisposableEffect(Unit) { onDispose { FastScroll.active = false } }

    // While dragging: the thumb/list position smoothly catches up with the finger
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtMs = (now - last) / 1_000_000f
            last = now
            val prev = smooth
            smooth += (target - smooth) * (1f - exp(-dtMs / DRAG_SMOOTHING_MS))
            if (kotlin.math.abs(smooth - target) < 0.0002f) smooth = target
            // Do not jerk the list while the position has not changed
            if (smooth != prev) scrollToFraction(state, smooth, headerCount)
        }
    }

    Box(modifier.onSizeChanged { heightPx = it.height }) {
        if (alpha > 0.02f && heightPx > thumbPx) {
            val trackPx = heightPx - thumbPx
            val shownFraction = if (dragging) smooth else animatedFraction
            val y = (shownFraction.coerceIn(0f, 1f) * trackPx).roundToInt()

            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, y) }
                    .width(THUMB_TOUCH_WIDTH)
                    .height(THUMB_TOUCH_HEIGHT)
                    .graphicsLayer { this.alpha = alpha }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                smooth = scrollFraction(state, headerCount)
                                target = smooth
                                dragging = true
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                target = (target + amount.y / trackPx).coerceIn(0f, 1f)
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        )
                    },
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                        .width(barWidth)
                        .height(THUMB_TOUCH_HEIGHT - 16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (dragging) 0.95f else 0.65f)),
                )
            }

            if (dragging) {
                val n = (state.firstVisibleItemIndex - headerCount + 1).coerceAtLeast(1)
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(-with(density) { 32.dp.roundToPx() }, y + ((thumbPx - with(density) { 32.dp.toPx() }) / 2f).roundToInt()) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        n.toString(),
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Length of the scroll "path" in items. Computed from the average row height and screen height, not from the number of
 * visible items (it jumps together with the list header and caused jitter).
 */
private fun scrollSpan(state: LazyListState, headerCount: Int): Float {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val rows = info.visibleItemsInfo.filter { it.index >= headerCount }
    if (rows.isEmpty()) return max(1f, (total - 1).toFloat())
    val rowH = rows.sumOf { it.size }.toFloat() / rows.size
    val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
    val fit = if (rowH > 0f) viewport / rowH else 1f
    return max(1f, total - fit)
}

/** List position as a number 0..1 (by the index of the first visible item and the offset within it). */
private fun scrollFraction(state: LazyListState, headerCount: Int): Float {
    val info = state.layoutInfo
    val visible = info.visibleItemsInfo
    if (info.totalItemsCount == 0 || visible.isEmpty()) return 0f
    if (!state.canScrollBackward) return 0f
    if (!state.canScrollForward) return 1f
    val first = visible.first()
    val inner = if (first.size > 0) state.firstVisibleItemScrollOffset.toFloat() / first.size else 0f
    return ((first.index + inner) / scrollSpan(state, headerCount)).coerceIn(0f, 1f)
}

private suspend fun scrollToFraction(state: LazyListState, fraction: Float, headerCount: Int) {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    if (total == 0) return
    val pos = fraction.coerceIn(0f, 1f) * scrollSpan(state, headerCount)
    val index = floor(pos).toInt().coerceIn(0, total - 1)
    val itemSize = info.visibleItemsInfo.firstOrNull { it.index == index }?.size
        ?: info.visibleItemsInfo.firstOrNull { it.index >= headerCount }?.size ?: 0
    state.scrollToItem(index, ((pos - index) * itemSize).roundToInt())
}
