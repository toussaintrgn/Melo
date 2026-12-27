package org.francestudent.melo

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.MutableStateFlow
import org.francestudent.melo.data.Catalog
import org.francestudent.melo.data.ClipFinder
import org.francestudent.melo.data.FollowedArtists
import org.francestudent.melo.data.InnerTubeClient
import org.francestudent.melo.data.LibraryDatabase
import org.francestudent.melo.data.LocalMusic
import org.francestudent.melo.data.MIGRATION_1_2
import org.francestudent.melo.data.RadioStore
import org.francestudent.melo.data.RecommendationBlocklist
import org.francestudent.melo.data.StreamResolver
import org.francestudent.melo.data.Updates
import org.francestudent.melo.offline.Downloads
import org.francestudent.melo.offline.LyricsLoader
import org.francestudent.melo.offline.OfflineFiles
import org.francestudent.melo.playback.PlaybackSettings
import org.francestudent.melo.playback.QueueEditor
import org.francestudent.melo.playback.QueueStore
import org.francestudent.melo.playback.SleepTimer
import org.francestudent.melo.playback.SoundLevels
import org.francestudent.melo.playback.SoundSettings
import java.io.File

class MeloApplication : Application() {
    val graph by lazy { AppGraph(this) }
}

/** Objects shared by the screens, the playback service and the downloads. */
class AppGraph(context: Context) {
    val innerTube = InnerTubeClient()
    val catalog = Catalog(innerTube)
    val streams = StreamResolver()
    val clips = ClipFinder(innerTube, streams)
    val library = Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db")
        .addMigrations(MIGRATION_1_2)
        .build().library()

    val localMusic = LocalMusic(context)

    // Not backed up: the audio can be downloaded again.
    val offlineFiles = OfflineFiles(File(context.noBackupFilesDir, "offline"), streams)
    val lyrics = LyricsLoader(offlineFiles)
    val downloads = Downloads(context, library, offlineFiles)

    val sound = SoundSettings(context)
    val soundLevels = SoundLevels()
    val playback = PlaybackSettings(context)
    val radio = RadioStore(context)
    val blocklist = RecommendationBlocklist(context)
    val followed = FollowedArtists(context)
    val updates = Updates(context)
    val covers = File(context.filesDir, "covers")

    val queueStore = QueueStore(File(context.noBackupFilesDir, "queue.json"))

    /** Set by the player screen, applied by the playback service. */
    val sleepTimer = MutableStateFlow<SleepTimer?>(null)

    /** Provided by the playback service while it runs. Main thread only. */
    var queueEditor: QueueEditor? = null
}

val Context.graph: AppGraph get() = (applicationContext as MeloApplication).graph
