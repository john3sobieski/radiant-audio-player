package com.example.localplayer

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The line is highlighted slightly before the timestamp: this way the text feels in sync with the voice. */
private const val LEAD_MS = 120L

/** After manual scrolling the text does not "run away" from under the finger: auto-follow returns after this pause. */
private const val RESUME_FOLLOW_MS = 3000L

private const val ALPHA_UPCOMING = 0.55f
private const val ALPHA_PAST = 0.25f

/**
 * The "Lyrics" button under the "i" button: a rounded frame with three lines of text,
 * the middle one (currently sung) highlighted in the theme color. Does not copy the Spotify microphone icon.
 */
@Composable
internal fun LyricsButton(enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(26.dp)) {
            val sw = 1.5.dp.toPx()
            drawRoundRect(
                c, topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw),
                cornerRadius = CornerRadius(8.dp.toPx()), style = Stroke(sw),
            )
            val left = size.width * 0.24f
            val h = 2.dp.toPx()
            val r = CornerRadius(h / 2)
            drawRoundRect(c.copy(alpha = 0.55f), Offset(left, size.height * 0.30f - h / 2), Size(size.width * 0.40f, h), r)
            drawRoundRect(accent, Offset(left, size.height * 0.50f - h / 2), Size(size.width * 0.52f, h), r)
            drawRoundRect(c.copy(alpha = 0.55f), Offset(left, size.height * 0.70f - h / 2), Size(size.width * 0.32f, h), r)
        }
    }
}

/**
 * Lyrics window. The player is "collapsed" to a mini player at the bottom, as on the library screens;
 * tapping the mini player brings back the full player. [miniPlayer] is drawn at the very bottom.
 */
@Composable
internal fun LyricsScreen(vm: PlayerViewModel, miniPlayer: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val t = vm.currentTrack
    val lyrics by produceState<LyricsResult?>(null, t?.uri, t?.lyricsUri, t?.tagLyrics) {
        value = null
        value = if (t == null) LyricsResult.None else Lyrics.load(ctx, t)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Text(
                    stringResource(R.string.lyrics_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Crossfade(targetState = lyrics, animationSpec = mtween(250), label = "lyricsState") { l ->
                    when (l) {
                        null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                        is LyricsResult.None -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(R.string.lyrics_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        is LyricsResult.Plain -> PlainLyrics(l.lines)
                        is LyricsResult.Synced -> SyncedLyrics(vm, l.lines)
                    }
                }
            }
            // Collapsed player: the background extends to the screen edge under the navigation bar
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding()) {
                miniPlayer()
            }
        }
    }
}

/** Lyrics without timecodes: compact, small font, empty lines reduced to a small gap. */
@Composable
private fun PlainLyrics(lines: List<String>) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
    ) {
        items(lines) { s ->
            if (s.isEmpty()) {
                Spacer(Modifier.height(12.dp))
            } else {
                Text(
                    s,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
                )
            }
        }
    }
}

/** Index of the last line whose time has come; -1 if the first one has not started yet. */
private fun lineIndexAt(times: LongArray, pos: Long): Int {
    var lo = 0
    var hi = times.size - 1
    var ans = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (times[mid] <= pos) { ans = mid; lo = mid + 1 } else hi = mid - 1
    }
    return ans
}

/**
 * Time-coded lyrics, as in Spotify: large lines, the current one bright, not-yet-sung ones dimmed,
 * already sung ones dimmer still. Dimming is done with the text color's alpha, so in the dark theme
 * lines get darker and in the light one lighter. Tapping a line seeks to it.
 */
@Composable
private fun SyncedLyrics(vm: PlayerViewModel, lines: List<LyricLine>) {
    val times = remember(lines) { LongArray(lines.size) { lines[it].timeMs } }
    var current by remember(lines) { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    val draggedNow = rememberUpdatedState(dragged)

    // One loop: finds the current line and drives scrolling. The position is read every 100 ms, recomposition
    // happens only when the line changes.
    LaunchedEffect(lines) {
        var wasDragged = false
        var holdUntil = 0L
        var scrolledTo = Int.MIN_VALUE
        var first = true
        var job: Job? = null
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val pos = (vm.controller?.currentPosition ?: 0L) + LEAD_MS
            val idx = lineIndexAt(times, pos)
            if (idx != current) current = idx

            val d = draggedNow.value
            if (d) {
                wasDragged = true
                holdUntil = Long.MAX_VALUE
                scrolledTo = Int.MIN_VALUE // after a pause we return to the current line
            } else if (wasDragged) {
                wasDragged = false
                holdUntil = now + RESUME_FOLLOW_MS
            }
            if (!d && now >= holdUntil && idx != scrolledTo) {
                scrolledTo = idx
                val target = idx.coerceAtLeast(0)
                job?.cancel()
                if (first || PowerSave.reduceNow) {
                    first = false
                    listState.scrollToItem(target)
                } else {
                    job = launch { listState.animateScrollToItem(target) }
                }
            }
            delay(PowerSave.lyricsTickMs())
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // Top padding of a third of the screen: the current line settles at that spot. Bottom reserve so the last lines can be scrolled up.
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = maxHeight * 0.28f, bottom = maxHeight * 0.7f),
        ) {
            itemsIndexed(lines) { i, line ->
                LyricRow(i, current, line.text) { vm.seekTo(line.timeMs) }
            }
        }
    }
}

@Composable
private fun LyricRow(index: Int, current: Int, text: String, onClick: () -> Unit) {
    val targetAlpha = when {
        index == current -> 1f
        current < 0 || index > current -> ALPHA_UPCOMING
        else -> ALPHA_PAST
    }
    val alpha by animateFloatAsState(targetAlpha, mtween(350), label = "lyricAlpha")
    val scale by animateFloatAsState(if (index == current) 1f else 0.93f, mtween(350), label = "lyricScale")
    Text(
        text.ifEmpty { "♪" },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .padding(vertical = 10.dp),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 26.sp,
        lineHeight = 33.sp,
        fontWeight = FontWeight.Bold,
    )
}

/** Thin progress bar above the mini player in the lyrics window (no seeking with it: the full player is for that). */
@Composable
internal fun MiniProgress(vm: PlayerViewModel, durationMs: Long) {
    val pos = remember { mutableLongStateOf(0L) }
    val total = durationMs.coerceAtLeast(1L)
    LaunchedEffect(vm.currentId) {
        while (true) {
            pos.longValue = vm.controller?.currentPosition ?: 0L
            delay(if (PowerSave.reduceNow) PowerSave.progressTickMs().coerceAtLeast(500L) else 250L)
        }
    }
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Box(
        Modifier.fillMaxWidth().height(2.dp).drawBehind {
            drawRect(inactive)
            val f = (pos.longValue.toFloat() / total).coerceIn(0f, 1f)
            drawRect(active, size = Size(size.width * f, size.height))
        },
    )
}
