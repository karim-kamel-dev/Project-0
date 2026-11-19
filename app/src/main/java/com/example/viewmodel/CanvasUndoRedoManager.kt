package com.example.viewmodel

import androidx.compose.runtime.Immutable

@Immutable
data class CanvasHistoryEntry(
    val frameIndex: Int,
    val label: String,
    val beforePaths: List<DrawnPath>,
    val afterPaths: List<DrawnPath>
)

@Immutable
data class FrameUndoRedoState(
    val undoStack: List<CanvasHistoryEntry> = emptyList(),
    val redoStack: List<CanvasHistoryEntry> = emptyList()
)

/**
 * Tracks immutable snapshots of frame drawing paths in [CanvasViewModel] so users can revert
 * (undo) or re-apply (redo) strokes, fills, clears, and selection transforms per frame.
 */
class CanvasUndoRedoManager(
    private val maxHistoryPerFrame: Int = 100
) {
    private val frameHistories = mutableMapOf<Int, FrameUndoRedoState>()
    private var pendingBatchFrameIndex: Int? = null
    private var pendingBatchBeforePaths: List<DrawnPath>? = null
    private var pendingBatchLabel: String = "Move Paths"

    fun recordAction(
        frameIndex: Int,
        label: String,
        beforePaths: List<DrawnPath>,
        afterPaths: List<DrawnPath>
    ) {
        if (beforePaths == afterPaths) return
        val current = frameHistories[frameIndex] ?: FrameUndoRedoState()
        val entry = CanvasHistoryEntry(
            frameIndex = frameIndex,
            label = label,
            beforePaths = beforePaths,
            afterPaths = afterPaths
        )
        val trimmedUndo = (current.undoStack + entry).let { list ->
            if (list.size > maxHistoryPerFrame) list.drop(list.size - maxHistoryPerFrame) else list
        }
        frameHistories[frameIndex] = FrameUndoRedoState(
            undoStack = trimmedUndo,
            redoStack = emptyList()
        )
    }

    fun beginBatch(frameIndex: Int, initialPaths: List<DrawnPath>, label: String = "Move Paths") {
        pendingBatchFrameIndex = frameIndex
        pendingBatchBeforePaths = initialPaths
        pendingBatchLabel = label
    }

    fun commitBatch(frameIndex: Int, finalPaths: List<DrawnPath>) {
        val startFrame = pendingBatchFrameIndex
        val before = pendingBatchBeforePaths
        val label = pendingBatchLabel
        pendingBatchFrameIndex = null
        pendingBatchBeforePaths = null
        if (startFrame == frameIndex && before != null && before != finalPaths) {
            recordAction(
                frameIndex = frameIndex,
                label = label,
                beforePaths = before,
                afterPaths = finalPaths
            )
        }
    }

    fun cancelBatch(): List<DrawnPath>? {
        val before = pendingBatchBeforePaths
        pendingBatchFrameIndex = null
        pendingBatchBeforePaths = null
        return before
    }

    fun hasActiveBatch(): Boolean = pendingBatchFrameIndex != null

    fun canUndo(frameIndex: Int): Boolean =
        frameHistories[frameIndex]?.undoStack?.isNotEmpty() == true

    fun canRedo(frameIndex: Int): Boolean =
        frameHistories[frameIndex]?.redoStack?.isNotEmpty() == true

    fun undoCount(frameIndex: Int): Int =
        frameHistories[frameIndex]?.undoStack?.size ?: 0

    fun redoCount(frameIndex: Int): Int =
        frameHistories[frameIndex]?.redoStack?.size ?: 0

    fun peekUndoLabel(frameIndex: Int): String? =
        frameHistories[frameIndex]?.undoStack?.lastOrNull()?.label

    fun peekRedoLabel(frameIndex: Int): String? =
        frameHistories[frameIndex]?.redoStack?.lastOrNull()?.label

    fun undo(frameIndex: Int): List<DrawnPath>? {
        val current = frameHistories[frameIndex] ?: return null
        val entry = current.undoStack.lastOrNull() ?: return null
        frameHistories[frameIndex] = FrameUndoRedoState(
            undoStack = current.undoStack.dropLast(1),
            redoStack = current.redoStack + entry
        )
        return entry.beforePaths
    }

    fun redo(frameIndex: Int): List<DrawnPath>? {
        val current = frameHistories[frameIndex] ?: return null
        val entry = current.redoStack.lastOrNull() ?: return null
        frameHistories[frameIndex] = FrameUndoRedoState(
            undoStack = current.undoStack + entry,
            redoStack = current.redoStack.dropLast(1)
        )
        return entry.afterPaths
    }

    fun shiftFramesForInsert(insertAt: Int, totalFramesBeforeInsert: Int) {
        val shifted = mutableMapOf<Int, FrameUndoRedoState>()
        for (i in 0 until totalFramesBeforeInsert) {
            val targetIdx = if (i >= insertAt) i + 1 else i
            frameHistories[i]?.let { history ->
                shifted[targetIdx] = FrameUndoRedoState(
                    undoStack = history.undoStack.map { it.copy(frameIndex = targetIdx) },
                    redoStack = history.redoStack.map { it.copy(frameIndex = targetIdx) }
                )
            }
        }
        frameHistories.clear()
        frameHistories.putAll(shifted)
    }

    fun compactFramesAfterDelete(removedIndex: Int, totalFramesBeforeDelete: Int) {
        val compacted = mutableMapOf<Int, FrameUndoRedoState>()
        var writeIdx = 0
        for (i in 0 until totalFramesBeforeDelete) {
            if (i == removedIndex) continue
            frameHistories[i]?.let { history ->
                compacted[writeIdx] = FrameUndoRedoState(
                    undoStack = history.undoStack.map { it.copy(frameIndex = writeIdx) },
                    redoStack = history.redoStack.map { it.copy(frameIndex = writeIdx) }
                )
            }
            writeIdx++
        }
        frameHistories.clear()
        frameHistories.putAll(compacted)
    }

    fun clearFrame(frameIndex: Int) {
        frameHistories.remove(frameIndex)
    }

    fun clearAll() {
        frameHistories.clear()
        pendingBatchFrameIndex = null
        pendingBatchBeforePaths = null
    }
}
