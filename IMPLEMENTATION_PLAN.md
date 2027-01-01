# SkyDive Android — Implementation Plan (Phase 0)

## 1. Environment & Toolchain Audit (Verified)

Audited on `2027-01-01` prior to creating any project source code:

| Component | Audit Result | Notes |
| --- | --- | --- |
| Workspace | `/home/antigravity` (empty) | Clean directory; creating project at `/home/antigravity/SkyDive` |
| OS / Hardware | Linux x86_64, 4 CPU cores, 15 GiB RAM, 8 GiB swap, 85 GB free disk | Sufficient for Gradle + Kotlin/Compose/KSP builds |
| Java | OpenJDK `21.0.13.0.3` (`/usr/lib/jvm/java-21-openjdk-amd64`) | Compatible with AGP 8.9+ and Gradle 8.11.1 |
| System Gradle | Gradle `8.8` (`/usr/share/gradle/bin/gradle`) | Will generate project Gradle Wrapper pinned to `8.11.1` |
| Android SDK | `/opt/android-sdk` | Platforms `android-34`, `android-35`, `android-36` (Android 16) installed |
| Build-Tools | `33.0.2`, `34.0.0`, `35.0.0`, **`36.0.0` (installed during Phase 0)** | Aligned with `compileSdk = 36` / `targetSdk = 36` |
| Platform-Tools | `37.0.1` (`adb` available) | No physical device or Android emulator attached in this sandbox |
| Repository Access | `dl.google.com` HTTP 200; `plugins.gradle.org` HTTP 200; `repo.maven.apache.org` HTTP 429 (shared-IP rate limit) | Project keeps standard `google()` + `mavenCentral()`; local build VM uses `~/.gradle/init.d/` mirror fallback |

### Known Environment Constraint

- No physical Android device or KVM emulator is attached (`adb devices` is empty).
- Therefore, **automated JVM unit tests**, **Kotlin/AGP compilation**, **Android Lint**, **R8/ProGuard verification**, **APK build**, and **APK manifest/signature inspection (`aapt2`/`apksigner`)** will be executed and verified here.
- **On-device runtime interactions** (live `AccessibilityService` binding, real microphone capture via `SpeechRecognizer`, `MediaProjection` system consent sheet, 60 FPS GPU frame timings on mid-range hardware) will be honestly marked as *Unverified on physical device* in `TEST_REPORT.md` and `DEVELOPMENT_STATUS.md`, with exact manual verification checklists provided.

## 2. Target Technology Stack (Verified Artifacts)

| Layer | Choice | Version |
| --- | --- | --- |
| Build | AGP / Gradle Wrapper | `8.9.3` / `8.11.1` |
| Language | Kotlin / KSP | `2.1.21` / `2.1.21-2.0.2` |
| Android SDK | `minSdk` / `compileSdk` / `targetSdk` | `26` / `36` (Android 16) / `36` |
| UI | Jetpack Compose BOM / Material 3 / Navigation Compose | `2025.05.00` / BOM-managed / `2.9.0` |
| Icons | `material-icons-extended` | `1.7.8` |
| Lifecycle / Activity | `lifecycle-*` / `activity-compose` / `core-ktx` | `2.9.0` / `1.10.1` / `1.16.0` |
| Splash Screen | `core-splashscreen` | `1.0.1` |
| DI | Hilt / Hilt Navigation Compose | `2.56.2` / `1.2.0` |
| Persistence | Room (`room-runtime`, `room-ktx`, `room-compiler`) / DataStore Preferences | `2.7.1` / `1.1.7` |
| Concurrency / JSON | Coroutines / Kotlinx Serialization JSON | `1.10.2` / `1.8.1` |
| Networking | OkHttp | `4.12.0` |
| Security | Android Keystore AES-256-GCM (zero deprecated `EncryptedSharedPreferences`) | Platform API 26+ |
| Testing | JUnit 4 / Coroutines Test / MockK / Turbine / MockWebServer | `4.13.2` / `1.10.2` / `1.14.2` / `1.2.0` / `4.12.0` |

## 3. Workstream Assignments (9 Specialized Roles)

