package com.potatube.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.potatube.app.data.Cloud
import com.potatube.app.data.readable
import kotlinx.coroutines.launch

@Composable
fun UserScreen(app: AppState) {
    var list by remember { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val me = app.me
        if (!Cloud.ready) {
            item { Notice("Fitur akun dan chat belum aktif. Pasang google-services.json (lihat PROGRESS.md), lalu build ulang.") }
        } else if (me == null) {
            item { AuthCard() }
        } else {
            item {
                PotaCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Avatar("", me.username, 60.dp)
                        Column(Modifier.weight(1f)) {
                            Text("@${me.username}", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "${app.subs.orEmpty().size} langganan, ${app.likes.size} disukai, ${app.saved.size} tersimpan",
                                style = MaterialTheme.typography.bodySmall, color = muted()
                            )
                        }
                        PillButton("Keluar", { Cloud.logout() })
                    }
                }
            }
            item {
                val names = listOf("Langganan", "Disukai", "Tersimpan")
                LiquidSegment(3, list, { list = it }, Modifier.fillMaxWidth().height(48.dp)) { i, _ ->
                    Text(names[i], fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                }
            }
            when (list) {
                0 -> items(app.subs.orEmpty()) { channel -> ChannelRow(app, channel) }
                1 -> items(app.likes) { video -> VideoCard(video) { app.play(video) } }
                else -> items(app.saved) { video -> VideoCard(video) { app.play(video) } }
            }
        }
    }
}

@Composable
private fun AuthCard() {
    var mode by remember { mutableIntStateOf(0) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (busy) return
        scope.launch {
            busy = true
            failure = null
            try {
                if (mode == 0) Cloud.login(username, password) else Cloud.register(username, password)
            } catch (e: Exception) {
                failure = e.readable()
            }
            busy = false
        }
    }

    PotaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (mode == 0) "Masuk" else "Daftar", style = MaterialTheme.typography.headlineLarge)
            Text("Satu username untuk subscribe, suka, simpan, dan chat.", color = muted())
            val names = listOf("Masuk", "Daftar")
            LiquidSegment(2, mode, {
                mode = it
                failure = null
            }, Modifier.fillMaxWidth().height(48.dp)) { i, _ -> Text(names[i], fontWeight = FontWeight.SemiBold) }
            PillField(username, { username = it }, "Username", Modifier.fillMaxWidth(), action = ImeAction.Next)
            PillField(password, { password = it }, "Password (min. 6)", Modifier.fillMaxWidth(), password = true, onAction = { submit() })
            failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PillButton(if (busy) "Memproses…" else if (mode == 0) "Masuk" else "Buat akun", { submit() }, filled = true)
        }
    }
}
