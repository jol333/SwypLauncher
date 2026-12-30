package com.joyal.swyplauncher.service

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

class AssistantRecognitionService : RecognitionService() {

    override fun onStartListening(recognizerIntent: Intent, listener: Callback) {
        listener.error(SpeechRecognizer.ERROR_NO_MATCH)
    }

    override fun onCancel(listener: Callback) {
    }

    override fun onStopListening(listener: Callback) {
    }
}
