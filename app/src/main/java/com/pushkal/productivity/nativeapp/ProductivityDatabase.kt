package com.pushkal.productivity.nativeapp

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductivityDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTask(task: TaskRecord)
    @Update suspend fun updateTask(task: TaskRecord)
    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun getTask(id: String): TaskRecord?
    @Query("SELECT (SELECT COUNT(*) FROM tasks) + (SELECT COUNT(*) FROM downtime) + (SELECT COUNT(*) FROM events) + (SELECT COUNT(*) FROM holidays) + (SELECT COUNT(*) FROM categories) + (SELECT COUNT(*) FROM library_items) + (SELECT COUNT(*) FROM habits) + (SELECT COUNT(*) FROM app_settings) + (SELECT COUNT(*) FROM notification_rules) + (SELECT COUNT(*) FROM focus_sessions)") suspend fun totalRecordCount(): Int
    @Query("SELECT * FROM tasks ORDER BY date, startTime") fun observeTasks(): Flow<List<TaskRecord>>
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun deleteTask(id: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDowntime(item: DowntimeRecord)
    @Query("SELECT * FROM downtime WHERE id = :id") suspend fun getDowntime(id: String): DowntimeRecord?
    @Query("SELECT * FROM downtime ORDER BY date, startTime") fun observeDowntime(): Flow<List<DowntimeRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertEvent(item: EventRecord)
    @Query("SELECT * FROM events WHERE id = :id") suspend fun getEvent(id: String): EventRecord?
    @Query("SELECT * FROM events ORDER BY date") fun observeEvents(): Flow<List<EventRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHoliday(item: HolidayRecord)
    @Query("SELECT * FROM holidays ORDER BY date") fun observeHolidays(): Flow<List<HolidayRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertCategory(item: CategoryRecord)
    @Query("SELECT * FROM categories ORDER BY name") fun observeCategories(): Flow<List<CategoryRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertLibraryItem(item: LibraryRecord)
    @Query("SELECT * FROM library_items ORDER BY title") fun observeLibraryItems(): Flow<List<LibraryRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHabit(item: HabitRecord)
    @Query("SELECT * FROM habits ORDER BY title") fun observeHabits(): Flow<List<HabitRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSetting(setting: AppSettingRecord)
    @Query("SELECT * FROM app_settings WHERE `key` = :key") suspend fun getSetting(key: String): AppSettingRecord?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertNotificationRule(rule: NotificationRuleRecord)
    @Query("SELECT * FROM notification_rules") fun observeNotificationRules(): Flow<List<NotificationRuleRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertFocusSession(session: FocusSessionRecord)
    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC") fun observeFocusSessions(): Flow<List<FocusSessionRecord>>
}

@Database(
    entities = [TaskRecord::class, DowntimeRecord::class, EventRecord::class, HolidayRecord::class,
        CategoryRecord::class, LibraryRecord::class, HabitRecord::class, AppSettingRecord::class,
        NotificationRuleRecord::class, FocusSessionRecord::class],
    version = 1, exportSchema = true
)
abstract class ProductivityDatabase : RoomDatabase() {
    abstract fun productivityDao(): ProductivityDao
    companion object {
        @Volatile private var instance: ProductivityDatabase? = null
        fun get(context: Context): ProductivityDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ProductivityDatabase::class.java,
                "productivity_tracker.db").build().also { instance = it }
        }
    }
}
