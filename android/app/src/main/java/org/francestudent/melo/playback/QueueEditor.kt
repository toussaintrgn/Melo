package org.francestudent.melo.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import org.francestudent.melo.model.Track

/** Tracks taken out of the queue, with what is needed to put them back. */
class QueueRemoval(val entries: List<Entry>) {
    /** [rank] is the position in the play order, which differs from [index] when shuffled. */
    class Entry(val index: Int, val rank: Int, val item: MediaItem)
}

/** Indices of the whole queue, in the order they are played. */
fun Player.playOrder(): List<Int> {
    val timeline = currentTimeline
    if (timeline.isEmpty) return emptyList()
    return generateSequence(timeline.getFirstWindowIndex(shuffleModeEnabled)) { index ->
        timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffleModeEnabled).takeIf { it != C.INDEX_UNSET }
    }.toList()
}

/** Changes the queue on the player itself: a `MediaController` cannot change the shuffled order. */
@OptIn(UnstableApi::class)
class QueueEditor(private val player: ExoPlayer) {
    fun tracks(): List<Track> = player.playOrder().map { player.getMediaItemAt(it).toTrack() }

    /** Keeps what was played up to the current track, then [tracks]; shuffle goes off. */
    fun replaceUpcoming(tracks: List<Track>) {
        if (player.mediaItemCount == 0) return
        val order = player.playOrder()
        val played = order.take(order.indexOf(player.currentMediaItemIndex)).map(player::getMediaItemAt)
        // The current item is never removed, so the sound goes on.
        player.shuffleModeEnabled = false
        player.removeMediaItems(player.currentMediaItemIndex + 1, player.mediaItemCount)
        player.removeMediaItems(0, player.currentMediaItemIndex)
        player.addMediaItems(0, played)
        player.addMediaItems(tracks.map { it.toMediaItem().withStreamUri() })
    }

    /** Moves [entry] to the place of [target]. False when the queue has changed in the meantime. */
    fun move(entry: QueueEntry, target: QueueEntry): Boolean {
        if (!holds(entry) || !holds(target)) return false
        if (player.shuffleModeEnabled) {
            val order = player.playOrder().toMutableList()
            val rank = order.indexOf(target.index)
            order.remove(entry.index)
            order.add(rank, entry.index)
            setPlayOrder(order)
        } else {
            player.moveMediaItem(entry.index, target.index)
        }
        return true
    }

    fun remove(entry: QueueEntry): QueueRemoval? = if (holds(entry)) remove(setOf(entry.index)) else null

    /** Removes everything after the current track. */
    fun clearUpcoming(): QueueRemoval? {
        val order = player.playOrder()
        return remove(order.drop(order.indexOf(player.currentMediaItemIndex) + 1).toSet())
    }

    private fun remove(indices: Set<Int>): QueueRemoval? {
        val entries = player.playOrder().withIndex()
            .filter { (_, index) -> index in indices && index != player.currentMediaItemIndex }
            .map { (rank, index) -> QueueRemoval.Entry(index, rank, player.getMediaItemAt(index)) }
            .sortedBy { it.index }
        if (entries.isEmpty()) return null
        // From the end, so that the remaining indices stay right.
        for (run in entries.map { it.index }.runs().asReversed()) player.removeMediaItems(run.first, run.last + 1)
        return QueueRemoval(entries)
    }

    /** Puts tracks back where they were, or as close as possible after the current one. */
    fun restore(removal: QueueRemoval) {
        val isShuffled = player.shuffleModeEnabled
        val order = player.playOrder().toMutableList()
        val first = if (isShuffled || order.isEmpty()) 0 else player.currentMediaItemIndex + 1

        val places = mutableListOf<Int>()
        for (entry in removal.entries) {
            val lowest = places.lastOrNull()?.plus(1) ?: first
            places += entry.index.coerceAtLeast(lowest).coerceAtMost(order.size + places.size)
        }
        val items = places.zip(removal.entries.map { it.item }).toMap()
        for (run in places.runs()) player.addMediaItems(run.first, run.map(items::getValue))
        if (!isShuffled) return

        for (place in places) order.replaceAll { if (it >= place) it + 1 else it }
        val afterCurrent = order.indexOf(player.currentMediaItemIndex) + 1
        for ((entry, place) in removal.entries.zip(places).sortedBy { it.first.rank }) {
            order.add(entry.rank.coerceAtLeast(afterCurrent).coerceAtMost(order.size), place)
        }
        setPlayOrder(order)
    }

    /** [order] must hold every index of the queue once. */
    fun setPlayOrder(order: List<Int>) = player.setShuffleOrder(MeloShuffleOrder(order) { player.currentMediaItemIndex })

    private fun holds(entry: QueueEntry) =
        entry.index < player.mediaItemCount && player.getMediaItemAt(entry.index).mediaId == entry.track.id

    /** Groups ascending numbers that follow each other: one change of the player for each group. */
    private fun List<Int>.runs(): List<IntRange> = fold(mutableListOf()) { runs, index ->
        val last = runs.lastOrNull()
        if (last != null && last.last + 1 == index) runs[runs.lastIndex] = last.first..index else runs += index..index
        runs
    }
}
