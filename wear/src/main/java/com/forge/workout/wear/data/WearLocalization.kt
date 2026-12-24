package com.forge.workout.wear.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object WearLocalization {
    fun localizedContext(context: Context, langCode: String): Context {
        val tag = when (langCode.lowercase(Locale.ROOT)) {
            "es" -> "es"
            "en" -> "en"
            else -> return context
        }
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
        }
        return context.createConfigurationContext(config)
    }
}
