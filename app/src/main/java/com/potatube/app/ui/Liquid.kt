package com.potatube.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign

/** Tarikan karet ala DynaLock. */
private fun rubber(d: Float, max: Float) = sign(d) * max * (1f - exp(-abs(d) / (max * 2f)))

/** Latar DynaLock: warna dasar dengan pendar biru (kiri atas) dan merah muda (kanan). */
@Composable
fun Modifier.dynaBackground(): Modifier {
    val base = MaterialTheme.colorScheme.background
    return drawBehind {
        val radius = (size.width * .95f).coerceAtLeast(1f)
        drawRect(base)
        drawRect(Brush.radialGradient(listOf(Color(0x266C8CFF), Color.Transparent), Offset(size.width * .08f, size.height * .04f), radius))
        drawRect(Brush.radialGradient(listOf(Color(0x1FFF7AA8), Color.Transparent), Offset(size.width, size.height * .42f), radius))
    }
}

/** Merekam isi layar agar bisa diburamkan oleh kaca di atasnya. Kaca TIDAK boleh berada di dalamnya. */
fun Modifier.recordBackdrop(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

@Composable
fun glassRim(): Brush = Brush.verticalGradient(
    if (isSystemInDarkTheme()) listOf(Color(0x80FFFFFF), Color(0x1FFFFFFF), Color(0x33FFFFFF))
    else listOf(Color.White, Color(0x80FFFFFF), Color(0xD9FFFFFF))
)

/** Liquid Glass: blur latar (Android 12+), semi-transparan kontras tinggi di bawahnya, border 1dp bercahaya. */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    backdrop: GraphicsLayer? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val dark = isSystemInDarkTheme()
    val blur = backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val layer = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { 20.dp.toPx() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val tint = when {
        blur && dark -> listOf(Color(0x80303236), Color(0x8C1E1F20))
        blur -> listOf(Color(0xBFFFFFFF), Color(0x8CFFFFFF))
        dark -> listOf(Color(0xF22C2E31), Color(0xF21E1F20))
        else -> listOf(Color(0xFAFFFFFF), Color(0xF2EEF3FB))
    }
    val rim = glassRim()
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .shadow(8.dp, shape, clip = false, ambientColor = Color(0x40000000), spotColor = Color(0x40000000))
                .onGloballyPositioned { origin = it.positionInRoot() }
                .clip(shape)
                .drawBehind {
                    if (blur && backdrop != null) {
                        layer.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                        layer.record { translate(-origin.x, -origin.y) { drawLayer(backdrop) } }
                        drawLayer(layer)
                    }
                    drawRect(Brush.verticalGradient(tint))
                }
                .border(1.dp, rim, shape)
        )
        content()
    }
}

/** Efek tekan kartu DynaLock: mengecil ke 0,96. */
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) .96f else 1f, tween(120, easing = LinearOutSlowInEasing), label = "press")
    return graphicsLayer {
        scaleX = s
        scaleY = s
    }.clickable(source, null, onClick = onClick)
}

/** Tombol kaca DynaLock: membesar saat ditekan, tertarik mengikuti jari, ada kilau di titik sentuh. */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    backdrop: GraphicsLayer? = null,
    label: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    var down by remember { mutableStateOf(false) }
    var delta by remember { mutableStateOf(Offset.Zero) }
    var spot by remember { mutableStateOf(Offset.Zero) }
    val lift by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = .55f, stiffness = 700f), label = "lift")
    val pull by animateOffsetAsState(delta, spring(dampingRatio = .55f, stiffness = 500f), label = "pull")
    val source = remember { MutableInteractionSource() }
    Glass(
        modifier
            .graphicsLayer {
                translationX = pull.x * .6f
                translationY = pull.y * .6f
                scaleX = 1f + lift * .08f + abs(pull.x) / size.width.coerceAtLeast(1f) * .8f
                scaleY = 1f + lift * .08f + abs(pull.y) / size.height.coerceAtLeast(1f) * .5f
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val start = awaitFirstDown(requireUnconsumed = false)
                    down = true
                    spot = start.position
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                        if (!change.pressed) break
                        spot = change.position
                        val d = change.position - start.position
                        delta = Offset(rubber(d.x, 12.dp.toPx()), rubber(d.y, 6.dp.toPx()))
                    }
                    down = false
                    delta = Offset.Zero
                }
            }
            .clickable(source, null, onClickLabel = label, onClick = onClick),
        shape,
        backdrop
    ) {
        Box(
            Modifier.matchParentSize().clip(shape).drawBehind {
                if (lift > .01f) {
                    val r = 90.dp.toPx()
                    val shine = Color.White.copy(alpha = (.5f * lift).coerceIn(0f, 1f))
                    drawCircle(Brush.radialGradient(listOf(shine, Color.Transparent), spot, r), r, spot)
                }
            }
        )
        content()
    }
}

/**
 * Pil DynaLock di dalam kapsul kaca: membesar saat ditahan, melar mengikuti jari (getar halus),
 * lalu memantul saat dilepas.
 */
