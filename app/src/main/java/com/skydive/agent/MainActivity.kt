package com.skydive.agent

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.skydive.agent.platform.capture.ScreenCaptureForegroundService
import com.skydive.agent.ui.navigation.SkyDiveAppHost
import com.skydive.agent.ui.state.SkyDiveMainViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: SkyDiveMainViewModel by viewModels()

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            requestNotificationPermissionIfNeeded()
            viewModel.toggleVoiceInput()
        } else {
            viewModel.notifyMessage("Microphone permission is required for voice commands.")
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional indicator notification */ }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val svcIntent = ScreenCaptureForegroundService.createStartIntent(this, result.resultCode, data)
            ContextCompat.startForegroundService(this, svcIntent)
            viewModel.notifyMessage("Screen capture authorized (in-memory only).")
        } else {
            viewModel.notifyMessage("Screen capture permission declined.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        setContent {
            SkyDiveAppHost(
                viewModel = viewModel,
                onRequestMicAndVoice = ::handleMicRequest,
                onOpenAccessibilitySettings = ::openAccessibilitySettings,
                onRequestMediaProjection = ::requestMediaProjectionConsent
            )
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setForeground(true)
    }

    override fun onStop() {
        viewModel.setForeground(false)
        super.onStop()
    }

    private fun handleMicRequest() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            requestNotificationPermissionIfNeeded()
            viewModel.toggleVoiceInput()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Throwable) {
            viewModel.notifyMessage("Unable to open Android Accessibility Settings.")
        }
    }

    private fun requestMediaProjectionConsent() {
        requestNotificationPermissionIfNeeded()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            viewModel.notifyMessage("Screen capture is unavailable on this device.")
            return
        }
        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
    }
}
