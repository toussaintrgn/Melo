package org.francestudent.melo

import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.QueueStore
import org.francestudent.melo.playback.SavedQueue
import org.francestudent.melo.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlaybackStateTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val queue = SavedQueue(
        tracks = listOf(
            Track("1", "Nuit \"étoilée\"", "Léa", "a1", "Horizons", "b1", 214, "https://example.org/1.jpg", true),
            Track("2", "Sans détails", "Nao"),
        ),
        index = 1,
        positionMs = 42_000,
        isShuffled = true,
        repeatMode = 2,
        order = listOf(1, 0),
    )

    @Test
    fun queueSurvivesAReopening() {
        val file = File(folder.root, "queue.json")
        QueueStore(file).write(queue.copy(index = 0))
        QueueStore(file).write(queue)
        assertEquals(queue, QueueStore(file).read())
    }

    @Test
    fun damagedQueueIsIgnored() {
        assertNull(QueueStore(File(folder.root, "missing.json")).read())
        assertNull(SavedQueue.fromJson(queue.toJson().dropLast(10)))
        assertNull(SavedQueue.fromJson(queue.copy(index = 2).toJson()))
        assertNull(SavedQueue.fromJson(queue.copy(tracks = emptyList(), index = 0).toJson()))
    }

    @Test
    fun invalidOrderIsIgnored() {
        val damaged = SavedQueue.fromJson(queue.copy(order = listOf(1, 1)).toJson())
        assertEquals(queue.copy(order = emptyList()), damaged)
    }

    @Test
    fun timerFadesOverTheLastSeconds() {
        val timer = SleepTimer(minutes = 1, startMs = 1_000)
        assertEquals(1f, timer.fadeFactor(1_000), 0f)
        assertEquals(0.5f, timer.fadeFactor(51_000), 0.001f)
        assertEquals(0f, timer.fadeFactor(70_000), 0f)
        assertEquals(0L, timer.remainingMs(70_000))
    }

    @Test
    fun endOfTrackHasNoDeadline() {
        val timer = SleepTimer(minutes = null, startMs = 0)
        assertNull(timer.deadlineMs)
        assertEquals(1f, timer.fadeFactor(1_000_000), 0f)
    }
}
