package com.forge.workout.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class VoiceCuePlayer(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initMutex = Mutex()
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<TextToSpeech?>? = null
    private var speakJob: Job? = null
    private val waiters = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    @Volatile
    private var lastAppliedLocale: Locale? = null

    private fun applyLocale(engine: TextToSpeech, target: Locale) {
        if (lastAppliedLocale == target) return
        val langRes = engine.setLanguage(target)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            val langOnly = Locale(target.language)
            val fallbackRes = if (langOnly != target) engine.setLanguage(langOnly) else langRes
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        }
        lastAppliedLocale = target
    }

    private suspend fun ensureInitialized(locale: Locale?): TextToSpeech? {
        val ready = initMutex.withLock {
            tts?.let { return@withLock null to it }
            val existing = initDeferred
            if (existing != null) {
                existing to null
            } else {
                val created = CompletableDeferred<TextToSpeech?>()
                initDeferred = created
                val createOnMain = Runnable {
                    var holder: TextToSpeech? = null
                    val createdRun = runCatching {
                        holder = TextToSpeech(context.applicationContext) { status ->
                            val instance = holder
                            if (status == TextToSpeech.SUCCESS && instance != null) {
                                runCatching {
                                    applyLocale(instance, locale ?: Locale.getDefault())
                                    instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                        override fun onStart(utteranceId: String?) = Unit
                                        override fun onDone(utteranceId: String?) {
                                            utteranceId?.let { waiters.remove(it)?.complete(Unit) }
                                        }
                                        @Deprecated("Deprecated in Java")
                                        override fun onError(utteranceId: String?) {
                                            utteranceId?.let { waiters.remove(it)?.complete(Unit) }
                                        }
                                        override fun onError(utteranceId: String?, errorCode: Int) {
                                            utteranceId?.let { waiters.remove(it)?.complete(Unit) }
                                        }
                                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                            utteranceId?.let { waiters.remove(it)?.complete(Unit) }
                                        }
                                    })
                                }
                                tts = instance
                                created.complete(instance)
                            } else {
                                runCatching { instance?.shutdown() }
                                tts = null
                                initDeferred = null
                                created.complete(null)
                            }
                        }
                    }
                    if (createdRun.isFailure) {
                        runCatching { holder?.shutdown() }
                        tts = null
                        initDeferred = null
                        created.complete(null)
                    }
                }
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    createOnMain.run()
                } else {
                    Handler(Looper.getMainLooper()).post(createOnMain)
                }
                created to null
            }
        }

        val (_, immediateEngine) = ready
        if (immediateEngine != null) {
            locale?.let { runCatching { applyLocale(immediateEngine, it) } }
            return immediateEngine
        }
        val deferred = ready.first ?: return null
        val engine = withTimeoutOrNull(4000L) { deferred.await() }
        if (engine == null) {
            initMutex.withLock {
                if (initDeferred === deferred) {
                    initDeferred = null
                }
            }
        } else if (locale != null) {
            runCatching { applyLocale(engine, locale) }
        }
        return engine
    }

    suspend fun speakAndWait(text: String, locale: Locale? = null, timeoutMs: Long = 5000L) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = ensureInitialized(locale) ?: return

        val utteranceId = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waiters[utteranceId] = done

        val queued = runCatching {
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId) == TextToSpeech.SUCCESS
        }.getOrDefault(false)

        if (!queued) {
            waiters.remove(utteranceId)
            return
        }

        withTimeoutOrNull(timeoutMs) {
            done.await()
        }
        waiters.remove(utteranceId)
    }

    fun speak(text: String, locale: Locale? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        speakJob?.cancel()
        speakJob = scope.launch {
            speakAndWait(clean, locale = locale)
        }
    }

    fun stop() {
        speakJob?.cancel()
        speakJob = null
        waiters.values.forEach { it.complete(Unit) }
        waiters.clear()
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        initDeferred = null
    }
}
