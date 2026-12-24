package com.marco.nuvox.desktop

import com.marco.nuvox.data.SponsorSegment
import com.marco.nuvox.data.YTMusicApi
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import com.sun.jna.Structure
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

internal const val MPV_POLL_INTERVAL_MS = 300L

internal interface MpvApi : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(handle: Pointer): Int
    fun mpv_set_option_string(handle: Pointer, name: String, value: String): Int
    fun mpv_command(handle: Pointer, args: StringArray): Int
    fun mpv_command_async(handle: Pointer, id: Long, args: StringArray): Int
    fun mpv_abort_async_command(handle: Pointer, id: Long)
    fun mpv_get_property(handle: Pointer, name: String, format: Int, value: Pointer): Int
    fun mpv_get_property_string(handle: Pointer, name: String): Pointer?
    fun mpv_free(data: Pointer?)
    fun mpv_set_property(handle: Pointer, name: String, format: Int, value: Pointer): Int
    fun mpv_wait_event(handle: Pointer, timeout: Double): Pointer
    fun mpv_error_string(error: Int): String
    fun mpv_terminate_destroy(handle: Pointer)
}

@Structure.FieldOrder("id", "error", "replyId", "data")
internal class MpvNativeEvent(pointer: Pointer) : Structure(pointer) {
    @JvmField var id = 0
    @JvmField var error = 0
    @JvmField var replyId = 0L
    @JvmField var data: Pointer? = null
}

