package com.joyal.swyplauncher.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.joyal.swyplauncher.data.source.SpeechRecognitionResult
import com.joyal.swyplauncher.domain.model.RecognitionResult
import com.joyal.swyplauncher.domain.usecase.RecognizeSpeechUseCase
import com.joyal.swyplauncher.ui.state.VoiceUiState
import com.joyal.swyplauncher.R
import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val recognizeSpeechUseCase: RecognizeSpeechUseCase,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private var recognitionJob: Job? = null
    private var baseTranscription = "" // Store accumulated text across recognition sessions
    private var shouldContinueListening = false

    fun startListening(clearTranscription: Boolean = true) {
        if (clearTranscription) {
            baseTranscription = ""
        }

        shouldContinueListening = true
        
        // If already listening, don't restart
        if (_uiState.value.isListening && recognitionJob?.isActive == true) return

        recognitionJob?.cancel()
        _uiState.update {
            it.copy(
                isListening = true,
                transcription = if (clearTranscription) "" else it.transcription,
                recognitionResult = RecognitionResult.Loading
            )
        }

        recognitionJob = viewModelScope.launch {
            while (shouldContinueListening) {
                try {
                    recognizeSpeechUseCase.startRecognition().collect { result ->
                        when (result) {
                            is SpeechRecognitionResult.Ready,
                            is SpeechRecognitionResult.Speaking -> {
                                _uiState.update { it.copy(isListening = true) }
                            }

                            is SpeechRecognitionResult.PartialResult -> {
                                // Show partial result appended to base transcription
                                val displayText = if (baseTranscription.isNotEmpty()) {
                                    "$baseTranscription ${result.text}"
                                } else {
                                    result.text
                                }
                                _uiState.update {
                                    it.copy(
                                        transcription = displayText,
                                        recognitionResult = RecognitionResult.Loading,
                                        isListening = true
                                    )
                                }
                            }

                            is SpeechRecognitionResult.Success -> {
                                // Append new text to base transcription
                                baseTranscription = if (baseTranscription.isNotEmpty()) {
                                    "$baseTranscription ${result.text}"
                                } else {
                                    result.text
                                }
                                
                                _uiState.update {
                                    it.copy(
                                        transcription = baseTranscription,
                                        recognitionResult = RecognitionResult.Success(baseTranscription),
                                        isListening = true
                                    )
                                }
                            }

                            is SpeechRecognitionResult.Error -> {
                                shouldContinueListening = false
                                // Silence after something was understood is just the end of it
                                val isDone = baseTranscription.isNotEmpty() &&
                                    (result.message == R.string.voice_error_no_speech ||
                                        result.message == R.string.voice_error_no_match)
                                _uiState.update {
                                    it.copy(
                                        isListening = false,
                                        recognitionResult = if (isDone) RecognitionResult.Success(it.transcription)
                                        else RecognitionResult.Error(context.getString(result.message))
                                    )
                                }
                            }

                            // Its result or error is still to come
                            is SpeechRecognitionResult.EndOfSpeech -> Unit
                        }
                    }

                    // Listens on for more words; a small delay before restarting
                    if (shouldContinueListening) {
                        kotlinx.coroutines.delay(200)
                    }
                } catch (e: CancellationException) {
                    throw e // stopListening or a newer start has already set the state
                } catch (e: Exception) {
                    // Handle any exceptions and stop listening
                    shouldContinueListening = false
                    _uiState.update {
                        it.copy(isListening = false, recognitionResult = stoppedResult())
                    }
                }
            }
        }
    }

    private fun stoppedResult() = RecognitionResult.Error(context.getString(R.string.voice_error_stopped))

    fun stopListening() {
        shouldContinueListening = false
        val wasListening = recognitionJob?.isActive == true
        recognitionJob?.cancel()
        recognitionJob = null
        recognizeSpeechUseCase.stopRecognition()
        _uiState.update {
            it.copy(
                isListening = false,
                recognitionResult = if (wasListening) stoppedResult() else it.recognitionResult
            )
        }
    }

    fun clearTranscription() {
        baseTranscription = ""
        _uiState.update {
            it.copy(
                transcription = "",
                recognitionResult = RecognitionResult.Loading
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopListening()
    }
}