package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded._360
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ArSpatialPin
import com.example.data.CameraPreset
import com.example.data.Hotspot
import com.example.data.HotspotType
import com.example.data.Tour
import com.example.data.TourCategory
import com.example.data.TourScene
import com.example.data.UiState
import com.example.ui.theme.AmberOptic
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.TechTelemetryStyle
import com.example.ui.theme.VioletAr
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TourDetailScreen(
    tour: Tour?,
    scenesState: UiState<List<TourScene>>,
    hotspotsState: UiState<List<Hotspot>>,
    arPinsState: UiState<List<ArSpatialPin>>,
    processingProgress: Float?,
    processingLabel: String,
    onBack: () -> Unit,
    onUpdateTour: (title: String, desc: String, category: TourCategory, preset: CameraPreset) -> Unit,
    onOpenCamera360: () -> Unit,
    onImportGallery: (sceneTitle: String, roomTag: String, uris: List<Uri>) -> Unit,
    onOpenViewer360: (sceneId: String?) -> Unit,
    onOpenArMode: () -> Unit,
    onDeleteScene: (String) -> Unit
) {
    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var pendingGalleryUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showAddSceneGalleryDialog by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingGalleryUris = uris
            showAddSceneGalleryDialog = true
        }
    }

    val scenes = (scenesState as? UiState.Success)?.data.orEmpty()
    val hotspots = (hotspotsState as? UiState.Success)?.data.orEmpty()
    val arPins = (arPinsState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tour?.title ?: "جزئیات تور") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت")
                    }
                },
                actions = {
                    if (tour != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "ویرایش تور")
                        }
                        IconButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "تور مجازی «${tour.title}» با ${scenes.size} صحنه ۳۶۰° و ${arPins.size} پین AR آماده بازدید است."
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری تور"))
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (processingProgress != null) {
                item {
                    Surface(
                        color = CyanSpatial.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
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
            }

            // Primary Launch Actions: 360 Viewer + AR Mode
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onOpenViewer360(scenes.firstOrNull()?.id) },
                        enabled = scenes.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanSpatial,
                            contentColor = Color(0xFF002A33)
                        ),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("open_360_viewer_btn")
                    ) {
                        Icon(Icons.Rounded._360, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("بازدید ۳۶۰°")
                    }

                    Button(
                        onClick = onOpenArMode,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VioletAr.copy(alpha = 0.22f),
                            contentColor = VioletAr
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .border(1.dp, VioletAr.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .testTag("open_ar_mode_btn")
                    ) {
                        Icon(Icons.Rounded.ViewInAr, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حالت AR (${arPins.size})")
                    }
                }
            }

            // Add Scene Actions: 360 Camera + Gallery Picker
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenCamera360,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_scene_camera_btn")
                    ) {
                        Icon(Icons.Rounded.Camera, null, tint = CyanSpatial)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ثبت صحنه ۳۶۰°")
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_scene_gallery_btn")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, null, tint = AmberOptic)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ورود از گالری")
                    }
                }
            }

            // Interactive Scene Graph Mini-Map
            if (scenes.isNotEmpty()) {
                item {
                    SceneConnectionMap(
                        scenes = scenes,
                        hotspots = hotspots,
                        onSceneClick = { onOpenViewer360(it.id) }
                    )
                }
            }

            item {
                Text(
                    text = "صحنه‌های تور (${scenes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (scenes.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded._360,
                                contentDescription = null,
                                tint = CyanSpatial,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "هنوز صحنه‌ای ثبت نشده است",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "با دوربین گوشی یک پانورامای ۳۶۰° بگیرید یا از عکس‌های از پیش گرفته شده صحنه بسازید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(scenes, key = { it.id }) { scene ->
                    val sceneHotspotCount = hotspots.count { it.sceneId == scene.id }
                    SceneItemCard(
                        scene = scene,
                        hotspotCount = sceneHotspotCount,
                        onOpen = { onOpenViewer360(scene.id) },
                        onDelete = { onDeleteScene(scene.id) }
                    )
                }
            }
        }
    }

    if (showEditDialog && tour != null) {
        EditTourDialog(
            tour = tour,
            onDismiss = { showEditDialog = false },
            onConfirm = { title, desc, cat, preset ->
                showEditDialog = false
                onUpdateTour(title, desc, cat, preset)
            }
        )
    }

    if (showAddSceneGalleryDialog) {
        AddGallerySceneDialog(
            imageCount = pendingGalleryUris.size,
            onDismiss = {
                showAddSceneGalleryDialog = false
                pendingGalleryUris = emptyList()
            },
            onConfirm = { sceneTitle, roomTag ->
                val uris = pendingGalleryUris
                showAddSceneGalleryDialog = false
                pendingGalleryUris = emptyList()
                onImportGallery(sceneTitle, roomTag, uris)
            }
        )
    }
}

