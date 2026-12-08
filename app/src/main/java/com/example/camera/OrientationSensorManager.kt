package com.example.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class DeviceOrientation(
    val azimuthDeg: Float = 0f, // 0..360
    val pitchDeg: Float = 0f,   // -90..90 (0 = horizon level)
    val rollDeg: Float = 0f,    // -180..180
    val hasHardwareSensor: Boolean = false
) {
    val isLevel: Boolean
        get() = abs(pitchDeg) <= 10f && abs(rollDeg) <= 6f
}

class OrientationSensorManager(context: Context) {
    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    val hasOrientationSensor: Boolean
        get() = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null)

    fun observeOrientation(): Flow<DeviceOrientation> = callbackFlow {
        val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotSensor == null && (accelSensor == null || magSensor == null)) {
            trySend(DeviceOrientation(hasHardwareSensor = false))
            awaitClose { }
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val accelReading = FloatArray(3)
        val magReading = FloatArray(3)
        var hasAccel = false
        var hasMag = false

        var smoothedAzimuth = 0f
        var smoothedPitch = 0f
        var smoothedRoll = 0f
        var initialized = false

        fun emitFromRotationMatrix() {
            // Remap for upright camera holding (X = right, Y = out of screen -> Z)
            SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_X,
                SensorManager.AXIS_Z,
                remappedMatrix
            )
            SensorManager.getOrientation(remappedMatrix, orientationAngles)
            var rawAzimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
            if (rawAzimuth < 0f) rawAzimuth += 360f
            val rawPitch = -Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
            val rawRoll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

            if (!initialized) {
                smoothedAzimuth = rawAzimuth
                smoothedPitch = rawPitch
                smoothedRoll = rawRoll
                initialized = true
            } else {
                val alpha = 0.22f
                smoothedAzimuth = lerpAngleDeg(smoothedAzimuth, rawAzimuth, alpha)
                smoothedPitch = smoothedPitch + alpha * (rawPitch - smoothedPitch)
                smoothedRoll = smoothedRoll + alpha * (rawRoll - smoothedRoll)
            }

            trySend(
                DeviceOrientation(
                    azimuthDeg = smoothedAzimuth,
                    pitchDeg = smoothedPitch.coerceIn(-89f, 89f),
                    rollDeg = smoothedRoll,
                    hasHardwareSensor = true
                )
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        emitFromRotationMatrix()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, accelReading, 0, 3)
                        hasAccel = true
                        if (hasMag && SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magReading)) {
                            emitFromRotationMatrix()
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, magReading, 0, 3)
                        hasMag = true
                        if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magReading)) {
                            emitFromRotationMatrix()
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (rotSensor != null) {
            sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            accelSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
            magSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }

        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }

    companion object {
        fun lerpAngleDeg(fromDeg: Float, toDeg: Float, t: Float): Float {
            val fromRad = fromDeg * (PI / 180.0)
            val toRad = toDeg * (PI / 180.0)
            val x = (1f - t) * cos(fromRad) + t * cos(toRad)
            val y = (1f - t) * sin(fromRad) + t * sin(toRad)
            var res = Math.toDegrees(atan2(y, x)).toFloat()
            if (res < 0f) res += 360f
            return res
        }

        fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
            var delta = (toDeg - fromDeg) % 360f
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            return delta
        }
    }
}
