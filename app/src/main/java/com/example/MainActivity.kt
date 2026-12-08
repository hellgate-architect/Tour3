package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.AuthScreen
import com.example.data.CameraPreset
import com.example.data.PreferencesRepository
import com.example.data.TourRepository
import com.example.data.UiState
import com.example.ui.screens.ArPortalScreen
import com.example.ui.screens.Capture360Screen
import com.example.ui.screens.HomeStudioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TourDetailScreen
import com.example.ui.screens.TourViewer360Screen
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.TourNegarTheme
import com.example.ui.viewmodel.TourStudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_HOME = "home"
private const val ROUTE_CAMERA = "camera"
private const val ROUTE_AR = "ar"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_DETAIL = "detail/{tourId}"
private const val ROUTE_VIEWER = "viewer/{tourId}?sceneId={sceneId}"

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        TourNegarTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            TourStudioShell(
                currentUserId = uid,
                userEmail = user.email.orEmpty(),
                userName = user.displayName.orEmpty()
            )
        }
    }
}

@Composable
private fun TourStudioShell(
    currentUserId: String,
    userEmail: String,
    userName: String
) {
    val viewModel: TourStudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TourStudioViewModel(
                    repository = TourRepository(db),
                    preferencesRepository = PreferencesRepository(app.applicationContext),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val toursState by viewModel.toursState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val hotspotsState by viewModel.hotspotsState.collectAsStateWithLifecycle()
    val arPinsState by viewModel.arPinsState.collectAsStateWithLifecycle()
    val selectedTourId by viewModel.selectedTourId.collectAsStateWithLifecycle()
    val processingProgress by viewModel.processingProgress.collectAsStateWithLifecycle()
    val processingLabel by viewModel.processingLabel.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topDestinations = remember {
        listOf(
            TopDestination(ROUTE_HOME, R.string.nav_studio, Icons.Rounded.Collections, "nav_home"),
            TopDestination(ROUTE_CAMERA, R.string.nav_camera, Icons.Rounded.Camera, "nav_camera"),
            TopDestination(ROUTE_AR, R.string.nav_ar, Icons.Rounded.ViewInAr, "nav_ar"),
            TopDestination(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, "nav_settings")
        )
    }

    // Hide bottom bar on full-screen immersive routes (Camera, AR, 360 Viewer)
    val showNavigationChrome = currentRoute == ROUTE_HOME || currentRoute == ROUTE_SETTINGS

    val tours = (toursState as? UiState.Success)?.data.orEmpty()
    val scenes = (scenesState as? UiState.Success)?.data.orEmpty()
    val hotspots = (hotspotsState as? UiState.Success)?.data.orEmpty()
    val arPins = (arPinsState as? UiState.Success)?.data.orEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current

    TourNegarTheme(darkTheme = preferences.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = if (showNavigationChrome) WindowInsets.safeDrawing else WindowInsets(0.dp),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (showNavigationChrome && !useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(dest.icon, contentDescription = stringResource(dest.labelRes))
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CyanSpatial,
                                        selectedTextColor = CyanSpatial,
                                        indicatorColor = CyanSpatial.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showNavigationChrome && useNavRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(dest.icon, contentDescription = stringResource(dest.labelRes))
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CyanSpatial,
                                        selectedTextColor = CyanSpatial,
                                        indicatorColor = CyanSpatial.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_HOME
                        ) {
                            composable(ROUTE_HOME) {
                                HomeStudioScreen(
                                    toursState = toursState,
                                    processingProgress = processingProgress,
                                    processingLabel = processingLabel,
                                    defaultPreset = preferences.defaultCameraPreset,
                                    userName = userName,
                                    onCreateTour = { title, desc, cat, preset, onCreated ->
                                        viewModel.createTour(title, desc, cat, preset, onCreated)
                                    },
                                    onDeleteTour = { viewModel.deleteTour(it) },
                                    onOpenTourDetail = { tourId ->
                                        viewModel.selectTour(tourId)
                                        navController.navigate("detail/$tourId")
                                    },
                                    onOpenViewer360 = { tourId ->
                                        viewModel.selectTour(tourId)
                                        navController.navigate("viewer/$tourId")
                                    },
                                    onOpenCamera360 = { tourId ->
                                        if (tourId != null) viewModel.selectTour(tourId)
                                        navController.navigate(ROUTE_CAMERA)
                                    },
                                    onOpenArMode = { tourId ->
                                        if (tourId != null) viewModel.selectTour(tourId)
                                        navController.navigate(ROUTE_AR)
                                    },
                                    onImportGalleryToNewTour = { title, category, uris ->
                                        viewModel.createTour(
                                            title = title,
                                            description = "ساخته شده از ${uris.size} تصویر گالری",
                                            category = category,
                                            cameraPreset = preferences.defaultCameraPreset
                                        ) { newTourId ->
                                            viewModel.importGalleryImagesAsScene(
                                                context = context,
                                                tourId = newTourId,
                                                sceneTitle = "صحنه ۱",
                                                roomTag = "",
                                                uris = uris
                                            ) {
                                                navController.navigate("detail/$newTourId")
                                            }
                                        }
                                    }
                                )
                            }

                            composable(
                                route = ROUTE_DETAIL,
                                arguments = listOf(navArgument("tourId") { type = NavType.StringType })
                            ) { entry ->
                                val tourId = entry.arguments?.getString("tourId").orEmpty()
                                LaunchedEffect(tourId) {
                                    viewModel.selectTour(tourId)
                                }
                                val tour = tours.firstOrNull { it.id == tourId }
                                TourDetailScreen(
                                    tour = tour,
                                    scenesState = scenesState,
                                    hotspotsState = hotspotsState,
                                    arPinsState = arPinsState,
                                    processingProgress = processingProgress,
                                    processingLabel = processingLabel,
                                    onBack = { navController.popBackStack() },
                                    onUpdateTour = { title, desc, cat, preset ->
                                        viewModel.updateTour(tourId, title, desc, cat, preset)
                                    },
                                    onOpenCamera360 = {
                                        viewModel.selectTour(tourId)
                                        navController.navigate(ROUTE_CAMERA)
                                    },
                                    onImportGallery = { sceneTitle, roomTag, uris ->
                                        viewModel.importGalleryImagesAsScene(
                                            context = context,
                                            tourId = tourId,
                                            sceneTitle = sceneTitle,
                                            roomTag = roomTag,
                                            uris = uris
                                        )
                                    },
                                    onOpenViewer360 = { sceneId ->
                                        val route = if (sceneId != null) {
                                            "viewer/$tourId?sceneId=$sceneId"
                                        } else {
                                            "viewer/$tourId"
                                        }
                                        navController.navigate(route)
                                    },
                                    onOpenArMode = {
                                        viewModel.selectTour(tourId)
                                        navController.navigate(ROUTE_AR)
                                    },
                                    onDeleteScene = { sceneId ->
                                        viewModel.deleteScene(tourId, sceneId)
                                    }
                                )
                            }

                            composable(ROUTE_CAMERA) {
                                Capture360Screen(
                                    tours = tours,
                                    initialTourId = selectedTourId,
                                    defaultPreset = preferences.defaultCameraPreset,
                                    autoOptimizeDefault = preferences.autoOptimizeCamera,
                                    gridOverlayDefault = preferences.gridOverlayEnabled,
                                    hapticSnapEnabled = preferences.hapticSnapFeedback,
                                    processingProgress = processingProgress,
                                    processingLabel = processingLabel,
                                    onBack = { navController.popBackStack() },
                                    onSaveToTour = { targetTourId, newTourTitle, sceneTitle, roomTag, frames, iso, aeLocked, awbLocked, stabEnabled, preset ->
                                        if (targetTourId != null) {
                                            viewModel.saveCaptured360Scene(
                                                context = context,
                                                tourId = targetTourId,
                                                sceneTitle = sceneTitle,
                                                roomTag = roomTag,
                                                frames = frames,
                                                captureIso = iso,
                                                exposureLocked = aeLocked,
                                                whiteBalanceLocked = awbLocked,
                                                stabilizationEnabled = stabEnabled
                                            ) {
                                                navController.popBackStack()
                                            }
                                        } else {
                                            viewModel.createTour(
                                                title = newTourTitle ?: "تور ۳۶۰ جدید",
                                                description = "ثبت‌شده با دوربین هوشمند ۳۶۰ درجه",
                                                category = com.example.data.TourCategory.ARCHITECTURE,
                                                cameraPreset = preset
                                            ) { createdId ->
                                                viewModel.saveCaptured360Scene(
                                                    context = context,
                                                    tourId = createdId,
                                                    sceneTitle = sceneTitle,
                                                    roomTag = roomTag,
                                                    frames = frames,
                                                    captureIso = iso,
                                                    exposureLocked = aeLocked,
                                                    whiteBalanceLocked = awbLocked,
                                                    stabilizationEnabled = stabEnabled
                                                ) {
                                                    navController.navigate("detail/$createdId") {
                                                        popUpTo(ROUTE_HOME)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            composable(
                                route = ROUTE_VIEWER,
                                arguments = listOf(
                                    navArgument("tourId") { type = NavType.StringType },
                                    navArgument("sceneId") {
                                        type = NavType.StringType
                                        nullable = true
                                        defaultValue = null
                                    }
                                )
                            ) { entry ->
                                val tourId = entry.arguments?.getString("tourId").orEmpty()
                                val initialSceneId = entry.arguments?.getString("sceneId")
                                LaunchedEffect(tourId) { viewModel.selectTour(tourId) }
                                val tour = tours.firstOrNull { it.id == tourId }

                                TourViewer360Screen(
                                    tourTitle = tour?.title ?: "نمای ۳۶۰°",
                                    scenes = scenes,
                                    hotspots = hotspots,
                                    initialSceneId = initialSceneId,
                                    gyroDefaultEnabled = preferences.gyroMagicWindowDefault,
                                    onBack = { navController.popBackStack() },
                                    onOpenArMode = {
                                        viewModel.selectTour(tourId)
                                        navController.navigate(ROUTE_AR)
                                    },
                                    onAddHotspot = { sceneId, type, label, detailText, targetSceneId, yawDeg, pitchDeg, arDistance ->
                                        viewModel.addHotspot(
                                            tourId = tourId,
                                            sceneId = sceneId,
                                            type = type,
                                            label = label,
                                            detailText = detailText,
                                            targetSceneId = targetSceneId,
                                            yawDeg = yawDeg,
                                            pitchDeg = pitchDeg,
                                            arDistanceMeters = arDistance
                                        )
                                    },
                                    onDeleteHotspot = { hsId ->
                                        viewModel.deleteHotspot(tourId, hsId)
                                    }
                                )
                            }

                            composable(ROUTE_AR) {
                                ArPortalScreen(
                                    tours = tours,
                                    selectedTourId = selectedTourId,
                                    scenes = scenes,
                                    arPins = arPins,
                                    onSelectTour = { viewModel.selectTour(it) },
                                    onBack = { navController.popBackStack() },
                                    onEnterScene360 = { tourId, sceneId ->
                                        val route = if (sceneId != null) {
                                            "viewer/$tourId?sceneId=$sceneId"
                                        } else {
                                            "viewer/$tourId"
                                        }
                                        navController.navigate(route)
                                    },
                                    onAddArPin = { tourId, linkedSceneId, title, note, pinType, az, el, dist ->
                                        viewModel.addArPin(
                                            tourId = tourId,
                                            linkedSceneId = linkedSceneId,
                                            title = title,
                                            note = note,
                                            pinType = pinType,
                                            azimuthDeg = az,
                                            elevationDeg = el,
                                            distanceMeters = dist
                                        )
                                    },
                                    onDeleteArPin = { tourId, pinId ->
                                        viewModel.deleteArPin(tourId, pinId)
                                    }
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    userEmail = userEmail,
                                    userName = userName,
                                    preferences = preferences,
                                    onToggleDarkTheme = { viewModel.setDarkTheme(it) },
                                    onToggleAutoOptimize = { viewModel.setAutoOptimizeCamera(it) },
                                    onSelectDefaultPreset = { preset: CameraPreset ->
                                        viewModel.setDefaultCameraPreset(preset)
                                    },
                                    onToggleGridOverlay = { viewModel.setGridOverlay(it) },
                                    onToggleGyroMagicWindow = { viewModel.setGyroMagicWindow(it) },
                                    onToggleHapticSnap = { viewModel.setHapticSnap(it) },
                                    onSignedOut = {
                                        // AuthStateListener updates currentUser to null cleanly
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
