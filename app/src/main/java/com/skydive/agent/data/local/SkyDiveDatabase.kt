package com.skydive.agent.data.local

import androidx.room.Database
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["startedAtMs"]),
        Index(value = ["status"])
    ]
)
data class TaskRecordEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originalCommand: String,
    val status: String,
    val providerUsed: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val durationMs: Long,
    val summary: String,
    val stepCount: Int,
    val errorMessage: String?
)

@Entity(
    tableName = "task_steps",
    foreignKeys = [
        ForeignKey(
            entity = TaskRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class TaskStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val stepIndex: Int,
    val actionType: String,
    val explanation: String,
    val targetSummary: String,
    val succeeded: Boolean,
    val verified: Boolean,
    val timestampMs: Long
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeTasks(limit: Int): Flow<List<TaskRecordEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTask(taskId: String): TaskRecordEntity?

    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY stepIndex ASC, id ASC")
    suspend fun getStepsForTask(taskId: String): List<TaskStepEntity>

    @Query("SELECT * FROM tasks WHERE status = 'COMPLETED' ORDER BY startedAtMs DESC LIMIT :limit")
    suspend fun getRecentCompletedTasks(limit: Int): List<TaskRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: TaskStepEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<TaskStepEntity>)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAllTasks()

    @Transaction
    suspend fun upsertTaskWithSteps(task: TaskRecordEntity, steps: List<TaskStepEntity>) {
        upsertTask(task)
        if (steps.isNotEmpty()) {
            insertSteps(steps)
        }
    }
}

@Database(
    entities = [TaskRecordEntity::class, TaskStepEntity::class],
    version = 1,
    exportSchema = true
)
abstract class SkyDiveDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
}
