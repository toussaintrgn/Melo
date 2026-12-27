package org.francestudent.melo.data

import java.text.Collator
import java.util.Locale

/** Order of the playlists in the library. Pinned ones always come first. */
enum class LibraryOrder {
    Recent, Created, Name, TrackCount;

    fun arrange(playlists: List<PlaylistSummary>): List<PlaylistSummary> {
        val collator = Collator.getInstance(Locale.getDefault())
        return playlists.sortedWith { first, second ->
            if (first.isPinned != second.isPinned) return@sortedWith if (first.isPinned) -1 else 1
            when (this) {
                Recent -> second.updatedAt.compareTo(first.updatedAt)
                Created -> second.createdAt.compareTo(first.createdAt)
                Name -> collator.compare(first.name, second.name)
                TrackCount -> second.trackCount.compareTo(first.trackCount)
            }
        }
    }
}

/** Names of the folders in use. A folder exists as long as it contains a playlist. */
fun folders(playlists: List<PlaylistSummary>): List<String> =
    playlists.mapNotNull { it.folder }.distinct().sortedWith(Collator.getInstance(Locale.getDefault()))
