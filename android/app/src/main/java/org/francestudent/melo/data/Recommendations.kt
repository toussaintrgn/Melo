package org.francestudent.melo.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.francestudent.melo.model.ArtistPage
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.model.Track
import java.io.IOException
import kotlin.math.max
import kotlin.math.pow

/**
 * Picks what to recommend. Pure logic: the network calls are made by the home view model.
 * Port of the iOS `Recommender`.
 *
 * 1. [seeds]: the tracks that best describe the user's current taste, one per artist.
 * 2. The caller reads the radio (similar tracks) of each seed.
 * 3. [rank]: merges the radios, drops known songs and limits the tracks per artist.
 */
object Recommender {
    data class Play(val track: Track, val dateMs: Long)

    data class Seed(val track: Track, val score: Double)

    data class Radio(val seed: Seed, val tracks: List<Track>)

    data class Suggestion(val track: Track, val reason: String)

    /** A play loses half of its weight every two weeks. */
    const val HALF_LIFE_MS = 14L * 24 * 3600 * 1000
    const val LIKE_WEIGHT = 2.0
    /** Imported playlists count a little, so that recommendations work before the first plays. */
    const val PLAYLIST_WEIGHT = 0.3

    fun seeds(
        plays: List<Play>,
        favorites: List<Track>,
        playlistTracks: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 5,
    ): List<Seed> {
        val scores = HashMap<String, Double>()
        val tracks = LinkedHashMap<String, Track>()
        fun add(track: Track, weight: Double) {
            tracks.putIfAbsent(track.id, track)
            scores[track.id] = (scores[track.id] ?: 0.0) + weight
        }
        for (play in plays) {
            val age = max(0L, nowMs - play.dateMs).toDouble()
            add(play.track, 0.5.pow(age / HALF_LIFE_MS))
        }
        for (track in favorites) add(track, LIKE_WEIGHT)
        for (track in playlistTracks) add(track, PLAYLIST_WEIGHT)

        // The first position breaks ties, so that the result is stable.
        val ranked = tracks.keys.withIndex().sortedWith(
            compareByDescending<IndexedValue<String>> { scores[it.value] ?: 0.0 }.thenBy { it.index },
        )
        val artists = HashSet<String>()
        val result = ArrayList<Seed>()
        for (entry in ranked) {
            if (result.size >= limit) break
            val track = tracks[entry.value] ?: continue
            val artist = mainArtist(track.artistName).lowercase()
            if (artist.isEmpty() || !artists.add(artist)) continue
            result += Seed(track, scores[entry.value] ?: 0.0)
        }
        return result
    }

    fun rank(radios: List<Radio>, known: List<Track>, limit: Int = 24, perArtist: Int = 2): List<Suggestion> {
        val knownIds = known.map { it.id }.toSet()
        val knownSongs = known.map(::songKey).toSet()
        val best = max(radios.maxOfOrNull { it.seed.score } ?: 1.0, 0.0001)

        class Candidate(val track: Track, val order: Int) {
            var score = 0.0
            var bestPart = 0.0
            var reason = ""
        }
        val candidates = LinkedHashMap<String, Candidate>()
        for (radio in radios) {
            // Between 0.5 and 1: the favourite track must not hide the other tastes.
            val weight = 0.5 + 0.5 * radio.seed.score / best
            val seen = HashSet<String>()
            radio.tracks.forEachIndexed { position, track ->
                if (track.id in knownIds) return@forEachIndexed
                val key = songKey(track)
                if (key in knownSongs || !seen.add(key)) return@forEachIndexed
                val part = weight / (1 + 0.08 * position)
                val candidate = candidates[key] ?: Candidate(track, candidates.size).also { candidates[key] = it }
                candidate.score += part
                if (part > candidate.bestPart) {
                    candidate.bestPart = part
                    candidate.reason = mainArtist(radio.seed.track.artistName)
                }
            }
        }

        val perArtistCount = HashMap<String, Int>()
        val result = ArrayList<Suggestion>()
        val ordered = candidates.values.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.order })
        for (candidate in ordered) {
            if (result.size >= limit) break
            val artist = mainArtist(candidate.track.artistName).lowercase()
            val count = perArtistCount[artist] ?: 0
            if (count >= perArtist) continue
            perArtistCount[artist] = count + 1
            result += Suggestion(candidate.track, candidate.reason)
        }
        return result
    }

    /** One suggestion per artist the user has never played, liked or saved. */
    fun newArtists(suggestions: List<Suggestion>, known: List<Track>, limit: Int = 10): List<Track> {
        val seen = known.mapTo(HashSet()) { mainArtist(it.artistName).lowercase() }
        seen.add("")
        return suggestions.map { it.track }
            .filter { seen.add(mainArtist(it.artistName).lowercase()) }
            .take(limit)
    }

    /** Tracks by that artist, not already heard, at most 10. */
    fun discoveryTracks(tracks: List<Track>, artist: String, known: Set<String>): List<Track> {
        val wanted = TrackMatcher.normalize(artist)
        val seen = HashSet<String>()
        return tracks
            .filter { it.id !in known }
            .filter { TrackMatcher.normalize(it.artistName).contains(wanted) }
            .filter { seen.add(it.id) }
            .take(10)
    }

    /** "Daft Punk, Pharrell Williams" → "Daft Punk"; "A & B" → "A"; "A feat. B" → "A". */
    private val separators = listOf(",", " & ", " et ", " feat. ", " feat ", " ft. ", " x ", " • ")

    fun mainArtist(name: String): String {
        var result = name
        for (separator in separators) {
            val index = result.indexOf(separator, ignoreCase = true)
            if (index >= 0) result = result.substring(0, index)
        }
        return result.trim()
    }

    /** The same song often exists under several YouTube IDs (clip, album version…). */
    private fun songKey(track: Track): String =
        TrackMatcher.normalize(track.title) + "|" + mainArtist(track.artistName).lowercase()
}

