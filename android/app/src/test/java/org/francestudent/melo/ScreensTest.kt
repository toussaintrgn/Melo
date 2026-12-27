package org.francestudent.melo

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import kotlinx.coroutines.runBlocking
import org.francestudent.melo.data.InnerTubeParser
import org.francestudent.melo.data.Lyrics
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.BoosterSetup
import org.francestudent.melo.playback.PlaybackService
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import org.francestudent.melo.playback.QueueEntry
import org.francestudent.melo.playback.SoundSetup
import org.francestudent.melo.ui.ArtistContent
import org.francestudent.melo.ui.CollectionContent
import org.francestudent.melo.ui.FAVORITES
import org.francestudent.melo.ui.FullPlayer
import org.francestudent.melo.ui.IMPORT
import org.francestudent.melo.ui.LibraryPage
import org.francestudent.melo.ui.LibraryViewModel
import org.francestudent.melo.ui.LyricsPage
import org.francestudent.melo.ui.LyricsState
import org.francestudent.melo.ui.MarbleBackdrop
import org.francestudent.melo.ui.MeloTheme
import org.francestudent.melo.ui.PageRow
import org.francestudent.melo.ui.Queue
import org.francestudent.melo.ui.RaveStage
import org.francestudent.melo.ui.SearchViewModel
import org.francestudent.melo.ui.SoundControls
import org.francestudent.melo.ui.SoundFrame
import org.francestudent.melo.ui.playlistPage
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.io.IOException
import java.time.Duration

/** Draws every screen with sample data, on a screen of the size of an iPhone 17. Images go to build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w402dp-h874dp-night-xhdpi")
class ScreensTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    // Same songs as `PreviewData` on iOS, to compare both apps.
    private val tracks = listOf(
        Track("1", "Nuit étoilée", "Léa Moreau", albumTitle = "Horizons", durationSeconds = 214),
        Track("2", "Sous la pluie", "Les Satellites", albumTitle = "Orbites", durationSeconds = 187),
        Track(
            "3", "Un titre volontairement très long pour tester la troncature", "Collectif Bastille",
            durationSeconds = 3725, isExplicit = true,
        ),
        Track("4", "Matin calme", "Nao", durationSeconds = 158),
    )
    private val playing = PlayerState(
        track = tracks[0],
        isPlaying = true,
        hasNext = true,
        upcoming = tracks.drop(1).mapIndexed { index, track -> QueueEntry(index + 1, track) },
    )

    @OptIn(DelicateCoilApi::class)
    @Test
    fun drawsEveryScreen() {
        runBlocking {
            val library = application.graph.library
            library.toggleFavorite(tracks[0])
            library.toggleFavorite(tracks[1])
            library.createPlaylist("Soirée", tracks)
            for (track in tracks.reversed()) library.recordPlay(track, System.currentTimeMillis())
        }
        // No download: decoding images in the background sometimes crashes the native code of Robolectric.
        val noImages = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
                ErrorResult(null, chain.request, IOException("No images in tests"))
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(application).components { add(noImages) }.build())
        // Robolectric connects to services without a component name, which Media3 rejects.
        shadowOf(application).declareComponentUnbindable(ComponentName(application, PlaybackService::class.java))
        val player = PlayerViewModel(application)
        // Otherwise each frame moves the clock forward, and endless animations never let the test go on.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val library = LibraryViewModel(application)
        val search = SearchViewModel(application)
        val main = @Composable { tab: Tab, state: PlayerState -> MainScreen(state, player, library, search, tab) {} }
        val page = @Composable { name: String ->
            Box {
                MarbleBackdrop()
                LibraryPage(name, library, player, playing) {}
            }
        }

        draw("home") { main(Tab.Home, PlayerState()) }
        draw("tabs") { main(Tab.Home, playing) }
        draw("library") { main(Tab.Library, playing) }
        draw("search") { main(Tab.Search, playing) }
        draw("player") { FullPlayer(playing, player, library) {} }
        draw("queue") {
            Box {
                MarbleBackdrop()
                Queue(tracks[0], playing, player, library)
            }
        }
        val sung = Lyrics(Lyrics.parseLrc("[00:01.00]Première ligne\n[00:05.00]La ligne chantée\n[00:09.00]La suite"))
        val loud = SoundFrame(List(16) { (it % 5 + 1) / 5f }, kick = 0.5f, burst = 0.6f)
        draw("rave") { RaveStage("HARDTEKK", DpSize(400.dp, 240.dp)) { loud } }
        draw("sound") { SoundControls(SoundSetup(isEnabled = true, booster = BoosterSetup(true))) {} }
        application.graph.sound.update { SoundSetup(booster = BoosterSetup(true), showsVisualizer = true) }
        draw("player-boosted") { FullPlayer(playing.copy(isPlaying = false), player, library) {} }
        application.graph.sound.update { SoundSetup() }
        draw("lyrics") { LyricsPage(tracks[0], LyricsState.Loaded(sung), { 6000 }, {}, {}, {}) }
        draw("favorites") { page(FAVORITES) }
        draw("history") { page("history") }
        draw("downloads") { page("downloads") }
        draw("playlist") { page(playlistPage(1)) }
        draw("import") { page(IMPORT) }
        val artist = InnerTubeParser.artistPage(fixture("artist"), "UC-test")
        draw("artist") { Box { MarbleBackdrop(); ArtistContent(artist, player, library, playing) {} } }
        val album = InnerTubeParser.albumPage(fixture("album"), "MPREb_test")
        draw("album") { Box { MarbleBackdrop(); CollectionContent(album, player, library, playing) {} } }
        val results = InnerTubeParser.searchPage(fixture("search_all")).items
        draw("results") { Box { MarbleBackdrop(); Column { for (item in results) PageRow(item) {} } } }
    }

    private fun fixture(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun draw(name: String, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent { MeloTheme(content) }
        // Room answers on its own threads.
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            Thread.sleep(20)
        }
        val view = controller.get().window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        val file = File("build/screens/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        controller.destroy()

        val colors = IntArray(image.width * image.height)
        image.getPixels(colors, 0, image.width, 0, 0, image.width, image.height)
        assertTrue("$name is blank", colors.toSet().size > 50)
    }
}
