package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded._360
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.CameraOptimizer
import com.example.camera.DeviceOrientation
import com.example.camera.OrientationSensorManager
import com.example.data.ArPinType
import com.example.data.ArSpatialPin
import com.example.data.CameraPreset
import com.example.data.Tour
import com.example.data.TourScene
import com.example.ui.theme.AmberOptic
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TechTelemetryStyle
import com.example.ui.theme.VioletAr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ArPortalScreen(
    tours: List<Tour>,
    selectedTourId: String?,
    scenes: List<TourScene>,
    arPins: List<ArSpatialPin>,
    onSelectTour: (String) -> Unit,
    onBack: () -> Unit,
    onEnterScene360: (tourId: String, sceneId: String?) -> Unit,
    onAddArPin: (
        tourId: String,
        linkedSceneId: String,
        title: String,
        note: String,
        pinType: ArPinType,
        azimuthDeg: Double,
        elevationDeg: Double,
        distanceMeters: Double
    ) -> Unit,
    onDeleteArPin: (tourId: String, pinId: String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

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

    val activeTour = tours.firstOrNull { it.id == selectedTourId } ?: tours.firstOrNull()
    LaunchedEffect(activeTour?.id) {
        if (activeTour != null && selectedTourId != activeTour.id) {
            onSelectTour(activeTour.id)
        }
    }

    val sensorManager = remember { OrientationSensorManager(context) }
    val orientation by sensorManager.observeOrientation()
        .collectAsStateWithLifecycle(initialValue = DeviceOrientation())

    // Touch pan offset allows full 360 AR exploration even on devices/emulators without live gyro
    var touchYawOffset by remember { mutableFloatStateOf(0f) }
    var touchPitchOffset by remember { mutableFloatStateOf(0f) }

    val effectiveAzimuth = ((orientation.azimuthDeg + touchYawOffset) % 360f + 360f) % 360f
    val effectiveElevation = (orientation.pitchDeg + touchPitchOffset).coerceIn(-65f, 65f)

    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var showAddPinDialog by remember { mutableStateOf(false) }
    var inspectedPin by remember { mutableStateOf<ArSpatialPin?>(null) }

    val previewView = remember { PreviewView(context) }

    if (hasCameraPermission) {
        DisposableEffect(lifecycleOwner) {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val listener = Runnable {
                try {
                    val provider = providerFuture.get()
                    provider.unbindAll()
                    val selector = CameraOptimizer.selectBestRearCamera(provider)
                    val preview = CameraOptimizer.buildOptimizedPreview(
                        preset = CameraPreset.AUTO_PRO,
                        autoOptimize = true,
                        lockAeAwb = false
                    ).apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                } catch (e: Exception) {
                    Log.e("ArPortalScreen", "AR Camera bind failed", e)
                }
            }
            providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
            onDispose {
                try {
                    if (providerFuture.isDone) providerFuture.get().unbindAll()
                } catch (_: Exception) {
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080B12))
            .onSizeChanged { viewSize = it }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    touchYawOffset = (touchYawOffset - dragAmount.x * 0.22f) % 360f
                    touchPitchOffset = (touchPitchOffset + dragAmount.y * 0.18f).coerceIn(-45f, 45f)
                }
            }
    ) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_ar_portal_guide),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle spatial horizon reticle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawCircle(
                color = VioletAr.copy(alpha = 0.45f),
                radius = 44f,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f)
            )
            drawCircle(color = CyanSpatial, radius = 5f, center = Offset(cx, cy))
        }

        // Project AR Spatial Pins onto live camera view
        val vw = viewSize.width.toFloat()
        val vh = viewSize.height.toFloat()
        if (vw > 0f && vh > 0f) {
            val hFov = 68f
            val vFov = 54f
            arPins.forEach { pin ->
                val dYaw = OrientationSensorManager.shortestAngleDeltaDeg(
                    effectiveAzimuth,
                    pin.azimuthDeg.toFloat()
                )
                val dPitch = pin.elevationDeg.toFloat() - effectiveElevation

                if (abs(dYaw) <= hFov * 0.72f && abs(dPitch) <= vFov * 0.75f) {
                    val x = (0.5f + dYaw / hFov) * vw
                    val y = (0.5f - dPitch / vFov) * vh
                    val depthScale = (3.5f / pin.distanceMeters.toFloat().coerceAtLeast(1.2f)).coerceIn(0.75f, 1.25f)

                    val accent = when (pin.pinTypeEnum()) {
                        ArPinType.PORTAL -> CyanSpatial
                        ArPinType.INFO -> AmberOptic
                        ArPinType.MEASUREMENT -> StatusSuccess
                        ArPinType.LANDMARK -> VioletAr
                    }
                    val icon = when (pin.pinTypeEnum()) {
                        ArPinType.PORTAL -> Icons.Rounded._360
                        ArPinType.INFO -> Icons.Rounded.Info
                        ArPinType.MEASUREMENT -> Icons.Rounded.Straighten
                        ArPinType.LANDMARK -> Icons.Rounded.LocationOn
                    }

                    Surface(
                        onClick = {
                            if (pin.pinTypeEnum() == ArPinType.PORTAL &&
                                activeTour != null &&
                                pin.linkedSceneId.isNotBlank()
                            ) {
                                onEnterScene360(activeTour.id, pin.linkedSceneId)
                            } else {
                                inspectedPin = pin
                            }
                        },
                        color = Color(0xFF0E131E).copy(alpha = 0.88f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .offset {
                                val halfW = with(density) { 68.dp.roundToPx() }
                                val halfH = with(density) { 30.dp.roundToPx() }
                                IntOffset(x.roundToInt() - halfW, y.roundToInt() - halfH)
                            }
                            .scale(depthScale)
                            .border(1.8.dp, accent, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(icon, contentDescription = pin.title, tint = accent, modifier = Modifier.size(18.dp))
                                Text(pin.title, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                            Text(
                                text = "${"%.1f".format(pin.distanceMeters)}m • ${pin.pinTypeEnum().labelFa}",
                                style = TechTelemetryStyle,
                                color = accent
                            )
                        }
                    }
                }
            }
        }

        // Top AR HUD: Back + Tour Picker + 360° Mini Radar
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
                Surface(color = Color.Black.copy(alpha = 0.65f), shape = CircleShape) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ar_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = Color.White)
                    }
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.border(1.dp, VioletAr.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ViewInAr, null, tint = VioletAr, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${effectiveAzimuth.roundToInt()}° | ${arPins.size} پین AR",
                            style = TechTelemetryStyle,
                            color = Color.White
                        )
                    }
                }

                // 360° Mini Radar
                ArCompassRadar(
                    currentAzimuth = effectiveAzimuth,
                    pins = arPins
                )
            }

            if (tours.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tours.forEach { t ->
                        FilterChip(
                            selected = activeTour?.id == t.id,
                            onClick = { onSelectTour(t.id) },
                            label = { Text(t.title) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.65f),
                                labelColor = Color.White,
                                selectedContainerColor = VioletAr.copy(alpha = 0.35f),
                                selectedLabelColor = VioletAr
                            )
                        )
                    }
                }
            }

            if (!hasCameraPermission) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color.Black.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "برای نمای دوربین زنده AR دسترسی دوربین را فعال کنید",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text(stringResource(R.string.grant_camera_permission), color = CyanSpatial)
                        }
                    }
                }
            }
        }

        // Bottom Controls & Inspected Pin Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = inspectedPin != null) {
                inspectedPin?.let { pin ->
                    Surface(
                        color = Color(0xFF121722).copy(alpha = 0.95f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .border(1.dp, VioletAr.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pin.title, style = MaterialTheme.typography.titleMedium, color = VioletAr)
                                Row {
                                    if (activeTour != null) {
                                        IconButton(
                                            onClick = {
                                                onDeleteArPin(activeTour.id, pin.id)
                                                inspectedPin = null
                                            }
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, "حذف", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    IconButton(onClick = { inspectedPin = null }) {
                                        Icon(Icons.Rounded.Close, "بستن", tint = Color.White)
                                    }
                                }
                            }
                            if (pin.note.isNotBlank()) {
                                Text(pin.note, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            }
                            if (activeTour != null && pin.linkedSceneId.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onEnterScene360(activeTour.id, pin.linkedSceneId) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CyanSpatial, contentColor = Color(0xFF002A33))
                                ) {
                                    Icon(Icons.Rounded._360, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ورود به صحنه ۳۶۰° متصل")
                                }
                            }
                        }
                    }
                }
            }

            if (activeTour == null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "برای افزودن پین‌های AR ابتدا یک تور مجازی بسازید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Button(
                    onClick = { showAddPinDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VioletAr,
                        contentColor = Color(0xFF1E0B4B)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("place_ar_pin_button")
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("نصب پین واقعیت افزوده در این نقطه")
                }
            }
        }
    }

    if (showAddPinDialog && activeTour != null) {
        AddArPinDialog(
            scenes = scenes,
            azimuthDeg = effectiveAzimuth.toDouble(),
            elevationDeg = effectiveElevation.toDouble(),
            onDismiss = { showAddPinDialog = false },
            onConfirm = { title, note, type, linkedSceneId, distance ->
                showAddPinDialog = false
                onAddArPin(
                    activeTour.id,
                    linkedSceneId,
                    title,
                    note,
                    type,
                    effectiveAzimuth.toDouble(),
                    effectiveElevation.toDouble(),
                    distance
                )
            }
        )
    }
}

