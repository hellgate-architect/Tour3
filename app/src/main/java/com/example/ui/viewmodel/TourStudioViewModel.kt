package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.camera.CapturedSectorFrame
import com.example.camera.PanoramaStitcher
import com.example.data.ArPinType
import com.example.data.ArSpatialPin
import com.example.data.CameraPreset
import com.example.data.Hotspot
import com.example.data.HotspotType
import com.example.data.PreferencesRepository
import com.example.data.SceneSourceType
import com.example.data.StudioPreferences
import com.example.data.Tour
import com.example.data.TourCategory
import com.example.data.TourRepository
import com.example.data.TourScene
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TourStudioViewModel(
    private val repository: TourRepository,
    private val preferencesRepository: PreferencesRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedTourId = MutableStateFlow<String?>(null)
    val selectedTourId: StateFlow<String?> = _selectedTourId.asStateFlow()

    private val _selectedSceneId = MutableStateFlow<String?>(null)
    val selectedSceneId: StateFlow<String?> = _selectedSceneId.asStateFlow()

    private val _processingProgress = MutableStateFlow<Float?>(null)
    val processingProgress: StateFlow<Float?> = _processingProgress.asStateFlow()

    private val _processingLabel = MutableStateFlow<String>("")
    val processingLabel: StateFlow<String> = _processingLabel.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val preferences: StateFlow<StudioPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = StudioPreferences()
        )

    val toursState: StateFlow<UiState<List<Tour>>> = repository.observeTours(currentUserId)
        .asUiState("خطا در بارگذاری تورها")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val scenesState: StateFlow<UiState<List<TourScene>>> = _selectedTourId
        .flatMapLatest { tourId ->
            if (tourId.isNullOrBlank()) {
                flowOf<UiState<List<TourScene>>>(UiState.Success(emptyList()))
            } else {
                repository.observeScenes(currentUserId, tourId)
                    .asUiState("خطا در بارگذاری صحنه‌ها")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val hotspotsState: StateFlow<UiState<List<Hotspot>>> = _selectedTourId
        .flatMapLatest { tourId ->
            if (tourId.isNullOrBlank()) {
                flowOf<UiState<List<Hotspot>>>(UiState.Success(emptyList()))
            } else {
                repository.observeHotspots(currentUserId, tourId)
                    .asUiState("خطا در بارگذاری نقاط تعاملی")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val arPinsState: StateFlow<UiState<List<ArSpatialPin>>> = _selectedTourId
        .flatMapLatest { tourId ->
            if (tourId.isNullOrBlank()) {
                flowOf<UiState<List<ArSpatialPin>>>(UiState.Success(emptyList()))
            } else {
                repository.observeArPins(currentUserId, tourId)
                    .asUiState("خطا در بارگذاری پین‌های واقعیت افزوده")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun <T> Flow<T>.asUiState(fallbackMsg: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMsg, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackMsg))
            }

    fun selectTour(tourId: String?) {
        _selectedTourId.value = tourId
        _selectedSceneId.value = null
    }

    fun selectScene(sceneId: String?) {
        _selectedSceneId.value = sceneId
    }

    fun createTour(
        title: String,
        description: String,
        category: TourCategory,
        cameraPreset: CameraPreset,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.createTour(title, description, category, cameraPreset)
            res.onSuccess { newId ->
                _selectedTourId.value = newId
                _events.tryEmit("تور «${title.trim()}» ساخته شد")
                onCreated(newId)
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در ساخت تور")
            }
        }
    }

    fun updateTour(
        tourId: String,
        title: String,
        description: String,
        category: TourCategory,
        cameraPreset: CameraPreset
    ) {
        viewModelScope.launch {
            val res = repository.updateTour(tourId, title, description, category, cameraPreset)
            res.onSuccess {
                _events.tryEmit("مشخصات تور به‌روزرسانی شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در ویرایش تور")
            }
        }
    }

    fun deleteTour(tourId: String) {
        viewModelScope.launch {
            val res = repository.deleteTour(tourId)
            res.onSuccess {
                if (_selectedTourId.value == tourId) _selectedTourId.value = null
                _events.tryEmit("تور حذف شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در حذف تور")
            }
        }
    }

    fun saveCaptured360Scene(
        context: Context,
        tourId: String,
        sceneTitle: String,
        roomTag: String,
        frames: List<CapturedSectorFrame>,
        captureIso: Int,
        exposureLocked: Boolean,
        whiteBalanceLocked: Boolean,
        stabilizationEnabled: Boolean,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _processingLabel.value = "در حال پردازش و دوخت پانورامای ۳۶۰ درجه…"
            _processingProgress.value = 0.05f
            val localSceneKey = UUID.randomUUID().toString().replace("-", "").take(16)
            val stitchRes = PanoramaStitcher.stitchCapturedFrames(
                context = context.applicationContext,
                tourId = tourId,
                sceneId = localSceneKey,
                frames = frames
            ) { progress ->
                _processingProgress.value = progress
            }

            stitchRes.onSuccess { outputFile ->
                val currentScenes = (scenesState.value as? UiState.Success)?.data.orEmpty()
                val tour = (toursState.value as? UiState.Success)?.data?.firstOrNull { it.id == tourId }
                val res = repository.addScene(
                    tourId = tourId,
                    title = sceneTitle,
                    roomTag = roomTag,
                    sourceType = SceneSourceType.CAMERA_360,
                    localImagePath = outputFile.absolutePath,
                    orderIndex = currentScenes.size.toLong(),
                    captureIso = captureIso.toLong(),
                    exposureLocked = exposureLocked,
                    whiteBalanceLocked = whiteBalanceLocked,
                    stabilizationEnabled = stabilizationEnabled,
                    updateCoverIfEmpty = tour?.coverLocalPath.isNullOrBlank()
                )
                _processingProgress.value = null
                res.onSuccess { sceneId ->
                    _selectedSceneId.value = sceneId
                    _events.tryEmit("صحنه ۳۶۰° با موفقیت ذخیره شد")
                    onComplete(sceneId)
                }.onFailure { e ->
                    _events.tryEmit(e.localizedMessage ?: "خطا در ذخیره صحنه")
                }
            }.onFailure { e ->
                _processingProgress.value = null
                _events.tryEmit(e.localizedMessage ?: "خطا در دوخت تصاویر ۳۶۰ درجه")
            }
        }
    }

    fun importGalleryImagesAsScene(
        context: Context,
        tourId: String,
        sceneTitle: String,
        roomTag: String,
        uris: List<Uri>,
        onComplete: (String) -> Unit = {}
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _processingLabel.value = if (uris.size == 1) {
                "در حال آماده‌سازی تصویر برای تور ۳۶۰°…"
            } else {
                "در حال ترکیب ${uris.size} تصویر گالری به صحنه ۳۶۰°…"
            }
            _processingProgress.value = 0.05f
            val localSceneKey = UUID.randomUUID().toString().replace("-", "").take(16)
            val importRes = PanoramaStitcher.importGalleryImages(
                context = context.applicationContext,
                tourId = tourId,
                sceneId = localSceneKey,
                uris = uris
            ) { progress ->
                _processingProgress.value = progress
            }

            importRes.onSuccess { outputFile ->
                val currentScenes = (scenesState.value as? UiState.Success)?.data.orEmpty()
                val tour = (toursState.value as? UiState.Success)?.data?.firstOrNull { it.id == tourId }
                val sourceType = if (uris.size > 1) SceneSourceType.GALLERY_MULTI else SceneSourceType.GALLERY_PANO
                val res = repository.addScene(
                    tourId = tourId,
                    title = sceneTitle,
                    roomTag = roomTag,
                    sourceType = sourceType,
                    localImagePath = outputFile.absolutePath,
                    orderIndex = currentScenes.size.toLong(),
                    captureIso = 100L,
                    exposureLocked = false,
                    whiteBalanceLocked = false,
                    stabilizationEnabled = false,
                    updateCoverIfEmpty = tour?.coverLocalPath.isNullOrBlank()
                )
                _processingProgress.value = null
                res.onSuccess { sceneId ->
                    _selectedSceneId.value = sceneId
                    _events.tryEmit("صحنه از گالری با موفقیت اضافه شد")
                    onComplete(sceneId)
                }.onFailure { e ->
                    _events.tryEmit(e.localizedMessage ?: "خطا در ثبت صحنه گالری")
                }
            }.onFailure { e ->
                _processingProgress.value = null
                _events.tryEmit(e.localizedMessage ?: "خطا در پردازش تصاویر گالری")
            }
        }
    }

    fun deleteScene(tourId: String, sceneId: String) {
        viewModelScope.launch {
            val tour = (toursState.value as? UiState.Success)?.data?.firstOrNull { it.id == tourId }
            val res = repository.deleteScene(tourId, sceneId, tour?.sceneCount ?: 0L)
            res.onSuccess {
                _events.tryEmit("صحنه حذف شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در حذف صحنه")
            }
        }
    }

    fun addHotspot(
        tourId: String,
        sceneId: String,
        type: HotspotType,
        label: String,
        detailText: String,
        targetSceneId: String,
        yawDeg: Double,
        pitchDeg: Double,
        arDistanceMeters: Double
    ) {
        viewModelScope.launch {
            val res = repository.addHotspot(
                tourId = tourId,
                sceneId = sceneId,
                type = type,
                label = label,
                detailText = detailText,
                targetSceneId = targetSceneId,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                arDistanceMeters = arDistanceMeters
            )
            res.onSuccess {
                _events.tryEmit("نقطه تعاملی روی فضا ثبت شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در ثبت نقطه تعاملی")
            }
        }
    }

    fun deleteHotspot(tourId: String, hotspotId: String) {
        viewModelScope.launch {
            val tour = (toursState.value as? UiState.Success)?.data?.firstOrNull { it.id == tourId }
            val res = repository.deleteHotspot(tourId, hotspotId, tour?.hotspotCount ?: 0L)
            res.onSuccess {
                _events.tryEmit("نقطه تعاملی حذف شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در حذف نقطه تعاملی")
            }
        }
    }

    fun addArPin(
        tourId: String,
        linkedSceneId: String,
        title: String,
        note: String,
        pinType: ArPinType,
        azimuthDeg: Double,
        elevationDeg: Double,
        distanceMeters: Double
    ) {
        viewModelScope.launch {
            val res = repository.addArPin(
                tourId = tourId,
                linkedSceneId = linkedSceneId,
                title = title,
                note = note,
                pinType = pinType,
                azimuthDeg = azimuthDeg,
                elevationDeg = elevationDeg,
                distanceMeters = distanceMeters
            )
            res.onSuccess {
                _events.tryEmit("پین واقعیت افزوده در فضا نصب شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در نصب پین AR")
            }
        }
    }

    fun deleteArPin(tourId: String, pinId: String) {
        viewModelScope.launch {
            val tour = (toursState.value as? UiState.Success)?.data?.firstOrNull { it.id == tourId }
            val res = repository.deleteArPin(tourId, pinId, tour?.arPinCount ?: 0L)
            res.onSuccess {
                _events.tryEmit("پین واقعیت افزوده حذف شد")
            }.onFailure { e ->
                _events.tryEmit(e.localizedMessage ?: "خطا در حذف پین AR")
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setDarkTheme(enabled) }
    fun setAutoOptimizeCamera(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setAutoOptimizeCamera(enabled) }
    fun setDefaultCameraPreset(preset: CameraPreset) = viewModelScope.launch { preferencesRepository.setDefaultCameraPreset(preset) }
    fun setGridOverlay(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setGridOverlay(enabled) }
    fun setGyroMagicWindow(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setGyroMagicWindow(enabled) }
    fun setHapticSnap(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setHapticSnap(enabled) }

    private companion object {
        const val TAG = "TourStudioVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
