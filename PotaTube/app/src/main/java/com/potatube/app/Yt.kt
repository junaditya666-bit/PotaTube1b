package com.potatube.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.HttpURLConnection
import java.net.URL

const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

data class Video(
    val url: String,
    val title: String,
    val channel: String = "",
    val channelUrl: String = "",
    val thumb: String? = null,
    val duration: Long = 0,
)

fun List<Image>.best(): String? = maxByOrNull { it.height }?.url

fun StreamInfoItem.video(channelName: String = "", channelLink: String = "") = Video(
    url, name,
    uploaderName?.takeIf { it.isNotEmpty() } ?: channelName,
    uploaderUrl?.takeIf { it.isNotEmpty() } ?: channelLink,
    thumbnails.best(), duration,
)

/** Pengunduh HTTP yang dipakai NewPipeExtractor. */
object Http : Downloader() {
    override fun execute(request: Request): Response {
        val c = URL(request.url()).openConnection() as HttpURLConnection
        c.requestMethod = request.httpMethod()
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", UA)
        request.headers().forEach { (name, values) ->
            values.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(name, v) else c.addRequestProperty(name, v) }
        }
        request.dataToSend()?.let { body ->
            c.doOutput = true
            c.outputStream.use { it.write(body) }
        }
        val code = c.responseCode
        if (code == 429) throw ReCaptchaException("YouTube membatasi permintaan (429)", request.url())
        val text = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        return Response(code, c.responseMessage, c.headerFields.filterKeys { it != null }, text, c.url.toString())
    }
}

object Yt {
    private val yt get() = ServiceList.YouTube

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun find(query: String) = yt.getSearchExtractor(query).apply { fetchPage() }
        .initialPage.items.filterIsInstance<StreamInfoItem>()

    suspend fun search(query: String): List<Video> = io { find(query).map { it.video() } }

    suspend fun channel(url: String, tab: String = ChannelTabs.VIDEOS): List<Video> = io {
        val info = ChannelInfo.getInfo(yt, url)
        val link = info.tabs.firstOrNull { tab in it.contentFilters } ?: return@io emptyList<Video>()
        ChannelTabInfo.getInfo(yt, link).relatedItems.filterIsInstance<StreamInfoItem>().map { it.video(info.name, url) }
    }

    // YouTube sudah menghapus halaman Trending, jadi "populer" diambil lewat pencarian acak
    private suspend fun popular(): List<Video> =
        listOf("trending indonesia", "musik terbaru", "berita hari ini", "game populer", "komedi indonesia", "teknologi terbaru")
            .shuffled().take(2).flatMap { search(it) }.distinctBy { it.url }.shuffled()

    /** Video acak dari langganan; bila belum berlangganan (atau gagal), video populer. */
    suspend fun feed(subs: List<String>): List<Video> = coroutineScope {
        subs.shuffled().take(8)
            .map { async { runCatching { channel(it).take(8) }.getOrDefault(emptyList()) } }
            .awaitAll().flatten().shuffled()
            .ifEmpty { popular() }
    }

    suspend fun shorts(subs: List<String>): List<Video> {
        val fromSubs = subs.shuffled().take(2).flatMap {
            runCatching { channel(it, ChannelTabs.SHORTS).take(6) }.getOrDefault(emptyList())
        }
        val found = listOf("#shorts lucu", "#shorts indonesia", "#shorts viral", "#shorts game", "#shorts masak", "#shorts kucing")
            .shuffled().take(2).flatMap { q ->
                io { find(q).filter { it.isShortFormContent || it.duration in 1L..62L }.map { it.video() } }
            }
        return (fromSubs + found).distinctBy { it.url }.shuffled()
    }

    suspend fun info(url: String): StreamInfo = io { StreamInfo.getInfo(yt, url) }

    /** Komentar YouTube (hanya baca) sebagai pasangan nama dan isi. */
    suspend fun comments(url: String): List<Pair<String, String>> = io {
        CommentsInfo.getInfo(yt, url)?.relatedItems
            ?.map { it.uploaderName.orEmpty() to it.commentText.content.orEmpty() }.orEmpty()
    }
}
