package com.potatube.app

import android.view.LayoutInflater
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import org.schabi.newpipe.extractor.stream.StreamInfo

private val shortsCache = mutableStateListOf<Video>()
private var shortsPage = 0

@Composable
fun ShortsScreen(onChat: () -> Unit, active: Boolean) {
    val ctx = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(ctx).setAudioAttributes(AudioAttributes.DEFAULT, true).build()
            .apply { repeatMode = Player.REPEAT_MODE_ONE }
    }
    val pager = rememberPagerState(initialPage = shortsPage) { shortsCache.size }
    var info by remember { mutableStateOf<StreamInfo?>(null) }
    var ready by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var commentsFor by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "Gagal memutar (${e.errorCodeName})"
                ready = null
            }
        })
        onDispose { player.release() }
    }

    // Isi awal, lalu tambah saat mendekati akhir daftar
    LaunchedEffect(pager.currentPage, attempt) {
        if (pager.currentPage >= shortsCache.size - 3) {
            try {
                val more = Yt.shorts(Cloud.library["subs"].orEmpty().map { it.url })
                shortsCache.addAll(more.filter { candidate -> shortsCache.none { it.url == candidate.url } })
                if (shortsCache.isEmpty()) error = "Shorts belum ditemukan"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Gagal memuat: ${e.message}"
            }
        }
    }

    val current = shortsCache.getOrNull(pager.settledPage)?.url
    LaunchedEffect(current, attempt) {
        player.stop()
        player.clearMediaItems()
        ready = null
        info = null
        paused = false
        if (current == null) return@LaunchedEffect
        error = null
        shortsPage = pager.settledPage
        try {
            val loaded = Yt.info(current)
            play(ctx.applicationContext, player, current, loaded, loaded.qualities().pick(720), 0)
            info = loaded
            ready = current
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Gagal memuat: ${e.message}"
        }
    }
    LaunchedEffect(active, paused, ready) { player.playWhenReady = active && !paused }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { player.playWhenReady = active && !paused }

    Dark {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VerticalPager(pager, Modifier.fillMaxSize()) { page ->
                val item = shortsCache.getOrNull(page) ?: return@VerticalPager
                val loaded = info.takeIf { ready == item.url }
                val video = Video(
                    item.url, loaded?.name ?: item.title, loaded?.uploaderName ?: item.channel,
                    loaded?.uploaderUrl ?: item.channelUrl, item.thumb,
                )
                Box(Modifier.fillMaxSize()) {
                    if (loaded != null && page == pager.settledPage) ShortSurface(player)
                    else AsyncImage(item.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) { paused = !paused })
                    if (paused) Icon(Icons.Rounded.PlayArrow, "Dijeda", Modifier.align(Alignment.Center).size(72.dp))
                    if (loaded == null) {
                        val message = error
                        if (message == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
                        else Box(Modifier.align(Alignment.Center)) { Notice(message, "Coba lagi") { attempt++ } }
                    }
                    Column(
                        Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, end = 140.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (video.channelUrl.isNotEmpty()) {
                            val channel = Video(video.channelUrl, video.channel, video.channel, video.channelUrl, loaded?.uploaderAvatars?.best())
                            Text("@${video.channel.removePrefix("@")}", fontWeight = FontWeight.Bold)
                            SocialButton(
                                "subs", channel, Icons.Rounded.PersonAdd, Icons.Rounded.Check,
                                if (Cloud.has("subs", channel.url)) "Disubscribe" else "Subscribe",
                            )
                        }
                        Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(
                        Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 12.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        SocialButton("likes", video, Icons.Rounded.FavoriteBorder, Icons.Rounded.Favorite, "Like")
                        Glass({ commentsFor = video.url }) {
                            Icon(Icons.AutoMirrored.Rounded.Comment, null)
                            Text("Komentar", fontSize = 13.sp)
                        }
                        SocialButton("saved", video, Icons.Rounded.BookmarkBorder, Icons.Rounded.Bookmark, "Simpan")
                        Glass({ share(ctx, video.url) }) {
                            Icon(Icons.Rounded.Share, null)
                            Text("Bagikan", fontSize = 13.sp)
                        }
                    }
                }
            }
            TopBar("Shorts", onChat)
            if (shortsCache.isEmpty()) {
                val message = error
                if (message == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
                else Box(Modifier.align(Alignment.Center)) { Notice(message, "Coba lagi") { error = null; attempt++ } }
            }
        }
    }
    commentsFor?.let { CommentsSheet(it) { commentsFor = null } }
}

// TextureView (lihat layout) agar video ikut terburamkan di belakang nav bar
@Composable
private fun ShortSurface(player: ExoPlayer) {
    AndroidView(
        factory = { LayoutInflater.from(it).inflate(R.layout.shorts_player, null) as PlayerView },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.player = null },
        update = { it.player = player },
    )
}
