package com.marco.nuvox.player

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "NuvoxEqualizer"

/** Capacidades DSP activas o disponibles para construir la UI del ecualizador. */
data class EqualizerInfo(
    val minLevel: Int,                 // millibels (ej. -1500 = -15.0 dB)
    val maxLevel: Int,                 // millibels (ej. +1500 = +15.0 dB)
    val centerFreqsHz: List<Int>,
    val presetNames: List<String>,
    val presetLevels: List<List<Int>>,
    val bassBoostSupported: Boolean,
    val virtualizerSupported: Boolean = false,
    val preampSupported: Boolean = true,
    val limiterSupported: Boolean = false,
    val isTenBandDsp: Boolean = false,
) {
    val bandCount: Int get() = centerFreqsHz.size

    companion object {
        /**
         * Perfil base para Android 9+ (API 28+) cuando el reproductor aún no abrió
         * una sesión de audio, permitiendo configurar las 10 bandas antes de dar Play.
         */
        fun defaultOfflinePreview(): EqualizerInfo? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                EqualizerInfo(
                    minLevel = -1500,
                    maxLevel = 1500,
                    centerFreqsHz = ISO_10_BAND_FREQUENCIES_HZ,
                    presetNames = emptyList(),
                    presetLevels = emptyList(),
                    bassBoostSupported = true,
                    virtualizerSupported = true,
                    preampSupported = true,
                    limiterSupported = true,
                    isTenBandDsp = true,
                )
            } else {
                null
            }
    }
}

internal fun EqualizerSettings.levelsFor(info: EqualizerInfo): List<Int> =
    mapEqualizerBands(bandLevels, bandFrequencies, info.centerFreqsHz)
        .map { it.coerceIn(info.minLevel, info.maxLevel) }

/** Puente servicio -> UI + aplicación inmediata mientras el usuario arrastra un control. */
object EqualizerInfoHolder {
    private val _info = MutableStateFlow<EqualizerInfo?>(null)
    val flow: StateFlow<EqualizerInfo?> = _info.asStateFlow()

    @Volatile
    private var activeController: EqualizerController? = null

    internal fun publish(info: EqualizerInfo?) {
        _info.value = info
    }

    internal fun bindController(controller: EqualizerController?) {
        activeController = controller
    }

    /** Aplica cambios en tiempo real al DSP mientras el usuario mueve un deslizador, sin esperar a DataStore. */
    internal fun previewLive(settings: EqualizerSettings) {
        activeController?.apply(settings)
    }
}

/**
 * Motor DSP de Ecualizador Avanzado sobre la sesión de audio compartida de ExoPlayer:
 * - En Android 9+ (API 28+): usa [DynamicsProcessing] con **10 bandas ISO** (±15 dB),
 *   **Preamplificador** (-12..+12 dB) y **Limitador Anti-Clipping** de hardware/DSP.
 * - Fallback automático en API 24–27 (o ROMs sin DynamicsProcessing): [Equalizer] clásico + [LoudnessEnhancer].
 * - Integra además [BassBoost] (sub-graves) y [Virtualizer] (amplitud espacial estéreo).
 */
class EqualizerController {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    private var info: EqualizerInfo? = null
    private var lastSettings = EqualizerSettings()
    private var attachedSession: Int? = null

    @OptIn(UnstableApi::class)
    fun attach(sessionId: Int) {
        EqualizerInfoHolder.bindController(this)
        if (sessionId == attachedSession) return
        releaseEffects()
        info = null
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) {
            EqualizerInfoHolder.publish(null)
            return
        }
        attachedSession = sessionId

