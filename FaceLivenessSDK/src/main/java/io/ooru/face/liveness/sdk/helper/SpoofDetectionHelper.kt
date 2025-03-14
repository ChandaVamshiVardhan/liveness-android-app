package io.ooru.face.liveness.sdk.helper

import android.util.Log
import io.ooru.face.liveness.sdk.pipeline.alg.Color
import io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.CountDownLatch


private const val SCORE = "Score"

private const val THRESHOLD = "Threshold"

class SpoofDetectionHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    fun detectSpoof(baseUrl: String?, imageBytes: ByteArray, algorithms: List<FaceLivenessAlgorithm>, color: Color? = null, getDebugImages: Boolean=false, callback: (List<ApiResult>) -> Unit): CountDownLatch {
        val latch = CountDownLatch(1)
        makeSpoofDetectionApiCall(imageBytes, "$baseUrl/detect-spoof/", algorithms, color, getDebugImages, callback, latch)
        return latch
    }

    private fun makeSpoofDetectionApiCall(
        imageBytes: ByteArray,
        url: String,
        algorithm: List<FaceLivenessAlgorithm>,
        color: Color?,
        getDebugImages: Boolean,
        callback: (List<ApiResult>) -> Unit,
        latch: CountDownLatch
    ) {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "image.jpg",
                imageBytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()
        if (color != null) {
            Log.d("CombinedSpoofDetectorApiCall", "Showing colored shape")
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .post(requestBody)
            .addHeader("accept", "application/json")

        val urlBuilder = url.toHttpUrlOrNull()?.newBuilder()
        if (color != null) {
            // Add query param color
            val (r, g, b) = color
            val colorStr = "${r},${g},${b}"
            // Url encode the color string
            urlBuilder?.addQueryParameter("reference_color", colorStr)
        }
        // If getDebugImages is true, add query param send_debug_images
        if (getDebugImages) {
            urlBuilder?.addQueryParameter("send_debug_images", "true")
        }

        val finalUrl = urlBuilder?.build().toString()
        requestBuilder.url(finalUrl)

        val request = requestBuilder.build()
        Log.d("SpoofDetectionHelper", "Making HTTP request to ${request.url}")
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("SpoofDetectionHelper", "Error making HTTP request", e)
                latch.countDown()
            }

            override fun onResponse(call: Call, response: Response) {
                if (response.isSuccessful) {
                    response.body?.string()?.let { responseBody ->
                        //If color is null skip LBP algorithm
                        val filteredAlgorithms = algorithm.filter { alg ->
                            (color == null && alg.name == FaceLivenessAlgorithm.LBPAnalyzer.name) ||
                                    (color != null && alg.name != FaceLivenessAlgorithm.LBPAnalyzer.name)
                        }

                        val results = filteredAlgorithms.map { alg ->
                            val jsonResponse = JSONObject(responseBody).optJSONObject(alg.name)
                            jsonResponse?.let {
                                val score = jsonResponse.optDouble(SCORE)
                                val threshold = jsonResponse.optDouble(THRESHOLD)
                                if(score < 0 || threshold < 0) {
                                    Log.e("SpoofDetectionHelper", "Invalid score or threshold for ${alg.name}")
                                    return@let null
                                }
                                Log.d("SpoofDetectionHelper", "${alg.name} :: Score: $score, Threshold: $threshold")
                                ApiResult(alg.name, score, threshold, jsonResponse)
                            }
                        }.filterNotNull()
                        callback(results)
                    }
                } else {
                    Log.e("SpoofDetectionHelper", "HTTP error code: ${response.code}")
                }
                latch.countDown()
            }
        })
    }

    data class ApiResult(val name: String, val score: Double, val threshold: Double, val responseBody: JSONObject)
}