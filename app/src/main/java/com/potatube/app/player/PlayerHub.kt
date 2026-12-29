package com.potatube.app.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.potatube.app.data.USER_AGENT
import com.potatube.app.data.VideoItem
import com.potatube.app.data.Yt
import com.potatube.app.data.best
import com.potatube.app.data.readable
import com.potatube.app.data.toIndo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType

/** Satu pilihan resolusi. audioUrl != null berarti video dan audio digabung saat diputar. */
data class Quality(val label: String, val height: Int, val videoUrl: String, val audioUrl: String?)

object Sources {
    private lateinit var dataFactory: DataSource.Factory

    fun init(context: Context) {
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        // googlevideo mengharapkan User-Agent sesuai klien pembuat URL (parameter c).
        val resolving = ResolvingDataSource.Factory(http) { spec ->
            val client = spec.uri.getQueryParameter("c").orEmpty()
            val agent = when {
                client.startsWith("ANDROID") -> "com.google.android.youtube/19.44.38 (Linux; U; Android 14) gzip"
                client == "IOS" -> "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"
                else -> USER_AGENT
            }
            spec.withAdditionalHeaders(mapOf("User-Agent" to agent))
        }
        dataFactory = DefaultDataSource.Factory(context, resolving)
    }

    fun newPlayer(context: Context): ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true
        )
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()

    private fun heightOf(label: String) = label.substringBefore('p').toIntOrNull() ?: 0

    fun qualities(info: StreamInfo): List<Quality> {
        if (info.streamType == StreamType.LIVE_STREAM) return emptyList()
        val audio = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedWith(
                compareByDescending<AudioStream> { it.audioTrackType == null || it.audioTrackType?.name == "ORIGINAL" }
                    .thenByDescending { it.format == MediaFormat.M4A }
                    .thenByDescending { it.averageBitrate }
            )
            .firstOrNull()?.content
        val muxed = info.videoStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .map { Quality(it.resolution, heightOf(it.resolution), it.content, null) }
        val merged = if (audio == null) emptyList() else info.videoOnlyStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedByDescending { it.format == MediaFormat.MPEG_4 }
            .map { Quality(it.resolution, heightOf(it.resolution), it.content, audio) }
        return (muxed + merged).distinctBy { it.label }.sortedByDescending { it.height }
    }

    fun pick(list: List<Quality>, maxHeight: Int): Quality? =
        list.firstOrNull { it.height <= maxHeight } ?: list.lastOrNull()

    fun build(video: VideoItem, info: StreamInfo, quality: Quality?): MediaSource {
        val meta = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.uploader)
            .setArtworkUri(video.thumbnail.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) })
            .build()
        fun item(url: String, mime: String? = null) =
            MediaItem.Builder().setUri(url).setMimeType(mime).setMediaMetadata(meta).build()
        val hls = info.hlsUrl.orEmpty()
        val dash = info.dashMpdUrl.orEmpty()
        return when {
            quality != null -> {
                val factory = ProgressiveMediaSource.Factory(dataFactory)
                val picture = factory.createMediaSource(item(quality.videoUrl))
                val sound = quality.audioUrl
                if (sound == null) picture else MergingMediaSource(picture, factory.createMediaSource(item(sound)))
            }
            hls.isNotEmpty() -> DefaultMediaSourceFactory(dataFactory).createMediaSource(item(hls, MimeTypes.APPLICATION_M3U8))
            dash.isNotEmpty() -> DefaultMediaSourceFactory(dataFactory).createMediaSource(item(dash, MimeTypes.APPLICATION_MPD))
            else -> error("Tidak ada stream yang bisa diputar.")
        }
    }
}

/** Pemutar utama: satu instance untuk seluruh aplikasi, juga dipakai layanan latar belakang. */
object PlayerHub {
    lateinit var player: ExoPlayer
        private set
    var video by mutableStateOf<VideoItem?>(null)
        private set
    var info by mutableStateOf<StreamInfo?>(null)
        private set
    var qualities by mutableStateOf<List<Quality>>(emptyList())
        private set
    var quality by mutableStateOf<Quality?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var failure by mutableStateOf<String?>(null)
        private set

    private val scope = MainScope()
    private var job: Job? = null
    private var preferred = 720
    private var retried = false

    fun init(context: Context) {
        Sources.init(context)
        player = Sources.newPlayer(context)
        player.setWakeMode(C.WAKE_MODE_NETWORK) // tetap memutar saat layar mati
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                recover(error)
            }
        })
    }

    fun open(item: VideoItem) {
        if (video?.url == item.url && failure == null) {
            player.play()
            return
        }
        job?.cancel()
        player.stop()
        player.clearMediaItems()
        video = item
        info = null
        qualities = emptyList()
        quality = null
        failure = null
        loading = true
        retried = false
        job = scope.launch {
            try {
                val s = Yt.stream(item.url)
                info = s
                video = item.copy(
                    title = s.name.orEmpty().ifEmpty { item.title },
                    uploader = s.uploaderName.orEmpty().ifEmpty { item.uploader },
                    uploaderUrl = s.uploaderUrl.orEmpty().ifEmpty { item.uploaderUrl },
                    avatar = s.uploaderAvatars.best().ifEmpty { item.avatar },
                    thumbnail = item.thumbnail.ifEmpty { s.thumbnails.best() },
                    views = s.viewCount,
                    date = s.textualUploadDate.orEmpty().toIndo().ifEmpty { item.date }
                )
                qualities = Sources.qualities(s)
                start(Sources.pick(qualities, preferred), 0L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.readable()
            }
            loading = false
        }
    }

    private fun start(choice: Quality?, position: Long) {
        val v = video ?: return
        val s = info ?: return
        quality = choice
        val source = Sources.build(v, s, choice)
        if (position > 0) player.setMediaSource(source, position) else player.setMediaSource(source)
        player.prepare()
        player.play()
    }

    fun select(choice: Quality) {
        preferred = choice.height
        failure = null
        start(choice, player.currentPosition)
    }

    /** Sekali coba ulang dengan stream gabungan (atau HLS) bila resolusi terpilih gagal. */
    private fun recover(error: PlaybackException) {
        val muxed = qualities.firstOrNull { it.audioUrl == null && it != quality }
        val canHls = quality != null && !info?.hlsUrl.isNullOrEmpty()
        if (!retried && (muxed != null || canHls)) {
            retried = true
            start(muxed, player.currentPosition)
        } else {
            video?.let { Yt.forget(it.url) }
            failure = "Pemutaran gagal (${error.errorCodeName})."
        }
    }

    fun retry() {
        val v = video ?: return
        Yt.forget(v.url)
        video = null
        open(v)
    }

    fun close() {
        job?.cancel()
        player.stop()
        player.clearMediaItems()
        video = null
        info = null
        qualities = emptyList()
        quality = null
        failure = null
        loading = false
    }
}
