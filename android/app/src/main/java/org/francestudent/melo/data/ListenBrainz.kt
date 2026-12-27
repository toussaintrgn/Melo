package org.francestudent.melo.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.francestudent.melo.model.Track
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.math.min

/**
 * How long an item was really listened to, for scrobbling.
 * Rule of ListenBrainz and Last.fm: half of the track or 4 minutes, whichever comes first.
 * Port of the iOS `ListeningProgress`: positions come from the player, [advance] ignores seeks.
 */
class ListeningProgress(val itemID: String? = null) {
    private var seconds = 0.0
    private var startedAtMs: Long? = null
    private var lastPosition: Double? = null
    private var isComplete = false

    /** Advances with the playback position in seconds. Larger steps between two updates come from a seek. */
    fun advance(positionSeconds: Double, nowMs: Long = System.currentTimeMillis()) {
        if (startedAtMs == null) startedAtMs = nowMs
        val last = lastPosition
        if (last != null && positionSeconds > last && positionSeconds - last <= LARGEST_STEP) {
            seconds += positionSeconds - last
        }
        lastPosition = positionSeconds
    }

    /** Start date in milliseconds, returned only once, when enough was listened to. */
    fun takeCompletion(durationSeconds: Double?): Long? {
        if (isComplete) return null
        val started = startedAtMs ?: return null
        if (durationSeconds == null || durationSeconds < SHORTEST_TRACK) return null
        if (seconds < min(durationSeconds / 2.0, MAX_SECONDS)) return null
        isComplete = true
        return started
    }

    companion object {
        const val LARGEST_STEP = 2.5
        const val SHORTEST_TRACK = 30.0
        const val MAX_SECONDS = 240.0
    }
}

/** One listening waiting to be sent. Port of the iOS `PendingListen`. */
data class PendingListen(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Double? = null,
    val listenedAtSeconds: Long,
) {
    companion object {
        /** Null when ListenBrainz would refuse it. */
        fun from(track: Track, startedAtMs: Long): PendingListen? {
            val title = track.title.trim()
            val artist = track.artistName.trim()
            if (track.isLive || title.isEmpty() || artist.isEmpty()) return null
            return PendingListen(
                title = title,
                artist = artist,
                album = track.albumTitle,
                durationSeconds = track.durationSeconds?.toDouble(),
                listenedAtSeconds = startedAtMs / 1000,
            )
        }

        fun listToJson(list: List<PendingListen>): String = buildJsonArray {
            for (listen in list) {
                add(
                    buildJsonObject {
                        put("title", listen.title)
                        put("artist", listen.artist)
                        listen.album?.let { put("album", it) }
                        listen.durationSeconds?.let { put("duration", it) }
                        put("listenedAt", listen.listenedAtSeconds)
                    },
                )
            }
        }.toString()

        fun listFromJson(text: String): List<PendingListen> {
            val array = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return emptyList()
            return array.mapNotNull { element ->
                val title = element["title"].string ?: return@mapNotNull null
                val artist = element["artist"].string ?: return@mapNotNull null
                val listenedAt = element["listenedAt"].string?.toLongOrNull() ?: return@mapNotNull null
                PendingListen(
                    title = title,
                    artist = artist,
                    album = element["album"].string,
                    durationSeconds = element["duration"].string?.toDoubleOrNull(),
                    listenedAtSeconds = listenedAt,
                )
            }
        }
    }
}

/** HTTP error of the ListenBrainz API, with its status code. */
class ListenBrainzException(val status: Int, message: String) : IOException(message)

/** Requests to the API (https://listenbrainz.readthedocs.io). Port of the iOS `ListenBrainzClient`. */
open class ListenBrainzClient(private val client: OkHttpClient = Http.client) {
    /** Name of the account, or null when the token is refused. Blocking: call from an IO thread. */
    open fun userName(token: String): String? {
        val request = Request.Builder()
            .url("$BASE/validate-token")
            .header("Authorization", "Token $token")
            .header("User-Agent", AGENT)
            .get()
            .build()
        val answer = parseJson(execute(request))
        val valid = answer["valid"].string == "true"
        return if (valid) answer["user_name"].string ?: "" else null
    }

    /** Blocking: call from an IO thread. */
    open fun submit(listens: List<PendingListen>, token: String) {
        val request = Request.Builder()
            .url("$BASE/submit-listens")
            .header("Authorization", "Token $token")
            .header("User-Agent", AGENT)
            .post(body(listens).toRequestBody(Http.jsonType))
            .build()
        execute(request)
    }

    private fun execute(request: Request): String {
        try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    throw ListenBrainzException(response.code, "HTTP ${response.code}: ${text.take(200)}")
                }
                return text
            }
        } catch (error: SocketTimeoutException) {
            throw error
        } catch (error: IOException) {
            throw error
        }
    }

    companion object {
        const val BASE = "https://api.listenbrainz.org/1"

        /** Listens sent in one request. */
        const val BATCH_SIZE = 100
        private const val AGENT = "Melo (github.com/toussaintrgn/Melo)"

        /** JSON sent to `submit-listens`, as documented. */
        fun body(listens: List<PendingListen>): String = buildJsonObject {
            put("listen_type", if (listens.size == 1) "single" else "import")
            putJsonArray("payload") {
                for (listen in listens) {
                    addJsonObject {
                        put("listened_at", listen.listenedAtSeconds)
                        putJsonObject("track_metadata") {
                            put("artist_name", listen.artist)
                            put("track_name", listen.title)
                            val album = listen.album
                            if (!album.isNullOrEmpty()) put("release_name", album)
                            putJsonObject("additional_info") {
                                put("media_player", "Melo")
                                put("submission_client", "Melo")
                                val duration = listen.durationSeconds
                                if (duration != null) put("duration_ms", (duration * 1_000).toLong())
                            }
                        }
                    }
                }
            }
        }.toString()
    }
}

