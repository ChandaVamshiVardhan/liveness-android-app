package io.ooru.face.liveness.app

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.ooru.face.liveness.app.SettingsActivity.SettingsAdapter.SettingsViewHolder
import io.ooru.face.liveness.app.constant.Settings
import io.ooru.face.liveness.app.constant.Settings.Companion.getSettingsFor
import io.ooru.face.liveness.app.db.SettingsDBHelper
import io.ooru.face.liveness.app.db.entity.Setting

class SettingsActivity : AppCompatActivity() {
    private var dbHelper: SettingsDBHelper? = null
    private var recyclerView: RecyclerView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        title = "Settings"

        dbHelper = SettingsDBHelper(this)

        recyclerView = findViewById(R.id.settingsRecyclerView)
        recyclerView?.setLayoutManager(LinearLayoutManager(this))

        if (supportActionBar != null) {
            supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        }

        loadSettings()
    }

    private fun loadSettings() {
        val settings = dbHelper!!.allSettings
        settings.sortedWith(SettingsOrderComparator())
        val adapter = SettingsAdapter(settings)
        recyclerView!!.adapter = adapter
    }

    internal inner class SettingsAdapter(private val settings: List<Setting>) :
        RecyclerView.Adapter<SettingsViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SettingsViewHolder {
            val view = layoutInflater.inflate(R.layout.item_settings, parent, false)
            return SettingsViewHolder(view)
        }

        override fun onBindViewHolder(holder: SettingsViewHolder, position: Int) {
            val setting = settings[position]
            holder.bind(setting)
        }

        override fun getItemCount(): Int {
            return settings.size
        }

        internal inner class SettingsViewHolder(itemView: View) :
            RecyclerView.ViewHolder(itemView) {
            private val keyTextView: TextView =
                itemView.findViewById(R.id.keyTextView)
            private val valueSwitch: Switch =
                itemView.findViewById(R.id.valueSwitch)

            fun bind(setting: Setting) {
                keyTextView.text =
                    getSettingsFor(setting.property).map { obj: Settings -> obj.settingName }
                        .orElse(setting.property)
                valueSwitch.isChecked = setting.value.toBoolean()

                valueSwitch.setOnCheckedChangeListener { buttonView, isChecked ->
                    dbHelper!!.saveSetting(
                        setting.property,
                        isChecked.toString()
                    )
                }
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish() // Close the activity and return to the previous one
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
