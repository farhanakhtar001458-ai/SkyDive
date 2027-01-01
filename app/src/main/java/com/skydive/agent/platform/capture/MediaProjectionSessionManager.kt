package com.skydive.agent.platform.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.service.ScreenCaptureProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Manages opt-in, per-session MediaProjection screen capture strictly in memory.
 * Complies with Android 14-16 rules:
 * - One consent token -> one VirtualDisplay.
 * - Registers MediaProjection.Callback.onStop() (handles status-bar stop chip & lock stop).
 * - Zero disk persistence; bitmaps are immediately recycled after JPEG compression.
 */
@Singleton
class MediaProjectionSessionManager @Inject constructor(
    @ApplicationContext private val context: Context
) : ScreenCaptureProvider {

    private val _isCaptureActive = MutableStateFlow(false)
    override val isCaptureActive: StateFlow<Boolean> = _isCaptureActive.asStateFlow()

    private val _latestPreviewJpeg = MutableStateFlow<ByteArray?>(null)
    override val latestPreviewJpeg: StateFlow<ByteArray?> = _latestPreviewJpeg.asStateFlow()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val callbackHandler = Handler(Looper.getMainLooper())

    fun startWithConsent(resultCode: Int, resultData: Intent) {
        stopCapture()
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return
        val projection = try {
            mgr.getMediaProjection(resultCode, resultData)
        } catch (t: Throwable) {
            SafeLog.w("Capture", "getMediaProjection failed: ${t.javaClass.simpleName}")
            null
        } ?: return

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                SafeLog.i("Capture", "MediaProjection stopped by system or user.")
                stopCapture()
            }
        }, callbackHandler)

        val dm = context.resources.displayMetrics
        val captureW = (dm.widthPixels / 2).coerceAtLeast(360)
        val captureH = (dm.heightPixels / 2).coerceAtLeast(640)
        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)

        val display = try {
            projection.createVirtualDisplay(
                "SkyDiveScreenContext",
                captureW,
                captureH,
                dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                callbackHandler
            )
        } catch (t: Throwable) {
            SafeLog.w("Capture", "createVirtualDisplay failed: ${t.javaClass.simpleName}")
            reader.close()
            projection.stop()
            null
        } ?: return

        mediaProjection = projection
        imageReader = reader
        virtualDisplay = display
        _isCaptureActive.value = true
    }

    override suspend fun captureInMemoryJpeg(maxDimensionPx: Int, quality: Int): ByteArray? =
        withContext(Dispatchers.Default) {
            val reader = imageReader ?: return@withContext null
            val image = try {
                reader.acquireLatestImage()
            } catch (_: Throwable) {
                null
            } ?: return@withContext null

            var rawBitmap: Bitmap? = null
            var scaledBitmap: Bitmap? = null
            return@withContext try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width

                rawBitmap = Bitmap.createBitmap(
                    image.width + rowPadding / pixelStride,
                    image.height,
                    Bitmap.Config.ARGB_8888
                )
                rawBitmap.copyPixelsFromBuffer(buffer)

                val cropped = if (rowPadding > 0) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                } else {
                    rawBitmap
                }

                val maxSide = maxOf(cropped.width, cropped.height)
                scaledBitmap = if (maxSide > maxDimensionPx) {
                    val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                    Bitmap.createScaledBitmap(
                        cropped,
                        (cropped.width * scale).toInt().coerceAtLeast(1),
                        (cropped.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    cropped
                }

                val out = ByteArrayOutputStream()
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 90), out)
                val bytes = out.toByteArray()
                _latestPreviewJpeg.value = bytes
                if (cropped !== rawBitmap && cropped !== scaledBitmap) cropped.recycle()
                bytes
            } catch (t: Throwable) {
                SafeLog.w("Capture", "In-memory capture failed: ${t.javaClass.simpleName}")
                null
            } finally {
                image.close()
                if (scaledBitmap != null && scaledBitmap !== rawBitmap && !scaledBitmap.isRecycled) {
                    scaledBitmap.recycle()
                }
                if (rawBitmap != null && !rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }
            }
        }

    override fun clearTransientPreview() {
        _latestPreviewJpeg.value = null
    }

    override fun stopCapture() {
        _isCaptureActive.value = false
        _latestPreviewJpeg.value = null
        try {
            virtualDisplay?.release()
        } catch (_: Throwable) {
        }
        virtualDisplay = null
        try {
            imageReader?.close()
        } catch (_: Throwable) {
        }
        imageReader = null
        try {
            mediaProjection?.stop()
        } catch (_: Throwable) {
        }
        mediaProjection = null
    }
}
