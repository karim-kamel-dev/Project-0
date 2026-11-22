package com.example

import android.graphics.Bitmap
import android.net.Uri
import com.example.data.StudioRepository
import com.example.engine.SceneLimits
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.WorkspaceUiState
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class MediaSafetyTest {
    @Before fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun teardown() { Dispatchers.resetMain() }

    @Test fun rejectedImportAndDuplicateLeaveThePreviousSceneIntact() {
        val bitmap = Bitmap.createBitmap(2000, 2000, Bitmap.Config.ARGB_8888)
        val vm = StudioViewModel(null, "local")
        vm.acceptVideoFrames((0..8).associateWith { bitmap })
        assertTrue(vm.workspace.value.videoFrames.isEmpty())
        vm.acceptVideoFrames((0..7).associateWith { bitmap })
        val accepted = vm.workspace.value
        assertEquals(8, accepted.videoFrames.size)
        vm.duplicateCurrentFrame()
        assertEquals(accepted.frameCount, vm.workspace.value.frameCount)
        assertEquals(accepted.videoFrames, vm.workspace.value.videoFrames)
        vm.acceptImage(accepted.selectedLayerId, bitmap)
        assertTrue(vm.workspace.value.importedImages.isEmpty())
        assertEquals(accepted.videoFrames, vm.workspace.value.videoFrames)
        assertTrue(vm.workspace.value.statusBanner!!.contains("32 megapixels"))
        bitmap.recycle()
    }

    @Test fun acceptedBoundaryReopensAndRejectedSavesCannotReplaceIt() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val repo = StudioRepository(context)
        val bitmap = Bitmap.createBitmap(2000, 2000, Bitmap.Config.ARGB_8888)
        val accepted = WorkspaceUiState(documentRevision = 1, videoFrames = (0..7).associateWith { bitmap })
        assertNull(SceneLimits.error(accepted))
        val id = repo.saveWorkspace(accepted)
        val original = File(context.filesDir, "studio-projects/$id.json").readText()
        val over = accepted.copy(projectId = id, videoFrames = (0..8).associateWith { bitmap })
        assertTrue(runCatching { repo.saveWorkspace(over) }.isFailure)
        assertTrue(runCatching { repo.saveRecovery(over) }.isFailure)
        assertTrue(runCatching { repo.writeBackup(context, over) }.isFailure)
        assertEquals(original, File(context.filesDir, "studio-projects/$id.json").readText())
        assertEquals(8, StudioRepository(context).loadWorkspace(id).videoFrames.size)
        repo.saveRecovery(accepted)
        assertEquals(8, StudioRepository(context).loadRecovery(accepted.documentKey).videoFrames.size)
        val backup = repo.writeBackup(context, accepted.copy(projectId = id))
        val restored = StudioRepository(context).readBackup(context, Uri.fromFile(backup))
        assertEquals(8, restored.videoFrames.size)
        assertNotEquals(id, restored.projectId)
        backup.delete(); bitmap.recycle(); Unit
    }

    @Test fun legacyOverBudgetBackupIsRejectedBeforeOverwritingAnyProject() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val repo = StudioRepository(context)
        val bitmap = Bitmap.createBitmap(2000, 2000, Bitmap.Config.ARGB_8888)
        val id = repo.saveWorkspace(WorkspaceUiState(videoFrames = (0..7).associateWith { bitmap }))
        val file = File(context.filesDir, "studio-projects/$id.json")
        val original = file.readText()
        val root = JsonParser.parseString(original).asJsonObject
        val frames = root["workspace"].asJsonObject["videoFrames"].asJsonObject
        frames.add("8", frames["0"].deepCopy())
        val bad = File(context.cacheDir, "legacy-over-budget.kkstudio")
        ZipOutputStream(bad.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("project.json")); zip.write(root.toString().toByteArray()); zip.closeEntry()
        }
        assertTrue(runCatching { StudioRepository(context).readBackup(context, Uri.fromFile(bad)) }.isFailure)
        assertEquals(original, file.readText())
        bad.delete(); bitmap.recycle(); Unit
    }

    @Test fun singleImageLimitIsEnforcedAtEditAndSaveBoundaries() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val bitmap = Bitmap.createBitmap(3000, 3000, Bitmap.Config.ARGB_8888)
        val vm = StudioViewModel(null, "local")
        vm.acceptImage(vm.workspace.value.selectedLayerId, bitmap)
        assertTrue(vm.workspace.value.importedImages.isEmpty())
        val invalid = WorkspaceUiState(importedImages = mapOf("layer_ink" to bitmap))
        assertTrue(runCatching { StudioRepository(context).saveWorkspace(invalid) }.isFailure)
        bitmap.recycle(); Unit
    }
}
