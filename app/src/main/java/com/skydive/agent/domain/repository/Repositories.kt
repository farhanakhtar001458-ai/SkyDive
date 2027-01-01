package com.skydive.agent.domain.repository

import com.skydive.agent.domain.model.StepLogEntry
import com.skydive.agent.domain.model.TaskRecord
import com.skydive.agent.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow

enum class SecretKey(val storageName: String) {
    GEMINI_API_KEY("gemini_api_key"),
    OPENAI_API_KEY("openai_api_key"),
    WHISPER_API_KEY("whisper_api_key")
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun getSnapshot(): UserSettings
    suspend fun update(transform: (UserSettings) -> UserSettings)
    suspend fun resetAll()
}

interface SecretStore {
    val configuredKeys: Flow<Set<SecretKey>>
    suspend fun saveSecret(key: SecretKey, value: String)
    suspend fun getSecret(key: SecretKey): String?
    suspend fun deleteSecret(key: SecretKey)
    suspend fun clearAllSecrets()
}

interface TaskHistoryRepository {
    fun observeTasks(limit: Int = 100): Flow<List<TaskRecord>>
    fun observeRecentTasks(limit: Int = 5): Flow<List<TaskRecord>>
    suspend fun getTaskWithSteps(taskId: String): TaskRecord?
    suspend fun upsertTask(record: TaskRecord)
    suspend fun addStep(taskId: String, step: StepLogEntry)
    suspend fun deleteTask(taskId: String)
    suspend fun clearAll()
    suspend fun getMemorySummary(maxItems: Int = 5): String
}
