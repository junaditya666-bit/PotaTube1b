package com.potatube.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.potatube.app.data.ChannelItem
import com.potatube.app.data.VideoItem

fun compact(n: Long): String = when {
    n < 0 -> ""
    n < 1_000 -> "$n"
    n < 1_000_000 -> "%.1f rb".format(n / 1_000.0)
    n < 1_000_000_000 -> "%.1f jt".format(n / 1_000_000.0)
    else -> "%.1f M".format(n / 1_000_000_000.0)
}

fun clock(seconds: Long): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)

fun meta(v: VideoItem): String =
    listOf(v.uploader, if (v.views >= 0) "${compact(v.views)} x ditonton" else "", v.date)
        .filter { it.isNotBlank() }.joinToString(" · ")

@Composable
fun muted(): Color = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun screenPadding(top: Dp = 84.dp, bottom: Dp = 104.dp): PaddingValues = PaddingValues(
    start = 12.dp,
    end = 12.dp,
    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + top,
    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + bottom
)

/** Kartu DynaLock: radius 24dp, mengecil saat ditekan. */
@Composable
fun PotaCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val base = modifier.fillMaxWidth()
    Column(
        (if (onClick != null) base.pressable(onClick) else base)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(start = 4.dp, top = 6.dp),
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall
    )
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    icon: ImageVector? = null,
    backdrop: GraphicsLayer? = null
) {
    GlassButton(onClick, modifier.height(40.dp), CircleShape, backdrop, text) {
        val color = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        val fill = if (filled) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier
        Row(
            Modifier.fillMaxHeight().then(fill).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = color)
            Text(text, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Color.Unspecified,
    backdrop: GraphicsLayer? = null
) {
    GlassButton(onClick, modifier.size(size), CircleShape, backdrop, label) {
        val color = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint
        Icon(icon, label, Modifier.size(size * .5f), tint = color)
    }
}

@Composable
fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    PotaCard {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        if (action != null) PillButton(action, onAction)
    }
}

@Composable
fun PillField(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    action: ImeAction = ImeAction.Done,
    onAction: () -> Unit = {}
) {
    TextField(
        value, onValue, modifier,
        placeholder = { Text(hint) },
        singleLine = true,
        shape = CircleShape,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text, imeAction = action),
        keyboardActions = KeyboardActions(onDone = { onAction() }, onSearch = { onAction() }, onSend = { onAction() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        )
    )
}

@Composable
fun Avatar(url: String, name: String, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(name.take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        if (url.isNotEmpty()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun VideoCard(video: VideoItem, onClick: () -> Unit) {
    PotaCard(onClick = onClick) {
        Box {
            AsyncImage(
                video.thumbnail, null,
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop
            )
            if (video.duration > 0) Text(
                clock(video.duration), color = Color.White, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    .background(Color(0xCC000000), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(video.avatar, video.uploader, 36.dp)
            Column(Modifier.weight(1f)) {
                Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(meta(video), style = MaterialTheme.typography.bodySmall, color = muted(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SubscribeButton(app: AppState, channel: ChannelItem) {
    val on = app.isSubscribed(channel.url)
    PillButton(if (on) "Diikuti" else "Subscribe", { app.toggleSubscribe(channel) }, filled = !on)
}

@Composable
fun ChannelRow(app: AppState, channel: ChannelItem) {
    PotaCard(onClick = { app.openChannel(channel.url) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(channel.avatar, channel.name, 46.dp)
            Column(Modifier.weight(1f)) {
                Text(channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (channel.subscribers >= 0) Text("${compact(channel.subscribers)} subscriber", style = MaterialTheme.typography.bodySmall, color = muted())
            }
            SubscribeButton(app, channel)
        }
    }
}

@Composable
fun PersonRow(name: String, subtitle: String, onClick: () -> Unit) {
    PotaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar("", name, 40.dp)
            Column {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = muted(), maxLines = 1)
            }
        }
    }
}
