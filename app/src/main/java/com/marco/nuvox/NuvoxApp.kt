package com.marco.nuvox

import android.app.Application
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.OkHttpDownloaderImpl
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.catalogLanguage
import com.marco.nuvox.player.PlaybackQueue
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class NuvoxApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // El widget, el servicio y WorkManager pueden arrancar antes que MainActivity.
        AppSettings.init(this)
        if (NewPipe.getDownloader() == null) {
            val country = AppSettings.catalogCountry
            NewPipe.init(
                OkHttpDownloaderImpl(OkHttpClient()),
                Localization(catalogLanguage(country), country),
                ContentCountry(country)
            )
        }
        YTMusicApi.restoreSession(this)
        PlaybackQueue.init(this)
    }
}
