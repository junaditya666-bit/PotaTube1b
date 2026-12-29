package com.potatube.app

import android.app.Application
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class App : Application() {
    /** Satu pemutar utama; PlaybackService memakainya untuk background play. */
    val player: ExoPlayer by lazy {
        ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Playback.error = "Gagal memutar (${error.errorCodeName}). Coba resolusi lain."
                    }
                })
            }
    }

    override fun onCreate() {
        super.onCreate()
        NewPipe.init(Http, Localization("id", "ID"), ContentCountry("ID"))
        Cloud.init(this)
    }
}
