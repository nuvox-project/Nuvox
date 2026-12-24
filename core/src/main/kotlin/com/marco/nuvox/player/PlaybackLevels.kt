package com.marco.nuvox.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private val REPLAY_GAIN = Regex("""^([+-]?\d+(?:\.\d+)?)\s*(?:db)?$""", RegexOption.IGNORE_CASE)

/** Ganancia segura para un volumen limitado a 1. Las pistas sin etiqueta quedan a unidad. */
fun replayGainVolume(tag: String?): Float {
    val decibels = tag?.trim()?.let(REPLAY_GAIN::matchEntire)?.groupValues?.get(1)?.toDoubleOrNull()
        ?.takeIf { it.isFinite() } ?: return 1f
    return 10.0.pow(decibels.coerceIn(-24.0, 0.0) / 20.0).toFloat()
}

/** Duración de cada rampa de un fundido consecutivo (compatibilidad). */
fun transitionHalfMillis(seconds: Int, durationMs: Long, live: Boolean, repeatsTrack: Boolean): Long =
    if (live || repeatsTrack || durationMs !in 30_000L until 600_000L) 0L
    else seconds.coerceIn(0, 12) * 500L

fun transitionVolume(fraction: Double): Float = (0.05 + 0.95 * fraction.coerceIn(0.0, 1.0)).toFloat()

/**
 * Duración total de superposición real entre la pista saliente y la entrante.
 * Se omite en transmisiones en vivo, repetición de una sola pista, audios cortos (<30 s)
 * y episodios/audiolibros largos (>=10 min), y se acota a un tercio de la pista.
 */
fun crossfadeOverlapMillis(seconds: Int, durationMs: Long, live: Boolean, repeatsTrack: Boolean): Long {
    val clamped = seconds.coerceIn(0, 12)
    if (clamped == 0 || live || repeatsTrack || durationMs !in 30_000L until 600_000L) return 0L
    return (clamped * 1_000L).coerceAtMost(durationMs / 3L)
}

/** Curvas de potencia constante (cos² + sin² = 1) para evitar caída de volumen a mitad del crossfade. */
fun equalPowerFadeOut(progress: Double): Float =
    cos(progress.coerceIn(0.0, 1.0) * (PI / 2.0)).toFloat().coerceIn(0f, 1f)

fun equalPowerFadeIn(progress: Double): Float =
    sin(progress.coerceIn(0.0, 1.0) * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
