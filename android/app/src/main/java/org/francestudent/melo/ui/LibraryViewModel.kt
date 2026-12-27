package org.francestudent.melo.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.BackupSummary
import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.ImportBackground
import org.francestudent.melo.data.ImportMatch
import org.francestudent.melo.data.ImportPlanner
import org.francestudent.melo.data.ImportReading
import org.francestudent.melo.data.ImportSource
import org.francestudent.melo.data.ImportedTrack
import org.francestudent.melo.data.LibraryOrder
import org.francestudent.melo.data.MatchCache
import org.francestudent.melo.data.MeloBackupManager
import org.francestudent.melo.data.PlaylistImporter
import org.francestudent.melo.data.PlaylistItem
import org.francestudent.melo.data.PlaylistNotFoundException
import org.francestudent.melo.data.SmartPlaylist
import org.francestudent.melo.data.SmartPlaylists
import org.francestudent.melo.data.importAsync
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

sealed interface ImportState {
    data class Input(@StringRes val error: Int? = null) : ImportState
    data object Reading : ImportState
    data class Matching(val done: Int, val total: Int) : ImportState

    /**
     * [name] is null when the source has none (text list).
     * [sourceLink] is the link to keep on the playlist so it can be synchronised later.
     */
    data class Preview(
        val name: String?,
        val matches: List<ImportMatch>,
        val sourceLink: String? = null,
    ) : ImportState

    /** Sent to WorkManager: the notification tells the user when it is done. */
    data object Background : ImportState
}

/** Progress and result of a playlist synchronisation with its source link. */
sealed interface SyncState {
    data object Idle : SyncState

    data class Running(val playlistId: Long, val name: String, val done: Int = 0, val total: Int = 0) : SyncState

    data class Finished(
        val playlistId: Long,
        val name: String,
        val added: Int,
        val found: Int,
        val total: Int,
    ) : SyncState

    data class Failed(val playlistId: Long, val name: String, @StringRes val error: Int) : SyncState
}

