package io.ooru.face.liveness.frontend.fragment

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.util.Range
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import android.util.Size
import androidx.fragment.app.activityViewModels
import androidx.navigation.Navigation
import io.ooru.face.liveness.sdk.helper.FaceDetectorHelper
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.core.RunningMode
import io.ooru.face.liveness.frontend.R
import io.ooru.face.liveness.frontend.databinding.FragmentCameraBinding
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveness.sdk.pipeline.BehaviouralAnalyzer
import io.ooru.face.liveness.sdk.pipeline.CombinedSpoofDetectionAnalyzer
import io.ooru.face.liveness.sdk.pipeline.FaceDetector
import io.ooru.face.liveness.sdk.pipeline.FaceLivenessPipeline
import io.ooru.face.liveness.sdk.pipeline.FaceLivenessResult
import io.ooru.face.liveness.sdk.pipeline.PipelineStage
import io.ooru.face.liveness.sdk.pipeline.SmileAnalyzer
import io.ooru.face.liveness.sdk.pipeline.WaitForResponses
import io.ooru.face.liveness.sdk.pipeline.WebSocketDataCollector
import io.ooru.face.liveness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveness.frontend.MainViewModel
import io.ooru.face.liveness.frontend.OverlayView
import io.ooru.face.liveness.frontend.db.FaceLivenessResultDatabaseHelper
import io.ooru.face.liveness.frontend.db.AuthenticationTransactionDatabaseHelper
import io.ooru.face.liveness.sdk.pipeline.alg.Color
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import android.location.Location
import android.location.LocationManager
import android.Manifest
import android.content.pm.PackageManager
import io.ooru.face.liveness.frontend.BioChqFaceLivenessMainActivity

