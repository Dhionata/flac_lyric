package comparison.domain.ports

import comparison.domain.models.LibraryScanResult
import java.io.File

/**
 * Port for scanning a music library directory and producing all audio tracks
 * without filtering by lyric presence or sync issues.
 */
interface MusicLibraryScanner {
    /**
     * Recursively scans [rootDirectory] for all supported audio files and resolves
     * whether each track currently has a matching sibling `.lrc` file.
     */
    fun scan(rootDirectory: File): LibraryScanResult
}