        var attached10Band = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val bandCount = ISO_10_BAND_FREQUENCIES_HZ.size
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    /* channelCount = */ 2,
                    /* preEqInUse = */ false,
                    /* preEqBandCount = */ 0,
                    /* mbcInUse = */ false,
                    /* mbcBandCount = */ 0,
                    /* postEqInUse = */ true,
                    /* postEqBandCount = */ bandCount,
                    /* limiterInUse = */ true
                ).build()
                val dp = DynamicsProcessing(0, sessionId, config)
                dp.enabled = false
                dynamicsProcessing = dp
                info = EqualizerInfo(
                    minLevel = -1500,
                    maxLevel = 1500,
                    centerFreqsHz = ISO_10_BAND_FREQUENCIES_HZ,
                    presetNames = emptyList(),
                    presetLevels = emptyList(),
                    bassBoostSupported = false,
                    virtualizerSupported = false,
                    preampSupported = true,
                    limiterSupported = true,
                    isTenBandDsp = true,
                )
                attached10Band = true
            } catch (t: Throwable) {
                Log.w(TAG, "DynamicsProcessing (10 bandas) no disponible, usando Equalizer clásico: ${t.message}")
                runCatching { dynamicsProcessing?.release() }
                dynamicsProcessing = null
            }
        }

        if (!attached10Band) {
            try {
                val eq = Equalizer(0, sessionId)
                equalizer = eq
                eq.enabled = false
                val range = eq.bandLevelRange
                val bands = eq.numberOfBands.toInt()
                val presets = eq.numberOfPresets.toInt()

                val presetLevels = (0 until presets).map { p ->
                    eq.usePreset(p.toShort())
                    (0 until bands).map { b -> eq.getBandLevel(b.toShort()).toInt() }
                }
                val loudnessOk = try {
                    loudnessEnhancer = LoudnessEnhancer(sessionId).apply { enabled = false }
                    true
                } catch (_: Throwable) {
                    loudnessEnhancer = null
                    false
                }
                info = EqualizerInfo(
                    minLevel = range[0].toInt(),
                    maxLevel = range[1].toInt(),
                    centerFreqsHz = (0 until bands).map { eq.getCenterFreq(it.toShort()) / 1000 },
                    presetNames = (0 until presets).map { eq.getPresetName(it.toShort()) },
                    presetLevels = presetLevels,
                    bassBoostSupported = false,
                    virtualizerSupported = false,
                    preampSupported = loudnessOk,
                    limiterSupported = false,
                    isTenBandDsp = false,
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Equalizer clásico no disponible en este dispositivo: ${t.message}")
                runCatching { equalizer?.release() }
                equalizer = null
                info = null
            }
        }

        val bassSupported = try {
            val bb = BassBoost(0, sessionId)
            bb.enabled = false
            bassBoost = bb
            bb.strengthSupported
        } catch (t: Throwable) {
            Log.w(TAG, "BassBoost no disponible: ${t.message}")
            runCatching { bassBoost?.release() }
            bassBoost = null
            false
        }

        val virtSupported = try {
            val virt = Virtualizer(0, sessionId)
            virt.enabled = false
            virtualizer = virt
            virt.strengthSupported
        } catch (t: Throwable) {
            Log.w(TAG, "Virtualizer no disponible: ${t.message}")
            runCatching { virtualizer?.release() }
            virtualizer = null
            false
        }

        info = info?.copy(
            bassBoostSupported = bassSupported,
            virtualizerSupported = virtSupported
        ) ?: if (bassSupported || virtSupported) {
            EqualizerInfo(
                minLevel = 0,
                maxLevel = 0,
                centerFreqsHz = emptyList(),
                presetNames = emptyList(),
                presetLevels = emptyList(),
                bassBoostSupported = bassSupported,
                virtualizerSupported = virtSupported,
                preampSupported = false,
                limiterSupported = false,
                isTenBandDsp = false,
            )
        } else null

        EqualizerInfoHolder.publish(info)
        apply(lastSettings)
    }

    fun apply(settings: EqualizerSettings) {
        lastSettings = settings
        val i = info

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing?.let { dp ->
                try {
                    val bandCount = ISO_10_BAND_FREQUENCIES_HZ.size
                    val levels = if (i != null) settings.levelsFor(i) else List(bandCount) { 0 }
                    val postEq = DynamicsProcessing.Eq(true, settings.enabled, bandCount)
                    for (b in 0 until bandCount) {
                        val gainDb = if (settings.enabled) (levels.getOrElse(b) { 0 } / 100f) else 0f
                        postEq.setBand(
                            b,
                            DynamicsProcessing.EqBand(
                                settings.enabled,
                                ISO_10_BAND_CUTOFF_HZ[b],
                                gainDb
                            )
                        )
                    }
                    dp.setPostEqAllChannelsTo(postEq)
                    dp.setInputGainAllChannelsTo(
                        if (settings.enabled) (settings.preampMb.coerceIn(-1200, 1200) / 100f) else 0f
                    )
                    val limiterActive = settings.enabled && settings.limiterEnabled
                    val limiter = DynamicsProcessing.Limiter(
                        /* inUse = */ true,
                        /* enabled = */ limiterActive,
                        /* linkGroup = */ 0,
                        /* attackTime = */ 1f,
                        /* releaseTime = */ 60f,
                        /* ratio = */ 10f,
                        /* threshold = */ -0.5f,
                        /* postGain = */ 0f
                    )
                    dp.setLimiterAllChannelsTo(limiter)
                    dp.enabled = settings.enabled
                } catch (t: Throwable) {
                    Log.e(TAG, "No se pudo aplicar DynamicsProcessing (10 bandas): ${t.message}")
                }
            }
        }

        equalizer?.let { eq ->
            try {
                if (i != null && settings.enabled && i.bandCount > 0) {
                    settings.levelsFor(i).forEachIndexed { band, level ->
                        eq.setBandLevel(band.toShort(), level.toShort())
                    }
                }
                eq.enabled = settings.enabled
            } catch (t: Throwable) {
                Log.e(TAG, "No se pudo aplicar Equalizer clásico: ${t.message}")
            }
        }

        loudnessEnhancer?.let { le ->
            try {
                val boostMb = settings.preampMb.coerceIn(0, 1200)
                if (settings.enabled && boostMb > 0) {
                    le.setTargetGain(boostMb)
                    le.enabled = true
                } else {
                    le.setTargetGain(0)
                    le.enabled = false
                }
            } catch (t: Throwable) {
                Log.w(TAG, "No se pudo aplicar LoudnessEnhancer: ${t.message}")
            }
        }

        bassBoost?.let { bb ->
            try {
                if (bb.strengthSupported && settings.enabled && settings.bassBoost > 0) {
                    bb.setStrength(settings.bassBoost.coerceIn(0, 1000).toShort())
                    bb.enabled = true
                } else {
                    bb.enabled = false
                }
            } catch (t: Throwable) {
                Log.e(TAG, "No se pudo aplicar BassBoost: ${t.message}")
            }
        }

        virtualizer?.let { virt ->
            try {
                if (virt.strengthSupported && settings.enabled && settings.virtualizerStrength > 0) {
                    virt.setStrength(settings.virtualizerStrength.coerceIn(0, 1000).toShort())
                    virt.enabled = true
                } else {
                    virt.enabled = false
                }
            } catch (t: Throwable) {
                Log.e(TAG, "No se pudo aplicar Virtualizer: ${t.message}")
            }
        }
    }

    private fun releaseEffects() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { equalizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        dynamicsProcessing = null
        equalizer = null
        loudnessEnhancer = null
        bassBoost = null
        virtualizer = null
        attachedSession = null
    }

    /** Llamar en onDestroy ANTES de liberar el player. */
    fun release() {
        EqualizerInfoHolder.bindController(null)
        releaseEffects()
        info = null
        EqualizerInfoHolder.publish(null)
    }
}
