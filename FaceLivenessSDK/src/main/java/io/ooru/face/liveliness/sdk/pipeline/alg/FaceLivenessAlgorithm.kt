package io.ooru.face.liveliness.sdk.pipeline.alg

sealed class FaceLivenessAlgorithm(val name:String, val weightage:Double) {
    object FaceDetection: FaceLivenessAlgorithm("Face Detection", 0.05)
    object SmileDetection: FaceLivenessAlgorithm("Smile Detection", 0.05)
    object LBPAnalyzer: FaceLivenessAlgorithm("LBP Algorithm", 0.2)
    object GlintsAnalyzer: FaceLivenessAlgorithm("Glints Analysis", 0.2)
    object ReflectionsAnalyzer: FaceLivenessAlgorithm("Reflections Analysis", 0.2)
    object ShadowAnalyzer: FaceLivenessAlgorithm("Shadow Analysis", 0.1)
    object FlashAnalyzer: FaceLivenessAlgorithm("Flash Analysis", 0.2)
    object WaitForResponses: FaceLivenessAlgorithm("Wait For Responses", 0.0)

    companion object {
        fun values(): List<FaceLivenessAlgorithm> {
            return listOf(FaceDetection, SmileDetection, LBPAnalyzer, GlintsAnalyzer, ReflectionsAnalyzer, ShadowAnalyzer, FlashAnalyzer)
        }
        fun getAlgorithm(name: String): FaceLivenessAlgorithm? {
            return  values().firstOrNull { it.name == name }
        }
    }
}