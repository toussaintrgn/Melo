package org.francestudent.melo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.francestudent.melo.R
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import org.francestudent.melo.playback.QueueEntry

/** How long a removal can be undone. */
private const val UNDO_DELAY_MS = 6_000L

/** "Up next": reorder, remove (with undo), tap to jump, clear or save as a playlist. */
@Composable
fun Queue(track: Track, state: PlayerState, player: PlayerViewModel, library: LibraryViewModel) {
    val list = rememberLazyListState()
    // Starts again from the player's list as soon as it changes.
    val drag = remember(state.upcoming) { QueueDrag(state.upcoming, list, player::move) }
    LaunchedEffect(drag, drag.key) {
        while (drag.key != null) {
            withFrameNanos { }
            drag.scrollNearEdges()
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 72.dp)) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), Alignment.Center) {
                    Spacer(Modifier.size(36.dp, 5.dp).clip(CircleShape).background(Palette.dimmed))
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Alignment.Center) {
                    Line(stringResource(R.string.queue), Type.heading(18.7.sp))
                    Box(Modifier.align(Alignment.CenterEnd)) {
                        QueueMenu(state.upcoming.isNotEmpty(), player, library)
                    }
                }
                SectionHeader(stringResource(R.string.now_playing), Modifier.padding(vertical = 8.dp))
                TrackRow(track, isCurrent = true, onClick = {}, isPlaying = state.isPlaying) {
                    TrackMenu(track, player, library)
                }
                SectionHeader(stringResource(R.string.up_next), Modifier.padding(top = 20.dp, bottom = 8.dp))
                if (state.upcoming.isEmpty()) {
                    Text(
                        stringResource(R.string.queue_empty),
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(14.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                    )
                }
            }
            itemsIndexed(drag.rows, key = { _, row -> row.key }) { position, row ->
                val isDragged = drag.key == row.key
                val placement = if (isDragged) {
                    Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset }.background(Palette.elevated)
                } else {
                    Modifier.animateItem()
                }
                Box(placement) {
                    TrackRow(row.entry.track, isCurrent = false, onClick = { player.jumpTo(row.entry.index) }) {
                        ActionIcon(R.drawable.ic_close, R.string.remove, size = 20.dp, tint = Palette.textSecondary) {
                            player.remove(row.entry)
                        }
                        DragHandle(drag, row.key, position)
                    }
                }
            }
        }
        UndoBar(player, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun DragHandle(drag: QueueDrag, key: String, position: Int) {
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    Box(
        Modifier
            .size(44.dp)
            .semantics {
                // Dragging is not possible with a screen reader.
                customActions = listOfNotNull(
                    CustomAccessibilityAction(up) { drag.moveBy(key, -1) }.takeIf { position > 0 },
                    CustomAccessibilityAction(down) { drag.moveBy(key, 1) }.takeIf { position < drag.rows.lastIndex },
                )
            }
            .pointerInput(drag, key) {
                detectVerticalDragGestures(
                    onDragStart = { drag.start(key) },
                    onDragEnd = drag::drop,
                    onDragCancel = drag::cancel,
                ) { change, amount ->
                    change.consume()
                    drag.dragBy(amount)
                }
            },
        Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_drag), stringResource(R.string.reorder), Modifier.size(22.dp), Palette.textSecondary)
    }
}

private class QueueRow(val key: String, val entry: QueueEntry)

