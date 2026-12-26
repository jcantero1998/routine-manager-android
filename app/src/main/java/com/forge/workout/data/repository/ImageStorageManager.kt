package com.forge.workout.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.forge.workout.data.security.BoundedIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max

class ImageStorageManager(
    private val context: Context,
) {
    private val imagesDir: File
        get() = File(context.filesDir, "exercise_images").apply {
            if (!exists()) mkdirs()
        }

    fun fileFor(relativeName: String): File {
        require(isSafeLocalFileName(relativeName)) { "Unsafe image filename" }
        val baseDir = imagesDir
        val candidate = File(baseDir, relativeName)
        require(candidate.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) {
            "Image path escapes directory"
        }
        return candidate
    }

    private fun resolveSafeFile(relativeName: String): File? {
        if (!isSafeLocalFileName(relativeName)) return null
        return runCatching {
            val baseDir = imagesDir
            val candidate = File(baseDir, relativeName)
            if (candidate.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    fun isRemoteUrl(pathOrUrl: String): Boolean =
        pathOrUrl.startsWith("https://", ignoreCase = true)

    fun resolveModel(pathOrUrl: String): Any? {
        if (pathOrUrl.isBlank()) return null
        if (isRemoteUrl(pathOrUrl)) return pathOrUrl
        return resolveSafeFile(pathOrUrl)?.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun importFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                BoundedIo.readBytesBounded(stream, BoundedIo.MAX_IMAGE_INPUT_BYTES)
            } ?: return@withContext null
            importFromBytes(rawBytes).getOrNull()
        }.getOrNull()
    }

    fun importFromBytes(
        rawBytes: ByteArray,
        deterministicName: String? = null,
    ): Result<String> = runCatching {
        require(rawBytes.isNotEmpty()) { "Empty image bytes" }
        val fileName = deterministicName ?: "${UUID.randomUUID()}.jpg"
        require(isSafeLocalFileName(fileName)) { "Unsafe image filename" }
        val dest = fileFor(fileName)
        if (deterministicName != null && dest.exists() && dest.length() > 0L) {
            return@runCatching fileName
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid image payload" }

        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_DIMENSION_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: error("Could not decode bitmap")

        try {
            FileOutputStream(dest).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    "Bitmap compress failed"
                }
            }
        } finally {
            bitmap.recycle()
        }
        fileName
    }

    fun importFromBase64DataUrl(dataUrlOrBase64: String): Result<String> = runCatching {
        val trimmed = dataUrlOrBase64.trim()
        require(trimmed.isNotEmpty()) { "Blank image data" }
        val base64Part = if (trimmed.startsWith("data:", ignoreCase = true)) {
            val commaIdx = trimmed.indexOf(',')
            require(commaIdx in 0 until trimmed.length - 1) { "Invalid data URL" }
            trimmed.substring(commaIdx + 1)
        } else {
            trimmed
        }
        val decoded = Base64.decode(base64Part, Base64.DEFAULT)
        val deterministicName = "img_${sha256Prefix(decoded)}.jpg"
        importFromBytes(decoded, deterministicName = deterministicName).getOrThrow()
    }

    fun readAsBase64DataUrl(relativeName: String): String? = runCatching {
        if (isRemoteUrl(relativeName)) return@runCatching relativeName
        val file = resolveSafeFile(relativeName) ?: return@runCatching null
        if (!file.exists() || file.length() <= 0L) return@runCatching null
        val bytes = file.readBytes()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        "data:image/jpeg;base64,$b64"
    }.getOrNull()

    fun encodeSyncThumbnailDataUrl(
        relativeName: String,
        maxDimensionPx: Int = 720,
        initialQuality: Int = 68,
        maxEncodedBytes: Int = 180_000,
    ): String? = runCatching {
        if (isRemoteUrl(relativeName)) return@runCatching relativeName
        val file = resolveSafeFile(relativeName) ?: return@runCatching null
        if (!file.exists() || file.length() <= 0L) return@runCatching null
        val rawBytes = file.readBytes()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sampleSize = 1
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        while (maxDim / sampleSize > maxDimensionPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return@runCatching null

        val scaled = if (max(decoded.width, decoded.height) > maxDimensionPx) {
            val scale = maxDimensionPx.toFloat() / max(decoded.width, decoded.height).toFloat()
            val w = (decoded.width * scale).toInt().coerceAtLeast(1)
            val h = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, w, h, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        try {
            var quality = initialQuality
            var outBytes: ByteArray
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                outBytes = baos.toByteArray()
                quality -= 12
            } while (outBytes.size > maxEncodedBytes && quality >= 30)

            if (outBytes.size > maxEncodedBytes) return@runCatching null
            val b64 = Base64.encodeToString(outBytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        } finally {
            scaled.recycle()
        }
    }.getOrNull()

    suspend fun deleteImages(relativeNames: List<String>) = withContext(Dispatchers.IO) {
        relativeNames.forEach { name ->
            if (!isRemoteUrl(name)) {
                resolveSafeFile(name)?.let { file ->
                    runCatching { file.delete() }
                }
            }
        }
    }

    suspend fun copyImage(relativeName: String): String? = withContext(Dispatchers.IO) {
        if (isRemoteUrl(relativeName)) return@withContext relativeName
        runCatching {
            val src = resolveSafeFile(relativeName) ?: return@withContext null
            if (!src.exists()) return@withContext null
            val ext = src.extension.ifBlank { "jpg" }
            val destName = "${UUID.randomUUID()}.$ext"
            val dest = fileFor(destName)
            src.copyTo(dest, overwrite = true)
            destName
        }.getOrNull()
    }

    suspend fun pruneOrphans(referencedRelativeNames: Set<String>): Int = withContext(Dispatchers.IO) {
        val localReferenced = referencedRelativeNames.filterNot(::isRemoteUrl).toSet()
        var removed = 0
        imagesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in localReferenced) {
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

    private fun sha256Prefix(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(8).joinToString("") { b -> "%02x".format(b) }
    }

    companion object {
        private const val MAX_DIMENSION_PX = 1600
        private const val JPEG_QUALITY = 85
        private val SAFE_LOCAL_NAME_REGEX = Regex("^[A-Za-z0-9._-]+$")

        internal fun isSafeLocalFileName(relativeName: String): Boolean {
            if (relativeName.isEmpty() || relativeName.length > 128) return false
            if (relativeName.startsWith(".")) return false
            if (relativeName.contains("..")) return false
            return SAFE_LOCAL_NAME_REGEX.matches(relativeName)
        }
    }
}
