package comparison.application.usecases

import comparison.domain.models.LibraryScanResult
import comparison.domain.ports.MusicLibraryScanner
import java.io.File
import services.Messages

/**
 * Use case to scan a music folder and list all audio tracks for direct review,
 * search, and editing in the web comparator without filtering by lyric presence.
 */
class ScanMusicLibraryUseCase(
    private val scanner: MusicLibraryScanner,
) {
    fun execute(directoryPath: String): LibraryScanResult {
        val trimmed = directoryPath.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(Messages.get("error.missing_music_dir"))
        }
        val dir = File(trimmed)
        if (!dir.exists() || !dir.isDirectory) {
            throw IllegalArgumentException(Messages.get("error.directory_not_found", trimmed))
        }
        if (!dir.canRead()) {
            throw IllegalArgumentException(Messages.get("error.read_permission", trimmed))
        }
        return scanner.scan(dir)
    }
}