@Composable
private fun ArCompassRadar(
    currentAzimuth: Float,
    pins: List<ArSpatialPin>
) {
    Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = CircleShape,
        modifier = Modifier
            .size(64.dp)
            .border(1.dp, CyanSpatial.copy(alpha = 0.5f), CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f

            drawCircle(color = CyanSpatial.copy(alpha = 0.25f), radius = r, style = Stroke(1.5f))
            drawCircle(color = CyanSpatial.copy(alpha = 0.15f), radius = r * 0.5f, style = Stroke(1f))

            // Heading cone pointing up
            drawLine(color = CyanSpatial, start = Offset(cx, cy), end = Offset(cx, cy - r * 0.85f), strokeWidth = 2.5f)

            pins.forEach { pin ->
                val relDeg = OrientationSensorManager.shortestAngleDeltaDeg(currentAzimuth, pin.azimuthDeg.toFloat())
                val rad = Math.toRadians(relDeg.toDouble() - 90.0)
                val distRatio = (pin.distanceMeters.toFloat() / 15f).coerceIn(0.25f, 0.9f)
                val px = cx + (r * distRatio * cos(rad)).toFloat()
                val py = cy + (r * distRatio * sin(rad)).toFloat()
                drawCircle(color = VioletAr, radius = 4.5f, center = Offset(px, py))
            }
        }
    }
}

