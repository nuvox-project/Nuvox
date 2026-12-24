package com.marco.nuvox.desktop

import com.marco.nuvox.player.LyricsTranslationCache
import com.marco.nuvox.player.LyricsTranslationEngine
import com.marco.nuvox.player.LyricsTranslationUnavailable
import com.marco.nuvox.player.LyricsTranslator
import com.optimaize.langdetect.LanguageDetectorBuilder
import com.optimaize.langdetect.ngram.NgramExtractors
import com.optimaize.langdetect.profiles.LanguageProfileReader
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

private val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)

internal data class BlockTranslationOutcome(
    val text: String,
    val detectedLanguage: String? = null
)

internal class DesktopLyricsTranslation(
    private val googleTranslate: (suspend (text: String, source: String, target: String) -> BlockTranslationOutcome)? = ::fetchGoogleTranslate,
    private val lingvaTranslate: (suspend (text: String, source: String, target: String) -> String)? = ::fetchLingvaTranslate,
    private val invoke: suspend (List<String>, String) -> String = ::runApertium
) : LyricsTranslationEngine {

    /** Constructor retrocompatible para tests enfocados en el motor local Apertium. */
    constructor(invoke: suspend (List<String>, String) -> String) : this(
        googleTranslate = null,
        lingvaTranslate = null,
        invoke = invoke
    )

    override val cacheNamespace = "natural-cascade-v1"
    override val languages = listOf("es", "en", "pt", "fr", "it", "de", "ja", "ko")

    private val detector by lazy {
        LanguageDetectorBuilder.create(NgramExtractors.standard())
            .withProfiles(LanguageProfileReader().readAllBuiltIn()).build()
    }

    private val memoryCache = object : LinkedHashMap<String, List<String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 64
    }

    override suspend fun detectLanguage(sample: String): String? =
        detector.detect(sample).orNull()?.language

    override suspend fun translateLines(lines: List<String>, source: String, target: String): List<String> {
        if (lines.isEmpty()) return emptyList()
        val normalizedSource = source.trim().lowercase()
        val normalizedTarget = target.trim().lowercase()

        // Si el idioma detectado ya coincide con el destino, devolver las líneas originales intactas.
        if (normalizedSource == normalizedTarget) {
            return lines
        }

        val cacheKey = buildMemoryCacheKey(lines, normalizedSource, normalizedTarget)
        synchronized(memoryCache) { memoryCache[cacheKey] }?.let { return it }

        // 1. Proveedor principal: Google Translate (en bloques/estrofas con contexto real)
        if (googleTranslate != null) {
            try {
                val translated = translateInBlocks(lines, normalizedSource, normalizedTarget) { blockText ->
                    googleTranslate.invoke(blockText, "auto", normalizedTarget)
                }
                if (translated != null) {
                    synchronized(memoryCache) { memoryCache[cacheKey] = translated }
                    return translated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Caer limpiamente al siguiente proveedor en cascada
            }
        }

        // 2. Fallback automático 1: Lingva Translate (lingva.ml -> lingva.nirn.quest)
        if (lingvaTranslate != null) {
            try {
                val translated = translateInBlocks(lines, normalizedSource, normalizedTarget) { blockText ->
                    BlockTranslationOutcome(
                        text = lingvaTranslate.invoke(blockText, "auto", normalizedTarget),
                        detectedLanguage = null
                    )
                }
                if (translated != null) {
                    synchronized(memoryCache) { memoryCache[cacheKey] = translated }
                    return translated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Caer limpiamente al fallback local Apertium
            }
        }

        // 3. Fallback automático 2: Apertium local / portátil / WSL
        val translated = translateWithApertium(lines, normalizedSource, normalizedTarget)
        synchronized(memoryCache) { memoryCache[cacheKey] = translated }
        return translated
    }

    private suspend fun translateInBlocks(
        lines: List<String>,
        source: String,
        target: String,
        callProvider: suspend (String) -> BlockTranslationOutcome
    ): List<String>? = coroutineScope {
        val chunks = chunkLinesForContext(lines)
        val out = ArrayList<String>(lines.size)
        for (chunk in chunks) {
            ensureActive()
            val translatedChunk = translateBlockWithFallback(chunk, target, callProvider) ?: return@coroutineScope null
            out.addAll(translatedChunk)
        }
        if (out.size == lines.size) out else null
    }

    private suspend fun translateBlockWithFallback(
        block: List<String>,
        target: String,
        callProvider: suspend (String) -> BlockTranslationOutcome
    ): List<String>? = coroutineScope {
        ensureActive()
        if (block.isEmpty()) return@coroutineScope emptyList()

        if (block.size == 1) {
            val single = block.first()
            if (single.isBlank()) return@coroutineScope listOf(single)
            val outcome = callProvider(single)
            if (outcome.detectedLanguage?.equals(target, ignoreCase = true) == true) {
                return@coroutineScope listOf(single)
            }
            val cleaned = outcome.text.trim()
            return@coroutineScope if (cleaned.isNotEmpty()) listOf(cleaned) else null
        }

        val joined = joinBlockLines(block)
        val outcome = callProvider(joined)
        if (outcome.detectedLanguage?.equals(target, ignoreCase = true) == true) {
            return@coroutineScope block
        }

        val split = splitBlockTranslation(outcome.text, block)
        if (split != null) {
            return@coroutineScope split
        }

        // Si el bloque perdió correspondencia exacta 1 a 1, dividir solo este tramo en sub-bloques o por línea.
        if (block.size > 3) {
            val mid = block.size / 2
            val left = translateBlockWithFallback(block.subList(0, mid), target, callProvider) ?: return@coroutineScope null
            val right = translateBlockWithFallback(block.subList(mid, block.size), target, callProvider) ?: return@coroutineScope null
            return@coroutineScope left + right
        }

        val perLine = ArrayList<String>(block.size)
        for (line in block) {
            ensureActive()
            if (line.isBlank()) {
                perLine += line
            } else {
                val singleOutcome = callProvider(line)
                if (singleOutcome.detectedLanguage?.equals(target, ignoreCase = true) == true) {
                    perLine += line
                } else {
                    val cleaned = singleOutcome.text.trim()
                    if (cleaned.isEmpty()) return@coroutineScope null
                    perLine += cleaned
                }
            }
        }
        perLine
    }

    private suspend fun translateWithApertium(lines: List<String>, source: String, target: String): List<String> {
        val modes = when (source to target) {
            "en" to "es" -> listOf("eng-spa", "en-es")
            "es" to "en" -> listOf("spa-eng", "es-en")
            "pt" to "es" -> listOf("por-spa", "pt-es")
            "es" to "pt" -> listOf("spa-por", "es-pt")
            "fr" to "es" -> listOf("fra-spa", "fr-es")
            "es" to "fr" -> listOf("spa-fra", "es-fr")
            else -> throw LyricsTranslationUnavailable("Apertium admite inglés, portugués y francés desde o hacia español.")
        }
        val input = lines.joinToString("\n") {
            "<p>" + it.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</p>"
        }
        val output = invoke(modes, input)
        return Jsoup.parseBodyFragment(output).select("p").map { it.text() }
    }

    internal companion object {
        internal const val BLOCK_MAX_LINES = 12
        internal const val BLOCK_MAX_CHARS = 1_400
        internal const val LINE_SEPARATOR = "[[[NVX_SEP]]]"
        private val SEPARATOR_REGEX = Regex("""\s*\[\[\[\s*NVX_SEP\s*]]]\s*""", RegexOption.IGNORE_CASE)

        internal fun chunkLinesForContext(
            lines: List<String>,
            maxLines: Int = BLOCK_MAX_LINES,
            maxChars: Int = BLOCK_MAX_CHARS
        ): List<List<String>> {
            if (lines.isEmpty()) return emptyList()
            val chunks = mutableListOf<List<String>>()
            var current = mutableListOf<String>()
            var currentChars = 0

            for (line in lines) {
                val addedChars = line.length + LINE_SEPARATOR.length + 2
                if (current.isNotEmpty() && (current.size >= maxLines || currentChars + addedChars > maxChars)) {
                    chunks += current
                    current = mutableListOf()
                    currentChars = 0
                }
                current += line
                currentChars += addedChars
            }
            if (current.isNotEmpty()) chunks += current
            return chunks
        }

        internal fun joinBlockLines(block: List<String>): String =
            block.joinToString("\n$LINE_SEPARATOR\n")

        internal fun splitBlockTranslation(translatedBlock: String, originalBlock: List<String>): List<String>? {
            if (originalBlock.isEmpty()) return emptyList()
            val parts = SEPARATOR_REGEX.split(translatedBlock.trim())
            if (parts.size != originalBlock.size) return null
            val cleaned = parts.mapIndexed { idx, part ->
                val trimmed = part.replace(Regex("""\s*\R\s*"""), " ").trim()
                if (originalBlock[idx].isNotBlank() && trimmed.isBlank()) return null
                trimmed
            }
            return cleaned
        }

        internal fun parseGoogleTranslateJson(rawBody: String): BlockTranslationOutcome? {
            val root = runCatching { JSONArray(rawBody) }.getOrNull() ?: return null
            val sentences = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                val segment = sentences.optJSONArray(i) ?: continue
                val piece = segment.optString(0, "")
                if (piece.isNotEmpty()) sb.append(piece)
            }
            val text = sb.toString()
            if (text.isBlank()) return null
            val detected = root.optString(2, "").trim().takeIf { it.isNotEmpty() && it != "null" }
            return BlockTranslationOutcome(text = text, detectedLanguage = detected)
        }

        internal fun parseLingvaJson(rawBody: String): String? {
            val root = runCatching { JSONObject(rawBody) }.getOrNull() ?: return null
            return root.optString("translation", "").takeIf { it.isNotBlank() }
        }

        private fun buildMemoryCacheKey(lines: List<String>, source: String, target: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(source.toByteArray(Charsets.UTF_8))
            digest.update(':'.code.toByte())
            digest.update(target.toByteArray(Charsets.UTF_8))
            for (line in lines) {
                digest.update('\n'.code.toByte())
                digest.update(line.toByteArray(Charsets.UTF_8))
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

private const val CHROME_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private val translationHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
}

private val LINGVA_HOSTS = listOf(
    "https://lingva.ml",
    "https://lingva.nirn.quest"
)

private suspend fun Call.awaitResponseText(): Pair<Int, String> =
    suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val code = res.code
                    val body = try {
                        res.body?.string().orEmpty()
                    } catch (e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                        return
                    }
                    if (cont.isActive) cont.resume(code to body)
                }
            }
        })
    }

