package io.ooru.face.liveliness.sdk.pipeline.constants

class ErrorCodes {
    companion object {
        const val LANDMARKER_GPU_ERROR = 100
        const val LANDMARKER_OTHER_ERROR = 101
        const val FACE_DETECTOR_GPU_ERROR = 200
        const val FACE_DETECTOR_OTHER_ERROR = 201
        const val SPOOF_DETECTOR_ERROR = 300
    }
}