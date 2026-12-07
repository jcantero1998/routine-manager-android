package com.forge.workout.ui.i18n

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.compositionLocalOf
import com.forge.workout.domain.model.AppLanguage
import java.util.Locale

val LocalAppLocale = compositionLocalOf<Locale> { Locale.getDefault() }

object ForgeLocale {
    fun systemLocale(): Locale =
        Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()

    fun resolveLocale(
        language: AppLanguage,
        system: Locale = systemLocale(),
    ): Locale = when (language) {
        AppLanguage.SYSTEM -> system
        AppLanguage.EN -> Locale.ENGLISH
        AppLanguage.ES -> Locale.forLanguageTag("es-ES")
    }

    fun isSpanish(
        language: AppLanguage,
        system: Locale = systemLocale(),
    ): Boolean = resolveLocale(language, system).language.equals("es", ignoreCase = true)

    fun localizedContext(
        base: Context,
        language: AppLanguage,
    ): Context {
        val targetLocale = resolveLocale(language)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(targetLocale)
        }
        return base.createConfigurationContext(config)
    }

    fun wrapActivityContext(
        base: Context,
        language: AppLanguage,
    ): Pair<Context, Configuration> {
        val localizedRes = localizedContext(base, language).resources
        val wrapper = LocalizedActivityContextWrapper(base, localizedRes)
        return wrapper to localizedRes.configuration
    }

    private class LocalizedActivityContextWrapper(
        base: Context,
        private val localizedResources: Resources,
    ) : ContextWrapper(base) {
        override fun getResources(): Resources = localizedResources
        override fun getAssets(): AssetManager = localizedResources.assets
    }
}
