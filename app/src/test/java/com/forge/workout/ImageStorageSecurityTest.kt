package com.forge.workout

import com.forge.workout.data.repository.ImageStorageManager
import com.forge.workout.data.sync.PwaSyncCodec
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageStorageSecurityTest {

    @Test
    fun `isSafeLocalFileName rejects path traversal and accepts valid generated filenames`() {
        assertTrue(ImageStorageManager.isSafeLocalFileName("abc-123_def.jpg"))
        assertTrue(ImageStorageManager.isSafeLocalFileName("img_0123456789abcdef.jpg"))

        assertFalse(ImageStorageManager.isSafeLocalFileName(""))
        assertFalse(ImageStorageManager.isSafeLocalFileName(".hidden"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("../ai_conversations_v1.json"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("../../shared_prefs/forge_auth_secure.xml"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("sub/file.jpg"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("sub\\file.jpg"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("foo..bar.jpg"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("file\u0000.jpg"))
        assertFalse(ImageStorageManager.isSafeLocalFileName("a".repeat(129) + ".jpg"))
    }

    @Test
    fun `extractRemoteImages drops cleartext http urls and retains https and data urls`() {
        val obj = buildJsonObject {
            put(
                "forgeImages",
                buildJsonArray {
                    add(JsonPrimitive("http://attacker.example/track.jpg"))
                    add(JsonPrimitive("https://cdn.example.com/ok.jpg"))
                    add(JsonPrimitive("data:image/jpeg;base64,AAAA"))
                },
            )
        }
        val extracted = PwaSyncCodec.extractRemoteImages(obj)
        assertEquals(
            listOf("https://cdn.example.com/ok.jpg", "data:image/jpeg;base64,AAAA"),
            extracted,
        )
    }
}
