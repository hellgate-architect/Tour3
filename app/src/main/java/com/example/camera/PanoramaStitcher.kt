package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CapturedSectorFrame(
    val sectorIndex: Int,
    val yawDeg: Float,
    val pitchDeg: Float,
    val imageFile: File,
    val iso: Int = 100
)

object PanoramaStitcher {
    private const val EQUIRECT_WIDTH = 2048
    private const val EQUIRECT_HEIGHT = 1024

    fun getSceneFile(context: Context, tourId: String, sceneId: String): File {
        val dir = File(context.filesDir, "tours/$tourId")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$sceneId.jpg")
    }

    suspend fun stitchCapturedFrames(
        context: Context,
        tourId: String,
        sceneId: String,
        frames: List<CapturedSectorFrame>,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(frames.isNotEmpty()) { "حداقل یک تصویر برای ساخت صحنه لازم است." }
            onProgress(0.08f)

            val outputFile = getSceneFile(context, tourId, sceneId)
            val outBitmap = Bitmap.createBitmap(EQUIRECT_WIDTH, EQUIRECT_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBitmap)
            drawSphericalAmbientBackdrop(canvas, EQUIRECT_WIDTH, EQUIRECT_HEIGHT)

            val sortedFrames = frames.sortedBy { it.yawDeg }
            val sectorArcWidth = if (sortedFrames.size >= 8) {
                (EQUIRECT_WIDTH.toFloat() / sortedFrames.size) * 1.38f
            } else {
                (EQUIRECT_WIDTH.toFloat() / max(1, sortedFrames.size)) * 1.18f
            }

            // Compute median anchor brightness from first frame for smooth luminance matching
            var anchorLuma: Float? = null

            sortedFrames.forEachIndexed { idx, frame ->
                val rawBmp = decodeSampledFile(frame.imageFile, 960, 720)
                if (rawBmp != null) {
                    val luma = estimateAverageLuma(rawBmp)
                    if (anchorLuma == null) anchorLuma = luma
                    val gain = if (luma > 1f) ((anchorLuma ?: luma) / luma).coerceIn(0.84f, 1.18f) else 1f
                    val balancedBmp = if (kotlin.math.abs(gain - 1f) > 0.03f) {
                        adjustLuminance(rawBmp, gain)
                    } else {
                        rawBmp
                    }

                    val feathered = createFeatheredTile(balancedBmp, horizontalFeatherRatio = 0.16f, verticalFeatherRatio = 0.14f)
                    if (balancedBmp !== rawBmp) balancedBmp.recycle()
                    rawBmp.recycle()

                    val normYaw = ((frame.yawDeg % 360f) + 360f) % 360f
                    val centerX = (normYaw / 360f) * EQUIRECT_WIDTH
                    val pitchOffsetPx = (frame.pitchDeg / 90f) * (EQUIRECT_HEIGHT * 0.28f)
                    val bandHeight = EQUIRECT_HEIGHT * 0.68f
                    val top = (EQUIRECT_HEIGHT - bandHeight) / 2f + pitchOffsetPx
                    val left = centerX - sectorArcWidth / 2f

                    val dst = RectF(left, top, left + sectorArcWidth, top + bandHeight)
                    canvas.drawBitmap(feathered, null, dst, null)

                    // Wrap-around seam continuity across 0° / 360° boundary
                    if (left < 0f) {
                        val wrapDst = RectF(left + EQUIRECT_WIDTH, top, left + EQUIRECT_WIDTH + sectorArcWidth, top + bandHeight)
                        canvas.drawBitmap(feathered, null, wrapDst, null)
                    } else if (left + sectorArcWidth > EQUIRECT_WIDTH) {
                        val wrapDst = RectF(left - EQUIRECT_WIDTH, top, left - EQUIRECT_WIDTH + sectorArcWidth, top + bandHeight)
                        canvas.drawBitmap(feathered, null, wrapDst, null)
                    }

                    feathered.recycle()
                }
                onProgress(0.15f + 0.72f * ((idx + 1).toFloat() / sortedFrames.size))
            }

            FileOutputStream(outputFile).use { fos ->
                outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            outBitmap.recycle()
            onProgress(1f)
            outputFile
        }
    }

