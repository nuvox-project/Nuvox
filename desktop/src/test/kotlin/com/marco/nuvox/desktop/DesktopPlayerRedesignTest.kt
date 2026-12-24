package com.marco.nuvox.desktop

import com.marco.nuvoxtube.TubeVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPlayerRedesignTest {
    @Test
    fun parseDescriptionTimestampsExtractsMmSsAndHhMmSs() {
        val text = """
            Capítulos:
            00:00 Intro
            00:45 Primer tema
            01:34 Solo de guitarra
            1:02:15 Cierre en vivo
            Ignorar inválido 12:75 o 99:99
        """.trimIndent()
        val parsed = parseDescriptionTimestamps(text)
        assertEquals(listOf("00:00", "00:45", "01:34", "1:02:15"), parsed.map { it.label })
        assertEquals(listOf(0L, 45_000L, 94_000L, 3_735_000L), parsed.map { it.positionMs })
    }

    @Test
    fun parseClickableUrlsDetectsHttpHttpsAndWwwWithPunctuationTrimming() {
        val text = """
            Web oficial: www.nuvox.app/descargas.
            Repo (https://github.com/nuvox-project/Nuvox), docs http://example.org/guia?ref=1!
            Wiki: https://en.wikipedia.org/wiki/Kotlin_(programming_language).
            YouTube: https://youtu.be/dQw4w9WgXcQ y https://www.youtube.com/watch?v=abcDEF12345&t=30s
        """.trimIndent()
        val links = parseClickableUrls(text)
        assertEquals(
            listOf(
                "https://www.nuvox.app/descargas",
                "https://github.com/nuvox-project/Nuvox",
                "http://example.org/guia?ref=1",
                "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
                "https://youtu.be/dQw4w9WgXcQ",
                "https://www.youtube.com/watch?v=abcDEF12345&t=30s"
            ),
            links.map { it.url }
        )
        assertEquals(
            listOf(null, null, null, null, "dQw4w9WgXcQ", "abcDEF12345"),
            links.map { it.youtubeVideoId }
        )
    }

    @Test
    fun parseTubeRichTextTokensCombinesLinksAndTimestampsWithoutOverlap() {
        val comment = "En 01:34 explica lo de https://example.com:8080/live/12:34 y en 1:12:05 muestra www.kotlinlang.org!"
        val tokens = parseTubeRichTextTokens(comment)
        assertEquals(4, tokens.size)

        val t0 = tokens[0] as TubeTextToken.Timestamp
        assertEquals("01:34", t0.displayText)
        assertEquals(94_000L, t0.positionMs)

        val t1 = tokens[1] as TubeTextToken.Link
        assertEquals("https://example.com:8080/live/12:34", t1.url)

        val t2 = tokens[2] as TubeTextToken.Timestamp
        assertEquals("1:12:05", t2.displayText)
        assertEquals(4_325_000L, t2.positionMs)

        val t3 = tokens[3] as TubeTextToken.Link
        assertEquals("www.kotlinlang.org", t3.displayText)
        assertEquals("https://www.kotlinlang.org", t3.url)
    }

    @Test
    fun normalizeClickableUrlRejectsUnsafeOrInvalidValues() {
        assertEquals("https://www.example.com", normalizeClickableUrl("www.example.com"))
        assertNull(normalizeClickableUrl("javascript:alert(1)"))
        assertNull(normalizeClickableUrl("file:///C:/Windows/win.ini"))
        assertNull(normalizeClickableUrl("www."))
        assertNull(normalizeClickableUrl("   "))
    }

    @Test
    fun effectiveTubeDurationMsUsesReportedDurationAndMetadataFallback() {
        val videoWithSeconds = TubeVideo(
            id = "abc12345678",
            title = "Demo",
            channel = "Canal",
            thumbnail = "",
            durationSeconds = 225
        )
        val videoWithTextOnly = TubeVideo(
            id = "def12345678",
            title = "Demo 2",
            channel = "Canal",
            thumbnail = "",
            durationText = "1:02:15"
        )
        val liveVideo = TubeVideo(
            id = "liv12345678",
            title = "En vivo",
            channel = "Canal",
            thumbnail = "",
            durationText = "EN VIVO",
            isLive = true
        )

        assertEquals(225_000L, tubeMetadataDurationMs(videoWithSeconds))
        assertEquals(3_735_000L, tubeMetadataDurationMs(videoWithTextOnly))
        assertEquals(0L, tubeMetadataDurationMs(liveVideo))

        // While loading (reported = 0), falls back to metadata duration
        assertEquals(225_000L, effectiveTubeDurationMs(0L, 225_000L, isLive = false))
        // Once libmpv reports duration, prefers libmpv duration
        assertEquals(226_400L, effectiveTubeDurationMs(226_400L, 225_000L, isLive = false))
        // Live streams always report 0
        assertEquals(0L, effectiveTubeDurationMs(226_400L, 225_000L, isLive = true))
    }

    @Test
    fun commentAuthorInitialSkipsLeadingAtSign() {
        assertEquals("M", commentAuthorInitial("@marco"))
        assertEquals("N", commentAuthorInitial("  @NuvoxFan "))
        assertEquals("U", commentAuthorInitial("@_user42"))
        assertEquals("?", commentAuthorInitial("@@@"))
        assertEquals("?", commentAuthorInitial(""))
    }

    @Test
    fun normalizeAvatarUrlFixesProtocolRelativeUrls() {
        assertEquals(
            "https://yt3.ggpht.com/avatar.jpg",
            normalizeAvatarUrl("//yt3.ggpht.com/avatar.jpg")
        )
        assertEquals(
            "https://example.com/a.png",
            normalizeAvatarUrl("  https://example.com/a.png ")
        )
    }

    @Test
    fun fallbackTubeHeightsStepsDownCleanly() {
        assertEquals(listOf(720, 480, 360), fallbackTubeHeights(1080))
        assertEquals(listOf(720, 480, 360), fallbackTubeHeights(0))
        assertEquals(listOf(480, 360), fallbackTubeHeights(720))
        assertEquals(listOf(360), fallbackTubeHeights(480))
    }

    @Test
    fun friendlyTubePlaybackErrorReplacesRawLibmpvErrors() {
        val friendly = friendlyTubePlaybackError("Error de libmpv: loading failed.")
        assertTrue(friendly.isNotBlank())
        assertFalse(friendly.contains("libmpv", ignoreCase = true))
        assertFalse(friendly.contains("loading failed", ignoreCase = true))
    }
}
