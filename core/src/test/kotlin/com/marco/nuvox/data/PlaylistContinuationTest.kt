package com.marco.nuvox.data

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistContinuationTest {
    @Test
    fun followsContinuationWhenWebRemixFirstPageHasNoTracks() = runBlocking {
        val root = JSONObject("""
            {"contents":{"twoColumnBrowseResultsRenderer":{"secondaryContents":{
              "musicPlaylistShelfRenderer":{"contents":[
                {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"first"}}}}
              ]}
            }}}}
        """.trimIndent())
        val shelf = checkNotNull(YTMusicApi.findPlaylistShelf(root))
        val (tracks, incomplete) = YTMusicApi.collectPlaylistTracks(shelf, "", "") { token ->
            assertEquals("first", token)
            JSONObject("""
                {"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[
                  {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"video"}}}
                ]}}]}
            """.trimIndent())
        }

        assertEquals(listOf("video"), tracks.map { it.videoId })
        assertFalse(incomplete)
    }

    @Test
    fun selectsThePopulatedPlaylistShelfWhenAnEmptyRendererAppearsFirst() = runBlocking {
        val root = JSONObject("""
            {"contents":[
              {"musicPlaylistShelfRenderer":{"contents":[]}},
              {"playlistVideoListRenderer":{"contents":[
                {"playlistVideoRenderer":{"videoId":"video","title":{"simpleText":"Track"}}}
              ]}}
            ]}
        """.trimIndent())
        val shelf = checkNotNull(YTMusicApi.findPlaylistShelf(root))
        val (tracks, incomplete) = YTMusicApi.collectPlaylistTracks(shelf, "", "") {
            error("An empty renderer should not trigger pagination")
        }

        assertEquals(listOf("video"), tracks.map { it.videoId })
        assertFalse(incomplete)
    }

    @Test
    fun followsLegacyAndRendererTokensAndDeduplicatesAcrossPages() = runBlocking {
        val initial = JSONObject("""
            {
              "contents": [
                {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"first"}}}
              ],
              "continuations":[{"nextContinuationData":{"continuation":"legacy"}}]
            }
        """.trimIndent())
        val requested = mutableListOf<String>()
        val (tracks, incomplete) = YTMusicApi.collectPlaylistTracks(initial, "", "") { token ->
            requested.add(token)
            when (token) {
                "legacy" -> JSONObject("""
                    {"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[
                      {"playlistVideoRenderer":{"videoId":"first","title":{"simpleText":"Duplicate"}}},
                      {"playlistVideoRenderer":{"videoId":"second","title":{"simpleText":"Second"}}},
                      {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"command"}}}}
                    ]}}]}
                """.trimIndent())
                "command" -> JSONObject("""
                    {"continuationContents":{"musicPlaylistShelfContinuation":{"contents":[
                      {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"second"}}},
                      {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"third"}}}
                    ]}}}
                """.trimIndent())
                else -> error("Unexpected continuation: $token")
            }
        }

        assertEquals(listOf("legacy", "command"), requested)
        assertEquals(listOf("first", "second", "third"), tracks.map { it.videoId })
        assertEquals("Second", tracks[1].title)
        assertFalse(incomplete)
    }

    @Test
    fun stopsOnRepeatedTokenAndKeepsAlreadyLoadedTracks() = runBlocking {
        val initial = shelf("first", "repeat")
        var requests = 0
        val (tracks, incomplete) = YTMusicApi.collectPlaylistTracks(initial, "", "") {
            requests++
            response(shelf("second", "repeat"))
        }

        assertEquals(1, requests)
        assertEquals(listOf("first", "second"), tracks.map { it.videoId })
        assertTrue(incomplete)
    }

    @Test
    fun stopsAfterConfiguredPageLimitIncludingTheInitialPage() = runBlocking {
        var requests = 0
        val (tracks, incomplete) = YTMusicApi.collectPlaylistTracks(
            shelf("video-0", "0"),
            "",
            "",
            maxPages = 20
        ) {
            requests++
            response(shelf("video-$requests", requests.toString()))
        }

        assertEquals(19, requests)
        assertEquals(20, tracks.size)
        assertTrue(incomplete)
    }

    @Test
    fun paginatesBeyond150ChainedItemsWithoutArtificialCap() = runBlocking {
        val totalItems = 180
        val pageSize = 10
        val progressEvents = mutableListOf<Int>()

        fun makePage(startIndex: Int, nextToken: String?): JSONObject {
            val arr = JSONArray()
            for (i in startIndex until minOf(startIndex + pageSize, totalItems)) {
                arr.put(JSONObject().put("playlistVideoRenderer", JSONObject().put("videoId", "vid-$i")))
            }
            val obj = JSONObject().put("contents", arr)
            if (nextToken != null) {
                obj.put("nextContinuationData", JSONObject().put("continuation", nextToken))
            }
            return obj
        }

        val initial = makePage(0, "p1")
        val (tracks, incomplete) = YTMusicApi.collectPlaylistTracks(
            initial,
            "",
            "",
            onProgress = { loaded -> progressEvents.add(loaded) }
        ) { token ->
            val pageIdx = token.removePrefix("p").toInt()
            val start = pageIdx * pageSize
            val next = if (start + pageSize < totalItems) "p${pageIdx + 1}" else null
            response(makePage(start, next))
        }

        assertEquals(totalItems, tracks.size)
        assertEquals(false, incomplete)
        assertEquals(18, progressEvents.size)
        assertEquals(10, progressEvents.first())
        assertEquals(totalItems, progressEvents.last())
    }

    private fun shelf(videoId: String, token: String): JSONObject = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("playlistVideoRenderer", JSONObject().put("videoId", videoId))))
        .put("nextContinuationData", JSONObject().put("continuation", token))

    private fun response(shelf: JSONObject): JSONObject =
        JSONObject().put("continuationContents", JSONObject().put("playlistVideoListContinuation", shelf))
}
