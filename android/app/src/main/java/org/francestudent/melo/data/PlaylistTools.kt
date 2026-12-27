package org.francestudent.melo.data

import org.francestudent.melo.model.Track
import java.text.Normalizer
import kotlin.math.roundToInt

/// Pure helpers for a local playlist: sorting, filtering and export. Port of the iOS `PlaylistTools`.
object PlaylistTools {
    enum class SortOrder { Custom, Title, Artist, Duration, RecentlyAdded }

    data class Row(val index: Int, val track: Track, val addedAt: Long)

    private val marks = Regex("""\p{Mn}+""")

    /** Lowercase and without accents, for the filter and the text comparison. */
    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()

    /**
     * Filters by title, artist or album (accents and case ignored), then sorts.
     * Sorting is stable: ties keep the playlist order.
     */
    fun arrange(rows: List<Row>, order: SortOrder, filter: String): List<Row> {
        val needle = filter.trim()
        val filtered = if (needle.isEmpty()) {
            rows
        } else {
            val folded = fold(needle)
            rows.filter { row ->
                listOf(row.track.title, row.track.artistName, row.track.albumTitle ?: "")
                    .any { fold(it).contains(folded) }
            }
        }
        if (order == SortOrder.Custom) return filtered.sortedBy { it.index }
        return filtered.sortedWith { a, b ->
            val result = compare(a, b, order)
            if (result != 0) result else a.index.compareTo(b.index)
        }
    }

    private fun compare(a: Row, b: Row, order: SortOrder): Int = when (order) {
        SortOrder.Custom -> 0
        SortOrder.Title -> text(a.track.title, b.track.title)
        SortOrder.Artist -> text(a.track.artistName, b.track.artistName).takeIf { it != 0 }
            ?: text(a.track.title, b.track.title)
        SortOrder.Duration -> {
            val first = a.track.durationSeconds ?: Int.MAX_VALUE
            val second = b.track.durationSeconds ?: Int.MAX_VALUE
            first.compareTo(second)
        }
        SortOrder.RecentlyAdded -> b.addedAt.compareTo(a.addedAt)
    }

    /** Case- and accent-insensitive order where numbers are compared by value ("2" before "10"). */
    private fun text(first: String, second: String): Int {
        val a = fold(first)
        val b = fold(second)
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = i
                while (endA < a.length && a[endA].isDigit()) endA++
                var endB = j
                while (endB < b.length && b[endB].isDigit()) endB++
                val numberA = a.substring(i, endA).trimStart('0').ifEmpty { "0" }
                val numberB = b.substring(j, endB).trimStart('0').ifEmpty { "0" }
                if (numberA.length != numberB.length) return numberA.length.compareTo(numberB.length)
                val byValue = numberA.compareTo(numberB)
                if (byValue != 0) return byValue
                i = endA
                j = endB
            } else {
                if (ca != cb) return ca.compareTo(cb)
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    // Export

    enum class ExportFormat(val fileExtension: String) {
        Text("txt"),
        Csv("csv"),
        YouTubeMusic("txt"),
    }

    /** Text that the import screen can read back (text list and CSV round-trip). */
    fun export(tracks: List<Track>, format: ExportFormat): String = when (format) {
        ExportFormat.Text -> tracks
            .joinToString("\n") { if (it.artistName.isEmpty()) it.title else "${it.artistName} - ${it.title}" } + "\n"
        ExportFormat.Csv -> {
            val header = "Track Name,Artist Name(s),Album Name,Duration (ms),YouTube ID"
            val lines = tracks.map { track ->
                listOf(
                    track.title,
                    track.artistName,
                    track.albumTitle ?: "",
                    track.durationSeconds?.let { (it * 1000.0).roundToInt().toString() } ?: "",
                    track.id,
                ).joinToString(",") { csvField(it) }
            }
            (listOf(header) + lines).joinToString("\n") + "\n"
        }
        ExportFormat.YouTubeMusic -> youtubeMusicLinks(tracks).joinToString("\n") + "\n"
    }

    /**
     * `watch_videos?video_ids=` opens an untitled queue on YouTube; it accepts 50 ids per link.
     * Files and live stations are left out: they are not on YouTube.
     */
    fun youtubeMusicLinks(tracks: List<Track>): List<String> =
        tracks.filter { it.shareUrl != null }.map { it.id }.chunked(50)
            .map { ids -> "https://www.youtube.com/watch_videos?video_ids=${ids.joinToString(",")}" }

    fun csvField(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == ';' || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    /** Safe file name for the share sheet. */
    fun fileName(name: String, format: ExportFormat): String {
        val cleaned = name.map { if (it in "/\\:?%*|\"<>") '-' else it }.joinToString("").trim()
        return "${cleaned.ifEmpty { "Playlist" }}.${format.fileExtension}"
    }
}
