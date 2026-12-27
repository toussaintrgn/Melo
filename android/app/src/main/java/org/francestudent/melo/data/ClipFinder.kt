package org.francestudent.melo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.model.Track
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Finds the music video of a track and the address of its video stream.
 *
 * Most YouTube Music songs are "audio" uploads, whose video is only the cover. Their real clip
 * is another video, which has to be searched. Port of the iOS `ClipFinder`.
 */
class ClipFinder(private val client: InnerTubeClient, private val resolver: StreamResolver) {
    /** Clip of each track already searched. An empty string means that there is none. */
    private val found = ConcurrentHashMap<String, String>()

    /** HLS address of the clip, or `null` when the track has none. */
    suspend fun manifest(track: Track): String? {
        if (ClipMatcher.isVideo(track)) {
            return withContext(Dispatchers.IO) { resolver.videoManifest(track.id) }
        }
        val known = found[track.id]
        if (known != null) return known.ifEmpty { null }
        val result = client.search("${track.artistName} ${track.title}", SearchCategory.Videos)
        val videos = result.items.filterIsInstance<SearchItem.Song>().map { it.track }
        val clip = ClipMatcher.best(videos, track)
        found[track.id] = clip?.id ?: ""
        if (clip == null) return null
        return withContext(Dispatchers.IO) { resolver.videoManifest(clip.id) }
    }
}

/** Chooses the clip of a song among search results. Pure rules, unit-tested, same as iOS. */
object ClipMatcher {
    const val MINIMUM_SCORE = 0.7

    /** Beyond this difference in length, the picture would not follow the song at all. */
    const val MAXIMUM_GAP_SECONDS = 30.0

    /** Versions that are refused, unless the song itself is one of them. */
    private val otherVersions = setOf(
        "live", "cover", "karaoke", "remix", "reaction", "instrumental", "nightcore", "slowed", "sped",
        "lyrics", "lyric", "paroles", "audio", "visualizer",
    )

    private val brackets = Regex("""\s*[\(\[][^\)\]]*[\)\]]""")

    /** Covers of songs are square images of Google's servers; those of videos come from `ytimg.com`. */
    fun isVideo(track: Track): Boolean {
        val host = track.artworkUrl?.let { runCatching { URI(it).host }.getOrNull() } ?: return false
        return host.lowercase().endsWith("ytimg.com")
    }

    fun best(videos: List<Track>, song: Track): Track? {
        val wanted = ImportedTrack(
            title = withoutBrackets(song.title),
            artist = song.artistName,
            durationSeconds = song.durationSeconds?.toDouble(),
        )
        val allowed = words(song.title)
        val scored = videos.take(10).mapNotNull { video ->
            val videoDuration = video.durationSeconds
            val songDuration = song.durationSeconds
            if (videoDuration != null && songDuration != null &&
                abs(videoDuration - songDuration) > MAXIMUM_GAP_SECONDS
            ) {
                return@mapNotNull null
            }
            if (!(words(video.title) intersect otherVersions).all { it in allowed }) return@mapNotNull null
            val candidate = video.copy(title = withoutBrackets(video.title))
            val score = TrackMatcher.score(candidate, wanted)
            if (score >= MINIMUM_SCORE) video to score else null
        }
        return scored.maxByOrNull { it.second }?.first
    }

    /** "Title (Official Video) [4K]" → "Title". */
    fun withoutBrackets(title: String): String {
        val short = brackets.replace(title, "").trim()
        return short.ifEmpty { title }
    }

    private fun words(title: String): Set<String> =
        title.lowercase().split(Regex("[^\\p{Alnum}]+")).filter { it.isNotEmpty() }.toSet()
}
