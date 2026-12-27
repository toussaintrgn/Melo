package org.francestudent.melo

import org.francestudent.melo.data.ImportMatch
import org.francestudent.melo.data.ImportPlanner
import org.francestudent.melo.data.ImportSource
import org.francestudent.melo.data.ImportedTrack
import org.francestudent.melo.data.MatchCache
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

class ImportEnhancementsTest {
    private fun track(id: String, title: String = "Title $id", artist: String = "Artist $id") =
        Track(id, title, artist)

    private fun temporaryFile(): File {
        val directory = File(System.getProperty("java.io.tmpdir") ?: ".", "melo-import-" + UUID.randomUUID())
        directory.mkdirs()
        return File(directory, "match-cache.json")
    }

    @Test fun cacheKeyIgnoresCaseAccentsAndNoise() {
        val a = ImportedTrack(title = "One More Time - Remastered 2021", artist = "DAFT PUNK")
        val b = ImportedTrack(title = "one more time", artist = "Daft Punk")
        val accented = ImportedTrack(title = "Déjà vu", artist = "Édith")
        assertEquals(MatchCache.key(a), MatchCache.key(b))
        assertEquals(MatchCache.key(accented), MatchCache.key(ImportedTrack("deja vu", "edith")))
    }

    @Test fun persistsAndReloads() {
        val file = temporaryFile()
        try {
            val cache = MatchCache(file)
            val wanted = ImportedTrack("One More Time", "Daft Punk")
            val found = track("yt1", "One More Time", "Daft Punk").copy(durationSeconds = 320, artworkUrl = "https://a.b/c")
            cache.store(found, 0.9, wanted, at = 42L)
            cache.persist()

            val reloaded = MatchCache(file)
            val hit = reloaded.lookup(ImportedTrack("One more time", "daft punk"))
            assertEquals(found, hit?.track)
            assertEquals(0.9, hit?.score ?: 0.0, 1e-9)
            assertEquals(42L, hit?.savedAt)
            assertEquals(1, reloaded.count)
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }

    @Test fun oldestEntriesAreDroppedOverTheLimit() {
        val cache = MatchCache(null, limit = 2)
        val found = track("x")
        for (i in 0..2) cache.store(found, 1.0, ImportedTrack("T$i", "A"), at = i.toLong())
        assertEquals(2, cache.count)
        assertNull(cache.lookup(ImportedTrack("T0", "A")))
        assertNotNull(cache.lookup(ImportedTrack("T1", "A")))
        assertNotNull(cache.lookup(ImportedTrack("T2", "A")))
    }

    @Test fun clearEmptiesMemoryAndFile() {
        val file = temporaryFile()
        try {
            val cache = MatchCache(file)
            cache.store(track("id"), 0.8, ImportedTrack("A", "B"))
            cache.persist()
            cache.clear()
            assertEquals(0, cache.count)
            assertNull(cache.lookup(ImportedTrack("A", "B")))
            assertEquals(0, MatchCache(file).count)
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }

    @Test fun missingTracksSkipsExistingAndDuplicates() {
        val a = track("a")
        val b = track("b")
        val c = track("c")
        assertEquals(listOf(a, c), ImportPlanner.missingTracks(listOf(a, b, a, c, c), setOf("b")))
        assertEquals(listOf(a, b), ImportPlanner.missingTracks(listOf(a, b), emptySet()))
        assertTrue(ImportPlanner.missingTracks(listOf(a), setOf("a")).isEmpty())
    }

    @Test fun matchedTracksKeepsSourceOrderAndDropsFailedRows() {
        val matches = listOf(
            ImportMatch(ImportedTrack("A", ""), track("1"), 1.0),
            ImportMatch(ImportedTrack("B", ""), null, 0.0, failed = true),
            ImportMatch(ImportedTrack("C", ""), track("2"), 0.5, fromCache = true),
        )
        assertEquals(listOf("1", "2"), ImportPlanner.matchedTracks(matches).map { it.id })
        assertFalse(matches[0].failed)
        assertFalse(matches[0].fromCache)
        assertTrue(matches[2].fromCache)
        assertTrue(matches[2].isUnsure)
    }

    @Test fun onlyLinksAreStoredAsSourceLinks() {
        val source = ImportSource.detect("https://open.spotify.com/playlist/37i9")!!
        assertTrue(source.isLink)
        val text = ImportSource.detect("Daft Punk - One More Time")!!
        assertFalse(text.isLink)
    }
}
