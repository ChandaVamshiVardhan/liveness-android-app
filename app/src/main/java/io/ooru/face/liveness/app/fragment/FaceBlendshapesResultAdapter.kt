/*
 * Copyright 2023 The TensorFlow Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *             http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.ooru.face.liveness.app.fragment

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import io.ooru.face.liveness.app.R
import io.ooru.face.liveness.app.databinding.FaceBlendshapesResultBinding
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult

class FaceBlendshapesResultAdapter :
    RecyclerView.Adapter<FaceBlendshapesResultAdapter.ViewHolder>() {
    companion object {
        private const val NO_VALUE = "--"
        private const val BLINK_THRESHOLD = 0.5
    }

    private var categories: MutableList<Category?> = MutableList(52) { null }
    private var smileProbability: Float = 0.0f
    private var blinkCount: Int = 0
    private var previousBlinkState: Boolean = false

    fun updateResults(faceLandmarkerResult: FaceLandmarkerResult? = null) {
//        categories = MutableList(52) { null }
        categories = MutableList(2) { null }
        if (faceLandmarkerResult != null && faceLandmarkerResult.faceBlendshapes().isPresent) {
            val faceBlendshapes = faceLandmarkerResult.faceBlendshapes().get()
//            val sortedCategories = faceBlendshapes[0].sortedByDescending { it.score() }
//            val min = kotlin.math.min(sortedCategories.size, categories.size)
//            for (i in 0 until min) {
//                categories[i] = sortedCategories[i]
//            }
            calculateSmileProbability(faceBlendshapes[0])
            detectBlinks(faceBlendshapes[0])
            categories[0] = AutoValue_Category(smileProbability, 0 ,"Smile Probability","Smile Probability")
            categories[1] = AutoValue_Category(blinkCount.toFloat(), 0 ,"Blink Count","Blink Count")
        }
    }

    private fun calculateSmileProbability(faceBlendshapes: List<Category>) {
        val mouthSmileLeft = faceBlendshapes[44].score()
        val mouthSmileRight = faceBlendshapes[45].score()
        smileProbability = (mouthSmileLeft + mouthSmileRight) / 2.0f
    }

    private fun detectBlinks(faceBlendshapes: List<Category>) {
        val eyeBlinkLeft = faceBlendshapes[9].score()
        val eyeBlinkRight = faceBlendshapes[10].score()
        val currentBlinkState = (eyeBlinkLeft > BLINK_THRESHOLD) || (eyeBlinkRight > BLINK_THRESHOLD)

        if (currentBlinkState && !previousBlinkState) {
            blinkCount++
        }

        previousBlinkState = currentBlinkState
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val binding = FaceBlendshapesResultBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        categories[position].let { category ->
            holder.bind(category?.categoryName(), category?.score())
        }
    }

    override fun getItemCount(): Int = categories.size

    inner class ViewHolder(private val binding: FaceBlendshapesResultBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(label: String?, score: Float?) {
            with(binding) {
                tvLabel.text = label ?: NO_VALUE
                tvScore.text = if (score != null) String.format(
                    "%.2f",
                    score
                ) else NO_VALUE
                tvScore.highlightColor = if (score != null && score > 0.5) {
                    tvScore.context.getColor(R.color.mp_color_primary)
                } else {
                    tvScore.context.getColor(R.color.mp_color_error)
                }
            }
        }
    }


}
