package io.ooru.face.liveness.app.constant

import io.ooru.face.liveness.app.MainViewModel
import java.util.Objects
import java.util.Optional
import java.util.stream.Stream

enum class Settings(
    val property: String,
    val settingName: String,
    val defaultValue: String,
    val getter: (MainViewModel) -> Any,
    val setter: (MainViewModel, String) -> Unit
) {

    SAVE_RESULTS(
        "saveResults",
        "Save Results",
        "true",
        { viewModel -> viewModel.saveResults },
        { viewModel, value -> viewModel.setSaveResults(value.toBoolean()) }
    ),
    DESIRED_FPS(
        "desiredFPS",
        "Desired FPS",
        "30",
        { viewModel -> viewModel.desiredFPS },
        { viewModel, value -> viewModel.setDesiredFPS(value.toInt()) }
    ),
    EXPORT_IMAGES(
        "exportImages",
        "Export Images",
        "false",
        { viewModel -> viewModel.exportImages },
        { viewModel, value -> viewModel.exportImages = value.toBoolean() }
    ),
    RANDOMIZE_STAGES_EXECUTION_ORDER(
        "randomizeStagesExecutionOrder",
        "Randomize Stages Execution Order",
        "true",
        { viewModel -> viewModel.randomizeStagesExecutionOrder },
        { viewModel, value -> viewModel.setRandomizeStagesExecutionOrder(value.toBoolean()) }
    );

    companion object {
        fun getSettingsFor(property: String): Optional<Settings> {
            Objects.requireNonNull(property)
            return Stream.of(*entries.toTypedArray())
                .filter { prop: Settings -> prop.property == property }.findAny()
        }
    }
}