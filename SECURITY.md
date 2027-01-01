# SkyDive Android — Security & Privacy Specification

## 1. Secret Management

- **Zero hardcoded API keys**: Neither source code nor `BuildConfig` contains any LLM or speech API keys.
- **Android Keystore AES-256-GCM**: `KeystoreCryptoManager` generates a non-exportable 256-bit AES-GCM key in `AndroidKeyStore` (`skydive_master_key_v1`) with randomized 12-byte IV per encryption call and 128-bit authentication tag.
- Only Base64-encoded `{iv}:{ciphertext}` blobs are written into DataStore preferences (`skydive_secrets.preferences_pb`).
- **API Key Transport**:
  - Gemini keys are sent in the `x-goog-api-key` HTTP header (never in query parameters, preventing accidental URL logging).
  - OpenAI-compatible and Whisper keys are sent in the `Authorization: Bearer` header.
- **No Backup Leakage**: `android:allowBackup="false"`, `data_extraction_rules.xml`, and `backup_rules.xml` exclude preference stores and local Room database from cloud backups and device-to-device transfers.

## 2. Screen & Audio Privacy

- **Accessibility Semantics First**: Screen understanding defaults to reading the structured `AccessibilityNodeInfo` tree rather than capturing screenshots.
- **Opt-In Visual Capture**: Screenshot capture via `MediaProjection` is **OFF by default**, requires explicit user consent via the Android system dialog per session (Android 14–16 policy), runs inside a visible `mediaProjection` foreground service with a Stop action, and never persists frames to disk.
- **Sensitive App & Field Protection**:
  - Nodes marked `isPassword` are replaced with `[REDACTED_PASSWORD]` before leaving `AccessibilityNodeExtractor`.
  - `SensitiveContentRedactor` scrubs OTP phrases/codes, credit-card-like digit sequences, bearer tokens, `AIza...` keys, and `sk-...` keys from screen summaries, logs, and task history.
  - Sensitive package patterns (banking, UPI, wallet, Play Store billing, password managers) trigger mandatory pause/confirmation and suppress screenshot attachment.
- **Ephemeral Audio**: Android `SpeechRecognizer` streams directly via OS speech service. When optional Whisper transcription is enabled, temporary audio is stored in private `cacheDir` and deleted immediately in a `finally` block right after the HTTP upload finishes. No continuous background microphone recording exists.

## 3. Sensitive Action Confirmation Gate

`SafetyPolicyEngine` enforces deterministic user confirmation **regardless of LLM output**:

- Actions targeting `send`, `pay`, `buy`, `purchase`, `order`, `checkout`, `confirm`, `delete`, `remove`, `uninstall`, `transfer`, `submit`, `post`, `publish`, or Hindi/Hinglish equivalents (`bhejo`, `khareedo`, `hatao`, `payment`, `delete karo`).
- Typing into sensitive/payment apps or clicking form submission controls.
- Authentication / password / OTP prompts are never auto-bypassed.
- Unanswered confirmation dialogs auto-deny on timeout (default 60 seconds).

## 4. Network Security

- `res/xml/network_security_config.xml` sets `cleartextTrafficPermitted="false"` globally, enforcing TLS/HTTPS for all outbound calls.
- User-configurable OpenAI-compatible/Whisper endpoints are validated to reject non-HTTPS URLs (except explicit loopback/local-LAN opt-in warning).
- Release builds disable verbose payload logging (`SafeLog`).

## 5. User Controls & Data Deletion

- **Instant Stop**: Persistent foreground notification Stop button + Live Agent Stop button cancel automation immediately.
- **Visible Monitoring Indicator**: Status badge in UI + foreground notification whenever an agent task or screen capture session is active.
- **Data Deletion**: Settings exposes one-tap actions to wipe Room task history, clear stored API keys from Keystore-backed prefs, delete temp voice cache, or disable history persistence.

## 6. Play Policy & Platform Transparency

- Before launching Android Accessibility Settings, SkyDive presents a prominent in-app disclosure modal describing exactly what screen information is read, when it is sent to the configured AI provider, and how to turn it off.
- SkyDive does not attempt to circumvent Android security restrictions, DRM/`FLAG_SECURE`, app locks, biometrics, or payment confirmations.
