package com.thoughtcanvas.app.engine

/**
 * Memory-bounded Undo/Redo stack storing compact dirty-rectangle pixel patches.
 * Supports dozens of undo steps even on large canvases with minimal RAM usage.
 */
sealed class HistoryAction {
    abstract val estimatedBytes: Long

    data class PixelPatch(
        val layerId: String,
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
        val beforePixels: IntArray,
        val afterPixels: IntArray
    ) : HistoryAction() {
        override val estimatedBytes: Long
            get() = (beforePixels.size.toLong() + afterPixels.size.toLong()) * 4L

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PixelPatch) return false
            return layerId == other.layerId &&
                left == other.left && top == other.top &&
                width == other.width && height == other.height &&
                beforePixels.contentEquals(other.beforePixels) &&
                afterPixels.contentEquals(other.afterPixels)
        }

        override fun hashCode(): Int {
            var result = layerId.hashCode()
            result = 31 * result + left
            result = 31 * result + top
            result = 31 * result + width
            result = 31 * result + height
            result = 31 * result + beforePixels.contentHashCode()
            result = 31 * result + afterPixels.contentHashCode()
            return result
        }
    }
}

class UndoRedoManager(
    private val maxSteps: Int = 40,
    private val maxBytes: Long = 48L * 1024L * 1024L
) {
    private val undoStack = ArrayDeque<HistoryAction>()
    private val redoStack = ArrayDeque<HistoryAction>()
    private var totalBytes: Long = 0L

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoCount: Int get() = undoStack.size
    val redoCount: Int get() = redoStack.size

    fun push(action: HistoryAction) {
        if (action.estimatedBytes <= 0L) return
        // New edit invalidates redo branch
        while (redoStack.isNotEmpty()) {
            totalBytes -= redoStack.removeLast().estimatedBytes
        }
        undoStack.addLast(action)
        totalBytes += action.estimatedBytes

        while (undoStack.size > maxSteps || (undoStack.size > 1 && totalBytes > maxBytes)) {
            totalBytes -= undoStack.removeFirst().estimatedBytes
        }
    }

    fun popUndo(): HistoryAction? {
        val action = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(action)
        return action
    }

    fun popRedo(): HistoryAction? {
        val action = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(action)
        return action
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        totalBytes = 0L
    }
}
