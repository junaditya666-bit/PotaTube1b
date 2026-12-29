package com.potatube.app

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    var inPip by mutableStateOf(false)
        private set
    private var autoPip = false
    private var controller: ListenableFuture<MediaController>? = null
    val player: ExoPlayer get() = (application as App).player

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Menyambungkan controller membuat PlaybackService aktif (notifikasi + background play)
        controller = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        addOnPictureInPictureModeChangedListener {
            inPip = it.isInPictureInPictureMode
            // Jendela PiP ditutup pengguna: hentikan suara
            if (!inPip && lifecycle.currentState == Lifecycle.State.CREATED) player.pause()
        }
        setContent {
            PotaTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Root(this@MainActivity) }
            }
        }
    }

    // Di background cukup audionya saja (hemat data dan baterai)
    private fun videoEnabled(on: Boolean) {
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    override fun onStart() {
        super.onStart()
        videoEnabled(true)
    }

    override fun onStop() {
        super.onStop()
        videoEnabled(false)
    }

    override fun onDestroy() {
        controller?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    fun setAutoPip(on: Boolean) {
        autoPip = on
        if (Build.VERSION.SDK_INT >= 31) setPictureInPictureParams(pipParams())
    }

    private fun pipParams(): PictureInPictureParams {
        val size = player.videoSize
        val fits = size.height > 0 && size.width.toFloat() / size.height in 0.42f..2.38f
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(if (fits) Rational(size.width, size.height) else Rational(16, 9))
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(autoPip)
        return builder.build()
    }

    // Android 8-11: masuk PiP manual saat pengguna meninggalkan app
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (autoPip && Build.VERSION.SDK_INT < 31) enterPictureInPictureMode(pipParams())
    }
}

@Composable
fun Root(act: MainActivity) {
    val player = act.player
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var chat by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    val backdrop = rememberGraphicsLayer()
    val open: (String) -> Unit = { url ->
        Playback.open(act.applicationContext, player, url)
        showPlayer = true
        chat = false
    }
    val closePlayer = {
        showPlayer = false
        if (tab == 1) player.pause()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // PiP otomatis hanya saat layar pemutar terbuka dan video berjalan
    LaunchedEffect(showPlayer, chat, playing) { act.setAutoPip(showPlayer && !chat && playing) }

    Box(Modifier.fillMaxSize()) {
        // Konten direkam ke layer agar bisa diburamkan di belakang nav bar
        Box(
            Modifier.fillMaxSize()
                .drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(backdrop)
                }
                .background(MaterialTheme.colorScheme.background)
                .glow(),
        ) {
            val onChat = { chat = true }
            when (tab) {
                0 -> HomeScreen(onChat, open)
                1 -> ShortsScreen(onChat, active = !showPlayer && !chat)
                else -> UserScreen(onChat, open)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tab != 1 && Playback.url != null) MiniPlayer(player) { showPlayer = true }
            LiquidNav(tab, backdrop) {
                if (it == 1) player.pause()
                tab = it
            }
        }
        if (showPlayer && Playback.url != null) PlayerScreen(act, onClose = closePlayer, onOpen = open)
        if (chat) ChatScreen(onClose = { chat = false }, onOpen = open)
    }
}

@Composable
fun MiniPlayer(player: ExoPlayer, onExpand: () -> Unit) {
    var playWhenReady by remember { mutableStateOf(player.playWhenReady) }
    LaunchedEffect(Unit) {
        while (true) {
            playWhenReady = player.playWhenReady
            delay(300)
        }
    }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(SubShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
            .border(1.dp, Color.White.copy(alpha = 0.5f), SubShape)
            .clickable(onClick = onExpand)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Playback.info?.name ?: Playback.error ?: "Memuat…", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton({ if (player.playWhenReady) player.pause() else player.play() }) {
            Icon(if (playWhenReady) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda")
        }
        IconButton({ Playback.stop(player) }) { Icon(Icons.Rounded.Close, "Tutup pemutar") }
    }
}
