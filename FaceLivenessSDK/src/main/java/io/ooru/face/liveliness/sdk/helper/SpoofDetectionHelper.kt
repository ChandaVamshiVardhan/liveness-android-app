package io.ooru.face.liveliness.sdk.helper

import android.util.Log
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class SpoofDetectionHelper {

    private val client = OkHttpClient()

    fun detectSpoof(baseUrl: String?, imageBytes: ByteArray, callback: (Double, Double) -> Unit) {
        val url = "$baseUrl/detect-spoof/"
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "image.jpg", imageBytes.toRequestBody("image/jpeg".toMediaType()))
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
                        val jsonResponse = JSONObject(responseBody).getJSONObject("LBP Algorithm")
                        val score = jsonResponse.getDouble("score")
                        val threshold = jsonResponse.getDouble("threshold")

                        Log.d("SpoofDetectionHelper", "Score: $score, Threshold: $threshold")
                        callback(score, threshold)
                    }
                } else {
                    Log.e("SpoofDetectionHelper", "HTTP error code: ${response.code}")
                }
            }
        })
    }

    fun analysFaceShaddow(baseUrl: String?, imageBytes: ByteArray, callback: (Double, Double) -> Unit) {
        val url = "$baseUrl/analyze-shadows/"
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "image.jpg", imageBytes.toRequestBody("image/jpeg".toMediaType()))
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
                        val jsonResponse = JSONObject(responseBody).getJSONObject("shadow_analysis")
                        val score = jsonResponse.getDouble("score")
                        val threshold = jsonResponse.getDouble("threshold")

                        Log.d("SpoofDetectionHelper", "Score: $score, Threshold: $threshold")
                        callback(score, threshold)
                    }
                } else {
                    Log.e("SpoofDetectionHelper", "HTTP error code: ${response.code}")
                }
            }
        })
    }
}