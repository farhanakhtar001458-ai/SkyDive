# SkyDive Android — API Configuration Guide

SkyDive contains **zero hardcoded API keys**. All credentials are entered in-app under **Settings → API Key Vault** and encrypted with a non-exportable AES-256-GCM key in `AndroidKeyStore`.

## 1. Google Gemini (Recommended Default)

1. Obtain an API key from Google AI Studio.
2. In SkyDive: **Settings → AI Provider → Google Gemini**.
3. Paste your key under **Gemini API Key** and tap **Save**.
4. Model ID defaults to `gemini-2.5-flash` (you can customize it to any Gemini model supporting `generateContent` and `functionDeclarations`, such as `gemini-3.8-flash` or `gemini-2.5-pro`).
5. Tap **Test Connection** to verify credentials and model access.

**Security note**: Gemini requests transmit the key via the `x-goog-api-key` HTTP header, never in the URL query string. Requests always terminate on a `user` role turn for compatibility with Gemini 3.6+ API validation.

## 2. OpenAI-Compatible HTTPS Providers

Supports OpenAI, OpenRouter, Groq, Together, DeepSeek, or any HTTPS gateway implementing `/chat/completions` with OpenAI `tools` / `tool_calls`.

1. In SkyDive: **Settings → AI Provider → OpenAI-Compatible**.
2. Set **HTTPS Base URL** (for example `https://api.openai.com/v1` or `https://openrouter.ai/api/v1`). Non-HTTPS URLs are rejected for security.
3. Set **Model ID** (for example `gpt-4.1-mini`).
4. Paste your key under **OpenAI-Compatible API Key** and tap **Save**.
5. Tap **Test Connection**.

## 3. Local Basic Mode (No API Key)

Selecting **Local Basic (No API Key)** works offline for straightforward single-step commands in English, Hindi, and Hinglish:

- `Open YouTube` / `YouTube kholo`
- `Open Chrome` / `Open Settings` / `Settings kholo`
- `Open Wi-Fi settings` / `Bluetooth` / `Display` / `Accessibility`
- `Scroll down` / `Neeche scroll karo` / `Scroll up`
- `Go back` / `Wapas jao` / `Go home` / `Recents`
- `Read screen` / `Explain screen` / `Screen padho`

Complex multi-step reasoning genuinely requires configuring a cloud LLM provider above.

## 4. Optional Whisper REST Speech-to-Text

By default SkyDive uses Android's built-in `SpeechRecognizer` (zero extra API key required). To opt into Whisper transcription:

1. Toggle **Use Whisper REST STT** under **Settings → Voice & Speech**.
2. Confirm the **HTTPS Base URL** (defaults to `https://api.openai.com/v1`).
3. Save your key under **Whisper STT Key (Optional)**.
4. Push-to-talk audio is captured briefly to `cacheDir/skydive_audio_tmp/` and deleted immediately inside a `finally` block right after transcription finishes (or fails).

## 5. Quotas & Error Handling

| HTTP / Error | SkyDive Behavior |
| --- | --- |
| `401` / `403` | Shows clear "Invalid API key" message without retrying |
| `404` | Reports invalid model name or endpoint |
| `429` | Reports quota/rate limit with bounded backoff retry |
| `5xx` / timeout | Retries up to configured `maxRetriesPerStep` with backoff |
| Offline | Fails fast with clear offline message before invoking cloud calls |
