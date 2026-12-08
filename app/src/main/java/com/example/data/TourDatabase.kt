package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TourDao {
    @Query("SELECT * FROM tours ORDER BY updatedAt DESC")
    fun observeTours(): Flow<List<Tour>>

    @Query("SELECT * FROM tour_scenes WHERE tourId = :tourId ORDER BY orderIndex ASC")
    fun observeScenes(tourId: String): Flow<List<TourScene>>

    @Query("SELECT * FROM hotspots WHERE tourId = :tourId ORDER BY createdAt ASC")
    fun observeHotspots(tourId: String): Flow<List<Hotspot>>

    @Query("SELECT * FROM ar_spatial_pins WHERE tourId = :tourId ORDER BY createdAt ASC")
    fun observeArPins(tourId: String): Flow<List<ArSpatialPin>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTour(tour: Tour)

    @Query(
        """
        UPDATE tours
        SET title = :title,
            description = :description,
            category = :category,
            cameraPreset = :cameraPreset,
            updatedAt = :updatedAt
        WHERE id = :tourId
        """
    )
    suspend fun updateTourMetadata(
        tourId: String,
        title: String,
        description: String,
        category: String,
        cameraPreset: String,
        updatedAt: Long
    )

    @Query("DELETE FROM tours WHERE id = :tourId")
    suspend fun deleteTourById(tourId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScene(scene: TourScene)

    @Query(
        """
        UPDATE tours
        SET sceneCount = sceneCount + 1,
            coverLocalPath = CASE WHEN :updateCoverIfEmpty = 1 AND coverLocalPath = '' THEN :coverPath ELSE coverLocalPath END,
            updatedAt = :updatedAt
        WHERE id = :tourId
        """
    )
    suspend fun incrementSceneCount(
        tourId: String,
        coverPath: String,
        updateCoverIfEmpty: Boolean,
        updatedAt: Long
    )

    @Transaction
    suspend fun addSceneWithTourUpdate(
        scene: TourScene,
        updateCoverIfEmpty: Boolean,
        updatedAt: Long
    ) {
        insertScene(scene)
        incrementSceneCount(scene.tourId, scene.localImagePath, updateCoverIfEmpty, updatedAt)
    }

    @Query("DELETE FROM hotspots WHERE tourId = :tourId AND sceneId = :sceneId")
    suspend fun deleteHotspotsForScene(tourId: String, sceneId: String): Int

    @Query("DELETE FROM tour_scenes WHERE id = :sceneId AND tourId = :tourId")
    suspend fun deleteSceneById(tourId: String, sceneId: String): Int

    @Query(
        """
        UPDATE tours
        SET sceneCount = MAX(0, sceneCount - 1),
            hotspotCount = MAX(0, hotspotCount - :removedHotspots),
            updatedAt = :updatedAt
        WHERE id = :tourId
        """
    )
    suspend fun decrementSceneAndHotspotCount(
        tourId: String,
        removedHotspots: Int,
        updatedAt: Long
    )

    @Transaction
    suspend fun deleteSceneWithTourUpdate(tourId: String, sceneId: String, updatedAt: Long) {
        val removedHotspots = deleteHotspotsForScene(tourId, sceneId)
        val deletedRows = deleteSceneById(tourId, sceneId)
        if (deletedRows > 0) {
            decrementSceneAndHotspotCount(tourId, removedHotspots, updatedAt)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHotspot(hotspot: Hotspot)

    @Query("UPDATE tours SET hotspotCount = hotspotCount + 1, updatedAt = :updatedAt WHERE id = :tourId")
    suspend fun incrementHotspotCount(tourId: String, updatedAt: Long)

    @Transaction
    suspend fun addHotspotWithTourUpdate(hotspot: Hotspot, updatedAt: Long) {
        insertHotspot(hotspot)
        incrementHotspotCount(hotspot.tourId, updatedAt)
    }

    @Query("DELETE FROM hotspots WHERE id = :hotspotId AND tourId = :tourId")
    suspend fun deleteHotspotById(tourId: String, hotspotId: String): Int

    @Query("UPDATE tours SET hotspotCount = MAX(0, hotspotCount - 1), updatedAt = :updatedAt WHERE id = :tourId")
    suspend fun decrementHotspotCount(tourId: String, updatedAt: Long)

    @Transaction
    suspend fun deleteHotspotWithTourUpdate(tourId: String, hotspotId: String, updatedAt: Long) {
        val deleted = deleteHotspotById(tourId, hotspotId)
        if (deleted > 0) {
            decrementHotspotCount(tourId, updatedAt)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArPin(pin: ArSpatialPin)

    @Query("UPDATE tours SET arPinCount = arPinCount + 1, updatedAt = :updatedAt WHERE id = :tourId")
    suspend fun incrementArPinCount(tourId: String, updatedAt: Long)

    @Transaction
    suspend fun addArPinWithTourUpdate(pin: ArSpatialPin, updatedAt: Long) {
        insertArPin(pin)
        incrementArPinCount(pin.tourId, updatedAt)
    }

    @Query("DELETE FROM ar_spatial_pins WHERE id = :pinId AND tourId = :tourId")
    suspend fun deleteArPinById(tourId: String, pinId: String): Int

    @Query("UPDATE tours SET arPinCount = MAX(0, arPinCount - 1), updatedAt = :updatedAt WHERE id = :tourId")
    suspend fun decrementArPinCount(tourId: String, updatedAt: Long)

    @Transaction
    suspend fun deleteArPinWithTourUpdate(tourId: String, pinId: String, updatedAt: Long) {
        val deleted = deleteArPinById(tourId, pinId)
        if (deleted > 0) {
            decrementArPinCount(tourId, updatedAt)
        }
    }
}

@Database(
    entities = [Tour::class, TourScene::class, Hotspot::class, ArSpatialPin::class],
    version = 1,
    exportSchema = false
)
abstract class TourDatabase : RoomDatabase() {
    abstract fun tourDao(): TourDao

    companion object {
        @Volatile
        private var instance: TourDatabase? = null

        fun getInstance(context: Context): TourDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TourDatabase::class.java,
                    "jalali_360_tour.db"
                ).build().also { instance = it }
            }
        }
    }
}
