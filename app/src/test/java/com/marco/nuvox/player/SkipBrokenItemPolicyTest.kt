package com.marco.nuvox.player

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SkipBrokenItemPolicyTest {

    private class FakePlayerState(
        val items: MutableList<String>,
        var playWhenReady: Boolean = true
    ) {
        var prepareCount = 0
        var playCount = 0

        fun asPlayer(): Player {
            return Proxy.newProxyInstance(
                Player::class.java.classLoader,
                arrayOf(Player::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "getMediaItemCount" -> items.size
                    "getMediaItemAt" -> {
                        val id = items[args[0] as Int]
                        MediaItem.Builder().setMediaId(id).build()
                    }
                    "removeMediaItem" -> {
                        items.removeAt(args[0] as Int)
                        Unit
                    }
                    "getPlayWhenReady" -> playWhenReady
                    "prepare" -> {
                        prepareCount++
                        Unit
                    }
                    "play" -> {
                        playWhenReady = true
                        playCount++
                        Unit
                    }
                    else -> when (method.returnType) {
                        Boolean::class.javaPrimitiveType -> false
                        Int::class.javaPrimitiveType -> 0
                        Long::class.javaPrimitiveType -> 0L
                        Float::class.javaPrimitiveType -> 1f
                        else -> null
                    }
                }
            } as Player
        }
    }

    @Test
    fun retriesSwitchableStreamErrorsAndClearsRejectionsOnPlaybackReady() {
        val rejected = mutableListOf<String>()
        val recovered = mutableListOf<String>()
        val policy = SkipBrokenItemPolicy(
            maxConsecutiveSkips = 3,
            maxUrlRetries = 2,
            onStreamRejected = { rejected += it },
            onStreamRecovered = { recovered += it }
        )
        val fake = FakePlayerState(mutableListOf("song-1", "song-2"))
        val player = fake.asPlayer()

        policy.onErrorCode(
            player = player,
            failedIndex = 0,
            errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS"
        )
        assertEquals(listOf("song-1"), rejected)
        assertEquals(1, fake.prepareCount)
        assertEquals(listOf("song-1", "song-2"), fake.items)

        policy.onPlaybackReady("song-1")
        assertEquals(listOf("song-1"), recovered)
    }

    @Test
    fun skippingBrokenItemRespectsPausedState() {
        val policy = SkipBrokenItemPolicy(
            maxConsecutiveSkips = 3,
            maxUrlRetries = 0,
            onStreamRejected = {},
            onStreamRecovered = {}
        )
        val pausedState = FakePlayerState(mutableListOf("broken", "next"), playWhenReady = false)
        val pausedPlayer = pausedState.asPlayer()

        policy.onErrorCode(
            player = pausedPlayer,
            failedIndex = 0,
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        )
        assertEquals(listOf("next"), pausedState.items)
        assertEquals(1, pausedState.prepareCount)
        assertEquals(0, pausedState.playCount)
        assertFalse(pausedState.playWhenReady)

        val playingState = FakePlayerState(mutableListOf("broken", "next"), playWhenReady = true)
        policy.onErrorCode(
            player = playingState.asPlayer(),
            failedIndex = 0,
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        )
        assertEquals(listOf("next"), playingState.items)
        assertEquals(1, playingState.playCount)
        assertTrue(playingState.playWhenReady)
    }
}
