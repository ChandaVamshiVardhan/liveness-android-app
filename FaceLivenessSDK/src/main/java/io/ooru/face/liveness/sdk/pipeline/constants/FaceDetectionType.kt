package io.ooru.face.liveness.sdk.pipeline.constants

sealed class FaceDetectionType {
    object KEYPOINTS_BASED : FaceDetectionType()
    object LANDMARKS_BASED : FaceDetectionType()
    object NONE : FaceDetectionType()

    override fun toString(): String {
        return this.javaClass.simpleName
    }
}