@Composable
private fun AddArPinDialog(
    scenes: List<TourScene>,
    azimuthDeg: Double,
    elevationDeg: Double,
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String, type: ArPinType, linkedSceneId: String, distance: Double) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(if (scenes.isNotEmpty()) ArPinType.PORTAL else ArPinType.INFO) }
    var linkedSceneId by remember { mutableStateOf(scenes.firstOrNull()?.id.orEmpty()) }
    var distanceMeters by remember { mutableFloatStateOf(2.2f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("نصب پین AR (${azimuthDeg.roundToInt()}°, ${elevationDeg.roundToInt()}°)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArPinType.entries.forEach { pt ->
                        FilterChip(
                            selected = type == pt,
                            onClick = { type = pt },
                            label = { Text(pt.labelFa) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 60) title = it },
                    label = { Text("عنوان پین AR") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 250) note = it },
                    label = { Text("توضیحات یا اندازه فضایی") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == ArPinType.PORTAL && scenes.isNotEmpty()) {
                    Text("اتصال به صحنه ۳۶۰°:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scenes.forEach { s ->
                            FilterChip(
                                selected = linkedSceneId == s.id,
                                onClick = { linkedSceneId = s.id },
                                label = { Text(s.title) }
                            )
                        }
                    }
                }
                Text("فاصله تقریبی: ${"%.1f".format(distanceMeters)} متر", style = TechTelemetryStyle, color = VioletAr)
                Slider(
                    value = distanceMeters,
                    onValueChange = { distanceMeters = it },
                    valueRange = 0.5f..15f
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val linked = if (type == ArPinType.PORTAL) linkedSceneId else ""
                    onConfirm(title.trim(), note.trim(), type, linked, distanceMeters.toDouble())
                },
                enabled = title.trim().isNotEmpty()
            ) {
                Text("نصب پین")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
