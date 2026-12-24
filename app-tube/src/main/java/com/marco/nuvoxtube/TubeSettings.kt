package com.marco.nuvoxtube

import android.content.Context

internal enum class DownloadMode(val label: String) {
    FOLLOW_PLAYBACK("Según reproducción"),
    AUDIO("Solo audio"),
    VIDEO("Video")
}

internal class TubeSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nuvox_tube_settings", Context.MODE_PRIVATE)

    var quality: Int
        get() = prefs.getInt("quality", TubePlayerController.DEFAULT_QUALITY)
            .takeIf { it in TubePlayerController.QUALITY_OPTIONS } ?: TubePlayerController.DEFAULT_QUALITY
        set(value) { prefs.edit().putInt("quality", value).apply() }

    var speed: Float
        get() = prefs.getFloat("speed", 1f).takeIf { it in SPEED_OPTIONS } ?: 1f
        set(value) { prefs.edit().putFloat("speed", value).apply() }

    var audioOnly: Boolean
        get() = prefs.getBoolean("audio_only", false)
        set(value) { prefs.edit().putBoolean("audio_only", value).apply() }

    var autoplay: Boolean
        get() = prefs.getBoolean("autoplay", true)
        set(value) { prefs.edit().putBoolean("autoplay", value).apply() }

    var sponsorBlockEnabled: Boolean
        get() = prefs.getBoolean("sponsor_block_enabled", true)
        set(value) { prefs.edit().putBoolean("sponsor_block_enabled", value).apply() }

    var downloadMode: DownloadMode
        get() = runCatching {
            DownloadMode.valueOf(prefs.getString("download_mode", null) ?: DownloadMode.FOLLOW_PLAYBACK.name)
        }.getOrDefault(DownloadMode.FOLLOW_PLAYBACK)
        set(value) { prefs.edit().putString("download_mode", value.name).apply() }

    var wifiOnlyDownloads: Boolean
        get() = prefs.getBoolean("wifi_only_downloads", false)
        set(value) { prefs.edit().putBoolean("wifi_only_downloads", value).apply() }

    var pauseHistory: Boolean
        get() = prefs.getBoolean("pause_history", false)
        set(value) { prefs.edit().putBoolean("pause_history", value).apply() }

    var hasSeenWelcomeCover: Boolean
        get() = prefs.getBoolean("has_seen_welcome_cover", false)
        set(value) { prefs.edit().putBoolean("has_seen_welcome_cover", value).apply() }

    var showWelcomeOnStartup: Boolean
        get() = prefs.getBoolean("show_welcome_on_startup", false)
        set(value) { prefs.edit().putBoolean("show_welcome_on_startup", value).apply() }

    fun updateWelcomeCover(hasSeen: Boolean, showOnStartup: Boolean) {
        prefs.edit()
            .putBoolean("has_seen_welcome_cover", hasSeen)
            .putBoolean("show_welcome_on_startup", showOnStartup)
            .apply()
    }

    fun downloadAudioOnly(playbackAudioOnly: Boolean): Boolean = when (downloadMode) {
        DownloadMode.FOLLOW_PLAYBACK -> playbackAudioOnly
        DownloadMode.AUDIO -> true
        DownloadMode.VIDEO -> false
    }

    companion object {
        val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    }
}