| # | Role | Primary Responsibilities | Key Deliverables |
| --- | --- | --- | --- |
| 1 | Product Architect | Clean Architecture + MVVM design, package boundaries, state machines, phase governance | `ARCHITECTURE.md`, `IMPLEMENTATION_PLAN.md`, domain contracts |
| 2 | Android Engineer | Gradle Version Catalog, Hilt DI, Room DB, DataStore, Android 16 manifest/adaptive UI | Project scaffold, repositories, ViewModels, Navigation |
| 3 | AI Engineer | Multi-provider LLM engine (Gemini REST function calling, OpenAI-compatible tools, local basic fallback), structured planner, error handling | `GeminiLlmProvider`, `OpenAiCompatibleLlmProvider`, `LocalBasicCommandProvider`, `AgentPromptBuilder` |
| 4 | Computer Use Engineer | `AccessibilityService`, node tree serialization, gesture dispatch, intent launching, `MediaProjection` capture service | `SkyDiveAccessibilityService`, `AccessibilityNodeExtractor`, `AppLauncher`, `ScreenCaptureService` |
| 5 | Voice Engineer | `SpeechRecognizer` (en-IN / hi-IN / en-US / Hinglish), `TextToSpeech`, barge-in interruption, optional Whisper REST STT, wake-word interface | `AndroidSpeechRecognizerEngine`, `AndroidTtsEngine`, `WhisperTranscriptionClient`, `VoiceSessionController` |
| 6 | UI/UX Designer | Apple-inspired dark glassmorphism design system (`#080B13`), performance-safe blur strategy, 11 reusable components, 4 screens | `ui/theme/*`, `ui/components/*`, `ui/screens/*` |
| 7 | Security Engineer | Android Keystore AES-256-GCM API key vault, sensitive content redaction, deterministic safety policy & confirmation gate, HTTPS network config | `KeystoreCryptoManager`, `SensitiveContentRedactor`, `SafetyPolicyEngine`, `SECURITY.md` |
| 8 | QA Engineer | Unit tests (agent engine, loop guard, safety policy, redaction, JSON/API MockWebServer, ViewModels), Lint, manifest checks | `app/src/test/**`, `TEST_REPORT.md` |
| 9 | DevOps Engineer | Gradle Wrapper, R8/ProGuard rules, debug/release APK build, `BUILD_INSTRUCTIONS.md`, CI workflow | `.github/workflows/android-ci.yml`, verified APK, `BUILD_INSTRUCTIONS.md` |

## 4. Phased Delivery Schedule

- **PHASE 0**: Repository audit, toolchain verification, dependency matrix check, architecture & plan docs.
- **PHASE 1**: Project scaffolding (`settings.gradle.kts`, version catalog, Gradle wrapper, manifest, Hilt application, Room database, DataStore, domain models & interfaces).
- **PHASE 2**: Glassmorphism design system, reusable component library (all 11 components), adaptive navigation shell, Home / Live Agent / Task History / Settings screens, permission disclosure modal.
- **PHASE 3**: Voice engine (`SpeechRecognizer` with RMS metering & Hindi/English/Hinglish locales, `TextToSpeech` with barge-in, optional Whisper REST transcription client, `WakeWordDetector` extension interface, session controller).
- **PHASE 4**: AI reasoning & structured tool calling (Gemini `generateContent` with `functionDeclarations` & multi-turn `functionResponse`, OpenAI-compatible `tools`/`tool_calls`, local basic command fallback clearly labeled, retry/error classification).
- **PHASE 5**: Accessibility-based computer use (`SkyDiveAccessibilityService`, node lookup & clicking, gesture fallback, scrolling, text entry, global nav actions, `AppLauncher` with `<queries>` & settings intents, `WAIT_FOR_UI` event waiting).
- **PHASE 6**: Screen understanding engine (compact accessibility tree builder, off-screen pruning, element indexing, screen hash diffing, optional `MediaProjection` consent-based foreground capture service with strictly in-memory JPEG encoding & `FLAG_SECURE`/lock-stop handling).
- **PHASE 7**: Multi-step agent orchestrator (full pipeline: Input -> STT -> Intent -> Planner -> Safety/Permission Validation -> Action -> Observation -> Verification -> Voice Response, loop/repeat-action guard, step/timeout/retry caps, `CompletableDeferred` confirmation gate, pause/resume/stop cancellation, Room persistence).
- **PHASE 8**: Privacy & security hardening (Keystore AES-256-GCM vault, backup exclusion rules, network security config enforcing HTTPS, `SensitiveContentRedactor`, active-session foreground indicator notification with Stop action, data deletion & memory controls).
- **PHASE 9**: Performance optimization & Android 16 readiness (selective background-only blur API 31+, `@Immutable` Compose UI states, `LazyColumn` keys, edge-to-edge + predictive back + large-screen adaptive layouts, coroutine lifecycle scoping, bitmap recycle & resource release verification).
- **PHASE 10**: Complete QA, automated unit tests (JUnit/MockK/Turbine/MockWebServer), Android Lint, debug APK build & inspection, release build/ProGuard check, CI workflow, final docs & honest `TEST_REPORT.md`.

## 5. Android 16 (API 36) Compliance Checklist

- `compileSdk = 36`, `targetSdk = 36`, `build-tools = 36.0.0`.
- Edge-to-edge layout via `enableEdgeToEdge()` and proper `WindowInsets` padding.
- Predictive back support via `android:enableOnBackInvokedCallback="true"`.
- Adaptive orientation/resizability (no hardcoded `screenOrientation="portrait"`).
- `MediaProjection` complies with API 34–36 single-use token consent, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `foregroundServiceType="mediaProjection"`, `MediaProjection.Callback.onStop()`, and never starts from `BOOT_COMPLETED`.
- Explicit disclosure before navigating to Android Accessibility settings; no silent automation or authentication bypass.
- Zero custom native `.so` libraries (automatically 16 KB page-size clean).
- Zero disruptive accessibility announcements.
