package io.ooru.face.liveness.sdk.pipeline.alg

sealed class FaceLivenessAlgorithm(val name:String, val weightage:Double) {
    object FaceDetection: FaceLivenessAlgorithm("Face Detection", 0.01)
    object SmileDetection: FaceLivenessAlgorithm("Smile Detection", 0.09)
    object LBPAnalyzer: FaceLivenessAlgorithm("LBP Algorithm", 0.0)
    object GlintsAnalyzer: FaceLivenessAlgorithm("Glints Analysis", 0.0)
    object ReflectionsAnalyzer: FaceLivenessAlgorithm("Reflections Analysis", 0.0)
    object ShadowAnalyzer: FaceLivenessAlgorithm("Shadow Analysis", 0.0)
    object FlashAnalyzer: FaceLivenessAlgorithm("Flash Analysis", 0.0)
    object SmileBehaviour: FaceLivenessAlgorithm("Smile Behaviour", 0.5)
    object BlinkBehaviour: FaceLivenessAlgorithm("Blink Behaviour", 0.5)
    object EyeMovementBehaviour: FaceLivenessAlgorithm("Eye Movement Behaviour", 0.5)
    object GlintMovement: FaceLivenessAlgorithm("Glint Movement", 0.4)
    object GlintsCount: FaceLivenessAlgorithm("Glints Count", 0.5)

    companion object {
        fun values(): List<FaceLivenessAlgorithm> {
            return listOf(FaceDetection, SmileDetection, LBPAnalyzer, GlintsAnalyzer, ReflectionsAnalyzer, ShadowAnalyzer, FlashAnalyzer, GlintMovement, GlintsCount)
        }
        fun getAlgorithm(name: String): FaceLivenessAlgorithm? {
            return  values().firstOrNull { it.name == name }
        }
    }
}