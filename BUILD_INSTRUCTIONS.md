# SkyDive Android — Build & Installation Instructions

## Prerequisites

- **JDK 17 or JDK 21** (built and tested with OpenJDK 21)
- **Android Studio** (Meerkat / Narwhal or newer with AGP 8.9.3+ support)
- **Android SDK** (`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`)
- **Gradle Wrapper**: included (`./gradlew`, pinned to Gradle `8.11.1`)

## 1. Opening in Android Studio

1. Open `/home/antigravity/SkyDive` (or cloned repo folder) in Android Studio.
2. Confirm `local.properties` points to your local Android SDK (`sdk.dir=/path/to/Android/Sdk`).
3. Allow Gradle sync to download dependencies from `google()` and `mavenCentral()`.

> **Shared-IP / Restricted Mirror Note**: If your network rate-limits `repo.maven.apache.org` (HTTP 429), add a machine-local `~/.gradle/init.d/central-mirror.gradle.kts` rather than hardcoding third-party mirrors inside `settings.gradle.kts`.

## 2. Building from the Command Line

```bash
# Run automated JVM unit tests
./gradlew testDebugUnitTest

# Run Android Lint static analysis
./gradlew lintDebug

# Build debug APK (installable immediately)
./gradlew assembleDebug

# Build shrunk release APK (R8/ProGuard verification; unsigned unless keystore configured)
./gradlew assembleRelease
```

Outputs:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk`
- Unit Test Report: `app/build/reports/tests/testDebugUnitTest/index.html`
- Lint Report: `app/build/reports/lint-results-debug.html`

## 3. Installing on a Physical Device (Android 8.0–16 / API 26–36)

1. Enable **Developer Options → USB Debugging** on the phone.
2. Connect via USB (or wireless `adb pair`/`adb connect`) and run:

```bash
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.skydive.agent.debug/com.skydive.agent.MainActivity
```

3. Grant permissions **in-app only as needed**:
   - **Accessibility Service**: Tap the Accessibility card on Home or Settings, read the disclosure dialog, then toggle **SkyDive UI Assistant** ON in Android Settings.
   - **Microphone**: Requested only when you tap the mic button.
   - **Notifications (Android 13+)**: Requested so active automation & Stop button remain visible.
   - **Screen Capture (Optional)**: Off by default; enable under Settings → Permissions if you want in-memory visual context sent to your AI provider.

## 4. Release Signing (Production)

Never commit `.jks`/`.keystore` files or passwords. Provide signing properties locally or via CI secrets (`ANDROID_KEYSTORE_PATH`, `KEY_ALIAS`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`) when configuring a signed `signingConfigs.release` block.
