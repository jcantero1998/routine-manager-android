package com.forge.workout.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

class ImageStorageManager(
    private val context: Context,
) {
    private val imagesDir: File
        get() = File(context.filesDir, "exercise_images").apply {
            if (!exists()) mkdirs()
        }

    fun fileFor(relativeName: String): File = File(imagesDir, relativeName)

    suspend fun importFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1600) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@withContext null

            val fileName = "${UUID.randomUUID()}.jpg"
            val dest = File(imagesDir, fileName)
            FileOutputStream(dest).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            bitmap.recycle()
            fileName
        }.getOrNull()
    }

    suspend fun deleteImages(relativeNames: List<String>) = withContext(Dispatchers.IO) {
        relativeNames.forEach { name ->
            runCatching { File(imagesDir, name).delete() }
        }
    }

    suspend fun copyImage(relativeName: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(imagesDir, relativeName)
            if (!src.exists()) return@withContext null
            val ext = src.extension.ifBlank { "jpg" }
            val destName = "${UUID.randomUUID()}.$ext"
            src.copyTo(File(imagesDir, destName), overwrite = true)
            destName
        }.getOrNull()
    }

    suspend fun pruneOrphans(referencedRelativeNames: Set<String>): Int = withContext(Dispatchers.IO) {
        var removed = 0
        imagesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in referencedRelativeNames) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    removed += 1
                }
            }
        }
        removed
    }

    suspend fun deleteAllImages() = withContext(Dispatchers.IO) {
        imagesDir.listFiles()?.forEach { file ->
            if (file.isFile) runCatching { file.delete() }
        }
    }
}
