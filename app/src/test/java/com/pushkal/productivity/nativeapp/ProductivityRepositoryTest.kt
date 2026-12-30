package com.pushkal.productivity.nativeapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28])
class ProductivityRepositoryTest {
    private lateinit var db: ProductivityDatabase
    private lateinit var repository: ProductivityRepository

    @Before fun setUp() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        db=Room.inMemoryDatabaseBuilder(context,ProductivityDatabase::class.java).allowMainThreadQueries().build()
        repository=ProductivityRepository(db.productivityDao())
    }
    @After fun tearDown() { db.close() }

    @Test fun taskCreationPersistsFieldsAndUnknownLegacyPayload() = runBlocking {
        val created=repository.createTask("Gym","2026-12-31","Fitness","07:00","08:00",true,
            "Upper body", """{"customField":"preserve"}""")
        val stored=db.productivityDao().getTask(created.id)
        assertNotNull(stored); assertEquals("Gym",stored?.title); assertEquals("Fitness",stored?.category)
        assertEquals("07:00",stored?.startTime); assertEquals("08:00",stored?.endTime)
        assertEquals(true,stored?.occursOnHoliday); assertEquals("Upper body",stored?.notes)
        assertEquals("""{"customField":"preserve"}""",stored?.payloadJson)
    }
    @Test fun downtimeCreationPersistsTypeAndTimeRange() = runBlocking {
        val created=repository.createDowntime("Sleep","sleep","2026-12-31","23:00","07:00")
        val stored=db.productivityDao().getDowntime(created.id)
        assertNotNull(stored); assertEquals("sleep",stored?.kind)
        assertEquals("23:00",stored?.startTime); assertEquals("07:00",stored?.endTime)
    }
    @Test fun blankTaskTitleIsRejectedBeforeDatabaseWrite() {
        val error=runCatching { runBlocking { repository.createTask(" ","2026-12-31") } }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
    @Test fun malformedTaskDateIsRejectedBeforeDatabaseWrite() {
        val error=runCatching { runBlocking { repository.createTask("Gym","31-12-2026") } }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
    @Test fun demoSeederPopulatesAllMajorAreasOnlyOnce() = runBlocking {
        val seeder=DemoDataSeeder(db)
        assertTrue(seeder.seedIfEmpty())
        assertFalse(seeder.seedIfEmpty())
        val dao=db.productivityDao()
        assertTrue(dao.totalRecordCount() >= 20)
        assertEquals("true",dao.getSetting(DemoDataSeeder.SEED_KEY)?.value)
        assertTrue(dao.observeTasks().let { flow ->
            kotlinx.coroutines.flow.first(flow).any { it.notes.contains("Demo task") }
        })
        assertTrue(kotlinx.coroutines.flow.first(dao.observeDowntime()).any { it.notes.contains("Demo downtime") })
        assertTrue(kotlinx.coroutines.flow.first(dao.observeEvents()).any { it.title == "Personal milestone" })
        assertTrue(kotlinx.coroutines.flow.first(dao.observeHolidays()).any { it.title == "Sample day off" })
        assertTrue(kotlinx.coroutines.flow.first(dao.observeCategories()).size >= 8)
        assertTrue(kotlinx.coroutines.flow.first(dao.observeLibraryItems()).size >= 2)
        assertTrue(kotlinx.coroutines.flow.first(dao.observeHabits()).size >= 2)
        assertTrue(kotlinx.coroutines.flow.first(dao.observeNotificationRules()).isNotEmpty())
        assertTrue(kotlinx.coroutines.flow.first(dao.observeFocusSessions()).isNotEmpty())
    }

    @Test fun demoSeederDoesNotAddExamplesToAnExistingDatabase() = runBlocking {
        repository.createTask("My real task","2026-12-31")
        assertFalse(DemoDataSeeder(db).seedIfEmpty())
        assertEquals(1,db.productivityDao().totalRecordCount())
        assertNull(db.productivityDao().getSetting(DemoDataSeeder.SEED_KEY))
    }

}
