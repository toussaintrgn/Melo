package org.francestudent.melo

import org.francestudent.melo.data.BlindTest
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BlindTestTest {
    private fun track(id: String, title: String = "Titre $id", artist: String = "Artiste") =
        Track(id = id, title = title, artistName = artist)

    @Test fun playableDropsLiveBlankAndDuplicateTitles() {
        val tracks = listOf(
            track("1", "Été"),
            track("2", "ete"),
            track("3", "   "),
            track("radio.x", "Station"),
            track("4", "Hiver"),
        )
        assertEquals(listOf("1", "4"), BlindTest.playable(tracks).map { it.id })
    }

    @Test fun needsAtLeastFourPlayableTracks() {
        val three = (1..3).map { track("$it") }
        assertTrue(BlindTest.questions(three).isEmpty())
    }

    @Test fun questionsAreUniqueAndChoicesContainTheAnswer() {
        val tracks = (1..15).map { track("$it") }
        val questions = BlindTest.questions(tracks, count = 10, random = Random(42))
        assertEquals(10, questions.size)
        assertEquals(10, questions.map { it.answer.id }.toSet().size)
        for (question in questions) {
            assertEquals(4, question.choices.size)
            assertEquals(4, question.choices.map { it.id }.toSet().size)
            assertTrue(question.choices.any { it.id == question.answer.id })
            assertTrue(question.choices.all { choice -> tracks.any { it.id == choice.id } })
        }
        // Fewer playable titles than requested: one question each.
        assertEquals(5, BlindTest.questions(tracks.take(5), random = Random(1)).size)
    }

    @Test fun extractStartStaysInsideTheTrack() {
        assertEquals(60.0, BlindTest.extractStart(200.0, 15.0), 0.0001)
        assertEquals(2.0, BlindTest.extractStart(22.0, 15.0), 0.0001)
        assertEquals(0.0, BlindTest.extractStart(10.0, 15.0), 0.0001)
        assertEquals(0.0, BlindTest.extractStart(null, 15.0), 0.0001)
        assertEquals(0.0, BlindTest.extractStart(Double.NaN, 15.0), 0.0001)
    }
}
