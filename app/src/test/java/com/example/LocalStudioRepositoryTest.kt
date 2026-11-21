package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.StudioRepository
import com.example.model.*
import com.example.viewmodel.WorkspaceUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class LocalStudioRepositoryTest {
    private lateinit var context: Context
    @Before fun clearStorage() {
        context = RuntimeEnvironment.getApplication()
        File(context.filesDir, "studio-projects").deleteRecursively()
    }

    @Test fun completeProjectRoundTripSurvivesRepositoryRestart() = runBlocking {
        val image = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        val layer = StudioLayer("ink", "Full layer", LayerType.VECTOR, lockPosition = true,
            lockAlpha = true, lockPixels = true, clippingMask = true, opacity = .67f,
            blendMode = StudioBlendMode.MULTIPLY, colorTagArgb = 0xFF123456,
            parentGroupId = "group", keyframeTracks = LayerKeyframeTracks(setOf(0, 5), setOf(2), setOf(3)),
            offsetX = .2f, offsetY = .4f)
        val strokes = (0..220).map { n -> CanvasStroke("stroke$n", "ink", n % 16, true,
            colorArgb = 0xFF123456, baseWidth = 8f, opacity = .8f, feathering = .42f,
            blendMode = StudioBlendMode.SCREEN,
            points = (0..79).map { StrokePoint(it / 80f, .25f, .7f) }) }
        val grade = ColorGradingSettings(whites = .3f, blacks = -.2f, liftY = .5f, gammaY = .6f,
            gainY = .7f, curveMidLift = .15f, hslHueShift = 45f)
        val fx = listOf(FxEffectItem("fx", FxType.GLOW, enabled = false, intensity = .83f, radius = .26f))
        val anchors = listOf(TrackedAnchor("pin", "Pin", mapOf(3 to (.2f to .8f)), "ink"))
        val state = WorkspaceUiState(projectTitle = "مشروع محلي", layers = listOf(layer), selectedLayerId = "ink",
            strokes = strokes, grading = grade, fxStack = fx, anchors = anchors,
            importedImages = mapOf("ink" to image), videoFrames = mapOf(2 to image), currentFrame = 5,
            toolOptions = ToolOptions(strokeWidth = 17f), savedColorSwatches = listOf(0xFF123456))
        val id = StudioRepository(context).saveWorkspace(state)
        val fresh = StudioRepository(context)
        val restored = fresh.loadWorkspace(id)
        assertEquals(state.projectTitle, restored.projectTitle)
        assertEquals(listOf(layer), restored.layers)
        assertEquals(strokes, restored.strokes)
        assertEquals(grade, restored.grading)
        assertEquals(fx, restored.fxStack)
        assertEquals(anchors, restored.anchors)
        assertEquals(state.toolOptions, restored.toolOptions)
        assertEquals(state.savedColorSwatches, restored.savedColorSwatches)
        assertEquals(5, restored.currentFrame)
        assertEquals(Color.MAGENTA, restored.importedImages.getValue("ink").getPixel(1, 1))
        assertEquals(Color.MAGENTA, restored.videoFrames.getValue(2).getPixel(1, 1))
        assertEquals(id, fresh.observeProjects("local").first().single().id)
    }

    @Test fun overwriteDoesNotCreateDuplicateProject() = runBlocking {
        val repo = StudioRepository(context)
        val id = repo.saveWorkspace(WorkspaceUiState(projectTitle = "First"))
        val updated = repo.saveWorkspace(WorkspaceUiState(projectId = id, projectTitle = "Second"))
        assertEquals(id, updated)
        assertEquals("Second", repo.observeProjects("local").first().single().title)
        assertEquals("Second", StudioRepository(context).loadWorkspace(id).projectTitle)
    }

    @Test fun notesPersistAndDeletingProjectAlsoDeletesNotes() = runBlocking {
        val repo = StudioRepository(context)
        val id = repo.saveWorkspace(WorkspaceUiState())
        assertTrue(repo.addFrameComment(id, emptyList(), 7, "ملاحظة محلية").isSuccess)
        val notes = StudioRepository(context).observeFrameComments(id, "local").first()
        assertEquals("ملاحظة محلية", notes.single().body)
        assertEquals(7L, notes.single().frameNumber)
        assertTrue(repo.deleteProject(id).isSuccess)
        assertTrue(StudioRepository(context).observeProjects("local").first().isEmpty())
        assertTrue(StudioRepository(context).observeFrameComments(id, "local").first().isEmpty())
    }

    @Test fun invalidIdsAndInvalidNotesAreRejected() = runBlocking {
        val repo = StudioRepository(context)
        assertTrue(repo.deleteProject("../outside").isFailure)
        val id = repo.saveWorkspace(WorkspaceUiState())
        assertTrue(repo.addFrameComment(id, emptyList(), 1, " ").isFailure)
        assertTrue(repo.addFrameComment(id, emptyList(), 1, "x".repeat(281)).isFailure)
        assertTrue(repo.addFrameComment("missing", emptyList(), 1, "Note").isFailure)
    }

    @Test fun interruptedAtomicSaveRecoversPreviousProject() = runBlocking {
        val repo = StudioRepository(context)
        val id = repo.saveWorkspace(WorkspaceUiState(projectTitle = "Recover me"))
        val file = File(context.filesDir, "studio-projects/$id.json")
        assertTrue(file.renameTo(File(file.path + ".bak")))
        file.writeText("incomplete")
        val restarted = StudioRepository(context)
        assertEquals("Recover me", restarted.observeProjects("local").first().single().title)
        assertEquals("Recover me", restarted.loadWorkspace(id).projectTitle)
    }

    @Test fun unknownSchemaFailsWithoutOverwritingSavedData() = runBlocking {
        val repo = StudioRepository(context)
        val id = repo.saveWorkspace(WorkspaceUiState())
        val file = File(context.filesDir, "studio-projects/$id.json")
        file.writeText(file.readText().replace("\"schemaVersion\":1", "\"schemaVersion\":99"))
        val result = runCatching { repo.loadWorkspace(id) }
        assertTrue(result.isFailure)
        assertTrue(file.readText().contains("\"schemaVersion\":99"))
    }
}