    suspend fun importGalleryImages(
        context: Context,
        tourId: String,
        sceneId: String,
        uris: List<Uri>,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(uris.isNotEmpty()) { "تصویری انتخاب نشده است." }
            onProgress(0.1f)
            val outputFile = getSceneFile(context, tourId, sceneId)

            if (uris.size == 1) {
                val bmp = decodeSampledUri(context, uris.first(), 2048, 1024)
                    ?: throw IllegalStateException("خطا در خواندن تصویر از گالری")
                val aspect = bmp.width.toFloat() / max(1, bmp.height)

                val outBitmap = Bitmap.createBitmap(EQUIRECT_WIDTH, EQUIRECT_HEIGHT, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(outBitmap)
                if (aspect >= 1.75f) {
                    // Already panoramic / equirectangular image -> fill canvas crisply
                    canvas.drawBitmap(bmp, null, Rect(0, 0, EQUIRECT_WIDTH, EQUIRECT_HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))
                } else {
                    // Single standard photo -> blend onto spherical backdrop
                    drawSphericalAmbientBackdrop(canvas, EQUIRECT_WIDTH, EQUIRECT_HEIGHT)
                    val feathered = createFeatheredTile(bmp, horizontalFeatherRatio = 0.12f, verticalFeatherRatio = 0.14f)
                    val targetW = EQUIRECT_WIDTH * 0.72f
                    val targetH = EQUIRECT_HEIGHT * 0.72f
                    val left = (EQUIRECT_WIDTH - targetW) / 2f
                    val top = (EQUIRECT_HEIGHT - targetH) / 2f
                    canvas.drawBitmap(feathered, null, RectF(left, top, left + targetW, top + targetH), null)
                    feathered.recycle()
                }
                bmp.recycle()
                onProgress(0.85f)
                FileOutputStream(outputFile).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
                outBitmap.recycle()
            } else {
                // Multi-photo panoramic strip stitching from pre-captured gallery images
                val outBitmap = Bitmap.createBitmap(EQUIRECT_WIDTH, EQUIRECT_HEIGHT, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(outBitmap)
                drawSphericalAmbientBackdrop(canvas, EQUIRECT_WIDTH, EQUIRECT_HEIGHT)

                val sliceW = EQUIRECT_WIDTH.toFloat() / uris.size
                val tileW = sliceW * 1.24f
                val tileH = EQUIRECT_HEIGHT * 0.72f
                val top = (EQUIRECT_HEIGHT - tileH) / 2f

                uris.forEachIndexed { idx, uri ->
                    val bmp = decodeSampledUri(context, uri, 960, 720)
                    if (bmp != null) {
                        val feathered = createFeatheredTile(bmp, horizontalFeatherRatio = 0.16f, verticalFeatherRatio = 0.14f)
                        bmp.recycle()
                        val centerX = (idx + 0.5f) * sliceW
                        val left = centerX - tileW / 2f
                        canvas.drawBitmap(feathered, null, RectF(left, top, left + tileW, top + tileH), null)
                        if (left < 0f) {
                            canvas.drawBitmap(feathered, null, RectF(left + EQUIRECT_WIDTH, top, left + EQUIRECT_WIDTH + tileW, top + tileH), null)
                        } else if (left + tileW > EQUIRECT_WIDTH) {
                            canvas.drawBitmap(feathered, null, RectF(left - EQUIRECT_WIDTH, top, left - EQUIRECT_WIDTH + tileW, top + tileH), null)
                        }
                        feathered.recycle()
                    }
                    onProgress(0.15f + 0.72f * ((idx + 1).toFloat() / uris.size))
                }
                FileOutputStream(outputFile).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
                outBitmap.recycle()
            }

            onProgress(1f)
            outputFile
        }
    }

    private fun drawSphericalAmbientBackdrop(canvas: Canvas, w: Int, h: Int) {
        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    Color.rgb(12, 18, 30),
                    Color.rgb(22, 32, 48),
                    Color.rgb(18, 25, 38),
                    Color.rgb(10, 14, 22)
                ),
                floatArrayOf(0f, 0.35f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), skyPaint)
    }

    private fun createFeatheredTile(
        source: Bitmap,
        horizontalFeatherRatio: Float,
        verticalFeatherRatio: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(result)
        c.drawBitmap(source, 0f, 0f, null)

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }

        // Horizontal cosine-like feather mask
        val fw = (w * horizontalFeatherRatio).coerceAtLeast(8f)
        maskPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, fw / w, 1f - (fw / w), 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)

        // Vertical soft vignette feather for seamless zenith/nadir blend
        val fh = (h * verticalFeatherRatio).coerceAtLeast(8f)
        maskPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, fh / h, 1f - (fh / h), 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)

        return result
    }

    private fun estimateAverageLuma(bmp: Bitmap): Float {
        val stepX = max(1, bmp.width / 16)
        val stepY = max(1, bmp.height / 16)
        var sum = 0.0
        var count = 0
        for (y in 0 until bmp.height step stepY) {
            for (x in 0 until bmp.width step stepX) {
                val p = bmp.getPixel(x, y)
                val luma = 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
                sum += luma
                count++
            }
        }
        return if (count > 0) (sum / count).toFloat() else 128f
    }

    private fun adjustLuminance(source: Bitmap, gain: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val cm = android.graphics.ColorMatrix().apply {
            setScale(gain, gain, gain, 1f)
        }
        val paint = Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(cm)
        }
        c.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun decodeSampledFile(file: File, reqW: Int, reqH: Int): Bitmap? {
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeSampledUri(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
        opts.inJustDecodeBounds = false
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun calculateInSampleSize(opts: BitmapFactory.Options, reqW: Int, reqH: Int): Int {
        val (h, w) = opts.outHeight to opts.outWidth
        var inSampleSize = 1
        if (h > reqH || w > reqW) {
            val halfH = h / 2
            val halfW = w / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }
}
