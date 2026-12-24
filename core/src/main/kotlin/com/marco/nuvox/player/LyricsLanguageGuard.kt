package com.marco.nuvox.player

import java.util.Locale

/**
 * Evita emparejar letras en otro idioma o alfabeto (ej. canciones homónimas en inglés,
 * portugués o traducciones chinas de KuGou cuando suena un tema en español).
 */
internal object LyricsLanguageGuard {

    private val NON_LATIN_SCRIPT_REGEX = Regex(
        """[\p{IsHan}\p{IsHiragana}\p{IsKatakana}\p{IsHangul}\p{IsCyrillic}\p{IsArabic}\p{IsThai}\p{IsHebrew}]"""
    )
    private val CJK_CHAR_REGEX = Regex("""[\p{IsHan}\p{IsHiragana}\p{IsKatakana}\p{IsHangul}]""")
    private val WORD_TOKEN_REGEX = Regex("""[\p{L}']+""")
    private val SPANISH_CHAR_SIGNAL = Regex("""[ñÑ¿¡áéíóúÁÉÍÓÚüÜ]""")
    private val PORTUGUESE_EXCLUSIVE_CHAR = Regex("""[ãõçÃÕÇêâôÊÂÔ]""")

    private val SPANISH_METADATA_HINTS = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "del", "con", "sin",
        "por", "para", "como", "cuando", "donde", "quien", "porque", "pero", "mas",
        "amor", "corazon", "noche", "vida", "beso", "besitos", "jardin", "enanitos",
        "ojos", "sola", "loco", "loca", "fuego", "calle", "barrio", "cumbia", "turreo",
        "rkt", "guaracha", "sesion", "cancion", "oficial", "vivo", "acustico", "letra",
        "bailar", "baila", "volver", "quiero", "tengo", "estoy", "estas", "eres", "soy",
        "mio", "mia", "tuyo", "tuya", "nosotros", "siempre", "nunca", "todo", "nada"
    )

    private val ENGLISH_METADATA_HINTS = setOf(
        "the", "and", "with", "without", "love", "heart", "night", "life", "dream",
        "world", "girl", "boy", "baby", "time", "forever", "never", "always", "you",
        "your", "my", "me", "we", "our", "feat", "live", "from", "into", "back", "down"
    )

    private val SPANISH_STOPWORDS = setOf(
        "que", "qué", "de", "no", "la", "el", "en", "y", "los", "se", "del", "las",
        "un", "por", "con", "una", "su", "para", "es", "al", "lo", "como", "más", "mas",
        "pero", "sus", "le", "ya", "este", "sí", "si", "porque", "esta", "está", "estás",
        "estas", "entre", "cuando", "muy", "sin", "sobre", "también", "tambien", "me",
        "hasta", "hay", "donde", "dónde", "quien", "desde", "todo", "nos", "todos",
        "uno", "les", "ni", "contra", "otros", "ese", "eso", "ella", "ellas", "ellos",
        "esto", "mí", "mi", "mis", "antes", "yo", "otro", "otra", "él", "tanto", "esa",
        "mucho", "nada", "poco", "algo", "nosotros", "tú", "tu", "tus", "te", "ti",
        "quiero", "tengo", "soy", "eres", "voy", "vas", "fue", "era", "son", "aquí", "aqui"
    )

    private val ENGLISH_STOPWORDS = setOf(
        "the", "and", "you", "that", "was", "for", "are", "with", "his", "they", "this",
        "have", "from", "one", "had", "but", "not", "what", "all", "were", "we", "when",
        "your", "can", "said", "there", "each", "which", "she", "how", "their", "will",
        "other", "about", "out", "many", "then", "them", "these", "some", "her", "would",
        "make", "like", "him", "into", "time", "has", "look", "more", "could", "people",
        "than", "been", "who", "its", "now", "find", "down", "did", "get", "come", "made",
        "know", "just", "don't", "dont", "i'm", "im", "can't", "cant", "won't", "you're",
        "it's", "never", "yeah", "baby", "wanna", "gonna", "gotta", "cause", "through"
    )

    private val PORTUGUESE_EXCLUSIVE_WORDS = setOf(
        "não", "nao", "você", "voce", "vocês", "meu", "minha", "teu", "tua", "nós",
        "são", "então", "também", "tudo", "agora", "muito", "pra", "pro", "isso",
        "aqui", "olhar", "coração", "saudade", "assim", "ainda", "onde", "fazer"
    )

    fun hasNonLatinScript(text: String): Boolean = NON_LATIN_SCRIPT_REGEX.containsMatchIn(text)

    /**
     * Limpia líneas de traducción CJK en archivos LRC bilingües (frecuentes en KuGou)
     * cuando la canción pedida está en alfabeto latino. Si casi todas las líneas son CJK,
     * devuelve lista vacía para descartar el candidato.
     */
    fun sanitizeSyncedLines(
        lines: List<LyricLine>,
        expectedTitle: String,
        expectedArtist: String
    ): List<LyricLine> {
        if (lines.isEmpty()) return emptyList()
        val metadataUsesNonLatin = hasNonLatinScript(expectedTitle) || hasNonLatinScript(expectedArtist)
        if (metadataUsesNonLatin) return lines

        val filtered = lines.filterNot { line ->
            val trimmed = line.text.trim()
            trimmed.isNotEmpty() && isPredominantlyCjkOrNonLatin(trimmed)
        }
        // Si tras quitar líneas no latinas nos quedamos sin letra real (< 3 versos con texto), era otro idioma
        val nonBlankCount = filtered.count { it.text.isNotBlank() }
        return if (nonBlankCount >= minOf(3, lines.count { it.text.isNotBlank() })) filtered else emptyList()
    }

    /**
     * Verifica que el idioma del texto de la letra sea coherente con el título/artista.
     * Si [strictFallback] es true (búsqueda relajada o sin coincidencia exacta de artista),
     * aplica un umbral más estricto contra inglés/portugués cuando el tema es en español.
     */
    fun isLyricsLanguageCompatible(
        lyricsText: String,
        expectedTitle: String,
        expectedArtist: String,
        strictFallback: Boolean
    ): Boolean {
        val sample = lyricsText.trim()
        if (sample.isEmpty()) return false

        val metadataHasNonLatin = hasNonLatinScript(expectedTitle) || hasNonLatinScript(expectedArtist)
        if (!metadataHasNonLatin && isPredominantlyCjkOrNonLatin(sample)) {
            return false
        }

        val metadataExpectsSpanish = expectsSpanishLyrics(expectedTitle, expectedArtist)
        if (!metadataExpectsSpanish) return true

        val tokens = WORD_TOKEN_REGEX.findAll(sample.lowercase(Locale.ROOT))
            .map { it.value }
            .toList()
        if (tokens.size < 12) return true

        var esHits = 0
        var enHits = 0
        var ptExclusiveHits = 0

        for (tok in tokens) {
            if (tok in SPANISH_STOPWORDS) esHits++
            if (tok in ENGLISH_STOPWORDS) enHits++
            if (tok in PORTUGUESE_EXCLUSIVE_WORDS) ptExclusiveHits++
        }

        // Si el título/artista es claramente en español pero la letra es abrumadoramente en inglés
        if (enHits >= 8 && enHits > esHits * 2 + 3) {
            return false
        }
        if (strictFallback && enHits >= 5 && enHits > esHits + 2) {
            return false
        }

        // Evita confundir canciones homónimas en portugués cuando el título es en español
        val hasPtChars = PORTUGUESE_EXCLUSIVE_CHAR.containsMatchIn(sample) &&
            !PORTUGUESE_EXCLUSIVE_CHAR.containsMatchIn("$expectedTitle $expectedArtist")
        if ((hasPtChars || strictFallback) && ptExclusiveHits >= 4 && ptExclusiveHits * 2 > esHits) {
            return false
        }

        return true
    }

    fun isResultLanguageCompatible(
        result: LyricsResult,
        expectedTitle: String,
        expectedArtist: String,
        strictFallback: Boolean
    ): LyricsResult? {
        return when (result) {
            is LyricsResult.Synced -> {
                val cleanedLines = sanitizeSyncedLines(result.lines, expectedTitle, expectedArtist)
                if (cleanedLines.isEmpty()) return null
                val joined = cleanedLines.joinToString("\n") { it.text }
                if (!isLyricsLanguageCompatible(joined, expectedTitle, expectedArtist, strictFallback)) {
                    null
                } else {
                    result.copy(lines = cleanedLines)
                }
            }
            is LyricsResult.PlainOnly -> {
                if (!isLyricsLanguageCompatible(result.text, expectedTitle, expectedArtist, strictFallback)) {
                    null
                } else {
                    result
                }
            }
            else -> result
        }
    }

    internal fun expectsSpanishLyrics(title: String, artist: String): Boolean {
        val combined = "$title $artist"
        if (PORTUGUESE_EXCLUSIVE_CHAR.containsMatchIn(combined)) return false
        val tokens = WORD_TOKEN_REGEX.findAll(combined.lowercase(Locale.ROOT)).map { it.value }.toList()
        val enMetaHits = tokens.count { it in ENGLISH_METADATA_HINTS }
        val esMetaHits = tokens.count { it in SPANISH_METADATA_HINTS }
        if (SPANISH_CHAR_SIGNAL.containsMatchIn(combined) && enMetaHits == 0) return true
        return esMetaHits > 0 && esMetaHits >= enMetaHits
    }

    private fun isPredominantlyCjkOrNonLatin(text: String): Boolean {
        var letters = 0
        var nonLatin = 0
        var cjk = 0
        for (ch in text) {
            if (ch.isLetter()) {
                letters++
                val s = ch.toString()
                if (CJK_CHAR_REGEX.matches(s)) cjk++
                if (NON_LATIN_SCRIPT_REGEX.matches(s)) nonLatin++
            }
        }
        if (letters == 0) return false
        return cjk >= 2 && (cjk.toDouble() / letters.toDouble() >= 0.15) ||
            (nonLatin.toDouble() / letters.toDouble() >= 0.25)
    }
}