class CameraFragment : Fragment(), FaceLandmarkerHelper.LandmarkerListener,
    FaceDetectorHelper.DetectorListener {
    companion object {
        private const val TAG = "Face Landmarker"
    }

    private var _fragmentCameraBinding: FragmentCameraBinding? = null

    private val fragmentCameraBinding
        get() = _fragmentCameraBinding!!

    private lateinit var faceLandmarkerHelper: FaceLandmarkerHelper
    private lateinit var faceDetectorHelper: FaceDetectorHelper
    private lateinit var faceLivenessPipeline: FaceLivenessPipeline
    private lateinit var overlayView: OverlayView
    private lateinit var webSocketCollector: WebSocketDataCollector

    private val viewModel: MainViewModel by activityViewModels()

    private var preview: Preview? = null
    private var imageAnalyzer: ImageAnalysis? = null
    private var camera: Camera? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraFacing = CameraSelector.LENS_FACING_FRONT

    /** Blocking ML operations are performed using this executor */
    private lateinit var backgroundExecutor: ExecutorService

    private var lastProcessedTime = 0L

    private lateinit var locationManager: LocationManager
    private var currentLocation: Location? = null

    override fun onResume() {
        super.onResume()
        // Make sure that all permissions are still present, since the
        // user could have removed them while the app was in paused state.
        if (!PermissionsFragment.hasPermissions(requireContext())) {
            Navigation.findNavController(
                requireActivity(), R.id.fragment_container
            ).navigate(R.id.action_camera_to_permissions)
        }

        // Set screen brightness to full
        val window = requireActivity().window
        val layoutParams = window.attributes
        layoutParams.screenBrightness = 1.0f
        window.attributes = layoutParams

        // Start the FaceLandmarkerHelper again when users come back
        // to the foreground.
        backgroundExecutor.execute {
            if (faceLandmarkerHelper.isClose()) {
                faceLandmarkerHelper.setupFaceLandmarker()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if(this::faceLandmarkerHelper.isInitialized) {
            viewModel.setMaxFaces(faceLandmarkerHelper.maxNumFaces)
            viewModel.setMinFaceDetectionConfidence(faceLandmarkerHelper.minFaceDetectionConfidence)
            viewModel.setMinFaceTrackingConfidence(faceLandmarkerHelper.minFaceTrackingConfidence)
            viewModel.setMinFacePresenceConfidence(faceLandmarkerHelper.minFacePresenceConfidence)
            viewModel.setDelegate(faceLandmarkerHelper.currentDelegate)

            // Close the FaceLandmarkerHelper and release resources
            backgroundExecutor.execute { faceLandmarkerHelper.clearFaceLandmarker() }
        }
    }

    override fun onDestroyView() {
        _fragmentCameraBinding = null
        super.onDestroyView()

        // Cleanup WebSocket
        if (::webSocketCollector.isInitialized) {
            webSocketCollector.cleanup()
        }

        // Shut down our background executor
        backgroundExecutor.shutdown()
        backgroundExecutor.awaitTermination(
            Long.MAX_VALUE, TimeUnit.NANOSECONDS
        )

        // Show the toolbar again when the fragment is destroyed
        val toolbar = activity?.findViewById<Toolbar>(R.id.toolbar)
        toolbar?.visibility = View.VISIBLE

        // Banner view removed to fix integration issues
        // val bannerView = activity?.findViewById<View>(R.id.banner_view)
        // bannerView?.visibility = View.VISIBLE
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _fragmentCameraBinding =
            FragmentCameraBinding.inflate(inflater, container, false)

        // Hide the activity's toolbar
        val toolbar = activity?.findViewById<Toolbar>(R.id.toolbar)
        toolbar?.visibility = View.GONE

        // Banner view removed to fix integration issues
        // val bannerView = activity?.findViewById<View>(R.id.banner_view)
        // bannerView?.visibility = View.GONE

        return fragmentCameraBinding.root
    }

    @SuppressLint("MissingPermission")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize faceLivenessPipeline and overlayView
        overlayView = fragmentCameraBinding.overlay

        // Initialize WebSocket collector
        webSocketCollector = WebSocketDataCollector(requireContext())
        webSocketCollector.startDataCollection {
            Log.d(TAG, "WebSocket session completed")
        }

        // Initialize our background executor
        backgroundExecutor = Executors.newSingleThreadExecutor()

        // Check if we're in offline mode from the viewModel (set by BioChqFaceLivenessMainActivity)
        val isOfflineMode = viewModel.isOfflineMode
        Log.d(TAG, "Offline mode from viewModel: $isOfflineMode")

        // Observe camera facing direction
        viewModel.cameraFacing.observe(viewLifecycleOwner) { facing ->
            this.cameraFacing = facing
            bindCameraUseCases()
        }

        // Wait for the views to be properly laid out
        fragmentCameraBinding.viewFinder.post {
            // Set up the camera and its use cases
            setUpCamera()
        }

        // Create the FaceLandmarkerHelper that will handle the inference
        backgroundExecutor.execute {


            faceDetectorHelper = FaceDetectorHelper(
                context = requireContext(),
                runningMode = RunningMode.LIVE_STREAM,
                faceDetectorListener = this
            )

            faceLandmarkerHelper = FaceLandmarkerHelper(
                context = requireContext(),
                runningMode = RunningMode.LIVE_STREAM,
                minFaceDetectionConfidence = viewModel.currentMinFaceDetectionConfidence,
                minFaceTrackingConfidence = viewModel.currentMinFaceTrackingConfidence,
                minFacePresenceConfidence = viewModel.currentMinFacePresenceConfidence,
                maxNumFaces = viewModel.currentMaxFaces,
                currentDelegate = viewModel.currentDelegate,
                faceLandmarkerHelperListener = this
            )

            faceLivenessPipeline = createFaceLivenessPipeline(isOfflineMode)

            overlayView.faceLandmarkerHelper = faceLandmarkerHelper
            overlayView.faceDetectorHelper = faceDetectorHelper
            overlayView.faceLivenessPipeline = faceLivenessPipeline

            overlayView.faceNotDetectedCallback = faceLivenessPipeline::onFaceNotDetected
            overlayView.multipleFaceDetectedCallback = faceLivenessPipeline::onMultipleFacesDetected
            overlayView.onErrorCallback = faceLivenessPipeline::onError
        }

    }

    private fun createFaceLivenessPipeline(isOfflineMode: Boolean = false): FaceLivenessPipeline {
        Log.d(TAG, "Creating face liveness pipeline with offline mode: $isOfflineMode")
        var initialStages = listOf(
            FaceDetector(
                faceLandmarkerHelper,
                faceDetectorHelper,
                ::handleMultipleFacesDetected,
                ::handleErrorOccurred
            )
        ) as List<PipelineStage<in TaskResult>>

        val middleShufflableStages = if (isOfflineMode) {
            Log.d(TAG, "Offline mode: Using simplified pipeline without color spoof detection")
            // In offline mode, only use basic smile analyzer - skip color-based spoof detection
            listOf(
                SmileAnalyzer(
                    faceLandmarkerHelper,
                    faceDetectorHelper,
                    ::handleFaceNotDetected,
                    ::handleMultipleFacesDetected,
                    ::handleErrorOccurred,
                    retryCount = viewModel.smileAlgorithmWaitSeconds * viewModel.desiredFPS
                )
            ) as List<PipelineStage<in TaskResult>>
        } else {
            Log.d(TAG, "Online mode: Using full pipeline with color spoof detection")
            // In online mode, use full pipeline with color spoof detection
            var middleStages1 = mutableListOf(
                SmileAnalyzer(
                    faceLandmarkerHelper,
                    faceDetectorHelper,
                    ::handleFaceNotDetected,
                    ::handleMultipleFacesDetected,
                    ::handleErrorOccurred,
                    retryCount = viewModel.smileAlgorithmWaitSeconds * viewModel.desiredFPS
                ),
                CombinedSpoofDetectionAnalyzer(
                    faceLandmarkerHelper,
                    faceDetectorHelper,
                    ::handleFaceNotDetected,
                    ::handleMultipleFacesDetected,
                    ::handleErrorOccurred,
                    showColorInsideOval = viewModel.showColorInsideOval,
                    getDebugImages = viewModel.needsDebugImages,
                    apiCallsRetryCount = viewModel.apiCallsRetryCount,
                    concurrentAPICalls = viewModel.concurrentAPICalls,
                    skipFramesDurationBeforeProcessingMilliSeconds = viewModel.initalWaitMilliSecondsInStage
                ),
            ) as List<PipelineStage<in TaskResult>>

            val middleStages2 = Color.values().map { color ->
                    CombinedSpoofDetectionAnalyzer(
                        faceLandmarkerHelper,
                        faceDetectorHelper,
                        ::handleFaceNotDetected,
                        ::handleMultipleFacesDetected,
                        ::handleErrorOccurred,
                        color = color,
                        showColorInsideOval = viewModel.showColorInsideOval,
                        getDebugImages = viewModel.needsDebugImages,
                        apiCallsRetryCount = viewModel.apiCallsRetryCount,
                        concurrentAPICalls = viewModel.concurrentAPICalls,
                        skipFramesDurationBeforeProcessingMilliSeconds = viewModel.initalWaitMilliSecondsInStage
                    )
                } as List<PipelineStage<in TaskResult>>

            middleStages1 + middleStages2
        }

        var finishingStages = mutableListOf<PipelineStage<in TaskResult>>()
        if(viewModel.enableFaceBlendAnalysis) {
            finishingStages.add(
                BehaviouralAnalyzer(
                    faceLandmarkerHelper,
                    faceDetectorHelper,
                    {},
                    ::handleMultipleFacesDetected,
                    ::handleErrorOccurred
                ) as PipelineStage<in TaskResult>
            )
        }
        finishingStages.add(
            WaitForResponses(
                faceLandmarkerHelper,
                faceDetectorHelper,
                ::handleMultipleFacesDetected,
                ::handleErrorOccurred,
                webSocketCollector
            ) as PipelineStage<in TaskResult>
        )

        var stages =
            initialStages +
                    (if (viewModel.randomizeStagesExecutionOrder)
                        middleShufflableStages.shuffled()
                    else
                        middleShufflableStages) +
                    finishingStages

        return FaceLivenessPipeline(
            stages,
            viewModel.overallThreshold,
            ::handleFaceLivessResult
        )
    }

    private fun handleFaceLivessResult(result: FaceLivenessResult) {
        // Get offline mode status
        val isOfflineMode = activity?.intent?.getBooleanExtra("offline_mode", false) ?: false
        Log.d(TAG, "Handling face liveness result in ${if (isOfflineMode) "offline" else "online"} mode: ${result.faceResult}")
        
        // Show a toast for the face liveness result in testing mode
        if(viewModel.testingMode) {
            activity?.runOnUiThread {
                Toast.makeText(
                    requireContext(),
                    "Face Liveness Result: ${result.faceResult}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        
        val transactionId = UUID.randomUUID().toString()
        var imageFilePath: String? = null
        context?.let {
            imageFilePath = saveDetectedImage(it, transactionId)
        }
        
        Thread {
            var latch: CountDownLatch? = null
            val allResults = mutableListOf<FaceLivenessResult>()

            // Always save results regardless of viewModel.saveResults flag
            allResults.addAll(faceLivenessPipeline.stages.flatMap { it -> it.results })
            faceLivenessPipeline.finalResult?.let {
                if (viewModel.testingMode && context != null) {
                    // Show PASS/FAIL dialog
                    latch = showPassFailDialog(it)
                }
                allResults.add(it)
            }

            // Wait in background thread for the user to select PASS/FAIL
            latch?.let {
                it.await()
            }

            // Save to both databases
            context?.let { ctx ->
                // Save to face liveness database
                saveToTable(ctx, allResults, transactionId, imageFilePath)

                // Save to authentication transaction database
                val dbHelper = AuthenticationTransactionDatabaseHelper.getInstance(ctx)
                val timestamp = System.currentTimeMillis()

                try {
                    val rowId = dbHelper.insertAuthenticationTransaction(
                        transactionId = transactionId,
                        claimJson = null,
                        applicationInfoJson = null,
                        relyingPartyId = activity?.intent?.getStringExtra("relayingPartyName") ?: "Unknown",
                        authModes = "FACE_LIVENESS",
                        onlineOffline = if (isOfflineMode) "OFFLINE" else "ONLINE",
                        livenessAlgorithms = allResults.joinToString(",") { it.algorithmName },
                        timestamp = timestamp,
                        latitude = currentLocation?.latitude,
                        longitude = currentLocation?.longitude,
                        altitude = currentLocation?.altitude,
                        verificationStatus = if (result.faceResult == FaceResult.GENUINE) "SUCCESS" else "FAILURE"
                    )
                    Log.d("AuthDB", "Inserted liveness result with rowId: $rowId")
                } catch (e: Exception) {
                    Log.e("AuthDB", "Error inserting liveness result", e)
                }
            }

            finishActivityWithResult(result.faceResult, imageFilePath)
        }.start()
    }

    private fun showPassFailDialog(faceLivenessResult: FaceLivenessResult): CountDownLatch {
        val latch = CountDownLatch(1)

        activity?.runOnUiThread {
            val dialog = AlertDialog.Builder(requireContext())
                .setTitle("Testing Mode")
                .setMessage("Current result is: ${faceLivenessResult.faceResult}. Is it PASS/FAIL?")
                .setPositiveButton("PASS") { _, _ ->
                    faceLivenessResult.testResult = "PASS"
                    latch.countDown()
                }
                .setNegativeButton("FAIL") { _, _ ->
                    faceLivenessResult.testResult = "FAIL"
                    latch.countDown()
                }
                .setOnCancelListener {
                    latch.countDown()
                }
                .create()
            dialog.show()
        }

        return latch

    }

    fun finishActivityWithResult(result: FaceResult, imageFilePath: String?) {
        // Get offline mode status
        val isOfflineMode = activity?.intent?.getBooleanExtra("offline_mode", false) ?: false
        Log.d(TAG, "Finishing activity with result: $result, offline mode: $isOfflineMode")
        
        try {
            // Finish the activity with the result
            val resultIntent = Intent()

            if(result == FaceResult.GENUINE) {
                resultIntent.putExtra("face_liveness_result", "Genuine")
                
                // Handle probe image creation for offline mode
                if (isOfflineMode && imageFilePath != null) {
                    val imageFile = File(imageFilePath)
                    if (imageFile.exists()) {
                        try {
                            // Save directly as probe.jpg for offline verification in the internal files directory
                            // This matches the location where MainActivity expects to find it
                            val probeFile = File(requireContext().filesDir, "probe.jpg")
                            if (probeFile.exists()) {
                                probeFile.delete()
                            }
                            
                            // Copy the captured image to probe.jpg
                            imageFile.copyTo(probeFile)
                            Log.d(TAG, "Probe image saved for offline mode: ${probeFile.path}")
                            
                            // Also create a URI for external access if needed
                            val externalProbeFile = File(
                                requireContext().getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                                "probe.jpg"
                            )
                            if (externalProbeFile.exists()) {
                                externalProbeFile.delete()
                            }
                            imageFile.copyTo(externalProbeFile)
                            
                            val probeUri = FileProvider.getUriForFile(
                                requireContext(),
                                "${requireContext().packageName}.provider",
                                externalProbeFile
                            )
                            
                            resultIntent.putExtra(MediaStore.EXTRA_OUTPUT, probeUri)
                            resultIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            
                        } catch (e: Exception) {
                            Log.e(TAG, "Error saving probe image for offline mode", e)
                            // Continue without setting the URI if there's an error
                        }
                    } else {
                        Log.w(TAG, "Image file does not exist: $imageFilePath")
                    }
                } else {
                    // For online mode, create a photo.jpg file (legacy behavior)
                    if (imageFilePath != null) {
                        val imageFile = File(imageFilePath)
                        if (imageFile.exists()) {
                            try {
                                val photoFile = File(
                                    requireContext().getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                                    "photo.jpg"
                                )
                                if (photoFile.exists()) {
                                    photoFile.delete()
                                }
                                
                                imageFile.copyTo(photoFile)
                                
                                val photoUri = FileProvider.getUriForFile(
                                    requireContext(),
                                    "${requireContext().packageName}.provider",
                                    photoFile
                                )
                                
                                resultIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
                                resultIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error saving photo image", e)
                            }
                        }
                    }
                }
                
                resultIntent.putExtra("offline_mode", isOfflineMode)
                try {
                    getContext()?.grantUriPermission(
                        "io.ooru.oorubiometricsdk",
                        resultIntent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Error granting URI permission", e)
                    // Continue without granting permission if there's an error
                }

            } else {
                resultIntent.putExtra("face_liveness_result", "Fake")
                resultIntent.putExtra("offline_mode", isOfflineMode)
            }

            // Safely set result and finish activity
            activity?.let { act ->
                Log.d(TAG, "Setting result and finishing activity")
                if (act is BioChqFaceLivenessMainActivity) {
                    act.safeSetResult(Activity.RESULT_OK, resultIntent)
                } else {
                    act.setResult(Activity.RESULT_OK, resultIntent)
                }
                act.finish()
            } ?: run {
                Log.e(TAG, "Activity is null, cannot set result")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error in finishActivityWithResult", e)
            // Try to finish with a basic result in case of error
            try {
                activity?.let { act ->
                    val errorIntent = Intent()
                    errorIntent.putExtra("face_liveness_result", "Error")
                    errorIntent.putExtra("error_message", e.message)
                    act.setResult(Activity.RESULT_OK, errorIntent)
                    act.finish()
                }
            } catch (e2: Exception) {
                Log.e(TAG, "Error in fallback result setting", e2)
            }
        }
    }

    private fun saveImageToUri(uri: Uri, imageBytes: ByteArray) {
        try {
            val contentResolver = requireContext().contentResolver
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(imageBytes)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving image to Uri: $e")
        }
    }

    private fun saveDetectedImage(context: Context, transactionId: String): String? {
        // Store inside a folder "face_liveness/detected_images"
        val dirPath = File(context.getExternalFilesDir(null), "face_liveness/detected_images")
        if (!dirPath.exists()) {
            dirPath.mkdirs()
        }

        // Save as JPG instead of PNG to avoid conversion issues
        val imageFileName = "face_liveness_$transactionId.jpg"
        val imageFile = File(dirPath, imageFileName)
        if (imageFile.exists()) {
            imageFile.delete()
        }
        
        val imageByteArray = overlayView.faceImageBytesWithMaxScore
        return imageByteArray?.let {
            try {
                val fileOutputStream = FileOutputStream(imageFile)
                fileOutputStream.write(imageByteArray)
                fileOutputStream.close()
                Log.d(TAG, "Successfully saved detected image: ${imageFile.path}")
                imageFile.path
            } catch (e: Exception) {
                Log.e(TAG, "Error saving image file: $e")
                null
            }
        } ?: run {
            Log.w(TAG, "No face image bytes available to save")
            null
        }
    }

    private fun saveToTable(context: Context, allResults: List<FaceLivenessResult>, transactionId:String, imageFileName:String?) {

        val dbHelper = FaceLivenessResultDatabaseHelper(context)
        val db = dbHelper.writableDatabase

        allResults.forEach { result ->
            val values = ContentValues().apply {
                put(FaceLivenessResultDatabaseHelper.COLUMN_ALGORITHM_NAME, result.algorithmName)
                put(FaceLivenessResultDatabaseHelper.COLUMN_WEIGHTAGE, result.weightage)
                put(FaceLivenessResultDatabaseHelper.COLUMN_SCORE, result.score)
                put(FaceLivenessResultDatabaseHelper.COLUMN_THRESHOLD, result.threshold)
                put(FaceLivenessResultDatabaseHelper.COLUMN_FACE_RESULT, result.faceResult.toString())
                put(FaceLivenessResultDatabaseHelper.COLUMN_ERROR_MESSAGE, result.errorMessage)
                put(FaceLivenessResultDatabaseHelper.COLUMN_STATUS, result.status.toString())
                put(FaceLivenessResultDatabaseHelper.COLUMN_TIMESTAMP, result.timestamp)
                put(FaceLivenessResultDatabaseHelper.COLUMN_TRANSACTION_ID, transactionId)
                put(FaceLivenessResultDatabaseHelper.COLUMN_TEST_RESULT, result.testResult)
                result.responseJson?.let {
                    put(
                        FaceLivenessResultDatabaseHelper.COLUMN_ADDITIONAL_INFO,
                        storeImagesToFiles(it, transactionId)
                    )
                }
                if(result == faceLivenessPipeline.finalResult && imageFileName != null) {
                    put(FaceLivenessResultDatabaseHelper.COLUMN_IMAGE_FILE, imageFileName)
                }
            }
            db.insert(FaceLivenessResultDatabaseHelper.TABLE_NAME, null, values)
        }

        db.close()
    }

    fun storeImagesToFiles(jsonObject: JSONObject, transactionId:String): String {
        context?.let {
            val externalDir = File(it.getExternalFilesDir(null), "face_liveness/debug_images")
            if (!externalDir.exists()) {
                externalDir.mkdirs()
            }

            fun processJsonObject(jsonObject: JSONObject) {
                val keys = jsonObject.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = jsonObject.get(key)
                    if (value is JSONObject) {
                        processJsonObject(value)
                    } else if (key.toLowerCase().contains("image") && key.toLowerCase().contains("base64") && value is String) {
                        val base64Image = value
                        val imageBytes = Base64.decode(base64Image, Base64.DEFAULT)
                        val imageFile = File(externalDir, "$key-$transactionId.png")
                        try {
                            FileOutputStream(imageFile).use { fos ->
                                fos.write(imageBytes)
                            }
                            jsonObject.put(key, imageFile.absolutePath)
                        } catch (e: IOException) {
                            Log.d(TAG, "Error saving image file: $e")
                        }
                    }
                }
            }

            processJsonObject(jsonObject)
        }
        return jsonObject.toString()

    }

    private fun handleFaceNotDetected() {
        faceLivenessPipeline.setEnded()
        activity?.runOnUiThread {
            //Show alert saying face not detected
            AlertDialog.Builder(requireContext())
                .setTitle("Face not detected")
                .setMessage("Face not detected. Exiting...")
                .setPositiveButton("OK") { dialog, _ ->
                    dialog.dismiss()
                    //Exit the fragment
                    Navigation.findNavController(
                        requireActivity(), R.id.fragment_container
                    ).navigateUp()
                }
                .show()
        }
    }

    private fun handleMultipleFacesDetected() {
        faceLivenessPipeline.setEnded()
        activity?.runOnUiThread {
            //Show alert saying multiple faces detected
            AlertDialog.Builder(requireContext())
                .setTitle("Multiple faces detected")
                .setMessage("Multiple faces detected. Exiting...")
                .setPositiveButton("OK") { dialog, _ ->
                    dialog.dismiss()
                    //Exit the fragment
                    Navigation.findNavController(
                        requireActivity(), R.id.fragment_container
                    ).navigateUp()
                }
                .show()
        }
    }

    private fun handleErrorOccurred(errorCode: Int, error: String) {
        faceLivenessPipeline.setEnded()
        activity?.runOnUiThread {
            //Show alert saying multiple faces detected
            AlertDialog.Builder(requireContext())
                .setTitle("Error Occurred")
                .setMessage("Error occurred: $errorCode - $error")
                .setPositiveButton("OK") { dialog, _ ->
                    dialog.dismiss()
                    //Exit the fragment
                    Navigation.findNavController(
                        requireActivity(), R.id.fragment_container
                    ).navigateUp()
                }
                .show()
        }
    }

    // Initialize CameraX, and prepare to bind the camera use cases
    private fun setUpCamera() {
        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(requireContext())
        cameraProviderFuture.addListener(
            {
                // CameraProvider
                cameraProvider = cameraProviderFuture.get()

                // Build and bind the camera use cases
                bindCameraUseCases()
            }, ContextCompat.getMainExecutor(requireContext())
        )
    }

    // Declare and bind preview, capture and analysis use cases
    @SuppressLint("UnsafeOptInUsageError")
    private fun bindCameraUseCases() {

        // Ensure the camera provider is initialized
        if (cameraProvider == null) {
            setUpCamera()
            return
        }

        // CameraProvider
        val cameraProvider = cameraProvider
            ?: throw IllegalStateException("Camera initialization failed.")

        val cameraSelector =
            CameraSelector.Builder().requireLensFacing(cameraFacing).build()

        // Preview with highest available resolution
        preview = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
            .setTargetRotation(fragmentCameraBinding.viewFinder.display.rotation)

            .build()

        // ImageAnalysis with highest quality settings
        imageAnalyzer = ImageAnalysis.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
            .setTargetRotation(fragmentCameraBinding.viewFinder.display.rotation)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
            .also {
                it.setAnalyzer(backgroundExecutor) { image ->
                    detectFace(image)
                }
            }

        // Camera quality settings
        val cameraControl = camera?.cameraControl
        if(cameraControl != null) {
            val camera2CameraControl = Camera2CameraControl.from(cameraControl)
            val captureRequestOptions = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
                .setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
                )
                .setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CaptureRequest.CONTROL_AWB_MODE_AUTO
                )
                .setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
                .setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )

                .build()
            camera2CameraControl.setCaptureRequestOptions(captureRequestOptions)
        }


        // Must unbind the use-cases before rebinding them
        cameraProvider.unbindAll()

        try {
            // A variable number of use-cases can be passed here -
            // camera provides access to CameraControl & CameraInfo
            camera = cameraProvider.bindToLifecycle(
                this, cameraSelector, preview, imageAnalyzer
            )

            // Attach the viewfinder's surface provider to preview use case
            preview?.setSurfaceProvider(fragmentCameraBinding.viewFinder.surfaceProvider)
        } catch (exc: Exception) {
            Log.e(TAG, "Use case binding failed", exc)
        }
    }

    private fun detectFace(imageProxy: ImageProxy) {
        val currentTime = System.currentTimeMillis()
        val timeElapsed = currentTime - lastProcessedTime

        // Calculate the interval in milliseconds for the desired FPS
        val frameInterval = 1000 / viewModel.desiredFPS

        if (timeElapsed >= frameInterval) {
            lastProcessedTime = currentTime

            if (faceLivenessPipeline.isEnded()) {
                overlayView.clear()
                imageProxy.close()
                return
            }

            // Get image bytes for WebSocket
            val imageBytes = overlayView.faceImageBytesWithMaxScore
            imageBytes?.let {
                webSocketCollector.processFrame(it)
            }

            if (!faceLivenessPipeline.feed(imageProxy, cameraFacing)) {
                // Done with the pipeline
                faceLivenessPipeline.setEnded()

                // Close the imageProxy
                imageProxy.close()
                activity?.runOnUiThread {
                    // Navigate up
                    Navigation.findNavController(
                        requireActivity(), R.id.fragment_container
                    ).navigateUp()
                }
            }
        } else {
            imageProxy.close()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        imageAnalyzer?.targetRotation =
            fragmentCameraBinding.viewFinder.display.rotation
    }

    // Update UI after face have been detected. Extracts original
    // image height/width to scale and place the landmarks properly through
    // OverlayView
    override fun onLandmarkerResults(
        resultBundle: FaceLandmarkerHelper.ResultBundle
    ) {
        activity?.runOnUiThread {
            if (_fragmentCameraBinding != null) {

                // Pass necessary information to OverlayView for drawing on the canvas
                fragmentCameraBinding.overlay.setResults(
                    listOf(resultBundle.result),
                    resultBundle.inputImageHeight,
                    resultBundle.inputImageWidth,
                    resultBundle.inputBitmap,
                    RunningMode.LIVE_STREAM,
                    viewModel.isShowDebuggingAnnotations,
                )
                // Force a redraw
                fragmentCameraBinding.overlay.invalidate()
            }
        }
    }

    // Update UI after face have been detected. Extracts original
    // image height/width to scale and place the landmarks properly through
    // OverlayView
    override fun onDetectorResults(
        resultBundle: FaceDetectorHelper.ResultBundle
    ) {
        activity?.runOnUiThread {
            if (_fragmentCameraBinding != null) {

                // Pass necessary information to OverlayView for drawing on the canvas
                fragmentCameraBinding.overlay.setResults(
                    resultBundle.results,
                    resultBundle.inputImageHeight,
                    resultBundle.inputImageWidth,
                    resultBundle.inputBitmap,
                    RunningMode.LIVE_STREAM,
                    viewModel.isShowDebuggingAnnotations
                )
                // Force a redraw
                fragmentCameraBinding.overlay.invalidate()
            }
        }
    }

    override fun onLandmarkerEmpty() {
        fragmentCameraBinding.overlay.clear()
        activity?.runOnUiThread {
            faceLivenessPipeline.onFaceNotDetected()
        }
    }

    override fun onLandmarkerError(error: String, errorCode: Int) {
        activity?.runOnUiThread {
            Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show()
            faceLivenessPipeline.onError(errorCode, error)

        }
    }

    override fun onDetectorEmpty() {
        activity?.runOnUiThread {
            faceLivenessPipeline.onFaceNotDetected()
        }
    }

    override fun onDetectorError(error: String, errorCode: Int) {
        activity?.runOnUiThread {
            Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show()
            faceLivenessPipeline.onError(errorCode, error)

        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)

        // Initialize location services
        locationManager = requireActivity().getSystemService(Context.LOCATION_SERVICE) as LocationManager

        // Get location if permission is granted
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            getLastLocation()
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLastLocation() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {

            try {
                // Try GPS provider first
                val gpsLocation = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (gpsLocation != null) {
                    currentLocation = gpsLocation
                    Log.d("Location", "Got GPS location in fragment: lat=${gpsLocation.latitude}, lng=${gpsLocation.longitude}")
                    return
                }

                // Fall back to network provider
                val networkLocation = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (networkLocation != null) {
                    currentLocation = networkLocation
                    Log.d("Location", "Got network location in fragment: lat=${networkLocation.latitude}, lng=${networkLocation.longitude}")
                }
            } catch (e: Exception) {
                Log.e("Location", "Error getting location in fragment", e)
            }
        }
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)
        val exportMenuItem = menu.findItem(R.id.action_export)
        exportMenuItem?.isVisible = false
        menu.findItem(R.id.action_toggle_camera).setVisible(false)
        val settingsItem = menu.findItem(R.id.action_settings)
        settingsItem?.isVisible = true  // Enable settings access during camera phase
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> {
                // Delegate settings action to parent activity (BioChqFaceLivenessMainActivity)
                activity?.onOptionsItemSelected(item) ?: false
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
