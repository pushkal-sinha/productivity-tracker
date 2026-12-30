package com.pushkal.productivity.nativeapp

import androidx.room.withTransaction
import java.time.LocalDate

/**
 * Populates a brand-new install with realistic examples so every major area has something to show.
 * Never merges demo records into an existing database and never runs twice.
 */
class DemoDataSeeder(private val database: ProductivityDatabase) {
    suspend fun seedIfEmpty(): Boolean = database.withTransaction {
        val dao = database.productivityDao()
        if (dao.getSetting(SEED_KEY)?.value == "true" || dao.totalRecordCount() > 0) return@withTransaction false

        val today = LocalDate.now()
        fun day(offset: Long) = today.plusDays(offset).toString()

        listOf(
            CategoryRecord(name="Work", color="#5B8DEF", icon="work"),
            CategoryRecord(name="Fitness", color="#37A879", icon="fitness"),
            CategoryRecord(name="Learning", color="#9B7BEA", icon="book"),
            CategoryRecord(name="Personal", color="#E5A34B", icon="person"),
            CategoryRecord(name="Sleep", color="#6474B8", icon="moon", isDowntime=true),
            CategoryRecord(name="Travel", color="#38A6B5", icon="travel", isDowntime=true),
            CategoryRecord(name="Relax", color="#D77AA8", icon="spa", isDowntime=true),
            CategoryRecord(name="Entertainment", color="#D58B45", icon="movie", isDowntime=true)
        ).forEach { dao.insertCategory(it) }

        listOf(
            TaskRecord(title="Morning workout", date=day(0), startTime="07:00", endTime="07:45",
                category="Fitness", priority="high", notes="Demo task · strength training"),
            TaskRecord(title="Review project priorities", date=day(0), startTime="09:30", endTime="10:00",
                category="Work", priority="high", notes="Demo task · plan the day"),
            TaskRecord(title="Read 20 pages", date=day(0), startTime="20:30", endTime="21:00",
                category="Learning", notes="Demo task · daily reading"),
            TaskRecord(title="Plan weekend trip", date=day(1), startTime="11:00", endTime="11:30",
                category="Personal", notes="Demo task · shortlist places")
        ).forEach { dao.insertTask(it) }

        listOf(
            DowntimeRecord(title="Sleep", kind="sleep", date=day(0), startTime="23:00", endTime="07:00",
                notes="Demo downtime"),
            DowntimeRecord(title="Reading break", kind="book", date=day(0), startTime="13:00", endTime="13:30",
                notes="Demo downtime"),
            DowntimeRecord(title="Walk outdoors", kind="nature", date=day(1), startTime="18:00", endTime="18:30",
                notes="Demo downtime")
        ).forEach { dao.insertDowntime(it) }

        dao.insertEvent(EventRecord(title="Personal milestone", eventType="personal", date=day(5),
            reminderTime="09:00", payloadJson="""{"demo":true}"""))
        dao.insertHoliday(HolidayRecord(date=day(2), title="Sample day off", region="Demo",
            isMarkedByUser=true, payloadJson="""{"demo":true}"""))

        dao.insertHabit(HabitRecord(title="Daily reading",
            scheduleJson="""{"frequency":"daily","target":20,"unit":"pages"}""",
            historyJson="""{"demo":true}""", payloadJson="""{"demo":true}"""))
        dao.insertHabit(HabitRecord(title="Workout",
            scheduleJson="""{"frequency":"weekly","days":["MON","WED","FRI"]}""",
            historyJson="""{"demo":true}""", payloadJson="""{"demo":true}"""))

        dao.insertLibraryItem(LibraryRecord(title="Project Hail Mary", itemType="book",
            genre="Science fiction", notes="Demo library item"))
        dao.insertLibraryItem(LibraryRecord(title="Planet Earth", itemType="movie",
            genre="Documentary", notes="Demo library item"))

        dao.putSetting(AppSettingRecord("appearance_mode", "system"))
        dao.putSetting(AppSettingRecord("app_theme", "forest"))
        dao.insertNotificationRule(NotificationRuleRecord(ruleType="task_reminder",
            configurationJson="""{"minutesBefore":10,"demo":true}"""))
        dao.insertFocusSession(FocusSessionRecord(startedAt=today.atTime(9, 0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            durationMinutes=25, completed=true))

        dao.putSetting(AppSettingRecord(SEED_KEY, "true"))
        true
    }

    companion object { const val SEED_KEY = "demo_data_seeded" }
}
