package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.CameraOptimizationReport
import com.example.camera.CameraOptimizer
import com.example.camera.CapturedSectorFrame
import com.example.camera.DeviceOrientation
import com.example.camera.OrientationSensorManager
import com.example.data.CameraPreset
import com.example.data.Tour
import com.example.ui.theme.AmberOptic
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TechTelemetryStyle
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TOTAL_SECTORS = 12

@Composable
fun Capture360Screen(
    tours: List<Tour>,
    initialTourId: String?,
    defaultPreset: CameraPreset,
    autoOptimizeDefault: Boolean,
    gridOverlayDefault: Boolean,
    hapticSnapEnabled: Boolean,
    processingProgress: Float?,
    processingLabel: String,
    onBack: () -> Unit,
    onSaveToTour: (
        tourId: String?,
        newTourTitle: String?,
        sceneTitle: String,
        roomTag: String,
        frames: List<CapturedSectorFrame>,
        iso: Int,
        aeLocked: Boolean,
        awbLocked: Boolean,
        stabEnabled: Boolean,
        preset: CameraPreset
    ) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onBack = onBack,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    val sensorManager = remember { OrientationSensorManager(context) }
    val orientation by sensorManager.observeOrientation()
        .collectAsStateWithLifecycle(initialValue = DeviceOrientation())

    var activePreset by remember { mutableStateOf(defaultPreset) }
    var autoOptimize by remember { mutableStateOf(autoOptimizeDefault) }
    var aeAwbLocked by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(gridOverlayDefault) }
    var showOptimizerDrawer by remember { mutableStateOf(false) }
    var autoCaptureArmed by remember { mutableStateOf(true) }
    var liveIso by remember { mutableIntStateOf(160) }
    var isCapturingFrame by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }

    val capturedFrames = remember { mutableStateListOf<CapturedSectorFrame>() }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var telemetryReport by remember { mutableStateOf(CameraOptimizationReport(preset = activePreset)) }
    val previewView = remember { PreviewView(context) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { captureExecutor.shutdown() }
    }

    // Bind CameraX whenever preset or autoOptimize changes
    DisposableEffect(lifecycleOwner, activePreset, autoOptimize) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val provider = providerFuture.get()
                provider.unbindAll()
                val selector = CameraOptimizer.selectBestRearCamera(provider)
                val preview = CameraOptimizer.buildOptimizedPreview(
                    preset = activePreset,
                    autoOptimize = autoOptimize,
                    lockAeAwb = aeAwbLocked,
                    onLiveIsoSample = { sampled -> liveIso = sampled }
                ).apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                val imgCap = CameraOptimizer.buildOptimizedImageCapture(
                    preset = activePreset,
                    autoOptimize = autoOptimize,
                    lockAeAwb = aeAwbLocked
                )
                val boundCamera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCap)
                cameraRef = boundCamera
                imageCaptureRef = imgCap
                telemetryReport = CameraOptimizer.inspectReport(
                    camera = boundCamera,
                    preset = activePreset,
                    autoOptimize = autoOptimize,
                    aeAwbLocked = aeAwbLocked,
                    currentIso = liveIso
                )
            } catch (e: Exception) {
                Log.e("Capture360", "Camera bind failed", e)
            }
        }
        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
                if (providerFuture.isDone) {
                    providerFuture.get().unbindAll()
                }
            } catch (_: Exception) {
            }
        }
    }

    // Keep telemetry report updated with live ISO and lock state
    LaunchedEffect(liveIso, aeAwbLocked, activePreset, autoOptimize) {
        telemetryReport = CameraOptimizer.inspectReport(
            camera = cameraRef,
            preset = activePreset,
            autoOptimize = autoOptimize,
            aeAwbLocked = aeAwbLocked,
            currentIso = liveIso
        )
    }

    val capturedSectorIndices = capturedFrames.map { it.sectorIndex }.toSet()
    val nextSectorIndex = (0 until TOTAL_SECTORS).firstOrNull { it !in capturedSectorIndices } ?: 0
    val nextTargetYaw = nextSectorIndex * (360f / TOTAL_SECTORS)
    val yawDelta = if (orientation.hasHardwareSensor) {
        OrientationSensorManager.shortestAngleDeltaDeg(orientation.azimuthDeg, nextTargetYaw)
    } else {
        0f
    }
    val isAligned = !orientation.hasHardwareSensor || (abs(yawDelta) <= 6.5f && abs(orientation.pitchDeg) <= 14f)

    fun triggerCapture(sectorIndex: Int, yawDeg: Float, pitchDeg: Float) {
        val imgCapture = imageCaptureRef ?: return
        if (isCapturingFrame || capturedFrames.size >= TOTAL_SECTORS) return
        isCapturingFrame = true

        val tempDir = File(context.cacheDir, "pano_tmp").apply { mkdirs() }
        val outFile = File(tempDir, "sector_${System.currentTimeMillis()}_$sectorIndex.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()

        imgCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturingFrame = false
                    capturedFrames.add(
                        CapturedSectorFrame(
                            sectorIndex = sectorIndex,
                            yawDeg = yawDeg,
                            pitchDeg = pitchDeg,
                            imageFile = outFile,
                            iso = liveIso
                        )
                    )
                    // Automatically lock AE/AWB after first anchor frame for seamless 360 blending!
                    if (capturedFrames.size == 1 && autoOptimize && !aeAwbLocked) {
                        aeAwbLocked = true
                        CameraOptimizer.updateAeAwbLock(cameraRef, true, activePreset)
                    }
                    if (hapticSnapEnabled) {
                        vibrateSnap(context)
                    }
                    if (capturedFrames.size >= TOTAL_SECTORS) {
                        showFinishDialog = true
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturingFrame = false
                    Log.e("Capture360", "Capture failed: ${exception.message}", exception)
                }
            }
        )
    }

    // Auto-capture when hardware sensors align within target sector
    LaunchedEffect(orientation.azimuthDeg, orientation.pitchDeg, autoCaptureArmed, capturedFrames.size) {
        if (
            autoCaptureArmed &&
            orientation.hasHardwareSensor &&
            !isCapturingFrame &&
            capturedFrames.size < TOTAL_SECTORS &&
            capturedSectorIndices.size < TOTAL_SECTORS &&
            abs(yawDelta) <= 5.5f &&
            orientation.isLevel
        ) {
            triggerCapture(nextSectorIndex, orientation.azimuthDeg, orientation.pitchDeg)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Grid + Spherical Target Reticle Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            if (showGrid) {
                val gridColor = Color.White.copy(alpha = 0.16f)
                drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), 1.5f)
                drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), 1.5f)
                drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), 1.5f)
                drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), 1.5f)
            }

            // Horizon line
            val horizonColor = if (orientation.isLevel) StatusSuccess else AmberOptic
            val pitchShift = (orientation.pitchDeg / 45f) * (h * 0.2f)
            drawLine(
                color = horizonColor.copy(alpha = 0.65f),
                start = Offset(cx - 120f, cy + pitchShift),
                end = Offset(cx + 120f, cy + pitchShift),
                strokeWidth = 2.5f
            )

            // Center aiming reticle
            val reticleColor = if (isAligned) StatusSuccess else CyanSpatial
            drawCircle(
                color = reticleColor,
                radius = 52f,
                center = Offset(cx, cy),
                style = Stroke(width = 4f)
            )
            drawCircle(
                color = reticleColor.copy(alpha = 0.4f),
                radius = 12f,
                center = Offset(cx, cy)
            )

            // Target sector dot guiding pan direction
            if (orientation.hasHardwareSensor && capturedFrames.size < TOTAL_SECTORS) {
                val offsetX = (yawDelta / 40f).coerceIn(-1f, 1f) * (w * 0.36f)
                val targetCenter = Offset(cx + offsetX, cy + pitchShift)
                drawCircle(
                    color = if (isAligned) StatusSuccess else AmberOptic,
                    radius = 22f,
                    center = targetCenter
                )
            }
        }

        // Top HUD: Back, Telemetry Pill, Optimizer Toggle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = CircleShape
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("camera_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = Color.White)
                    }
                }

                // Optimization Score + AE/AWB Pill
                Surface(
                    onClick = { showOptimizerDrawer = !showOptimizerDrawer },
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .border(1.dp, CyanSpatial.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .testTag("camera_optimizer_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = AmberOptic, modifier = Modifier.size(16.dp))
                        Text(
                            text = "بهینه‌سازی ${telemetryReport.optimizationScore}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Text(
                            text = "ISO ${telemetryReport.currentIso}",
                            style = TechTelemetryStyle,
                            color = CyanSpatial
                        )
                        Icon(
                            imageVector = if (aeAwbLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = if (aeAwbLocked) AmberOptic else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = Color.Black.copy(alpha = 0.6f), shape = CircleShape) {
                        IconButton(onClick = { showGrid = !showGrid }) {
                            Icon(
                                Icons.Rounded.GridOn,
                                contentDescription = "تغییر شبکه راهنما",
                                tint = if (showGrid) CyanSpatial else Color.White
                            )
                        }
                    }
                    Surface(color = Color.Black.copy(alpha = 0.6f), shape = CircleShape) {
                        IconButton(onClick = { showOptimizerDrawer = !showOptimizerDrawer }) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "تنظیمات دوربین",
                                tint = if (showOptimizerDrawer) AmberOptic else Color.White
                            )
                        }
                    }
                }
            }

            // Expandable Camera Auto-Optimization Panel
            AnimatedVisibility(visible = showOptimizerDrawer) {
                Surface(
                    color = Color(0xFF0E131D).copy(alpha = 0.94f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .border(1.dp, CyanSpatial.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.auto_optimize_camera),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = telemetryReport.summaryNoteFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanSpatial
                                )
                            }
                            Switch(
                                checked = autoOptimize,
                                onCheckedChange = { autoOptimize = it }
                            )
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CameraPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = activePreset == preset,
                                    onClick = { activePreset = preset },
                                    label = { Text(preset.labelFa) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AmberOptic.copy(alpha = 0.25f),
                                        selectedLabelColor = AmberOptic
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("قفل نوردهی و تراز سفیدی (AE/AWB)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Switch(
                                checked = aeAwbLocked,
                                onCheckedChange = { locked ->
                                    aeAwbLocked = locked
                                    CameraOptimizer.updateAeAwbLock(cameraRef, locked, activePreset)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ثبت خودکار هنگام تراز", style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Switch(
                                checked = autoCaptureArmed,
                                onCheckedChange = { autoCaptureArmed = it }
                            )
                        }
                    }
                }
            }
        }

        // Bottom 360° Progress Ring & Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (processingProgress != null) {
                Surface(
                    color = Color(0xFF0E131D).copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(processingLabel, style = MaterialTheme.typography.titleSmall, color = CyanSpatial)
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { processingProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                            color = CyanSpatial
                        )
                    }
                }
            }

            // 12-Sector 360° Progress Strip
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${capturedFrames.size} از $TOTAL_SECTORS زاویه ثبت شده",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Text(
                            text = if (orientation.hasHardwareSensor) {
                                "${orientation.azimuthDeg.roundToInt()}° | ${if (orientation.isLevel) "تراز" else "تراز کنید"}"
                            } else {
                                "ثبت دستی ۳۶۰°"
                            },
                            style = TechTelemetryStyle,
                            color = if (orientation.isLevel) StatusSuccess else AmberOptic
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(TOTAL_SECTORS) { idx ->
                            val done = idx in capturedSectorIndices
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            done -> CyanSpatial
                                            idx == nextSectorIndex -> AmberOptic.copy(alpha = 0.8f)
                                            else -> Color.White.copy(alpha = 0.2f)
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Reset frames
                Surface(
                    onClick = {
                        capturedFrames.clear()
                        aeAwbLocked = false
                        CameraOptimizer.updateAeAwbLock(cameraRef, false, activePreset)
                    },
                    enabled = capturedFrames.isNotEmpty(),
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = CircleShape,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "شروع مجدد", tint = Color.White)
                    }
                }

                // Shutter Capture Button
                Surface(
                    onClick = {
                        val yaw = if (orientation.hasHardwareSensor) orientation.azimuthDeg else nextTargetYaw
                        val pitch = if (orientation.hasHardwareSensor) orientation.pitchDeg else 0f
                        triggerCapture(nextSectorIndex, yaw, pitch)
                    },
                    enabled = !isCapturingFrame && capturedFrames.size < TOTAL_SECTORS,
                    shape = CircleShape,
                    color = if (isAligned) CyanSpatial else AmberOptic,
                    modifier = Modifier
                        .size(76.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .testTag("capture_shutter_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isCapturingFrame) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color.Black)
                        } else {
                            Icon(
                                Icons.Rounded.Camera,
                                contentDescription = "ثبت فریم",
                                tint = Color(0xFF002A33),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                // Finish & Stitch Panorama Button (enabled as soon as >= 1 frame is captured)
                Button(
                    onClick = { showFinishDialog = true },
                    enabled = capturedFrames.isNotEmpty() && processingProgress == null,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusSuccess,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.height(52.dp).testTag("finish_stitch_button")
                ) {
                    Icon(Icons.Rounded.Check, null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("دوخت و ذخیره")
                }
            }
        }
    }

    if (showFinishDialog) {
        SaveCapturedSceneDialog(
            tours = tours,
            initialTourId = initialTourId,
            frameCount = capturedFrames.size,
            onDismiss = { showFinishDialog = false },
            onConfirm = { tourId, newTourTitle, sceneTitle, roomTag ->
                showFinishDialog = false
                onSaveToTour(
                    tourId,
                    newTourTitle,
                    sceneTitle,
                    roomTag,
                    capturedFrames.toList(),
                    liveIso,
                    aeAwbLocked,
                    aeAwbLocked,
                    telemetryReport.stabilizationActive,
                    activePreset
                )
            }
        )
    }
}

@Composable
private fun CameraPermissionGate(
    onBack: () -> Unit,
    onRequestPermission: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                color = CyanSpatial.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Camera, null, tint = CyanSpatial, modifier = Modifier.size(36.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.camera_permission_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onRequestPermission, shape = RoundedCornerShape(14.dp)) {
                Text(stringResource(R.string.grant_camera_permission))
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onBack) { Text("بازگشت") }
        }
    }
}

