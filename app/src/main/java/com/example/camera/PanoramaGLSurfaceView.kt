package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val isVisible: Boolean
)

class PanoramaGLSurfaceView(context: Context) : GLSurfaceView(context) {
    private val renderer: SpherePanoramaRenderer
    private var previousX = 0f
    private var previousY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    var onOrientationChanged: ((yawDeg: Float, pitchDeg: Float) -> Unit)? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.fovDeg = (renderer.fovDeg / detector.scaleFactor).coerceIn(40f, 105f)
                requestRender()
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        renderer = SpherePanoramaRenderer()
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun loadPanoramaFile(path: String) {
        queueEvent {
            val bmp = loadTextureBitmap(path)
            renderer.pendingBitmap = bmp
            renderer.textureNeedsReload = true
        }
    }

    fun setOrientation(yawDeg: Float, pitchDeg: Float) {
        renderer.yawDeg = ((yawDeg % 360f) + 360f) % 360f
        renderer.pitchDeg = pitchDeg.coerceIn(-82f, 82f)
        onOrientationChanged?.invoke(renderer.yawDeg, renderer.pitchDeg)
    }

    fun setGyroDelta(deltaYaw: Float, deltaPitch: Float) {
        renderer.yawDeg = ((renderer.yawDeg + deltaYaw) % 360f + 360f) % 360f
        renderer.pitchDeg = (renderer.pitchDeg + deltaPitch).coerceIn(-82f, 82f)
        onOrientationChanged?.invoke(renderer.yawDeg, renderer.pitchDeg)
    }

    fun setAutoRotate(enabled: Boolean) {
        renderer.autoRotate = enabled
    }

    fun setVrSplitMode(enabled: Boolean) {
        renderer.vrSplitMode = enabled
    }

    fun getCurrentYaw(): Float = renderer.yawDeg
    fun getCurrentPitch(): Float = renderer.pitchDeg

