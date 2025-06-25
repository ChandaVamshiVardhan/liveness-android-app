package io.ooru.face.liveness.frontend

import androidx.camera.core.CameraSelector
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper

/**
 *  This ViewModel is used to store face landmarker helper settings
 */
class MainViewModel : ViewModel() {

    private var _showDebuggingAnnotations: Boolean = false

    private var _saveResults: Boolean = true

    private var _desiredFPS: Int = DEFAULT_FPS

    private var _exportImages: Boolean = false
    var exportImages: Boolean
        get() = _exportImages
        set(value) {
            _exportImages = value
        }

    private var _delegate: Int = FaceLandmarkerHelper.DELEGATE_CPU
    private var _minFaceDetectionConfidence: Float =
        FaceLandmarkerHelper.DEFAULT_FACE_DETECTION_CONFIDENCE
    private var _minFaceTrackingConfidence: Float =
        FaceLandmarkerHelper.DEFAULT_FACE_TRACKING_CONFIDENCE
    private var _minFacePresenceConfidence: Float =
        FaceLandmarkerHelper.DEFAULT_FACE_PRESENCE_CONFIDENCE
    private var _maxFaces: Int = FaceLandmarkerHelper.DEFAULT_NUM_FACES

    private var _randomizeStagesExecutionOrder: Boolean = true

    val randomizeStagesExecutionOrder: Boolean get() = _randomizeStagesExecutionOrder

    val currentDelegate: Int get() = _delegate
    val currentMinFaceDetectionConfidence: Float
        get() =
            _minFaceDetectionConfidence
    val currentMinFaceTrackingConfidence: Float
        get() =
            _minFaceTrackingConfidence
    val currentMinFacePresenceConfidence: Float
        get() =
            _minFacePresenceConfidence
    val currentMaxFaces: Int get() = _maxFaces

    val isShowDebuggingAnnotations: Boolean get() = _showDebuggingAnnotations

    val desiredFPS: Int get() = _desiredFPS

    val saveResults:Boolean get() = _saveResults

    private val _cameraFacing = MutableLiveData(CameraSelector.LENS_FACING_FRONT)
    val cameraFacing: LiveData<Int> get() = _cameraFacing

    private var _overallThreshold: Double = 0.75

    val overallThreshold: Double get() = _overallThreshold

    fun setOverallThreshold(value: Double) {
        _overallThreshold = value
    }

    var testingMode: Boolean = false
        private set

    fun setTestingMode(value: Boolean) {
        testingMode = value
    }

    var showColorInsideOval: Boolean = true
        private set

    fun setShowColorInsideOval(value: Boolean) {
        showColorInsideOval = value
    }

    var concurrentAPICalls: Boolean = true
        private set

    fun setConcurrentAPICalls(value: Boolean) {
        concurrentAPICalls = value
    }

    var enableFaceBlendAnalysis: Boolean = true
        private set

    fun setEnableFaceBlendAnalysis(value: Boolean) {
        enableFaceBlendAnalysis = value
    }

    var needsDebugImages: Boolean = false
        private set

    fun setNeedsDebugImages(value: Boolean) {
        needsDebugImages = value
    }

    var smileAlgorithmWaitSeconds: Int = 5
        private set

    fun setSmileAlgorithmWaitSeconds(value: Int) {
        smileAlgorithmWaitSeconds = value
    }

    var initalWaitMilliSecondsInStage: Int = 2000
        private set

    fun setInitalWaitMilliSecondsInStage(value: Int) {
        initalWaitMilliSecondsInStage = value
    }

    var apiCallsRetryCount: Int = 5
        private set

    fun setApiCallsRetryCount(value: Int) {
        apiCallsRetryCount = value
    }

    // Offline mode property to control liveness pipeline behavior
    var isOfflineMode: Boolean = false
        private set

    fun setOfflineMode(value: Boolean) {
        isOfflineMode = value
    }

    fun setDelegate(delegate: Int) {
        _delegate = delegate
    }

    fun setMinFaceDetectionConfidence(confidence: Float) {
        _minFaceDetectionConfidence = confidence
    }
    fun setMinFaceTrackingConfidence(confidence: Float) {
        _minFaceTrackingConfidence = confidence
    }
    fun setMinFacePresenceConfidence(confidence: Float) {
        _minFacePresenceConfidence = confidence
    }

    fun setMaxFaces(maxResults: Int) {
        _maxFaces = maxResults
    }
    fun setShowLandmarks(show: Boolean) {
        _showDebuggingAnnotations = show
    }

    fun setDesiredFPS(fps: Int) {
        _desiredFPS = fps
    }

    fun setSaveResults(saveResults: Boolean) {
        _saveResults = saveResults
    }

    fun toggleCameraFacing() {
        _cameraFacing.value = if (_cameraFacing.value == CameraSelector.LENS_FACING_FRONT) {
            CameraSelector.LENS_FACING_BACK
        } else {
            CameraSelector.LENS_FACING_FRONT
        }
    }
    fun setRandomizeStagesExecutionOrder(randomize: Boolean) {
        _randomizeStagesExecutionOrder = randomize
    }

    companion object {
        val DEFAULT_FPS = 10
    }
}