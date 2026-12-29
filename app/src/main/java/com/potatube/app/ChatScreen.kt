package com.potatube.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.launch

/** Daftar pesan + kolom kirim. Dipakai Global Chat, DM, dan komentar PotaTube. */
@Composable
fun ChatList(path: String, onOpen: (String) -> Unit, modifier: Modifier) {
    val me = Cloud.me
    if (me == null) {
        Box(modifier) {
            Notice(if (Cloud.enabled) "Masuk di tab Pengguna untuk ikut chat." else "Aktif setelah google-services.json dipasang (lihat PROGRESS.md).")
        }
        return
    }
    var messages by remember(path) { mutableStateOf(emptyList<Msg>()) }
    var text by remember(path) { mutableStateOf("") }
    DisposableEffect(path) {
        val registration = Cloud.listen(path) { messages = it }
        onDispose { registration.remove() }
    }
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            reverseLayout = true,
        ) {
            items(messages, key = { it.id }) { m ->
                val mine = m.uid == me.uid
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    Column(
                        Modifier.widthIn(max = 290.dp).clip(SubShape)
                            .background(if (mine) colors.secondaryContainer else colors.surface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!mine) Text("@${m.name}", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(m.text)
                        m.video?.let { link ->
                            Glass({ onOpen(link) }) {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Text(m.title ?: "Tonton", Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it.take(500) }, Modifier.weight(1f), placeholder = { Text("Tulis pesan") }, shape = SubShape, maxLines = 4)
            IconButton({
                if (text.isNotBlank()) {
                    Cloud.send(path, text.trim())
                    text = ""
                }
            }) { Icon(Icons.AutoMirrored.Rounded.Send, "Kirim") }
        }
    }
}

@Composable
fun ChatScreen(onClose: () -> Unit, onOpen: (String) -> Unit) {
    var direct by rememberSaveable { mutableStateOf(false) }
    var room by remember { mutableStateOf<Pair<String, String>?>(null) }
    var name by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    BackHandler { if (room != null) { room = null } else { onClose() } }
    DisposableEffect(Cloud.me) {
        val registration = if (Cloud.me != null) Cloud.dms { contacts = it } else null
        onDispose { registration?.remove() }
    }

    fun start() {
        val user = name.trim().lowercase().removePrefix("@")
        if (!Regex("[a-z0-9_]{3,20}").matches(user)) {
            toast(ctx, "Username tidak valid")
            return
        }
        scope.launch {
            try {
                val found = Cloud.openDm(user)
                if (found != null) {
                    room = found
                } else {
                    toast(ctx, "Username tidak ditemukan")
                }
            } catch (e: Exception) {
                toast(ctx, "Gagal: ${e.message}")
            }
        }
    }

    Surface(Modifier.fillMaxSize().reveal(1f, 0f), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.glow().systemBarsPadding().imePadding()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ if (room != null) { room = null } else { onClose() } }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali")
                }
                Text(room?.let { "@${it.second}" } ?: "Chat", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            }
            if (room == null) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glass({ direct = false }, active = !direct) { Text("Global") }
                Glass({ direct = true }, active = direct) { Text("Pesan langsung") }
            }
            val opened = room
            if (!direct) ChatList("global", onOpen, Modifier.weight(1f))
            else if (opened != null) ChatList("dms/${opened.first}/messages", onOpen, Modifier.weight(1f))
            else {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name, { name = it }, Modifier.weight(1f), placeholder = { Text("Cari username") }, singleLine = true, shape = SubShape)
                    Glass({ start() }) { Text("Chat") }
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(contacts) { contact ->
                        Text(
                            "@${contact.second}",
                            Modifier.fillMaxWidth().clickable { room = contact }.padding(horizontal = 24.dp, vertical = 14.dp),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/** Komentar: tab YouTube (hanya baca) dan tab PotaTube (bisa menulis). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(url: String, onDismiss: () -> Unit) {
    var local by remember { mutableStateOf(false) }
    var youtube by remember { mutableStateOf<Result<List<Pair<String, String>>>?>(null) }
    LaunchedEffect(url) { youtube = runCatching { Yt.comments(url) } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glass({ local = false }, active = !local) { Text("YouTube") }
            Glass({ local = true }, active = local) { Text("PotaTube") }
        }
        val body = Modifier.fillMaxWidth().height(420.dp)
        if (local) ChatList("comments/${Cloud.key(url)}/items", {}, body)
        else {
            val list = youtube?.getOrNull().orEmpty()
            if (youtube == null) Box(body) { Loading() }
            else if (list.isEmpty()) Box(body) { Notice("Tidak ada komentar yang bisa dimuat.") }
            else LazyColumn(body, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(list) { (who, comment) ->
                    Column {
                        Text(who, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(plain(comment))
                    }
                }
            }
        }
    }
}

private fun plain(text: String) =
    if ('<' in text || '&' in text) HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() else text