    fun projectSphericalToScreen(
        targetYawDeg: Float,
        targetPitchDeg: Float,
        viewWidth: Float,
        viewHeight: Float
    ): ProjectedPoint {
        if (viewWidth <= 0f || viewHeight <= 0f) return ProjectedPoint(0f, 0f, false)

        val yawRad = Math.toRadians(targetYawDeg.toDouble())
        val pitchRad = Math.toRadians(targetPitchDeg.toDouble())
        val cosP = cos(pitchRad)
        val wx = (cosP * sin(yawRad)).toFloat()
        val wy = sin(pitchRad).toFloat()
        val wz = (-cosP * cos(yawRad)).toFloat()

        val worldVec = floatArrayOf(wx, wy, wz, 1f)
        val clipVec = FloatArray(4)
        val vpMatrix = FloatArray(16)

        synchronized(renderer.matrixLock) {
            Matrix.multiplyMM(vpMatrix, 0, renderer.projMatrix, 0, renderer.viewMatrix, 0)
        }
        Matrix.multiplyMV(clipVec, 0, vpMatrix, 0, worldVec, 0)

        if (clipVec[3] <= 0.05f) {
            return ProjectedPoint(0f, 0f, false)
        }
        val ndcX = clipVec[0] / clipVec[3]
        val ndcY = clipVec[1] / clipVec[3]
        val visible = ndcX in -1.15f..1.15f && ndcY in -1.15f..1.15f
        val screenX = ((ndcX + 1f) * 0.5f) * viewWidth
        val screenY = ((1f - ndcY) * 0.5f) * viewHeight
        return ProjectedPoint(screenX, screenY, visible)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
                activePointerId = event.getPointerId(0)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) {
                        val dx = event.getX(idx) - previousX
                        val dy = event.getY(idx) - previousY
                        val sensitivity = renderer.fovDeg / 420f
                        renderer.yawDeg = ((renderer.yawDeg - dx * sensitivity) % 360f + 360f) % 360f
                        renderer.pitchDeg = (renderer.pitchDeg + dy * sensitivity).coerceIn(-82f, 82f)
                        previousX = event.getX(idx)
                        previousY = event.getY(idx)
                        onOrientationChanged?.invoke(renderer.yawDeg, renderer.pitchDeg)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        }
        return true
    }

    private fun loadTextureBitmap(path: String): Bitmap {
        val file = File(path)
        if (file.exists()) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var sample = 1
            while (opts.outWidth / sample > 2048 || opts.outHeight / sample > 1024) {
                sample *= 2
            }
            opts.inSampleSize = sample
            opts.inJustDecodeBounds = false
            BitmapFactory.decodeFile(file.absolutePath, opts)?.let { return it }
        }
        // Fallback grid texture so GL surface never renders blank black
        val fallback = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        fallback.eraseColor(Color.rgb(18, 28, 44))
        return fallback
    }

    private class SpherePanoramaRenderer : Renderer {
        val matrixLock = Any()
        val viewMatrix = FloatArray(16)
        val projMatrix = FloatArray(16)
        private val mvpMatrix = FloatArray(16)

        @Volatile var yawDeg = 0f
        @Volatile var pitchDeg = 0f
        @Volatile var fovDeg = 76f
        @Volatile var autoRotate = false
        @Volatile var vrSplitMode = false
        @Volatile var pendingBitmap: Bitmap? = null
        @Volatile var textureNeedsReload = false

        private var surfaceWidth = 1
        private var surfaceHeight = 1
        private var programId = 0
        private var textureId = 0
        private var posHandle = 0
        private var texHandle = 0
        private var mvpHandle = 0
        private var samplerHandle = 0

        private lateinit var vertexBuffer: FloatBuffer
        private lateinit var texBuffer: FloatBuffer
        private lateinit var indexBuffer: ShortBuffer
        private var indexCount = 0

        init {
            Matrix.setIdentityM(viewMatrix, 0)
            Matrix.setIdentityM(projMatrix, 0)
        }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0.04f, 0.05f, 0.08f, 1f)
            buildSphereGeometry(latBands = 36, lonBands = 64)
            programId = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            posHandle = GLES20.glGetAttribLocation(programId, "aPosition")
            texHandle = GLES20.glGetAttribLocation(programId, "aTexCoord")
            mvpHandle = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
            samplerHandle = GLES20.glGetUniformLocation(programId, "uTexture")

            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            textureId = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val defaultBmp = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(15, 23, 36))
            }
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, defaultBmp, 0)
            defaultBmp.recycle()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            surfaceWidth = max(1, width)
            surfaceHeight = max(1, height)
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
            updateProjection(surfaceWidth.toFloat() / surfaceHeight.toFloat())
        }

        private fun updateProjection(aspect: Float) {
            synchronized(matrixLock) {
                Matrix.perspectiveM(projMatrix, 0, fovDeg, aspect, 0.1f, 100f)
            }
        }

        override fun onDrawFrame(gl: GL10?) {
            if (textureNeedsReload) {
                val bmp = pendingBitmap
                if (bmp != null) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                    bmp.recycle()
                    pendingBitmap = null
                }
                textureNeedsReload = false
            }

            if (autoRotate) {
                yawDeg = (yawDeg + 0.18f) % 360f
            }

            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

            if (vrSplitMode) {
                val halfW = surfaceWidth / 2
                val aspect = halfW.toFloat() / surfaceHeight.toFloat()
                updateProjection(aspect)
                // Left eye
                GLES20.glViewport(0, 0, halfW, surfaceHeight)
                renderEye(yawDeg - 0.8f, pitchDeg)
                // Right eye
                GLES20.glViewport(halfW, 0, surfaceWidth - halfW, surfaceHeight)
                renderEye(yawDeg + 0.8f, pitchDeg)
            } else {
                GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
                updateProjection(surfaceWidth.toFloat() / surfaceHeight.toFloat())
                renderEye(yawDeg, pitchDeg)
            }
        }

        private fun renderEye(eyeYawDeg: Float, eyePitchDeg: Float) {
            val yawRad = Math.toRadians(eyeYawDeg.toDouble())
            val pitchRad = Math.toRadians(eyePitchDeg.toDouble())
            val lookX = (cos(pitchRad) * sin(yawRad)).toFloat()
            val lookY = sin(pitchRad).toFloat()
            val lookZ = (-cos(pitchRad) * cos(yawRad)).toFloat()

            synchronized(matrixLock) {
                Matrix.setLookAtM(
                    viewMatrix, 0,
                    0f, 0f, 0f,
                    lookX, lookY, lookZ,
                    0f, 1f, 0f
                )
                Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, viewMatrix, 0)
            }

            GLES20.glUseProgram(programId)
            GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glUniform1i(samplerHandle, 0)

            GLES20.glEnableVertexAttribArray(posHandle)
            GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, vertexBuffer)

            GLES20.glEnableVertexAttribArray(texHandle)
            GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 0, texBuffer)

            GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, indexBuffer)

            GLES20.glDisableVertexAttribArray(posHandle)
            GLES20.glDisableVertexAttribArray(texHandle)
        }

        private fun buildSphereGeometry(latBands: Int, lonBands: Int) {
            val radius = 10f
            val vertices = ArrayList<Float>()
            val texCoords = ArrayList<Float>()
            val indices = ArrayList<Short>()

            for (lat in 0..latBands) {
                val theta = lat * PI / latBands
                val sinTheta = sin(theta)
                val cosTheta = cos(theta)
                val v = lat.toFloat() / latBands

                for (lon in 0..lonBands) {
                    val phi = lon * 2.0 * PI / lonBands
                    val x = (radius * sinTheta * sin(phi)).toFloat()
                    val y = (radius * cosTheta).toFloat()
                    val z = (-radius * sinTheta * cos(phi)).toFloat()
                    val u = lon.toFloat() / lonBands

                    vertices.add(x)
                    vertices.add(y)
                    vertices.add(z)
                    texCoords.add(u)
                    texCoords.add(v)
                }
            }

            for (lat in 0 until latBands) {
                for (lon in 0 until lonBands) {
                    val first = (lat * (lonBands + 1) + lon).toShort()
                    val second = (first + lonBands + 1).toShort()
                    indices.add(first)
                    indices.add(second)
                    indices.add((first + 1).toShort())
                    indices.add(second)
                    indices.add((second + 1).toShort())
                    indices.add((first + 1).toShort())
                }
            }

            indexCount = indices.size
            vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(vertices.toFloatArray())
                position(0)
            }
            texBuffer = ByteBuffer.allocateDirect(texCoords.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(texCoords.toFloatArray())
                position(0)
            }
            indexBuffer = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(indices.toShortArray())
                position(0)
            }
        }

        private fun createProgram(vsCode: String, fsCode: String): Int {
            val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsCode)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsCode)
            return GLES20.glCreateProgram().also { prog ->
                GLES20.glAttachShader(prog, vs)
                GLES20.glAttachShader(prog, fs)
                GLES20.glLinkProgram(prog)
            }
        }

        private fun compileShader(type: Int, code: String): Int {
            return GLES20.glCreateShader(type).also { shader ->
                GLES20.glShaderSource(shader, code)
                GLES20.glCompileShader(shader)
            }
        }

        companion object {
            private const val VERTEX_SHADER = """
                uniform mat4 uMvpMatrix;
                attribute vec4 aPosition;
                attribute vec2 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    vTexCoord = aTexCoord;
                    gl_Position = uMvpMatrix * aPosition;
                }
            """
            private const val FRAGMENT_SHADER = """
                precision mediump float;
                uniform sampler2D uTexture;
                varying vec2 vTexCoord;
                void main() {
                    gl_FragColor = texture2D(uTexture, vTexCoord);
                }
            """
        }
    }
}