internal class MpvPlayer(
    windowId: Long? = null,
    userAgent: String? = System.getProperty("nuvox.mpv.userAgent"),
    private val pollDispatcher: CoroutineDispatcher = Dispatchers.IO,
    hardwareDecoding: Boolean = true
) : AutoCloseable {
    enum class Event { READY, FINISHED }

    data class Status(
        val positionMs: Long,
        val durationMs: Long,
        val paused: Boolean,
        val buffering: Boolean,
        val height: Int?,
        val seekable: Boolean = true,
        val partiallySeekable: Boolean = false,
        val isLive: Boolean = false,
        val sampledAtNanos: Long = System.nanoTime(),
        val audioCodecName: String? = null,
        val audioFormat: String? = null,
        val audioSampleRateHz: Int? = null,
        val audioChannels: String? = null,
        val audioChannelCount: Int? = null,
        val audioBitrateBps: Long? = null,
        val currentAo: String? = null,
        val audioDevice: String? = null,
        val audioDeviceLabel: String? = null,
        val audioOutFormat: String? = null,
        val audioOutSampleRateHz: Int? = null,
        val audioOutChannels: String? = null
    )
    data class PlaybackPoll(val event: Event?, val status: Status? = null)

    private val api = library
    private val handle = api.mpv_create() ?: error("No se pudo crear el reproductor libmpv.")
    private val defaultCachePauseWaitSec = if (windowId == null) 2.0 else 1.0
    private var closed = false
    private var audioUrl: String? = null
    private var audioReply = 0L
    private var seekToStart = 0L
    private var startPaused = false
    private var liveEntry = false
    private var sequence = 0L
    private var loadingEntry = false
    private var lastSponsorTargetMs: Long? = null
    private var lastAudioFilter: String? = null
    private var cachedAudioDeviceId: String? = null
    private var cachedAudioDeviceLabel: String? = null

    init {
        try {
            option("terminal", "no")
            option("config", "no")
            option("idle", "yes")
            option("ytdl", "no")
            // Global options are inherited by loadfile and by the demuxer opened by audio-add.
            option("referrer", "https://www.youtube.com/")
            option("user-agent", userAgent?.takeIf(String::isNotBlank) ?: DEFAULT_USER_AGENT)
            option("cache", "yes")
            option("demuxer-max-bytes", "64MiB")
            option("demuxer-max-back-bytes", "16MiB")
            option("demuxer-readahead-secs", "30")
            option("cache-pause", "yes")
            option("cache-pause-initial", if (windowId == null) "yes" else "no")
            option("cache-pause-wait", if (windowId == null) "2" else "1")
            // Opciones amigables para streams en vivo (HLS/DASH) y reconexión ante microcortes de red.
            tryOption("network-timeout", "20")
            tryOption("hls-bitrate", "max")
            tryOption(
                "stream-lavf-o",
                "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_delay_max=5"
            )
            tryOption("demuxer-lavf-o", "http_persistent=1,live_start_index=-3")
            option("hwdec", if (hardwareDecoding) "auto-safe" else "no")
            option("video-sync", "audio")
            if (windowId == null) {
                option("vid", "no")
            } else {
                option("vo", "gpu")
                option("gpu-api", "d3d11")
                option("d3d11-sync-interval", "0")
                option("ao", "wasapi")
                option("audio-stream-silence", "yes")
                option("wid", windowId.toString())
            }
            checkResult(api.mpv_initialize(handle))
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    @Synchronized
    fun load(
        url: String,
        audio: String? = null,
        startMs: Long = 0,
        paused: Boolean = false,
        live: Boolean = false
    ) {
        check(!closed) { "El reproductor libmpv se cerró." }
        stop()
        while (MpvNativeEvent(api.mpv_wait_event(handle, 0.0)).apply { read() }.id != 0) {
            // Descartar eventos de la reproducción anterior.
        }
        lastSponsorTargetMs = null
        val isLive = live || YTMusicApi.isLiveStreamUrl(url)
        liveEntry = isLive
        audioUrl = audio
        seekToStart = if (isLive) 0L else startMs.coerceAtLeast(0L)
        startPaused = paused
        setDouble("cache-pause-wait", if (isLive) 2.5 else defaultCachePauseWaitSec)
        setPaused(audio != null || paused)
        checkResult(command("loadfile", url, "replace"))
    }

    suspend fun pollPlayback(
        ready: Boolean = false,
        segments: List<SponsorSegment> = emptyList(),
        sponsorBlockEnabled: Boolean = false,
        measureHeight: Boolean = false,
        measureAudioTelemetry: Boolean = false
    ): PlaybackPoll = withContext(pollDispatcher) {
        synchronized(this@MpvPlayer) {
            // The UI can cancel this poll while replacing or closing the stream.
            ensureActive()
            val event = pollEvent()
            if (closed || event == Event.FINISHED || (!ready && event != Event.READY)) {
                return@synchronized PlaybackPoll(event)
            }
            val position = positionMs()
            val sampledAt = System.nanoTime()
            val duration = durationMs()
            val paused = isPaused()
            val buffering = isBuffering()
            val seekable = getFlag("seekable")
            val partiallySeekable = getFlag("partially-seekable")
            val isLive = liveEntry || partiallySeekable
            if (!isLive && sponsorBlockEnabled && !paused && !buffering && segments.isNotEmpty() && !getFlag("seeking")) {
                val target = segments.asSequence().filter { it.contains(position) }.maxOfOrNull { it.endMs }
                if (target != lastSponsorTargetMs) {
                    lastSponsorTargetMs = target
                    if (target != null) seek(target)
                }
            }
            val audioCodecName = if (measureAudioTelemetry) getString("audio-codec-name") else null
            val audioFormat = if (measureAudioTelemetry) getString("audio-params/format") else null
            val audioSampleRateHz = if (measureAudioTelemetry) getLong("audio-params/samplerate")?.toInt()?.takeIf { it > 0 } else null
            val audioChannels = if (measureAudioTelemetry) getString("audio-params/channels") else null
            val audioChannelCount = if (measureAudioTelemetry) getLong("audio-params/channel-count")?.toInt()?.takeIf { it > 0 } else null
            val audioBitrateBps = if (measureAudioTelemetry) getDoubleOrNull("audio-bitrate")?.toLong()?.takeIf { it > 0L } else null
            val currentAo = if (measureAudioTelemetry) getString("current-ao") else null
            val audioDevice = if (measureAudioTelemetry) getString("audio-device") else null
            val audioDeviceLabel = if (measureAudioTelemetry) resolveAudioDeviceLabel(audioDevice) else null
            val audioOutFormat = if (measureAudioTelemetry) getString("audio-out-params/format") else null
            val audioOutSampleRateHz = if (measureAudioTelemetry) getLong("audio-out-params/samplerate")?.toInt()?.takeIf { it > 0 } else null
            val audioOutChannels = if (measureAudioTelemetry) getString("audio-out-params/channels") else null
            PlaybackPoll(
                event,
                Status(
                    positionMs = position,
                    durationMs = duration,
                    paused = paused,
                    buffering = buffering,
                    height = if (measureHeight) videoHeight() else null,
                    seekable = seekable,
                    partiallySeekable = partiallySeekable,
                    isLive = isLive,
                    sampledAtNanos = sampledAt,
                    audioCodecName = audioCodecName,
                    audioFormat = audioFormat,
                    audioSampleRateHz = audioSampleRateHz,
                    audioChannels = audioChannels,
                    audioChannelCount = audioChannelCount,
                    audioBitrateBps = audioBitrateBps,
                    currentAo = currentAo,
                    audioDevice = audioDevice,
                    audioDeviceLabel = audioDeviceLabel,
                    audioOutFormat = audioOutFormat,
                    audioOutSampleRateHz = audioOutSampleRateHz,
                    audioOutChannels = audioOutChannels
                )
            )
        }
    }

    @Synchronized
    fun pollEvent(): Event? {
        while (!closed) {
            val event = MpvNativeEvent(api.mpv_wait_event(handle, 0.0)).apply { read() }
            when (event.id) {
                0 -> return null
                1 -> error("El reproductor libmpv se cerró.")
                5 -> if (event.replyId == audioReply && audioReply != 0L) {
                    audioReply = 0
                    checkResult(event.error)
                    completeLoad()
                    return Event.READY
                }
                6 -> loadingEntry = true // MPV_EVENT_START_FILE
                7 -> if (loadingEntry) {
                    when (event.data?.getInt(0)) { // mpv_event_end_file.reason
                        0 -> return Event.FINISHED
                        4 -> checkResult(event.data!!.getInt(4))
                    }
                }
                8 -> if (loadingEntry) { // MPV_EVENT_FILE_LOADED
                    val audio = audioUrl
                    if (audio == null) {
                        completeLoad()
                        return Event.READY
                    }
                    audioReply = ++sequence
                    checkResult(commandAsync(audioReply, "audio-add", audio, "select"))
                }
            }
        }
        return null
    }

    private fun completeLoad() {
        if (!liveEntry && seekToStart > 0) seek(seekToStart)
        if (audioUrl != null) setPaused(startPaused)
    }

    @Synchronized
    fun positionMs(): Long = (getDouble("time-pos") * 1000).toLong()
    @Synchronized
    fun videoHeight(): Int? = Memory(8).use {
        if (closed || api.mpv_get_property(handle, "video-params/h", FORMAT_INT64, it) < 0) null
        else it.getLong(0).toInt().takeIf { height -> height > 0 }
    }

    @Synchronized
    fun durationMs(): Long = (getDouble("duration") * 1000).toLong()
    @Synchronized
    fun seek(ms: Long): Boolean = command("seek", (ms / 1000.0).toString(), "absolute+exact") >= 0
    @Synchronized
    fun isPaused(): Boolean = getFlag("pause")
    @Synchronized
    fun isBuffering(): Boolean = getFlag("paused-for-cache")
    @Synchronized
    fun setPaused(paused: Boolean) = setFlag("pause", paused)
    @Synchronized
    fun setMute(muted: Boolean) = setFlag("mute", muted)
    @Synchronized
    fun setVolume(volume: Float) = setDouble("volume", volume.toDouble())
    @Synchronized
    fun setSpeed(speed: Float) = setDouble("speed", speed.toDouble())
    @Synchronized
    fun disableSubtitles() { command("set", "sid", "no") }
    @Synchronized
    fun addSubtitles(url: String) { commandAsync(0, "sub-add", url, "select") }
    @Synchronized
    fun setEqualizer(filter: String): Boolean {
        if (filter == lastAudioFilter) return true
        val ok = command("af", "set", filter) >= 0
        if (ok) lastAudioFilter = filter
        return ok
    }

    @Synchronized
    fun stop() {
        if (audioReply != 0L) {
            if (!closed) api.mpv_abort_async_command(handle, audioReply)
            audioReply = 0
        }
        loadingEntry = false
        command("stop")
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        api.mpv_terminate_destroy(handle)
    }

    private fun option(name: String, value: String) = checkResult(api.mpv_set_option_string(handle, name, value))

    private fun tryOption(name: String, value: String): Boolean =
        !closed && api.mpv_set_option_string(handle, name, value) >= 0

    private fun command(vararg args: String): Int =
        if (closed) -1 else api.mpv_command(handle, StringArray(args, "UTF-8"))

    private fun commandAsync(id: Long, vararg args: String): Int =
        if (closed) -1 else api.mpv_command_async(handle, id, StringArray(args, "UTF-8"))

    private fun getDouble(name: String): Double = Memory(8).use {
        if (!closed && api.mpv_get_property(handle, name, FORMAT_DOUBLE, it) >= 0) it.getDouble(0) else 0.0
    }

    private fun getDoubleOrNull(name: String): Double? = Memory(8).use {
        if (!closed && api.mpv_get_property(handle, name, FORMAT_DOUBLE, it) >= 0) it.getDouble(0) else null
    }

    private fun getLong(name: String): Long? = Memory(8).use {
        if (!closed && api.mpv_get_property(handle, name, FORMAT_INT64, it) >= 0) it.getLong(0) else null
    }

    private fun getString(name: String): String? {
        if (closed) return null
        val ptr = api.mpv_get_property_string(handle, name) ?: return null
        return try {
            ptr.getString(0, "UTF-8")?.takeIf { it.isNotBlank() }
        } finally {
            api.mpv_free(ptr)
        }
    }

    private fun resolveAudioDeviceLabel(deviceId: String?): String? {
        if (deviceId.isNullOrBlank()) return null
        if (deviceId == cachedAudioDeviceId && cachedAudioDeviceLabel != null) {
            return cachedAudioDeviceLabel
        }
        val listJson = getString("audio-device-list")
        val resolved = if (listJson != null) {
            runCatching {
                val arr = org.json.JSONArray(listJson)
                var match: String? = null
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optString("name") == deviceId) {
                        match = item.optString("description").takeIf { it.isNotBlank() }
                        break
                    }
                }
                match
            }.getOrNull()
        } else {
            null
        }
        val label = resolved ?: when (deviceId.lowercase()) {
            "auto" -> "Dispositivo predeterminado del sistema"
            else -> deviceId
        }
        cachedAudioDeviceId = deviceId
        cachedAudioDeviceLabel = label
        return label
    }

    private fun getFlag(name: String): Boolean = Memory(4).use {
        !closed && api.mpv_get_property(handle, name, FORMAT_FLAG, it) >= 0 && it.getInt(0) != 0
    }

    private fun setDouble(name: String, value: Double) {
        if (!closed) Memory(8).use {
            it.setDouble(0, value)
            api.mpv_set_property(handle, name, 5, it)
        }
    }

    private fun setFlag(name: String, value: Boolean) {
        if (!closed) Memory(4).use {
            it.setInt(0, if (value) 1 else 0)
            api.mpv_set_property(handle, name, 3, it)
        }
    }

    private fun checkResult(result: Int) {
        check(result >= 0) { "Error de libmpv: ${api.mpv_error_string(result)}." }
    }

    private companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val FORMAT_FLAG = 3
        const val FORMAT_INT64 = 4
        const val FORMAT_DOUBLE = 5
        const val DLL = "libmpv-2.dll"

        val library: MpvApi by lazy {
            val cwd = File(System.getProperty("user.dir"))
            val resources = System.getProperty("compose.application.resources.dir")
            val candidates = listOfNotNull(
                cwd.resolve("desktop/native/win-x64/$DLL"),
                cwd.resolve("native/win-x64/$DLL"),
                resources?.let { File(it, DLL) },
                cwd.resolve(DLL)
            ) + System.getenv("PATH").orEmpty().split(File.pathSeparatorChar)
                .filter { it.isNotBlank() }.map { File(it.trim('"'), DLL) }
            val options = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
            val file = candidates.firstOrNull { it.isFile }
                ?: error("No se encontró $DLL. Copiá la DLL x64 en desktop/native/win-x64, en el directorio de ejecución o en PATH.")
            try {
                Native.load(file.absolutePath, MpvApi::class.java, options)
            } catch (e: LinkageError) {
                throw IllegalStateException("No se pudo cargar $DLL desde ${file.parent}. Revisá la arquitectura x64 y las dependencias de la DLL.", e)
            }
        }
    }
}