/** Tracks and artists the user no longer wants in the recommendations. */
class RecommendationBlocklist(context: Context) {
    private val preferences = context.getSharedPreferences("recommendations", Context.MODE_PRIVATE)
    private val _trackIDs = MutableStateFlow<Set<String>>(preferences.getStringSet(KEY_TRACKS, emptySet()).orEmpty().toSet())
    val trackIDs: StateFlow<Set<String>> = _trackIDs.asStateFlow()
    private val _artists = MutableStateFlow<Set<String>>(preferences.getStringSet(KEY_ARTISTS, emptySet()).orEmpty().toSet())
    val artists: StateFlow<Set<String>> = _artists.asStateFlow()

    val isEmpty: Boolean get() = _trackIDs.value.isEmpty() && _artists.value.isEmpty()

    fun allows(track: Track): Boolean =
        track.id !in _trackIDs.value && key(track.artistName) !in _artists.value

    fun allowsArtist(name: String): Boolean = key(name) !in _artists.value

    fun block(track: Track) {
        _trackIDs.value = _trackIDs.value + track.id
        save()
    }

    fun blockArtist(track: Track) {
        val key = key(track.artistName)
        if (key.isEmpty()) return
        _artists.value = _artists.value + key
        save()
    }

    fun clear() {
        _trackIDs.value = emptySet()
        _artists.value = emptySet()
        save()
    }

    private fun save() {
        val editor = preferences.edit()
        editor.putStringSet(KEY_TRACKS, _trackIDs.value.toSet())
        editor.putStringSet(KEY_ARTISTS, _artists.value.toSet())
        editor.apply()
    }

    private fun key(name: String) = TrackMatcher.normalize(Recommender.mainArtist(name))

    private companion object {
        const val KEY_TRACKS = "blockedTracks"
        const val KEY_ARTISTS = "blockedArtists"
    }
}

/** Artists followed by the user and the releases found since they were followed. */
class FollowedArtists(context: Context) {
    data class Release(val album: SearchItem.Album, val foundAt: Long)

    private data class Entry(val id: String, val name: String, val knownReleaseIds: Set<String>)

    private val preferences = context.getSharedPreferences("followed_artists", Context.MODE_PRIVATE)
    private var entries: List<Entry> = readEntries()
    private val _releases = MutableStateFlow(readReleases())
    val releases: StateFlow<List<Release>> = _releases.asStateFlow()
    private val _followedIds = MutableStateFlow(entries.map { it.id }.toSet())
    val followedIds: StateFlow<Set<String>> = _followedIds.asStateFlow()

    fun isFollowing(artistId: String): Boolean = entries.any { it.id == artistId }

    fun toggle(page: ArtistPage) {
        val id = page.artist.id
        if (isFollowing(id)) {
            val known = entries.firstOrNull { it.id == id }?.knownReleaseIds.orEmpty()
            entries = entries.filterNot { it.id == id }
            _releases.value = _releases.value.filterNot { it.album.id in known }
        } else {
            entries = entries + Entry(id, page.artist.name, albumsOf(page).map { it.id }.toSet())
        }
        publish()
    }

