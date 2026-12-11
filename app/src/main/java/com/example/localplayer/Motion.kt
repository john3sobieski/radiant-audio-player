package com.example.localplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =====================================================================
// The app's single language of motion
//
//  - press: the element is "pressed in" (scale) on a spring, without the standard round Android ripple;
//  - release: a springy return with a slight "overshoot";
//  - toggles: color flows smoothly, the icon "bounces";
//  - shapes and colors do not jump but flow into each other.
// All components below use the same springs so the interface feels cohesive.
// =====================================================================

/** Press spring: fast, with a small bounce. */
private fun <T> pressSpring() = mspring<T>(dampingRatio = 0.5f, stiffness = 650f)

/** Press without a visual "ripple" (power saving). */
internal object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

/**
 * Switch. In normal mode it is the standard Switch with its animation; under power saving it looks the same,
 * but without motion: the thumb snaps into place immediately.
 */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!PowerSave.reduceMotion) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    val cs = MaterialTheme.colorScheme
    val track = if (checked) cs.primary else cs.surfaceContainerHighest
    val thumb = if (checked) cs.onPrimary else cs.outline
    val shape = CircleShape
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.38f)
            .size(width = 52.dp, height = 32.dp)
            .clip(shape)
            .background(track, shape)
            .then(if (checked) Modifier else Modifier.border(2.dp, cs.outline, shape))
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = if (checked) 4.dp else 8.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(if (checked) 24.dp else 16.dp).background(thumb, CircleShape))
    }
}

/** Scale on press. Apply before clickable/clip so the whole element scales. */
@Composable
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = 0.88f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && !PowerSave.reduceMotion) pressedScale else 1f, pressSpring(), label = "pressScale")
    return this.graphicsLayer {
        scaleX = s
        scaleY = s
    }
}

/** Button without ripple: pressed in on tap. Can have a background and any shape (including an animated one). */
@Composable
fun PressBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pressedScale: Float = 0.88f,
    shape: Shape = CircleShape,
    color: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(src, pressedScale)
            .clip(shape)
            .background(color, shape)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Tap on a list row (track, album, playlist): the row is slightly pressed in, and beneath it a
 * rounded highlight in the accent color flashes and slowly fades out. [highlighted] is a constant light
 * highlight (for example, the playing track). The ListItem inside must have a transparent background.
 */
@Composable
fun Modifier.pressableRow(onClick: () -> Unit, highlighted: Boolean = false): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val primary = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        when {
            pressed -> primary.copy(alpha = 0.18f)
            highlighted -> primary.copy(alpha = 0.09f)
            else -> Color.Transparent
        },
        mtween(if (pressed) 80 else 380),
        label = "rowBg",
    )
    val s by animateFloatAsState(if (pressed && !PowerSave.reduceMotion) 0.972f else 1f, mspring(dampingRatio = 0.55f, stiffness = 500f), label = "rowScale")
    val shape = RoundedCornerShape(16.dp)
    return this
        .graphicsLayer {
            scaleX = s
            scaleY = s
        }
        .padding(horizontal = 6.dp)
        .clip(shape)
        .background(bg, shape)
        .clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
}

// ---------------------------------------------------------------------
// Play / Pause
// ---------------------------------------------------------------------

