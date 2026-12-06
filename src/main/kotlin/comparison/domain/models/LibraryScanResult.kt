package comparison.domain.models

/**
 * Result of scanning a music directory for all supported audio tracks regardless of lyric presence.
 *
 * @property rootPath Canonical path of the scanned directory.
 * @property totalTracks Total number of audio tracks found.
 * @property withLyricsCount Number of tracks that already have a sibling .lrc file.
 * @property withoutLyricsCount Number of tracks that do not yet have a sibling .lrc file.
 * @property items Ordered list of tracks represented as [ReportIssueItem] for seamless reuse in the comparator.
 */
data class LibraryScanResult(
    val rootPath: String,
    val totalTracks: Int,
    val withLyricsCount: Int,
    val withoutLyricsCount: Int,
    val items: List<ReportIssueItem>,
)
