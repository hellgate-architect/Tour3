package com.example.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class TourRepository(
    private val dao: TourDao
) {
    constructor(context: Context) : this(TourDatabase.getInstance(context).tourDao())

    fun observeTours(): Flow<List<Tour>> = dao.observeTours()

    fun observeScenes(tourId: String): Flow<List<TourScene>> = dao.observeScenes(tourId)

    fun observeHotspots(tourId: String): Flow<List<Hotspot>> = dao.observeHotspots(tourId)

    fun observeArPins(tourId: String): Flow<List<ArSpatialPin>> = dao.observeArPins(tourId)

    suspend fun createTour(
        title: String,
        description: String,
        category: TourCategory,
        cameraPreset: CameraPreset
    ): Result<String> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("عنوان تور نمی‌تواند خالی باشد"))
        }
        return try {
            val now = System.currentTimeMillis()
            val newId = UUID.randomUUID().toString()
            val tour = Tour(
                id = newId,
                title = cleanTitle.take(80),
                description = description.trim().take(400),
                category = category.name,
                coverLocalPath = "",
                sceneCount = 0L,
                hotspotCount = 0L,
                arPinCount = 0L,
                cameraPreset = cameraPreset.name,
                createdAt = now,
                updatedAt = now
            )
            dao.insertTour(tour)
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTour(
        tourId: String,
        title: String,
        description: String,
        category: TourCategory,
        cameraPreset: CameraPreset
    ): Result<Unit> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || tourId.isBlank()) {
            return Result.failure(IllegalArgumentException("اطلاعات تور نامعتبر است"))
        }
        return try {
            dao.updateTourMetadata(
                tourId = tourId,
                title = cleanTitle.take(80),
                description = description.trim().take(400),
                category = category.name,
                cameraPreset = cameraPreset.name,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTour(tourId: String): Result<Unit> {
        if (tourId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه تور نامعتبر است"))
        }
        return try {
            dao.deleteTourById(tourId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addScene(
        tourId: String,
        title: String,
        roomTag: String,
        sourceType: SceneSourceType,
        localImagePath: String,
        orderIndex: Long,
        captureIso: Long,
        exposureLocked: Boolean,
        whiteBalanceLocked: Boolean,
        stabilizationEnabled: Boolean,
        updateCoverIfEmpty: Boolean
    ): Result<String> {
        val cleanTitle = title.trim()
        if (tourId.isBlank() || cleanTitle.isEmpty() || localImagePath.isBlank()) {
            return Result.failure(IllegalArgumentException("اطلاعات صحنه کامل نیست"))
        }
        return try {
            val now = System.currentTimeMillis()
            val sceneId = UUID.randomUUID().toString()
            val scene = TourScene(
                id = sceneId,
                tourId = tourId,
                title = cleanTitle.take(80),
                roomTag = roomTag.trim().take(40),
                sourceType = sourceType.name,
                localImagePath = localImagePath.take(500),
                initialYawDeg = 0.0,
                initialPitchDeg = 0.0,
                orderIndex = orderIndex.coerceIn(0L, 100L),
                captureIso = captureIso.coerceIn(0L, 25600L),
                exposureLocked = exposureLocked,
                whiteBalanceLocked = whiteBalanceLocked,
                stabilizationEnabled = stabilizationEnabled,
                createdAt = now,
                updatedAt = now
            )
            dao.addSceneWithTourUpdate(scene, updateCoverIfEmpty, now)
            Result.success(sceneId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteScene(tourId: String, sceneId: String): Result<Unit> {
        if (tourId.isBlank() || sceneId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه صحنه نامعتبر است"))
        }
        return try {
            dao.deleteSceneWithTourUpdate(tourId, sceneId, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addHotspot(
        tourId: String,
        sceneId: String,
        type: HotspotType,
        label: String,
        detailText: String,
        targetSceneId: String,
        yawDeg: Double,
        pitchDeg: Double,
        arDistanceMeters: Double = 2.5
    ): Result<String> {
        val cleanLabel = label.trim()
        if (tourId.isBlank() || sceneId.isBlank() || cleanLabel.isEmpty()) {
            return Result.failure(IllegalArgumentException("عنوان نقطه تعاملی الزامی است"))
        }
        return try {
            val now = System.currentTimeMillis()
            val hotspotId = UUID.randomUUID().toString()
            val hotspot = Hotspot(
                id = hotspotId,
                tourId = tourId,
                sceneId = sceneId,
                type = type.name,
                label = cleanLabel.take(60),
                detailText = detailText.trim().take(300),
                targetSceneId = targetSceneId.take(128),
                yawDeg = yawDeg.coerceIn(-360.0, 360.0),
                pitchDeg = pitchDeg.coerceIn(-90.0, 90.0),
                arDistanceMeters = arDistanceMeters.coerceIn(0.5, 50.0),
                createdAt = now,
                updatedAt = now
            )
            dao.addHotspotWithTourUpdate(hotspot, now)
            Result.success(hotspotId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteHotspot(tourId: String, hotspotId: String): Result<Unit> {
        if (tourId.isBlank() || hotspotId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه نقطه تعاملی نامعتبر است"))
        }
        return try {
            dao.deleteHotspotWithTourUpdate(tourId, hotspotId, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addArPin(
        tourId: String,
        linkedSceneId: String,
        title: String,
        note: String,
        pinType: ArPinType,
        azimuthDeg: Double,
        elevationDeg: Double,
        distanceMeters: Double
    ): Result<String> {
        val cleanTitle = title.trim()
        if (tourId.isBlank() || cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("عنوان پین واقعیت افزوده الزامی است"))
        }
        return try {
            val now = System.currentTimeMillis()
            val pinId = UUID.randomUUID().toString()
            val pin = ArSpatialPin(
                id = pinId,
                tourId = tourId,
                linkedSceneId = linkedSceneId.take(128),
                title = cleanTitle.take(60),
                note = note.trim().take(250),
                pinType = pinType.name,
                azimuthDeg = azimuthDeg.coerceIn(-360.0, 360.0),
                elevationDeg = elevationDeg.coerceIn(-90.0, 90.0),
                distanceMeters = distanceMeters.coerceIn(0.5, 30.0),
                createdAt = now,
                updatedAt = now
            )
            dao.addArPinWithTourUpdate(pin, now)
            Result.success(pinId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteArPin(tourId: String, pinId: String): Result<Unit> {
        if (tourId.isBlank() || pinId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه پین AR نامعتبر است"))
        }
        return try {
            dao.deleteArPinWithTourUpdate(tourId, pinId, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