/** Icon that morphs from the "play" triangle into the two "pause" bars (and back) with a spring bounce. */
@Composable
fun PlayPauseIcon(playing: Boolean, tint: Color, iconSize: Dp, modifier: Modifier = Modifier) {
    val t by animateFloatAsState(if (playing) 1f else 0f, mspring(dampingRatio = 0.7f, stiffness = 380f), label = "playPause")
    Canvas(modifier.size(iconSize)) {
        val k = this.size.minDimension / 24f
        // The triangle is cut into two parts, each a quadrilateral, like a pause bar
        val playL = floatArrayOf(7f, 5f, 13f, 8.5f, 13f, 15.5f, 7f, 19f)
        val pauseL = floatArrayOf(6f, 5f, 10f, 5f, 10f, 19f, 6f, 19f)
        val playR = floatArrayOf(13f, 8.5f, 19f, 12f, 19f, 12f, 13f, 15.5f)
        val pauseR = floatArrayOf(14f, 5f, 18f, 5f, 18f, 19f, 14f, 19f)
        fun quad(a: FloatArray, b: FloatArray): Path {
            val p = Path()
            for (i in 0 until 4) {
                val x = (a[2 * i] + (b[2 * i] - a[2 * i]) * t) * k
                val y = (a[2 * i + 1] + (b[2 * i + 1] - a[2 * i + 1]) * t) * k
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            return p
        }
        val round = Stroke(width = 1.8f * k, join = StrokeJoin.Round) // rounds the corners
        for (p in listOf(quad(playL, pauseL), quad(playR, pauseR))) {
            drawPath(p, tint)
            drawPath(p, tint, style = round)
        }
    }
}

/** Main button: a circle when paused, a "soft square" when playing; the shape flows on a spring. */
@Composable
fun PlayPauseButton(playing: Boolean, onClick: () -> Unit, buttonSize: Dp, iconSize: Dp, modifier: Modifier = Modifier) {
    val corner by animateDpAsState(
        if (playing) buttonSize * 0.32f else buttonSize / 2,
        mspring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "playCorner",
    )
    val cs = MaterialTheme.colorScheme
    PressBox(
        onClick = onClick,
        modifier = modifier.size(buttonSize),
        pressedScale = 0.9f,
        shape = RoundedCornerShape(corner.coerceIn(0.dp, buttonSize / 2)),
        color = cs.primary,
    ) {
        PlayPauseIcon(playing, cs.onPrimary, iconSize)
    }
}

/** "Previous" / "Next": on press the icon is pushed in its direction and springs back. */
@Composable
fun SkipButton(
    icon: ImageVector,
    description: String,
    direction: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boxSize: Dp = 52.dp,
    iconSize: Dp = 32.dp,
) {
    val nudge = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    PressBox(
        onClick = {
            onClick()
            if (!PowerSave.reduceMotion) scope.launch {
                nudge.snapTo(0f)
                nudge.animateTo(direction * 9f, mtween(90, easing = FastOutSlowInEasing))
                nudge.animateTo(0f, mspring(dampingRatio = 0.35f, stiffness = 450f))
            }
        },
        modifier = modifier.size(boxSize),
        pressedScale = 0.86f,
    ) {
        Icon(
            icon, description,
            Modifier.size(iconSize).graphicsLayer { translationX = nudge.value.dp.toPx() },
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Toggle button (shuffle, repeat): color flows, the icon "bounces", a dot appears below. */
@Composable
fun ToggleIconButton(
    active: Boolean,
    stateKey: Any,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (tint: Color) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (active) cs.primary else cs.onSurfaceVariant, mtween(220), label = "toggleTint")
    val pop = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(stateKey) {
        if (first) {
            first = false
        } else if (!PowerSave.reduceMotion) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, mspring(dampingRatio = 0.32f, stiffness = 420f))
        }
    }
    val dot by animateFloatAsState(if (active) 1f else 0f, mspring(dampingRatio = 0.55f, stiffness = 500f), label = "toggleDot")
    PressBox(onClick = onClick, modifier = modifier.size(48.dp), pressedScale = 0.8f) {
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { content(tint) }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .size(4.dp)
                .graphicsLayer {
                    scaleX = dot
                    scaleY = dot
                    alpha = dot.coerceIn(0f, 1f)
                }
                .background(cs.primary, CircleShape),
        )
    }
}

/**
 * Large action "pill" ("Play", "Shuffle"): pressed in on tap, and the icon bounces on a spring
 * (or, with [spin], makes a full turn with a bounce).
 */
