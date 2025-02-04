package io.ooru.face.liveness.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.Log
import android.view.View
import androidx.core.content.ContextCompat
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import kotlin.math.max
import kotlin.math.min

class OverlayView(context: Context?, attrs: AttributeSet?) :
    View(context, attrs) {

    private var showLandmarks: Boolean = false
    private var results: FaceLandmarkerResult? = null
    private var linePaint = Paint()
    private var pointPaint = Paint()
    private var boundingBoxPaint = Paint()
    private var textPaint = Paint()

    private var scaleFactor: Float = 1f
    private var imageWidth: Int = 1
    private var imageHeight: Int = 1

    init {
        initPaints()
    }

    fun clear() {
        results = null
        linePaint.reset()
        pointPaint.reset()
        boundingBoxPaint.reset()
        textPaint.reset()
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

        // Draw the oval-shaped bounding box
        drawBoundingBox(canvas)

        // Clear previous drawings if results exist but have no face landmarks
        if (results?.faceLandmarks().isNullOrEmpty()) {
            clear()
            return
        }

        results?.let { faceLandmarkerResult ->

            // Calculate scaled image dimensions
            val scaledImageWidth = imageWidth * scaleFactor
            val scaledImageHeight = imageHeight * scaleFactor

            // Calculate offsets to center the image on the canvas
            val offsetX = (width - scaledImageWidth) / 2f
            val offsetY = (height - scaledImageHeight) / 2f


            // Iterate through each detected face
            faceLandmarkerResult.faceLandmarks().forEach { faceLandmarks ->
                if(showLandmarks) {

                    // Draw all landmarks for the current face
                    drawFaceLandmarks(canvas, faceLandmarks, offsetX, offsetY)

                    // Draw all connectors for the current face
                    drawFaceConnectors(canvas, faceLandmarks, offsetX, offsetY)

                }

                // Check if the face is within the bounding box
                val (result, message) = isFaceWithinBoundingBox(faceLandmarks)
                if (!result && message != null) {
                    val top = getBoundingBoxTop()
                    val left = getBoundingBoxLeft()
                    val messageX = left + BOUNDING_BOX_WIDTH / 2
                    val messageY = top + BOUNDING_BOX_HEIGHT / 2 - TEXT_SIZE
                    canvas.drawText(message, messageX, messageY, textPaint)
                    Log.v(TAG, "Face within bounding box: $result, message: $message")
                }
            }

        }
    }

    private fun drawBoundingBox(canvas: Canvas) {
        val (left, right) = getBoundingBoxLeftAndRight()
        val (top, bottom) = getBoundingBoxTopAndBottom()
        val rect = RectF(left, top, right, bottom)
        canvas.drawOval(rect, boundingBoxPaint)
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

    private fun isFaceWithinBoundingBox(faceLandmarks: List<NormalizedLandmark>): Pair<Boolean, String?> {
        val (left, right) = getBoundingBoxLeftAndRight()
        val (top, bottom) = getBoundingBoxTopAndBottom()

        val faceWidth = (faceLandmarks.maxOf { it.x() } - faceLandmarks.minOf { it.x() }) * imageWidth * scaleFactor
        val faceHeight = (faceLandmarks.maxOf { it.y() } - faceLandmarks.minOf { it.y() }) * imageHeight * scaleFactor

        val message = when {
            faceWidth > BOUNDING_BOX_WIDTH * 0.8 || faceHeight > BOUNDING_BOX_HEIGHT * 0.8 -> "Move your face back"
            faceWidth < BOUNDING_BOX_WIDTH * 0.5 || faceHeight < BOUNDING_BOX_HEIGHT * 0.5 -> "Move your face closer"
            else -> {
                faceLandmarks.forEach { landmark ->
                    val x = landmark.x() * imageWidth * scaleFactor + (width - imageWidth * scaleFactor) / 2f
                    val y = landmark.y() * imageHeight * scaleFactor + (height - imageHeight * scaleFactor) / 2f
                    when {
                        x < left -> return Pair(false, "Move your face to the right")
                        x > right -> return Pair(false, "Move your face to the left")
                        y < top -> return Pair(false, "Move your face down")
                        y > bottom -> return Pair(false, "Move your face up")
                    }
                }
                null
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
        faceLandmarkerResults: FaceLandmarkerResult,
        imageHeight: Int,
        imageWidth: Int,
        runningMode: RunningMode = RunningMode.IMAGE,
        showLandmarks: Boolean = false
    ) {
        results = faceLandmarkerResults

        this.imageHeight = imageHeight
        this.imageWidth = imageWidth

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
        this.showLandmarks = showLandmarks
        invalidate()
    }

    companion object {
        private const val LANDMARK_STROKE_WIDTH = 8F
        private const val BOUNDING_BOX_STROKE_WIDTH = 10F
        private const val BOUNDING_BOX_WIDTH =750F
        private const val BOUNDING_BOX_HEIGHT = 1000F
        private const val TEXT_SIZE = 80F
        private const val TAG = "Face Landmarker Overlay"
    }
}
