# SkyDive Android — Test & Verification Report

Date: `2027-01-01`
Build Target: `compileSdk = 36`, `targetSdk = 36` (Android 16), `minSdk = 26`, `build-tools = 36.0.0`, Gradle `8.11.1`, AGP `8.9.3`, Kotlin `2.1.21`

## 1. Automated JVM Unit Tests (`./gradlew testDebugUnitTest`)

**Result: 32 / 32 PASSED (0 failed, 0 skipped, 0 errors)**

| Test Suite | Tests | Passed | Duration | Scope Covered |
| --- | :---: | :---: | :---: | --- |
| `ActionLoopGuardTest` | 4 | 4 | 0.185s | Blocks repeated failed actions on unchanged screen, resets on screen hash change, blocks stagnant loops, always permits `REPORT_RESULT` |
| `AgentOrchestratorTest` | 4 | 4 | 9.865s | Multi-step plan → execute → verify → Room persist, offline fail-fast without cloud call, sensitive `Delete Draft` confirmation gate & deny abort, loop-guard abort |
| `AgentToolDefinitionsTest` | 2 | 2 | 0.014s | Schema parsing for all 11 tools, unknown tool rejection, `WAIT_FOR_UI` timeout clamping |
| `SafetyPolicyEngineTest` | 5 | 5 | 0.009s | Safe nav/read pass-through, unconditional password field block, high/medium risk EN/HI/Hinglish keywords, sensitive payment/banking app guard |
| `GeminiLlmProviderTest` (incl. OpenAI & Whisper tests) | 9 | 9 | 0.950s | Gemini 3.6+ `user`-ending turn invariant, `functionCall` & fallback text parsing, missing key handling, `MockWebServer` wire test confirming `x-goog-api-key` header (zero query-string leak), HTTP 401/429 mapping, OpenAI HTTPS rejection & `tool_calls` parsing, Whisper HTTPS rejection & guaranteed temp audio deletion |
| `LocalBasicAndScreenContextTest` | 3 | 3 | 0.042s | EN/HI/Hinglish commands (`YouTube kholo`, `neeche scroll karo`, `वापस`, `wifi settings`), honest API-key error for complex commands, password masking & deterministic SHA-256 screen hashing |
| `SensitiveContentRedactorTest` | 5 | 5 | 0.022s | Gemini/OpenAI key scrubbing, Bearer token masking, EN & Hindi OTP redaction, Luhn-valid card masking (leaving non-card IDs intact), sensitive package & field detection |

## 2. Static Analysis (`./gradlew lintDebug`)

- **Lint Errors / Fatals**: **`0`**
- **Kotlin Compiler Warnings**: **`0`**
- **Issues Caught & Fixed During QA**:
  1. `NewApi` (2 errors) in `AppLauncher.isInstalled()` — `PackageManager.PackageInfoFlags.of()` requires API 33; fixed with explicit `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU` guard preventing crashes on Android 8–12.
  2. `isChecked` deprecation warning on Android 16 (API 36) in `AccessibilityNodeExtractor` — fixed using `node.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE` on API 36+.
  3. `ObsoleteSdkInt` in `SkyDiveApplication.kt` and `mipmap-anydpi-v26` — cleaned up for `minSdk = 26`.
  4. `UnusedResources` in `colors.xml` — removed 3 unused XML color entries.
  5. `AgentOrchestratorTest` timeout race under virtual `runTest` scheduler — fixed using `runBlocking` with real wall-clock `withTimeout`.
- **Remaining Informational/Minor Warnings**: Dependency version notices (`GradleDependency` / `AndroidGradlePluginVersion` for newer 2026/AGP 9.x releases; intentionally pinned to stable AGP 8.9.3 + mid-2025 AndroidX matrix for broad compatibility) and two optional KTX style hints in `MediaProjectionSessionManager.kt`.

## 3. Build & Artifact Verification

| Artifact | Path | Size | Verification |
| --- | --- | :---: | --- |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` | 20 MB | Built cleanly; `aapt2 dump badging` confirms `com.skydive.agent.debug`, `minSdk 26`, `targetSdk 36`; `apksigner` v2 signature valid |
| Release APK | `app/build/outputs/apk/release/app-release-unsigned.apk` | 1.7 MB | R8 minification & `shrinkResources` succeeded; manifest confirms `com.skydive.agent`, `targetSdk 36` (unsigned; provide release keystore to publish) |
| Room Schema | `app/schemas/com.skydive.agent.data.local.SkyDiveDatabase/1.json` | 6 KB | Exported schema v1 with indexed `tasks` and FK-cascading `task_steps` |
| Secret Scan | `app/src/main/**` | — | Zero hardcoded `AIza...` or `sk-...` tokens found |

## 4. Known Unverified Runtime Scenarios (No Device/Emulator Attached)

Because this build VM has no attached Android device or KVM emulator (`adb devices` is empty), the following **must** be executed manually on a physical Android 8–16 device (see `BUILD_INSTRUCTIONS.md`) before production release:

- [ ] App launch & splash screen transition on real hardware
- [ ] Glassmorphism visual review, blur layer aesthetics, & 60 FPS frame timing via Perfetto / GPU Rendering Profile on a mid-range device
- [ ] Edge-to-edge inset rendering, 3-button & gesture nav, predictive back animation, and `sw600dp`+ tablet/foldable resizing on Android 16
- [ ] Live `SpeechRecognizer` Hindi/English/Hinglish recognition, RMS waveform animation, & TTS Devanagari playback / barge-in interruption
- [ ] Optional Whisper push-to-talk audio recording & deletion verification on device
- [ ] Enabling `SkyDiveAccessibilityService` after prominent disclosure, clicking/scrolling YouTube & Settings, password field refusal
- [ ] `MediaProjection` consent sheet, status-bar stop chip, screen-lock auto-stop (`onStop()`), and in-memory preview rendering
- [ ] Foreground notification **Stop SkyDive** button instant cancellation while backgrounded
- [ ] Android Keystore AES-256-GCM encryption/decryption round-trip across app restart & clearing keys/history
- [ ] LeakCanary memory-leak pass across repeated screen transitions, voice sessions, and capture start/stop cycles
- [ ] Live Gemini / OpenAI-compatible API call with a real user key