@Composable
fun ActionPill(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spin: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val anim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val bg by animateColorAsState(
        when {
            !enabled -> cs.onSurface.copy(alpha = 0.12f)
            primary -> cs.primary
            else -> cs.secondaryContainer
        },
        mtween(200), label = "pillBg",
    )
    val fg = when {
        !enabled -> cs.onSurface.copy(alpha = 0.38f)
        primary -> cs.onPrimary
        else -> cs.onSecondaryContainer
    }
    PressBox(
        onClick = {
            onClick()
            if (!PowerSave.reduceMotion) scope.launch {
                anim.snapTo(0f)
                anim.animateTo(1f, mspring(dampingRatio = 0.42f, stiffness = if (spin) 120f else 260f))
            }
        },
        modifier = modifier.height(42.dp),
        enabled = enabled,
        pressedScale = 0.93f,
        shape = RoundedCornerShape(21.dp),
        color = bg,
    ) {
        // Text and icon flow smoothly on state change ("Play" ⇄ "Pause"), the pill width is animated
        AnimatedContent(
            targetState = label to icon,
            transitionSpec = { fadeIn(mtween(200, delayMillis = 60)) togetherWith fadeOut(mtween(120)) },
            label = "pillContent",
        ) { (text, ic) ->
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    ic, null,
                    Modifier.size(20.dp).graphicsLayer {
                        if (spin) {
                            rotationZ = anim.value * 360f
                        } else {
                            val k = 1.4f - 0.4f * anim.value
                            scaleX = k
                            scaleY = k
                        }
                    },
                    tint = fg,
                )
                Spacer(Modifier.width(8.dp))
                Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
            }
        }
    }
}

// ---------------------------------------------------------------------
// Heart
// ---------------------------------------------------------------------

/**
 * Heart: on adding it "jumps out" with a spring bounce and scatters a ring and sparks; on removal
 * it briefly shrinks. A track change does not trigger the animation (the comparison is within one [trackKey]).
 */
@Composable
fun AnimatedHeart(saved: Boolean, trackKey: Any?, enabled: Boolean, description: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (saved) cs.primary else cs.onSurfaceVariant, mtween(250), label = "heartTint")
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(0f) }
    var prev by remember(trackKey) { mutableStateOf(saved) }
    LaunchedEffect(trackKey, saved) {
        val changed = saved != prev
        prev = saved
        if (changed && PowerSave.reduceMotion) {
            // No sparks or bounce: the heart simply changes appearance (color and fill)
            scale.snapTo(1f)
        } else if (changed) {
            if (saved) {
                launch {
                    burst.snapTo(0f)
                    burst.animateTo(1f, mtween(650, easing = LinearOutSlowInEasing))
                }
                scale.snapTo(0.5f)
                scale.animateTo(1f, mspring(dampingRatio = 0.3f, stiffness = 380f))
            } else {
                scale.snapTo(1f)
                scale.animateTo(0.72f, mtween(90))
                scale.animateTo(1f, mspring(dampingRatio = 0.55f, stiffness = 500f))
            }
        }
    }
    val c1 = cs.primary
    val c2 = cs.tertiary
    PressBox(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .drawBehind {
                val p = burst.value
                if (p > 0f && p < 1f) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        c1, radius = 9.dp.toPx() + p * 17.dp.toPx(), center = center,
                        alpha = (1f - p) * 0.6f, style = Stroke(width = (3f * (1f - p) + 0.5f).dp.toPx()),
                    )
                    for (i in 0 until 8) {
                        val ang = i * (2 * PI / 8) + PI / 8
                        val r = 8.dp.toPx() + p * 22.dp.toPx()
                        drawCircle(
                            if (i % 2 == 0) c1 else c2,
                            radius = (3.4f * (1f - p)).dp.toPx(),
                            center = Offset(center.x + (cos(ang) * r).toFloat(), center.y + (sin(ang) * r).toFloat()),
                            alpha = 1f - p,
                        )
                    }
                }
            },
        enabled = enabled,
        pressedScale = 0.82f,
    ) {
        Icon(
            if (saved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        )
    }
}

// ---------------------------------------------------------------------
// Mode switch (themes, equalizer modes)
// ---------------------------------------------------------------------

/**
 * Segmented switch with a sliding "pill": it flows on a spring under the selected item,
 * text color and icon size change smoothly.
 */
