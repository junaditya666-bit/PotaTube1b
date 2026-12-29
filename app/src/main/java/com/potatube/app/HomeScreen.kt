package com.potatube.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException

// Di luar composable agar daftar tidak diacak ulang tiap pindah tab
private val feedCache = mutableStateMapOf<String, List<Video>>()
private var feedRound by mutableIntStateOf(0)

@Composable
fun HomeScreen(onChat: () -> Unit, open: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val subs = Cloud.library["subs"].orEmpty().map { it.url }
    val key = "$query|$feedRound|${subs.size}"
    val videos = feedCache[key]

    LaunchedEffect(key, attempt) {
        if (feedCache[key] != null) return@LaunchedEffect
        error = null
        try {
            feedCache[key] = if (query.isEmpty()) Yt.feed(subs) else Yt.search(query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("PotaTube", onChat)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("Cari video") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = SubShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { query = text.trim() }),
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val heading = if (query.isNotEmpty()) "Hasil pencarian" else if (subs.isEmpty()) "Populer" else "Dari langganan"
                    Text(heading, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Glass({ feedCache.clear(); feedRound++ }) { Text(if (query.isEmpty()) "Acak lagi" else "Muat ulang") }
                }
            }
            when {
                videos != null -> items(videos) { VideoCard(it) { open(it.url) } }
                error != null -> item { Notice("Gagal memuat: $error", "Coba lagi") { attempt++ } }
                else -> item { Loading() }
            }
        }
    }
}
