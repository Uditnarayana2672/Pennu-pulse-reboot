package app.pennypulse.core.voice

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.TranscriptFilter
import app.pennypulse.domain.voice.TranscriptVerdict
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Android's ON-DEVICE recognizer (S8-C2, API 31+). Only `createOnDeviceSpeechRecognizer` is ever used: the standard recognizer
 * may send audio to Google, so it is never created here, and no "prefer offline" flag stands in for it
 * (checked by tools/check_no_cloud_stt.sh and the Konsist rule). Below API 31 there is no on-device recognizer.
 */
class AndroidOnDeviceSpeechInput internal constructor(
    private val context: Context,
    private val micPermission: MicPermission,
    private val main: CoroutineDispatcher,
) : SpeechInput {
    constructor(context: Context) : this(
        context.applicationContext,
        MicPermission { context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED },
        Dispatchers.Main.immediate,
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var active: SpeechRecognizer? = null

    override suspend fun availability(language: String?): SpeechAvailability {
        if (!micPermission.granted()) return SpeechAvailability.NO_PERMISSION
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            return SpeechAvailability.NO_ON_DEVICE_RECOGNIZER
        }
        if (language == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return SpeechAvailability.READY
        return withContext(main) { languageStatus(language) }
    }

    /** Asks Android to fetch the on-device language pack (API 33+). The system shows its own progress; no audio is involved. */
    suspend fun requestLanguagePack(language: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return
        withContext(main) {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            try {
                recognizer.triggerModelDownload(baseIntent(language))
            } finally {
                recognizer.destroy()
            }
        }
    }

    override fun listen(config: ListenConfig): Flow<SpeechEvent> = callbackFlow {
        if (!micPermission.granted()) {
            send(SpeechEvent.Error(SpeechErrorKind.PERMISSION_DENIED))
            send(SpeechEvent.Ended)
            close()
            return@callbackFlow
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            send(SpeechEvent.Error(SpeechErrorKind.NOT_AVAILABLE))
            send(SpeechEvent.Ended)
            close()
            return@callbackFlow
        }
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        active = recognizer
        var began = false
        var lastPartial = ""
        var finished = false

        fun finish(event: SpeechEvent) {
            if (finished) return
            finished = true
            trySend(event)
            trySend(SpeechEvent.Ended)
            close()
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                trySend(SpeechEvent.Ready)
            }

            override fun onBeginningOfSpeech() {
                began = true
            }

            override fun onRmsChanged(rmsdB: Float) {
                trySend(SpeechEvent.Level(levelFromDb(rmsdB)))
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.firstText().orEmpty()
                if (text.isNotBlank() && text != lastPartial) {
                    lastPartial = text
                    began = true
                    trySend(SpeechEvent.Partial(text))
                }
            }

            override fun onResults(results: Bundle?) {
                val verdict = TranscriptFilter.check(results?.firstText() ?: lastPartial)
                finish(
                    when (verdict) {
                        is TranscriptVerdict.Heard -> SpeechEvent.Final(verdict.text, SpeechEngine.ANDROID_ON_DEVICE)
                        TranscriptVerdict.NothingHeard -> SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD)
                    },
                )
            }

            override fun onError(error: Int) = finish(SpeechEvent.Error(recognizerErrorKind(error)))
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        recognizer.startListening(baseIntent(config.language, config.silenceStopMillis))

        // No speech in time: stop and say so. The recogniser's own timeout differs by phone, so ours decides (S8-C8).
        launch {
            delay(config.noSpeechMillis.toLong())
            if (!began && !finished) {
                recognizer.cancel()
                finish(SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD))
            }
        }
        // Hard cap: stop listening, the recogniser then delivers what it has.
        launch {
            delay(config.maxSeconds * MS)
            if (!finished) recognizer.stopListening()
        }

        awaitClose {
            active = null
            recognizer.cancel()
            recognizer.destroy()
        }
    }.flowOn(main)

    override fun stop() {
        handler.post { active?.stopListening() }
    }

    private suspend fun languageStatus(language: String): SpeechAvailability = suspendCancellableCoroutine { cont ->
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        fun done(result: SpeechAvailability) {
            recognizer.destroy()
            if (cont.isActive) cont.resume(result)
        }
        cont.invokeOnCancellation { recognizer.destroy() }
        recognizer.checkRecognitionSupport(
            baseIntent(language),
            context.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                    done(
                        when {
                            recognitionSupport.installedOnDeviceLanguages.any { sameLanguage(it, language) } -> SpeechAvailability.READY
                            recognitionSupport.supportedOnDeviceLanguages.any { sameLanguage(it, language) } ->
                                SpeechAvailability.LANGUAGE_PACK_MISSING
                            else -> SpeechAvailability.NO_ON_DEVICE_RECOGNIZER
                        },
                    )
                }

                // Cannot tell: let the person try rather than hide the mic.
                override fun onError(error: Int) = done(SpeechAvailability.READY)
            },
        )
    }

    private fun baseIntent(language: String?, silenceStopMillis: Int? = null): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (language != null) putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.forLanguageTag(language).toLanguageTag())
            if (silenceStopMillis != null) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceStopMillis.toLong())
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceStopMillis.toLong())
            }
        }

    private companion object {
        const val MS = 1_000L
    }
}

private fun Bundle.firstText(): String? = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

private fun sameLanguage(a: String, b: String): Boolean =
    Locale.forLanguageTag(a).language.equals(Locale.forLanguageTag(b).language, ignoreCase = true)

/** The recogniser reports about -2 dB (quiet) to 10 dB (loud); the meter wants 0..1. */
internal fun levelFromDb(rmsdB: Float): Float = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)

/** Android recogniser error code -> our error kind (LLD 10 §3). Pure, so it is tested without a phone. */
internal fun recognizerErrorKind(code: Int): SpeechErrorKind = when (code) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechErrorKind.NOTHING_HEARD
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechErrorKind.PERMISSION_DENIED
    // Mic taken, lost or broken mid-session.
    SpeechRecognizer.ERROR_AUDIO -> SpeechErrorKind.INTERRUPTED
    else -> SpeechErrorKind.ENGINE_FAILED
}