private suspend fun fetchGoogleTranslate(text: String, source: String, target: String): BlockTranslationOutcome {
    val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
        .addQueryParameter("client", "gtx")
        .addQueryParameter("sl", source.ifBlank { "auto" })
        .addQueryParameter("tl", target)
        .addQueryParameter("dt", "t")
        .addQueryParameter("q", text)
        .build()

    val (code, body) = translationHttpClient.newCall(
        Request.Builder()
            .url(url)
            .header("User-Agent", CHROME_USER_AGENT)
            .header("Accept", "application/json")
            .build()
    ).awaitResponseText()

    if (code !in 200..299) {
        throw IOException("Google Translate HTTP $code")
    }
    return DesktopLyricsTranslation.parseGoogleTranslateJson(body)
        ?: throw IOException("Respuesta inválida de Google Translate")
}

private suspend fun fetchLingvaTranslate(text: String, source: String, target: String): String {
    var lastError: Exception? = null
    val sl = source.ifBlank { "auto" }
    for (host in LINGVA_HOSTS) {
        try {
            val url = "$host/api/v1".toHttpUrl().newBuilder()
                .addPathSegment(sl)
                .addPathSegment(target)
                .addPathSegment(text)
                .build()
            val (code, body) = translationHttpClient.newCall(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", CHROME_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
            ).awaitResponseText()
            if (code in 200..299) {
                val parsed = DesktopLyricsTranslation.parseLingvaJson(body)
                if (parsed != null) return parsed
            } else {
                lastError = IOException("Lingva ($host) HTTP $code")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e
        }
    }
    throw lastError ?: IOException("Lingva Translate no disponible")
}

internal fun resolveBundledApertiumRoot(resourcesDir: String?, launcherPath: String?, javaHome: String?): File? {
    fun absoluteFile(path: String?): File? = path?.takeIf(String::isNotBlank)?.let(::File)?.takeIf(File::isAbsolute)

    val resources = absoluteFile(resourcesDir)
    val launcher = absoluteFile(launcherPath)
    val runtime = absoluteFile(javaHome)?.takeIf { it.name.equals("runtime", ignoreCase = true) }
    val candidates = listOfNotNull(
        resources,
        launcher?.parentFile?.resolve("app/resources"),
        runtime?.parentFile?.resolve("app/resources"),
        resources?.resolve("windows-x64")
    )
    return candidates.asSequence().map { it.resolve("apertium") }
        .firstOrNull { it.resolve("bin/apertium-transfer.exe").isFile }
}

private suspend fun runApertium(modes: List<String>, input: String): String {
    val bundled = if (windows && System.getenv("NUVOX_APERTIUM_HOME").isNullOrBlank()) {
        resolveBundledApertiumRoot(
            System.getProperty("compose.application.resources.dir"),
            System.getProperty("jpackage.app-path"),
            System.getProperty("java.home")
        )?.let(::DesktopBundledApertium)
    } else null
    bundled?.let { engine ->
        val mode = modes.firstOrNull(engine::hasMode)
        if (mode != null) return engine.translate(mode, input)
    }

    val command = apertiumCommand()
    val installed = try {
        callApertium(command, listOf("-l"), "")
    } catch (_: IOException) {
        null
    }
    if (installed == null) {
        val message = when {
            bundled != null -> "El Apertium incluido en Nuvox no tiene el par de idiomas ${modes.first()}. Instalá ese par en WSL o en Apertium portátil."
            command.directory != null -> "No se pudo abrir Apertium portátil. Revisá la instalación y Git Bash."
            windows -> "Configurá Apertium portátil o instalalo en WSL para traducir sin conexión."
            else -> "Instalá Apertium para traducir sin conexión."
        }
        throw LyricsTranslationUnavailable(message)
    }
    val available = installed.lineSequence().map(String::trim).toSet()
    val mode = modes.firstOrNull { it in available }
        ?: throw LyricsTranslationUnavailable("Instalá el par de idiomas de Apertium (${modes.first()}).")
    val arguments = listOf("-u", "-f", "html", mode)
    val result = if (command.directory == null) callApertium(command, arguments, input)
        else translatePortable(command, arguments, input)
    return result?.takeIf(String::isNotBlank)
        ?: throw LyricsTranslationUnavailable("Apertium no pudo traducir la letra. Revisá la instalación del par.")
}

private data class ApertiumCommand(val prefix: List<String>, val directory: File? = null)

private fun apertiumCommand(): ApertiumCommand {
    if (!windows) return ApertiumCommand(listOf("apertium"))
    val home = System.getenv("NUVOX_APERTIUM_HOME")?.takeIf(String::isNotBlank)
        ?: return ApertiumCommand(listOf("wsl.exe", "--exec", "apertium"))
    val root = File(home)
    if (!root.isAbsolute || !File(root, "bin/apertium").isFile || !File(root, "share/apertium/modes").isDirectory) {
        throw LyricsTranslationUnavailable("NUVOX_APERTIUM_HOME tiene que apuntar a la carpeta de Apertium portátil.")
    }
    val configuredBash = System.getenv("NUVOX_APERTIUM_BASH")?.takeIf(String::isNotBlank)
    val candidates = if (configuredBash != null) listOf(File(configuredBash)) else listOfNotNull(
        System.getenv("ProgramFiles")?.let { File(it, "Git/bin/bash.exe") },
        System.getenv("LOCALAPPDATA")?.let { File(it, "Programs/Git/bin/bash.exe") }
    )
    val bash = candidates.firstOrNull { it.isAbsolute && it.isFile }
        ?: throw LyricsTranslationUnavailable("Instalá Git for Windows o indicá la ruta de Git Bash en NUVOX_APERTIUM_BASH.")
    val script = "export PATH=./bin:\$PATH APERTIUM_PATH=./bin APERTIUM_TRANSFUSE=no LC_ALL=C LANG=C; " +
        "exec bash -o pipefail ./bin/apertium -d ./share/apertium \"\$@\""
    return ApertiumCommand(listOf(bash.path, "--noprofile", "--norc", "-c", script, "apertium"), root)
}

private suspend fun translatePortable(command: ApertiumCommand, arguments: List<String>, input: String): String? {
    // The Windows HTML formatter requires filenames for this portable build.
    val scratch = Files.createTempDirectory("nuvox-apertium-").toFile()
    val original = File(scratch, "input.html")
    val translated = File(scratch, "output.html")
    return try {
        original.writeText(input)
        val paths = listOf(original, translated).map { it.absolutePath.replace('\\', '/') }
        callApertium(command, arguments + paths, "") ?: return null
        if (translated.isFile && translated.length() in 1..MAX_APERTIUM_OUTPUT.toLong()) translated.readText()
        else null
    } finally {
        original.delete()
        translated.delete()
        scratch.delete()
    }
}

internal const val MAX_APERTIUM_OUTPUT = 256 * 1024

private suspend fun callApertium(command: ApertiumCommand, arguments: List<String>, input: String): String? =
    withTimeoutOrNull(25_000) {
        coroutineScope {
            val builder = ProcessBuilder(command.prefix + arguments).directory(command.directory)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
            if (command.directory != null) builder.environment().remove("BASH_ENV")
            val process = builder.start()
            try {
                val writer = async(Dispatchers.IO) {
                    process.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(input) }
                }
                val reader = async(Dispatchers.IO) {
                    process.inputStream.use { it.readNBytes(MAX_APERTIUM_OUTPUT + 1) }
                }
                // Read before waiting so an unexpected volume of output cannot fill the pipe.
                val bytes = reader.await()
                if (bytes.size > MAX_APERTIUM_OUTPUT) return@coroutineScope null
                if (runInterruptible(Dispatchers.IO) { process.waitFor() } != 0) return@coroutineScope null
                writer.await()
                bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
            } finally {
                if (process.isAlive) {
                    process.descendants().use { descendants -> descendants.forEach { it.destroyForcibly() } }
                    process.destroyForcibly()
                }
            }
        }
    }

internal fun desktopLyricsCacheDirectory(): File {
    val root = System.getenv("LOCALAPPDATA") ?: File(System.getProperty("user.home"), ".cache").path
    return File(root, "Nuvox/lyrics-translations")
}

internal val desktopLyricsTranslator by lazy {
    LyricsTranslator(DesktopLyricsTranslation(), LyricsTranslationCache(desktopLyricsCacheDirectory()))
}
