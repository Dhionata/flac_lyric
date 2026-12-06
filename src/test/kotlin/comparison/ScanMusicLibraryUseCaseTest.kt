package comparison

import comparison.application.usecases.ScanMusicLibraryUseCase
import comparison.infrastructure.io.MusicLibraryScannerImpl
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ScanMusicLibraryUseCaseTest {

    private val useCase = ScanMusicLibraryUseCase(MusicLibraryScannerImpl())

    @Test
    fun `scan returns all audio tracks with and without lrc, ignores non-audio files, and sorts deterministically`(
        @TempDir tempDir: File
    ) {
        val artistA = File(tempDir, "Artist A/Album 1").apply { mkdirs() }
        val artistB = File(tempDir, "Artist B/Album 2").apply { mkdirs() }

        val songWithLrc = File(artistB, "Artist B - Beta.flac").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val siblingLrc = File(artistB, "Artist B - Beta.lrc").apply { writeText("[00:05.00] Existing verse") }

        val songWithoutLrc = File(artistA, "Artist A - Alpha.mp3").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val songCaseInsensitiveLrc = File(artistA, "Artist A - Gamma.flac").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        File(artistA, "artist a - gamma.LRC").apply { writeText("[00:10.00] Case insensitive match") }

        // Non-audio files that must be ignored
        File(artistA, "cover.jpg").apply { writeBytes(byteArrayOf(0)) }
        File(artistB, "notes.txt").apply { writeText("ignore me") }
        File(tempDir, "orphan.lrc").apply { writeText("[00:01.00] Orphan lyric") }

        val result = useCase.execute(tempDir.absolutePath)

        assertEquals(tempDir.canonicalPath, result.rootPath)
        assertEquals(3, result.totalTracks)
        assertEquals(2, result.withLyricsCount)
        assertEquals(1, result.withoutLyricsCount)
        assertEquals(3, result.items.size)

        // Sorted case-insensitively by relativePath using '/'
        val first = result.items[0]
        assertEquals(1, first.id)
        assertEquals(songWithoutLrc.name, first.fileName)
        assertEquals("Artist A/Album 1/Artist A - Alpha.mp3", first.relativePath)
        assertFalse(first.hasLyric)
        assertEquals(File(artistA, "Artist A - Alpha.lrc").canonicalPath, first.lyricFile.canonicalPath)
        assertEquals(songWithoutLrc.canonicalPath, first.audioFile?.canonicalPath)
        assertTrue(first.issues.isEmpty())
        assertEquals("PENDING", first.status)

        val second = result.items[1]
        assertEquals(2, second.id)
        assertEquals(songCaseInsensitiveLrc.name, second.fileName)
        assertEquals("Artist A/Album 1/Artist A - Gamma.flac", second.relativePath)
        assertTrue(second.hasLyric)
        assertTrue(second.issues.isEmpty())

        val third = result.items[2]
        assertEquals(3, third.id)
        assertEquals(songWithLrc.name, third.fileName)
        assertEquals("Artist B/Album 2/Artist B - Beta.flac", third.relativePath)
        assertTrue(third.hasLyric)
        assertEquals(siblingLrc.canonicalPath, third.lyricFile.canonicalPath)
        assertTrue(third.issues.isEmpty())
    }

    @Test
    fun `execute throws IllegalArgumentException for blank or missing directory`(@TempDir tempDir: File) {
        assertThrows(IllegalArgumentException::class.java) {
            useCase.execute("   ")
        }

        val nonExistent = File(tempDir, "does-not-exist")
        assertThrows(IllegalArgumentException::class.java) {
            useCase.execute(nonExistent.absolutePath)
        }

        val regularFile = File(tempDir, "not-a-dir.txt").apply { writeText("hi") }
        assertThrows(IllegalArgumentException::class.java) {
            useCase.execute(regularFile.absolutePath)
        }
    }
}
