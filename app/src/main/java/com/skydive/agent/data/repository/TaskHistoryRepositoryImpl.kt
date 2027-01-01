package com.skydive.agent.data.repository

import com.skydive.agent.data.local.TaskDao
import com.skydive.agent.data.local.TaskRecordEntity
import com.skydive.agent.data.local.TaskStepEntity
import com.skydive.agent.data.security.SensitiveContentRedactor
import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.StepLogEntry
import com.skydive.agent.domain.model.TaskRecord
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.repository.TaskHistoryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class TaskHistoryRepositoryImpl @Inject constructor(
    private val taskDao: TaskDao
) : TaskHistoryRepository {

    override fun observeTasks(limit: Int): Flow<List<TaskRecord>> =
        taskDao.observeTasks(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeRecentTasks(limit: Int): Flow<List<TaskRecord>> =
        taskDao.observeTasks(limit).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getTaskWithSteps(taskId: String): TaskRecord? {
        val task = taskDao.getTask(taskId) ?: return null
        val steps = taskDao.getStepsForTask(taskId).map { it.toDomain() }
        return task.toDomain(steps)
    }

    override suspend fun upsertTask(record: TaskRecord) {
        val safeEntity = TaskRecordEntity(
            id = record.id,
            title = SensitiveContentRedactor.redact(record.title),
            originalCommand = SensitiveContentRedactor.redact(record.originalCommand),
            status = record.status.name,
            providerUsed = record.providerUsed,
            startedAtMs = record.startedAtMs,
            endedAtMs = record.endedAtMs,
            durationMs = record.durationMs,
            summary = SensitiveContentRedactor.redact(record.summary),
            stepCount = record.stepCount,
            errorMessage = record.errorMessage?.let { SensitiveContentRedactor.redact(it) }
        )
        taskDao.upsertTask(safeEntity)
    }

    override suspend fun addStep(taskId: String, step: StepLogEntry) {
        taskDao.insertStep(
            TaskStepEntity(
                taskId = taskId,
                stepIndex = step.stepIndex,
                actionType = step.actionType.name,
                explanation = SensitiveContentRedactor.redact(step.explanation),
                targetSummary = SensitiveContentRedactor.redact(step.targetSummary),
                succeeded = step.succeeded,
                verified = step.verified,
                timestampMs = step.timestampMs
            )
        )
    }

    override suspend fun deleteTask(taskId: String) {
        taskDao.deleteTask(taskId)
    }

    override suspend fun clearAll() {
        taskDao.clearAllTasks()
    }

    override suspend fun getMemorySummary(maxItems: Int): String {
        val completed = taskDao.getRecentCompletedTasks(maxItems)
        if (completed.isEmpty()) return ""
        return completed.joinToString(separator = "\n") { item ->
            "- ${item.title}: ${item.summary.take(120)}"
        }
    }

    private fun TaskRecordEntity.toDomain(steps: List<StepLogEntry> = emptyList()): TaskRecord =
        TaskRecord(
            id = id,
            title = title,
            originalCommand = originalCommand,
            status = TaskStatus.entries.firstOrNull { it.name == status } ?: TaskStatus.FAILED,
            providerUsed = providerUsed,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = durationMs,
            summary = summary,
            stepCount = stepCount,
            errorMessage = errorMessage,
            steps = steps
        )

    private fun TaskStepEntity.toDomain(): StepLogEntry =
        StepLogEntry(
            stepIndex = stepIndex,
            actionType = ActionType.entries.firstOrNull { it.name == actionType } ?: ActionType.REPORT_RESULT,
            explanation = explanation,
            targetSummary = targetSummary,
            succeeded = succeeded,
            verified = verified,
            timestampMs = timestampMs
        )
}
