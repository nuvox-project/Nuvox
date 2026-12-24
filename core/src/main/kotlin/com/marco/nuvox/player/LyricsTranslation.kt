package com.marco.nuvox.player

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class LyricsDisplayMode(val label: String) {
    ORIGINAL("Original"), TRANSLATED("Traducida"), BILINGUAL("Bilingüe")
}

fun lyricsLanguageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.forLanguageTag("es"))
        .replaceFirstChar { it.titlecase() }.ifBlank { code }

interface LyricsTranslationEngine {
    val cacheNamespace: String
    val languages: List<String>
    suspend fun detectLanguage(sample: String): String?
    suspend fun translateLines(lines: List<String>, source: String, target: String): List<String>
}

class LyricsTranslationUnavailable(message: String) : Exception(message)

sealed interface LyricsTranslationResult {
    data class Ready(val translation: TranslatedLyrics) : LyricsTranslationResult
    data class Unavailable(val message: String) : LyricsTranslationResult
}

class TranslatedLyrics internal constructor(private val lines: List<String>) {
    fun displayLine(original: String, index: Int, mode: LyricsDisplayMode): String {
        val translated = lines.getOrNull(index) ?: return original
        return when (mode) {
            LyricsDisplayMode.ORIGINAL -> original
            LyricsDisplayMode.TRANSLATED -> translated
            LyricsDisplayMode.BILINGUAL -> if (original == translated) original else "$original\n$translated"
        }
    }

    fun displayPlain(original: String, mode: LyricsDisplayMode): String =
        if (mode == LyricsDisplayMode.ORIGINAL) original else original.lineSequence()
            .mapIndexed { index, line -> displayLine(line, index, mode) }.joinToString("\n")
}

