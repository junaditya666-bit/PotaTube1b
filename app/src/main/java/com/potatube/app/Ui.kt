package com.potatube.app

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.hypot

// Gaya DynaLock: warna, radius, pegas, dan kurva transisi
val CardShape = RoundedCornerShape(24.dp)
val SubShape = RoundedCornerShape(18.dp)
val RevealEase = CubicBezierEasing(0f, 0f, 0.58f, 1f)

@Composable
fun PotaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFA8C7FA), onPrimary = Color(0xFF062E6F),
        secondaryContainer = Color(0xFF004A77), onSecondaryContainer = Color(0xFFC2E7FF),
        background = Color(0xFF131314), onBackground = Color(0xFFE3E3E3),
        surface = Color(0xFF1E1F20), onSurface = Color(0xFFE3E3E3), onSurfaceVariant = Color(0xFFC4C7C5),
        surfaceContainer = Color(0xFF1E1F20), surfaceContainerLow = Color(0xFF1E1F20),
    ) else lightColorScheme(
        primary = Color(0xFF0B57D0), onPrimary = Color.White,
        secondaryContainer = Color(0xFFD3E3FD), onSecondaryContainer = Color(0xFF041E49),
        background = Color(0xFFF8FAFD), onBackground = Color(0xFF1F1F1F),
        surface = Color.White, onSurface = Color(0xFF1F1F1F), onSurfaceVariant = Color(0xFF444746),
        surfaceContainer = Color.White, surfaceContainerLow = Color.White,
    )
    MaterialTheme(colorScheme = colors, content = content)
}

/** Selalu gelap dengan isi putih, untuk kontrol di atas video. */
@Composable
fun Dark(content: @Composable () -> Unit) = PotaTheme(dark = true) {
    CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
}

/** Pendar radial biru (kiri atas) dan pink (kanan tengah). */
fun Modifier.glow() = drawBehind {
    if (size.width > 0f) {
        drawRect(Brush.radialGradient(listOf(Color(0x336C8CFF), Color.Transparent), Offset.Zero, size.width))
        drawRect(Brush.radialGradient(listOf(Color(0x29FF7AA8), Color.Transparent), Offset(size.width, size.height / 2), size.width * 0.9f))
    }
}

/** Circle reveal: lingkaran membesar dari titik (x, y), dalam pecahan ukuran layar. */
@Composable
fun Modifier.reveal(x: Float, y: Float): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(450, easing = RevealEase)) }
    return graphicsLayer {
        val p = progress.value
        clip = p < 1f
        shape = GenericShape { s, _ -> addOval(Rect(Offset(s.width * x, s.height * y), p * hypot(s.width, s.height))) }
    }
}

/** Tombol kaca: gradien putih + rim terang; ditekan membesar dan tertarik ke jari. */
@Composable
fun Glass(onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var pull by remember { mutableStateOf(Offset.Zero) }
    val grow by animateFloatAsState(if (pressed) 1.1f else 1f, spring(0.6f, 900f), label = "grow")
    val shift by animateOffsetAsState(pull, spring(0.77f, 380f), label = "pull")
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .graphicsLayer { scaleX = grow; scaleY = grow; translationX = shift.x; translationY = shift.y }
            .clip(CircleShape)
            .background((if (active) colors.secondaryContainer else colors.surface).copy(alpha = 0.85f))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.2f), Color.Transparent)))
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            .clickable(source, indication = null, onClick = onClick)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val start = awaitFirstDown(requireUnconsumed = false).position
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Final).changes.first()
                        if (!change.pressed || change.isConsumed) break
                        pull = (change.position - start) * 0.15f
                    }
                    pull = Offset.Zero
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Slider 6dp dengan knob berbentuk pil. */
@Composable
fun PillSlider(value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    var dragging by remember { mutableStateOf(false) }
    val knob by animateFloatAsState(if (dragging) 1.3f else 1f, spring(0.6f, 900f), label = "knob")
    Canvas(
        Modifier.fillMaxWidth().height(32.dp).pointerInput(Unit) {
            fun at(x: Float) = change((x / size.width).coerceIn(0f, 1f))
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                dragging = true
                at(down.position.x)
                horizontalDrag(down.id) { at(it.position.x); it.consume() }
                dragging = false
                done()
            }
        },
    ) {
        val x = size.width * value.coerceIn(0f, 1f)
        val h = 6.dp.toPx()
        val w = 24.dp.toPx() * knob
        val t = 16.dp.toPx() * knob
        drawRoundRect(color.copy(alpha = 0.3f), Offset(0f, center.y - h / 2), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(color, Offset(0f, center.y - h / 2), Size(x, h), CornerRadius(h / 2))
        drawRoundRect(Color.White, Offset(x - w / 2, center.y - t / 2), Size(w, t), CornerRadius(t / 2))
    }
}

@Composable
fun TopBar(title: String, onChat: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Glass(onChat) { Icon(Icons.AutoMirrored.Rounded.Chat, "Chat") }
    }
}

@Composable
fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center)
        if (action != null) Glass(onAction) { Text(action) }
    }
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator() }
}

fun clock(seconds: Long): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun VideoCard(video: Video, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box {
            AsyncImage(video.thumb, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(SubShape), contentScale = ContentScale.Crop)
            if (video.duration > 0) Text(
                clock(video.duration), color = Color.White, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(video.title, Modifier.padding(start = 8.dp, top = 10.dp, end = 8.dp), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(video.channel, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
    }
}

fun toast(ctx: Context, message: String) {
    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
}

fun share(ctx: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    ctx.startActivity(Intent.createChooser(send, "Bagikan"))
}

/** Subscribe / Like / Simpan. [kind] = "subs", "likes", atau "saved". */
@Composable
fun SocialButton(kind: String, video: Video, icon: ImageVector, iconOn: ImageVector, label: String) {
    val ctx = LocalContext.current
    val on = Cloud.has(kind, video.url)
    Glass(
        {
            if (!Cloud.enabled) toast(ctx, "Firebase belum dipasang (lihat PROGRESS.md)")
            else if (Cloud.me == null) toast(ctx, "Masuk dulu di tab Pengguna")
            else Cloud.toggle(kind, video)
        },
        active = on,
    ) {
        Icon(if (on) iconOn else icon, null)
        Text(label, fontSize = 13.sp)
    }
}
