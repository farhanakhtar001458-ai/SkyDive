package com.skydive.agent.di

import android.content.Context
import androidx.room.Room
import com.skydive.agent.data.local.SkyDiveDatabase
import com.skydive.agent.data.local.TaskDao
import com.skydive.agent.data.remote.GeminiLlmProvider
import com.skydive.agent.data.remote.OpenAiCompatibleLlmProvider
import com.skydive.agent.data.repository.LocalBasicCommandProvider
import com.skydive.agent.data.repository.SecretStoreImpl
import com.skydive.agent.data.repository.SettingsRepositoryImpl
import com.skydive.agent.data.repository.TaskHistoryRepositoryImpl
import com.skydive.agent.domain.repository.SecretStore
import com.skydive.agent.domain.repository.SettingsRepository
import com.skydive.agent.domain.repository.TaskHistoryRepository
import com.skydive.agent.domain.service.AppLauncherService
import com.skydive.agent.domain.service.LlmProvider
import com.skydive.agent.domain.service.NetworkStatusProvider
import com.skydive.agent.domain.service.ScreenCaptureProvider
import com.skydive.agent.domain.service.ScreenController
import com.skydive.agent.domain.service.SpeechRecognizerEngine
import com.skydive.agent.domain.service.TextToSpeechEngine
import com.skydive.agent.domain.service.WakeWordDetector
import com.skydive.agent.platform.AndroidNetworkStatusProvider
import com.skydive.agent.platform.accessibility.AccessibilityScreenController
import com.skydive.agent.platform.capture.MediaProjectionSessionManager
import com.skydive.agent.platform.launcher.AppLauncher
import com.skydive.agent.platform.voice.AndroidSpeechRecognizerEngine
import com.skydive.agent.platform.voice.AndroidTtsEngine
import com.skydive.agent.platform.voice.NoOpWakeWordDetector
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object DatabaseAndNetworkModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SkyDiveDatabase =
        Room.databaseBuilder(context, SkyDiveDatabase::class.java, "skydive_tasks.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideTaskDao(database: SkyDiveDatabase): TaskDao = database.taskDao()

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindSecretStore(impl: SecretStoreImpl): SecretStore

    @Binds
    @Singleton
    abstract fun bindTaskHistoryRepository(impl: TaskHistoryRepositoryImpl): TaskHistoryRepository

    @Binds
    @Singleton
    abstract fun bindScreenController(impl: AccessibilityScreenController): ScreenController

    @Binds
    @Singleton
    abstract fun bindScreenCaptureProvider(impl: MediaProjectionSessionManager): ScreenCaptureProvider

    @Binds
    @Singleton
    abstract fun bindAppLauncher(impl: AppLauncher): AppLauncherService

    @Binds
    @Singleton
    abstract fun bindSpeechRecognizer(impl: AndroidSpeechRecognizerEngine): SpeechRecognizerEngine

    @Binds
    @Singleton
    abstract fun bindTts(impl: AndroidTtsEngine): TextToSpeechEngine

    @Binds
    @Singleton
    abstract fun bindWakeWord(impl: NoOpWakeWordDetector): WakeWordDetector

    @Binds
    @Singleton
    abstract fun bindNetworkStatus(impl: AndroidNetworkStatusProvider): NetworkStatusProvider

    @Binds
    @Named("gemini")
    @Singleton
    abstract fun bindGeminiProvider(impl: GeminiLlmProvider): LlmProvider

    @Binds
    @Named("openai")
    @Singleton
    abstract fun bindOpenAiProvider(impl: OpenAiCompatibleLlmProvider): LlmProvider

    @Binds
    @Named("local")
    @Singleton
    abstract fun bindLocalProvider(impl: LocalBasicCommandProvider): LlmProvider
}
