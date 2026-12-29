package com.potatube.app

import android.app.Application
import com.potatube.app.data.Cloud
import com.potatube.app.data.PotaDownloader
import com.potatube.app.player.PlayerHub
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class PotaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Bahasa parser en-GB (angka terbaca akurat), konten wilayah Indonesia.
        NewPipe.init(PotaDownloader, Localization("en", "GB"), ContentCountry("ID"))
        Cloud.init(this)
        PlayerHub.init(this)
    }
}
