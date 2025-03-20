package io.ooru.face.liveness.frontend.constant

import io.ooru.face.liveness.frontend.MainViewModel
import java.util.Objects
import java.util.Optional
import java.util.stream.Stream

enum class SettingType {
    BOOLEAN, INT, DOUBLE, OPTIONS, OTHER
}

enum class Settings(
    val property: String,
    val settingName: String,
    val defaultValue: String,
    val type: SettingType,
    val getter: (MainViewModel) -> Any,
    val setter: (MainViewModel, String) -> Unit,
    val minValue: String? = null,
    val maxValue: String? = null,
    val step: String? = null,
    val options: Array<String>? = null
) {
    SAVE_RESULTS(
        "saveResults",
        "Save Results",
        "true",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.saveResults },
        { viewModel, value -> viewModel.setSaveResults(value.toBoolean()) }
    ),
    TESTING_MODE(
        "testingMode",
        "Testing Mode",
        "false",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.testingMode },
        { viewModel, value -> viewModel.setTestingMode(value.toBoolean()) }
    ),
    DESIRED_FPS(
        "desiredFPS",
        "Desired FPS",
        "20",
        SettingType.INT,
        { viewModel -> viewModel.desiredFPS },
        { viewModel, value -> viewModel.setDesiredFPS(value.toInt()) },
        minValue = "5",
        maxValue = "60",
        step = "5"
    ),
    EXPORT_IMAGES(
        "exportImages",
        "Export Images",
        "false",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.exportImages },
        { viewModel, value -> viewModel.exportImages = value.toBoolean() }
    ),
    GET_DEBUG_IMAGES(
        "getDebugImages",
        "Get Debug Images. Caution: Recommended or testing only. Will require more data speed.",
        "false",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.needsDebugImages },
        { viewModel, value -> viewModel.setNeedsDebugImages(value.toBoolean()) }
    ),
    RANDOMIZE_STAGES_EXECUTION_ORDER(
        "randomizeStagesExecutionOrder",
        "Randomize Stages Execution Order",
        "true",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.randomizeStagesExecutionOrder },
        { viewModel, value -> viewModel.setRandomizeStagesExecutionOrder(value.toBoolean()) }
    ),
    OVERALL_THRESHOLD(
        "overallThreshold",
        "Overall Threshold",
        "0.75",
        SettingType.DOUBLE,
        { viewModel -> viewModel.overallThreshold },
        { viewModel, value -> viewModel.setOverallThreshold(value.toDouble()) },
        minValue = "0",
        maxValue = "1",
        step = "0.01"
    ),
    SHOW_COLOR_INSIDE_OVAL(
        "showColorInsideOval",
        "Show Color inside oval",
        "true",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.showColorInsideOval },
        { viewModel, value -> viewModel.setShowColorInsideOval(value.toBoolean()) }
    ),
    SMILE_ALGORITHM_WAIT_SECONDS(
        "smileAlgorithmWaitSeconds",
        "Smile algorithm wait time (s)",
        "3",
        SettingType.INT,
        { viewModel -> viewModel.smileAlgorithmWaitSeconds },
        { viewModel, value -> viewModel.setSmileAlgorithmWaitSeconds(value.toInt()) },
        minValue = "1",
        maxValue = "60",
        step = "1"
    ),
    STAGE_INITIAL_WAIT_MILLI_SECONDS(
        "stageInitialWaitMilliSeconds",
        "Stage initial wait time (ms)",
        "2000",
        SettingType.INT,
        { viewModel -> viewModel.initalWaitMilliSecondsInStage },
        { viewModel, value -> viewModel.setInitalWaitMilliSecondsInStage(value.toInt()) },
        minValue = "1000",
        maxValue = "10000",
        step = "100"
    ),
    API_CALLS_RETRY_COUNT(
        "apiCallsRetryCount",
        "Number of retries to get best score from API calls",
        "3",
        SettingType.INT,
        { viewModel -> viewModel.apiCallsRetryCount },
        { viewModel, value -> viewModel.setApiCallsRetryCount(value.toInt()) },
        minValue = "1",
        maxValue = "60",
        step = "1"
    ),
    CONCURRENT_API_CALLS(
    "concurrentAPICalls",
    "Concurrent API calls. Disable only if data speed is low. This will have delay in UI if disabled.",
    "true",
        SettingType.BOOLEAN,
    { viewModel -> viewModel.concurrentAPICalls },
    { viewModel, value -> viewModel.setConcurrentAPICalls(value.toBoolean()) }
    ),
    ENABLE_FACE_BLENDS_ANALYSIS(
        "enableFaceBlendAnalysis",
        "Enable face blend analysis. This is to allow disabling of face-blend based analysis (blink eyes, eyes movement and smile behaviour) if needed. Keep it enabled for best result.",
        "true",
        SettingType.BOOLEAN,
        { viewModel -> viewModel.enableFaceBlendAnalysis },
        { viewModel, value -> viewModel.setEnableFaceBlendAnalysis(value.toBoolean()) }
    ),
    ;

    companion object {
        fun getSettingsFor(property: String): Optional<Settings> {
            Objects.requireNonNull(property)
            return Stream.of(*entries.toTypedArray())
                .filter { prop: Settings -> prop.property == property }.findAny()
        }
    }
}