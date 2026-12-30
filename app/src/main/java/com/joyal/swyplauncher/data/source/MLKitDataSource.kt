package com.joyal.swyplauncher.data.source

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.StringRes
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.repository.MLKitRepository
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.util.MlKitInitializer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class MLKitDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferencesRepository: PreferencesRepository
) : MLKitRepository {
    @Volatile
    private var digitalInkRecognizer: DigitalInkRecognizer? = null
    private var speechRecognizer: SpeechRecognizer? = null

    // One initialization at a time; later callers find the client already created
    private val initMutex = Mutex()

    // Creating the ML Kit client is slow (it sets up the recognizer's component graph), and this
    // is called while the assistant's first frame is being composed. Keep it off the main thread.
    override suspend fun initializeDigitalInkRecognizer(): Result<Unit> = initMutex.withLock {
        withContext(Dispatchers.Default) {
            initializeDigitalInkRecognizerInternal()
        }
    }

    private suspend fun initializeDigitalInkRecognizerInternal(): Result<Unit> =
        suspendCancellableCoroutine { continuation ->
            try {
                // If already initialized, return success immediately
                if (digitalInkRecognizer != null) {
                    if (continuation.isActive) {
                        continuation.resume(Result.success(Unit))
                    }
                    return@suspendCancellableCoroutine
                }

                MlKitInitializer.ensureInitialized(context)

                val modelIdentifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US")
                if (modelIdentifier == null) {
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(Exception("Failed to create model identifier")))
                    }
                    return@suspendCancellableCoroutine
                }

                val model = DigitalInkRecognitionModel.builder(modelIdentifier).build()

                // Check if model was previously downloaded using SharedPreferences
                if (preferencesRepository.hasDownloadedHandwritingModel()) {
                    // Model was downloaded before, directly initialize the recognizer
                    val options = DigitalInkRecognizerOptions.builder(model).build()
                    digitalInkRecognizer = DigitalInkRecognition.getClient(options)
                    if (continuation.isActive) {
                        continuation.resume(Result.success(Unit))
                    }
                    return@suspendCancellableCoroutine
                }

                // First time initialization - check and download if needed
                val modelManager = com.google.mlkit.common.model.RemoteModelManager.getInstance()

                // Check if model is already downloaded
                modelManager.isModelDownloaded(model)
                    .addOnSuccessListener { isDownloaded ->
                        if (isDownloaded) {
                            // Model already downloaded, just initialize the recognizer
                            val options = DigitalInkRecognizerOptions.builder(model).build()
                            digitalInkRecognizer = DigitalInkRecognition.getClient(options)
                            preferencesRepository.setHandwritingModelDownloaded()
                            if (continuation.isActive) {
                                continuation.resume(Result.success(Unit))
                            }
                        } else {
                            // Download model if needed
                            modelManager.download(
                                model,
                                com.google.mlkit.common.model.DownloadConditions.Builder().build()
                            )
                                .addOnSuccessListener {
                                    val options = DigitalInkRecognizerOptions.builder(model).build()
                                    digitalInkRecognizer = DigitalInkRecognition.getClient(options)
                                    preferencesRepository.setHandwritingModelDownloaded()
                                    if (continuation.isActive) {
                                        continuation.resume(Result.success(Unit))
                                    }
                                }
                                .addOnFailureListener { e ->
                                    val errorMessage = when {
                                        e.message?.contains("network", ignoreCase = true) == true ||
                                                e.message?.contains(
                                                    "internet",
                                                    ignoreCase = true
                                                ) == true ->
                                            context.getString(R.string.handwriting_model_error_no_internet)

                                        e.message?.contains(
                                            "download",
                                            ignoreCase = true
                                        ) == true ->
                                            context.getString(R.string.handwriting_model_error_download_failed)

                                        else -> context.getString(R.string.handwriting_model_error_download_generic)
                                    }
                                    if (continuation.isActive) {
                                        continuation.resume(Result.failure(Exception(errorMessage)))
                                    }
                                }
                        }
                    }
                    .addOnFailureListener { e ->
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(Exception(context.getString(R.string.handwriting_model_error_check_status))))
                        }
                    }
            } catch (e: Exception) {
                if (continuation.isActive) {
                    continuation.resume(Result.failure(Exception(context.getString(R.string.handwriting_model_error_init))))
                }
            }
        }

    // Runs on Default so building the Ink object (one point at a time) doesn't
    // block the main thread while the user may be drawing the next stroke
    override suspend fun recognizeHandwriting(strokes: List<InkStroke>): Result<String> =
        withContext(Dispatchers.Default) {
            // The client may still be starting up in the background, or have been released by
            // cleanup(); wait for it instead of reporting "not ready".
            if (digitalInkRecognizer == null && preferencesRepository.hasDownloadedHandwritingModel()) {
                initializeDigitalInkRecognizer()
            }
            val result = recognizeHandwritingInternal(strokes)
            if (result.isSuccess || !isMarkedModelMissing()) return@withContext result

            // The mark came without its model, as with app data copied by a root backup app
            preferencesRepository.setHandwritingModelDownloaded(false)
            closeDigitalInkRecognizer()
            initializeDigitalInkRecognizer().fold(
                onSuccess = { recognizeHandwritingInternal(strokes) },
                onFailure = { Result.failure(it) }
            )
        }

    /** True only when the handwriting model is certainly not on this phone although it is marked as downloaded. */
    private suspend fun isMarkedModelMissing(): Boolean {
        if (!preferencesRepository.hasDownloadedHandwritingModel()) return false
        return suspendCancellableCoroutine { continuation ->
            try {
                MlKitInitializer.ensureInitialized(context)
                val model = DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US")
                    ?.let { DigitalInkRecognitionModel.builder(it).build() }
                if (model == null) {
                    continuation.resume(false)
                    return@suspendCancellableCoroutine
                }
                com.google.mlkit.common.model.RemoteModelManager.getInstance().isModelDownloaded(model)
                    .addOnSuccessListener { continuation.resume(!it) }
                    .addOnFailureListener { continuation.resume(false) }
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resume(false)
            }
        }
    }

    private suspend fun recognizeHandwritingInternal(strokes: List<InkStroke>): Result<String> =
        suspendCancellableCoroutine { continuation ->
            val recognizer = digitalInkRecognizer
            if (recognizer == null) {
                continuation.resume(Result.failure(Exception(context.getString(R.string.handwriting_recognizer_not_ready))))
                return@suspendCancellableCoroutine
            }

            if (strokes.isEmpty()) {
                continuation.resume(Result.success(""))
                return@suspendCancellableCoroutine
            }

            try {
                val inkBuilder = Ink.builder()

                strokes.forEach { stroke ->
                    val strokeBuilder = Ink.Stroke.builder()
                    stroke.points.forEach { point ->
                        strokeBuilder.addPoint(
                            Ink.Point.create(point.x, point.y, point.timestamp)
                        )
                    }
                    inkBuilder.addStroke(strokeBuilder.build())
                }

                val ink = inkBuilder.build()

                recognizer.recognize(ink)
                    .addOnSuccessListener { result ->
                        val recognizedText = result.candidates.firstOrNull()?.text ?: ""
                        continuation.resume(Result.success(recognizedText))
                    }
                    .addOnFailureListener { e ->
                        continuation.resume(Result.failure(e))
                    }
            } catch (e: Exception) {
                continuation.resume(Result.failure(e))
            }
        }

    /** One session of listening: ends by itself after its result or an error. */
    override fun startSpeechRecognition(): Flow<SpeechRecognitionResult> = callbackFlow {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            trySend(SpeechRecognitionResult.Error(R.string.voice_error_not_available))
            close()
            return@callbackFlow
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer

        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                trySend(SpeechRecognitionResult.Ready)
            }

            override fun onBeginningOfSpeech() {
                trySend(SpeechRecognitionResult.Speaking)
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Can be used for volume visualization
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                trySend(SpeechRecognitionResult.EndOfSpeech)
            }

            override fun onError(error: Int) {
                val message = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_error_permission
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.voice_error_network
                    SpeechRecognizer.ERROR_NO_MATCH -> R.string.voice_error_no_match
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> R.string.voice_error_busy
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_error_no_speech
                    else -> R.string.voice_error_stopped
                }
                trySend(SpeechRecognitionResult.Error(message))
                close()
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                trySend(
                    if (matches.isNullOrEmpty()) SpeechRecognitionResult.Error(R.string.voice_error_no_match)
                    else SpeechRecognitionResult.Success(matches[0])
                )
                close()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches =
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    trySend(SpeechRecognitionResult.PartialResult(matches[0]))
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }

        recognizer.setRecognitionListener(listener)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Set longer silence timeouts to keep listening until user speaks or stops manually
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10000)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                10000
            )
        }

        recognizer.startListening(intent)

        awaitClose {
            recognizer.stopListening()
            recognizer.destroy()
            speechRecognizer = null
        }
    }

    override fun stopSpeechRecognition() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            // Ignore cleanup errors
        } finally {
            speechRecognizer = null
        }
    }

    override fun cleanup() {
        closeDigitalInkRecognizer()
        stopSpeechRecognition()
    }

    private fun closeDigitalInkRecognizer() {
        try {
            digitalInkRecognizer?.close()
        } catch (e: Exception) {
            // Ignore cleanup errors
        } finally {
            digitalInkRecognizer = null
        }
    }
}

sealed class SpeechRecognitionResult {
    data object Ready : SpeechRecognitionResult()
    data object Speaking : SpeechRecognitionResult()
    data object EndOfSpeech : SpeechRecognitionResult()
    data class PartialResult(val text: String) : SpeechRecognitionResult()
    data class Success(val text: String) : SpeechRecognitionResult()
    data class Error(@param:StringRes val message: Int) : SpeechRecognitionResult()
}