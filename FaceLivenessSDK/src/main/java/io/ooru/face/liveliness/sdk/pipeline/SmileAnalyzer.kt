package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import android.widget.Toast
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

class SmileAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceLandmarkerResult>(
    FaceDetectionType.LANDMARKS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.2
    }
    private val smilePleaseText = Paint()

    init {
        initPaints()
    }

    private fun initPaints() {
        //initialize paints for this stage
        // Create a paint object to draw "Smile Please" test on the canvas in Blue colored text
        smilePleaseText.apply {
            color = Color.BLUE
            textSize = 100.0f
            textAlign = Paint.Align.CENTER
            textScaleX = 1.0f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(5.0f, 5.0f, 5.0f, Color.BLACK)
        }
    }

    override fun clearPaints() {
        super.clearPaints()
        //clear paints for this stage
        smilePleaseText.reset()
    }


    override fun onFaceDetectedInBounds(taskResult: FaceLandmarkerResult, imageBytes: ByteArray?, canvas: Canvas?, context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
        //Set the score based on
        score = getSmileScore(taskResult)?.toDouble().also { score ->
            if (score == null) {
                status = Status.ERROR
                errorMessage = "Smile score not found"
                return
            }
        } ?: 0.0
        Log.d("SmileDetection", "Smile score: $score" )
        if(score > THRESHOLD) {
            status = Status.SUCCESS
            //Show a toast saying "Smile Detected"
            Toast.makeText(context, "Smile Detected", Toast.LENGTH_SHORT).show()
            //Clear the "Smile Please" text on the canvas if smile score is above threshold
            clearPaints()
        } else {
            status = Status.IN_PROGRESS
            //Show "Smile Please" text on the canvas if smile score is below threshold
            canvas?.drawText("Smile Please", canvas.width / 2.0f, canvas.height / 2.0f, smilePleaseText)
        }

    }

    private fun getSmileScore(faceLandmarkerResult: FaceLandmarkerResult? = null): Float? {
        if (faceLandmarkerResult != null && faceLandmarkerResult.faceBlendshapes().isPresent) {
            val faceBlendshapes = faceLandmarkerResult.faceBlendshapes().get()
            return calculateSmileProbability(faceBlendshapes[0])
        }
        return null
    }

    private fun calculateSmileProbability(faceBlendshapes: List<Category>): Float {
        val mouthSmileLeft = faceBlendshapes[44].score()
        val mouthSmileRight = faceBlendshapes[45].score()
        return (mouthSmileLeft + mouthSmileRight) / 2.0f
    }

}