@Composable
fun SlidingSelector(
    labels: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(22.dp))
            .background(cs.surfaceContainerHigh)
            .padding(4.dp),
    ) {
        val segW = maxWidth / labels.size
        val x by animateDpAsState(segW * selected, mspring(dampingRatio = 0.72f, stiffness = 420f), label = "thumbX")
        Box(
            Modifier
                .offset(x = x)
                .width(segW)
                .height(52.dp)
                .background(cs.primaryContainer, RoundedCornerShape(18.dp)),
        )
        Row {
            labels.forEachIndexed { i, label ->
                val sel = i == selected
                val c by animateColorAsState(if (sel) cs.onPrimaryContainer else cs.onSurfaceVariant, mtween(220), label = "segColor")
                val sc by animateFloatAsState(if (sel) 1.15f else 1f, mspring(dampingRatio = 0.5f, stiffness = 500f), label = "segScale")
                val src = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .pressScale(src, 0.93f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Tab) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(icons[i], null, Modifier.size(18.dp).graphicsLayer { scaleX = sc; scaleY = sc }, tint = c)
                    Spacer(Modifier.height(2.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = c, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Hint under the switch: on change the text slides in from below and fades in. */
@Composable
fun SelectorCaption(text: String) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (fadeIn(mtween(240, delayMillis = 70)) + slideInVertically(mtween(280)) { it / 3 }) togetherWith fadeOut(mtween(110))
        },
        label = "caption",
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    ) { s ->
        Text(s, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------
// "Three dots" menu
// ---------------------------------------------------------------------

/**
 * The "⋮" button and a popup menu: a heavily rounded card with a shadow, items with icons slide in one by one.
 * The menu is custom (not DropdownMenu) so that on closing it dissolves as smoothly as it appeared:
 * the standard menu disappears almost instantly.
 */
@Composable
fun AppMenu(items: List<Pair<MenuKind, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }   // logical state of the menu
    var shown by remember { mutableStateOf(false) }  // the window stays in composition while the close animation runs
    val progress = remember { Animatable(0f) }       // 0 = hidden, 1 = open
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(open) {
        if (open) {
            shown = true
            if (PowerSave.reduceMotion) progress.snapTo(1f)
            else progress.animateTo(1f, mtween(MENU_ANIM_MS, easing = FastOutSlowInEasing))
        } else if (shown) {
            if (PowerSave.reduceMotion) progress.snapTo(0f)
            else progress.animateTo(0f, mtween(MENU_ANIM_MS, easing = FastOutSlowInEasing))
            shown = false
        }
    }
    Box {
        PressBox(onClick = { open = true }, modifier = Modifier.size(40.dp), pressedScale = 0.82f) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu), tint = cs.onSurfaceVariant)
        }
        if (shown) {
            val density = LocalDensity.current
            val position = remember(density) { MenuPositionProvider(with(density) { MENU_SHADOW_PAD.roundToPx() }, with(density) { 8.dp.roundToPx() }, with(density) { 4.dp.roundToPx() }) }
            Popup(
                popupPositionProvider = position,
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                // The outer padding is needed so the shadow is not clipped by the window boundary
                Box(
                    Modifier
                        .padding(MENU_SHADOW_PAD)
                        .graphicsLayer {
                            val p = progress.value
                            alpha = p
                            val k = 0.85f + 0.15f * p
                            scaleX = k
                            scaleY = k
                            transformOrigin = TransformOrigin(1f, 0f)
                        },
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cs.surfaceContainerHigh,
                        tonalElevation = 0.dp,
                        shadowElevation = 16.dp,
                    ) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            items.forEachIndexed { i, (kind, action) ->
                                AppMenuItem(i, kind) {
                                    open = false
                                    action()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MENU_ANIM_MS = 220
private val MENU_SHADOW_PAD = 24.dp

/** The menu is aligned to the right edge of the "⋮" button, opens downward (or upward if there is no room below) and does not go off screen. */
private class MenuPositionProvider(private val pad: Int, private val margin: Int, private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val minX = margin - pad
        val maxX = (windowSize.width - popupContentSize.width + pad - margin).coerceAtLeast(minX)
        val x = (anchorBounds.right - popupContentSize.width + pad).coerceIn(minX, maxX)
        var y = anchorBounds.bottom + gap - pad
        if (y + popupContentSize.height - pad > windowSize.height - margin) {
            val above = anchorBounds.top - gap - popupContentSize.height + pad
            y = if (above + pad >= margin) above else (windowSize.height - margin - popupContentSize.height + pad).coerceAtLeast(margin - pad)
        }
        return IntOffset(x, y)
    }
}

@Composable
private fun AppMenuItem(index: Int, kind: MenuKind, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val label = stringResource(kind.label)
    val color = if (kind.danger) cs.error else cs.onSurface
    val calm = PowerSave.reduceMotion
    val appear = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (calm) return@LaunchedEffect
        delay(index * 35L)
        appear.animateTo(1f, mtween(240, easing = FastOutSlowInEasing))
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) color.copy(alpha = 0.12f) else Color.Transparent, mtween(if (pressed) 60 else 250), label = "menuBg")
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .padding(horizontal = 8.dp)
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 10.dp.toPx()
            }
            .pressScale(src, 0.95f)
            .clip(shape)
            .background(bg, shape)
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .widthIn(min = 176.dp)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(kind.icon, null, Modifier.size(20.dp), tint = color)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/**
 * Items of the "⋮" menu. The label comes from resources (so it depends on the language), the icon and "danger" are set here:
 * they used to be determined by the start of the Russian label, which cannot be done with translations.
 */
enum class MenuKind(@StringRes val label: Int, val icon: ImageVector, val danger: Boolean = false) {
    ADD_TO_PLAYLIST(R.string.menu_add_to_playlist, Icons.AutoMirrored.Filled.PlaylistAdd),
    ADD_TO_QUEUE(R.string.menu_add_to_queue, Icons.AutoMirrored.Filled.QueueMusic),
    CREATE_STEMS(R.string.menu_create_stems, Icons.Default.GraphicEq),
    RENAME(R.string.menu_rename, Icons.Default.Edit),
    DELETE(R.string.menu_delete, Icons.Default.Delete, danger = true),
    MOVE_UP(R.string.menu_move_up, Icons.Default.ArrowUpward),
    MOVE_DOWN(R.string.menu_move_down, Icons.Default.ArrowDownward),
    REMOVE_FROM_QUEUE(R.string.menu_remove_from_queue, Icons.Default.RemoveCircleOutline, danger = true),
    REMOVE_FROM_PLAYLIST(R.string.menu_remove_from_playlist, Icons.Default.RemoveCircleOutline, danger = true),
}

// ---------------------------------------------------------------------
// Smooth theme change
// ---------------------------------------------------------------------

/** Theme colors flow into each other instead of switching abruptly (used when switching the light/dark theme). */
@Composable
fun ColorScheme.animated(): ColorScheme {
    // In power saving modes colors change immediately: 28 simultaneous color animations on every frame of the transition are expensive
    if (PowerSave.reduceMotion) return this
    val spec = mtween<Color>(360)
    @Composable
    fun a(c: Color): Color = animateColorAsState(c, spec, label = "theme").value
    return copy(
        primary = a(primary), onPrimary = a(onPrimary),
        primaryContainer = a(primaryContainer), onPrimaryContainer = a(onPrimaryContainer),
        secondary = a(secondary), onSecondary = a(onSecondary),
        secondaryContainer = a(secondaryContainer), onSecondaryContainer = a(onSecondaryContainer),
        tertiary = a(tertiary), onTertiary = a(onTertiary),
        tertiaryContainer = a(tertiaryContainer), onTertiaryContainer = a(onTertiaryContainer),
        background = a(background), onBackground = a(onBackground),
        surface = a(surface), onSurface = a(onSurface),
        surfaceVariant = a(surfaceVariant), onSurfaceVariant = a(onSurfaceVariant),
        outline = a(outline), outlineVariant = a(outlineVariant),
        error = a(error), onError = a(onError),
        errorContainer = a(errorContainer), onErrorContainer = a(onErrorContainer),
        surfaceContainerLowest = a(surfaceContainerLowest), surfaceContainerLow = a(surfaceContainerLow),
        surfaceContainer = a(surfaceContainer), surfaceContainerHigh = a(surfaceContainerHigh),
        surfaceContainerHighest = a(surfaceContainerHighest),
    )
}
