package com.spenprokeyboard.ml

import android.util.Log
import com.google.mlkit.vision.digitalink.Ink
import com.google.mlkit.vision.digitalink.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.common.model.DownloadConditions

/**
 * HandwritingProcessor — Manages ML Kit Digital Ink Recognition.
 * Converts raw MotionEvent points into recognized text.
 */
class HandwritingProcessor {

    private var inkBuilder = Ink.builder()
    private var strokeBuilder = Ink.Stroke.builder()
    private var recognizer: DigitalInkRecognizer? = null
    private var pendingLanguageTag: String = "pl-PL" // Tracks current language for fallback re-download

    init {
        setupRecognizer()
    }

    private fun setupRecognizer() {
        setLanguage("pl-PL") // Default
    }

    /** Switch the active recognition language. */
    fun setLanguage(languageTag: String) {
        pendingLanguageTag = languageTag // Always persist for fallback
        val modelIdentifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
        if (modelIdentifier == null) {
            Log.e(TAG, "Language model identifier not found for: $languageTag")
            return
        }
        val model = DigitalInkRecognitionModel.builder(modelIdentifier).build()
        
        // Check if model is downloaded
        val remoteModelManager = RemoteModelManager.getInstance()
        remoteModelManager.isModelDownloaded(model).addOnSuccessListener { isDownloaded ->
            if (isDownloaded) {
                val options = DigitalInkRecognizerOptions.builder(model).build()
                recognizer = DigitalInkRecognition.getClient(options)
                Log.i(TAG, "Digital Ink Recognizer switched to: $languageTag")
            } else {
                Log.w(TAG, "Model $languageTag not downloaded. Starting download...")
                downloadModel(languageTag)
            }
        }
    }

    /** Download a language model from Google servers. */
    fun downloadModel(languageTag: String) {
        val modelIdentifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag) ?: return
        val model = DigitalInkRecognitionModel.builder(modelIdentifier).build()
        val conditions = DownloadConditions.Builder().build()

        RemoteModelManager.getInstance().download(model, conditions)
            .addOnSuccessListener {
                Log.i(TAG, "Model downloaded: $languageTag")
                setLanguage(languageTag) // Re-init recognizer after download
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Model download failed: $languageTag", e)
            }
    }

    /** Start a new stroke (on ACTION_DOWN). */
    fun startStroke(x: Float, y: Float, t: Long) {
        strokeBuilder = Ink.Stroke.builder()
        strokeBuilder.addPoint(Ink.Point.create(x, y, t))
    }

    /** Add point to current stroke (on ACTION_MOVE). */
    fun addPoint(x: Float, y: Float, t: Long) {
        strokeBuilder.addPoint(Ink.Point.create(x, y, t))
    }

    /** Finish current stroke (on ACTION_UP). */
    fun finishStroke() {
        inkBuilder.addStroke(strokeBuilder.build())
    }

    /** Clear all current ink data. */
    fun clear() {
        inkBuilder = Ink.builder()
    }

    /**
     * Recognize current ink and return the best candidate.
     * @param onResult Callback with the recognized text string.
     *
     * Graceful fallback: if the recognizer is null (model not yet downloaded),
     * the canvas is NOT cleared and the download is re-triggered so the user
     * doesn't lose their drawing silently.
     */
    fun recognize(onResult: (String) -> Unit) {
        val ink = inkBuilder.build()
        if (ink.strokes.isEmpty()) return

        val currentRecognizer = recognizer
        if (currentRecognizer == null) {
            // Model not ready — re-trigger download and leave canvas intact
            Log.w(TAG, "Recognizer not available. Re-triggering model download for: $pendingLanguageTag")
            downloadModel(pendingLanguageTag)
            // Do NOT call onResult — canvas stays visible until model is ready
            return
        }

        currentRecognizer.recognize(ink)
            .addOnSuccessListener { result ->
                val bestCandidate = result.candidates.firstOrNull()?.text ?: ""
                Log.d(TAG, "Recognized text: $bestCandidate")
                onResult(bestCandidate)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Recognition failed", e)
            }
    }

    companion object {
        private const val TAG = "HandwritingProcessor"
    }
}
