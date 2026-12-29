package com.potatube.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.potatube.app.data.ChannelPage
import com.potatube.app.data.SearchResult
import com.potatube.app.data.Yt
import com.potatube.app.data.readable
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(app: AppState) {
    val subsKey = app.subs?.map { it.key }?.sorted()?.joinToString()
    LaunchedEffect(subsKey) { if (subsKey != null && subsKey != app.feedKey) app.loadHome() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(if (app.subs.isNullOrEmpty()) "Populer sekarang" else "Dari channel langgananmu", Modifier.weight(1f))
                PillButton("Acak ulang", { app.loadHome() }, icon = Icons.Rounded.Refresh)
            }
        }
        app.feedError?.let { message -> item { Notice(message, "Coba lagi") { app.loadHome() } } }
        if (app.feedLoading || app.subs == null) item { Loading() }
        items(app.feed) { video -> VideoCard(video) { app.play(video) } }
    }
}

@Composable
fun SearchScreen(app: AppState) {
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<SearchResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    fun submit() {
        if (query.isBlank()) return
        focus.clearFocus()
        scope.launch {
            loading = true
            failure = null
            runCatching { Yt.search(query.trim()) }
                .onSuccess { result = it }
                .onFailure { failure = it.readable() }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", { app.back() })
            PillField(query, { query = it }, "Cari video atau channel", Modifier.weight(1f), action = ImeAction.Search, onAction = { submit() })
        }
        LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (loading) item { Loading() }
            failure?.let { item { Notice(it) } }
            items(result?.channels.orEmpty()) { channel -> ChannelRow(app, channel) }
            items(result?.videos.orEmpty()) { video -> VideoCard(video) { app.play(video) } }
        }
    }
}

@Composable
fun ChannelScreen(app: AppState, url: String) {
    var page by remember { mutableStateOf<ChannelPage?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        runCatching { Yt.channel(url) }
            .onSuccess { page = it }
            .onFailure { failure = it.readable() }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(8.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", { app.back() }) }
        failure?.let { item { Notice(it) } }
        val loaded = page
        if (loaded == null) {
            if (failure == null) item { Loading() }
        } else {
            item { ChannelRow(app, loaded.channel) }
            items(loaded.videos) { video -> VideoCard(video) { app.play(video) } }
        }
    }
}
