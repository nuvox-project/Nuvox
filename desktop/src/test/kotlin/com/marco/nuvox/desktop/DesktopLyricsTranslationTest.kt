package com.marco.nuvox.desktop

import com.marco.nuvox.player.LyricLine
import com.marco.nuvox.player.LyricsDisplayMode
import com.marco.nuvox.player.LyricsResult
import com.marco.nuvox.player.LyricsTranslationCache
import com.marco.nuvox.player.LyricsTranslationResult
import com.marco.nuvox.player.LyricsTranslationUnavailable
import com.marco.nuvox.player.LyricsTranslator
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopLyricsTranslationTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun findsBundledApertiumNextToTheInstalledLauncher() {
        val install = temp.newFolder("Programs", "Nuvox")
        val launcher = File(install, "Nuvox.exe").apply { writeText("fixture") }
        val runtime = File(install, "runtime").apply { mkdir() }
        val bundled = createBundledEngine(File(install, "app/resources"))
        val incomplete = temp.newFolder("wrong-resources")
        File(incomplete, "apertium").mkdir()

        assertEquals(bundled, resolveBundledApertiumRoot(incomplete.path, launcher.path, null))
        assertEquals(bundled, resolveBundledApertiumRoot("\$APPDIR\\resources", null, runtime.path))
    }

    @Test
    fun usesConfiguredComposeResourcesInDevelopmentAndIgnoresEmptyDirectories() {
        val resources = temp.newFolder("preparedResources")
        val bundled = createBundledEngine(resources)
        assertEquals(bundled, resolveBundledApertiumRoot(resources.path, null, null))
        assertNull(resolveBundledApertiumRoot(temp.newFolder("empty").path, null, null))
        val staging = temp.newFolder("staging")
        val staged = createBundledEngine(File(staging, "windows-x64"))
        assertEquals(staged, resolveBundledApertiumRoot(staging.path, null, null))
    }

    private fun createBundledEngine(resources: File): File {
        val engine = File(resources, "apertium")
        File(engine, "bin").mkdirs()
        File(engine, "bin/apertium-transfer.exe").writeText("fixture")
        return engine
    }

    @Test
    fun detectsTheSourceLanguageLocally() = runBlocking {
        val engine = DesktopLyricsTranslation()
        assertEquals("en", engine.detectLanguage("The window is closed, but we can still hear the people in the street."))
        assertEquals("es", engine.detectLanguage("La ventana está cerrada, pero todavía podemos escuchar a la gente en la calle."))
    }

    @Test
    fun escapesInputAndDecodesOutputWithoutLosingParagraphs() = runBlocking {
        val engine = DesktopLyricsTranslation { modes, input ->
            assertEquals(listOf("eng-spa", "en-es"), modes)
            assertEquals("<p>Dawn &amp; &lt;light&gt;</p>\n<p>Walk home</p>", input)
            "<p>Alba &amp; luz</p>\n<p>Volvé a casa</p>"
        }
        assertEquals(listOf("Alba & luz", "Volvé a casa"),
            engine.translateLines(listOf("Dawn & <light>", "Walk home"), "en", "es"))
    }

    @Test
    fun rejectsUnsupportedPairsWithoutStartingTheEngine() = runBlocking {
        val engine = DesktopLyricsTranslation { _, _ -> error("Unexpected external process") }
        try {
            engine.translateLines(listOf("Bonjour"), "fr", "en")
            fail("Expected an unsupported pair")
        } catch (expected: LyricsTranslationUnavailable) {
            assertTrue(expected.message.orEmpty().contains("Apertium"))
        }
    }

    @Test
    fun translatesThroughThePortableWindowsEngine() = runBlocking {
        assumeTrue(java.lang.Boolean.getBoolean("nuvox.test.nativeApertium"))
        assertTrue(System.getProperty("os.name").startsWith("Windows"))
        assertFalse(System.getenv("NUVOX_APERTIUM_HOME").isNullOrBlank())
        val engine = DesktopLyricsTranslation()
        val spanish = engine.translateLines(listOf("Good morning", "My house is small."), "en", "es")
        assertEquals(2, spanish.size)
        assertTrue(spanish[0].contains("Buenos días"))
        assertTrue(spanish[1].contains("pequeña"))
        val english = engine.translateLines(listOf("Mi casa es pequeña."), "es", "en")
        assertEquals(1, english.size)
        assertTrue(english.single().contains("small"))
    }

    @Test
    fun usesTheBundledWindowsEngineInBothDirections() = runBlocking {
        val root = System.getProperty("nuvox.test.bundledApertium").orEmpty()
        assumeTrue(root.isNotBlank())
        assertTrue(System.getProperty("os.name").startsWith("Windows"))
        val bundled = DesktopBundledApertium(File(root))
        assertTrue(bundled.hasMode("eng-spa"))
        assertTrue(bundled.hasMode("spa-eng"))
        assertFalse(bundled.hasMode("por-spa"))
        val engine = DesktopLyricsTranslation { modes, input ->
            bundled.translate(modes.first(), input)
        }
        val original = listOf("Good morning & goodbye", "My house is small.")
        val spanish = engine.translateLines(original, "en", "es")
        assertEquals(2, spanish.size)
        assertTrue(spanish[0], spanish[0].contains("Buenos días"))
        assertTrue(spanish[0], spanish[0].contains("&"))
        assertTrue(spanish[1], spanish[1].contains("pequeña"))
        assertTrue("Mi casa es pequeña", engine.translateLines(listOf("Mi casa es pequeña."), "es", "en")
            .single().contains("small"))
    }

    @Test
    fun parsesGoogleTranslateJsonAndMapsBlocksOneToOneWithSubBlockFallback() = runBlocking {
        val rawGoogle = """
            [[["Quédate a mi lado\n","Stay right next to me\n",null,null,3],["[[[NVX_SEP]]]\n","[[[NVX_SEP]]]\n",null,null,3],["Oh nena no te vayas","Oh baby don't you leave",null,null,3]],null,"en"]
        """.trimIndent()
        val parsed = DesktopLyricsTranslation.parseGoogleTranslateJson(rawGoogle)
        assertNotNull(parsed)
        assertEquals("en", parsed!!.detectedLanguage)
        val mapped = DesktopLyricsTranslation.splitBlockTranslation(
            parsed.text,
            listOf("Stay right next to me", "Oh baby don't you leave")
        )
        assertEquals(listOf("Quédate a mi lado", "Oh nena no te vayas"), mapped)

        // Si un bloque pierde correspondencia exacta de separadores, cae a sub-bloques / línea solo para ese tramo
        var calls = 0
        val engine = DesktopLyricsTranslation(
            googleTranslate = { text, _, _ ->
                calls++
                if (text.contains(DesktopLyricsTranslation.LINE_SEPARATOR)) {
                    // Simula respuesta rota sin separadores en el bloque completo
                    BlockTranslationOutcome("Texto unido sin separadores", "en")
                } else {
                    BlockTranslationOutcome("ES:$text", "en")
                }
            },
            lingvaTranslate = { _, _, _ -> error("No debería invocar Lingva si el sub-bloque resolvió") },
            invoke = { _, _ -> error("No debería invocar Apertium") }
        )
        val result = engine.translateLines(listOf("Line one", "Line two", "Line three"), "en", "es")
        assertEquals(listOf("ES:Line one", "ES:Line two", "ES:Line three"), result)
        assertTrue(calls >= 4)
    }

    @Test
    fun cascadesFromGoogleToLingvaToApertiumAndCachesInMemory() = runBlocking {
        var googleCalls = 0
        var lingvaCalls = 0
        val googleToLingva = DesktopLyricsTranslation(
            googleTranslate = { _, _, _ ->
                googleCalls++
                throw IOException("HTTP 429")
            },
            lingvaTranslate = { text, _, _ ->
                lingvaCalls++
                text.replace("Next to me", "Junto a mí").replace("Baby", "Nena")
            },
            invoke = { _, _ -> error("No debe caer a Apertium si Lingva respondió") }
        )

        val first = googleToLingva.translateLines(listOf("Next to me", "Baby"), "en", "es")
        assertEquals(listOf("Junto a mí", "Nena"), first)
        assertEquals(1, googleCalls)
        assertEquals(1, lingvaCalls)

        // Segunda llamada idéntica sale directo de caché en memoria sin volver a pegar a la red
        val second = googleToLingva.translateLines(listOf("Next to me", "Baby"), "en", "es")
        assertEquals(first, second)
        assertEquals(1, googleCalls)
        assertEquals(1, lingvaCalls)

        // Si fallan Google y Lingva, cae limpiamente al proveedor local Apertium
        var apertiumCalled = false
        val fullFallback = DesktopLyricsTranslation(
            googleTranslate = { _, _, _ -> throw IOException("timeout") },
            lingvaTranslate = { _, _, _ -> throw IOException("403") },
            invoke = { _, _ ->
                apertiumCalled = true
                "<p>Hola mundo</p>"
            }
        )
        assertEquals(listOf("Hola mundo"), fullFallback.translateLines(listOf("Hello world"), "en", "es"))
        assertTrue(apertiumCalled)
    }

    @Test
    fun preservesOriginalSpanishLinesWhenSourceMatchesTarget() = runBlocking {
        var providerCalled = false
        val engine = DesktopLyricsTranslation(
            googleTranslate = { _, _, _ ->
                providerCalled = true
                BlockTranslationOutcome("no debe ejecutarse", "es")
            },
            lingvaTranslate = { _, _, _ ->
                providerCalled = true
                "no debe ejecutarse"
            },
            invoke = { _, _ ->
                providerCalled = true
                ""
            }
        )

        val spanishLines = listOf(
            "La ventana está cerrada en esta noche",
            "Pero todavía podemos escuchar la canción en la calle"
        )
        assertEquals(spanishLines, engine.translateLines(spanishLines, "es", "es"))
        assertFalse(providerCalled)

        // Integrado con LyricsTranslator: si detecta español hacia español, devuelve Ready sin alterar líneas
        val translator = LyricsTranslator(engine, LyricsTranslationCache(temp.newFolder("trans-cache")))
        val synced = LyricsResult.Synced(
            listOf(
                LyricLine(1_000L, spanishLines[0]),
                LyricLine(4_000L, spanishLines[1])
            )
        )
        val res = translator.translate(synced, source = null, target = "es")
        assertTrue(res is LyricsTranslationResult.Ready)
        val ready = (res as LyricsTranslationResult.Ready).translation
        assertEquals(spanishLines[0], ready.displayLine(spanishLines[0], 0, LyricsDisplayMode.TRANSLATED))
        assertEquals(spanishLines[1], ready.displayLine(spanishLines[1], 1, LyricsDisplayMode.BILINGUAL))
        assertFalse(providerCalled)
    }
}
