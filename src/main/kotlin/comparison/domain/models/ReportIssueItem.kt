package comparison.domain.models

import java.io.File

/**
 * Represents a single track entry parsed from an issues report.
 *
 * @property id Sequential identifier for UI referencing.
 * @property fileName Name of the .lrc file.
 * @property lyricFile The local .lrc file on disk.
 * @property audioFile The corresponding audio file (.flac) on disk, if located.
 * @property issues List of issues flagged for this track.
 * @property status Current resolution status ("PENDING", "SAVED_LRCLIB", "KEPT_LOCAL").
 * @property hasLyric Whether a sibling .lrc file currently exists on disk.
 * @property relativePath Relative path inside the scanned library root (using '/'), if applicable.
 */
data class ReportIssueItem(
    val id: Int,
    val fileName: String,
    val lyricFile: File,
    val audioFile: File?,
    val issues: List<String>,
    var status: String = "PENDING",
    var hasLyric: Boolean = lyricFile.exists(),
    val relativePath: String = "",
)
