package org.francestudent.melo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.Recommender
import org.francestudent.melo.data.SearchCategory
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import java.io.IOException

/** "Mix Daft Punk": songs of similar artists around a favourite track. */
data class HomeMix(val artist: String, val tracks: List<Track>) {
    val subtitle: String
        get() {
            val seen = linkedSetOf(artist)
            return tracks.map { Recommender.mainArtist(it.artistName) }
                .filter { it.isNotEmpty() && seen.add(it) }
                .take(3).joinToString(", ")
        }

    val artworkUrls: List<String>
        get() = tracks.mapNotNull { it.artworkUrl }.distinct().take(4)
}

/** "Parce que tu écoutes X": fresh songs of an artist the user likes. */
data class Discovery(val artist: String, val tracks: List<Track>)

data class HomeUiState(
    val forYou: List<Recommender.Suggestion> = emptyList(),
    val mixes: List<HomeMix> = emptyList(),
    val newArtists: List<Track> = emptyList(),
    val discoveries: List<Discovery> = emptyList(),
    val isLoadingRecommendations: Boolean = false,
    val recommendationsFailed: Boolean = false,
    val isLoadingDiscoveries: Boolean = false,
)

/** Recommendations and discoveries of the home page, built from the user's own listening. */
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val library = graph.library
    private val source = graph.innerTube
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var recommendedAt: Long? = null
    private var lastTrigger: String? = null
    private var loadedFor: List<String> = emptyList()

    /** Loads the radios of the user's key tracks, then ranks the result. Automatic at most every 30 min. */
    fun loadRecommendations(force: Boolean = false, trigger: String = "") {
        viewModelScope.launch {
            val current = _state.value
            val fresh = recommendedAt?.let { System.currentTimeMillis() - it < RECOMMENDATION_LIFETIME } == true
            if (!force && current.forYou.isNotEmpty() && fresh && trigger == lastTrigger) return@launch
            val plays = library.allHistory()
            val favorites = library.allFavorites()
            val playlistTracks = library.savedTracks()
            val seeds = Recommender.seeds(
                plays.map { Recommender.Play(it.track, it.playedAt) },
                favorites.map { it.track },
                playlistTracks,
            )
            if (seeds.isEmpty()) {
                _state.value = _state.value.copy(forYou = emptyList(), mixes = emptyList(), newArtists = emptyList())
                recommendedAt = System.currentTimeMillis()
                lastTrigger = trigger
                return@launch
            }
            _state.value = _state.value.copy(isLoadingRecommendations = true, recommendationsFailed = false)
            val radios = coroutineScope {
                seeds.map { seed ->
                    async {
                        val tracks = try {
                            source.radio(seed.track.id)
                        } catch (_: IOException) {
                            emptyList()
                        } catch (_: DecodingException) {
                            emptyList()
                        }
                        if (tracks.isEmpty()) null else Recommender.Radio(seed, tracks)
                    }
                }.awaitAll()
            }.filterNotNull()
            if (radios.isEmpty()) {
                // The previous recommendations stay on screen.
                _state.value = _state.value.copy(isLoadingRecommendations = false, recommendationsFailed = true)
                return@launch
            }
            val known = plays.map { it.track } + favorites.map { it.track } + playlistTracks
            val suggestions = withContext(Dispatchers.Default) { Recommender.rank(radios, known) }
            val artists = withContext(Dispatchers.Default) { Recommender.newArtists(suggestions, known) }
            val mixes = radios.map { radio ->
                val seen = linkedSetOf(radio.seed.track.id)
                val others = radio.tracks.filter { seen.add(it.id) }
                HomeMix(Recommender.mainArtist(radio.seed.track.artistName), listOf(radio.seed.track) + others)
            }
            _state.value = _state.value.copy(
                forYou = suggestions, newArtists = artists, mixes = mixes,
                isLoadingRecommendations = false, recommendationsFailed = false,
            )
            recommendedAt = System.currentTimeMillis()
            lastTrigger = trigger
        }
    }

    /** Fresh tracks of the 2 most listened artists, never played yet. */
    fun loadDiscoveries(force: Boolean = false) {
        viewModelScope.launch {
            val history = library.history().first().map { it.track }
            val favorites = library.favorites().first()
            val playlists = library.playlists().first()
            val top = HomeContent(history, favorites, playlists).artists.take(2).map { it.name }
            if (top.isEmpty()) {
                _state.value = _state.value.copy(discoveries = emptyList())
                return@launch
            }
            if (!force && top == loadedFor) return@launch
            loadedFor = top
            _state.value = _state.value.copy(isLoadingDiscoveries = true)
            val known = (history.map { it.id } + favorites.map { it.id }).toSet()
            val result = top.map { artist ->
                val tracks = try {
                    source.search(artist, SearchCategory.Songs).tracks
                } catch (_: IOException) {
                    emptyList()
                } catch (_: DecodingException) {
                    emptyList()
                }
                val fresh = Recommender.discoveryTracks(tracks, artist, known)
                if (fresh.size >= 3) Discovery(artist, fresh) else null
            }.filterNotNull()
            _state.value = _state.value.copy(discoveries = result, isLoadingDiscoveries = false)
        }
    }

    /** Random mix of one artist: searches their songs, then shuffles the ones not heard yet. */
    fun playMix(artist: String, onTracks: (List<Track>) -> Unit) {
        viewModelScope.launch {
            try {
                val page = source.search(artist, SearchCategory.Songs)
                val fresh = Recommender.discoveryTracks(page.tracks, artist, emptySet())
                withContext(Dispatchers.Main) { onTracks(fresh.ifEmpty { page.tracks }) }
            } catch (_: IOException) {
            } catch (_: DecodingException) {
            }
        }
    }

    /** Checks the followed artists for new releases, at most every 6 hours. */
    fun refreshFollowed(force: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                graph.followed.refresh(source, force = force)
            } catch (_: IOException) {
            }
        }
    }

    private companion object {
        const val RECOMMENDATION_LIFETIME = 30 * 60 * 1000L
    }
}

