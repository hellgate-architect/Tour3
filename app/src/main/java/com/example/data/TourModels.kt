package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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

@Entity(tableName = "tours")
data class Tour(
    @PrimaryKey val id: String,
    val title: String = "",
    val description: String = "",
    val category: String = TourCategory.ARCHITECTURE.name,
    val coverLocalPath: String = "",
    val sceneCount: Long = 0L,
    val hotspotCount: Long = 0L,
    val arPinCount: Long = 0L,
    val cameraPreset: String = CameraPreset.AUTO_PRO.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun categoryEnum(): TourCategory = TourCategory.fromRaw(category)
    fun cameraPresetEnum(): CameraPreset = CameraPreset.fromRaw(cameraPreset)
}

@Entity(
    tableName = "tour_scenes",
    foreignKeys = [
        ForeignKey(
            entity = Tour::class,
            parentColumns = ["id"],
            childColumns = ["tourId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tourId")]
)
data class TourScene(
    @PrimaryKey val id: String,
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
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun sourceTypeEnum(): SceneSourceType = SceneSourceType.fromRaw(sourceType)
}

@Entity(
    tableName = "hotspots",
    foreignKeys = [
        ForeignKey(
            entity = Tour::class,
            parentColumns = ["id"],
            childColumns = ["tourId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tourId"), Index("sceneId")]
)
data class Hotspot(
    @PrimaryKey val id: String,
    val tourId: String = "",
    val sceneId: String = "",
    val type: String = HotspotType.INFO.name,
    val label: String = "",
    val detailText: String = "",
    val targetSceneId: String = "",
    val yawDeg: Double = 0.0,
    val pitchDeg: Double = 0.0,
    val arDistanceMeters: Double = 2.5,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun typeEnum(): HotspotType = HotspotType.fromRaw(type)
}

@Entity(
    tableName = "ar_spatial_pins",
    foreignKeys = [
        ForeignKey(
            entity = Tour::class,
            parentColumns = ["id"],
            childColumns = ["tourId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tourId")]
)
data class ArSpatialPin(
    @PrimaryKey val id: String,
    val tourId: String = "",
    val linkedSceneId: String = "",
    val title: String = "",
    val note: String = "",
    val pinType: String = ArPinType.INFO.name,
    val azimuthDeg: Double = 0.0,
    val elevationDeg: Double = 0.0,
    val distanceMeters: Double = 2.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun pinTypeEnum(): ArPinType = ArPinType.fromRaw(pinType)
}
