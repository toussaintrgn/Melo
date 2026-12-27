package org.francestudent.melo.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import org.francestudent.melo.data.Http.text
import org.francestudent.melo.graph
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Version published on GitHub with the tag `android-v1.2.3`. */
data class AppRelease(val version: String, val url: String, val size: Long, val sha256: String?) {
    companion object {
        private const val TAG = "android-v"
        private const val APK = "Melo.apk"

        /** Same numbering as `versionCode` in build.gradle.kts; null when this is not a version. */
        fun code(version: String): Int? {
            val parts = version.split(".").map { it.toIntOrNull() ?: return null }
            return if (parts.size == 3) parts.fold(0) { code, part -> code * 100 + part } else null
        }

        /**
        * Newest release above [current]. The repository also holds the iPhone releases, and those of Android
        * are marked as prereleases: only the tag tells them apart.
        */
        fun newest(json: String, current: String): AppRelease? {
            val releases = try {
                Json.parseToJsonElement(json).items
            } catch (_: SerializationException) {
                throw DecodingException("Invalid JSON")
            }
            return releases.filter { it["draft"].string != "true" }
                .mapNotNull(::read)
                .maxByOrNull { code(it.version) ?: 0 }
                ?.takeIf { (code(it.version) ?: 0) > (code(current) ?: Int.MAX_VALUE) }
        }

        private fun read(release: JsonElement): AppRelease? {
            val tag = release["tag_name"].string?.takeIf { it.startsWith(TAG) } ?: return null
            val version = tag.removePrefix(TAG).takeIf { code(it) != null } ?: return null
            val apk = release["assets"].items.firstOrNull { it["name"].string == APK } ?: return null
            return AppRelease(
                version,
                url = apk["browser_download_url"].string?.takeIf { it.startsWith("https://github.com/") } ?: return null,
                size = apk["size"].string?.toLongOrNull() ?: 0,
                sha256 = apk["digest"].string?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            )
        }
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Installing(val release: AppRelease) : UpdateState
    data class Failed(val release: AppRelease, val reason: Reason) : UpdateState

    enum class Reason { Download, Untrusted, Install }
}

/** Finds the new versions on GitHub and installs them over this one. */
class Updates(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val packages = context.packageManager
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null
    private val apk = File(context.cacheDir, "update.apk")

    // A whole APK can take longer than the usual requests.
    private val downloads: OkHttpClient = Http.client.newBuilder().callTimeout(15, TimeUnit.MINUTES).build()

    val version: String = packages.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** Development builds have another signature: Android would refuse the update. */
    private val isDevelopment = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** When the app opens, twice a day at most, and silent when there is nothing new. */
    fun checkSometimes() {
        val elapsed = System.currentTimeMillis() - preferences.getLong(LAST_CHECK, 0)
        if (!isDevelopment && elapsed !in 0..CHECK_INTERVAL_MS) check(isAutomatic = true)
    }

    fun check(isAutomatic: Boolean = false) {
        if (job?.isActive == true) return
        _state.value = UpdateState.Checking
        job = scope.launch {
            _state.value = try {
                val request = Request.Builder().url(RELEASES).header("Accept", "application/vnd.github+json").build()
                val release = AppRelease.newest(Http.client.text(request), version)
                preferences.edit { putLong(LAST_CHECK, System.currentTimeMillis()) }
                if (release == null) apk.delete()
                release?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (_: IOException) {
                if (isAutomatic) UpdateState.Idle else UpdateState.CheckFailed
            }
        }
    }

    fun later() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    fun install(release: AppRelease) {
        if (job?.isActive == true) return
        _state.value = UpdateState.Downloading(release, 0f)
        val previous = job
        job = scope.launch {
            // A cancelled download may still be writing the file.
            previous?.join()
            try {
                // Kept when the installation was refused: it is not downloaded twice.
                val isReady = release.sha256 != null && apk.exists() && sha256(apk) == release.sha256
                val hash = if (isReady) release.sha256 else download(release, apk) { isActive }
                val isTrusted = (release.sha256 == null || release.sha256 == hash) && isNewMelo(apk)
                if (!isTrusted) {
                    apk.delete()
                    _state.value = UpdateState.Failed(release, UpdateState.Reason.Untrusted)
                    return@launch
                }
                _state.value = UpdateState.Installing(release)
                commit(apk)
            } catch (_: IOException) {
                if (isActive) _state.value = UpdateState.Failed(release, UpdateState.Reason.Download)
            }
        }
    }

    private fun sha256(file: File): String {
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                hash.update(buffer, 0, count)
            }
        }
        return hash.digest().toHex()
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    /** Returns the SHA-256 of the file. */
    private fun download(release: AppRelease, target: File, isWanted: () -> Boolean): String {
        val hash = MessageDigest.getInstance("SHA-256")
        downloads.newCall(Request.Builder().url(release.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val total = response.body.contentLength().takeIf { it > 0 } ?: release.size
            target.outputStream().use { output ->
                val input = response.body.byteStream()
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    // "Later" was chosen.
                    if (!isWanted()) throw IOException("Cancelled")
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    hash.update(buffer, 0, count)
                    done += count
                    if (total > 0) publish(release, (done.toFloat() / total).coerceAtMost(1f))
                }
            }
        }
        return hash.digest().toHex()
    }

    private fun publish(release: AppRelease, progress: Float) {
        val shown = (_state.value as? UpdateState.Downloading)?.progress ?: return
        if (progress - shown >= 0.01f || progress == 1f) _state.value = UpdateState.Downloading(release, progress)
    }

    /** Same app, same key, newer. Android checks it again, but its message would not be clear. */
    private fun isNewMelo(apk: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return true
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val new = packages.getPackageArchiveInfo(apk.path, flags) ?: return false
        val installed = packages.getPackageInfo(context.packageName, flags)
        val keys = installed.signingInfo?.apkContentsSigners?.toSet().orEmpty()
        return new.packageName == context.packageName &&
        PackageInfoCompat.getLongVersionCode(new) > PackageInfoCompat.getLongVersionCode(installed) &&
        keys.isNotEmpty() && new.signingInfo?.apkContentsSigners?.toSet() == keys
    }

    private fun commit(apk: File) {
        val installer = packages.packageInstaller
        val parameters = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        parameters.setAppPackageName(context.packageName)
        // Android still asks the first time.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            parameters.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(parameters)
        installer.openSession(id).use { session ->
            session.openWrite("Melo.apk", 0, apk.length()).use { output ->
                apk.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val answer = PendingIntent.getBroadcast(
                context,
                id,
                Intent(context, InstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(answer.intentSender)
        }
    }

    /** Back to the question when the user said no. */
    fun onInstallEnded(isRefused: Boolean) {
        val release = (_state.value as? UpdateState.Installing)?.release ?: return
        _state.value =
            if (isRefused) UpdateState.Available(release) else UpdateState.Failed(release, UpdateState.Reason.Install)
    }

    private companion object {
        const val RELEASES = "https://api.github.com/repos/toussaintrgn/Melo/releases?per_page=50"
        const val LAST_CHECK = "lastCheck"
        const val CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
    }
}

/** Answers of Android during the installation. After a success, the app has been replaced and closed. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            else -> context.graph.updates.onInstallEnded(status == PackageInstaller.STATUS_FAILURE_ABORTED)
        }
    }
}