@Composable
private fun SaveCapturedSceneDialog(
    tours: List<Tour>,
    initialTourId: String?,
    frameCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (tourId: String?, newTourTitle: String?, sceneTitle: String, roomTag: String) -> Unit
) {
    var selectedTourId by remember { mutableStateOf(initialTourId ?: tours.firstOrNull()?.id) }
    var createNewTour by remember { mutableStateOf(selectedTourId == null) }
    var newTourTitle by remember { mutableStateOf("تور ۳۶۰ جدید") }
    var sceneTitle by remember { mutableStateOf("صحنه ${frameCount * 30}°") }
    var roomTag by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ذخیره صحنه ۳۶۰ درجه ($frameCount فریم)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tours.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !createNewTour,
                            onClick = { createNewTour = false },
                            label = { Text("تور موجود") }
                        )
                        FilterChip(
                            selected = createNewTour,
                            onClick = { createNewTour = true },
                            label = { Text("تور جدید") }
                        )
                    }
                }
                if (createNewTour || tours.isEmpty()) {
                    OutlinedTextField(
                        value = newTourTitle,
                        onValueChange = { if (it.length <= 80) newTourTitle = it },
                        label = { Text("نام تور جدید") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tours.forEach { t ->
                            FilterChip(
                                selected = selectedTourId == t.id,
                                onClick = { selectedTourId = t.id },
                                label = { Text(t.title) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = sceneTitle,
                    onValueChange = { if (it.length <= 80) sceneTitle = it },
                    label = { Text("نام صحنه (مثلاً هال مرکزی)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = roomTag,
                    onValueChange = { if (it.length <= 40) roomTag = it },
                    label = { Text("برچسب اتاق (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetId = if (createNewTour || tours.isEmpty()) null else selectedTourId
                    val tourName = if (targetId == null) newTourTitle.trim() else null
                    onConfirm(targetId, tourName, sceneTitle.trim(), roomTag.trim())
                },
                enabled = sceneTitle.trim().isNotEmpty() && (!createNewTour || newTourTitle.trim().isNotEmpty())
            ) {
                Text("دوخت و ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Suppress("DEPRECATION")
private fun vibrateSnap(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v?.vibrate(35)
            }
        }
    } catch (_: Exception) {
    }
}
