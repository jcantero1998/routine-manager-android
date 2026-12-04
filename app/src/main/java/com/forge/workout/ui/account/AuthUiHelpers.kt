package com.forge.workout.ui.account

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import com.forge.workout.R
import com.forge.workout.data.auth.AuthErrorCode
import com.forge.workout.ui.i18n.UiText

private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

fun isValidEmail(email: String): Boolean =
    EMAIL_REGEX.matches(email.trim())

fun AuthErrorCode.toUiText(): UiText = when (this) {
    AuthErrorCode.INVALID_CREDENTIALS -> UiText.Res(R.string.auth_error_invalid_credentials)
    AuthErrorCode.EMAIL_NOT_CONFIRMED -> UiText.Res(R.string.auth_error_email_not_confirmed)
    AuthErrorCode.EMAIL_ALREADY_IN_USE -> UiText.Res(R.string.auth_error_user_already_exists)
    AuthErrorCode.WEAK_PASSWORD -> UiText.Res(R.string.auth_error_weak_password)
    AuthErrorCode.NETWORK -> UiText.Res(R.string.auth_error_network)
    AuthErrorCode.SESSION_EXPIRED -> UiText.Res(R.string.auth_error_session_expired)
    AuthErrorCode.UNKNOWN -> UiText.Res(R.string.auth_error_unknown)
}

fun launchAuthCustomTab(context: Context, url: String) {
    val uri = Uri.parse(url)
    runCatching {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(context, uri)
    }.onFailure {
        runCatching {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}

private val CHROME_FALLBACK_PACKAGES = listOf(
    "com.android.chrome",
    "com.chrome.beta",
    "com.chrome.dev",
)

fun launchWebBridgeCustomTab(
    context: Context,
    url: String,
    preferredPackage: String? = null,
) {
    val uri = Uri.parse(url)
    runCatching {
        val customTabsPackage = preferredPackage
            ?.takeIf { it.isNotBlank() }
            ?.let { CustomTabsClient.getPackageName(context, listOf(it), true) }
            ?: CustomTabsClient.getPackageName(context, CHROME_FALLBACK_PACKAGES, false)
            ?: CustomTabsClient.getPackageName(context, null)
        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        if (!customTabsPackage.isNullOrBlank()) {
            customTabsIntent.intent.setPackage(customTabsPackage)
        }
        customTabsIntent.launchUrl(context, uri)
    }.onFailure {
        runCatching {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}
