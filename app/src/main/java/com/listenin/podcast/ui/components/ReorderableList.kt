package com.listenin.podcast.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

@Composable
fun rememberReorderState(
    itemCount: Int,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit
): ReorderState {
    return remember(itemCount, onMove) {
        ReorderState(onMove)
    }
}

class ReorderState(
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit
) {
    var draggedIndex by mutableIntStateOf(-1)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set

    fun onDragStart(index: Int) {
        draggedIndex = index
        dragOffsetY = 0f
    }

    fun onDrag(dragAmount: Float, itemHeightPx: Float, totalItems: Int) {
        dragOffsetY += dragAmount
        val threshold = itemHeightPx * 0.8f
        if (dragOffsetY > threshold && draggedIndex < totalItems - 1) {
            val target = draggedIndex + 1
            onMove(draggedIndex, target)
            draggedIndex = target
            dragOffsetY -= itemHeightPx
        } else if (dragOffsetY < -threshold && draggedIndex > 0) {
            val target = draggedIndex - 1
            onMove(draggedIndex, target)
            draggedIndex = target
            dragOffsetY += itemHeightPx
        }
    }

    fun onDragEnd() {
        draggedIndex = -1
        dragOffsetY = 0f
    }
}

fun Modifier.dragHandle(
    index: Int,
    reorderState: ReorderState,
    totalItems: Int,
    estimatedItemHeightPx: Float = 100f
): Modifier = this.pointerInput(index, totalItems) {
    detectDragGesturesAfterLongPress(
        onDragStart = { reorderState.onDragStart(index) },
        onDragEnd = { reorderState.onDragEnd() },
        onDragCancel = { reorderState.onDragEnd() },
        onDrag = { change, dragAmount ->
            change.consume()
            reorderState.onDrag(dragAmount.y, estimatedItemHeightPx, totalItems)
        }
    )
}