class LyricsTranslator(private val engine: LyricsTranslationEngine, private val cache: LyricsTranslationCache) {
    val languages get() = engine.languages
    private val request = Mutex()
    private val lineBreak = Regex("\\s*\\R\\s*")
    private val memoryCache = object : LinkedHashMap<String, List<String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 64
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        request.withLock {
            synchronized(memoryCache) { memoryCache.clear() }
            cache.clear()
        }
    }

    suspend fun translate(lyrics: LyricsResult, source: String?, target: String): LyricsTranslationResult =
        withContext(Dispatchers.IO) {
            request.withLock {
                try {
                    translateLocked(lyrics, source, target)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (problem: LyricsTranslationUnavailable) {
                    LyricsTranslationResult.Unavailable(problem.message.orEmpty())
                } catch (_: Exception) {
                    LyricsTranslationResult.Unavailable("No se pudo traducir la letra. Reintentá más tarde.")
                }
            }
        }

    private suspend fun translateLocked(lyrics: LyricsResult, source: String?, target: String): LyricsTranslationResult {
        val original = when (lyrics) {
            is LyricsResult.Synced -> lyrics.lines.map(LyricLine::text)
            is LyricsResult.PlainOnly -> lyrics.text.lines()
            else -> return LyricsTranslationResult.Unavailable("Esta canción no tiene una letra para traducir.")
        }
        val distinct = original.filter { line -> line.any(Char::isLetter) }.distinct()
        if (distinct.isEmpty()) return LyricsTranslationResult.Unavailable("La letra no contiene texto para traducir.")
        if (original.size > 600 || original.sumOf(String::length) > 24_000) {
            return LyricsTranslationResult.Unavailable("La letra supera el límite de longitud para traducir.")
        }
        val key = cacheKey(original, source, target)
        synchronized(memoryCache) { memoryCache[key] }?.takeIf { it.size == original.size }?.let {
            return LyricsTranslationResult.Ready(TranslatedLyrics(it))
        }
        cache.read(key, original.size)?.let {
            synchronized(memoryCache) { memoryCache[key] = it }
            return LyricsTranslationResult.Ready(TranslatedLyrics(it))
        }
        val detected = source ?: engine.detectLanguage(distinct.joinToString("\n").take(4_000))
            ?: return LyricsTranslationResult.Unavailable("No se pudo detectar el idioma. Elegí el idioma original.")
        if (detected.equals(target, ignoreCase = true)) {
            synchronized(memoryCache) { memoryCache[key] = original }
            cache.write(key, original)
            return LyricsTranslationResult.Ready(TranslatedLyrics(original))
        }
        if (detected !in languages || target !in languages) {
            return LyricsTranslationResult.Unavailable("El motor no admite este idioma. Revisá el idioma original y el destino.")
        }
        val translated = engine.translateLines(distinct, detected, target)
        if (translated.size != distinct.size || translated.any(String::isBlank) ||
            translated.sumOf(String::length) > 48_000
        ) {
            return LyricsTranslationResult.Unavailable("La traducción quedó incompleta. Reintentá más tarde.")
        }
        val byLine = distinct.zip(translated.map { lineBreak.replace(it.trim(), " ") }).toMap()
        val aligned = original.map { byLine[it] ?: it }
        synchronized(memoryCache) { memoryCache[key] = aligned }
        cache.write(key, aligned)
        return LyricsTranslationResult.Ready(TranslatedLyrics(aligned))
    }

    private fun cacheKey(lines: List<String>, source: String?, target: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in listOf(engine.cacheNamespace, source ?: "auto", target) + lines) {
            digest.update(part.length.toString().toByteArray())
            digest.update(':'.code.toByte())
            digest.update(part.toByteArray())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

class LyricsTranslationCache(
    private val directory: File,
    private val maxEntries: Int = 64,
    private val maxBytes: Long = 2L * 1024 * 1024,
    private val now: () -> Long = System::currentTimeMillis
) {
    @Serializable
    private data class Entry(val created: Long, val lines: List<String>)

    private val fileName = Regex("[a-f0-9]{64}\\.json")
    private val lifetimeMs = 7L * 24 * 60 * 60 * 1_000

    internal fun clear() {
        if (!directory.exists()) return
        val files = directory.listFiles { file -> file.isFile && fileName.matches(file.name) }
            ?: throw IOException("No se pudo leer la caché de traducciones.")
        files.forEach { java.nio.file.Files.deleteIfExists(it.toPath()) }
    }

    internal fun read(key: String, lineCount: Int): List<String>? = bestEffort {
        val file = File(directory, "$key.json")
        if (!file.isFile) return@bestEffort null
        val entry = if (file.length() in 1..maxBytes) {
            try { Json.decodeFromString<Entry>(file.readText()) } catch (_: IllegalArgumentException) { null }
        } else null
        if (entry == null || entry.lines.size != lineCount || now() - entry.created !in 0 until lifetimeMs) {
            file.delete()
            null
        } else {
            file.setLastModified(now())
            entry.lines
        }
    }

    internal fun write(key: String, lines: List<String>) {
        bestEffort {
            if (!directory.isDirectory && !directory.mkdirs()) return@bestEffort
            val timestamp = now()
            val payload = Json.encodeToString(Entry.serializer(), Entry(timestamp, lines)).toByteArray()
            if (payload.size > maxBytes) return@bestEffort
            val target = File(directory, "$key.json")
            val pending = File.createTempFile("translation-", ".tmp", directory)
            try {
                pending.writeBytes(payload)
                if (!target.exists() && pending.renameTo(target)) target.setLastModified(timestamp)
            } finally {
                pending.delete()
            }
            var size = 0L
            directory.listFiles { file -> file.isFile && fileName.matches(file.name) }.orEmpty()
                .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it == target })
                .forEachIndexed { index, file ->
                    size += file.length()
                    if (index >= maxEntries || size > maxBytes || timestamp - file.lastModified() >= lifetimeMs) {
                        file.delete()
                    }
                }
        }
    }

    private inline fun <T> bestEffort(block: () -> T): T? = try {
        block()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
