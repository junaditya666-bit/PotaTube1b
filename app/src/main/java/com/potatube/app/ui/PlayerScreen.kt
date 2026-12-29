package com.potatube.app.ui

import android.text.Html
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.potatube.app.MainActivity
import com.potatube.app.R
import com.potatube.app.data.ChannelItem
import com.potatube.app.data.Cloud
import com.potatube.app.data.CommentItem
import com.potatube.app.data.UserRef
import com.potatube.app.data.VideoItem
import com.potatube.app.data.Yt
import com.potatube.app.data.readable
import com.potatube.app.data.toVideo
import com.potatube.app.player.PlayerHub
import kotlinx.coroutines.delay
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Permukaan video (TextureView) untuk ExoPlayer, tanpa kontrol bawaan. */
@Composable
fun VideoSurface(player: Player, keepScreenOn: Boolean, modifier: Modifier = Modifier, zoom: Boolean = false) {
    AndroidView(
        factory = { context ->
            (LayoutInflater.from(context).inflate(R.layout.texture_player, null) as PlayerView).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                isClickable = false
            }
        },
        modifier = modifier,
        onRelease = { it.player = null },
        update = {
            it.player = player
            it.keepScreenOn = keepScreenOn
            it.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
    )
}

@Composable
fun PlayerScreen(app: AppState) {
    val activity = LocalContext.current as MainActivity
    val player = PlayerHub.player
    val video = PlayerHub.video ?: return
    val isTop = app.stack.lastOrNull() == Screen.Player
    val pip = activity.inPip
    var playing by remember { mutableStateOf(player.isPlaying) }
    var buffering by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    var controls by remember { mutableStateOf(true) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val layer = rememberGraphicsLayer()

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            activity.updatePip(false)
            activity.setFullscreen(false)
        }
    }
    LaunchedEffect(video.url) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            delay(500)
        }
    }
    LaunchedEffect(playing, isTop) { activity.updatePip(playing && isTop) }
    LaunchedEffect(fullscreen) { activity.setFullscreen(fullscreen) }
    LaunchedEffect(controls, playing, scrub) {
        if (controls && playing && scrub == null) {
            delay(3500)
            controls = false
        }
    }
    BackHandler(enabled = fullscreen && isTop) { fullscreen = false }

    val wide = pip || fullscreen
    Column(Modifier.fillMaxSize().background(if (wide) Color.Black else Color.Transparent)) {
        Box(
            (if (wide) Modifier.fillMaxSize() else Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f))
                .background(Color.Black)
        ) {
            Box(Modifier.fillMaxSize().recordBackdrop(layer)) { VideoSurface(player, playing, Modifier.fillMaxSize()) }
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { if (it.x < size.width / 2) player.seekBack() else player.seekForward() },
                        onTap = { controls = !controls }
                    )
                }
            )
            if (PlayerHub.loading || buffering) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            PlayerHub.failure?.let { message ->
                Column(
                    Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(message, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    PillButton("Coba lagi", { PlayerHub.retry() }, backdrop = layer)
                }
            }
            if (!pip && controls) {
                Controls(
                    app, layer, playing, position, duration, scrub, fullscreen,
                    onScrub = { scrub = it },
                    onSeek = {
                        position = (it * duration).toLong()
                        player.seekTo(position)
                        scrub = null
                    },
                    onFullscreen = { fullscreen = !fullscreen },
                    onQuality = { sheet = "quality" }
                )
            }
        }
        if (!wide) Details(app, video) { sheet = it }
    }

    when (sheet) {
        "quality" -> QualitySheet { sheet = null }
        "comments" -> CommentsSheet(video.url) { sheet = null }
        "send" -> SendToChatSheet(app, video) { sheet = null }
    }
}

@Composable
private fun BoxScope.Controls(
    app: AppState,
    layer: GraphicsLayer,
    playing: Boolean,
    position: Long,
    duration: Long,
    scrub: Float?,
    fullscreen: Boolean,
    onScrub: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    onFullscreen: () -> Unit,
    onQuality: () -> Unit
) {
    val activity = LocalContext.current as MainActivity
    val player = PlayerHub.player
    Box(Modifier.matchParentSize().background(Color(0x55000000)))
    RoundButton(
        Icons.AutoMirrored.Rounded.ArrowBack, "Kembali",
        { if (fullscreen) onFullscreen() else app.back() },
        Modifier.align(Alignment.TopStart).padding(8.dp), size = 40.dp, backdrop = layer
    )
    Row(
        Modifier.align(Alignment.Center),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PillButton("-10", { player.seekBack() }, backdrop = layer)
        RoundButton(
            if (playing) PotaIcons.Pause else Icons.Rounded.PlayArrow,
            if (playing) "Jeda" else "Putar",
            {
                if (playing) player.pause()
                else {
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                    player.play()
                }
            },
            size = 64.dp, backdrop = layer
        )
        PillButton("+10", { player.seekForward() }, backdrop = layer)
    }
    Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 6.dp)) {
        val fraction = scrub ?: if (duration > 0) position / duration.toFloat() else 0f
        LiquidSlider(fraction, onScrub, onSeek, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = if (scrub != null) (scrub * duration).toLong() else position
            Text("${clock(shown / 1000)} / ${clock(duration / 1000)}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            PillButton(PlayerHub.quality?.label ?: "Otomatis", onQuality, backdrop = layer)
            RoundButton(PotaIcons.Pip, "Picture-in-Picture", { activity.enterPip() }, size = 40.dp, backdrop = layer)
            RoundButton(
                if (fullscreen) PotaIcons.FullscreenExit else PotaIcons.Fullscreen,
                "Layar penuh", onFullscreen, size = 40.dp, backdrop = layer
            )
        }
    }
}

