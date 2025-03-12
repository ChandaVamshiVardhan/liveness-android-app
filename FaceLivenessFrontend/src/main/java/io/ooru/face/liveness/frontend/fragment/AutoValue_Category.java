package io.ooru.face.liveness.frontend.fragment;

import com.google.mediapipe.tasks.components.containers.Category;

final class AutoValue_Category extends Category {
    private final float score;
    private final int index;
    private final String categoryName;
    private final String displayName;

    AutoValue_Category(float score, int index, String categoryName, String displayName) {
        this.score = score;
        this.index = index;
        if (categoryName == null) {
            throw new NullPointerException("Null categoryName");
        } else {
            this.categoryName = categoryName;
            if (displayName == null) {
                throw new NullPointerException("Null displayName");
            } else {
                this.displayName = displayName;
            }
        }
    }

    public float score() {
        return this.score;
    }

    public int index() {
        return this.index;
    }

    public String categoryName() {
        return this.categoryName;
    }

    public String displayName() {
        return this.displayName;
    }
}