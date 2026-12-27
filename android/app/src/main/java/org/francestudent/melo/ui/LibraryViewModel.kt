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
import org.francestudent.melo.data.ImportMatch
import org.francestudent.melo.data.ImportReading
import org.francestudent.melo.data.ImportSource
import org.francestudent.melo.data.ImportedTrack
import org.francestudent.melo.data.LibraryOrder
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

    /** [name] is null when the source has none (text list). */
    data class Preview(val name: String?, val matches: List<ImportMatch>) : ImportState
}

/** Likes, playlists, history, downloads, local files, backup and playlist import. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val library = graph.library
    private val importer = PlaylistImporter(graph.innerTube)
    private val backup = MeloBackupManager(application, library)
    private var importJob: Job? = null
    private val orderPreferences = application.getSharedPreferences("library", Application.MODE_PRIVATE)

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

    fun createPlaylist(name: String, tracks: List<Track> = emptyList()) = launch { library.createPlaylist(name, tracks) }

    fun addToPlaylist(id: Long, tracks: List<Track>) = launch { library.addToPlaylist(id, tracks) }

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

    fun removeDownloads(trackIds: List<String>) = launch {
        for (id in trackIds) graph.downloads.remove(id)
    }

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
            _importState.value = try {
                when (val reading = importer.read(source)) {
                    is ImportReading.Playable -> ImportState.Preview(
                        reading.name,
                        reading.tracks.map { ImportMatch(ImportedTrack(it.title, it.artistName), it, 1.0) },
                    )
                    is ImportReading.ToMatch -> ImportState.Preview(reading.name, matchAll(reading.tracks))
                }
            } catch (_: PlaylistNotFoundException) {
                ImportState.Input(R.string.import_not_found)
            } catch (_: IOException) {
                ImportState.Input(R.string.import_failed)
            }
        }
    }

    /** A few searches at a time; a failed one does not stop the others. */
    private suspend fun matchAll(tracks: List<ImportedTrack>): List<ImportMatch> = coroutineScope {
        val slots = Semaphore(PARALLEL_SEARCHES)
        val done = AtomicInteger()
        val failures = AtomicInteger()
        _importState.value = ImportState.Matching(0, tracks.size)
        val matches = tracks.map { wanted ->
            async {
                slots.withPermit {
                    val match = try {
                        importer.match(wanted)
                    } catch (_: IOException) {
                        failures.incrementAndGet()
                        ImportMatch(wanted, null, 0.0)
                    }
                    _importState.value = ImportState.Matching(done.incrementAndGet(), tracks.size)
                    match
                }
            }
        }.awaitAll()
        if (failures.get() == tracks.size) throw IOException("Every search failed")
        matches
    }

    fun resetImport() {
        importJob?.cancel(CancellationException("Import closed"))
        _importState.value = ImportState.Input()
    }

    private fun launch(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    private companion object {
        const val PARALLEL_SEARCHES = 4
    }
}

