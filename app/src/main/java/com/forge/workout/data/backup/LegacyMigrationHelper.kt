package com.forge.workout.data.backup

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed interface LegacyMigrationUriResult {
    data class Data(val rawSnapshotJson: String) : LegacyMigrationUriResult
    data object Empty : LegacyMigrationUriResult
    data object CloudAccount : LegacyMigrationUriResult
    data class Invalid(val reason: String) : LegacyMigrationUriResult
}

data class LegacyInstallInfo(
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val hasLegacyTwaPrefs: Boolean,
)

object LegacyMigrationCodec {
    const val SCHEME = "com.forge.workout"
    const val HOST = "migrate"
    const val BRIDGE_PATH = "/migrate-to-native"
    const val NGSW_BYPASS_QUERY = "ngsw-bypass=true"
    const val MAX_DECOMPRESSED_BYTES = 5 * 1024 * 1024

    fun buildBridgeUrl(baseUrl: String): String =
        "${baseUrl.trimEnd('/')}$BRIDGE_PATH?$NGSW_BYPASS_QUERY"

    fun decodeCallbackUri(rawUri: String): LegacyMigrationUriResult {
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull()
            ?: return LegacyMigrationUriResult.Invalid("Malformed URI")

        if (!SCHEME.equals(uri.scheme, ignoreCase = true) ||
            !HOST.equals(uri.host, ignoreCase = true)
        ) {
            return LegacyMigrationUriResult.Invalid("Unexpected scheme or host")
        }

        val rawParams = uri.rawFragment?.takeIf { it.isNotBlank() }
            ?: uri.rawQuery?.takeIf { it.isNotBlank() }
            ?: return LegacyMigrationUriResult.Invalid("Missing migration parameters")

        val params = parseParams(rawParams)
        when (params["status"]?.lowercase()) {
            "empty" -> return LegacyMigrationUriResult.Empty
            "cloud" -> return LegacyMigrationUriResult.CloudAccount
        }

        val version = params["v"]
        if (version != null && version != "1") {
            return LegacyMigrationUriResult.Invalid("Unsupported migration payload version: $version")
        }

        val encoded = params["d"]?.takeIf { it.isNotBlank() }
            ?: return LegacyMigrationUriResult.Invalid("Missing payload data")

        val decodedBytes = runCatching { decodeBase64Url(encoded) }.getOrElse {
            return LegacyMigrationUriResult.Invalid("Invalid base64url payload")
        }

        val enc = params["enc"]?.lowercase() ?: "gzip"
        val rawJsonBytes = when (enc) {
            "gzip" -> runCatching { gunzipBounded(decodedBytes) }.getOrElse { err ->
                return LegacyMigrationUriResult.Invalid(err.message ?: "Corrupt gzip payload")
            }
            "raw" -> {
                if (decodedBytes.size > MAX_DECOMPRESSED_BYTES) {
                    return LegacyMigrationUriResult.Invalid("Payload exceeds size limit")
                }
                decodedBytes
            }
            else -> return LegacyMigrationUriResult.Invalid("Unsupported encoding: $enc")
        }

        val jsonText = String(rawJsonBytes, StandardCharsets.UTF_8)
        if (jsonText.isBlank()) {
            return LegacyMigrationUriResult.Invalid("Empty migration JSON")
        }
        return LegacyMigrationUriResult.Data(jsonText)
    }

    fun encodePayloadForTest(rawJson: String, gzip: Boolean = true): String {
        val rawBytes = rawJson.toByteArray(StandardCharsets.UTF_8)
        val payloadBytes = if (gzip) {
            ByteArrayOutputStream().use { out ->
                GZIPOutputStream(out).use { gz -> gz.write(rawBytes) }
                out.toByteArray()
            }
        } else {
            rawBytes
        }
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes)
        val enc = if (gzip) "gzip" else "raw"
        return "$SCHEME://$HOST#v=1&enc=$enc&d=$b64"
    }

    private fun decodeBase64Url(input: String): ByteArray {
        val cleaned = input.replace(" ", "").replace("\n", "").replace("\r", "")
        val mod = cleaned.length % 4
        val padded = when (mod) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return Base64.getUrlDecoder().decode(padded)
    }

    private fun gunzipBounded(compressed: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gz ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = gz.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) {
                    error("Compressed payload exceeds $MAX_DECOMPRESSED_BYTES bytes")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun parseParams(raw: String): Map<String, String> =
        raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
            val value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
            key to value
        }.toMap()
}

object LegacyTwaDetector {

    internal const val TWA_LAUNCHER_PREFS_NAME = "TrustedWebActivityLauncherPrefs"
    internal const val TWA_PROVIDER_PACKAGE_KEY = "KEY_PROVIDER_PACKAGE"

    fun isLegacyTwaPrefFileName(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.contains("androidbrowserhelper") ||
            lower.contains("twa") ||
            lower.contains("trustedwebactivity")
    }

    fun readLastTwaProviderPackage(context: Context): String? = runCatching {
        val prefsFile = File(
            File(context.applicationInfo.dataDir, "shared_prefs"),
            "$TWA_LAUNCHER_PREFS_NAME.xml",
        )
        if (!prefsFile.exists()) return@runCatching null
        context.getSharedPreferences(TWA_LAUNCHER_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(TWA_PROVIDER_PACKAGE_KEY, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    fun shouldPromptLegacyMigration(
        firstInstallTime: Long,
        lastUpdateTime: Long,
        hasLegacyTwaPrefs: Boolean,
        isNativeDbEmpty: Boolean,
        alreadyHandled: Boolean,
        isSignedIn: Boolean,
    ): Boolean {
        if (alreadyHandled || !isNativeDbEmpty || isSignedIn) return false
        val upgraded = firstInstallTime > 0L && lastUpdateTime > firstInstallTime
        return upgraded || hasLegacyTwaPrefs
    }

    fun inspectInstallState(context: Context): LegacyInstallInfo {
        val pkgInfo = runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
        }.getOrNull()

        val hasLegacyTwaPrefs = runCatching {
            val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
            prefsDir.exists() && prefsDir.listFiles()?.any { f ->
                isLegacyTwaPrefFileName(f.name)
            } == true
        }.getOrDefault(false)

        return LegacyInstallInfo(
            firstInstallTime = pkgInfo?.firstInstallTime ?: 0L,
            lastUpdateTime = pkgInfo?.lastUpdateTime ?: 0L,
            hasLegacyTwaPrefs = hasLegacyTwaPrefs,
        )
    }
}