/** Account and sends not done yet. Nothing is recorded without an account. */
data class ListenBrainzState(
    /** Null when not connected. */
    val userName: String? = null,
    val pendingCount: Int = 0,
    /** The token was revoked: it must be typed again. */
    val isTokenRefused: Boolean = false,
) {
    val isConnected: Boolean get() = userName != null && !isTokenRefused
}

/**
 * Persistent ListenBrainz connection (prefs file `scrobbling`), pending queue and sending.
 * Shared instance: [ListenBrainzScrobbler] uses the same one as the settings screen.
 */
class ListenBrainzStore internal constructor(
    context: Context,
    private val client: ListenBrainzClient,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private var token: String? = preferences.getString(KEY_TOKEN, null)
    private var userName: String? = if (token == null) null else preferences.getString(KEY_NAME, null).orEmpty()
    private var isTokenRefused = false
    private var isSending = false
    /** A send was asked while one was running: check again when it ends. */
    private var sendRequested = false
    private var pending: List<PendingListen> = PendingListen.listFromJson(preferences.getString(KEY_PENDING, null).orEmpty())

    private val _state = MutableStateFlow(ListenBrainzState(userName, pending.size, isTokenRefused))
    val state: StateFlow<ListenBrainzState> = _state.asStateFlow()

    /**
     * Returns false when ListenBrainz refuses the token.
     * Throws an IOException (see [ListenBrainzException]) when the service cannot be reached. Blocking.
     */
    fun connect(typed: String): Boolean {
        val clean = typed.trim()
        if (clean.isEmpty()) return false
        val name = client.userName(clean) ?: return false
        synchronized(lock) {
            token = clean
            userName = name
            isTokenRefused = false
            preferences.edit {
                putString(KEY_TOKEN, clean)
                putString(KEY_NAME, name)
            }
            publishLocked()
        }
        send()
        return true
    }

    fun disconnect() {
        synchronized(lock) {
            token = null
            userName = null
            isTokenRefused = false
            sendRequested = false
            pending = emptyList()
            preferences.edit {
                remove(KEY_TOKEN)
                remove(KEY_NAME)
                remove(KEY_PENDING)
            }
            publishLocked()
        }
    }

    /** Queues a listening and sends it. Ignored without an account or for a live station. */
    fun record(track: Track, startedAtMs: Long) {
        synchronized(lock) {
            if (token == null) return
            val listen = PendingListen.from(track, startedAtMs) ?: return
            pending = (pending + listen).takeLast(PENDING_LIMIT)
            savePendingLocked()
            publishLocked()
        }
        send()
    }

    /** What cannot be sent stays for the next listening. */
    fun send() {
        val currentToken = synchronized(lock) {
            val current = token
            if (current == null || isTokenRefused || pending.isEmpty()) return
            if (isSending) {
                sendRequested = true
                return
            }
            isSending = true
            current
        }
        scope.launch {
            try {
                while (true) {
                    val batch = synchronized(lock) {
                        if (token != currentToken || isTokenRefused || pending.isEmpty()) {
                            null
                        } else {
                            pending.take(ListenBrainzClient.BATCH_SIZE)
                        }
                    } ?: break
                    try {
                        client.submit(batch, currentToken)
                    } catch (error: IOException) {
                        val status = (error as? ListenBrainzException)?.status
                        if (status == 401) {
                            synchronized(lock) {
                                isTokenRefused = true
                                publishLocked()
                            }
                            break
                        }
                        if (status != 400) break
                        // 400: refused for good, sending it again would block all the others.
                    }
                    // Disconnected meanwhile: the list is already empty and removing from it is harmless.
                    synchronized(lock) {
                        pending = pending.filterNot { it in batch }
                        savePendingLocked()
                        publishLocked()
                    }
                }
            } finally {
                val again = synchronized(lock) {
                    isSending = false
                    val retry = sendRequested
                    sendRequested = false
                    retry && token != null && !isTokenRefused && pending.isNotEmpty()
                }
                if (again) send()
            }
        }
    }

    private fun publishLocked() {
        _state.value = ListenBrainzState(userName, pending.size, isTokenRefused)
    }

    private fun savePendingLocked() {
        preferences.edit { putString(KEY_PENDING, PendingListen.listToJson(pending)) }
    }

    companion object {
        /** About a month without a connection. */
        const val PENDING_LIMIT = 1_000
        internal const val PREFS_NAME = "scrobbling"
        private const val KEY_TOKEN = "token"
        private const val KEY_NAME = "scrobbling.userName"
        private const val KEY_PENDING = "scrobbling.pending"

        @Volatile private var instance: ListenBrainzStore? = null

        fun get(context: Context): ListenBrainzStore =
            instance ?: synchronized(this) {
                instance ?: ListenBrainzStore(context.applicationContext, ListenBrainzClient()).also { instance = it }
            }

        /** Fresh store with another client, for tests. */
        internal fun forTests(context: Context, client: ListenBrainzClient): ListenBrainzStore =
            ListenBrainzStore(context.applicationContext, client)
    }
}

/**
 * Entry point for the player: the lead calls [recordPlay] once per track listened to for half of its
 * length or 4 minutes (see [ListeningProgress]). Radios are ignored by [PendingListen.from].
 */
object ListenBrainzScrobbler {
    fun recordPlay(context: Context, track: Track, startedAtMs: Long = System.currentTimeMillis()) {
        ListenBrainzStore.get(context).record(track, startedAtMs)
    }
}
