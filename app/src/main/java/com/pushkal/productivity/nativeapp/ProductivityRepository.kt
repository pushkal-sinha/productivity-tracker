package com.pushkal.productivity.nativeapp

import kotlinx.coroutines.flow.Flow

class ProductivityRepository(private val dao: ProductivityDao) {
    fun tasks(): Flow<List<TaskRecord>> = dao.observeTasks()
    fun downtime(): Flow<List<DowntimeRecord>> = dao.observeDowntime()
    fun events(): Flow<List<EventRecord>> = dao.observeEvents()

    suspend fun createTask(
        title: String, date: String, category: String = "Personal", startTime: String = "09:00",
        endTime: String = "10:00", occursOnHoliday: Boolean = false, notes: String = "", payloadJson: String = "{}"
    ): TaskRecord {
        require(title.isNotBlank()) { "Task title cannot be empty." }
        require(date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "Task date must use yyyy-MM-dd." }
        val task = TaskRecord(title=title.trim(), date=date, category=category.trim().ifEmpty { "Personal" },
            startTime=startTime, endTime=endTime, occursOnHoliday=occursOnHoliday, notes=notes, payloadJson=payloadJson)
        dao.insertTask(task)
        return task
    }

    suspend fun createDowntime(
        title: String, kind: String, date: String, startTime: String = "", endTime: String = "",
        notes: String = "", payloadJson: String = "{}"
    ): DowntimeRecord {
        require(title.isNotBlank()) { "Downtime title cannot be empty." }
        require(date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "Downtime date must use yyyy-MM-dd." }
        val item = DowntimeRecord(title=title.trim(), kind=kind.trim().ifEmpty { "other" }, date=date,
            startTime=startTime, endTime=endTime, notes=notes, payloadJson=payloadJson)
        dao.insertDowntime(item)
        return item
    }
}
