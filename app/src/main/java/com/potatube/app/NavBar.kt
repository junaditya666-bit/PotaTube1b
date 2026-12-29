package com.potatube.app

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Nav bar "liquid glass": memburamkan konten di belakangnya (Android 12+), pil membesar saat ditahan,
 * melar dan bergetar saat digeser, lalu memantul saat dilepas.
 */
@Composable
fun LiquidNav(selected: Int, backdrop: GraphicsLayer, onSelect: (Int) -> Unit) {
    val tabs = listOf(Icons.Rounded.Home to "Beranda", Icons.Rounded.SmartDisplay to "Shorts", Icons.Rounded.Person to "Pengguna")
    val position = remember { Animatable(selected.toFloat()) }
    var held by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (held) 1.18f else 1f, spring(0.5f, 900f), label = "grow")
    val blurred = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val pick by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    val blur = Build.VERSION.SDK_INT >= 31
    val fill = MaterialTheme.colorScheme.surface.copy(alpha = if (blur) 0.62f else 0.92f)

    LaunchedEffect(selected) { position.animateTo(selected.toFloat(), spring(0.6f, 380f)) }

    Box(
        Modifier.width(300.dp).height(68.dp)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .clip(CircleShape)
            .drawBehind {
                if (blur) {
                    blurred.renderEffect = BlurEffect(40f, 40f, TileMode.Clamp)
                    blurred.record { translate(-origin.x, -origin.y) { drawLayer(backdrop) } }
                    drawLayer(blurred)
                }
                drawRect(fill)
            }
            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .pointerInput(Unit) {
                val tabWidth = size.width / 3f
                fun slot(x: Float) = (x / tabWidth).toInt().coerceIn(0, 2)
                fun follow(x: Float, stiffness: Float) {
                    scope.launch { position.animateTo((x / tabWidth - 0.5f).coerceIn(0f, 2f), spring(0.77f, stiffness)) }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    held = true
                    var target = slot(down.position.x)
                    follow(down.position.x, 380f)
                    horizontalDrag(down.id) {
                        follow(it.position.x, 900f)
                        if (slot(it.position.x) != target) {
                            target = slot(it.position.x)
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        it.consume()
                    }
                    held = false
                    pick(target)
                    scope.launch { position.animateTo(target.toFloat(), spring(0.5f, 380f)) }
                }
            },
    ) {
        Box(
            Modifier.width(100.dp).fillMaxHeight()
                .graphicsLayer {
                    // Melar mengikuti kecepatan pil
                    val speed = abs(position.velocity)
                    translationX = position.value * size.width
                    scaleX = grow * (1f + (speed * 0.06f).coerceAtMost(0.35f))
                    scaleY = grow * (1f - (speed * 0.025f).coerceAtMost(0.18f))
                }
                .padding(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, (icon, label) ->
                val color = if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                        role = Role.Tab
                        this.selected = index == current
                        onClick { pick(index); true }
                    },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, tint = color)
                    Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
