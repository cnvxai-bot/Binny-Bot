package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Safely copies user-selected avatar photos from the zero-permission Android Photo Picker
 * into app-private storage, downscaling to a crisp 320px thumbnail and caching decoded bitmaps.
 */
object CustomAvatarStorage {
    private const val DIR_NAME = "agent_avatars"
    private const val MAX_DIM_PX = 320
    private const val JPEG_QUALITY = 88

    private val bitmapCache = object : LruCache<String, ImageBitmap>(24) {}

    private fun avatarsDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    suspend fun importAvatarFromUri(
        context: Context,
        uri: Uri,
        ownerKey: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext null

            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null

            var sampleSize = 1
            while (max(srcW / sampleSize, srcH / sampleSize) > MAX_DIM_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val cropped = centerCropSquareAndScale(decoded, MAX_DIM_PX)
            if (cropped !== decoded) {
                decoded.recycle()
            }

            val safeKey = ownerKey.lowercase().replace(Regex("[^a-z0-9_-]+"), "_").take(40)
            val dir = avatarsDir(context)
            // Remove older photo variants for this same owner to keep storage tidy.
            dir.listFiles { f -> f.name.startsWith("${safeKey}_") }?.forEach { old ->
                bitmapCache.remove(old.absolutePath)
                runCatching { old.delete() }
            }

            val outFile = File(dir, "${safeKey}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            val imageBitmap = cropped.asImageBitmap()
            bitmapCache.put(outFile.absolutePath, imageBitmap)
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun deleteAvatarFile(path: String?) {
        if (path.isNullOrBlank()) return
        bitmapCache.remove(path)
        runCatching {
            val file = File(path)
            if (file.exists() && file.path.contains(DIR_NAME)) {
                file.delete()
            }
        }
    }

    fun getCachedBitmap(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return bitmapCache.get(path)
    }

    suspend fun loadBitmap(path: String?): ImageBitmap? = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext null
        bitmapCache.get(path)?.let { return@withContext it }
        val file = File(path)
        if (!file.exists() || !file.canRead()) return@withContext null
        val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            ?: return@withContext null
        val img = decoded.asImageBitmap()
        bitmapCache.put(path, img)
        img
    }

    private fun centerCropSquareAndScale(source: Bitmap, targetSize: Int): Bitmap {
        val side = min(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        val scale = targetSize.toFloat() / side.toFloat()
        val matrix = Matrix().apply { postScale(scale, scale) }
        return Bitmap.createBitmap(source, x, y, side, side, matrix, true)
    }
}
