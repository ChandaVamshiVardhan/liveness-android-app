package io.ooru.face.liveness.frontend

import io.ooru.face.liveness.frontend.constant.Settings
import io.ooru.face.liveness.frontend.db.entity.Setting

class SettingsOrderComparator : Comparator<Setting> {
    override fun compare(o1: Setting, o2: Setting): Int {
        val ordinal1: Int = Settings.getSettingsFor(o1.property).map(Settings::ordinal)
            .orElse(Settings.entries.size + 1)
        val ordinal2: Int = Settings.getSettingsFor(o2.property).map(Settings::ordinal)
            .orElse(Settings.entries.size + 2)
        return ordinal1.compareTo(ordinal2)
    }
}
