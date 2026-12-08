package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded._360
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CameraPreset
import com.example.data.Tour
import com.example.data.TourCategory
import com.example.data.UiState
import com.example.ui.theme.AmberOptic
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.TechTelemetryStyle
import com.example.ui.theme.VioletAr
import java.io.File

@Composable
fun HomeStudioScreen(
    toursState: UiState<List<Tour>>,
    processingProgress: Float?,
    processingLabel: String,
    defaultPreset: CameraPreset,
    userName: String,
    onCreateTour: (title: String, description: String, category: TourCategory, preset: CameraPreset, onCreated: (String) -> Unit) -> Unit,
    onDeleteTour: (String) -> Unit,
    onOpenTourDetail: (String) -> Unit,
    onOpenViewer360: (String) -> Unit,
    onOpenCamera360: (String?) -> Unit,
    onOpenArMode: (String?) -> Unit,
    onImportGalleryToNewTour: (title: String, category: TourCategory, uris: List<Uri>) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<TourCategory?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var tourPendingDelete by remember { mutableStateOf<Tour?>(null) }
    var pendingGalleryUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showGalleryTourDialog by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingGalleryUris = uris
            showGalleryTourDialog = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 310.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Studio Header Banner
            item(span = { GridItemSpan(maxLineSpan) }) {
                StudioHeroHeader(
                    userName = userName,
                    tours = (toursState as? UiState.Success)?.data.orEmpty(),
                    onStartCapture = { onOpenCamera360(null) },
                    onPickGallery = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onLaunchAr = {
                        val firstTourId = (toursState as? UiState.Success)?.data?.firstOrNull()?.id
                        onOpenArMode(firstTourId)
                    }
                )
            }

            // Processing bar when stitching gallery/camera scenes
            if (processingProgress != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        color = CyanSpatial.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyanSpatial.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = processingLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = CyanSpatial
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { processingProgress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = CyanSpatial
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("همه تورها") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanSpatial.copy(alpha = 0.2f),
                            selectedLabelColor = CyanSpatial
                        )
                    )
                    TourCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = if (selectedCategory == cat) null else cat
                            },
                            label = { Text(cat.labelFa) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanSpatial.copy(alpha = 0.2f),
                                selectedLabelColor = CyanSpatial
                            )
                        )
                    }
                }
            }

            when (toursState) {
                is UiState.Loading -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CyanSpatial)
                        }
                    }
                }

                is UiState.Error -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = toursState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    val filtered = if (selectedCategory == null) {
                        toursState.data
                    } else {
                        toursState.data.filter { it.categoryEnum() == selectedCategory }
                    }

                    if (filtered.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyToursCard(
                                onCreateTour = { showCreateDialog = true },
                                onStartCamera = { onOpenCamera360(null) },
                                onImportGallery = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { tour ->
                            TourProjectCard(
                                tour = tour,
                                onOpenDetail = { onOpenTourDetail(tour.id) },
                                onOpenViewer360 = { onOpenViewer360(tour.id) },
                                onOpenAr = { onOpenArMode(tour.id) },
                                onShare = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "تور مجازی ۳۶۰ درجه «${tour.title}» (${tour.sceneCount} صحنه، ${tour.hotspotCount} نقطه تعاملی، ${tour.arPinCount} پین AR) ساخته شده با تورنگار ۳۶۰"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری تور مجازی"))
                                },
                                onDelete = { tourPendingDelete = tour }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = CyanSpatial,
            contentColor = Color(0xFF002A33),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_tour_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.create_tour))
        }
    }

    if (showCreateDialog) {
        CreateTourDialog(
            initialPreset = defaultPreset,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, desc, cat, preset ->
                showCreateDialog = false
                onCreateTour(title, desc, cat, preset) { newTourId ->
                    onOpenTourDetail(newTourId)
                }
            }
        )
    }

    if (showGalleryTourDialog) {
        QuickGalleryTourDialog(
            imageCount = pendingGalleryUris.size,
            onDismiss = {
                showGalleryTourDialog = false
                pendingGalleryUris = emptyList()
            },
            onConfirm = { title, cat ->
                val uris = pendingGalleryUris
                showGalleryTourDialog = false
                pendingGalleryUris = emptyList()
                onImportGalleryToNewTour(title, cat, uris)
            }
        )
    }

    tourPendingDelete?.let { tour ->
        AlertDialog(
            onDismissRequest = { tourPendingDelete = null },
            title = { Text("حذف تور مجازی") },
            text = { Text("آیا از حذف «${tour.title}» و تمام صحنه‌ها و پین‌های آن مطمئن هستید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTour(tour.id)
                        tourPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { tourPendingDelete = null }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun StudioHeroHeader(
    userName: String,
    tours: List<Tour>,
    onStartCapture: () -> Unit,
    onPickGallery: () -> Unit,
    onLaunchAr: () -> Unit
) {
    val totalScenes = tours.sumOf { it.sceneCount }
    val totalArPins = tours.sumOf { it.arPinCount }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
    ) {
        Box {
            Image(
                painter = painterResource(id = R.drawable.img_hero_studio),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF0B0E14).copy(alpha = 0.92f),
                                Color(0xFF0B0E14).copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (userName.isNotBlank()) "سلام، $userName" else "استودیو تورنگار ۳۶۰",
                            style = MaterialTheme.typography.titleMedium,
                            color = CyanSpatial
                        )
                        Text(
                            text = "ساخت تور مجازی و واقعیت افزوده",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${tours.size} تور",
                                style = TechTelemetryStyle,
                                color = CyanSpatial
                            )
                            Text(
                                text = "$totalScenes صحنه",
                                style = TechTelemetryStyle,
                                color = AmberOptic
                            )
                            Text(
                                text = "$totalArPins AR",
                                style = TechTelemetryStyle,
                                color = VioletAr
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Rounded.Camera,
                        label = "ثبت ۳۶۰°",
                        accent = CyanSpatial,
                        onClick = onStartCapture,
                        modifier = Modifier.weight(1f).testTag("quick_capture_360")
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "از گالری",
                        accent = AmberOptic,
                        onClick = onPickGallery,
                        modifier = Modifier.weight(1f).testTag("quick_import_gallery")
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.ViewInAr,
                        label = "نمای AR",
                        accent = VioletAr,
                        onClick = onLaunchAr,
                        modifier = Modifier.weight(1f).testTag("quick_ar_mode")
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TourProjectCard(
    tour: Tour,
    onOpenDetail: () -> Unit,
    onOpenViewer360: () -> Unit,
    onOpenAr: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("tour_card_${tour.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                val coverFile = if (tour.coverLocalPath.isNotBlank()) File(tour.coverLocalPath) else null
                if (coverFile != null && coverFile.exists()) {
                    AsyncImage(
                        model = coverFile,
                        contentDescription = tour.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_studio),
                        contentDescription = tour.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = tour.categoryEnum().labelFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanSpatial,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Tune, null, tint = AmberOptic, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = tour.cameraPresetEnum().labelFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberOptic
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف تور",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = tour.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tour.description.isNotBlank()) {
                        Text(
                            text = tour.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricBadge("${tour.sceneCount} صحنه", CyanSpatial)
                    MetricBadge("${tour.hotspotCount} نقطه", AmberOptic)
                    MetricBadge("${tour.arPinCount} AR", VioletAr)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onShare) {
                        Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onOpenAr) {
                        Icon(Icons.Rounded.ViewInAr, contentDescription = "حالت AR", tint = VioletAr)
                    }
                    Button(
                        onClick = { if (tour.sceneCount > 0) onOpenViewer360() else onOpenDetail() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanSpatial.copy(alpha = 0.18f),
                            contentColor = CyanSpatial
                        )
                    ) {
                        Icon(Icons.Rounded._360, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (tour.sceneCount > 0) "نمایش ۳۶۰°" else "ساخت صحنه")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptyToursCard(
    onCreateTour: () -> Unit,
    onStartCamera: () -> Unit,
    onImportGallery: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_tours),
                contentDescription = stringResource(R.string.empty_tours_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.empty_tours_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.empty_tours_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartCamera,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanSpatial, contentColor = Color(0xFF002A33))
                ) {
                    Icon(Icons.Rounded.Camera, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ثبت با دوربین")
                }
                OutlinedButton(
                    onClick = onImportGallery,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("از گالری")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onCreateTour) {
                Text("یا ایجاد پروژه تور خالی")
            }
        }
    }
}

@Composable
fun CreateTourDialog(
    initialPreset: CameraPreset,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String, category: TourCategory, preset: CameraPreset) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(TourCategory.ARCHITECTURE) }
    var preset by remember { mutableStateOf(initialPreset) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت تور مجازی جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("نام تور (مثلاً آپارتمان مدرن نیاوران)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tour_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 400) description = it },
                    label = { Text("توضیحات اختیاری") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("دسته‌بندی", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TourCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelFa) }
                        )
                    }
                }
                Text("پروفیل بهینه‌سازی دوربین", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CameraPreset.entries.forEach { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = { preset = p },
                            label = { Text(p.labelFa) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), description.trim(), category, preset) },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_create_tour_button")
            ) {
                Text("ایجاد تور")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
private fun QuickGalleryTourDialog(
    imageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (title: String, category: TourCategory) -> Unit
) {
    var title by remember { mutableStateOf("تور گالری ($imageCount تصویر)") }
    var category by remember { mutableStateOf(TourCategory.REAL_ESTATE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساخت تور از تصاویر گالری") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (imageCount == 1) {
                        "۱ تصویر انتخاب شد و به عنوان صحنه کروی ۳۶۰° در تور جدید آماده می‌شود."
                    } else {
                        "$imageCount تصویر انتخاب شد؛ تصاویر به صورت خودکار به هم دوخته شده و صحنه پانورامای ۳۶۰° می‌سازند."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("نام تور مجازی") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TourCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelFa) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), category) },
                enabled = title.trim().isNotEmpty()
            ) {
                Text("ساخت و پردازش")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
