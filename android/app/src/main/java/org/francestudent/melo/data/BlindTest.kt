package org.francestudent.melo.data

import org.francestudent.melo.model.Track
import java.text.Normalizer
import kotlin.random.Random

/// Question of the blind test.
data class BlindTestQuestion(val answer: Track, val choices: List<Track>)

/// Rules of the blind test (pure logic, no audio). Port of the iOS `BlindTest`.
object BlindTest {
    const val CHOICE_COUNT = 4
    const val QUESTION_COUNT = 10

    private val marks = Regex("""\p{Mn}+""")

    /** Tracks that can be told apart by their title. */
    fun playable(tracks: List<Track>): List<Track> {
        val titles = mutableSetOf<String>()
        return tracks.filter { track ->
            val title = Normalizer.normalize(track.title, Normalizer.Form.NFD).replace(marks, "").lowercase().trim()
            !track.isLive && title.isNotEmpty() && titles.add(title)
        }
    }

    /** Never the same answer twice. Empty when there are not enough different titles. */
    fun questions(
        tracks: List<Track>,
        count: Int = QUESTION_COUNT,
        random: Random = Random.Default,
    ): List<BlindTestQuestion> {
        val pool = playable(tracks)
        if (pool.size < CHOICE_COUNT) return emptyList()
        return pool.shuffled(random).take(count).map { answer ->
            val others = pool.filter { it.id != answer.id }.shuffled(random).take(CHOICE_COUNT - 1)
            BlindTestQuestion(answer, (others + answer).shuffled(random))
        }
    }

    /** Where the extract starts: after the intro, and far enough from the end. */
    fun extractStart(durationSeconds: Double?, lengthSeconds: Double): Double {
        val duration = durationSeconds?.takeIf { it.isFinite() } ?: return 0.0
        return maxOf(0.0, minOf(duration * 0.3, duration - lengthSeconds - 5))
    }
}
