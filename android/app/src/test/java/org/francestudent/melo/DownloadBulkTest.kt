package org.francestudent.melo

import org.francestudent.melo.data.DownloadStatus
import org.francestudent.melo.model.Track
import org.francestudent.melo.offline.autoDownloadCandidates
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadBulkTest {
    private fun track(id: String) = Track(id, "Title $id", "Artist")

    @Test fun autoDownloadSkipsKnownStatesAndNonDownloadableTracks() {
        val tracks = listOf(
            track("new"),
            track("done"),
            track("pending"),
            track("failed"),
            track("new"), // duplicate in the playlist
            track("radio.abc"),
            track("local-1"),
        )
        val states = mapOf(
            "done" to DownloadStatus.Done,
            "pending" to DownloadStatus.Pending,
            "failed" to DownloadStatus.Failed,
        )
        val missing = autoDownloadCandidates(tracks, states)
        assertEquals(listOf("new"), missing.map { it.id })
    }

    @Test fun autoDownloadKeepsEveryDownloadableTrackWhenNothingIsKnown() {
        val tracks = listOf(track("a"), track("b"))
        assertEquals(listOf("a", "b"), autoDownloadCandidates(tracks, emptyMap()).map { it.id })
    }
}
