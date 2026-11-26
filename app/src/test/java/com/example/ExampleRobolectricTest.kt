package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.ScanStatus
import com.example.core.model.TargetType
import com.example.data.local.AppDatabase
import com.example.data.local.ScanFindingEntity
import com.example.data.local.ScanTaskEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name is Schsint`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Schsint", appName)
    }

    @Test
    fun `room persists and deletes scan report`() = runTest {
        val dao = db.schsintDao()
        val scanId = "scan-001"
        val task = ScanTaskEntity(
            scanId = scanId,
            target = "octocat",
            targetType = TargetType.USERNAME.name,
            status = ScanStatus.COMPLETED.name,
            startedAtEpochMs = 1000L,
            completedAtEpochMs = 2000L,
            durationMs = 1000L,
            totalSourcesChecked = 10,
            matchesFound = 1,
            duplicateCount = 0,
            failedModulesCount = 0,
            reportVersion = "v1.0",
            cacheUsed = false
        )
        val finding = ScanFindingEntity(
            scanId = scanId,
            findingId = "f-1",
            sourceName = "GitHub",
            category = "Coding",
            url = "https://github.com/octocat",
            moduleId = "whatsmyname",
            moduleName = "WhatsMyName Engine",
            status = "FOUND",
            retrievedAtEpochMs = 1500L,
            latencyMs = 120L,
            confidenceLevel = "HIGH",
            confidenceNote = "Matched",
            summary = "Public profile",
            httpStatus = 200
        )

        dao.saveFullScanReport(task, listOf(finding), emptyList(), emptyList())

        val loaded = dao.getScanTask(scanId)
        assertNotNull(loaded)
        assertEquals("octocat", loaded?.target)
        assertEquals(1, dao.getFindingsForScan(scanId).size)

        dao.updateReportVersion(scanId, "v1.1")
        assertEquals("v1.1", dao.getScanTask(scanId)?.reportVersion)

        dao.deleteScanById(scanId)
        assertNull(dao.getScanTask(scanId))
        assertEquals(0, dao.getFindingsForScan(scanId).size)
    }
}
