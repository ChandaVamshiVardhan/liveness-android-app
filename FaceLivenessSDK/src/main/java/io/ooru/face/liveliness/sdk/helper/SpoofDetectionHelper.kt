package io.ooru.face.liveliness.sdk.helper

import android.util.Log
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException


class SpoofDetectionHelper {
    companion object {
        const val LBP_ALGORITHM = "LBP Algorithm"
        const val SHADOW_ANALYSIS = "shadow_analysis"
        const val GLINTS = "Glints"
        const val REFLECTIONS = "Reflections"
    }

    private val client = OkHttpClient()

    fun detectSpoof(baseUrl: String?, imageBytes: ByteArray, callback: (ApiResult) -> Unit) {
        makeSpoofDetectionApiCall(imageBytes, "$baseUrl/detect-spoof/", listOf(LBP_ALGORITHM), { ls -> callback(ls[0])})
    }

    private fun makeSpoofDetectionApiCall(
        imageBytes: ByteArray,
        url: String,
        algorithmNames: List<String>,
        callback: (List<ApiResult>) -> Unit
    ) {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "image.jpg",
                imageBytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .addHeader("accept", "application/json")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("SpoofDetectionHelper", "Error making HTTP request", e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (response.isSuccessful) {
                    response.body?.string()?.let { responseBody ->
                        val results = algorithmNames.map {
                            val jsonResponse = JSONObject(responseBody).getJSONObject(it)
                            val score = jsonResponse.getDouble("score")
                            val threshold = jsonResponse.getDouble("threshold")
                            Log.d("SpoofDetectionHelper", "Score: $score, Threshold: $threshold")
                            ApiResult(it, score, threshold)
                        }
                        callback(results)
                    }
                } else {
                    Log.e("SpoofDetectionHelper", "HTTP error code: ${response.code}")
                }
            }
        })
    }

    fun analyseFaceShadows(baseUrl: String?, imageBytes: ByteArray, callback: (ApiResult) -> Unit) {
        makeSpoofDetectionApiCall(imageBytes, "$baseUrl/analyze-shadows/", listOf(SHADOW_ANALYSIS), { ls -> callback(ls[0])})
    }

    fun analyseGlintsAndReflections(baseUrl: String?, imageBytes: ByteArray, callback: (List<ApiResult>) -> Unit) {
        makeSpoofDetectionApiCall(imageBytes, "$baseUrl/detect-glints/", listOf(GLINTS, REFLECTIONS), callback)
    }

    data class ApiResult(val name: String, val score: Double, val threshold: Double)
}