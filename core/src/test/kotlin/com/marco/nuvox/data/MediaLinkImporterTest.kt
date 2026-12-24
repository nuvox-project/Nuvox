package com.marco.nuvox.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLinkImporterTest {

    @Test
    fun detectsAllSupportedPlatformsAndLinkKinds() {
        val cases = listOf(
            "https://www.youtube.com/playlist?list=PLabc123" to (MediaPlatform.YOUTUBE to MediaLinkKind.PLAYLIST),
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ" to (MediaPlatform.YOUTUBE to MediaLinkKind.TRACK),
            "https://youtu.be/dQw4w9WgXcQ" to (MediaPlatform.YOUTUBE to MediaLinkKind.TRACK),
            "https://music.youtube.com/playlist?list=PLabc123" to (MediaPlatform.YOUTUBE_MUSIC to MediaLinkKind.PLAYLIST),
            "https://music.youtube.com/browse/MPREb_abc123" to (MediaPlatform.YOUTUBE_MUSIC to MediaLinkKind.ALBUM),
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ" to (MediaPlatform.YOUTUBE_MUSIC to MediaLinkKind.TRACK),
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M" to (MediaPlatform.SPOTIFY to MediaLinkKind.PLAYLIST),
            "https://open.spotify.com/album/4LH4d3cOWNNsVw41Gqt2kv" to (MediaPlatform.SPOTIFY to MediaLinkKind.ALBUM),
            "https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b" to (MediaPlatform.SPOTIFY to MediaLinkKind.TRACK),
            "https://spotify.link/abc123" to (MediaPlatform.SPOTIFY to MediaLinkKind.PLAYLIST),
            "https://www.deezer.com/es/playlist/908622995" to (MediaPlatform.DEEZER to MediaLinkKind.PLAYLIST),
            "https://www.deezer.com/album/302127" to (MediaPlatform.DEEZER to MediaLinkKind.ALBUM),
            "https://www.deezer.com/track/3135556" to (MediaPlatform.DEEZER to MediaLinkKind.TRACK),
            "https://music.apple.com/ar/playlist/rock-nacional/pl.u-12345" to (MediaPlatform.APPLE_MUSIC to MediaLinkKind.PLAYLIST),
            "https://music.apple.com/ar/album/clic-modernos/123456" to (MediaPlatform.APPLE_MUSIC to MediaLinkKind.ALBUM),
            "https://music.apple.com/ar/album/clic-modernos/123456?i=789012" to (MediaPlatform.APPLE_MUSIC to MediaLinkKind.TRACK),
            "https://music.apple.com/ar/song/nos-siguen-pegando-abajo/789012" to (MediaPlatform.APPLE_MUSIC to MediaLinkKind.TRACK),
            "https://tidal.com/browse/playlist/1b418bb8-90a7-4f87-9040-1234567890ab" to (MediaPlatform.TIDAL to MediaLinkKind.PLAYLIST),
            "https://listen.tidal.com/album/12345678" to (MediaPlatform.TIDAL to MediaLinkKind.ALBUM),
            "https://tidal.com/browse/track/98765432" to (MediaPlatform.TIDAL to MediaLinkKind.TRACK),
            "https://open.qobuz.com/playlist/1234567" to (MediaPlatform.QOBUZ to MediaLinkKind.PLAYLIST),
            "https://play.qobuz.com/album/ab12cd34ef56" to (MediaPlatform.QOBUZ to MediaLinkKind.ALBUM),
            "https://open.qobuz.com/track/555666" to (MediaPlatform.QOBUZ to MediaLinkKind.TRACK),
            "https://archive.org/details/gd1977-05-08.sbd.hicks.4982.sbeok.shnf" to (MediaPlatform.ARCHIVE_ORG to MediaLinkKind.ALBUM)
        )

        for ((url, expected) in cases) {
            val detected = MediaLinkImporter.detectLink(url)
            assertNotNull("No detectó: $url", detected)
            assertEquals("Plataforma para $url", expected.first, detected!!.platform)
            assertEquals("Tipo para $url", expected.second, detected.kind)
        }
    }

    @Test
    fun paginatesDeezerPlaylistBeyond150TracksAndPreservesUnavailableItems() = runBlocking {
        val total = 220
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            val body = when {
                url == "https://api.deezer.com/playlist/999" -> JSONObject()
                    .put("title", "Mega Playlist Deezer")
                    .put("picture_big", "https://cdn.deezer.com/cover.jpg")
                    .put("nb_tracks", total)
                    .toString()
                url.startsWith("https://api.deezer.com/playlist/999/tracks") -> {
                    val index = req.url.queryParameter("index")?.toIntOrNull() ?: 0
                    val limit = req.url.queryParameter("limit")?.toIntOrNull() ?: 100
                    val arr = JSONArray()
                    for (i in index until minOf(index + limit, total)) {
                        arr.put(
                            JSONObject()
                                .put("id", 10_000L + i)
                                .put("title", if (i == 5) "" else "Tema $i")
                                .put("duration", 180 + (i % 60))
                                .put("isrc", "USRC1760${"%04d".format(i)}")
                                .put("readable", i != 5 && i != 120)
                                .put("artist", JSONObject().put("name", "Artista $i"))
                                .put("album", JSONObject().put("title", "Álbum $i").put("cover_big", "https://cdn.deezer.com/a.jpg"))
                        )
                    }
                    val page = JSONObject().put("data", arr)
                    if (index + limit < total) {
                        page.put("next", "https://api.deezer.com/playlist/999/tracks?limit=$limit&index=${index + limit}")
                    }
                    page.toString()
                }
                else -> error("URL inesperada: $url")
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody())
                .build()
        }.build()

        val progress = mutableListOf<Int>()
        val detected = checkNotNull(MediaLinkImporter.detectLink("https://www.deezer.com/playlist/999"))
        val preview = MediaLinkImporter.inspectDeezer(detected, { progress.add(it.loadedCount) }, client)

        assertEquals("Mega Playlist Deezer", preview.title)
        assertEquals(total, preview.tracks.size)
        assertFalse(preview.paginationIncomplete)
        assertEquals(2, preview.tracks.count { !it.available })
        assertEquals(total - 2, preview.tracks.count { it.available })
        assertEquals("USRC17600000", preview.tracks.first().isrc)
        assertEquals(listOf(0, 100, 200, 220), progress)
    }

    @Test
    fun paginatesSpotifyWebApiBeyond150Tracks() = runBlocking {
        val total = 165
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val offset = req.url.queryParameter("offset")?.toIntOrNull() ?: 0
            val limit = req.url.queryParameter("limit")?.toIntOrNull() ?: 100
            val items = JSONArray()
            for (i in offset until minOf(offset + limit, total)) {
                val track = JSONObject()
                    .put("id", "sp$i")
                    .put("name", if (i == 110) "" else "Canción $i")
                    .put("duration_ms", 200_000L)
                    .put("artists", JSONArray().put(JSONObject().put("name", "Banda $i")))
                    .put("external_ids", JSONObject().put("isrc", "ARXYZ230${"%04d".format(i)}"))
                items.put(JSONObject().put("track", track))
            }
            val page = JSONObject().put("total", total).put("items", items)
            if (offset + limit < total) {
                page.put("next", "https://api.spotify.com/v1/playlists/abc/tracks?limit=$limit&offset=${offset + limit}")
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(page.toString().toResponseBody())
                .build()
        }.build()

        val (tracks, incomplete) = MediaLinkImporter.paginateSpotifyApi(
            startUrl = "https://api.spotify.com/v1/playlists/abc/tracks?limit=100&offset=0",
            accessToken = "anon-token",
            albumName = "",
            fallbackThumb = "",
            alreadyLoaded = 0,
            reportedTotal = total,
            onProgress = {},
            httpClient = client
        )

        assertEquals(total, tracks.size)
        assertFalse(incomplete)
        assertEquals(1, tracks.count { !it.available })
        assertEquals("ARXYZ2300000", tracks.first().isrc)
    }

    @Test
    fun parsesAppleTidalQobuzJsonLdWithIsrc() {
        val html = """
            <html><head>
            <script type="application/ld+json">
            {
              "@type": "MusicAlbum",
              "name": "Clics Modernos",
              "image": "https://img.example.com/clics.jpg",
              "track": [
                {"@type":"MusicRecording","name":"Nos Siguen Pegando Abajo","byArtist":{"name":"Charly García"},"duration":"PT3M26S","isrcCode":"ARUM78300001"},
                {"@type":"MusicRecording","name":"Los Dinosaurios","byArtist":{"name":"Charly García"},"duration":"PT3M28S","isrcCode":"ARUM78300004"}
              ]
            }
            </script>
            </head><body></body></html>
        """.trimIndent()

        val preview = MediaLinkImporter.parseHtmlMusicMetadata(
            html = html,
            platform = MediaPlatform.APPLE_MUSIC,
            kind = MediaLinkKind.ALBUM,
            sourceId = "123456"
        )
        assertEquals("Clics Modernos", preview.title)
        assertEquals(2, preview.tracks.size)
        assertEquals("ARUM78300001", preview.tracks[0].isrc)
        assertEquals(206, preview.tracks[0].durationSeconds)
        assertEquals("Charly García", preview.tracks[1].artist)
    }

    @Test
    fun parsesArchiveOrgPreferringFlacOverMp3Duplicates() {
        val meta = JSONObject(
            """
            {
              "metadata": {"title": "Live 1977", "creator": "Grateful Dead"},
              "files": [
                {"name": "01_intro.mp3", "title": "Intro", "length": "3:10", "track": "1"},
                {"name": "01_intro.flac", "title": "Intro", "length": "190.2", "track": "1"},
                {"name": "02_jam.flac", "title": "Jam", "length": "05:00", "track": "2"},
                {"name": "cover.jpg"}
              ]
            }
            """.trimIndent()
        )
        val preview = MediaLinkImporter.parseArchiveOrgMetadata("gd1977", meta)
        assertEquals("Live 1977", preview.title)
        assertEquals(2, preview.tracks.size)
        assertEquals("FLAC", preview.tracks[0].directFormatLabel)
        assertEquals("https://archive.org/download/gd1977/01_intro.flac", preview.tracks[0].directAudioUrl)
        assertEquals(190, preview.tracks[0].durationSeconds)
        assertEquals(300, preview.tracks[1].durationSeconds)
    }

    @Test
    fun crossReferencesAlreadyDownloadedByVideoIdSourceIdIsrcAndNormalizedMetadata() {
        val tracks = listOf(
            ImportTrack("1", "Tema A", "Artista A", videoId = "vidA", platform = MediaPlatform.YOUTUBE),
            ImportTrack("2", "Tema B", "Artista B", sourceId = "dz999", platform = MediaPlatform.DEEZER),
            ImportTrack("3", "Tema C", "Artista C", isrc = "USABC1234567", platform = MediaPlatform.SPOTIFY),
            ImportTrack("4", "Canción D (Official Audio)", "José Pérez", platform = MediaPlatform.SPOTIFY),
            ImportTrack("5", "Tema Nuevo", "Banda Nueva", platform = MediaPlatform.SPOTIFY),
            ImportTrack("6", "Eliminado", "", platform = MediaPlatform.SPOTIFY, available = false)
        )
        val downloaded = listOf(
            DownloadedSong("vidA", "Tema A", "Artista A", "", "/tmp/a.m4a", 1L),
            DownloadedSong("ytB", "Otro", "Otro", "", "/tmp/b.m4a", 2L, sourceId = "dz999"),
            DownloadedSong("ytC", "Otro", "Otro", "", "/tmp/c.m4a", 3L, isrc = "usabc1234567"),
            DownloadedSong("ytD", "Cancion D", "Jose Perez", "", "/tmp/d.m4a", 4L)
        )

        val marked = DownloadMatcher.markAlreadyDownloaded(tracks, downloaded)
        assertTrue(marked[0].alreadyDownloaded)
        assertTrue(marked[1].alreadyDownloaded)
        assertTrue(marked[2].alreadyDownloaded)
        assertTrue(marked[3].alreadyDownloaded)
        assertFalse(marked[4].alreadyDownloaded)
        assertFalse(marked[5].alreadyDownloaded)

        // Por defecto solo se seleccionan temas disponibles que NO estén ya descargados
        assertEquals(setOf("5"), DownloadMatcher.defaultSelectionKeys(marked))

        // Filtro con ocultado de ya descargadas + búsqueda
        val hidden = DownloadMatcher.filterTracks(marked, query = "", hideAlreadyDownloaded = true)
        assertEquals(listOf("5", "6"), hidden.map { it.key })

        val searched = DownloadMatcher.filterTracks(marked, query = "jose", hideAlreadyDownloaded = false)
        assertEquals(listOf("4"), searched.map { it.key })
    }

    @Test
    fun prefersCloseDurationWhenResolvingExternalTrackOnYouTube() {
        val track = ImportTrack(
            key = "sp:1",
            title = "Bohemian Rhapsody",
            artist = "Queen",
            durationSeconds = 355,
            platform = MediaPlatform.SPOTIFY
        )
        val candidates = listOf(
            SearchResult("short1", "Bohemian Rhapsody", "Queen", 30, "", "", "0:30", ""),
            SearchResult("live1", "Bohemian Rhapsody (1 Hour Loop)", "Queen", 3600, "", "", "60:00", ""),
            SearchResult("official1", "Bohemian Rhapsody", "Queen", 354, "", "", "5:54", "")
        )
        val best = MediaLinkImporter.selectBestYouTubeCandidate(track, candidates)
        assertEquals("official1", best?.videoId)
    }

    @Test
    fun detectsFlacAndWavMagicBytes() {
        val flacHeader = ByteArray(24).apply {
            this[0] = 'f'.code.toByte()
            this[1] = 'L'.code.toByte()
            this[2] = 'a'.code.toByte()
            this[3] = 'C'.code.toByte()
        }
        val wavHeader = ByteArray(24).apply {
            "RIFF".toByteArray().copyInto(this, 0)
            "WAVE".toByteArray().copyInto(this, 8)
        }
        assertEquals(AudioContainerFormat.FLAC, AudioContainerInspector.detect(flacHeader))
        assertEquals(AudioContainerFormat.WAV, AudioContainerInspector.detect(wavHeader))
    }
}
