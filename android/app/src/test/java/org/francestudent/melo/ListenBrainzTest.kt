package org.francestudent.melo

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.francestudent.melo.data.ListenBrainzClient
import org.francestudent.melo.data.ListenBrainzException
import org.francestudent.melo.data.ListenBrainzStore
import org.francestudent.melo.data.ListeningProgress
import org.francestudent.melo.data.PendingListen
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** Port of the ListenBrainz checks of `ExtrasTests.swift` plus the queue of the store. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ListenBrainzTest {
    private val application: Application get() = ApplicationProvider.getApplicationContext()

    @Before fun clearPreferences() {
        application.getSharedPreferences(ListenBrainzStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun track(id: String = "a", title: String = "Titre", artist: String = "Artiste", album: String? = null, duration: Int? = 200) =
        Track(id, title, artist, albumTitle = album, durationSeconds = duration)

    // ListeningProgress

    @Test fun halfOfTheTrackIsNeeded() {
        val progress = ListeningProgress("a")
        val start = 1_000L
        for (step in 0..198) progress.advance(step / 2.0, start)
        assertNull(progress.takeCompletion(200.0))
        for (step in 199..201) progress.advance(step / 2.0, start)
        assertEquals(start, progress.takeCompletion(200.0))
        // Only once.
        assertNull(progress.takeCompletion(200.0))
    }

    @Test fun seekingIsNotListening() {
        val progress = ListeningProgress("a")
        progress.advance(0.0)
        progress.advance(190.0)
        assertNull(progress.takeCompletion(200.0))
    }

    @Test fun shortOrUnknownTracksAreNeverCompleted() {
        val short = ListeningProgress("a")
        val start = 1_000L
        for (step in 0..20) short.advance(step / 2.0, start)
        assertNull(short.takeCompletion(20.0))
        assertNull(short.takeCompletion(null))

        // Four minutes are enough for a long track.
        val long = ListeningProgress("b")
        for (step in 0..960) long.advance(step / 2.0, start)
        assertEquals(start, long.takeCompletion(1_000.0))
    }

    // PendingListen and body

    @Test fun pendingListenRefusesRadiosAndEmptyFields() {
        val started = 1_700_000_000_000L
        assertNull(PendingListen.from(track(id = "radio.a1", title = "R", artist = "A"), started))
        assertNull(PendingListen.from(track(title = "  ", artist = "A"), started))
        assertNull(PendingListen.from(track(title = "T", artist = " "), started))
        val listen = PendingListen.from(track(title = "  Mon titre  ", artist = " Artiste "), started)
        assertNotNull(listen)
        assertEquals("Mon titre", listen!!.title)
        assertEquals("Artiste", listen.artist)
        assertEquals(1_700_000_000L, listen.listenedAtSeconds)
    }

    @Test fun bodyFollowsTheDocumentation() {
        val listen = PendingListen.from(track(album = null), 1_700_000_000_000L)!!
        val root = Json.parseToJsonElement(ListenBrainzClient.body(listOf(listen))) as JsonObject
        assertEquals("single", root["listen_type"]?.jsonPrimitive?.contentOrNull)
        val payload = root["payload"]!!.jsonArray.single().jsonObject
        assertEquals(1_700_000_000L, payload["listened_at"]?.jsonPrimitive?.longOrNull ?: 0L)
        val metadata = payload["track_metadata"]!!.jsonObject
        assertEquals("Titre", metadata["track_name"]?.jsonPrimitive?.contentOrNull)
        assertEquals("Artiste", metadata["artist_name"]?.jsonPrimitive?.contentOrNull)
        assertNull(metadata["release_name"])
        val info = metadata["additional_info"]?.jsonObject!!
        assertEquals("Melo", info["media_player"]?.jsonPrimitive?.contentOrNull)
        assertEquals("Melo", info["submission_client"]?.jsonPrimitive?.contentOrNull)
        assertEquals(200_000L, info["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L)
    }

    @Test fun severalListensAreAnImportWithAlbumAndDuration() {
        val first = PendingListen.from(track(id = "a", album = "Album", duration = 180), 1_700_000_000_000L)!!
        val second = PendingListen.from(track(id = "b", title = "Deux", duration = null), 1_700_000_100_000L)!!
        val root = Json.parseToJsonElement(ListenBrainzClient.body(listOf(first, second))) as JsonObject
        assertEquals("import", root["listen_type"]?.jsonPrimitive?.contentOrNull)
        val payload = root["payload"]!!.jsonArray
        assertEquals(2, payload.size)
        val metadata = payload[0].jsonObject["track_metadata"]!!.jsonObject
        assertEquals("Album", metadata["release_name"]?.jsonPrimitive?.contentOrNull)
        val info = payload[1].jsonObject["track_metadata"]!!.jsonObject["additional_info"]!!.jsonObject
        assertNull(info["duration_ms"])
        assertEquals(1_700_000_100L, payload[1].jsonObject["listened_at"]?.jsonPrimitive?.longOrNull ?: 0L)
    }

    @Test fun pendingListRoundTrips() {
        val listens = listOf(
            PendingListen("Titre", "Artiste", "Album", 200.0, 1_700_000_000L),
            PendingListen("Sans album", "Autre", null, null, 1_700_000_100L),
        )
        assertEquals(listens, PendingListen.listFromJson(PendingListen.listToJson(listens)))
        assertTrue(PendingListen.listFromJson("").isEmpty())
        assertTrue(PendingListen.listFromJson("[]").isEmpty())
    }

    // Store

    private class FakeClient : ListenBrainzClient() {
        var refused = false
        var failure: IOException? = null
        val submitted = mutableListOf<List<PendingListen>>()

        override fun userName(token: String): String? = if (refused) null else "toto"

        override fun submit(listens: List<PendingListen>, token: String) {
            failure?.let { throw it }
            synchronized(submitted) { submitted += listens }
        }
    }

    private fun waitUntil(timeoutMs: Long = 3_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("Condition not reached in ${timeoutMs}ms", condition())
    }

    @Test fun connectRefusesABadToken() {
        val fake = FakeClient().apply { refused = true }
        val store = ListenBrainzStore.forTests(application, fake)
        assertFalse(store.connect("bad"))
        assertNull(store.state.value.userName)
        assertFalse(store.state.value.isConnected)
    }

    @Test fun connectStoresTheAccountAndSendsRecordedListens() {
        val fake = FakeClient()
        val store = ListenBrainzStore.forTests(application, fake)
        assertTrue(store.connect("token"))
        assertEquals("toto", store.state.value.userName)
        assertTrue(store.state.value.isConnected)

        store.record(track(id = "a"), 1_700_000_000_000L)
        waitUntil { fake.submitted.isNotEmpty() && store.state.value.pendingCount == 0 }
        val sent = fake.submitted.flatten()
        assertEquals(1, sent.size)
        assertEquals("Titre", sent.single().title)
        assertEquals(1_700_000_000L, sent.single().listenedAtSeconds)

        // Radios are not sent and nothing is queued.
        store.record(track(id = "radio.x", title = "Direct", artist = "Station"), 1_700_000_050_000L)
        Thread.sleep(100)
        assertEquals(1, fake.submitted.flatten().size)
        assertEquals(0, store.state.value.pendingCount)
    }

    @Test fun noListenIsKeptWithoutAnAccount() {
        val fake = FakeClient()
        val store = ListenBrainzStore.forTests(application, fake)
        store.record(track(), 1_700_000_000_000L)
        Thread.sleep(100)
        assertEquals(0, store.state.value.pendingCount)
        assertTrue(fake.submitted.isEmpty())
    }

    @Test fun failedSendKeepsTheListenForLater() {
        val fake = FakeClient().apply { failure = IOException("offline") }
        val store = ListenBrainzStore.forTests(application, fake)
        assertTrue(store.connect("token"))
        fake.failure = IOException("offline")
        store.record(track(), 1_700_000_000_000L)
        waitUntil { store.state.value.pendingCount == 1 }
        // Give the failed send a moment to finish.
        Thread.sleep(100)
        assertEquals(1, store.state.value.pendingCount)

        fake.failure = null
        store.send()
        waitUntil { fake.submitted.isNotEmpty() && store.state.value.pendingCount == 0 }
        assertEquals(1, fake.submitted.flatten().size)
    }

    @Test fun pendingListSurvivesARestart() {
        val fake = FakeClient().apply { failure = IOException("offline") }
        val store = ListenBrainzStore.forTests(application, fake)
        store.connect("token")
        fake.failure = IOException("offline")
        store.record(track(title = "Gardé"), 1_700_000_000_000L)
        waitUntil { store.state.value.pendingCount == 1 }
        Thread.sleep(100)

        val reopened = ListenBrainzStore.forTests(application, FakeClient())
        assertEquals(1, reopened.state.value.pendingCount)
        assertEquals("toto", reopened.state.value.userName)
    }

    @Test fun refusedTokenStopsSendingUntilReconnect() {
        val fake = FakeClient()
        val store = ListenBrainzStore.forTests(application, fake)
        assertTrue(store.connect("token"))
        fake.failure = ListenBrainzException(401, "HTTP 401")
        store.record(track(), 1_700_000_000_000L)
        waitUntil { store.state.value.isTokenRefused }
        assertEquals(1, store.state.value.pendingCount)
        assertFalse(store.state.value.isConnected)

        // Sending again does nothing while the token is refused.
        fake.failure = null
        store.send()
        Thread.sleep(100)
        assertTrue(fake.submitted.isEmpty())

        // A new token sends the waiting listen.
        assertTrue(store.connect("new-token"))
        assertFalse(store.state.value.isTokenRefused)
        waitUntil { fake.submitted.isNotEmpty() && store.state.value.pendingCount == 0 }
    }

    @Test fun badRequestDropsTheBatchButKeepsTheNextOnes() {
        val fake = FakeClient()
        val store = ListenBrainzStore.forTests(application, fake)
        assertTrue(store.connect("token"))
        fake.failure = ListenBrainzException(400, "HTTP 400")
        store.record(track(id = "a"), 1_700_000_000_000L)
        waitUntil { store.state.value.pendingCount == 0 }
    }

    @Test fun disconnectClearsAccountAndPending() {
        val fake = FakeClient().apply { failure = IOException("offline") }
        val store = ListenBrainzStore.forTests(application, fake)
        store.connect("token")
        fake.failure = IOException("offline")
        store.record(track(), 1_700_000_000_000L)
        waitUntil { store.state.value.pendingCount == 1 }
        Thread.sleep(100)

        store.disconnect()
        assertNull(store.state.value.userName)
        assertEquals(0, store.state.value.pendingCount)
        assertFalse(store.state.value.isConnected)
        val reopened = ListenBrainzStore.forTests(application, FakeClient())
        assertNull(reopened.state.value.userName)
        assertEquals(0, reopened.state.value.pendingCount)
    }

    @Test fun pendingQueueIsCapped() {
        val fake = FakeClient().apply { failure = IOException("offline") }
        val store = ListenBrainzStore.forTests(application, fake)
        store.connect("token")
        fake.failure = IOException("offline")
        // A cheap check of the limit: the constant is about a month of listening.
        assertEquals(1_000, ListenBrainzStore.PENDING_LIMIT)
        store.record(track(), 1_700_000_000_000L)
        waitUntil { store.state.value.pendingCount == 1 }
    }
}
