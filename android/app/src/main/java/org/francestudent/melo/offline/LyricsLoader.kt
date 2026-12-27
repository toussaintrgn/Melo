package org.francestudent.melo.offline

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.francestudent.melo.data.Lyrics
import org.francestudent.melo.data.LyricsService
import org.francestudent.melo.model.Track

/** Lyrics saved with a download first, LRCLIB otherwise. */
class LyricsLoader(private val files: OfflineFiles, private val service: LyricsService = LyricsService()) {
    /** Null when nobody wrote the lyrics of [track]. */
    suspend fun load(track: Track): Lyrics? = withContext(Dispatchers.IO) {
        val record = files.lyrics(track.id) ?: service.find(track)?.also { files.saveLyrics(track.id, it) }
        record?.lyrics
    }
}
