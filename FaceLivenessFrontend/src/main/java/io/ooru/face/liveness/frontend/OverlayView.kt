package io.ooru.face.liveness.frontend

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.Log
import android.view.View
import androidx.core.content.ContextCompat
import com.google.mediapipe.tasks.components.containers.NormalizedKeypoint
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveness.sdk.helper.FaceDetectorHelper
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveness.sdk.pipeline.FaceLivenessPipeline
import io.ooru.face.liveness.sdk.pipeline.constants.ErrorCodes
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.*

class OverlayView(context: Context?, attrs: AttributeSet?) :
    View(context, attrs) {

    var faceLandmarkerHelper: FaceLandmarkerHelper? = null
    var faceDetectorHelper: FaceDetectorHelper? = null
    var faceLivenessPipeline: FaceLivenessPipeline? = null
    var onErrorCallback: ((Int, String) -> Unit)? = null
    var faceNotDetectedCallback: (() -> Unit)? = null
    var multipleFaceDetectedCallback: (() -> Unit)? = null

    private var showDebuggingAnnotations: Boolean = false
    private var results: List<TaskResult>? = null
    private var linePaint = Paint()
    private var pointPaint = Paint()
    private var boundingBoxPaint = Paint()
    private var textPaint = Paint()

    private var scaleFactor: Float = 1f
    private var imageHeight: Int = 1
    private var imageWidth: Int = 1
    private var inputBitmap: Bitmap? = null
    var maxScore: Double = 0.0
    var faceImageBytesWithMaxScore:ByteArray? = null

    // Create a coroutine scope for background operations
    private val backgroundScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        initPaints()
    }

    fun clear() {
        results = null
        linePaint.reset()
        pointPaint.reset()
        boundingBoxPaint.reset()
        textPaint.reset()
        faceLivenessPipeline?.resetPaints()
        invalidate()
        initPaints()
    }

    private fun initPaints() {
        linePaint.color =
            ContextCompat.getColor(context!!, R.color.mp_color_primary)
        linePaint.strokeWidth = LANDMARK_STROKE_WIDTH
        linePaint.style = Paint.Style.STROKE

        pointPaint.color = Color.YELLOW
        pointPaint.strokeWidth = LANDMARK_STROKE_WIDTH
        pointPaint.style = Paint.Style.FILL

        boundingBoxPaint.color = Color.WHITE
        boundingBoxPaint.style = Paint.Style.STROKE
        boundingBoxPaint.strokeWidth = BOUNDING_BOX_STROKE_WIDTH

        textPaint.color = Color.RED
        textPaint.textSize = TEXT_SIZE
        textPaint.textAlign = Paint.Align.CENTER
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)

        if (faceLivenessPipeline?.isEnded() == true) {
            clear()
            drawFinalisingState(canvas, "Face Liveness Check finished.")
            return
        } else {
            if(faceLivenessPipeline != null && faceLivenessPipeline!!.currentStageIndex == faceLivenessPipeline!!.stages.size - 1) {
                faceLivenessPipeline!!.onFaceDetectedInBounds(null, null, canvas, null, context, showDebuggingAnnotations)
                return
            } else {
                // Draw the oval-shaped bounding box
                drawBoundingBox(canvas)
            }
        }

        // Clear previous drawings if results exist but have no face landmarks
        if ((results?.get(0) is FaceLandmarkerResult && (results?.get(0) as FaceLandmarkerResult).faceLandmarks().isNullOrEmpty())
            || (results?.get(0) is FaceDetectorResult && (results?.get(0) as FaceDetectorResult).detections().isNullOrEmpty())) {
            clear()
            faceNotDetectedCallback?.invoke()
            return
        }

        // Check if there are multiple faces detected
        val result = results?.get(0)
        if (result is FaceDetectorResult) {
            if(result.detections().size > 1) {
                canvas.drawText("More than one face detected", width / 2f, height / 2f, textPaint)
                multipleFaceDetectedCallback?.invoke()
                return
            }
        }

        if(handleFacePosition(canvas)) {
            if (results?.get(0) is TaskResult) {
                val result = results?.get(0) as TaskResult

                try {
                    // Use the stored image to crop the bounding box
                    handleOnFaceDetected(result, canvas)
                } catch (e: Exception) {
                    Log.e(TAG, "Error processing face detection result: $e", e)
                    onErrorCallback?.invoke(ErrorCodes.SPOOF_DETECTOR_ERROR, e.message ?: "Error processing face detection result: $e")
                }
            }
        }
    }

    fun drawFinalisingState(canvas: Canvas?, message: String) {
        //Show white color all over the screen and also show the text "Calculating Face Liveness Score" in the center of the screen
        val paint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas?.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        val textPaint = Paint().apply {
            color = Color.BLACK
            textSize = 60.0f
            textAlign = Paint.Align.CENTER
            textScaleX = 1.0f
        }
        canvas?.drawText(message, canvas.width / 2.0f, canvas.height / 2.0f, textPaint)

        // Invalidate the view to trigger a redraw
        (canvas as? View)?.invalidate()

    }

    private fun handleOnFaceDetected(
        result: TaskResult,
        canvas: Canvas
    ) {
        var score : Double? = null
        var faceHasMaxScore:Boolean= false

        if (result is FaceDetectorResult) {
            score = result.detections()
                ?.firstOrNull()?.categories()?.get(0)?.score()?.toDouble()
            score?. let {
                if (score > maxScore) {
                    maxScore = score
                    faceHasMaxScore = true
                }
            }
        }

        var imageBytes: ByteArray? = null

        if (faceLivenessPipeline?.requiresDetectedImage() == true || faceHasMaxScore) {
            inputBitmap?.let { bitmap ->
                if (faceLivenessPipeline?.requiresDetectedImage() == true) {
                    // Convert bitmap to bytes on a background thread
                    backgroundScope.launch {
                        val bytes = convertBitmapToBytes(bitmap)
                        withContext(Dispatchers.Main) {
                            // Handle the result on the main thread if needed
                            handleImageBytes(result, bytes, canvas)
                        }
                    }
                    return // Exit early since we're handling this asynchronously
                }
                if (faceImageBytesWithMaxScore == null || faceHasMaxScore) {
                    faceImageBytesWithMaxScore = imageBytes
                }
            }
        }

        // Continue with synchronous processing
        processFaceDetectionResult(result, null, canvas)
    }

    private fun handleImageBytes(result: TaskResult, imageBytes: ByteArray, canvas: Canvas) {
        // Update the stored image bytes if this has max score
        if (faceImageBytesWithMaxScore == null) {
            faceImageBytesWithMaxScore = imageBytes
        }
        
        // Continue with face detection processing
        processFaceDetectionResult(result, imageBytes, canvas)
    }

    private fun processFaceDetectionResult(result: TaskResult, imageBytes: ByteArray?, canvas: Canvas) {
        if (result is FaceLandmarkerResult) {
            faceLivenessPipeline?.onFaceDetectedInBounds(
                result as FaceLandmarkerResult,
                imageBytes,
                canvas,
                getBoundingBoxRect(),
                context,
                showDebuggingAnnotations
            )
        } else if (result is FaceDetectorResult) {
            faceLivenessPipeline?.onFaceDetectedInBounds(
                result as FaceDetectorResult,
                imageBytes,
                canvas,
                getBoundingBoxRect(),
                context,
                showDebuggingAnnotations
            )
        }
    }

    fun handleFacePosition(canvas: Canvas):Boolean {
        // Calculate scaled image dimensions
        val scaledImageWidth = imageWidth * scaleFactor
        val scaledImageHeight = imageHeight * scaleFactor

        // Calculate offsets to center the image on the canvas
        val offsetX = (width - scaledImageWidth) / 2f
        val offsetY = (height - scaledImageHeight) / 2f

       val isFaceInBounds = if (results?.get(0) is FaceLandmarkerResult) {
            checkFaceLandmarksInBounds(canvas, offsetX, offsetY)
        } else if (results?.get(0) is FaceDetectorResult) {
            checkFaceDectionInBounds( canvas, offsetX, offsetY)
        } else {
            false
       }

        return isFaceInBounds
    }

    private fun checkFaceDectionInBounds(
        canvas: Canvas,
        offsetX: Float,
        offsetY: Float,
    ):Boolean {
        val result = results?.get(0) as FaceDetectorResult?

        result?.let {
            val keyPoints = it.detections().get(0).keypoints().get()
            val faceRect = findFaceDetectionBoundingBox(keyPoints, offsetX, offsetY)

            if (showDebuggingAnnotations) {
                // Iterate through each detected face
                it.detections().forEach { detection ->
                    // Draw all keypoints for the current face
                    drawFaceKeypoints(canvas, detection.keypoints().get(), offsetX, offsetY)
                    // Draw bounding box for the current face
                    drawDetectionBoundingBox(canvas, keyPoints, faceRect, offsetX, offsetY)
                }
            }
            //Check if the face is within the bounding box
            val (isFaceWithinBoundingBox, message) = isFaceWithinBoundingBoxFromFaceRect(
                faceRect
            )
            showMessageForFaceNotInBoundingBox(isFaceWithinBoundingBox, message, canvas)
            return isFaceWithinBoundingBox
        }
        return false
    }

    private fun checkFaceLandmarksInBounds(
        canvas: Canvas,
        offsetX: Float,
        offsetY: Float
    ):Boolean {
        val result = results?.get(0) as FaceLandmarkerResult
        result.let { faceLandmarkerResult ->

            // Iterate through each detected face
            faceLandmarkerResult.faceLandmarks().forEach { faceLandmarks ->
                if (showDebuggingAnnotations) {
                    // Draw all landmarks for the current face
                    drawFaceLandmarks(canvas, faceLandmarks, offsetX, offsetY)
                    // Draw all connectors for the current face
                    drawFaceConnectors(canvas, faceLandmarks, offsetX, offsetY)
                }

                // Check if the face is within the bounding box
                val (isFaceWithinBoundingBox, message) = isFaceWithinBoundingBoxFromLandmarks(
                    faceLandmarks
                )
                showMessageForFaceNotInBoundingBox(isFaceWithinBoundingBox, message, canvas)
                return isFaceWithinBoundingBox
            }
        }
        return false
    }

    private fun showMessageForFaceNotInBoundingBox(
        isFaceWithinBoundingBox: Boolean,
        message: String?,
        canvas: Canvas
    ){
        if (!isFaceWithinBoundingBox && message != null) {
            val top = getBoundingBoxTop()
            val left = getBoundingBoxLeft()
            val messageX = left + BOUNDING_BOX_WIDTH / 2
            val messageY = top + BOUNDING_BOX_HEIGHT / 2 - TEXT_SIZE
            canvas.drawText(message, messageX, messageY, textPaint)
            Log.v(
                TAG,
                "Face within bounding box: $isFaceWithinBoundingBox, message: $message"
            )
        }
    }

    private fun drawBoundingBox(canvas: Canvas) {
        val rect = getBoundingBoxRect()

        // Draw 90% opaque white background all over the screen
        val paint = Paint().apply {
            color = 0xFFFF0000.toInt()
            style = Paint.Style.FILL
            strokeWidth = 5f
        }
        val cornerLength = 200f // Length of the corner lines
        // Top-left corner
        canvas.drawLine(rect.left, rect.top, rect.left + cornerLength, rect.top, paint)
        canvas.drawLine(rect.left, rect.top, rect.left, rect.top + cornerLength, paint)

        // Top-right corner
        canvas.drawLine(rect.right, rect.top, rect.right - cornerLength, rect.top, paint)
        canvas.drawLine(rect.right, rect.top, rect.right, rect.top + cornerLength, paint)

        // Bottom-left corner
        canvas.drawLine(rect.left, rect.bottom, rect.left + cornerLength, rect.bottom, paint)
        canvas.drawLine(rect.left, rect.bottom, rect.left, rect.bottom - cornerLength, paint)

        // Bottom-right corner
        canvas.drawLine(rect.right, rect.bottom, rect.right - cornerLength, rect.bottom, paint)
        canvas.drawLine(rect.right, rect.bottom, rect.right, rect.bottom - cornerLength, paint)
    }

    private fun getBoundingBoxRect(): RectF {
        val (left, right) = getBoundingBoxLeftAndRight()
        val (top, bottom) = getBoundingBoxTopAndBottom()
        val rect = RectF(left, top, right, bottom)
        return rect
    }

    private fun getBoundingBoxLeftAndRight(): Pair<Float, Float> {
        val left = getBoundingBoxLeft()
        val right = getBoundingBoxRight(left)
        return Pair(left, right)
    }

    private fun getBoundingBoxTopAndBottom(): Pair<Float, Float> {
        val top = getBoundingBoxTop()
        val bottom = getBoundingBoxBottom(top)
        return Pair(top, bottom)
    }

    private fun isFaceWithinBoundingBoxFromLandmarks(faceLandmarks: List<NormalizedLandmark>): Pair<Boolean, String?> {
        val maxOfX = faceLandmarks.maxOf { it.x() }
        val minOfX = faceLandmarks.minOf { it.x() }
        val minOfY = faceLandmarks.minOf { it.y() }
        val maxOfY = faceLandmarks.maxOf { it.y() }
        return isFaceWithinBoundingBox(minOfX, maxOfX, minOfY, maxOfY)
    }
    private fun isFaceWithinBoundingBoxFromFaceRect(faceRect: RectF): Pair<Boolean, String?> {
        val scaledMinOfX = faceRect.left
        val scaledMaxOfX = faceRect.right
        val scaleMinOfY = faceRect.top
        val scaleMaxOfY = faceRect.bottom

        val faceWidth = (scaledMaxOfX - scaledMinOfX)
        val faceHeight = (scaleMaxOfY - scaleMinOfY)

        return isFaceWithinBoundingBox(
            faceWidth,
            faceHeight,
            scaledMinOfX,
            scaledMaxOfX,
            scaleMinOfY,
            scaleMaxOfY
        )
    }

    private fun isFaceWithinBoundingBox(
        minOfX: Float,
        maxOfX: Float,
        minOfY: Float,
        maxOfY: Float,
    ): Pair<Boolean, String?> {
        val scaledMinOfX = minOfX * imageWidth * scaleFactor + (width - imageWidth * scaleFactor) / 2f
        val scaledMaxOfX = maxOfX * imageWidth * scaleFactor + (width - imageWidth * scaleFactor) / 2f
        val scaledMinOfY = minOfY * imageHeight * scaleFactor + (height - imageHeight * scaleFactor) / 2f
        val scaledMaxOfY = maxOfY * imageHeight * scaleFactor + (height - imageHeight * scaleFactor) / 2f

        val faceWidth = (maxOfX - minOfX) * imageWidth * scaleFactor
        val faceHeight = (maxOfY - minOfY) * imageHeight * scaleFactor

        return isFaceWithinBoundingBox(faceWidth, faceHeight, scaledMinOfX, scaledMaxOfX, scaledMinOfY, scaledMaxOfY)
    }

    private fun isFaceWithinBoundingBox(
        faceWidth: Float,
        faceHeight: Float,
        scaledMinOfX: Float,
        scaledMaxOfX: Float,
        scaledMinOfY: Float,
        scaledMaxOfY: Float
    ): Pair<Boolean, String?> {
        val (left, right) = getBoundingBoxLeftAndRight()
        val (top, bottom) = getBoundingBoxTopAndBottom()


        val message = when {
            faceWidth > BOUNDING_BOX_WIDTH * 0.9 || faceHeight > BOUNDING_BOX_HEIGHT * 0.9 -> "Move your face back"
            faceWidth < BOUNDING_BOX_WIDTH * 0.6 || faceHeight < BOUNDING_BOX_HEIGHT * 0.6 -> "Move your face closer"
            else -> {
                when {
                    scaledMinOfX < left -> return Pair(false, "Move your face to the right")
                    scaledMaxOfX > right -> return Pair(false, "Move your face to the left")
                    scaledMinOfY < top -> return Pair(false, "Move your face down")
                    scaledMaxOfY > bottom -> return Pair(false, "Move your face up")
                    else -> {
                        null
                    }
                }
            }
        }

        return Pair(message == null, message)
    }

    private fun getBoundingBoxBottom(top: Float) = top + BOUNDING_BOX_HEIGHT

    private fun getBoundingBoxRight(left: Float) = left + BOUNDING_BOX_WIDTH

    private fun getBoundingBoxTop() = (height - BOUNDING_BOX_HEIGHT) / 3f

    private fun getBoundingBoxLeft() = (width - BOUNDING_BOX_WIDTH) / 2f

    /**
     * Draws all landmarks for a single face on the canvas.
     */
    private fun drawFaceLandmarks(
        canvas: Canvas,
        faceLandmarks: List<NormalizedLandmark>,
        offsetX: Float,
        offsetY: Float
    ) {
        faceLandmarks.forEach { landmark ->
            val x = landmark.x() * imageWidth * scaleFactor + offsetX
            val y = landmark.y() * imageHeight * scaleFactor + offsetY
            canvas.drawPoint(x, y, pointPaint)
        }
    }

    private fun drawFaceKeypoints(
        canvas: Canvas,
        keypoints: List<NormalizedKeypoint>,
        offsetX: Float,
        offsetY: Float
    ) {
        keypoints.forEach { keypoint ->
            val x = keypoint.x() * imageWidth * scaleFactor + offsetX
            val y = keypoint.y() * imageHeight * scaleFactor + offsetY
            canvas.drawPoint(x, y, pointPaint)
        }
    }

    private fun drawDetectionBoundingBox(
        canvas: Canvas,
        keyPoints: List<NormalizedKeypoint>,
        faceRect: RectF,
        offsetX: Float,
        offsetY: Float
    ) {
        keyPoints.forEach { keypoint ->
            val x = keypoint.x() * imageWidth * scaleFactor + offsetX
            val y = keypoint.y() * imageHeight * scaleFactor + offsetY
            canvas.drawPoint(x, y, pointPaint)
        }
        canvas.drawRect(faceRect, linePaint)
    }

    private fun findFaceDetectionBoundingBox(
        keyPoints: List<NormalizedKeypoint>,
        offsetX: Float,
        offsetY: Float
    ): RectF {
        // Extract keypoints for nose tip, mouth center, left ear, and right ear
        val leftEye = keyPoints[0]
        val rightEye = keyPoints[1]
        val noseTip = keyPoints[2]
        val mouthCenter = keyPoints[3]
        val leftEar = keyPoints[4]
        val rightEar = keyPoints[5]

        // Calculate the width between the ears
        val earWidth = (rightEar.x() - leftEar.x()) * imageWidth * scaleFactor

        val eyeCenter = NormalizedKeypoint.create(
            (leftEye.x() + rightEye.x()) / 2,
            (leftEye.y() + rightEye.y()) / 2
        )

        val center = NormalizedKeypoint.create(
            (eyeCenter.x() + noseTip.x()) / 2,
            (eyeCenter.y() + noseTip.y()) / 2
        )

        // Calculate the center point at the nose tip
        val centerX = noseTip.x() * imageWidth * scaleFactor + offsetX
        val centerY = center.y() * imageHeight * scaleFactor + offsetY

        // Estimate the chin and forehead positions
        val chinY =
            mouthCenter.y() * imageHeight * scaleFactor + offsetY + (mouthCenter.y() - noseTip.y()) * imageHeight * scaleFactor
        val foreheadY =
            (leftEye.y() + rightEye.y()) / 2 * imageHeight * scaleFactor + offsetY - (noseTip.y() - (keyPoints[0].y() + keyPoints[1].y()) / 2) * imageHeight * scaleFactor

        // Calculate the height to include the chin and forehead
        val height = 2 * max(centerY - foreheadY, chinY - centerY)

        // Calculate the coordinates of the bounding box
        val left = centerX - earWidth / 2
        val top = centerY - height / 2
        val right = centerX + earWidth / 2
        val bottom = centerY + height / 2

        // Draw the bounding box
        val rect = RectF(left, top, right, bottom)
        return rect
    }

    /**
     * Draws all the connectors between landmarks for a single face on the canvas.
     */
    private fun drawFaceConnectors(
        canvas: Canvas,
        faceLandmarks: List<NormalizedLandmark>,
        offsetX: Float,
        offsetY: Float
    ) {
        FaceLandmarker.FACE_LANDMARKS_CONNECTORS.filterNotNull().forEach { connector ->
            val startLandmark = faceLandmarks.getOrNull(connector.start())
            val endLandmark = faceLandmarks.getOrNull(connector.end())

            if (startLandmark != null && endLandmark != null) {
                val startX = startLandmark.x() * imageWidth * scaleFactor + offsetX
                val startY = startLandmark.y() * imageHeight * scaleFactor + offsetY
                val endX = endLandmark.x() * imageWidth * scaleFactor + offsetX
                val endY = endLandmark.y() * imageHeight * scaleFactor + offsetY

                canvas.drawLine(startX, startY, endX, endY, linePaint)
            }
        }
    }

    fun setResults(
        taskResults: List<out TaskResult>,
        imageHeight: Int,
        imageWidth: Int,
        inputBitmap: Bitmap?,
        runningMode: RunningMode = RunningMode.IMAGE,
        showDebuggingAnnotations: Boolean = false
        ) {
        results = taskResults

        this.imageHeight = imageHeight
        this.imageWidth = imageWidth
        this.inputBitmap = inputBitmap

        scaleFactor = when (runningMode) {
            RunningMode.IMAGE,
            RunningMode.VIDEO -> {
                min(width * 1f / imageWidth, height * 1f / imageHeight)
            }
            RunningMode.LIVE_STREAM -> {
                // PreviewView is in FILL_START mode. So we need to scale up the
                // landmarks to match with the size that the captured images will be
                // displayed.
                max(width * 1f / imageWidth, height * 1f / imageHeight)
            }
        }
        this.showDebuggingAnnotations = showDebuggingAnnotations
        invalidate()
    }

   private fun cropImageToBoundingBox(inputBitmap: Bitmap): Bitmap {
       var (left, right) = getBoundingBoxLeftAndRight()
       var (top, bottom) = getBoundingBoxTopAndBottom()

       var width = (right - left).toInt()
       var height = (bottom - top).toInt()

       val scaledImageHeight = imageHeight * scaleFactor
       //With is same as height to make it square
       val scaledImageWidth = scaledImageHeight
       if(width < height) {
          val sqOffset =  (height - width) / 2
           left -= sqOffset
           if (left < 0) {
                left = 0f
           }
           top -= sqOffset
           if (top < 0) {
               top = 0f
           }
           width = height
       }

       // Calculate offsets to center the image on the canvas
       val offsetX = (width - scaledImageWidth) / 4f
       val offsetY = (height - scaledImageHeight) / 8f

       // Scale the input bitmap to match the OverlayView dimensions
       val scaledBitmap = Bitmap.createScaledBitmap(inputBitmap, (imageWidth * scaleFactor).toInt(), (imageHeight * scaleFactor).toInt(), true)

       val croppedImage = Bitmap.createBitmap(scaledBitmap, (left - offsetX).toInt(), (top - offsetY).toInt(), width, height)
       return croppedImage
   }

    private fun convertBitmapToBytes(bitmap: Bitmap): ByteArray {
        val byteArrayOutputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, byteArrayOutputStream)
        return byteArrayOutputStream.toByteArray()
    }

    companion object {
        private const val LANDMARK_STROKE_WIDTH = 8F
        private const val BOUNDING_BOX_STROKE_WIDTH = 10F
        private const val BOUNDING_BOX_WIDTH =960F
        private const val BOUNDING_BOX_HEIGHT = 1280F
        private const val TEXT_SIZE = 80F
        private const val TAG = "Face Landmarker Overlay"
    }
}