@Composable
fun LiquidSegment(
    count: Int,
    index: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GraphicsLayer? = null,
    item: @Composable (Int, Boolean) -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val pos = remember { Animatable(index.toFloat()) }
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = .6f, stiffness = 900f), label = "lift")
    val shown by remember(count) { derivedStateOf { pos.value.roundToInt().coerceIn(0, count - 1) } }
    val select by rememberUpdatedState(onSelect)
    val container = MaterialTheme.colorScheme.primaryContainer
    val rim = glassRim()

    LaunchedEffect(index) {
        if (!held && pos.targetValue != index.toFloat()) pos.animateTo(index.toFloat(), spring(.77f, 380f))
    }

    Glass(modifier, CircleShape, backdrop) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
            val cell = maxWidth / count
            Box(
                Modifier
                    .width(cell)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val w = size.width
                        translationX = pos.value * w
                        val stretch = (abs(pos.velocity) * w / density / 2500f).coerceAtMost(.3f)
                        scaleX = (1f + lift * .12f) * (1f + stretch)
                        scaleY = (1f + lift * .3f) * (1f - stretch * .5f)
                    }
                    .background(container.copy(alpha = (1f - lift * .5f).coerceIn(0f, 1f)), CircleShape)
                    .border(1.dp, rim, CircleShape)
            )
            Row(
                Modifier.fillMaxSize().pointerInput(count) {
                    awaitEachGesture {
                        val start = awaitFirstDown()
                        val w = size.width.toFloat() / count
                        var target = (start.position.x / w).toInt().coerceIn(0, count - 1)
                        var tick = Int.MIN_VALUE
                        var moved = false
                        held = true
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        val first = target.toFloat()
                        scope.launch { pos.animateTo(first, spring(.77f, 380f)) }
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                            if (!change.pressed) break
                            if (!moved && abs(change.position.x - start.position.x) > viewConfiguration.touchSlop) moved = true
                            if (!moved) continue
                            change.consume()
                            val raw = change.position.x / w - .5f
                            val inside = raw.coerceIn(0f, count - 1f)
                            target = inside.roundToInt()
                            val goal = inside + rubber(raw - inside, .18f)
                            scope.launch { pos.animateTo(goal, spring(.75f, 1400f)) }
                            val step = (raw * 4f).roundToInt()
                            if (step != tick) {
                                tick = step
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                        held = false
                        select(target)
                        val last = target.toFloat()
                        scope.launch { pos.animateTo(last, spring(dampingRatio = .5f, stiffness = 380f)) }
                    }
                }
            ) {
                repeat(count) { i ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics {
                            role = Role.Tab
                            selected = i == index
                            onClick { select(i); true }
                        },
                        contentAlignment = Alignment.Center
                    ) { item(i, i == shown) }
                }
            }
        }
    }
}

/** Slider DynaLock: trek 6dp dan knob pil yang berubah jadi lensa saat diseret. */
@Composable
fun LiquidSlider(value: Float, onScrub: (Float) -> Unit, onDone: (Float) -> Unit, modifier: Modifier = Modifier) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(0f) }
    val lift by animateFloatAsState(if (dragging) 1f else 0f, spring(dampingRatio = .6f, stiffness = 900f), label = "thumb")
    val scrub by rememberUpdatedState(onScrub)
    val done by rememberUpdatedState(onDone)
    val primary = MaterialTheme.colorScheme.primary
    val shown = (if (dragging) local else value).coerceIn(0f, 1f)
    Box(
        modifier
            .height(36.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val start = awaitFirstDown()
                    dragging = true
                    local = (start.position.x / size.width).coerceIn(0f, 1f)
                    scrub(local)
                    drag(start.id) { change ->
                        change.consume()
                        local = (change.position.x / size.width).coerceIn(0f, 1f)
                        scrub(local)
                    }
                    done(local)
                    dragging = false
                }
            }
            .drawBehind {
                val track = 6.dp.toPx()
                val top = (size.height - track) / 2
                drawRoundRect(Color(0x66787880), Offset(0f, top), Size(size.width, track), CornerRadius(track))
                drawRoundRect(primary, Offset(0f, top), Size(size.width * shown, track), CornerRadius(track))
                val w = 30.dp.toPx() * (1f + lift * .4f)
                val h = 20.dp.toPx() * (1f + lift * .5f)
                val corner = Offset(size.width * shown - w / 2, (size.height - h) / 2)
                val fill = Color.White.copy(alpha = (1f - lift * .8f).coerceIn(0f, 1f))
                drawRoundRect(fill, corner, Size(w, h), CornerRadius(h))
                drawRoundRect(Color.White, corner, Size(w, h), CornerRadius(h), style = Stroke(1.5.dp.toPx()))
            }
    )
}

/** "Circle animation" DynaLock sebagai transisi membuka halaman. */
@Composable
fun Modifier.circleReveal(): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(480, easing = CubicBezierEasing(0f, 0f, .58f, 1f))) }
    return drawWithContent {
        val p = progress.value
        if (p >= 1f) {
            drawContent()
        } else {
            val path = Path().apply {
                addOval(Rect(Offset(size.width / 2f, size.height * .85f), hypot(size.width, size.height) * p))
            }
            clipPath(path) { this@drawWithContent.drawContent() }
        }
    }
}

private fun vector(path: String): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
        .build()

/** Ikon yang tidak ada di material-icons-core. */
object PotaIcons {
    val Pause = vector("M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val Chat = vector("M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z")
    val Comment = vector("M21.99 4c0-1.1-.89-2-1.99-2H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h14l4 4-.01-18zM18 14H6v-2h12v2zm0-3H6V9h12v2zm0-3H6V6h12v2z")
    val Bookmark = vector("M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2zm0 15l-5-2.18L7 18V5h10v13z")
    val Bookmarked = vector("M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2z")
    val Shorts = vector("M17 1H7c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-2-2-2zm-7 15V8l6 4-6 4z")
    val Pip = vector("M19 11h-8v6h8v-6zm4 8V4.98C23 3.88 22.1 3 21 3H3c-1.1 0-2 .88-2 1.98V19c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2zm-2 .02H3V4.97h18v14.05z")
    val Fullscreen = vector("M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z")
    val FullscreenExit = vector("M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z")
}
