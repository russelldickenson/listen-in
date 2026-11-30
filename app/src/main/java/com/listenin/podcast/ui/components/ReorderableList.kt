package com.listenin.podcast.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

@Composable
fun rememberReorderState(
    onMove: (fromIndex: Int, toIndex: Int) -> Unit
): ReorderState {
    // Keep the latest callback without recreating state (and dropping an active drag).
    val currentOnMove = rememberUpdatedState(onMove)
    return remember { ReorderState { from, to -> currentOnMove.value(from, to) } }
}

class ReorderState(
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit
) {
    var draggedIndex by mutableIntStateOf(-1)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set

    private var itemHeightPx = 0f

    fun onDragStart(index: Int) {
        draggedIndex = index
        dragOffsetY = 0f
    }

    /** Measured from the row being dragged, so the threshold matches the real item height. */
    fun onItemHeight(px: Int) {
        itemHeightPx = px.toFloat()
    }

    fun onDrag(dragAmount: Float, totalItems: Int, fallbackRowHeightPx: Float) {
        dragOffsetY += dragAmount
        val height = if (itemHeightPx > 0f) itemHeightPx else fallbackRowHeightPx
        val threshold = height * 0.5f

        // Allow several swaps within one drag event so fast drags don't stutter.
        while (dragOffsetY > threshold && draggedIndex < totalItems - 1) {
            val target = draggedIndex + 1
            onMove(draggedIndex, target)
            draggedIndex = target
            dragOffsetY -= height
        }
        while (dragOffsetY < -threshold && draggedIndex > 0) {
            val target = draggedIndex - 1
            onMove(draggedIndex, target)
            draggedIndex = target
            dragOffsetY += height
        }
    }

    fun onDragEnd() {
        draggedIndex = -1
        dragOffsetY = 0f
        itemHeightPx = 0f
    }
}

/** Key the gesture on the item id, not its index, so swaps never restart the detector mid-drag. */
@Composable
fun Modifier.dragHandle(
    itemId: Long,
    index: Int,
    reorderState: ReorderState,
    totalItems: Int,
    fallbackRowHeightPx: Float = 240f
): Modifier {
    val currentIndex = rememberUpdatedState(index)
    return pointerInput(itemId) {
        detectDragGesturesAfterLongPress(
            onDragStart = { reorderState.onDragStart(currentIndex.value) },
            onDragEnd = { reorderState.onDragEnd() },
            onDragCancel = { reorderState.onDragEnd() },
            onDrag = { change, dragAmount ->
                change.consume()
                reorderState.onDrag(dragAmount.y, totalItems, fallbackRowHeightPx)
            }
        )
    }
}
