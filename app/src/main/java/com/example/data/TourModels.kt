package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TourCategory(val labelFa: String) {
    ARCHITECTURE("معماری و دکوراسیون"),
    REAL_ESTATE("املاک و ساختمان"),
    MUSEUM("موزه و گالری"),
    OUTDOOR("فضای باز و گردشگری"),
    OTHER("سایر فضاها");

    companion object {
        fun fromRaw(raw: String): TourCategory =
            entries.firstOrNull { it.name == raw } ?: ARCHITECTURE
    }
}

enum class CameraPreset(val labelFa: String, val descriptionFa: String) {
    AUTO_PRO("خودکار هوشمند", "تنظیم خودکار نور، تعادل رنگ سفید و لرزش‌گیر"),
    INTERIOR_HDR("فضای داخلی (HDR)", "قفل نوردهی برای پنجره‌های پرنور و جزئیات سایه"),
    OUTDOOR_DAY("فضای باز روز", "سرعت شاتر بالا و کنتراست متعادل در نور خورشید"),
    LOW_LIGHT("نور کم و شب", "حساسیت کنترل‌شده و کاهش نویز سه‌بعدی");

    companion object {
        fun fromRaw(raw: String): CameraPreset =
            entries.firstOrNull { it.name == raw } ?: AUTO_PRO
    }
}

enum class SceneSourceType(val labelFa: String) {
    CAMERA_360("ثبت ۳۶۰° با دوربین"),
    GALLERY_PANO("پانورامای گالری"),
    GALLERY_MULTI("ترکیب چند عکس گالری");

    companion object {
        fun fromRaw(raw: String): SceneSourceType =
            entries.firstOrNull { it.name == raw } ?: CAMERA_360
    }
}

enum class HotspotType(val labelFa: String) {
    PORTAL("دروازه صحنه"),
    INFO("کارت اطلاعات"),
    AR_OBJECT("نشانگر AR"),
    HIGHLIGHT("نقطه شاخص");

    companion object {
        fun fromRaw(raw: String): HotspotType =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class ArPinType(val labelFa: String) {
    PORTAL("دروازه تور"),
    INFO("توضیحات فضا"),
    MEASUREMENT("اندازه‌گیری"),
    LANDMARK("نشانگر مکانی");

    companion object {
        fun fromRaw(raw: String): ArPinType =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

@Keep
@IgnoreExtraProperties
data class Tour(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = TourCategory.ARCHITECTURE.name,
    val coverLocalPath: String = "",
    val sceneCount: Long = 0L,
    val hotspotCount: Long = 0L,
    val arPinCount: Long = 0L,
    val cameraPreset: String = CameraPreset.AUTO_PRO.name,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): TourCategory = TourCategory.fromRaw(category)
    fun cameraPresetEnum(): CameraPreset = CameraPreset.fromRaw(cameraPreset)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim().take(80),
        "description" to description.trim().take(400),
        "category" to TourCategory.fromRaw(category).name,
        "coverLocalPath" to coverLocalPath.take(500),
        "sceneCount" to sceneCount.coerceIn(0L, 100L),
        "hotspotCount" to hotspotCount.coerceIn(0L, 500L),
        "arPinCount" to arPinCount.coerceIn(0L, 500L),
        "cameraPreset" to CameraPreset.fromRaw(cameraPreset).name,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class TourScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tourId: String = "",
    val title: String = "",
    val roomTag: String = "",
    val sourceType: String = SceneSourceType.CAMERA_360.name,
    val localImagePath: String = "",
    val initialYawDeg: Double = 0.0,
    val initialPitchDeg: Double = 0.0,
    val orderIndex: Long = 0L,
    val captureIso: Long = 100L,
    val exposureLocked: Boolean = true,
    val whiteBalanceLocked: Boolean = true,
    val stabilizationEnabled: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun sourceTypeEnum(): SceneSourceType = SceneSourceType.fromRaw(sourceType)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "tourId" to tourId,
        "title" to title.trim().take(80),
        "roomTag" to roomTag.trim().take(40),
        "sourceType" to SceneSourceType.fromRaw(sourceType).name,
        "localImagePath" to localImagePath.take(500),
        "initialYawDeg" to initialYawDeg.coerceIn(-360.0, 360.0),
        "initialPitchDeg" to initialPitchDeg.coerceIn(-90.0, 90.0),
        "orderIndex" to orderIndex.coerceIn(0L, 100L),
        "captureIso" to captureIso.coerceIn(0L, 25600L),
        "exposureLocked" to exposureLocked,
        "whiteBalanceLocked" to whiteBalanceLocked,
        "stabilizationEnabled" to stabilizationEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class Hotspot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tourId: String = "",
    val sceneId: String = "",
    val type: String = HotspotType.INFO.name,
    val label: String = "",
    val detailText: String = "",
    val targetSceneId: String = "",
    val yawDeg: Double = 0.0,
    val pitchDeg: Double = 0.0,
    val arDistanceMeters: Double = 2.5,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun typeEnum(): HotspotType = HotspotType.fromRaw(type)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "tourId" to tourId,
        "sceneId" to sceneId,
        "type" to HotspotType.fromRaw(type).name,
        "label" to label.trim().take(60),
        "detailText" to detailText.trim().take(300),
        "targetSceneId" to targetSceneId.take(128),
        "yawDeg" to yawDeg.coerceIn(-360.0, 360.0),
        "pitchDeg" to pitchDeg.coerceIn(-90.0, 90.0),
        "arDistanceMeters" to arDistanceMeters.coerceIn(0.5, 50.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ArSpatialPin(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tourId: String = "",
    val linkedSceneId: String = "",
    val title: String = "",
    val note: String = "",
    val pinType: String = ArPinType.INFO.name,
    val azimuthDeg: Double = 0.0,
    val elevationDeg: Double = 0.0,
    val distanceMeters: Double = 2.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun pinTypeEnum(): ArPinType = ArPinType.fromRaw(pinType)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "tourId" to tourId,
        "linkedSceneId" to linkedSceneId.take(128),
        "title" to title.trim().take(60),
        "note" to note.trim().take(250),
        "pinType" to ArPinType.fromRaw(pinType).name,
        "azimuthDeg" to azimuthDeg.coerceIn(-360.0, 360.0),
        "elevationDeg" to elevationDeg.coerceIn(-90.0, 90.0),
        "distanceMeters" to distanceMeters.coerceIn(0.5, 30.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
