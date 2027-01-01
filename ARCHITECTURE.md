# SkyDive Android — System Architecture

## 1. Architecture Pattern

SkyDive uses **MVVM + Clean Architecture** inside a single cohesive `:app` Gradle module with strict package-level boundaries so core domain, AI, safety, and orchestration logic remain testable on the JVM without requiring a physical Android device.

```text
com.skydive.agent/
├── SkyDiveApplication.kt          # Hilt application entry, notification channels
├── MainActivity.kt                # Edge-to-edge single-Activity Compose host, MediaProjection result bridge
├── domain/                        # Pure Kotlin models, action schemas, repository & engine interfaces
│   ├── model/                     # AgentAction, AgentState, ScreenSnapshot, TaskRecord, UserSettings, VoiceState
│   ├── repository/                # SettingsRepository, SecretStore, TaskHistoryRepository
│   └── service/                   # LlmProvider, ScreenController, ScreenCaptureProvider, VoiceEngines, WakeWordDetector
├── data/                          # Concrete storage & network implementations
│   ├── local/                     # Room database, DAOs, entities, DataStore preferences
│   ├── security/                  # Android Keystore AES-256-GCM vault, SensitiveContentRedactor, SafeLog
│   ├── remote/                    # GeminiLlmProvider, OpenAiCompatibleLlmProvider, WhisperTranscriptionClient
│   └── repository/                # SettingsRepositoryImpl, TaskHistoryRepositoryImpl, LocalBasicCommandProvider
├── platform/                      # Android OS integrations (require explicit user authorization)
│   ├── accessibility/             # SkyDiveAccessibilityService, AccessibilityNodeExtractor, AccessibilityScreenController
│   ├── capture/                   # MediaProjectionSessionManager, ScreenCaptureForegroundService
│   ├── launcher/                  # AppLauncher (installed apps + settings intents + multilingual aliases)
│   └── voice/                     # AndroidSpeechRecognizerEngine, AndroidTtsEngine, AudioRecorderHelper
├── agent/                         # Autonomous execution engine (pure Kotlin, deterministic safeguards)
│   ├── AgentOrchestrator.kt       # Full execution pipeline, pause/resume/cancel, confirmation gate
│   ├── AgentPromptBuilder.kt      # System prompt & compact UI tree formatting
│   ├── SafetyPolicyEngine.kt      # Deterministic confirmation gate & restricted-app guard
│   ├── ActionLoopGuard.kt         # Detects repeated failed actions & stagnant screen hashes
│   └── AgentSessionForegroundService.kt # Active-task notification indicator with instant Stop action
├── ui/
│   ├── theme/                     # Color, Type, GlassTokens, SkyDiveTheme
│   ├── components/                # 11 reusable glassmorphism Compose components + SkyDiveLogo
│   ├── navigation/                # Bottom nav routes, NavHost, adaptive layout scaffold
│   ├── state/                     # Immutable UI states & ViewModels (Home, LiveAgent, History, Settings)
│   └── screens/                   # HomeScreen, LiveAgentScreen, TaskHistoryScreen, SettingsScreen, OnboardingSheet
└── di/                            # Hilt modules (AppModule, DatabaseModule, NetworkModule, AgentModule)
```

## 2. Agent Execution Pipeline

```mermaid
flowchart TD
    A["User Voice or Text Input"] --> B["Speech-to-Text (SpeechRecognizer / Whisper)"]
    B --> C["AgentOrchestrator (Session Lock + Timeout + Step Budget)"]
    C --> D["ScreenContextEngine (Accessibility Tree + Optional In-Memory Capture)"]
    D --> E["SensitiveContentRedactor (Mask Passwords, OTPs, Cards, Keys)"]
    E --> F["LlmProvider (Gemini / OpenAI-Compatible / Local Basic)"]
    F --> G["Structured AgentAction Tool Call"]
    G --> H["ActionLoopGuard (Prevent Blind Repeats)"]
    H --> I["SafetyPolicyEngine + Permission Validation"]
    I -->|Sensitive Action| J["ASK_CONFIRMATION Dialog (CompletableDeferred)"]
    J -->|Approved| K["Android UI Automation (Accessibility / AppLauncher)"]
    J -->|Denied / Timeout| L["Abort or Re-plan Safely"]
    I -->|Safe Action| K
    K --> M["WAIT_FOR_UI & Post-Action Screen State Observation"]
    M --> N["Verification (Screen Hash Diff & Node Check)"]
    N -->|Goal Incomplete & Within Limits| D
    N -->|REPORT_RESULT or Limit Reached| O["Persist Summary to Room + Voice Response (TTS)"]
```

## 3. Concurrency & State Management

- **Coroutines & Flow**: Single source of truth via immutable `StateFlow` snapshots emitted by `AgentOrchestrator`, `VoiceSessionController`, `SkyDiveAccessibilityService` companion hub (`AccessibilityServiceBridge`), and `MediaProjectionSessionManager`.
- **Cancellation**: Every run executes in a dedicated cancellable `SupervisorJob`-backed child job. Pressing **Stop** (in UI or notification action) cancels the job, stops TTS, aborts active `CompletableDeferred` confirmation with `false`, releases capture buffers, and records status `STOPPED`.
- **Pause/Resume**: Managed cleanly with a suspendable pause gate (`MutableStateFlow<Boolean>` + `first { !it }`) between steps so the app never busy-waits or leaks threads.
- **No Hidden Chain-of-Thought**: `AgentAction` explanations displayed in the UI are short user-facing action summaries generated as tool arguments (`reason` / `explanation`), never raw internal reasoning dumps.

## 4. Accessibility & Screen Capture Boundaries

1. **Semantics First**: `AccessibilityNodeExtractor` traverses `rootInActiveWindow`, trims invisible/offscreen clutter, assigns deterministic integer node IDs `[0..N]`, masks `isPassword` fields, caps node count (`160`) and depth (`32`), and computes a stable SHA-256 `screenHash` for action verification.
2. **Optional Visual Context**: Off by default. Only when the user toggles **Share Screen Visuals** and explicitly completes the Android `MediaProjection` system consent dialog does `ScreenCaptureForegroundService` capture a single downscaled JPEG frame (max 1024px) strictly in RAM. Frames are discarded immediately after the LLM request and never saved to disk.
3. **Android Security Compliance**: No overlay hijacking, no automated password/OTP typing, no payment confirmation bypass, no background hotword recording, no `BOOT_COMPLETED` foreground service starts.

## 5. Glassmorphism Rendering Performance Strategy

- Only the root **ambient light layer** applies `RenderEffect.createBlurEffect` on Android 12+ (API 31+), cached behind UI layers so scrolling cards and frequent orb animations never trigger expensive per-card backdrop blur passes.
- Individual glass cards, buttons, inputs, sheets, and dialogs use translucent layered `Brush` gradients, crisp low-opacity specular borders, subtle dark depth fills, and GPU-friendly `drawBehind`/`Canvas` effects targeting smooth 60 FPS on mid-range hardware.
- On API 26–30, the ambient layer renders smoothly with multi-stop soft radial gradients and no blur effect fallback crashes.
