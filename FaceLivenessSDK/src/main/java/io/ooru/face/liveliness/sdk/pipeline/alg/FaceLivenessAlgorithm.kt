package io.ooru.face.liveliness.sdk.pipeline.alg

sealed class FaceLivenessAlgorithm(val name:String, val weightage:Double) {
    object FaceDetection: FaceLivenessAlgorithm("Face Detection", 0.2)
    object SmileDetection: FaceLivenessAlgorithm("Smile Detection", 0.2)
    object LBPAnalyzer: FaceLivenessAlgorithm("LBP Algorithm", 0.2)
    object GlintsAnalyzer: FaceLivenessAlgorithm("Glints", 0.2)
    object ReflectionsAnalyzer: FaceLivenessAlgorithm("Reflections", 0.15)
    object ShadowAnalyzer: FaceLivenessAlgorithm("Shadow Analysis", 0.05)

    companion object {
        fun values(): List<FaceLivenessAlgorithm> {
            return listOf(FaceDetection, SmileDetection, LBPAnalyzer, GlintsAnalyzer, ReflectionsAnalyzer, ShadowAnalyzer)
        }
        fun getAlgorithm(name: String): FaceLivenessAlgorithm? {
            return  values().firstOrNull { it.name == name }
        }
    }
}