/** Order shown while a row is dragged; the player only learns about it on release. */
private class QueueDrag(
    private val upcoming: List<QueueEntry>,
    private val list: LazyListState,
    private val move: (QueueEntry, QueueEntry) -> Boolean,
) {
    val rows = keyed(upcoming).toMutableStateList()

    /** Row being dragged. */
    var key by mutableStateOf<String?>(null)
    private set

    /** Distance between the finger's row and its place in the list. */
    var offset by mutableFloatStateOf(0f)
    private set

    fun start(key: String) {
        this.key = key
        offset = 0f
    }

    fun dragBy(amount: Float) {
        offset += amount
        val visible = list.layoutInfo.visibleItemsInfo
        val dragged = visible.firstOrNull { it.key == key } ?: return
        val middle = (dragged.offset + offset + dragged.size / 2f).toInt()
        val target = visible.firstOrNull { it.key != key && middle in it.offset until it.offset + it.size } ?: return
        val to = rows.indexOfFirst { it.key == target.key }
        val from = rows.indexOfFirst { it.key == key }
        if (to < 0 || from < 0) return
        // Without this, the list would follow its first row when that row moves.
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        rows.add(to, rows.removeAt(from))
        offset += dragged.offset - target.offset
    }

    /** Scrolls when the dragged row goes past the top or the bottom. */
    suspend fun scrollNearEdges() {
        val layout = list.layoutInfo
        val dragged = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        val top = dragged.offset + offset
        val above = top - layout.viewportStartOffset
        val below = top + dragged.size - layout.viewportEndOffset
        val step = if (above < 0) above else if (below > 0) below else return
        val limit = dragged.size / 4f
        dragBy(list.scrollBy(step.coerceIn(-limit, limit)))
    }

    fun drop() {
        val position = rows.indexOfFirst { it.key == key }
        key = null
        offset = 0f
        if (position >= 0) commit(position)
    }

    fun cancel() {
        key = null
        offset = 0f
        reset()
    }

    fun moveBy(key: String, step: Int): Boolean {
        val from = rows.indexOfFirst { it.key == key }
        val to = from + step
        if (from < 0 || to !in rows.indices) return false
        rows.add(to, rows.removeAt(from))
        return commit(to)
    }

    private fun commit(position: Int): Boolean {
        val entry = rows[position].entry
        val target = upcoming[position]
        if (entry == target) return true
        return move(entry, target).also { if (!it) reset() }
    }

    private fun reset() {
        rows.clear()
        rows.addAll(keyed(upcoming))
    }

    private companion object {
        /** The same track can be in the queue several times. */
        fun keyed(entries: List<QueueEntry>): List<QueueRow> {
            val seen = mutableMapOf<String, Int>()
            return entries.map { entry ->
                val count = seen.merge(entry.track.id, 1, Int::plus)
                QueueRow("${entry.track.id}#$count", entry)
            }
        }
    }
}

@Composable
private fun QueueMenu(canClear: Boolean, player: PlayerViewModel, library: LibraryViewModel) {
    var isOpen by remember { mutableStateOf(false) }
    var isNaming by rememberSaveable { mutableStateOf(false) }
    var isClearing by rememberSaveable { mutableStateOf(false) }
    ActionIcon(R.drawable.ic_more, R.string.queue_options, tint = Palette.text) { isOpen = true }
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = { isOpen = false },
        shape = RoundedCornerShape(14.dp),
        containerColor = Palette.elevated,
    ) {
        val actions = listOfNotNull(
            MenuAction(R.string.save_as_playlist) { isNaming = true },
            MenuAction(R.string.clear_queue) { isClearing = true }.takeIf { canClear },
        )
        for (action in actions) {
            DropdownMenuItem(
                text = { Text(stringResource(action.label), style = Type.body()) },
                onClick = {
                    isOpen = false
                    action.run()
                },
            )
        }
    }
    if (isNaming) {
        // The whole queue: tracks already played, the current one and the next ones.
        NameDialog(R.string.save_as_playlist, "", onClose = { isNaming = false }) {
            library.createPlaylist(it, player.queueTracks())
        }
    }
    if (isClearing) {
        ConfirmDialog(R.string.clear_queue_question, R.string.clear_queue, onClose = { isClearing = false }) {
            player.clearQueue()
        }
    }
}

@Composable
private fun UndoBar(player: PlayerViewModel, modifier: Modifier) {
    val removal by player.lastRemoval.collectAsStateWithLifecycle()
    val count = removal?.entries?.size ?: return
    LaunchedEffect(removal) {
        delay(UNDO_DELAY_MS)
        player.forgetRemoval()
    }
    Row(
        modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.elevated)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.tracks_removed, count, count),
            Modifier.weight(1f),
            Palette.text,
            style = Type.body(15.sp),
        )
        Text(
            stringResource(R.string.undo),
            Modifier.pressable(onClick = player::undoRemoval),
            Palette.accent,
            style = Type.label(15.sp, FontWeight.Bold),
        )
    }
}
