package comparison.infrastructure.io

import comparison.domain.models.LibraryScanResult
import comparison.domain.models.ReportIssueItem
import comparison.domain.ports.MusicLibraryScanner
import java.io.File
import models.AudioConfig

/**
 * Single-pass O(N) implementation of [MusicLibraryScanner] that discovers all supported audio tracks
 * under a directory and matches sibling `.lrc` files via an in-memory hash map (avoiding per-file
 * filesystem existence/canonicalization syscalls).
 */
class MusicLibraryScannerImpl : MusicLibraryScanner {

    private val supportedExtensions = AudioConfig.supportedExtensions

    override fun scan(rootDirectory: File): LibraryScanResult {
        val canonicalRoot = rootDirectory.canonicalFile
        val audioFiles = ArrayList<File>()
        val lrcByKey = HashMap<Pair<String, String>, File>()

        canonicalRoot.walkTopDown().forEach { file ->
            if (!file.isFile) return@forEach
            val ext = file.extension.lowercase()
            when {
                ext == "lrc" -> {
                    val key = (file.parentFile?.path ?: "") to file.nameWithoutExtension.lowercase()
                    lrcByKey.putIfAbsent(key, file)
                }
                ext in supportedExtensions -> {
                    audioFiles.add(file)
                }
            }
        }

        val sortedAudio = audioFiles
            .map { file ->
                val relPath = file.relativeTo(canonicalRoot).path.replace('\\', '/')
                file to relPath
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.second })

        var withLyricsCount = 0
        var withoutLyricsCount = 0

        val items = ArrayList<ReportIssueItem>(sortedAudio.size)
        sortedAudio.forEachIndexed { index, (audioFile, relPath) ->
            val key = (audioFile.parentFile?.path ?: "") to audioFile.nameWithoutExtension.lowercase()
            val existingLrc = lrcByKey[key]
            val hasLyric = existingLrc != null
            if (hasLyric) {
                withLyricsCount++
            } else {
                withoutLyricsCount++
            }
            val lyricFile = existingLrc ?: File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
            items.add(
                ReportIssueItem(
                    id = index + 1,
                    fileName = audioFile.name,
                    lyricFile = lyricFile,
                    audioFile = audioFile,
                    issues = emptyList(),
                    status = "PENDING",
                    hasLyric = hasLyric,
                    relativePath = relPath
                )
            )
        }

        return LibraryScanResult(
            rootPath = canonicalRoot.path,
            totalTracks = items.size,
            withLyricsCount = withLyricsCount,
            withoutLyricsCount = withoutLyricsCount,
            items = items
        )
    }
}
