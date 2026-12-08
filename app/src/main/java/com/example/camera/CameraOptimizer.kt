package com.example.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.CameraCaptureSession
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExtendableBuilder
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import com.example.data.CameraPreset
import kotlin.math.atan
import kotlin.math.roundToInt

data class CameraOptimizationReport(
    val preset: CameraPreset = CameraPreset.AUTO_PRO,
    val autoOptimizeEnabled: Boolean = true,
    val cameraId: String = "0",
    val focalLengthMm: Float = 4.2f,
    val horizontalFovDeg: Float = 68f,
    val exposureLocked: Boolean = false,
    val whiteBalanceLocked: Boolean = false,
    val stabilizationActive: Boolean = false,
    val toneMappingHighQuality: Boolean = false,
    val currentIso: Int = 100,
    val exposureCompSteps: Int = 0,
    val optimizationScore: Int = 85,
    val summaryNoteFa: String = "بهینه‌سازی خودکار دوربین فعال است"
)

object CameraOptimizer {
    private const val TAG = "CameraOptimizer"

    @OptIn(ExperimentalCamera2Interop::class)
    fun selectBestRearCamera(provider: ProcessCameraProvider): CameraSelector {
        return try {
            val rearCameras = provider.availableCameraInfos.filter {
                it.lensFacing == CameraSelector.LENS_FACING_BACK
            }
            if (rearCameras.isEmpty()) return CameraSelector.DEFAULT_BACK_CAMERA

            // Pick the rear camera with widest horizontal field of view for 360 capture
            val widest = rearCameras.maxByOrNull { info ->
                estimateHorizontalFov(info)
            } ?: return CameraSelector.DEFAULT_BACK_CAMERA

            val targetId = Camera2CameraInfo.from(widest).cameraId
            CameraSelector.Builder()
                .addCameraFilter { infos ->
                    infos.filter { Camera2CameraInfo.from(it).cameraId == targetId }
                }
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to default back camera: ${e.message}")
            CameraSelector.DEFAULT_BACK_CAMERA
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun estimateHorizontalFov(cameraInfo: CameraInfo): Float {
        return try {
            val c2Info = Camera2CameraInfo.from(cameraInfo)
            val focalLengths = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val sensorSize = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            if (focalLengths != null && focalLengths.isNotEmpty() && sensorSize != null && focalLengths[0] > 0f) {
                val fovRad = 2.0 * atan((sensorSize.width / (2.0 * focalLengths[0])))
                Math.toDegrees(fovRad).toFloat().coerceIn(40f, 125f)
            } else {
                68f
            }
        } catch (_: Exception) {
            68f
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun <T> applyCamera2Optimizations(
        builder: ExtendableBuilder<T>,
        preset: CameraPreset,
        autoOptimize: Boolean,
        lockAeAwb: Boolean,
        onLiveIsoSample: ((Int) -> Unit)? = null
    ) {
        if (!autoOptimize) return
        val extender = Camera2Interop.Extender(builder)

        // Continuous picture AF so focus stays crisp while panning
        extender.setCaptureRequestOption(
            CaptureRequest.CONTROL_AF_MODE,
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
        )

        // High-quality tone mapping, noise reduction, and edge sharpening for architectural stitching
        when (preset) {
            CameraPreset.AUTO_PRO -> {
                extender.setCaptureRequestOption(
                    CaptureRequest.TONEMAP_MODE,
                    CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                )
            }
            CameraPreset.INTERIOR_HDR -> {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_SCENE_MODE,
                    CaptureRequest.CONTROL_SCENE_MODE_HDR
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.TONEMAP_MODE,
                    CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    1
                )
            }
            CameraPreset.OUTDOOR_DAY -> {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    -1
                )
            }
            CameraPreset.LOW_LIGHT -> {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_SCENE_MODE,
                    CaptureRequest.CONTROL_SCENE_MODE_NIGHT
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    2
                )
            }
        }

        if (lockAeAwb) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
        }

        if (onLiveIsoSample != null) {
            extender.setSessionCaptureCallback(object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)
                    if (iso != null && iso > 0) {
                        onLiveIsoSample(iso)
                    }
                }
            })
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildOptimizedPreview(
        preset: CameraPreset,
        autoOptimize: Boolean,
        lockAeAwb: Boolean,
        onLiveIsoSample: ((Int) -> Unit)? = null
    ): Preview {
        val builder = Preview.Builder()
        applyCamera2Optimizations(builder, preset, autoOptimize, lockAeAwb, onLiveIsoSample)
        return builder.build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildOptimizedImageCapture(
        preset: CameraPreset,
        autoOptimize: Boolean,
        lockAeAwb: Boolean
    ): ImageCapture {
        val builder = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        applyCamera2Optimizations(builder, preset, autoOptimize, lockAeAwb, null)
        return builder.build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun updateAeAwbLock(camera: Camera?, lock: Boolean, preset: CameraPreset) {
        camera ?: return
        try {
            val c2Control = Camera2CameraControl.from(camera.cameraControl)
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, lock)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, lock)
                .apply {
                    val ev = when (preset) {
                        CameraPreset.INTERIOR_HDR -> 1
                        CameraPreset.OUTDOOR_DAY -> -1
                        CameraPreset.LOW_LIGHT -> 2
                        CameraPreset.AUTO_PRO -> 0
                    }
                    setCaptureRequestOption(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, ev)
                }
                .build()
            c2Control.setCaptureRequestOptions(options)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to toggle AE/AWB lock: ${e.message}")
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun inspectReport(
        camera: Camera?,
        preset: CameraPreset,
        autoOptimize: Boolean,
        aeAwbLocked: Boolean,
        currentIso: Int
    ): CameraOptimizationReport {
        if (camera == null) {
            return CameraOptimizationReport(
                preset = preset,
                autoOptimizeEnabled = autoOptimize,
                exposureLocked = aeAwbLocked,
                whiteBalanceLocked = aeAwbLocked,
                currentIso = currentIso
            )
        }
        return try {
            val info = Camera2CameraInfo.from(camera.cameraInfo)
            val focalLengths = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val focal = focalLengths?.firstOrNull() ?: 4.2f
            val fov = estimateHorizontalFov(camera.cameraInfo)
            val oisModes = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            val eisModes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
            val hasStab = (oisModes?.any { it != CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_OFF } == true) ||
                (eisModes?.any { it != CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_OFF } == true)

            val ev = when {
                !autoOptimize -> 0
                preset == CameraPreset.INTERIOR_HDR -> 1
                preset == CameraPreset.OUTDOOR_DAY -> -1
                preset == CameraPreset.LOW_LIGHT -> 2
                else -> 0
            }

            var score = 60
            if (autoOptimize) score += 18
            if (hasStab && autoOptimize) score += 10
            if (aeAwbLocked) score += 8
            if (fov >= 65f) score += 4

            val summary = buildString {
                if (!autoOptimize) {
                    append("حالت دستی؛ بهینه‌سازی خودکار غیرفعال است")
                } else {
                    append("لنز ${"%.1f".format(focal)}mm (${fov.roundToInt()}°) • ")
                    append(if (aeAwbLocked) "قفل نور و رنگ فعال" else "نوردهی تطبیقی فعال")
                    if (hasStab) append(" • لرزش‌گیر اپتیکال/دیجیتال")
                }
            }

            CameraOptimizationReport(
                preset = preset,
                autoOptimizeEnabled = autoOptimize,
                cameraId = info.cameraId,
                focalLengthMm = focal,
                horizontalFovDeg = fov,
                exposureLocked = aeAwbLocked,
                whiteBalanceLocked = aeAwbLocked,
                stabilizationActive = hasStab && autoOptimize,
                toneMappingHighQuality = autoOptimize,
                currentIso = currentIso,
                exposureCompSteps = ev,
                optimizationScore = score.coerceIn(0, 100),
                summaryNoteFa = summary
            )
        } catch (e: Exception) {
            Log.w(TAG, "inspectReport error: ${e.message}")
            CameraOptimizationReport(
                preset = preset,
                autoOptimizeEnabled = autoOptimize,
                exposureLocked = aeAwbLocked,
                whiteBalanceLocked = aeAwbLocked,
                currentIso = currentIso
            )
        }
    }
}