    /**
     * Reads the page of every followed artist, a few times a day at most.
     * Network failures are ignored: the next opening tries again.
     */
    suspend fun refresh(client: InnerTubeClient, nowMs: Long = System.currentTimeMillis(), force: Boolean = false) {
        if (entries.isEmpty()) return
        if (!force) {
            val last = preferences.getLong(KEY_CHECKED_AT, 0L)
            if (last > 0 && nowMs - last < CHECK_INTERVAL_MS) return
        }
        var reachedOne = false
        for (id in entries.map { it.id }) {
            val page = try {
                client.artist(id)
            } catch (_: IOException) {
                continue
            }
            currentCoroutineContext().ensureActive()
            reachedOne = true
            add(page, id, nowMs)
        }
        // Offline: try again at the next opening.
        if (!reachedOne) return
        _releases.value = _releases.value.filter { nowMs - it.foundAt <= RELEASE_LIFETIME_MS }
        preferences.edit { putLong(KEY_CHECKED_AT, nowMs) }
        publish()
    }

    private fun add(page: ArtistPage, artistId: String, nowMs: Long) {
        // The user may have stopped following during the request.
        val index = entries.indexOfFirst { it.id == artistId }
        if (index < 0) return
        val entry = entries[index]
        val known = entry.knownReleaseIds.toMutableSet()
        val found = mutableListOf<Release>()
        for (album in albumsOf(page)) {
            if (known.add(album.id)) {
                val filled = if (album.artistName.isEmpty()) album.copy(artistName = entry.name) else album
                found += Release(filled, nowMs)
            }
        }
        if (found.isEmpty()) return
        entries = entries.toMutableList().also { it[index] = entry.copy(knownReleaseIds = known) }
        // Each new release is put on top, like on iOS.
        _releases.value = found.reversed() + _releases.value
    }

    private fun publish() {
        _followedIds.value = entries.map { it.id }.toSet()
        save()
    }

    private fun save() {
        val root = buildJsonObject {
            putJsonArray("entries") {
                for (entry in entries) {
                    addJsonObject {
                        put("id", entry.id)
                        put("name", entry.name)
                        putJsonArray("knownReleaseIDs") { entry.knownReleaseIds.forEach { add(it) } }
                    }
                }
            }
            putJsonArray("releases") {
                for (release in _releases.value) {
                    addJsonObject {
                        put(
                            "album",
                            buildJsonObject {
                                put("id", release.album.id)
                                put("title", release.album.title)
                                put("artistName", release.album.artistName)
                                put("year", release.album.year)
                                put("artworkUrl", release.album.artworkUrl)
                            },
                        )
                        put("foundAt", release.foundAt)
                    }
                }
            }
        }
        preferences.edit { putString(KEY, root.toString()) }
    }

    private fun savedRoot(): JsonObject? = runCatching {
        Json.parseToJsonElement(preferences.getString(KEY, null) ?: return null).jsonObject
    }.getOrNull()

    private fun readEntries(): List<Entry> {
        val root = savedRoot() ?: return emptyList()
        return (root["entries"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj["id"].text() ?: return@mapNotNull null
            val name = obj["name"].text().orEmpty()
            val known = (obj["knownReleaseIDs"] as? JsonArray)
                ?.mapNotNull { it.text() }?.toSet().orEmpty()
            Entry(id, name, known)
        }.orEmpty()
    }

    private fun readReleases(): List<Release> {
        val root = savedRoot() ?: return emptyList()
        return (root["releases"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val album = obj["album"] as? JsonObject ?: return@mapNotNull null
            val id = album["id"].text() ?: return@mapNotNull null
            Release(
                SearchItem.Album(
                    id = id,
                    title = album["title"].text().orEmpty(),
                    artistName = album["artistName"].text().orEmpty(),
                    year = album["year"].text(),
                    artworkUrl = album["artworkUrl"].text(),
                ),
                foundAt = obj["foundAt"].text()?.toLongOrNull() ?: 0L,
            )
        }.orEmpty()
    }

    private fun JsonElement?.text(): String? =
        (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private fun albumsOf(page: ArtistPage): List<SearchItem.Album> =
        page.sections.flatMap { it.items }.filterIsInstance<SearchItem.Album>()

    companion object {
        const val CHECK_INTERVAL_MS = 6L * 3600 * 1000
        /** How long a release stays on the home page. */
        const val RELEASE_LIFETIME_MS = 30L * 24 * 3600 * 1000
        private const val KEY = "followedArtists"
        private const val KEY_CHECKED_AT = "checkedAt"
    }
}
