package com.skydive.agent.platform.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.service.AppLauncherService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppLauncher @Inject constructor(
    @ApplicationContext private val context: Context
) : AppLauncherService {

    override suspend fun openApp(
        packageName: String?,
        appName: String?,
        settingsSection: String?
    ): ActionExecutionResult {
        if (!settingsSection.isNullOrBlank()) {
            return openSettingsSection(settingsSection)
        }

        val resolvedPackage = when {
            !packageName.isNullOrBlank() -> packageName.trim()
            !appName.isNullOrBlank() -> resolvePackageName(appName.trim())
            else -> null
        }

        if (resolvedPackage.isNullOrBlank()) {
            return ActionExecutionResult(
                success = false,
                message = "Could not find an installed app matching '${appName ?: packageName}'.",
                errorCode = "APP_NOT_FOUND"
            )
        }

        // Special case: Android Settings
        if (resolvedPackage == "com.android.settings") {
            return launchIntent(Intent(Settings.ACTION_SETTINGS), "Opened Settings.")
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(resolvedPackage)
            ?: return ActionExecutionResult(
                success = false,
                message = "App '$resolvedPackage' is not installed or cannot be launched.",
                errorCode = "APP_NOT_FOUND"
            )

        return launchIntent(launchIntent, "Opened ${appName ?: resolvedPackage}.")
    }

    override fun resolvePackageName(query: String): String? {
        val norm = query.lowercase().trim()
        if (norm.isBlank()) return null

        KNOWN_ALIASES[norm]?.let { aliasPkg ->
            if (aliasPkg == "com.android.settings" || isInstalled(aliasPkg)) {
                return aliasPkg
            }
        }

        // Query launchable apps via narrow <queries> MAIN/LAUNCHER filter (no QUERY_ALL_PACKAGES needed)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = context.packageManager.queryIntentActivities(launcherIntent, 0)

        var bestMatch: String? = null
        var bestScore = 0
        for (info in resolved) {
            val label = info.loadLabel(context.packageManager).toString().lowercase()
            val pkg = info.activityInfo.packageName
            val score = when {
                label == norm -> 100
                label.startsWith(norm) -> 80
                label.contains(norm) -> 60
                pkg.lowercase().contains(norm) -> 40
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                bestMatch = pkg
            }
        }
        return bestMatch
    }

    private fun openSettingsSection(section: String): ActionExecutionResult {
        val action = when (section.lowercase().trim()) {
            "wifi", "wi-fi", "network", "internet" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "battery", "power" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "security", "privacy" -> Settings.ACTION_SECURITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return launchIntent(Intent(action), "Opened $section settings.")
    }

    private fun launchIntent(intent: Intent, successMessage: String): ActionExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionExecutionResult(true, successMessage)
        } catch (t: Throwable) {
            SafeLog.w("Launcher", "Launch failed: ${t.javaClass.simpleName}")
            ActionExecutionResult(false, "Unable to launch target screen.", errorCode = "LAUNCH_FAILED")
        }
    }

    private fun isInstalled(packageName: String): Boolean {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        private val KNOWN_ALIASES = mapOf(
            "youtube" to "com.google.android.youtube",
            "यूट्यूब" to "com.google.android.youtube",
            "settings" to "com.android.settings",
            "setting" to "com.android.settings",
            "सेटिंग्स" to "com.android.settings",
            "chrome" to "com.android.chrome",
            "browser" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps",
            "gmail" to "com.google.android.gm",
            "whatsapp" to "com.whatsapp",
            "play store" to "com.android.vending",
            "camera" to "com.android.camera2"
        )
    }
}