/** Likes, playlists, history, downloads, local files, backup and playlist import. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val library = graph.library
    private val cache = MatchCache.forContext(application)
    private val importer = PlaylistImporter(graph.innerTube, cache = cache)
    private val backup = MeloBackupManager(application, library)
    private var importJob: Job? = null
    private var syncJob: Job? = null
    private val orderPreferences = application.getSharedPreferences("library", Application.MODE_PRIVATE)

    init {
        // Playlists with automatic download on catch up with the songs added while the app was closed.
        viewModelScope.launch { runCatching { graph.downloads.syncAllAutoDownloads() } }
    }

    val favorites = library.favorites().asState()
    val favoritesWithDate = library.favoritesWithDate().asState()
    val playlists = library.playlists().asState()
    val history = library.history().asState()
    val downloads = library.downloads().asState()
    val localTracks = graph.localMusic.tracks

    private val _order = MutableStateFlow(
        runCatching { LibraryOrder.valueOf(orderPreferences.getString("order", null) ?: "") }.getOrDefault(LibraryOrder.Recent),
    )
    val order: StateFlow<LibraryOrder> = _order.asStateFlow()

    private val _importState = MutableStateFlow<ImportState>(ImportState.Input())
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private fun <T> Flow<List<T>>.asState(): StateFlow<List<T>> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playlistItems(id: Long): Flow<List<PlaylistItem>> = library.playlistItems(id)

    fun setOrder(value: LibraryOrder) {
        _order.value = value
        orderPreferences.edit().putString("order", value.name).apply()
    }

    // Favorites

    fun toggleFavorite(track: Track) = launch { library.toggleFavorite(track) }

    fun setFavorite(track: Track, favorite: Boolean) = launch {
        if (favorite) library.toggleFavorite(track) else library.deleteFavorite(track.id)
    }

    fun removeFavorites(tracks: List<Track>) = launch { for (track in tracks) library.deleteFavorite(track.id) }

    // Playlists

    fun createPlaylist(name: String, tracks: List<Track> = emptyList()) = launch {
        library.createPlaylist(name, tracks)
        graph.downloads.syncAllAutoDownloads()
    }

    fun addToPlaylist(id: Long, tracks: List<Track>) = launch {
        library.addToPlaylist(id, tracks)
        graph.downloads.syncAutoDownload(id)
    }

    fun renamePlaylist(id: Long, name: String) = launch { library.renamePlaylist(id, name) }

    fun deletePlaylist(id: Long) = launch { library.deletePlaylist(id) }

    fun removeEntry(entryId: Long) = launch { library.deleteEntry(entryId) }

    fun moveEntry(playlistId: Long, entryId: Long, step: Int) = launch { library.moveEntry(playlistId, entryId, step) }

    fun moveEntryTo(playlistId: Long, entryId: Long, targetId: Long) = launch {
        library.moveEntryTo(playlistId, entryId, targetId)
    }

    fun removeEntries(playlistId: Long, entryIds: Set<Long>) = launch { library.removeEntries(playlistId, entryIds) }

    /** [onResult] receives how many duplicate tracks were removed. */
    fun removeDuplicates(playlistId: Long, onResult: (Int) -> Unit) = launch {
        val removed = library.removeDuplicates(playlistId)
        withContext(Dispatchers.Main) { onResult(removed) }
    }

    fun duplicateCount(playlistId: Long, onResult: (Int) -> Unit) = launch {
        val count = library.duplicateEntries(playlistId).size
        withContext(Dispatchers.Main) { onResult(count) }
    }

    fun updatePlaylist(id: Long, name: String, details: String, folder: String?, coverPath: String?, previousCover: String?) = launch {
        val cleanName = name.trim().ifEmpty { getApplication<Application>().getString(R.string.new_playlist) }.take(100)
        library.renamePlaylist(id, cleanName)
        library.updatePlaylistOptions(
            id,
            details = details.trim().take(500).ifEmpty { null },
            folder = folder?.trim()?.take(60)?.ifEmpty { null },
            coverPath = coverPath,
        )
        if (!previousCover.isNullOrEmpty() && previousCover != coverPath) File(previousCover).delete()
    }

    fun setPinned(id: Long, pinned: Boolean) = launch { library.setPinned(id, pinned) }

    fun setFolder(id: Long, folder: String?) = launch {
        library.setFolder(id, folder?.trim()?.take(60)?.ifEmpty { null })
    }

    /** Copies and square-crops the picked image (600 px, JPEG), like on iOS. Blocking. */
    suspend fun saveCover(uri: Uri, uuid: String): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@withContext null
            if (bitmap.width <= 0 || bitmap.height <= 0) return@withContext null
            val side = 600
            val scale = maxOf(side.toFloat() / bitmap.width, side.toFloat() / bitmap.height)
            val width = (bitmap.width * scale).toInt()
            val height = (bitmap.height * scale).toInt()
            val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
            val square = Bitmap.createBitmap(scaled, (width - side) / 2, (height - side) / 2, side, side)
            val directory = graph.covers.apply { mkdirs() }
            val file = File(directory, "$uuid.jpg")
            FileOutputStream(file).use { square.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            if (square !== scaled) square.recycle()
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            file.path
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    // History

    fun removeFromHistory(entryId: Long) = launch { library.deleteHistory(entryId) }

    fun clearHistory() = launch { library.clearHistory() }

    // Smart playlists

    suspend fun smartPlaylistTracks(kind: SmartPlaylist): List<Track> = withContext(Dispatchers.IO) {
        when (kind) {
            SmartPlaylist.MostPlayed -> SmartPlaylists.mostPlayed(library.allHistory())
            SmartPlaylist.NeverPlayed -> SmartPlaylists.neverPlayed(library.allHistory(), library.savedTracks())
            SmartPlaylist.LikedThisMonth -> SmartPlaylists.likedThisMonth(library.allFavorites())
        }
    }

    // Local files

    fun importLocal(uris: List<Uri>, onResult: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val failures = graph.localMusic.importAsync(uris)
            withContext(Dispatchers.Main) { onResult(failures) }
        }
    }

    fun removeLocal(track: Track) {
        viewModelScope.launch(Dispatchers.IO) { graph.localMusic.remove(track) }
    }

    // Downloads

    var wifiOnly: Boolean
        get() = graph.downloads.wifiOnly
        set(value) {
            graph.downloads.wifiOnly = value
        }

    fun download(tracks: List<Track>) = launch { graph.downloads.request(tracks.filter { it.isDownloadable }) }

    fun removeDownload(trackId: String) = launch { graph.downloads.remove(trackId) }

    fun removeDownloads(trackIds: List<String>) = launch { graph.downloads.removeTracks(trackIds) }

    fun cancelDownload(trackId: String) = launch { graph.downloads.cancelDownloads(listOf(trackId)) }

    fun cancelDownloads(trackIds: List<String>) = launch { graph.downloads.cancelDownloads(trackIds) }

    fun removeDownloaded(trackIds: List<String>) = launch { graph.downloads.removeDownloaded(trackIds) }

    suspend fun downloadSizes(): Map<String, Long> = withContext(Dispatchers.IO) { graph.downloads.sizes() }

    suspend fun offlineSize(): Long = withContext(Dispatchers.IO) { graph.offlineFiles.sizeInBytes() }

    // Backup

    suspend fun createBackup(nowMs: Long = System.currentTimeMillis()): String =
        withContext(Dispatchers.IO) { backup.create(nowMs) }

    suspend fun restoreBackup(text: String): BackupSummary =
        withContext(Dispatchers.IO) { backup.restore(text) }

    // Import

    fun startImport(input: String) {
        val source = ImportSource.detect(input) ?: return
        importJob?.cancel()
        _importState.value = ImportState.Reading
        importJob = viewModelScope.launch {
            val link = input.trim().takeIf { source.isLink }
            _importState.value = try {
                when (val reading = importer.read(source)) {
                    is ImportReading.Playable -> {
                        cache.persistQuietly()
                        ImportState.Preview(
                            reading.name,
                            reading.tracks.map { ImportMatch(ImportedTrack(it.title, it.artistName), it, 1.0) },
                            link,
                        )
                    }
                    is ImportReading.ToMatch -> {
                        val matches = matchAll(reading.tracks) { done, total ->
                            _importState.value = ImportState.Matching(done, total)
                        }
                        cache.persistQuietly()
                        ImportState.Preview(reading.name, matches, link)
                    }
                }
            } catch (_: PlaylistNotFoundException) {
                ImportState.Input(R.string.import_not_found)
            } catch (_: IOException) {
                ImportState.Input(R.string.import_failed)
            } catch (_: DecodingException) {
                ImportState.Input(R.string.import_failed)
            }
        }
    }

    /**
     * A few searches at a time; a failed search marks its match as failed and does not stop the
     * others. Throws when every single search failed (and no match came from the cache).
     */
    private suspend fun matchAll(
        tracks: List<ImportedTrack>,
        onProgress: (Int, Int) -> Unit,
    ): List<ImportMatch> = coroutineScope {
        val slots = Semaphore(PARALLEL_SEARCHES)
        val done = AtomicInteger()
        onProgress(0, tracks.size)
        val matches = tracks.map { wanted ->
            async {
                slots.withPermit {
                    val match = try {
                        importer.match(wanted)
                    } catch (_: IOException) {
                        ImportMatch(wanted, null, 0.0, failed = true)
                    } catch (_: DecodingException) {
                        ImportMatch(wanted, null, 0.0, failed = true)
                    }
                    onProgress(done.incrementAndGet(), tracks.size)
                    match
                }
            }
        }.awaitAll()
        if (matches.isNotEmpty() && matches.all { it.track == null && it.failed }) {
            throw IOException("Every search failed")
        }
        matches
    }

    /** Hand-picked replacement for the row at [index] of the preview; remembered for next imports. */
    fun replaceMatch(index: Int, track: Track) {
        val preview = _importState.value as? ImportState.Preview ?: return
        val match = preview.matches.getOrNull(index) ?: return
        val updated = preview.matches.toMutableList()
        updated[index] = ImportMatch(match.wanted, track, 1.0, failed = false, fromCache = false)
        _importState.value = preview.copy(matches = updated)
        viewModelScope.launch(Dispatchers.IO) {
            cache.store(track, 1.0, match.wanted)
            cache.persist()
        }
    }

    /** YouTube Music candidates for the manual replacement of the preview row at [index]. */
    suspend fun importCandidates(index: Int, query: String): List<Track> {
        val preview = _importState.value as? ImportState.Preview ?: return emptyList()
        val match = preview.matches.getOrNull(index) ?: return emptyList()
        return withContext(Dispatchers.IO) { importer.candidates(match.wanted, query) }
    }

    /** Track ids already in a playlist, used to preview how many imported tracks are new. */
    suspend fun playlistTrackIds(id: Long): Set<String> = withContext(Dispatchers.IO) {
        library.entries(id).map { it.trackId }.toSet()
    }

    /**
     * Saves a preview: a new playlist (with its source link) or only the missing tracks of an
     * existing playlist, without duplicates. [onDone] runs on the main thread.
     */
    fun saveImported(
        name: String,
        tracks: List<Track>,
        targetId: Long?,
        sourceLink: String?,
        onDone: () -> Unit = {},
    ) {
        val cleanName = name.trim().ifEmpty { getApplication<Application>().getString(R.string.imported_playlist) }.take(100)
        val link = sourceLink?.trim()?.takeIf { it.isNotEmpty() }
        launch {
            if (targetId != null && library.playlist(targetId) != null) {
                val existing = library.entries(targetId).map { it.trackId }.toSet()
                val missing = ImportPlanner.missingTracks(tracks, existing)
                if (missing.isNotEmpty()) library.addToPlaylist(targetId, missing)
                if (link != null) library.setSourceLink(targetId, link)
                graph.downloads.syncAutoDownload(targetId)
            } else {
                val id = library.createPlaylist(cleanName, tracks, sourceLink = link)
                graph.downloads.syncAutoDownload(id)
            }
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    /** Hands the import to WorkManager; a notification tells the user when it is done. */
    fun startBackgroundImport(input: String) {
        if (ImportSource.detect(input) == null) return
        importJob?.cancel(CancellationException("Sent to background import"))
        ImportBackground.start(getApplication<Application>(), input)
        _importState.value = ImportState.Background
    }

    /**
     * Re-reads the original playlist of playlist [id] and adds only the tracks that are not in
     * it yet (no duplicates). Progress and result are published in [syncState].
     */
    fun syncPlaylist(id: Long) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val playlist = library.playlist(id)
            val link = playlist?.sourceLink
            val name = playlist?.name.orEmpty()
            val source = link?.let { ImportSource.detect(it) }
            if (playlist == null || link == null || source == null) {
                _syncState.value = SyncState.Failed(id, name, R.string.import_sync_no_source)
                return@launch
            }
            _syncState.value = SyncState.Running(id, name)
            try {
                val reading = importer.read(source)
                val incoming: List<Track>
                val total: Int
                when (reading) {
                    is ImportReading.Playable -> {
                        incoming = reading.tracks
                        total = reading.tracks.size
                    }
                    is ImportReading.ToMatch -> {
                        total = reading.tracks.size
                        val matches = matchAll(reading.tracks) { done, count ->
                            _syncState.value = SyncState.Running(id, name, done, count)
                        }
                        incoming = ImportPlanner.matchedTracks(matches)
                    }
                }
                cache.persistQuietly()
                val existing = library.entries(id).map { it.trackId }.toSet()
                val missing = ImportPlanner.missingTracks(incoming, existing)
                if (missing.isNotEmpty()) library.addToPlaylist(id, missing)
                library.setSourceLink(id, link)
                graph.downloads.syncAutoDownload(id)
                _syncState.value = SyncState.Finished(id, name, added = missing.size, found = incoming.size, total = total)
            } catch (_: PlaylistNotFoundException) {
                _syncState.value = SyncState.Failed(id, name, R.string.import_not_found)
            } catch (_: IOException) {
                _syncState.value = SyncState.Failed(id, name, R.string.import_failed)
            } catch (_: DecodingException) {
                _syncState.value = SyncState.Failed(id, name, R.string.import_failed)
            }
        }
    }

    fun clearSyncState() {
        _syncState.value = SyncState.Idle
    }

    fun resetImport() {
        importJob?.cancel(CancellationException("Import closed"))
        _importState.value = ImportState.Input()
    }

    /** The cache exists to save searches: a failed write never fails an import. */
    private suspend fun MatchCache.persistQuietly() = withContext(Dispatchers.IO) { persist() }

    private fun launch(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    private companion object {
        const val PARALLEL_SEARCHES = 4
    }
}
