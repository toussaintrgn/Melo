package org.francestudent.melo

import android.app.Application
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.QueueEditor
import org.francestudent.melo.playback.QueueEntry
import org.francestudent.melo.playback.toMediaItem
import org.francestudent.melo.playback.withStreamUri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QueueEditorTest {
    private val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext<Application>()).build()
    private val editor = QueueEditor(player)

    @After fun release() = player.release()

    /** Queue a, b, c, d, e. */
    private fun load(current: Int, order: List<Int>? = null) {
        player.setMediaItems("abcde".map { Track("$it", "$it", "").toMediaItem().withStreamUri() }, current, 0)
        if (order != null) {
            player.shuffleModeEnabled = true
            editor.setPlayOrder(order)
        }
    }

    private fun entry(index: Int) = QueueEntry(index, player.getMediaItemAt(index).toTrackId())
    private fun androidx.media3.common.MediaItem.toTrackId() = Track(mediaId, mediaId, "")
    private fun played() = editor.tracks().joinToString("") { it.id }
    private fun stored() = (0 until player.mediaItemCount).joinToString("") { player.getMediaItemAt(it).mediaId }

    @Test fun movesBothWays() {
        load(current = 0)
        assertTrue(editor.move(entry(1), entry(3)))
        assertEquals("acdbe", played())
        assertTrue(editor.move(entry(4), entry(1)))
        assertEquals("aecdb", played())
    }

    @Test fun shuffledMoveKeepsTheOriginalOrder() {
        load(current = 2, order = listOf(2, 4, 0, 3, 1))
        assertEquals("ceadb", played())
        assertTrue(editor.move(entry(1), entry(4)))
        assertEquals("cbead", played())
        assertTrue(editor.move(entry(1), entry(0)))
        assertEquals("ceabd", played())
        assertEquals("abcde", stored())
    }

    @Test fun outdatedEntryIsRefused() {
        load(current = 0)
        assertFalse(editor.move(QueueEntry(1, Track("z", "", "")), entry(2)))
        assertNull(editor.remove(QueueEntry(9, Track("a", "", ""))))
        assertEquals("abcde", played())
    }

    @Test fun removalCanBeUndone() {
        load(current = 0)
        val removal = editor.remove(entry(2))!!
        assertEquals("abde", played())
        editor.restore(removal)
        assertEquals("abcde", played())
    }

    @Test fun clearingKeepsPlayedTracks() {
        load(current = 1)
        val removal = editor.clearUpcoming()!!
        assertEquals("ab", played())
        assertNull(editor.clearUpcoming())
        editor.restore(removal)
        assertEquals("abcde", played())
        assertEquals(1, player.currentMediaItemIndex)
    }

    @Test fun shuffledClearingCanBeUndone() {
        load(current = 4, order = listOf(2, 4, 0, 3, 1))
        val removal = editor.clearUpcoming()!!
        assertEquals("ce", played())
        editor.restore(removal)
        assertEquals("ceadb", played())
        assertEquals("abcde", stored())
        assertEquals("e", player.currentMediaItem?.mediaId)
    }

    @Test fun restoredTrackStaysAfterTheCurrentOne() {
        load(current = 0)
        val removal = editor.remove(entry(1))!!
        player.seekToDefaultPosition(2)
        editor.restore(removal)
        assertEquals("acdbe", played())
    }

    @Test fun radioReplacesWhatFollows() {
        load(current = 2)
        editor.replaceUpcoming(listOf(Track(id = "x", title = "x", artistName = "x")))
        assertEquals("abcx", played())
    }

    @Test fun radioKeepsWhatWasPlayedInShuffledOrder() {
        load(current = 0, order = listOf(2, 4, 0, 3, 1))
        editor.replaceUpcoming(listOf(Track(id = "x", title = "x", artistName = "x")))
        assertEquals("ceax", played())
        assertEquals("ceax", stored())
    }
}

