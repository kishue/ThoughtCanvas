package com.thoughtcanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoRedoManagerTest {

    private fun patch(tag: Int, size: Int = 10): HistoryAction.PixelPatch {
        return HistoryAction.PixelPatch(
            layerId = "layer_1",
            left = tag,
            top = 0,
            width = size,
            height = 1,
            beforePixels = IntArray(size) { tag },
            afterPixels = IntArray(size) { tag + 100 }
        )
    }

    @Test
    fun undoRedoAndBranchInvalidation() {
        val mgr = UndoRedoManager(maxSteps = 10)
        assertFalse(mgr.canUndo)
        assertFalse(mgr.canRedo)

        mgr.push(patch(1))
        mgr.push(patch(2))
        assertEquals(2, mgr.undoCount)

        val undone = mgr.popUndo() as HistoryAction.PixelPatch
        assertEquals(2, undone.left)
        assertTrue(mgr.canRedo)

        val redone = mgr.popRedo() as HistoryAction.PixelPatch
        assertEquals(2, redone.left)
        assertFalse(mgr.canRedo)

        // Undo one, then push a brand-new edit -> redo branch must clear.
        mgr.popUndo()
        mgr.push(patch(3))
        assertFalse(mgr.canRedo)
        assertEquals(2, mgr.undoCount)
    }

    @Test
    fun evictsOldestWhenStepLimitExceeded() {
        val mgr = UndoRedoManager(maxSteps = 3)
        mgr.push(patch(1))
        mgr.push(patch(2))
        mgr.push(patch(3))
        mgr.push(patch(4))

        assertEquals(3, mgr.undoCount)
        assertEquals(4, (mgr.popUndo() as HistoryAction.PixelPatch).left)
        assertEquals(3, (mgr.popUndo() as HistoryAction.PixelPatch).left)
        assertEquals(2, (mgr.popUndo() as HistoryAction.PixelPatch).left)
        assertNull(mgr.popUndo())
    }

    @Test
    fun evictsOldestWhenByteBudgetExceeded() {
        // Each patch(size=100) holds 200 ints = 800 bytes
        val mgr = UndoRedoManager(maxSteps = 50, maxBytes = 1600L)
        mgr.push(patch(1, size = 100))
        mgr.push(patch(2, size = 100))
        mgr.push(patch(3, size = 100))

        assertEquals(2, mgr.undoCount)
        assertNotNull(mgr.popUndo())
        assertNotNull(mgr.popUndo())
        assertNull(mgr.popUndo())
    }
}
