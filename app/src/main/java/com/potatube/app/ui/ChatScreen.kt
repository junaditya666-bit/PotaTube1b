package com.potatube.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.potatube.app.data.ChatMessage
import com.potatube.app.data.Cloud
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(app: AppState) {
    val me = app.me
    val peer = app.dmPeer
    val isTop = app.stack.lastOrNull() == Screen.Chat
    val inThread = app.chatTab == 1 && peer != null
    BackHandler(enabled = isTop && inThread) { app.dmPeer = null }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", { if (inThread) { app.dmPeer = null } else app.back() })
            Text(if (inThread) "@${peer?.username}" else "Obrolan", style = MaterialTheme.typography.headlineSmall)
        }
        if (me == null) {
            Box(Modifier.padding(12.dp)) { Notice("Masuk dulu di tab Pengguna untuk memakai chat.") }
        } else {
            val tabs = listOf("Global", "Pribadi")
            LiquidSegment(2, app.chatTab, { app.chatTab = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(46.dp)) { i, _ ->
                Text(tabs[i], fontWeight = FontWeight.SemiBold)
            }
            if (app.chatTab == 0) {
                val messages = remember { Cloud.globalMessages() }
                MessageThread(app, messages, Modifier.weight(1f)) { Cloud.sendGlobal(it) }
            } else if (peer == null) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserPicker(me.uid) { app.dmPeer = it }
                }
            } else {
                val messages = remember(peer.uid) { Cloud.directMessages(Cloud.chatId(me.uid, peer.uid)) }
                MessageThread(app, messages, Modifier.weight(1f)) { Cloud.sendDirect(peer, it) }
            }
        }
    }
}

@Composable
private fun MessageThread(app: AppState, source: Flow<List<ChatMessage>>, modifier: Modifier, send: suspend (String) -> Unit) {
    val messages by source.collectAsState(emptyList())
    var draft by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(messages.firstOrNull()?.id) { list.animateScrollToItem(0) }

    fun submit() {
        val text = draft.trim()
        if (text.isEmpty()) return
        draft = ""
        app.withAccount { send(text) }
    }

    Column(modifier) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            reverseLayout = true,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { m -> Bubble(app, m, m.uid == app.me?.uid) }
        }
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillField(draft, { draft = it }, "Tulis pesan", Modifier.weight(1f), action = ImeAction.Send, onAction = { submit() })
            RoundButton(Icons.AutoMirrored.Rounded.Send, "Kirim", { submit() }, size = 52.dp)
        }
    }
}

@Composable
private fun Bubble(app: AppState, message: ChatMessage, mine: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(22.dp))
                .background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!mine) Text("@${message.username}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            message.video?.let { video ->
                Column(Modifier.pressable { app.play(video) }) {
                    AsyncImage(
                        video.thumbnail, null,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Text(video.title, maxLines = 2, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (message.text.isNotEmpty()) Text(message.text)
            Text(
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.time)),
                style = MaterialTheme.typography.labelSmall, color = muted()
            )
        }
    }
}