@Composable
private fun Details(app: AppState, video: VideoItem, onSheet: (String) -> Unit) {
    val info = PlayerHub.info
    var expanded by remember(video.url) { mutableStateOf(false) }
    val related = remember(info) {
        info?.relatedItems?.filterIsInstance<StreamInfoItem>()?.map { it.toVideo() }?.distinctBy { it.url }.orEmpty()
    }
    val description = remember(info) {
        val d = info?.description
        if (d == null) "" else if (d.type == Description.HTML) Html.fromHtml(d.content, Html.FROM_HTML_MODE_COMPACT).toString().trim() else d.content
    }
    LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(video.title, style = MaterialTheme.typography.titleLarge)
            Text(meta(video.copy(uploader = "")), color = muted(), style = MaterialTheme.typography.bodySmall)
        }
        item {
            val liked = app.isLiked(video)
            val saved = app.isSaved(video)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
                item {
                    PillButton(
                        if (liked) "Disukai" else "Suka", { app.toggleLike(video) },
                        icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
                    )
                }
                item {
                    PillButton(
                        if (saved) "Tersimpan" else "Simpan", { app.toggleSave(video) },
                        icon = if (saved) PotaIcons.Bookmarked else PotaIcons.Bookmark
                    )
                }
                item { PillButton("Komentar", { onSheet("comments") }, icon = PotaIcons.Comment) }
                item { PillButton("Bagikan", { app.share(video) }, icon = Icons.Rounded.Share) }
                item { PillButton("Kirim ke Chat", { onSheet("send") }, filled = true, icon = Icons.AutoMirrored.Rounded.Send) }
            }
        }
        item { ChannelRow(app, ChannelItem(video.uploaderUrl, video.uploader, video.avatar)) }
        if (description.isNotBlank()) item {
            PotaCard(onClick = { expanded = !expanded }) {
                Text(description, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { SectionTitle("Video lainnya") }
        items(related) { next -> VideoCard(next) { app.play(next) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QualitySheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle("Resolusi video")
            if (PlayerHub.qualities.isEmpty()) Text("Otomatis")
            PlayerHub.qualities.forEach { q ->
                PotaCard(onClick = {
                    PlayerHub.select(q)
                    onDismiss()
                }) {
                    Row {
                        Text(q.label, Modifier.weight(1f))
                        if (q == PlayerHub.quality) Icon(Icons.Rounded.Check, "Dipilih")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(url: String, onDismiss: () -> Unit) {
    var comments by remember { mutableStateOf<List<CommentItem>?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        runCatching { Yt.comments(url) }
            .onSuccess { comments = it }
            .onFailure { failure = it.readable() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            Modifier.fillMaxHeight(.75f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { SectionTitle("Komentar") }
            failure?.let { item { Text(it) } }
            val list = comments
            if (list == null && failure == null) item { Loading() }
            if (list != null && list.isEmpty()) item { Text("Belum ada komentar.") }
            items(list.orEmpty()) { c ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(c.avatar, c.author.removePrefix("@"), 32.dp)
                    Column(Modifier.weight(1f)) {
                        Text("${c.author}  ${c.date}", style = MaterialTheme.typography.labelMedium, color = muted())
                        Text(c.text, style = MaterialTheme.typography.bodyMedium)
                        if (c.likes > 0) Text("${compact(c.likes.toLong())} suka", style = MaterialTheme.typography.labelSmall, color = muted())
                    }
                }
            }
        }
    }
}

/** Cari username, atau pilih dari percakapan terakhir. */
@Composable
fun UserPicker(myUid: String, onPick: (UserRef) -> Unit) {
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<UserRef>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val recent by remember(myUid) { Cloud.conversations(myUid) }.collectAsState(emptyList())
    LaunchedEffect(query) {
        searching = true
        delay(350)
        found = runCatching { Cloud.searchUsers(query) }.getOrDefault(emptyList()).filter { it.uid != myUid }
        searching = false
    }
    PillField(query, { query = it }, "Cari username", Modifier.fillMaxWidth())
    if (query.isBlank()) {
        recent.forEach { c -> PersonRow(c.otherName, c.last) { onPick(UserRef(c.otherUid, c.otherName)) } }
    } else {
        if (found.isEmpty() && !searching) Text("Username tidak ditemukan.", color = muted())
        found.forEach { u -> PersonRow(u.username, "Mulai obrolan") { onPick(u) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SendToChatSheet(app: AppState, video: VideoItem, onDismiss: () -> Unit) {
    var note by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxHeight(.75f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionTitle("Kirim ke chat")
            val me = app.me
            if (me == null) {
                Text("Masuk dulu di tab Pengguna.")
            } else {
                PillField(note, { note = it }, "Pesan (opsional)", Modifier.fillMaxWidth())
                PillButton("Global Chat", {
                    app.withAccount {
                        Cloud.sendGlobal(note, video)
                        app.toast("Terkirim ke Global Chat")
                    }
                    onDismiss()
                }, filled = true)
                UserPicker(me.uid) { peer ->
                    app.withAccount {
                        Cloud.sendDirect(peer, note, video)
                        app.toast("Terkirim ke ${peer.username}")
                    }
                    onDismiss()
                }
            }
        }
    }
}
