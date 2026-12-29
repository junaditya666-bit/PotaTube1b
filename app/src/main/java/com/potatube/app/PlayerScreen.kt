package com.potatube.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.schabi.newpipe.extractor.stream.StreamInfoItem

@Composable
fun VideoSurface(player: Player) {
    AndroidView(
        factory = { PlayerView(it).apply { useController = false } },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.player = null },
        update = { it.player = player },
    )
}

@Composable
fun PlayerScreen(act: MainActivity, onClose: () -> Unit, onOpen: (String) -> Unit) {
    val url = Playback.url ?: return
    val info = Playback.info
    val player = act.player
    val view = LocalView.current
    val ctx = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val full = landscape || act.inPip
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var comments by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(player.playWhenReady) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            view.keepScreenOn = player.isPlaying
            delay(250)
        }
    }
    LaunchedEffect(controls, playing, menu, scrub) {
        if (controls && playing && !menu && scrub == null) {
            delay(3500)
            controls = false
        }
    }
    val bars = WindowCompat.getInsetsController(act.window, view)
    LaunchedEffect(landscape) {
        if (landscape) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(Unit) {
        onDispose {
            view.keepScreenOn = false
            bars.show(WindowInsetsCompat.Type.systemBars())
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    BackHandler {
        if (landscape) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            onClose()
        }
    }

    Surface(Modifier.fillMaxSize().reveal(0.5f, 1f), color = if (full) Color.Black else MaterialTheme.colorScheme.background) {
        Column(if (full) Modifier else Modifier.glow().statusBarsPadding()) {
            Box(
                if (full) Modifier.fillMaxSize().background(Color.Black)
                else Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
            ) {
                VideoSurface(player)
                Box(
                    Modifier.matchParentSize()
                        .background(Color.Black.copy(alpha = if (controls && !act.inPip) 0.4f else 0f))
                        .clickable(interactionSource = null, indication = null) { controls = !controls },
                )
                if (info == null && Playback.error == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
                Playback.error?.let {
                    Text(it, Modifier.align(Alignment.TopCenter).padding(top = 52.dp, start = 16.dp, end = 16.dp), color = Color.White, textAlign = TextAlign.Center)
                }
                if (controls && !act.inPip) Dark {
                    Row(Modifier.align(Alignment.TopStart).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Kecilkan") }
                        Spacer(Modifier.weight(1f))
                        Box {
                            TextButton({ menu = true }) { Text(Playback.quality?.let { "${it.height}p" } ?: "Auto", color = Color.White) }
                            DropdownMenu(menu, { menu = false }) {
                                info?.qualities()?.forEach { choice ->
                                    DropdownMenuItem({ Text("${choice.height}p") }, {
                                        menu = false
                                        Playback.changeQuality(act.applicationContext, player, choice)
                                    })
                                }
                            }
                        }
                        IconButton({
                            act.requestedOrientation =
                                if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }) { Icon(if (landscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Layar penuh") }
                    }
                    Row(
                        Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton({ player.seekBack() }) { Icon(Icons.Rounded.Replay10, "Mundur 10 detik") }
                        Glass({
                            if (player.playbackState == Player.STATE_ENDED) {
                                player.seekTo(0)
                                player.play()
                            } else if (player.playWhenReady) {
                                player.pause()
                            } else {
                                player.play()
                            }
                        }) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", Modifier.size(32.dp)) }
                        IconButton({ player.seekForward() }) { Icon(Icons.Rounded.Forward10, "Maju 10 detik") }
                    }
                    Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp)) {
                        val shown = scrub?.let { (it * duration).toLong() } ?: position
                        Text("${clock(shown / 1000)} / ${clock(duration / 1000)}", fontSize = 12.sp)
                        PillSlider(
                            scrub ?: if (duration > 0) position.toFloat() / duration else 0f,
                            onChange = { scrub = it },
                            onDone = {
                                scrub?.let { player.seekTo((it * duration).toLong()) }
                                scrub = null
                            },
                        )
                    }
                }
            }
            if (!full) LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (info != null) {
                    val video = Video(url, info.name, info.uploaderName.orEmpty(), info.uploaderUrl.orEmpty(), info.thumbnails.best())
                    val channel = Video(video.channelUrl, video.channel, video.channel, video.channelUrl, info.uploaderAvatars.best())
                    item { Text(info.name, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AsyncImage(channel.thumb, null, Modifier.size(40.dp).clip(CircleShape))
                            Text(channel.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            SocialButton(
                                "subs", channel, Icons.Rounded.PersonAdd, Icons.Rounded.Check,
                                if (Cloud.has("subs", channel.url)) "Disubscribe" else "Subscribe",
                            )
                        }
                    }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SocialButton("likes", video, Icons.Rounded.FavoriteBorder, Icons.Rounded.Favorite, "Like")
                            SocialButton("saved", video, Icons.Rounded.BookmarkBorder, Icons.Rounded.Bookmark, "Simpan")
                            Glass({ share(ctx, url) }) {
                                Icon(Icons.Rounded.Share, null)
                                Text("Bagikan", fontSize = 13.sp)
                            }
                            SendToChat(video)
                            Glass({ comments = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Comment, null)
                                Text("Komentar", fontSize = 13.sp)
                            }
                        }
                    }
                    item { Text("Selanjutnya", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    items(info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.video() }) { next ->
                        VideoCard(next) { onOpen(next.url) }
                    }
                }
            }
        }
    }
    if (comments) CommentsSheet(url) { comments = false }
}

@Composable
private fun SendToChat(video: Video) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    DisposableEffect(open) {
        val registration = if (open) Cloud.dms { contacts = it } else null
        onDispose { registration?.remove() }
    }
    Box {
        Glass({
            open = Cloud.me != null
            if (!open) toast(ctx, if (Cloud.enabled) "Masuk dulu di tab Pengguna" else "Firebase belum dipasang (lihat PROGRESS.md)")
        }) {
            Icon(Icons.AutoMirrored.Rounded.Send, null)
            Text("Kirim ke Chat", fontSize = 13.sp)
        }
        DropdownMenu(open, { open = false }) {
            fun send(path: String) {
                Cloud.send(path, "Tonton video ini", video)
                open = false
                toast(ctx, "Terkirim")
            }
            DropdownMenuItem({ Text("Global Chat") }, { send("global") })
            contacts.forEach { (room, name) -> DropdownMenuItem({ Text("@$name") }, { send("dms/$room/messages") }) }
        }
    }
}
