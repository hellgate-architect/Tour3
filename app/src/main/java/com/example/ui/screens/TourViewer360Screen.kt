package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.camera.DeviceOrientation
import com.example.camera.OrientationSensorManager
import com.example.camera.PanoramaGLSurfaceView
import com.example.data.Hotspot
import com.example.data.HotspotType
import com.example.data.TourScene
import com.example.ui.theme.AmberOptic
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.TechTelemetryStyle
import com.example.ui.theme.VioletAr
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@Composable
fun TourViewer360Screen(
    tourTitle: String,
    scenes: List<TourScene>,
    hotspots: List<Hotspot>,
    initialSceneId: String?,
    gyroDefaultEnabled: Boolean,
    onBack: () -> Unit,
    onOpenArMode: () -> Unit,
    onAddHotspot: (
        sceneId: String,
        type: HotspotType,
        label: String,
        detailText: String,
        targetSceneId: String,
        yawDeg: Double,
        pitchDeg: Double,
        arDistanceMeters: Double
    ) -> Unit,
    onDeleteHotspot: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var activeSceneId by remember(scenes, initialSceneId) {
        mutableStateOf(
            scenes.firstOrNull { it.id == initialSceneId }?.id ?: scenes.firstOrNull()?.id.orEmpty()
        )
    }
    val activeScene = scenes.firstOrNull { it.id == activeSceneId } ?: scenes.firstOrNull()

    var gyroEnabled by remember { mutableStateOf(gyroDefaultEnabled) }
    var vrSplitEnabled by remember { mutableStateOf(false) }
    var autoRotateEnabled by remember { mutableStateOf(false) }
    var placingHotspotMode by remember { mutableStateOf(false) }
    var showAddHotspotDialog by remember { mutableStateOf(false) }
    var inspectedHotspot by remember { mutableStateOf<Hotspot?>(null) }

    var currentYaw by remember { mutableFloatStateOf(0f) }
    var currentPitch by remember { mutableFloatStateOf(0f) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var tickCounter by remember { mutableStateOf(0L) }

    val glView = remember {
        PanoramaGLSurfaceView(context).apply {
            onOrientationChanged = { yaw, pitch ->
                currentYaw = yaw
                currentPitch = pitch
            }
        }
    }

    val sensorManager = remember { OrientationSensorManager(context) }
    val orientation by sensorManager.observeOrientation()
        .collectAsStateWithLifecycle(initialValue = DeviceOrientation())

    var prevSensorAzimuth by remember { mutableStateOf<Float?>(null) }
    var prevSensorPitch by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(orientation, gyroEnabled) {
        if (gyroEnabled && orientation.hasHardwareSensor) {
            val prevAz = prevSensorAzimuth
            val prevPi = prevSensorPitch
            if (prevAz != null && prevPi != null) {
                val dYaw = OrientationSensorManager.shortestAngleDeltaDeg(prevAz, orientation.azimuthDeg)
                val dPitch = orientation.pitchDeg - prevPi
                glView.setGyroDelta(dYaw, dPitch)
            }
            prevSensorAzimuth = orientation.azimuthDeg
            prevSensorPitch = orientation.pitchDeg
        } else {
            prevSensorAzimuth = null
            prevSensorPitch = null
        }
    }

    LaunchedEffect(activeScene?.localImagePath) {
        activeScene?.let { scene ->
            glView.loadPanoramaFile(scene.localImagePath)
            glView.setOrientation(scene.initialYawDeg.toFloat(), scene.initialPitchDeg.toFloat())
            currentYaw = scene.initialYawDeg.toFloat()
            currentPitch = scene.initialPitchDeg.toFloat()
        }
    }

    LaunchedEffect(vrSplitEnabled) { glView.setVrSplitMode(vrSplitEnabled) }
    LaunchedEffect(autoRotateEnabled) { glView.setAutoRotate(autoRotateEnabled) }

    // 30fps projection sync tick for hotspots during auto-rotate or pan
    LaunchedEffect(Unit) {
        while (true) {
            tickCounter++
            currentYaw = glView.getCurrentYaw()
            currentPitch = glView.getCurrentPitch()
            delay(33L)
        }
    }

    DisposableEffect(Unit) {
        onDispose { glView.onPause() }
    }

    val sceneHotspots = hotspots.filter { it.sceneId == activeScene?.id }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewSize = it }
    ) {
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        // Projected 3D Spherical Hotspots Overlay
        val vw = viewSize.width.toFloat()
        val vh = viewSize.height.toFloat()
        if (vw > 0f && vh > 0f && !vrSplitEnabled) {
            // Read tickCounter so Compose updates marker coordinates smoothly
            @Suppress("UNUSED_EXPRESSION")
            tickCounter
            sceneHotspots.forEach { hs ->
                val proj = glView.projectSphericalToScreen(
                    hs.yawDeg.toFloat(),
                    hs.pitchDeg.toFloat(),
                    vw,
                    vh
                )
                if (proj.isVisible) {
                    val accent = when (hs.typeEnum()) {
                        HotspotType.PORTAL -> CyanSpatial
                        HotspotType.INFO -> AmberOptic
                        HotspotType.AR_OBJECT -> VioletAr
                        HotspotType.HIGHLIGHT -> Color(0xFF10B981)
                    }
                    val icon = when (hs.typeEnum()) {
                        HotspotType.PORTAL -> Icons.Rounded.NearMe
                        HotspotType.INFO -> Icons.Rounded.Info
                        HotspotType.AR_OBJECT -> Icons.Rounded.ViewInAr
                        HotspotType.HIGHLIGHT -> Icons.Rounded.Explore
                    }
                    Surface(
                        onClick = {
                            if (hs.typeEnum() == HotspotType.PORTAL && hs.targetSceneId.isNotBlank()) {
                                val targetExists = scenes.any { it.id == hs.targetSceneId }
                                if (targetExists) {
                                    activeSceneId = hs.targetSceneId
                                } else {
                                    inspectedHotspot = hs
                                }
                            } else {
                                inspectedHotspot = hs
                            }
                        },
                        color = Color(0xFF0B0E14).copy(alpha = 0.84f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .offset {
                                val halfW = with(density) { 56.dp.roundToPx() }
                                val halfH = with(density) { 20.dp.roundToPx() }
                                IntOffset(proj.x.roundToInt() - halfW, proj.y.roundToInt() - halfH)
                            }
                            .border(1.5.dp, accent, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(icon, contentDescription = hs.label, tint = accent, modifier = Modifier.size(16.dp))
                            Text(hs.label, style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }
        }

        // Crosshair when placing a new hotspot
        if (placingHotspotMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(58.dp)
                    .border(2.dp, AmberOptic, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(AmberOptic))
            }
        }

        // Top HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = Color.Black.copy(alpha = 0.65f), shape = CircleShape) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("viewer_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = Color.White)
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = activeScene?.title ?: tourTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "YAW ${currentYaw.roundToInt()}° • PITCH ${currentPitch.roundToInt()}°",
                        style = TechTelemetryStyle,
                        color = CyanSpatial
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(color = Color.Black.copy(alpha = 0.65f), shape = CircleShape) {
                    IconButton(onClick = onOpenArMode) {
                        Icon(Icons.Rounded.ViewInAr, contentDescription = "نمای AR", tint = VioletAr)
                    }
                }
            }
        }

        // Bottom Controls & Scene Strip
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 10.dp)
        ) {
            // Inspected Hotspot Detail Sheet
            AnimatedVisibility(visible = inspectedHotspot != null) {
                inspectedHotspot?.let { hs ->
                    Surface(
                        color = Color(0xFF121722).copy(alpha = 0.96f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .border(1.dp, CyanSpatial.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(hs.label, style = MaterialTheme.typography.titleMedium, color = CyanSpatial)
                                Row {
                                    IconButton(
                                        onClick = {
                                            onDeleteHotspot(hs.id)
                                            inspectedHotspot = null
                                        }
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                                    }
                                    IconButton(onClick = { inspectedHotspot = null }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "بستن", tint = Color.White)
                                    }
                                }
                            }
                            if (hs.detailText.isNotBlank()) {
                                Text(hs.detailText, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            }
                            Text(
                                text = "${hs.typeEnum().labelFa} • فاصله AR: ${"%.1f".format(hs.arDistanceMeters)}m",
                                style = TechTelemetryStyle,
                                color = AmberOptic,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            // Action Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ViewerToolChip(
                    icon = Icons.Rounded.AddLocationAlt,
                    label = if (placingHotspotMode) "ثبت همین نقطه" else "افزودن نقطه تعاملی",
                    active = placingHotspotMode,
                    accent = AmberOptic,
                    onClick = {
                        if (placingHotspotMode) {
                            showAddHotspotDialog = true
                        } else {
                            placingHotspotMode = true
                        }
                    }
                )
                if (placingHotspotMode) {
                    ViewerToolChip(
                        icon = Icons.Rounded.Close,
                        label = "لغو",
                        active = false,
                        accent = Color.White,
                        onClick = { placingHotspotMode = false }
                    )
                }
                ViewerToolChip(
                    icon = Icons.Rounded.ScreenRotation,
                    label = "ژیروسکوپ",
                    active = gyroEnabled,
                    accent = CyanSpatial,
                    onClick = { gyroEnabled = !gyroEnabled }
                )
                ViewerToolChip(
                    icon = Icons.Rounded.Visibility,
                    label = "حالت VR",
                    active = vrSplitEnabled,
                    accent = VioletAr,
                    onClick = { vrSplitEnabled = !vrSplitEnabled }
                )
                ViewerToolChip(
                    icon = Icons.Rounded.AutoMode,
                    label = "چرخش خودکار",
                    active = autoRotateEnabled,
                    accent = CyanSpatial,
                    onClick = { autoRotateEnabled = !autoRotateEnabled }
                )
            }

            // Bottom Scene Switcher Strip
            if (scenes.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(scenes, key = { it.id }) { scene ->
                        val selected = scene.id == activeScene?.id
                        Surface(
                            color = if (selected) CyanSpatial.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .border(
                                    1.5.dp,
                                    if (selected) CyanSpatial else Color.White.copy(alpha = 0.2f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { activeSceneId = scene.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = File(scene.localImagePath),
                                    contentDescription = scene.title,
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = scene.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddHotspotDialog && activeScene != null) {
        AddHotspotDialog(
            scenes = scenes.filter { it.id != activeScene.id },
            yawDeg = currentYaw.toDouble(),
            pitchDeg = currentPitch.toDouble(),
            onDismiss = {
                showAddHotspotDialog = false
                placingHotspotMode = false
            },
            onConfirm = { type, label, detail, targetSceneId, distance ->
                showAddHotspotDialog = false
                placingHotspotMode = false
                onAddHotspot(
                    activeScene.id,
                    type,
                    label,
                    detail,
                    targetSceneId,
                    currentYaw.toDouble(),
                    currentPitch.toDouble(),
                    distance
                )
            }
        )
    }
}

@Composable
private fun ViewerToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) accent.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.68f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.border(
            1.dp,
            if (active) accent else Color.White.copy(alpha = 0.2f),
            RoundedCornerShape(14.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun AddHotspotDialog(
    scenes: List<TourScene>,
    yawDeg: Double,
    pitchDeg: Double,
    onDismiss: () -> Unit,
    onConfirm: (type: HotspotType, label: String, detail: String, targetSceneId: String, distance: Double) -> Unit
) {
    var type by remember { mutableStateOf(if (scenes.isNotEmpty()) HotspotType.PORTAL else HotspotType.INFO) }
    var label by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var targetSceneId by remember { mutableStateOf(scenes.firstOrNull()?.id.orEmpty()) }
    var distanceMeters by remember { mutableFloatStateOf(2.5f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن نقطه تعاملی (${yawDeg.roundToInt()}°, ${pitchDeg.roundToInt()}°)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HotspotType.entries.forEach { ht ->
                        FilterChip(
                            selected = type == ht,
                            onClick = { type = ht },
                            label = { Text(ht.labelFa) }
                        )
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 60) label = it },
                    label = { Text("عنوان نقطه (مثلاً درب تراس)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = detail,
                    onValueChange = { if (it.length <= 300) detail = it },
                    label = { Text("توضیحات کارت") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == HotspotType.PORTAL && scenes.isNotEmpty()) {
                    Text("صحنه مقصد:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scenes.forEach { s ->
                            FilterChip(
                                selected = targetSceneId == s.id,
                                onClick = { targetSceneId = s.id },
                                label = { Text(s.title) }
                            )
                        }
                    }
                }
                Text("فاصله عمق AR: ${"%.1f".format(distanceMeters)} متر", style = TechTelemetryStyle, color = CyanSpatial)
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
                    val resolvedTarget = if (type == HotspotType.PORTAL) targetSceneId else ""
                    onConfirm(type, label.trim(), detail.trim(), resolvedTarget, distanceMeters.toDouble())
                },
                enabled = label.trim().isNotEmpty()
            ) {
                Text("ثبت نقطه")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
