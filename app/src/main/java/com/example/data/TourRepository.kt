package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TourRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("کاربر باید با حساب گوگل وارد شده باشد.")

    private fun toursCol(uid: String) =
        db.collection("users").document(uid).collection("tours")

    private fun scenesCol(uid: String, tourId: String) =
        toursCol(uid).document(tourId).collection("scenes")

    private fun hotspotsCol(uid: String, tourId: String) =
        toursCol(uid).document(tourId).collection("hotspots")

    private fun arPinsCol(uid: String, tourId: String) =
        toursCol(uid).document(tourId).collection("arPins")

    fun observeTours(userId: String): Flow<List<Tour>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "کاربر فعلی تغییر کرده است." }
        val path = "users/$uid/tours"
        emitAll(
            toursCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Tour::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeScenes(userId: String, tourId: String): Flow<List<TourScene>> = flow {
        val uid = requireUserId()
        check(uid == userId && tourId.isNotBlank())
        val path = "users/$uid/tours/$tourId/scenes"
        emitAll(
            scenesCol(uid, tourId)
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TourScene::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeHotspots(userId: String, tourId: String): Flow<List<Hotspot>> = flow {
        val uid = requireUserId()
        check(uid == userId && tourId.isNotBlank())
        val path = "users/$uid/tours/$tourId/hotspots"
        emitAll(
            hotspotsCol(uid, tourId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Hotspot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeArPins(userId: String, tourId: String): Flow<List<ArSpatialPin>> = flow {
        val uid = requireUserId()
        check(uid == userId && tourId.isNotBlank())
        val path = "users/$uid/tours/$tourId/arPins"
        emitAll(
            arPinsCol(uid, tourId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ArSpatialPin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun createTour(
        title: String,
        description: String,
        category: TourCategory,
        cameraPreset: CameraPreset
    ): Result<String> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("عنوان تور نمی‌تواند خالی باشد"))
        var docPath = "users/unauthenticated/tours"
        return try {
            val uid = requireUserId()
            val docRef = toursCol(uid).document()
            docPath = docRef.path
            val tour = Tour(
                userId = uid,
                title = cleanTitle.take(80),
                description = description.trim().take(400),
                category = category.name,
                coverLocalPath = "",
                sceneCount = 0L,
                hotspotCount = 0L,
                arPinCount = 0L,
                cameraPreset = cameraPreset.name
            )
            docRef.set(tour.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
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
        var docPath = "users/unauthenticated/tours/$tourId"
        return try {
            val uid = requireUserId()
            val docRef = toursCol(uid).document(tourId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle.take(80),
                    "description" to description.trim().take(400),
                    "category" to category.name,
                    "cameraPreset" to cameraPreset.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTour(tourId: String): Result<Unit> {
        if (tourId.isBlank()) return Result.failure(IllegalArgumentException("شناسه تور نامعتبر است"))
        var docPath = "users/unauthenticated/tours/$tourId"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            docPath = tourRef.path

            val scenesSnap = scenesCol(uid, tourId).get().await()
            val hotspotsSnap = hotspotsCol(uid, tourId).get().await()
            val pinsSnap = arPinsCol(uid, tourId).get().await()

            val batch = db.batch()
            scenesSnap.documents.forEach { batch.delete(it.reference) }
            hotspotsSnap.documents.forEach { batch.delete(it.reference) }
            pinsSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(tourRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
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
        var docPath = "users/unauthenticated/tours/$tourId/scenes"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            val sceneRef = scenesCol(uid, tourId).document()
            docPath = sceneRef.path

            val scene = TourScene(
                userId = uid,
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
                stabilizationEnabled = stabilizationEnabled
            )

            val batch = db.batch()
            batch.set(sceneRef, scene.toCreateMap(uid))
            val tourUpdates = mutableMapOf<String, Any>(
                "sceneCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updateCoverIfEmpty) {
                tourUpdates["coverLocalPath"] = localImagePath.take(500)
            }
            batch.update(tourRef, tourUpdates)
            batch.commit().await()
            Result.success(sceneRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(tourId: String, sceneId: String, currentSceneCount: Long): Result<Unit> {
        if (tourId.isBlank() || sceneId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه صحنه نامعتبر است"))
        }
        var docPath = "users/unauthenticated/tours/$tourId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            val sceneRef = scenesCol(uid, tourId).document(sceneId)
            docPath = sceneRef.path

            val linkedHotspots = hotspotsCol(uid, tourId)
                .whereEqualTo("sceneId", sceneId)
                .get()
                .await()

            val batch = db.batch()
            linkedHotspots.documents.forEach { batch.delete(it.reference) }
            batch.delete(sceneRef)
            if (currentSceneCount > 0L) {
                batch.update(
                    tourRef,
                    mapOf(
                        "sceneCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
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
        var docPath = "users/unauthenticated/tours/$tourId/hotspots"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            val hsRef = hotspotsCol(uid, tourId).document()
            docPath = hsRef.path

            val hotspot = Hotspot(
                userId = uid,
                tourId = tourId,
                sceneId = sceneId,
                type = type.name,
                label = cleanLabel.take(60),
                detailText = detailText.trim().take(300),
                targetSceneId = targetSceneId.take(128),
                yawDeg = yawDeg.coerceIn(-360.0, 360.0),
                pitchDeg = pitchDeg.coerceIn(-90.0, 90.0),
                arDistanceMeters = arDistanceMeters.coerceIn(0.5, 50.0)
            )
            val batch = db.batch()
            batch.set(hsRef, hotspot.toCreateMap(uid))
            batch.update(
                tourRef,
                mapOf(
                    "hotspotCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(hsRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHotspot(tourId: String, hotspotId: String, currentHotspotCount: Long): Result<Unit> {
        if (tourId.isBlank() || hotspotId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه نقطه تعاملی نامعتبر است"))
        }
        var docPath = "users/unauthenticated/tours/$tourId/hotspots/$hotspotId"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            val hsRef = hotspotsCol(uid, tourId).document(hotspotId)
            docPath = hsRef.path
            val batch = db.batch()
            batch.delete(hsRef)
            if (currentHotspotCount > 0L) {
                batch.update(
                    tourRef,
                    mapOf(
                        "hotspotCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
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
        var docPath = "users/unauthenticated/tours/$tourId/arPins"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            val pinRef = arPinsCol(uid, tourId).document()
            docPath = pinRef.path

            val pin = ArSpatialPin(
                userId = uid,
                tourId = tourId,
                linkedSceneId = linkedSceneId.take(128),
                title = cleanTitle.take(60),
                note = note.trim().take(250),
                pinType = pinType.name,
                azimuthDeg = azimuthDeg.coerceIn(-360.0, 360.0),
                elevationDeg = elevationDeg.coerceIn(-90.0, 90.0),
                distanceMeters = distanceMeters.coerceIn(0.5, 30.0)
            )
            val batch = db.batch()
            batch.set(pinRef, pin.toCreateMap(uid))
            batch.update(
                tourRef,
                mapOf(
                    "arPinCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(pinRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteArPin(tourId: String, pinId: String, currentPinCount: Long): Result<Unit> {
        if (tourId.isBlank() || pinId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه پین AR نامعتبر است"))
        }
        var docPath = "users/unauthenticated/tours/$tourId/arPins/$pinId"
        return try {
            val uid = requireUserId()
            val tourRef = toursCol(uid).document(tourId)
            val pinRef = arPinsCol(uid, tourId).document(pinId)
            docPath = pinRef.path
            val batch = db.batch()
            batch.delete(pinRef)
            if (currentPinCount > 0L) {
                batch.update(
                    tourRef,
                    mapOf(
                        "arPinCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
