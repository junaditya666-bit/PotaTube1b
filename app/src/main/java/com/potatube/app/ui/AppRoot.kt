package com.potatube.app.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.potatube.app.MainActivity
import com.potatube.app.data.ChannelItem
import com.potatube.app.data.Cloud
import com.potatube.app.data.Me
import com.potatube.app.data.UserRef
import com.potatube.app.data.VideoItem
import com.potatube.app.data.Yt
import com.potatube.app.data.keyOf
import com.potatube.app.data.readable
import com.potatube.app.player.PlayerHub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Halaman yang menumpuk di atas tab utama. */
sealed interface Screen {
    data object Search : Screen
    data class Channel(val url: String) : Screen
    data object Player : Screen
    data object Chat : Screen
}

class AppState(private val context: Context, private val scope: CoroutineScope) {
    var tab by mutableIntStateOf(0)
    val stack = mutableStateListOf<Screen>()

    var me by mutableStateOf<Me?>(Cloud.me)
    var subs by mutableStateOf<List<ChannelItem>?>(null) // null = belum selesai dimuat
    var likes by mutableStateOf<List<VideoItem>>(emptyList())
    var saved by mutableStateOf<List<VideoItem>>(emptyList())

    var feed by mutableStateOf<List<VideoItem>>(emptyList())
    var feedLoading by mutableStateOf(false)
    var feedError by mutableStateOf<String?>(null)
    var feedKey: String? = null
    private var feedJob: Job? = null

    val shorts = mutableStateListOf<VideoItem>()
    var shortsIndex = 0
    var shortsError by mutableStateOf<String?>(null)
    private var shortsPage = 0
    private var shortsJob: Job? = null

    var chatTab by mutableIntStateOf(0)
    var dmPeer by mutableStateOf<UserRef?>(null)

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun open(screen: Screen) {
        stack.remove(screen)
        stack.add(screen)
    }

    fun back() {
        if (stack.removeLastOrNull() == Screen.Player) PlayerHub.close()
    }

    fun play(video: VideoItem) {
        PlayerHub.open(video)
        open(Screen.Player)
    }

    fun openChannel(url: String) {
        if (url.isNotEmpty()) open(Screen.Channel(url))
    }

    fun share(video: VideoItem) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${video.title}\n${video.url}")
        context.startActivity(Intent.createChooser(send, "Bagikan video"))
    }

    /** Menjalankan aksi yang butuh akun, dan menjelaskan bila tidak bisa. */
    fun withAccount(action: suspend () -> Unit) {
        if (!Cloud.ready) toast("Firebase belum dipasang (lihat PROGRESS.md).")
        else if (me == null) toast("Masuk dulu di tab Pengguna.")
        else scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.readable())
            }
        }
    }

    fun isSubscribed(url: String): Boolean = url.isNotEmpty() && subs.orEmpty().any { it.key == keyOf(url) }
    fun isLiked(video: VideoItem): Boolean = likes.any { it.key == video.key }
    fun isSaved(video: VideoItem): Boolean = saved.any { it.key == video.key }

    fun toggleSubscribe(channel: ChannelItem) {
        if (channel.url.isEmpty()) return
        val on = !isSubscribed(channel.url)
        withAccount { Cloud.setSubscribed(channel, on) }
    }

    fun toggleLike(video: VideoItem) {
        val on = !isLiked(video)
        withAccount { Cloud.setVideo("likes", video, on) }
    }

    fun toggleSave(video: VideoItem) {
        val on = !isSaved(video)
        withAccount { Cloud.setVideo("saved", video, on) }
    }

    fun loadHome() {
        val current = subs ?: return
        feedKey = current.map { it.key }.sorted().joinToString()
        feedJob?.cancel()
        feedJob = scope.launch {
            feedLoading = true
            feedError = null
            try {
                feed = Yt.home(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedError = e.readable()
            }
            feedLoading = false
        }
    }

    fun loadShorts() {
        if (shortsJob?.isActive == true) return
        shortsJob = scope.launch {
            shortsError = null
            try {
                val more = Yt.shorts(subs.orEmpty(), shortsPage++)
                shorts.addAll(more.filter { m -> shorts.none { it.url == m.url } })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                shortsError = e.readable()
            }
        }
    }
}

@Composable
fun AppRoot() {
    val activity = LocalContext.current as MainActivity
    val scope = rememberCoroutineScope()
    val app = remember { AppState(activity, scope) }

    LaunchedEffect(Unit) { Cloud.session().collect { app.me = it } }
    LaunchedEffect(app.me?.uid) {
        val uid = app.me?.uid
        app.subs = if (uid == null) emptyList() else null
        app.likes = emptyList()
        app.saved = emptyList()
        app.dmPeer = null
        if (uid != null) {
            launch { Cloud.subscriptions(uid).collect { app.subs = it } }
            launch { Cloud.videos(uid, "likes").collect { app.likes = it } }
            launch { Cloud.videos(uid, "saved").collect { app.saved = it } }
        }
    }

    val backdrop = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().recordBackdrop(backdrop).dynaBackground()) {
            when (app.tab) {
                0 -> HomeScreen(app)
                1 -> ShortsScreen(app)
                else -> UserScreen(app)
            }
        }
        if (app.tab == 1) {
            RoundButton(
                PotaIcons.Chat, "Obrolan", { app.open(Screen.Chat) },
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp), backdrop = backdrop
            )
        } else {
            TopBar(app, backdrop, Modifier.align(Alignment.TopCenter))
        }
        NavBar(app, backdrop, Modifier.align(Alignment.BottomCenter))

        BackHandler(enabled = app.stack.isNotEmpty() || app.tab != 0) {
            if (app.stack.isNotEmpty()) app.back() else { app.tab = 0 }
        }

        app.stack.forEach { screen ->
            key(screen) {
                // pointerInput kosong: sentuhan tidak tembus ke halaman di bawahnya.
                Box(Modifier.fillMaxSize().circleReveal().dynaBackground().pointerInput(Unit) {}) {
                    when (screen) {
                        Screen.Search -> SearchScreen(app)
                        is Screen.Channel -> ChannelScreen(app, screen.url)
                        Screen.Player -> PlayerScreen(app)
                        Screen.Chat -> ChatScreen(app)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(app: AppState, backdrop: GraphicsLayer, modifier: Modifier) {
    Glass(
        modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(60.dp),
        RoundedCornerShape(28.dp),
        backdrop
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (app.tab == 0) "PotaTube" else "Pengguna",
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f)
            )
            RoundButton(Icons.Rounded.Search, "Cari", { app.open(Screen.Search) })
            RoundButton(PotaIcons.Chat, "Obrolan", { app.open(Screen.Chat) })
        }
    }
}

@Composable
private fun NavBar(app: AppState, backdrop: GraphicsLayer, modifier: Modifier) {
    val tabs = listOf("Beranda" to Icons.Rounded.Home, "Shorts" to PotaIcons.Shorts, "Pengguna" to Icons.Rounded.Person)
    LiquidSegment(
        3, app.tab, { app.tab = it },
        modifier.navigationBarsPadding().padding(bottom = 10.dp).fillMaxWidth(.86f).height(64.dp),
        backdrop
    ) { i, active ->
        val color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(tabs[i].second, null, tint = color)
            Text(tabs[i].first, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
