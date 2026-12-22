package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import kotlin.math.max
import kotlin.math.roundToInt

class AttachmentStorage(context: Context) {
    private val appContext = context.applicationContext
    private val memoryCache: MutableMap<String, Bitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
                return size > 24
            }
        }
    )

    companion object {
        private const val TAG = "AttachmentStorage"
        private const val MAX_DIMENSION_PX = 1280
        private const val CACHE_DIR_NAME = "nexora_images"
    }

    suspend fun decodeFromUri(uri: Uri): Pair<Bitmap, String>? = withContext(Dispatchers.IO) {
        try {
            val displayName = resolveDisplayName(uri)
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val longest = max(width, height)
                    if (longest > MAX_DIMENSION_PX && longest > 0) {
                        val scale = MAX_DIMENSION_PX.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (width * scale).roundToInt().coerceAtLeast(1),
                            (height * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                }
            } else {
                decodeLegacyScaledBitmap(uri)
            } ?: return@withContext null

            bitmap to displayName
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode image from URI", e)
            null
        }
    }

    private fun decodeLegacyScaledBitmap(uri: Uri): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val rawW = boundsOptions.outWidth
        val rawH = boundsOptions.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var inSampleSize = 1
        while (max(rawW / inSampleSize, rawH / inSampleSize) > MAX_DIMENSION_PX) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }?.takeIf { it.isNotBlank() }?.take(100) ?: "Image"
        } catch (_: Exception) {
            "Image"
        }
    }

    fun getMemoryBitmap(messageId: String): Bitmap? = memoryCache[messageId]

    suspend fun saveMessageImage(messageId: String, bitmap: Bitmap) {
        memoryCache[messageId] = bitmap
        withContext(Dispatchers.IO) {
            try {
                val dir = File(appContext.filesDir, CACHE_DIR_NAME)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, "$messageId.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to cache message thumbnail locally", e)
            }
        }
    }

    suspend fun loadMessageImage(messageId: String): Bitmap? {
        memoryCache[messageId]?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val file = File(File(appContext.filesDir, CACHE_DIR_NAME), "$messageId.jpg")
                if (!file.exists()) return@withContext null
                BitmapFactory.decodeFile(file.absolutePath)?.also { bmp ->
                    memoryCache[messageId] = bmp
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read cached thumbnail", e)
                null
            }
        }
    }

    suspend fun deleteMessageImages(messageIds: List<String>) {
        messageIds.forEach { memoryCache.remove(it) }
        withContext(Dispatchers.IO) {
            val dir = File(appContext.filesDir, CACHE_DIR_NAME)
            if (!dir.exists()) return@withContext
            messageIds.forEach { id ->
                runCatching { File(dir, "$id.jpg").delete() }
            }
        }
    }
}
