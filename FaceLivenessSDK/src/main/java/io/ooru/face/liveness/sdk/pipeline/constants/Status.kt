package io.ooru.face.liveness.sdk.pipeline.constants
sealed class Status {
    object NOT_STARTED : Status()
    object IN_PROGRESS : Status()
    object SUCCESS : Status()
    object ERROR : Status()
    override fun toString(): String {
        return this.javaClass.simpleName
    }
}