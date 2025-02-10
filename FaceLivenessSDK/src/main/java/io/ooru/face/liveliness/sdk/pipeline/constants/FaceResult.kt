package io.ooru.face.liveliness.sdk.pipeline.constants

sealed class FaceResult {
    object GENUINE : FaceResult()
    object FAKE : FaceResult()
    object UNKNOWN : FaceResult()
    override fun toString(): String {
        return this.javaClass.simpleName
    }
}