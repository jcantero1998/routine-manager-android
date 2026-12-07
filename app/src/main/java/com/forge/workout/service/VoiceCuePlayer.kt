package com.forge.workout.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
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
import java.util.concurrent.atomic.AtomicReference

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

    private val speechAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private fun applyLocale(engine: TextToSpeech, target: Locale) {
        if (lastAppliedLocale == target) return
        val langRes = engine.setLanguage(target)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            val langOnly = Locale.forLanguageTag(target.language)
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
                    val holderRef = AtomicReference<TextToSpeech?>(null)
                    val syncStatusRef = AtomicReference<Int?>(null)
                    val createdRun = runCatching {
                        val engine = TextToSpeech(context.applicationContext) { status ->
                            val instance = holderRef.get()
                            if (instance == null) {
                                // Callback fired synchronously before constructor returned; handled below.
                                syncStatusRef.set(status)
                                return@TextToSpeech
                            }
                            finishInit(instance, status, locale, created)
                        }
                        holderRef.set(engine)
                        syncStatusRef.getAndSet(null)?.let { status ->
                            finishInit(engine, status, locale, created)
                        }
                    }
                    if (createdRun.isFailure) {
                        Log.w("VoiceCuePlayer", "TTS creation failed", createdRun.exceptionOrNull())
                        runCatching { holderRef.get()?.shutdown() }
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

    private fun finishInit(
        instance: TextToSpeech,
        status: Int,
        locale: Locale?,
        created: CompletableDeferred<TextToSpeech?>,
    ) {
        if (created.isCompleted) return
        if (status == TextToSpeech.SUCCESS) {
            runCatching {
                instance.setAudioAttributes(speechAttributes)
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
            Log.w("VoiceCuePlayer", "TTS init returned error status=$status")
            runCatching { instance.shutdown() }
            tts = null
            initDeferred = null
            created.complete(null)
        }
    }

    suspend fun speakAndWait(text: String, locale: Locale? = null, timeoutMs: Long = 5000L) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = ensureInitialized(locale) ?: return

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        var focusRequest: AudioFocusRequest? = null
        if (audioManager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(speechAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                focusRequest = req
                runCatching { audioManager.requestAudioFocus(req) }
            } else {
                @Suppress("DEPRECATION")
                runCatching {
                    audioManager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                    )
                }
            }
        }

        val utteranceId = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waiters[utteranceId] = done

        try {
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
        } finally {
            waiters.remove(utteranceId)
            if (audioManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { audioManager.abandonAudioFocus(null) }
                }
            }
        }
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
