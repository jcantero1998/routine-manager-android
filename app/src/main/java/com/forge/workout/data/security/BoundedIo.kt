package com.forge.workout.data.security

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import okhttp3.ResponseBody

object BoundedIo {
    const val MAX_BACKUP_JSON_BYTES = 20 * 1024 * 1024
    const val MAX_IMAGE_INPUT_BYTES = 15 * 1024 * 1024
    const val MAX_AUTH_RESPONSE_BYTES = 1 * 1024 * 1024
    const val MAX_AI_RESPONSE_BYTES = 4 * 1024 * 1024
    const val MAX_SYNC_RESPONSE_BYTES = 16 * 1024 * 1024

    fun readBytesBounded(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Payload exceeds $maxBytes bytes limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun readTextBounded(input: InputStream, maxBytes: Int): String =
        String(readBytesBounded(input, maxBytes), StandardCharsets.UTF_8)

    fun readBodyStringBounded(body: ResponseBody, maxBytes: Int): String =
        body.byteStream().use { stream ->
            readTextBounded(stream, maxBytes)
        }
}
