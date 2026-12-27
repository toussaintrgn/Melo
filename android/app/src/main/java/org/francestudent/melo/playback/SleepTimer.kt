package org.francestudent.melo.playback

/**
* Pauses after [minutes], or at the end of the current track when `null`.
* Times come from `SystemClock.elapsedRealtime()`, which ignores clock changes.
*/
data class SleepTimer(val minutes: Int?, val startMs: Long) {
    val deadlineMs: Long? get() = minutes?.let { startMs + it * 60_000L }

    fun remainingMs(nowMs: Long): Long? = deadlineMs?.let { (it - nowMs).coerceAtLeast(0) }

    /** Volume between 0 and 1: the sound goes down gradually over the last seconds. */
    fun fadeFactor(nowMs: Long): Float =
        remainingMs(nowMs)?.let { (it.toFloat() / FADE_MS).coerceIn(0f, 1f) } ?: 1f

    companion object {
        const val FADE_MS = 20_000L
        const val MAX_MINUTES = 24 * 60
        val PRESETS = listOf(5, 15, 30, 45, 60)
    }
}
