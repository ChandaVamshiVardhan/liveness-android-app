package io.ooru.face.liveness.app.constant

import io.ooru.face.liveness.app.MainViewModel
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
        "30",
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
        "Get Debug Images",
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
    SHOW_WHITE_COLOR_OUTSIDE_OVAL(
    "showWhiteColorOutsideOval",
    "Show White Color outside oval",
    "false",
    SettingType.BOOLEAN,
    { viewModel -> viewModel.showWhiteColorOutsideOval },
    { viewModel, value -> viewModel.setShowWhiteColorOutsideOval(value.toBoolean()) }
    ),
    SMILE_ALGORITHM_WAIT_SECONDS(
        "smileAlgorithmWaitSeconds",
        "Smile algorithm wait time (s)",
        "5",
        SettingType.INT,
        { viewModel -> viewModel.smileAlgorithmWaitSeconds },
        { viewModel, value -> viewModel.setSmileAlgorithmWaitSeconds(value.toInt()) },
        minValue = "1",
        maxValue = "60",
        step = "1"
    );

    companion object {
        fun getSettingsFor(property: String): Optional<Settings> {
            Objects.requireNonNull(property)
            return Stream.of(*entries.toTypedArray())
                .filter { prop: Settings -> prop.property == property }.findAny()
        }
    }
}