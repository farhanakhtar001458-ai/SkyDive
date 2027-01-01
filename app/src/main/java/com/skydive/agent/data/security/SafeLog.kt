package com.skydive.agent.data.security

import android.util.Log
import com.skydive.agent.BuildConfig

/**
 * Logs safely without leaking API keys, bearer tokens, or verbose UI payloads in release builds.
 */
object SafeLog {
    private const val TAG_PREFIX = "SkyDive:"

    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG_PREFIX + tag, SensitiveContentRedactor.redact(message))
        }
    }

    fun i(tag: String, message: String) {
        Log.i(TAG_PREFIX + tag, SensitiveContentRedactor.redact(message))
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val clean = SensitiveContentRedactor.redact(message)
        if (throwable != null) {
            Log.w(TAG_PREFIX + tag, clean, throwable)
        } else {
            Log.w(TAG_PREFIX + tag, clean)
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val clean = SensitiveContentRedactor.redact(message)
        if (throwable != null) {
            Log.e(TAG_PREFIX + tag, clean, throwable)
        } else {
            Log.e(TAG_PREFIX + tag, clean)
        }
    }
}
