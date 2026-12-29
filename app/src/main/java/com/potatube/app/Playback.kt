package com.potatube.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

data class Quality(val stream: VideoStream, val needsAudio: Boolean) {
    val height: Int get() = stream.resolution.substringBefore('p').toIntOrNull() ?: 0
}

fun StreamInfo.qualities(): List<Quality> {
    val muxed = videoStreams.filter { it.isUrl }.map { Quality(it, false) }
    val videoOnly = videoOnlyStreams.filter { it.isUrl }.map { Quality(it, true) }
    return (muxed + videoOnly)
        .sortedWith(compareByDescending<Quality> { it.height }.thenByDescending { it.stream.format == MediaFormat.MPEG_4 })
        .distinctBy { it.height }
}

fun List<Quality>.pick(max: Int): Quality? = firstOrNull { it.height <= max } ?: lastOrNull()

// Utamakan trek audio asli (bukan dubbing), lalu M4A, lalu bitrate tertinggi
private fun StreamInfo.bestAudio(): AudioStream? = audioStreams.filter { it.isUrl }.sortedWith(
    compareByDescending<AudioStream> { val t = it.audioTrackType?.name; t == null || t == "ORIGINAL" }
        .thenByDescending { it.format == MediaFormat.M4A }
        .thenByDescending { it.averageBitrate },
).firstOrNull()

private fun mediaSource(ctx: Context, url: String, info: StreamInfo, quality: Quality?): MediaSource {
    val item = MediaItem.Builder()
        .setMediaId(url)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(info.name).setArtist(info.uploaderName)
                .setArtworkUri(info.thumbnails.best()?.let { Uri.parse(it) }).build(),
        )
        .build()
    val data = DefaultDataSource.Factory(ctx, DefaultHttpDataSource.Factory().setUserAgent(UA).setAllowCrossProtocolRedirects(true))
    fun withUri(u: String) = item.buildUpon().setUri(u).build()
    fun direct(u: String): MediaSource = ProgressiveMediaSource.Factory(data).createMediaSource(withUri(u))
    // Stream video/audio terpisah diputar lewat manifest DASH agar bisa digeser dan tidak di-throttle
    fun adaptive(u: String, itag: ItagItem?): MediaSource = runCatching<MediaSource> {
        val mpd = YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(u, itag!!, info.duration)
        val manifest = DashManifestParser().parse(Uri.parse(u), mpd.byteInputStream())
        DashMediaSource.Factory(data).createMediaSource(manifest, withUri(u))
    }.getOrElse { direct(u) }

    if (quality == null || info.streamType == StreamType.LIVE_STREAM) {
        val hls = info.hlsUrl?.takeIf { it.isNotEmpty() } ?: error("Video ini tidak punya stream yang bisa diputar")
        return HlsMediaSource.Factory(data).createMediaSource(withUri(hls))
    }
    if (!quality.needsAudio) return direct(quality.stream.content)
    val video = adaptive(quality.stream.content, quality.stream.itagItem)
    val audio = info.bestAudio() ?: return video
    return MergingMediaSource(video, adaptive(audio.content, audio.itagItem))
}

/** Menyiapkan sumber media di thread latar, lalu memutarnya di [player]. */
suspend fun play(ctx: Context, player: ExoPlayer, url: String, info: StreamInfo, quality: Quality?, startMs: Long) {
    val source = withContext(Dispatchers.IO) { mediaSource(ctx, url, info, quality) }
    player.setMediaSource(source, startMs)
    player.prepare()
    player.play()
}

/** Keadaan pemutar utama, dipakai layar pemutar dan mini player. */
object Playback {
    private val scope = MainScope()
    private var job: Job? = null
    var url by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<StreamInfo?>(null)
        private set
    var quality by mutableStateOf<Quality?>(null)
        private set
    var error by mutableStateOf<String?>(null)

    fun open(ctx: Context, player: ExoPlayer, link: String) {
        if (link == url && error == null && (info != null || job?.isActive == true)) return
        job?.cancel()
        url = link
        info = null
        quality = null
        error = null
        player.stop()
        player.clearMediaItems()
        job = scope.launch {
            try {
                val loaded = Yt.info(link)
                info = loaded
                quality = loaded.qualities().pick(720)
                play(ctx, player, link, loaded, quality, 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Gagal memuat video: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun changeQuality(ctx: Context, player: ExoPlayer, choice: Quality) {
        val link = url ?: return
        val loaded = info ?: return
        val position = player.currentPosition
        job?.cancel()
        quality = choice
        error = null
        job = scope.launch {
            try {
                play(ctx, player, link, loaded, choice, position)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Gagal mengganti resolusi: ${e.message}"
            }
        }
    }

    fun stop(player: ExoPlayer) {
        job?.cancel()
        player.stop()
        player.clearMediaItems()
        url = null
        info = null
        quality = null
        error = null
    }
}
