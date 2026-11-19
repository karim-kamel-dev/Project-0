package com.example

import com.example.viewmodel.CanvasViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasViewModelTest {

    @Test
    fun drawingPathCommitsToCurrentFrameAndClearsRedo() {
        val vm = CanvasViewModel()

        vm.startPath(0.1f, 0.2f, 0.8f)
        vm.appendToPath(0.3f, 0.4f, 0.9f)
        vm.appendToPath(0.5f, 0.6f, 1.0f)
        assertNotNull(vm.uiState.value.activePath)
        assertEquals(3, vm.uiState.value.activePath?.points?.size)

        vm.commitPath()
        assertNull(vm.uiState.value.activePath)
        assertEquals(1, vm.getPathsForFrame(0).size)
        assertEquals(3, vm.getPathsForFrame(0).first().points.size)
        assertTrue(vm.uiState.value.canUndo)
        assertFalse(vm.uiState.value.canRedo)
    }

    @Test
    fun frameByFrameStorageIsolatesPathsPerFrameAndSupportsUndoRedo() {
        val vm = CanvasViewModel()

        // Draw 1 path on Frame 0
        vm.setColor(0xFF1E40AFL)
        vm.startPath(0.2f, 0.2f)
        vm.appendToPath(0.4f, 0.4f)
        vm.commitPath()

        // Add Frame 1 and draw 2 paths
        vm.addFrame()
        assertEquals(1, vm.uiState.value.currentFrameIndex)
        assertEquals(2, vm.uiState.value.totalFrames)
        assertEquals(1, vm.uiState.value.previousFramePaths.size)

        vm.setColor(0xFFDC2626L)
        vm.startPath(0.6f, 0.6f)
        vm.commitPath()
        vm.startPath(0.7f, 0.7f)
        vm.commitPath()

        assertEquals(1, vm.getPathsForFrame(0).size)
        assertEquals(2, vm.getPathsForFrame(1).size)

        // Undo and redo on Frame 1 without touching Frame 0
        vm.undo()
        assertEquals(1, vm.getPathsForFrame(1).size)
        assertTrue(vm.uiState.value.canRedo)
        vm.redo()
        assertEquals(2, vm.getPathsForFrame(1).size)
        assertEquals(1, vm.getPathsForFrame(0).size)
    }

    @Test
    fun duplicateAndDeleteFrameMaintainsSequentialFrameIndices() {
        val vm = CanvasViewModel()
        vm.startPath(0.1f, 0.1f)
        vm.commitPath()

        vm.duplicateCurrentFrame()
        assertEquals(2, vm.uiState.value.totalFrames)
        assertEquals(1, vm.uiState.value.currentFrameIndex)
        assertEquals(1, vm.getPathsForFrame(0).size)
        assertEquals(1, vm.getPathsForFrame(1).size)

        vm.selectFrame(0)
        vm.deleteCurrentFrame()
        assertEquals(1, vm.uiState.value.totalFrames)
        assertEquals(0, vm.uiState.value.currentFrameIndex)
        assertEquals(1, vm.getPathsForFrame(0).size)
    }

    @Test
    fun onionSkinTracksPreviousAndNextFramesWithAdjustableAlphaAndFalloff() {
        val vm = CanvasViewModel()

        // Populate frames 0, 1, 2, 3
        vm.startPath(0.1f, 0.1f); vm.commitPath()
        vm.addFrame(); vm.startPath(0.2f, 0.2f); vm.commitPath()
        vm.addFrame(); vm.startPath(0.3f, 0.3f); vm.commitPath()
        vm.addFrame(); vm.startPath(0.4f, 0.4f); vm.commitPath()

        // Navigate to Frame 2; default config tracks 2 prev (0, 1) and 1 next (3)
        vm.setOnionSkinAlpha(0.40f)
        vm.setOnionSkinFalloff(0.50f)
        vm.setOnionSkinPreviousCount(2)
        vm.setOnionSkinNextCount(1)
        vm.selectFrame(2)

        val skins = vm.uiState.value.onionSkinFrames
        assertEquals(3, skins.size)

        // Furthest prev (-2 -> frame 0) rendered first with attenuated alpha 0.40 * 0.50 = 0.20
        val prevTwo = skins.first { it.frameIndex == 0 }
        assertEquals(-2, prevTwo.offset)
        assertEquals(0.20f, prevTwo.alpha, 0.001f)
        assertEquals(vm.uiState.value.onionSkin.previousTintArgb, prevTwo.tintArgb)

        // Immediate prev (-1 -> frame 1) has full baseAlpha 0.40
        val prevOne = skins.first { it.frameIndex == 1 }
        assertEquals(-1, prevOne.offset)
        assertEquals(0.40f, prevOne.alpha, 0.001f)

        // Immediate next (+1 -> frame 3) has full baseAlpha 0.40 and next tint
        val nextOne = skins.first { it.frameIndex == 3 }
        assertEquals(1, nextOne.offset)
        assertEquals(0.40f, nextOne.alpha, 0.001f)
        assertEquals(vm.uiState.value.onionSkin.nextTintArgb, nextOne.tintArgb)

        // Turning off color tint sets tintArgb to null while keeping alpha
        vm.setOnionSkinColorTint(false)
        assertTrue(vm.uiState.value.onionSkinFrames.all { it.tintArgb == null })

        // Disabling onion skin clears tracked onion frames, re-enabling restores them
        vm.toggleOnionSkin()
        assertTrue(vm.uiState.value.onionSkinFrames.isEmpty())
        vm.toggleOnionSkin()
        assertEquals(3, vm.uiState.value.onionSkinFrames.size)
    }

    @Test
    fun floatingPaletteToolsSupportPencilEraserFillAndSelection() {
        val vm = CanvasViewModel()

        vm.setTool(com.example.ui.canvas.FloatingCanvasTool.PENCIL)
        assertFalse(vm.uiState.value.isEraser)
        vm.startPath(0.2f, 0.2f)
        vm.commitPath()
        assertEquals(1, vm.getPathsForFrame(0).size)

        vm.setTool(com.example.ui.canvas.FloatingCanvasTool.ERASER)
        assertTrue(vm.uiState.value.isEraser)

        vm.setTool(com.example.ui.canvas.FloatingCanvasTool.FILL_BUCKET)
        assertFalse(vm.uiState.value.isEraser)
        vm.fillCurrentFrame()
        assertEquals(2, vm.getPathsForFrame(0).size)

        vm.setTool(com.example.ui.canvas.FloatingCanvasTool.SELECTION)
        val beforeX = vm.getPathsForFrame(0).first().points.first().x
        vm.translateCurrentFramePaths(0.1f, 0.05f)
        val afterX = vm.getPathsForFrame(0).first().points.first().x
        assertEquals(beforeX + 0.1f, afterX, 0.001f)
    }

    @Test
    fun undoRedoManagerTracksStrokesClearFillAndBatchedTransforms() {
        val vm = CanvasViewModel()

        // 1. Draw two paths and fill
        vm.startPath(0.1f, 0.1f); vm.commitPath()
        vm.startPath(0.2f, 0.2f); vm.commitPath()
        vm.fillCurrentFrame()
        assertEquals(3, vm.getPathsForFrame(0).size)
        assertEquals(3, vm.uiState.value.undoCount)
        assertEquals("Fill Frame", vm.uiState.value.lastUndoLabel)

        // 2. Batched selection drag coalesces into 1 undo step
        vm.beginSelectionTransform()
        vm.translateCurrentFramePaths(0.05f, 0.0f)
        vm.translateCurrentFramePaths(0.05f, 0.0f)
        vm.commitSelectionTransform()
        assertEquals(4, vm.uiState.value.undoCount)
        assertEquals("Move Paths", vm.uiState.value.lastUndoLabel)
        assertEquals(0.2f, vm.getPathsForFrame(0).first().points.first().x, 0.001f)

        // Single undo reverts entire batched move
        vm.undo()
        assertEquals(0.1f, vm.getPathsForFrame(0).first().points.first().x, 0.001f)
        assertEquals(3, vm.uiState.value.undoCount)
        assertEquals(1, vm.uiState.value.redoCount)

        // Redo re-applies batched move
        vm.redo()
        assertEquals(0.2f, vm.getPathsForFrame(0).first().points.first().x, 0.001f)
        assertEquals(0, vm.uiState.value.redoCount)

        // 3. Clear Frame is undoable & redoable
        vm.clearCurrentFrame()
        assertEquals(0, vm.getPathsForFrame(0).size)
        assertTrue(vm.uiState.value.canUndo)
        assertEquals("Clear Frame", vm.uiState.value.lastUndoLabel)

        vm.undo()
        assertEquals(3, vm.getPathsForFrame(0).size)
        assertEquals("Clear Frame", vm.uiState.value.lastRedoLabel)

        // 4. New commit clears redo branch
        vm.startPath(0.8f, 0.8f); vm.commitPath()
        assertFalse(vm.uiState.value.canRedo)
        assertEquals(0, vm.uiState.value.redoCount)
    }

    @Test
    fun toolPropertiesBrushSizeHardnessAndOpacityApplyToCommittedPaths() {
        val vm = CanvasViewModel()

        vm.setStrokeWidth(24f)
        vm.setHardness(0.35f)
        vm.setOpacity(0.65f)

        assertEquals(24f, vm.uiState.value.strokeWidth, 0.001f)
        assertEquals(0.35f, vm.uiState.value.brushHardness, 0.001f)
        assertEquals(0.65f, vm.uiState.value.brushOpacity, 0.001f)

        vm.startPath(0.4f, 0.4f)
        vm.appendToPath(0.6f, 0.6f)
        vm.commitPath()

        val committed = vm.getPathsForFrame(0).single()
        assertEquals(24f, committed.strokeWidth, 0.001f)
        assertEquals(0.35f, committed.hardness, 0.001f)
        assertEquals(0.65f, committed.opacity, 0.001f)
    }

    @Test
    fun customColorSwatchesSaveSelectAndRemoveWorkAcrossDrawingStates() {
        val vm = CanvasViewModel()
        val initialCount = vm.uiState.value.savedSwatches.size
        assertTrue(initialCount >= 4)

        // Switch to Eraser first, then save a custom color swatch -> switches back to Pencil & selects color
        vm.setTool(com.example.ui.canvas.FloatingCanvasTool.ERASER)
        assertTrue(vm.uiState.value.isEraser)

        val customColor = 0xFF14B8A6L
        vm.saveCustomColor(customColor)
        assertEquals(initialCount + 1, vm.uiState.value.savedSwatches.size)
        assertTrue(customColor in vm.uiState.value.savedSwatches)
        assertEquals(customColor, vm.uiState.value.activeColorArgb)
        assertFalse(vm.uiState.value.isEraser)
        assertEquals(com.example.ui.canvas.FloatingCanvasTool.PENCIL, vm.uiState.value.activeTool)

        // Drawing with the saved custom swatch commits a path using that color
        vm.startPath(0.25f, 0.25f)
        vm.appendToPath(0.55f, 0.55f)
        vm.commitPath()
        assertEquals(customColor, vm.getPathsForFrame(0).single().colorArgb)

        // Saving the same color again does not create duplicate entries
        vm.saveCustomColor(customColor)
        assertEquals(initialCount + 1, vm.uiState.value.savedSwatches.size)

        // Removing the custom swatch updates savedSwatches and falls back to first remaining swatch
        vm.removeCustomColor(customColor)
        assertEquals(initialCount, vm.uiState.value.savedSwatches.size)
        assertFalse(customColor in vm.uiState.value.savedSwatches)
        assertEquals(vm.uiState.value.savedSwatches.first(), vm.uiState.value.activeColorArgb)
    }

    @Test
    fun canvasPlaybackStepPreviousAndNextFrameClampsAtBounds() {
        val vm = CanvasViewModel()
        vm.addFrame()
        vm.addFrame()
        assertEquals(3, vm.uiState.value.totalFrames)
        assertEquals(2, vm.uiState.value.currentFrameIndex)

        vm.previousFrame()
        assertEquals(1, vm.uiState.value.currentFrameIndex)
        vm.previousFrame()
        assertEquals(0, vm.uiState.value.currentFrameIndex)
        vm.previousFrame()
        assertEquals(0, vm.uiState.value.currentFrameIndex)

        vm.nextFrame()
        assertEquals(1, vm.uiState.value.currentFrameIndex)
        vm.nextFrame()
        assertEquals(2, vm.uiState.value.currentFrameIndex)
        vm.nextFrame()
        assertEquals(2, vm.uiState.value.currentFrameIndex)
    }
}
