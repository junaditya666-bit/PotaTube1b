package com.potatube.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import coil.compose.AsyncImage
import com.potatube.app.data.ChannelItem
import com.potatube.app.data.VideoItem
import com.potatube.app.data.Yt
import com.potatube.app.data.readable
import com.potatube.app.player.PlayerHub
import com.potatube.app.player.Sources
import kotlinx.coroutines.CancellationException

@Composable
fun ShortsScreen(app: AppState) {
    val context = LocalContext.current
    val player = remember { Sources.newPlayer(context.applicationContext).apply { repeatMode = Player.REPEAT_MODE_ONE } }
    var portrait by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    var commentsFor by remember { mutableStateOf<String?>(null) }
    var started by remember { mutableStateOf(true) }
    val pager = rememberPagerState(initialPage = app.shortsIndex) { app.shorts.size }
    val current = app.shorts.getOrNull(pager.settledPage)

    DisposableEffect(Unit) {
        PlayerHub.player.pause()
        player.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                portrait = videoSize.height >= videoSize.width
            }

            override fun onPlayerError(error: PlaybackException) {
                failure = "Gagal memutar (${error.errorCodeName}). Geser ke video lain."
            }
        })
        onDispose { player.release() }
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) started = false
            if (event == Lifecycle.Event.ON_START) started = true
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    // Berhenti saat tertutup halaman lain atau aplikasi di latar.
    LaunchedEffect(started, app.stack.size) { player.playWhenReady = started && app.stack.isEmpty() }

    LaunchedEffect(Unit) { if (app.shorts.isEmpty()) app.loadShorts() }
    LaunchedEffect(current?.url) {
        player.stop()
        player.clearMediaItems()
        failure = null
        val video = current ?: return@LaunchedEffect
        app.shortsIndex = pager.settledPage
        if (pager.settledPage >= app.shorts.size - 3) app.loadShorts()
        try {
            val info = Yt.stream(video.url)
            val quality = Sources.pick(Sources.qualities(info), 720)
            player.setMediaSource(Sources.build(video, info, quality))
            player.prepare()
            player.playWhenReady = started && app.stack.isEmpty()
            // Siapkan video berikutnya agar gesernya terasa instan.
            app.shorts.getOrNull(pager.settledPage + 1)?.let { next -> runCatching { Yt.stream(next.url) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e.readable()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (app.shorts.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val message = app.shortsError
                if (message == null) CircularProgressIndicator(color = Color.White)
                else {
                    Text(message, color = Color.White)
                    PillButton("Coba lagi", { app.loadShorts() })
                }
            }
        }
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { app.shorts[it].url }) { page ->
            val video = app.shorts[page]
            ShortPage(
                app, video,
                player = if (page == pager.settledPage) player else null,
                zoom = portrait,
                failure = if (page == pager.settledPage) failure else null,
                onComments = { commentsFor = video.url }
            )
        }
    }
    commentsFor?.let { url -> CommentsSheet(url) { commentsFor = null } }
}

@Composable
private fun ShortPage(
    app: AppState,
    video: VideoItem,
    player: Player?,
    zoom: Boolean,
    failure: String?,
    onComments: () -> Unit
) {
    val layer = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().recordBackdrop(layer).background(Color.Black)) {
            AsyncImage(video.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (player != null) VideoSurface(player, true, Modifier.fillMaxSize(), zoom)
        }
        Box(
            Modifier.matchParentSize().pointerInput(player) {
                detectTapGestures { player?.let { if (it.isPlaying) it.pause() else it.play() } }
            }
        )
        if (failure != null) Text(failure, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp))

        Column(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, end = 88.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(video.uploader, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.pressable { app.openChannel(video.uploaderUrl) })
            Text(video.title, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }

        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 10.dp, bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val subscribed = app.isSubscribed(video.uploaderUrl)
            val liked = app.isLiked(video)
            val saved = app.isSaved(video)
            ShortAction(if (subscribed) Icons.Rounded.Check else Icons.Rounded.Add, if (subscribed) "Diikuti" else "Subscribe", layer) {
                app.toggleSubscribe(ChannelItem(video.uploaderUrl, video.uploader, video.avatar))
            }
            ShortAction(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Suka", layer,
                tint = if (liked) Color(0xFFEA4335) else Color.Unspecified
            ) { app.toggleLike(video) }
            ShortAction(PotaIcons.Comment, "Komentar", layer, onClick = onComments)
            ShortAction(if (saved) PotaIcons.Bookmarked else PotaIcons.Bookmark, "Simpan", layer) { app.toggleSave(video) }
            ShortAction(Icons.Rounded.Share, "Share", layer) { app.share(video) }
        }
    }
}

@Composable
private fun ShortAction(
    icon: ImageVector,
    label: String,
    backdrop: GraphicsLayer,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(icon, label, onClick, size = 50.dp, tint = tint, backdrop = backdrop)
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}
