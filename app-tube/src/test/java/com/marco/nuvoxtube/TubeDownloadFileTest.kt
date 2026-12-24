package com.marco.nuvoxtube

import com.marco.nuvox.data.DownloadedSong
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class TubeDownloadFileTest {
    @Rule @JvmField val files = TemporaryFolder()

    @Test fun legacyAudioAndVideoHaveDistinctWorkAndLibraryRecords() {
        val dir = files.newFolder()
        val audio = File(dir, "Tema - track.m4a").apply { writeText("audio") }
        val video = File(dir, "Tema - track.mp4").apply { writeText("video") }
        val current = DownloadedSong("track", "Tema", "Canal", "", audio.path, 1)
        val recovered = requireNotNull(current.legacyTubeSibling(dir))
        assertTrue(recovered.isVideo)
        assertEquals(video.canonicalPath, recovered.localPath)
        assertNotEquals(tubeDownloadWorkName("track", true), tubeDownloadWorkName("track", false))
    }

    @Test fun recognizesWebmAudioSiblingAlongsideVideo() {
        val dir = files.newFolder()
        val audioWebm = File(dir, "Tema - track.webm").apply { writeText("webm-audio") }
        val videoMp4 = File(dir, "Tema - track.mp4").apply { writeText("mp4-video") }
        val videoRecord = DownloadedSong("track", "Tema", "Canal", "", videoMp4.path, 1, isVideo = true)
        val recoveredAudio = requireNotNull(videoRecord.legacyTubeSibling(dir))
        assertFalse(recoveredAudio.isVideo)
        assertEquals(audioWebm.canonicalPath, recoveredAudio.localPath)
    }

    @Test fun failedRegistrationRollsBackOnlyTheNewFile() = runBlocking {
        val dir = files.newFolder()
        val destination = File(dir, "video.mp4")
        val staging = File(dir, "video.part").apply { writeText("new content") }
        val newResult = runCatching {
            publishTubeDownload(staging, destination) { throw IOException("database unavailable") }
        }
        assertTrue(newResult.exceptionOrNull() is IOException)
        assertFalse(destination.exists())

        destination.writeText("previous download")
        staging.writeText("retry content")
        val previousResult = runCatching {
            publishTubeDownload(staging, destination) { throw IOException("database unavailable") }
        }
        assertTrue(previousResult.exceptionOrNull() is IOException)
        assertEquals("previous download", destination.readText())
        assertEquals("retry content", staging.readText())
    }
}
