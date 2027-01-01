# SkyDive Android

SkyDive is an Android-first AI computer-use assistant written in Kotlin and Jetpack Compose, designed with MVVM + Clean Architecture, Android Keystore security, Apple-inspired dark glassmorphism, multilingual voice interaction (English, Hindi, Hinglish), and explicit user-authorized Accessibility automation.

> **Transparency Note**: SkyDive strictly obeys Android security boundaries. It requires explicit user consent for Accessibility Service, microphone access, and optional `MediaProjection` screen capture, never bypasses passwords/OTPs/payments/authentication, and never runs continuous hidden background recording.

## Key Features

- **Dark Glassmorphism UI (Android 16 / API 36 ready)** — Near-black `#080B13` canvas, single-layer API 31+ `RenderEffect` ambient radial lighting (no expensive per-card blur), crisp hairline specular borders, and 11 reusable Compose components (`GlassCard`, `GlassButton`, `GlassInput`, `GlassNavigationBar`, `GlassDialog`, `GlassBottomSheet`, `GlassStatusBadge`, `GlassMicrophoneButton`, `AIOrb` with 6 states, `AnimatedWaveform`, `TaskProgressIndicator`).
- **4 Core Screens** — **Home** dashboard, **Live Agent** monitor (action summary, step timeline, Pause/Resume/Stop, confirmation dialogs, optional in-memory preview), **Task History** (filters, detail sheet, deletion), and **Settings** (providers, Keystore API vault, voice/Whisper, themes, permissions, privacy, memory & limits).
- **Multi-Provider AI Engine** — Configurable **Google Gemini** (`generateContent` with `x-goog-api-key` header and structured function calling), **OpenAI-Compatible** HTTPS endpoints (OpenAI, OpenRouter, Groq, etc.), and an honestly labeled **Local Basic (No API Key)** mode for direct single-step English/Hindi/Hinglish commands.
- **Voice Experience** — Android `SpeechRecognizer` with `en-IN` (Hinglish), `hi-IN` (Hindi), `en-US`, and `Auto` modes, real-time RMS waveform metering, `TextToSpeech` with automatic Devanagari detection and barge-in stop, plus optional HTTPS Whisper REST transcription whose temporary audio file is deleted immediately after use.
- **Accessibility Computer Use** — User-authorized `AccessibilityService` supporting node-tree inspection, password masking, SHA-256 screen hashing, `ACTION_CLICK` with gesture-tap fallback, `ACTION_SCROLL_*` with smooth swipe fallback, password-safe `ACTION_SET_TEXT`, global navigation (`Back`, `Home`, `Recents`), and event-driven `WAIT_FOR_UI`.
- **Opt-In In-Memory Screen Capture** — Disabled by default. Uses `MediaProjection` per-session consent inside a `mediaProjection` foreground service with Stop controls and zero disk persistence.
- **Defense-in-Depth Safety & Privacy** — Android Keystore AES-256-GCM API key vault, `SensitiveContentRedactor` (keys, bearer tokens, EN/HI OTPs, Luhn card numbers), deterministic `SafetyPolicyEngine` (confirmation gates for send/delete/buy/submit/banking apps), `ActionLoopGuard` (no blind repeats), HTTPS-only network security config, and backup exclusion rules.

## Documentation Index

- [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md) — Environment audit, 9-role team assignments, phases 0–10.
- [ARCHITECTURE.md](ARCHITECTURE.md) — Layer architecture, execution pipeline diagram, concurrency & rendering design.
- [SECURITY.md](SECURITY.md) — Keystore encryption, redaction rules, confirmation gates, Play compliance.
- [API_CONFIGURATION.md](API_CONFIGURATION.md) — Setting up Gemini, OpenAI-compatible providers, and optional Whisper STT.
- [BUILD_INSTRUCTIONS.md](BUILD_INSTRUCTIONS.md) — Building, installing, testing, and Android Studio setup.
- [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) — Phase-by-phase completion log.
- [TEST_REPORT.md](TEST_REPORT.md) — Verified automated tests, Lint, APK inspection, and manual device checklist.