@Composable
private fun SceneConnectionMap(
    scenes: List<TourScene>,
    hotspots: List<Hotspot>,
    onSceneClick: (TourScene) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("نقشه ارتباط صحنه‌ها", style = MaterialTheme.typography.titleSmall, color = CyanSpatial)
                val portalCount = hotspots.count { it.typeEnum() == HotspotType.PORTAL }
                Text("$portalCount دروازه اتصال", style = TechTelemetryStyle, color = AmberOptic)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0E16))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rx = size.width * 0.34f
                    val ry = size.height * 0.31f

                    // Subtle radar rings
                    drawCircle(
                        color = CyanSpatial.copy(alpha = 0.08f),
                        radius = ry,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5f)
                    )

                    val positions = scenes.mapIndexed { idx, scene ->
                        val angle = (idx.toDouble() / scenes.size.coerceAtLeast(1)) * 2.0 * PI - PI / 2.0
                        val px = if (scenes.size == 1) cx else cx + (rx * cos(angle)).toFloat()
                        val py = if (scenes.size == 1) cy else cy + (ry * sin(angle)).toFloat()
                        scene.id to Offset(px, py)
                    }.toMap()

                    // Draw portal links
                    hotspots.filter { it.typeEnum() == HotspotType.PORTAL }.forEach { hs ->
                        val start = positions[hs.sceneId]
                        val end = positions[hs.targetSceneId]
                        if (start != null && end != null) {
                            drawLine(
                                color = AmberOptic.copy(alpha = 0.7f),
                                start = start,
                                end = end,
                                strokeWidth = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        }
                    }

                    // Draw nodes
                    scenes.forEach { scene ->
                        val pos = positions[scene.id] ?: return@forEach
                        drawCircle(color = CyanSpatial.copy(alpha = 0.25f), radius = 20f, center = pos)
                        drawCircle(color = CyanSpatial, radius = 9f, center = pos)
                    }
                }

                // Interactive scene pills along bottom
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    scenes.take(4).forEachIndexed { idx, scene ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { onSceneClick(scene) }
                        ) {
                            Text(
                                text = "${idx + 1}. ${scene.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneItemCard(
    scene: TourScene,
    hotspotCount: Int,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = File(scene.localImagePath),
                contentDescription = scene.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(scene.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = buildString {
                        append(scene.sourceTypeEnum().labelFa)
                        if (scene.roomTag.isNotBlank()) append(" • ${scene.roomTag}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanSpatial
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = AmberOptic.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "$hotspotCount نقطه",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberOptic,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (scene.exposureLocked || scene.stabilizationEnabled) {
                        Surface(
                            color = CyanSpatial.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ISO ${scene.captureIso} • AE/AWB",
                                style = TechTelemetryStyle,
                                color = CyanSpatial,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف صحنه", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EditTourDialog(
    tour: Tour,
    onDismiss: () -> Unit,
    onConfirm: (title: String, desc: String, category: TourCategory, preset: CameraPreset) -> Unit
) {
    var title by remember { mutableStateOf(tour.title) }
    var desc by remember { mutableStateOf(tour.description) }
    var category by remember { mutableStateOf(tour.categoryEnum()) }
    var preset by remember { mutableStateOf(tour.cameraPresetEnum()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش تور") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("نام تور") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { if (it.length <= 400) desc = it },
                    label = { Text("توضیحات") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), desc.trim(), category, preset) },
                enabled = title.trim().isNotEmpty()
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
private fun AddGallerySceneDialog(
    imageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (sceneTitle: String, roomTag: String) -> Unit
) {
    var title by remember { mutableStateOf("صحنه گالری") }
    var roomTag by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن صحنه از گالری ($imageCount تصویر)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("نام صحنه (مثلاً سالن پذیرایی)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = roomTag,
                    onValueChange = { if (it.length <= 40) roomTag = it },
                    label = { Text("برچسب فضا (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), roomTag.trim()) },
                enabled = title.trim().isNotEmpty()
            ) {
                Text("ساخت صحنه")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
