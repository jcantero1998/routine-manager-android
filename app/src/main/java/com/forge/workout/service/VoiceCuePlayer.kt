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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class VoiceCuePlayer(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initMutex = Mutex()
    private val stateLock = Any()

    @Volatile
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<TextToSpeech?>? = null
    private var initCancelledFlag: AtomicBoolean? = null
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
        val (deferred, immediateEngine, cancelledFlag) = initMutex.withLock {
            synchronized(stateLock) {
                tts?.let { return@withLock Triple(null, it, null) }
                val existing = initDeferred
                if (existing != null) {
                    Triple(existing, null, initCancelledFlag)
                } else {
                    val created = CompletableDeferred<TextToSpeech?>()
                    val cancelled = AtomicBoolean(false)
                    initDeferred = created
                    initCancelledFlag = cancelled
                    val createOnMain = Runnable {
                        val holderRef = AtomicReference<TextToSpeech?>(null)
                        val syncStatusRef = AtomicReference<Int?>(null)
                        try {
                            val engine = TextToSpeech(context.applicationContext) { status ->
                                val instance = holderRef.get()
                                if (instance == null) {
                                    syncStatusRef.set(status)
                                    return@TextToSpeech
                                }
                                finishInit(instance, status, locale, created, cancelled)
                            }
                            holderRef.set(engine)
                            if (cancelled.get()) {
                                safeShutdown(engine)
                                return@Runnable
                            }
                            syncStatusRef.getAndSet(null)?.let { status ->
                                finishInit(engine, status, locale, created, cancelled)
                            }
                        } catch (err: Exception) {
                            Log.w(TAG, "TTS creation failed", err)
                            holderRef.get()?.let(::safeShutdown)
                            synchronized(stateLock) {
                                if (initDeferred === created) {
                                    tts = null
                                    initDeferred = null
                                    initCancelledFlag = null
                                }
                            }
                            created.complete(null)
                        }
                    }
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        createOnMain.run()
                    } else {
                        Handler(Looper.getMainLooper()).post(createOnMain)
                    }
                    Triple(created, null, cancelled)
                }
            }
        }

        if (immediateEngine != null) {
            locale?.let { safeApplyLocale(immediateEngine, it) }
            return immediateEngine
        }
        val activeDeferred = deferred ?: return null
        val engine = withTimeoutOrNull(4_000L) { activeDeferred.await() }
        if (engine == null) {
            // Mark attempt cancelled so a late-completing TextToSpeech callback shuts it down cleanly.
            cancelledFlag?.set(true)
            initMutex.withLock {
                synchronized(stateLock) {
                    if (initDeferred === activeDeferred) {
                        initDeferred = null
                        initCancelledFlag = null
                    }
                }
            }
        } else if (locale != null) {
            safeApplyLocale(engine, locale)
        }
        return engine
    }

    private fun finishInit(
        instance: TextToSpeech,
        status: Int,
        locale: Locale?,
        created: CompletableDeferred<TextToSpeech?>,
        cancelled: AtomicBoolean,
    ) {
        if (cancelled.get() || created.isCompleted) {
            safeShutdown(instance)
            return
        }
        if (status == TextToSpeech.SUCCESS) {
            try {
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
            } catch (err: Exception) {
                Log.w(TAG, "TTS configuration failed", err)
                safeShutdown(instance)
                synchronized(stateLock) {
                    if (initDeferred === created) {
                        tts = null
                        initDeferred = null
                        initCancelledFlag = null
                    }
                }
                created.complete(null)
                return
            }
            val shouldShutdown = synchronized(stateLock) {
                if (cancelled.get() || initDeferred !== created) {
                    true
                } else {
                    tts = instance
                    initDeferred = null
                    initCancelledFlag = null
                    false
                }
            }
            if (shouldShutdown) {
                safeShutdown(instance)
                created.complete(null)
            } else {
                created.complete(instance)
            }
        } else {
            Log.w(TAG, "TTS init returned error status=$status")
            safeShutdown(instance)
            synchronized(stateLock) {
                if (initDeferred === created) {
                    tts = null
                    initDeferred = null
                    initCancelledFlag = null
                }
            }
            created.complete(null)
        }
    }

    suspend fun speakAndWait(text: String, locale: Locale? = null, timeoutMs: Long = 5_000L) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = ensureInitialized(locale) ?: return

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        var focusRequest: AudioFocusRequest? = null
        if (audioManager != null) {
            try {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(speechAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } catch (_: Exception) {
                // Continue speaking best-effort even if focus request fails.
            }
        }

        val utteranceId = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waiters[utteranceId] = done

        try {
            val queued = try {
                engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId) == TextToSpeech.SUCCESS
            } catch (_: Exception) {
                false
            }

            if (!queued) {
                waiters.remove(utteranceId)
                return
            }

            withTimeoutOrNull(timeoutMs) {
                done.await()
            }
        } finally {
            waiters.remove(utteranceId)
            if (audioManager != null && focusRequest != null) {
                try {
                    audioManager.abandonAudioFocusRequest(focusRequest)
                } catch (_: Exception) {
                    // Ignore focus release errors during teardown.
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
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Ignore stop failures.
        }
    }

    fun shutdown() {
        stop()
        val toShutdown: TextToSpeech?
        synchronized(stateLock) {
            initCancelledFlag?.set(true)
            initCancelledFlag = null
            initDeferred?.complete(null)
            initDeferred = null
            toShutdown = tts
            tts = null
        }
        toShutdown?.let(::safeShutdown)
    }

    private fun safeApplyLocale(engine: TextToSpeech, locale: Locale) {
        try {
            applyLocale(engine, locale)
        } catch (_: Exception) {
            // Keep existing locale on transient TTS error.
        }
    }

    private fun safeShutdown(engine: TextToSpeech) {
        try {
            engine.shutdown()
        } catch (_: Exception) {
            // Ignore shutdown errors.
        }
    }

    private companion object {
        const val TAG = "VoiceCuePlayer"
    }
}
