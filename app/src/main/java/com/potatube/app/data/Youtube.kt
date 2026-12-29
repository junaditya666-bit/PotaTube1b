package com.potatube.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

/** Jembatan HTTP yang dibutuhkan NewPipeExtractor. */
object PotaDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val body = request.dataToSend()?.toRequestBody()
            ?: if (method == "POST") ByteArray(0).toRequestBody() else null
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(method, body)
            .addHeader("User-Agent", USER_AGENT)
        for ((name, values) in request.headers()) {
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { r ->
            if (r.code == 429) throw ReCaptchaException("YouTube meminta verifikasi (429). Coba lagi nanti.", request.url())
            return Response(r.code, r.message, r.headers.toMultimap(), r.body?.string(), r.request.url.toString())
        }
    }
}

fun keyOf(url: String): String {
    val last = url.trimEnd('/').substringAfterLast('/')
    return url.substringAfter("v=", last).substringBefore('&').substringBefore('?')
        .ifEmpty { url.hashCode().toString() }
}

data class VideoItem(
    val url: String,
    val title: String,
    val uploader: String = "",
    val uploaderUrl: String = "",
    val thumbnail: String = "",
    val avatar: String = "",
    val duration: Long = 0,
    val views: Long = -1,
    val date: String = ""
) {
    val key: String get() = keyOf(url)

    fun toMap(): Map<String, Any> = mapOf(
        "url" to url, "title" to title, "uploader" to uploader,
        "uploaderUrl" to uploaderUrl, "thumbnail" to thumbnail, "duration" to duration
    )

    companion object {
        fun from(m: Map<*, *>?): VideoItem? {
            if (m == null) return null
            val url = m["url"] as? String ?: return null
            return VideoItem(
                url = url,
                title = m["title"] as? String ?: "",
                uploader = m["uploader"] as? String ?: "",
                uploaderUrl = m["uploaderUrl"] as? String ?: "",
                thumbnail = m["thumbnail"] as? String ?: "",
                duration = (m["duration"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

data class ChannelItem(val url: String, val name: String, val avatar: String = "", val subscribers: Long = -1) {
    val key: String get() = keyOf(url)
}

data class CommentItem(val author: String, val avatar: String, val text: String, val likes: Int, val date: String)
data class SearchResult(val channels: List<ChannelItem>, val videos: List<VideoItem>)
data class ChannelPage(val channel: ChannelItem, val videos: List<VideoItem>)

fun List<Image>?.best(): String = this?.sortedBy { it.height }?.lastOrNull()?.url.orEmpty()

private val timeUnits = mapOf(
    "second" to "detik", "minute" to "menit", "hour" to "jam", "day" to "hari",
    "week" to "minggu", "month" to "bulan", "year" to "tahun"
)
private val timeAgo = Regex("(\\d+) (second|minute|hour|day|week|month|year)s? ago")

fun String.toIndo(): String = timeAgo.replace(replace("Streamed ", "Live ")) {
    "${it.groupValues[1]} ${timeUnits[it.groupValues[2]]} lalu"
}

fun StreamInfoItem.toVideo(fallbackName: String = "", fallbackUrl: String = "", fallbackAvatar: String = "") = VideoItem(
    url = url,
    title = name.orEmpty(),
    uploader = uploaderName?.takeIf { it.isNotBlank() } ?: fallbackName,
    uploaderUrl = uploaderUrl?.takeIf { it.isNotBlank() } ?: fallbackUrl,
    thumbnail = thumbnails.best(),
    avatar = uploaderAvatars.best().ifEmpty { fallbackAvatar },
    duration = duration,
    views = viewCount,
    date = textualUploadDate.orEmpty().toIndo()
)

/** Semua pengambilan data YouTube: tanpa API key, tanpa WebView, tanpa iklan. */
object Yt {
    private val service get() = ServiceList.YouTube
    private val streams = ConcurrentHashMap<String, Pair<Long, StreamInfo>>()

    private val popularQueries = listOf(
        "trending indonesia", "musik indonesia terbaru", "viral hari ini", "gaming indonesia",
        "berita terkini", "film pendek indonesia", "kuliner indonesia", "teknologi terbaru"
    )
    private val shortQueries = listOf(
        "#shorts", "#shorts indonesia", "shorts lucu", "shorts viral", "shorts gaming", "shorts musik", "shorts masak"
    )

    /** URL stream YouTube cepat kedaluwarsa, jadi disimpan paling lama 30 menit. */
    suspend fun stream(url: String): StreamInfo = withContext(Dispatchers.IO) {
        streams[url]?.takeIf { System.currentTimeMillis() - it.first < 30 * 60_000 }?.second
            ?: StreamInfo.getInfo(service, url).also { streams[url] = System.currentTimeMillis() to it }
    }

    fun forget(url: String) {
        streams.remove(url)
    }

    suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(service.searchQHFactory.fromQuery(query))
        extractor.fetchPage()
        val items = extractor.initialPage.items
        SearchResult(
            items.filterIsInstance<ChannelInfoItem>()
                .map { ChannelItem(it.url, it.name, it.thumbnails.best(), it.subscriberCount) }.distinctBy { it.url },
            items.filterIsInstance<StreamInfoItem>().map { it.toVideo() }.distinctBy { it.url }
        )
    }

    suspend fun channel(url: String, tabName: String = ChannelTabs.VIDEOS): ChannelPage = withContext(Dispatchers.IO) {
        val info = ChannelInfo.getInfo(service, url)
        val channel = ChannelItem(url, info.name, info.avatars.best(), info.subscriberCount)
        val tab = info.tabs.firstOrNull { tabName in it.contentFilters }
        val items = tab?.let { ChannelTabInfo.getInfo(service, it).relatedItems }.orEmpty()
        ChannelPage(
            channel,
            items.filterIsInstance<StreamInfoItem>()
                .map { it.toVideo(channel.name, url, channel.avatar) }.distinctBy { it.url }
        )
    }

    suspend fun comments(url: String): List<CommentItem> = withContext(Dispatchers.IO) {
        CommentsInfo.getInfo(service, url)?.relatedItems.orEmpty().map { c ->
            val raw: Any? = c.commentText
            val text = when (raw) {
                is Description ->
                    if (raw.type == Description.HTML) android.text.Html.fromHtml(raw.content, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
                    else raw.content
                null -> ""
                else -> raw.toString()
            }
            CommentItem(c.uploaderName.orEmpty(), c.uploaderAvatars.best(), text, c.likeCount, c.textualUploadDate.orEmpty().toIndo())
        }
    }

    private suspend fun <T> gather(inputs: List<T>, block: suspend (T) -> List<VideoItem>): List<VideoItem> = coroutineScope {
        val results = inputs.map { async { runCatching { block(it) } } }.awaitAll()
        if (results.isNotEmpty() && results.all { it.isFailure }) throw results.first().exceptionOrNull()!!
        results.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.url }
    }

    suspend fun popular(): List<VideoItem> =
        gather(popularQueries.shuffled().take(3)) { q -> search(q).videos.filter { it.duration > 60 } }.shuffled()

    /** Beranda: video terbaru channel langganan, diacak; tanpa langganan tampilkan yang populer. */
    suspend fun home(subs: List<ChannelItem>): List<VideoItem> =
        if (subs.isEmpty()) popular()
        else gather(subs.shuffled().take(15)) { channel(it.url).videos.take(8) }.shuffled()

    suspend fun shorts(subs: List<ChannelItem>, page: Int): List<VideoItem> {
        val queries = listOf(shortQueries[page % shortQueries.size], shortQueries[(page + 3) % shortQueries.size])
        val found = gather(queries) { q ->
            search(q).videos.filter { it.duration in 1..61 || it.url.contains("/shorts/") }
        }
        val mine = runCatching {
            gather(subs.shuffled().take(3)) { channel(it.url, ChannelTabs.SHORTS).videos.take(6) }
        }.getOrDefault(emptyList())
        return (mine + found).distinctBy { it.url }.shuffled()
    }
}
