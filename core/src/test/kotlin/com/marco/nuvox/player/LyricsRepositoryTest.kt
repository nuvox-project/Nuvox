package com.marco.nuvox.player

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class LyricsRepositoryTest {
    @Test fun rejectsWrongArtistDurationAndEditionBeforeChoosingSyncedLyrics() {
        fun track(title: String, artist: String, duration: Int, lyrics: String) = JSONObject()
            .put("trackName", title).put("artistName", artist).put("duration", duration)
            .put("syncedLyrics", "[00:02.00]$lyrics")
        val candidates = JSONArray().put(track("Tema", "Otro", 200, "otro artista"))
            .put(track("Tema", "Artista", 225, "duración distinta"))
            .put(track("Tema (Remix)", "Artista", 200, "remix"))
            .put(track("Tema", "Artista", 200, "correcta"))
        assertEquals(LyricsResult.Synced(listOf(LyricLine(2_000, "correcta"))),
            LyricsRepository.chooseCandidate(candidates, "Tema [Official Video]", "Artista - Topic", duration = 200))
        assertEquals(LyricsResult.NotFound,
            LyricsRepository.chooseCandidate(candidates, "Tema (En vivo)", "Artista", duration = 200))
    }

    @Test fun appliesLrcOffsetMultipleTimestampsAndSeekBoundaries() {
        val lrc = "[offset:+250]\n[0:02.25][00:03.5]Coro\n[00:01]Verso [00:22] en el texto"
        val lines = LyricsRepository.parseLrc(lrc)
        assertEquals(listOf(750L, 2_000L, 3_250L), lines.map { it.timeMs })
        assertEquals("Verso [00:22] en el texto", lines.first().text)
        assertEquals(-1, LyricsRepository.currentLineIndex(lines, 749))
        assertEquals(1, LyricsRepository.currentLineIndex(lines, 2_000))
        assertEquals(2, LyricsRepository.currentLineIndex(lines, 3_250))
        assertEquals(0, LyricsRepository.currentLineIndex(lines, 800))
    }

    @Test fun cacheSeparatesEditionsAndExpiresNegativeResultsAndEvictsOldEntries() {
        var now = 0L
        val cache = LyricsCache(nowMs = { now }, maxEntries = 2)
        val studio = LyricsKey("tema", "artista", "álbum", 200)
        val live = studio.copy(title = "tema (en vivo)", duration = 250)
        val otherDuration = studio.copy(duration = 201)
        val lyrics = LyricsResult.PlainOnly("letra")
        cache.put(studio, lyrics)
        cache.put(live, LyricsResult.NotFound)
        assertEquals(lyrics, cache.get(studio))
        assertNull(cache.get(otherDuration))
        now += 10 * 60_000L
        assertNull(cache.get(live))
        cache.put(otherDuration, lyrics)
        cache.put(live, lyrics)
        assertNull(cache.get(studio))
        assertEquals(lyrics, cache.get(live))
    }

    @Test fun extractsCleanTitleFromCompositeYouTubeTitlesAndMatchesCollaborators() {
        val variants = LyricsRepository.buildQueryVariants(
            rawTitle = "Roze Oficial, Max Carra, Valen - Tu jardín con enanitos (Prod. Ramky) (Official Video)",
            rawArtist = "Roze Oficial"
        )
        assertTrue(variants.any { it.first == "Tu jardín con enanitos" && it.second == "Roze" })

        assertTrue(LyricsRepository.artistsCompatible("Roze Oficial", "Roze, Max Carra"))
        assertTrue(LyricsRepository.artistsCompatible("Callejero Fino Canal Oficial", "Callejero Fino"))
        assertTrue(LyricsRepository.artistsCompatible("Duki x Bizarrap", "Bizarrap"))
        assertFalse(LyricsRepository.artistsCompatible("Artista", "Otro"))
    }

    @Test fun orchestratorUpgradesPlainToSyncedAndFallsBackAcrossProviders() = runBlocking {
        val syncedLines = listOf(LyricLine(1_000L, "Primera línea"), LyricLine(3_000L, "Segunda línea"))

        // 1. Si LRCLIB solo tiene letra plana (o falla) y KuGou tiene LRC sincronizado, prioriza Synced
        val upgraded = LyricsRepository.orchestrateProviders(
            fetchLrcLib = { LyricsResult.PlainOnly("Letra sin tiempos") },
            fetchKuGou = { LyricsResult.Synced(syncedLines) },
            fetchYtMusic = { LyricsResult.NotFound }
        )
        assertEquals(LyricsResult.Synced(syncedLines), upgraded)

        // 2. Si LRCLIB ya devuelve Synced, cancela el proveedor secundario sin esperar
        val kugouCancelled = AtomicBoolean(false)
        val fastPath = LyricsRepository.orchestrateProviders(
            fetchLrcLib = { LyricsResult.Synced(syncedLines) },
            fetchKuGou = {
                try {
                    awaitCancellation()
                } finally {
                    kugouCancelled.set(true)
                }
            },
            fetchYtMusic = { error("No debe invocarse YouTube Music cuando LRCLIB ya dio Synced") }
        )
        assertEquals(LyricsResult.Synced(syncedLines), fastPath)
        assertTrue(kugouCancelled.get())

        // 3. Si LRCLIB cae por error HTTP y KuGou no la tiene, cae al respaldo oficial de YouTube Music
        val ytFallback = LyricsRepository.orchestrateProviders(
            fetchLrcLib = { LyricsResult.Error("HTTP 502") },
            fetchKuGou = { LyricsResult.NotFound },
            fetchYtMusic = { LyricsResult.PlainOnly("Letra oficial desde YouTube Music") }
        )
        assertEquals(LyricsResult.PlainOnly("Letra oficial desde YouTube Music"), ytFallback)
    }

    @Test fun parsesYouTubeMusicBrowseIdTimedAndPlainLyrics() {
        val nextJson = JSONObject(
            """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [
                        { "tabRenderer": { "title": "A continuación" } },
                        {
                          "tabRenderer": {
                            "title": "Letra",
                            "endpoint": {
                              "browseEndpoint": {
                                "browseId": "MPLYt_abc123",
                                "browseEndpointContextSupportedConfigs": {
                                  "browseEndpointContextMusicConfig": {
                                    "pageType": "MUSIC_PAGE_TYPE_TRACK_LYRICS"
                                  }
                                }
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        assertEquals("MPLYt_abc123", YouTubeMusicLyricsProvider.extractLyricsBrowseId(nextJson))

        val browsePlain = JSONObject(
            """
            {
              "contents": {
                "sectionListRenderer": {
                  "contents": [
                    {
                      "musicDescriptionShelfRenderer": {
                        "description": {
                          "runs": [
                            { "text": "Verso uno\n" },
                            { "text": "Verso dos" }
                          ]
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )
        assertEquals(
            LyricsResult.PlainOnly("Verso uno\nVerso dos"),
            YouTubeMusicLyricsProvider.parseBrowseLyricsResponse(browsePlain)
        )

        val browseTimed = JSONObject(
            """
            {
              "timedLyricsData": [
                { "lyricLine": "Hola mundo", "cueRange": { "startTimeMilliseconds": "1500" } },
                { "lyricLine": "Segunda frase", "cueRange": { "startTimeMilliseconds": "4200" } }
              ]
            }
            """.trimIndent()
        )
        assertEquals(
            LyricsResult.Synced(listOf(LyricLine(1_500L, "Hola mundo"), LyricLine(4_200L, "Segunda frase"))),
            YouTubeMusicLyricsProvider.parseBrowseLyricsResponse(browseTimed)
        )
    }

    @Test fun extractsBaseTitleAndMatchesTurreoEditsAndIntroVideosInFallback() {
        assertEquals(
            "Si No Estás",
            LyricsRepository.stripEditSuffixes("Si No Estás (Turreo Edit) | DJ Alex")
        )
        assertEquals(
            "Dos Besitos",
            LyricsRepository.stripEditSuffixes("Dos Besitos - Turreo Edit")
        )
        assertEquals(
            "La Joaqui - Dos Besitos",
            LyricsRepository.stripEditSuffixes("La Joaqui - Dos Besitos - Turreo Edit")
        )
        assertNull(LyricsRepository.stripEditSuffixes("Turreo Edit"))

        // En modo estricto (Pass 1) sigue rechazando mezclar edición vs original
        val candidates = JSONArray().put(
            JSONObject()
                .put("trackName", "Si No Estás")
                .put("artistName", "Iñigo Quintero")
                .put("duration", 184)
                .put("syncedLyrics", "[00:05.00]Si no estás aquí")
        )
        assertEquals(
            LyricsResult.NotFound,
            LyricsRepository.chooseCandidate(candidates, "Si No Estás (Turreo Edit)", "DJ Alex", duration = 148)
        )

        // En Pass 2B (EDIT_NO_ARTIST) con el título base sí rescata la letra aunque cambie el canal/DJ y la duración
        val noArtistVariants = LyricsRepository.buildNoArtistEditVariants("Si No Estás (Turreo Edit) | DJ Alex")
        assertTrue(noArtistVariants.any { it.first == "Si No Estás" && it.second.isEmpty() })
        assertEquals(
            LyricsResult.Synced(listOf(LyricLine(5_000L, "Si no estás aquí"))),
            LyricsRepository.chooseCandidate(
                candidates,
                noArtistVariants.first().first,
                artist = "",
                duration = 148,
                matchPolicy = LyricsMatchPolicy.EDIT_NO_ARTIST
            )
        )

        // Videos con intro/outro (>5 s de diferencia) rescatados en Pass 2A con el artista correcto
        val relaxedVariants = LyricsRepository.buildEditFallbackVariants("Si No Estás (Official Video)", "Iñigo Quintero")
        assertTrue(relaxedVariants.any { it.first == "Si No Estás" && it.second == "Iñigo Quintero" })
        assertEquals(
            LyricsResult.Synced(listOf(LyricLine(5_000L, "Si no estás aquí"))),
            LyricsRepository.chooseCandidate(
                candidates,
                relaxedVariants.first().first,
                relaxedVariants.first().second,
                duration = 205, // 21 s de intro respecto a los 184 s originales
                matchPolicy = LyricsMatchPolicy.RELAXED_WITH_ARTIST
            )
        )
    }

    @Test fun parsesSimpMusicVideoAndSearchPayloads() {
        val directJson = """
            {
              "type": "success",
              "success": true,
              "data": [
                {
                  "videoId": "turreo123",
                  "songTitle": "Si No Estás (Turreo Edit)",
                  "artistName": "DJ Alex",
                  "syncedLyric": "[00:03.50]Verso del edit"
                }
              ]
            }
        """.trimIndent()
        val entries = SimpMusicLyricsProvider.extractEntries(directJson)
        assertEquals(
            LyricsResult.Synced(listOf(LyricLine(3_500L, "Verso del edit"))),
            SimpMusicLyricsProvider.chooseDirectVideoEntry(entries)
        )

        val searchJson = """
            {
              "data": [
                {
                  "songTitle": "Tu jardín con enanitos",
                  "artistName": "Roze, Max Carra",
                  "durationSeconds": 170,
                  "plainLyric": "Letra completa"
                }
              ]
            }
        """.trimIndent()
        val searchEntries = SimpMusicLyricsProvider.extractEntries(searchJson)
        assertEquals(
            LyricsResult.PlainOnly("Letra completa"),
            SimpMusicLyricsProvider.chooseSearchEntry(
                entries = searchEntries,
                expectedTitle = "Tu jardín con enanitos",
                expectedArtist = "Roze Oficial",
                expectedAlbum = null,
                expectedDurationSec = 172,
                matchPolicy = LyricsMatchPolicy.STRICT
            )
        )
    }

    @Test fun languageGuardBlocksCrossLanguageAndSanitizesBilingualCjkLines() {
        val englishHomonym = """
            I don't know what you want from me when the night goes down
            We were running through the dark and you said you would never leave
            Baby I'm just trying to find my way back into your heart
        """.trimIndent()

        // Si el tema es claramente en español, bloquea letras en inglés en fallback de edits
        assertFalse(
            LyricsLanguageGuard.isLyricsLanguageCompatible(
                lyricsText = englishHomonym,
                expectedTitle = "Fuego (Turreo Edit)",
                expectedArtist = "DJ Pirata",
                strictFallback = true
            )
        )

        // Si el tema es en inglés, permite normalmente letras en inglés
        assertTrue(
            LyricsLanguageGuard.isLyricsLanguageCompatible(
                lyricsText = englishHomonym,
                expectedTitle = "Into Your Heart",
                expectedArtist = "The Night",
                strictFallback = true
            )
        )

        // LRC bilingüe típico de KuGou (verso en español + traducción china debajo): conserva español y limpia chino
        val bilingualLines = listOf(
            LyricLine(1_000L, "Si no estás aquí conmigo esta noche"),
            LyricLine(1_000L, "如果你今晚不在这里陪我"),
            LyricLine(4_000L, "Yo no sé qué voy a hacer con este amor"),
            LyricLine(4_000L, "我不知道该如何面对这份爱"),
            LyricLine(8_000L, "Porque todo me recuerda a tu voz"),
            LyricLine(8_000L, "因为一切都让我想起你的声音")
        )
        val sanitized = LyricsLanguageGuard.isResultLanguageCompatible(
            result = LyricsResult.Synced(bilingualLines),
            expectedTitle = "Si No Estás",
            expectedArtist = "Iñigo Quintero",
            strictFallback = false
        )
        assertEquals(
            LyricsResult.Synced(
                listOf(
                    LyricLine(1_000L, "Si no estás aquí conmigo esta noche"),
                    LyricLine(4_000L, "Yo no sé qué voy a hacer con este amor"),
                    LyricLine(8_000L, "Porque todo me recuerda a tu voz")
                )
            ),
            sanitized
        )

        // LRC 100% chino para un tema latino se descarta por completo
        val pureChinese = LyricsResult.Synced(
            listOf(
                LyricLine(1_000L, "如果你今晚不在这里陪我"),
                LyricLine(4_000L, "我不知道该如何面对这份爱"),
                LyricLine(8_000L, "因为一切都让我想起你的声音")
            )
        )
        assertNull(
            LyricsLanguageGuard.isResultLanguageCompatible(
                result = pureChinese,
                expectedTitle = "Tu jardín con enanitos",
                expectedArtist = "Roze Oficial",
                strictFallback = false
            )
        )
    }

    @Test fun manualOverrideAndDefaultCandidateQueryWorkForEditsAndOfficialChannels() {
        assertEquals(
            "Roze Tu jardín con enanitos",
            LyricsRepository.defaultCandidateQuery("Tu jardín con enanitos (Official Video)", "Roze Oficial")
        )
        assertEquals(
            "Si No Estás",
            LyricsRepository.defaultCandidateQuery("Si No Estás (Turreo Edit) | DJ Alex", "DJ Alex Edits")
        )

        val chosen = LyricsResult.Synced(listOf(LyricLine(2_500L, "Letra elegida manualmente")))
        LyricsRepository.selectManualLyrics(
            videoId = "manual_vid_001",
            title = "Tema Edit",
            artist = "DJ Test",
            durationSeconds = 155,
            chosen = chosen
        )
        assertEquals(
            chosen,
            LyricsRepository.cached(
                title = "Tema Edit",
                artist = "DJ Test",
                durationSeconds = 155,
                videoId = "manual_vid_001"
            )
        )
    }

    @Test fun parsesYouLyPlusSyllableWordLineAndBackgroundWithoutFalseSpaces() {
        val syllableJson = """
            {
              "type": "Word",
              "metadata": {
                "source": "Apple",
                "title": "Blinding Lights",
                "artist": "The Weeknd",
                "totalDuration": "3:21.570"
              },
              "lyrics": [
                {
                  "time": 30189,
                  "duration": 2340,
                  "text": "I've been on my own for long enough",
                  "syllabus": [
                    { "time": 30189, "duration": 207, "text": "I've " },
                    { "time": 30396, "duration": 246, "text": "been " },
                    { "time": 31498, "duration": 341, "text": "long " },
                    { "time": 31839, "duration": 157, "text": "e" },
                    { "time": 31996, "duration": 533, "text": "nough" }
                  ],
                  "element": { "singer": "v1", "isBackground": false }
                },
                {
                  "time": 33000,
                  "duration": 1500,
                  "text": "(ooh)",
                  "syllabus": [
                    { "time": 33000, "duration": 1500, "text": "(ooh)", "isBackground": true }
                  ],
                  "element": { "singer": "v2", "isBackground": true }
                }
              ]
            }
        """.trimIndent()

        val parsed = YouLyPlusLyricsProvider.parseYouLyPlusResponse(
            rawBody = syllableJson,
            expectedTitle = "Blinding Lights",
            expectedArtist = "The Weeknd",
            expectedDurationSec = 200
        )
        assertTrue(parsed != null)
        assertEquals(LyricsSyncGranularity.SYLLABLE, parsed!!.granularity)
        assertEquals("YouLyPlus", parsed.source)
        assertEquals(2, parsed.lines.size)

        val line0 = parsed.lines[0]
        assertEquals(30_189L, line0.timeMs)
        assertEquals(32_529L, line0.endMs)
        assertFalse(line0.isBackground)
        assertEquals(5, line0.syllables.size)
        // Unión natural de sílabas sin espacios falsos entre "e" y "nough"
        assertEquals("I've been long enough", line0.syllables.joinToString("") { it.text })

        // Agrupación en palabras indivisibles: "e" + "nough" deben quedar juntas en un mismo grupo
        val groups = LyricsRepository.groupSyllablesIntoWords(line0.syllables)
        assertEquals(4, groups.size)
        assertEquals("enough", groups.last().tokens.joinToString("") { it.text })

        val line1 = parsed.lines[1]
        assertTrue(line1.isBackground)
        assertTrue(line1.syllables.first().isBackground)

        // Caso Word puro (cada token termina en espacio excepto el último)
        val wordJson = """
            {
              "type": "Word",
              "metadata": { "title": "Song", "artist": "Artist", "duration": 180 },
              "lyrics": [
                {
                  "time": 1000,
                  "duration": 1500,
                  "text": "Hola mundo",
                  "syllabus": [
                    { "time": 1000, "duration": 700, "text": "Hola " },
                    { "time": 1700, "duration": 800, "text": "mundo" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsedWord = YouLyPlusLyricsProvider.parseYouLyPlusResponse(wordJson, "Song", "Artist", 180)
        assertEquals(LyricsSyncGranularity.WORD, parsedWord?.granularity)

        // Caso Line puro (sin syllabus)
        val lineJson = """
            {
              "type": "Line",
              "metadata": { "title": "Song", "artist": "Artist", "duration": 180 },
              "lyrics": [
                { "time": 2000, "duration": 2500, "text": "Solo por línea" }
              ]
            }
        """.trimIndent()
        val parsedLine = YouLyPlusLyricsProvider.parseYouLyPlusResponse(lineJson, "Song", "Artist", 180)
        assertEquals(LyricsSyncGranularity.LINE, parsedLine?.granularity)
        assertEquals(4_500L, parsedLine?.lines?.first()?.endMs)
    }

    @Test fun orchestratorPrioritizesGranularYouLyPlusOverLineLyrics() = runBlocking {
        val syllableLine = LyricLine(
            timeMs = 1_000L,
            text = "Hola mundo",
            endMs = 2_000L,
            syllables = listOf(
                LyricsSyllableToken("Ho", 1_000L, 1_300L),
                LyricsSyllableToken("la ", 1_300L, 1_500L),
                LyricsSyllableToken("mundo", 1_500L, 2_000L)
            )
        )
        val youLySynced = LyricsResult.Synced(
            lines = listOf(syllableLine),
            granularity = LyricsSyncGranularity.SYLLABLE,
            source = "YouLyPlus"
        )
        val lrcLibLine = LyricsResult.Synced(
            lines = listOf(LyricLine(1_000L, "Hola mundo")),
            granularity = LyricsSyncGranularity.LINE,
            source = "LRCLIB"
        )

        val chosen = LyricsRepository.orchestrateProviders(
            fetchLrcLib = { lrcLibLine },
            fetchKuGou = { LyricsResult.NotFound },
            fetchYtMusic = { LyricsResult.NotFound },
            fetchYouLyPlus = { youLySynced }
        )
        assertEquals(youLySynced, chosen)
    }

    @Test fun parsesEnhancedLrcAndDetectsInstrumentalGaps() {
        val enhanced = """
            [00:10.00]<00:10.00>Ca<00:10.40>mi<00:10.80>no <00:11.20>solo<00:12.00>
            [00:22.00]<00:22.00>Y <00:22.30>vuelvo <00:23.00>a <00:23.30>empezar<00:24.50>
        """.trimIndent()

        val result = LyricsRepository.parseLrcResult(enhanced, source = "LRCLIB")
        assertTrue(result != null)
        assertEquals(LyricsSyncGranularity.SYLLABLE, result!!.granularity)
        assertEquals(2, result.lines.size)
        assertEquals("Camino solo", result.lines[0].text)
        assertEquals("Camino solo", result.lines[0].syllables.joinToString("") { it.text })
        assertEquals(12_000L, result.lines[0].endMs)

        // Detección de pausa instrumental: intro (0..10s) y puente entre 12s y 22s (10s > 5.2s)
        val gaps = LyricsRepository.detectInstrumentalGaps(result.lines)
        assertEquals(2, gaps.size)
        assertEquals(-1, gaps[0].afterLineIndex)
        assertEquals(0, gaps[1].afterLineIndex)
        assertTrue(LyricsRepository.activeInstrumentalGap(gaps, 5_000L)?.afterLineIndex == -1)
        assertTrue(LyricsRepository.activeInstrumentalGap(gaps, 16_000L)?.afterLineIndex == 0)
        assertNull(LyricsRepository.activeInstrumentalGap(gaps, 11_000L))

        // También detecta pausas en letras LINE sin endMs explícito cuando hay hueco largo > 5.2s
        val lineOnly = listOf(
            LyricLine(2_000L, "Verso corto"),
            LyricLine(14_000L, "Después del solo")
        )
        val lineGaps = LyricsRepository.detectInstrumentalGaps(lineOnly)
        assertEquals(1, lineGaps.size)
        assertEquals(0, lineGaps.first().afterLineIndex)
    }
}
