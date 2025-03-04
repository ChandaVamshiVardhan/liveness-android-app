package io.ooru.face.liveness.app

import io.ooru.face.liveness.app.constant.Settings
import io.ooru.face.liveness.app.db.entity.Setting

class SettingsOrderComparator : Comparator<Setting> {
    override fun compare(o1: Setting, o2: Setting): Int {
        val ordinal1: Int = Settings.getSettingsFor(o1.property).map(Settings::ordinal)
            .orElse(Settings.values().size + 1)
        val ordinal2: Int = Settings.getSettingsFor(o2.property).map(Settings::ordinal)
            .orElse(Settings.values().size + 2)
        return Integer.compare(ordinal1, ordinal2)
    }
}
