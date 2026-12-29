package com.potatube.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import kotlinx.coroutines.launch

@Composable
fun UserScreen(onChat: () -> Unit, open: (String) -> Unit) {
    val me = Cloud.me
    var section by rememberSaveable { mutableStateOf("subs") }
    var channel by remember { mutableStateOf<Video?>(null) }
    var videos by remember { mutableStateOf<List<Video>?>(null) }
    LaunchedEffect(channel) {
        videos = null
        videos = channel?.let { runCatching { Yt.channel(it.url) }.getOrDefault(emptyList()) }
    }
    BackHandler(channel != null) { channel = null }

    Column(Modifier.fillMaxSize()) {
        TopBar("Pengguna", onChat)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val opened = channel
            if (!Cloud.enabled) {
                item { Notice("Akun belum aktif: pasang google-services.json (lihat PROGRESS.md), lalu build ulang.") }
            } else if (me == null) {
                item { LoginCard() }
            } else if (opened != null) {
                item { Glass({ channel = null }) { Text("Kembali dari ${opened.title}") } }
                val list = videos
                if (list == null) item { Loading() }
                else if (list.isEmpty()) item { Notice("Video channel ini belum bisa dimuat.") }
                else items(list) { VideoCard(it) { open(it.url) } }
            } else {
                item { ProfileCard(me.name) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("subs" to "Langganan", "likes" to "Disukai", "saved" to "Disimpan").forEach { (id, label) ->
                            Glass({ section = id }, active = section == id) { Text(label) }
                        }
                    }
                }
                val list = Cloud.library[section].orEmpty()
                if (list.isEmpty()) item { Notice("Belum ada isi. Subscribe, Like, atau Simpan video untuk mengisinya.") }
                else if (section == "subs") items(list) { sub -> ChannelRow(sub) { channel = sub } }
                else items(list) { VideoCard(it) { open(it.url) } }
            }
        }
    }
}

@Composable
private fun ChannelRow(channel: Video, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SubShape).background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(channel.thumb, null, Modifier.size(44.dp).clip(CircleShape))
        Text(channel.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Glass({ Cloud.toggle("subs", channel) }) { Text("Berhenti", fontSize = 13.sp) }
    }
}

@Composable
private fun ProfileCard(name: String) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surface).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("@$name", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Glass({ Cloud.logout() }) { Text("Keluar") }
    }
}

@Composable
private fun LoginCard() {
    var name by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    fun submit(register: Boolean) {
        val user = name.trim().lowercase()
        if (!Regex("[a-z0-9_]{3,20}").matches(user) || pass.length < 6) {
            toast(ctx, "Username 3–20 huruf/angka/_ dan password minimal 6 karakter")
            return
        }
        busy = true
        scope.launch {
            try {
                if (register) Cloud.register(user, pass) else Cloud.login(user, pass)
            } catch (e: FirebaseAuthUserCollisionException) {
                toast(ctx, "Username sudah dipakai")
            } catch (e: Exception) {
                toast(ctx, if (register) "Gagal daftar: ${e.message}" else "Username atau password salah")
            }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Masuk atau daftar", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Username") }, singleLine = true, shape = SubShape)
        OutlinedTextField(
            pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true, shape = SubShape,
            visualTransformation = PasswordVisualTransformation(),
        )
        if (busy) Loading()
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glass({ submit(false) }, active = true) { Text("Masuk") }
            Glass({ submit(true) }) { Text("Daftar") }
        }
    }
}
