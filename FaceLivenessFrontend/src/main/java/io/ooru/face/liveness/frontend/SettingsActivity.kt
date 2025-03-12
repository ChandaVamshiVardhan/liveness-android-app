package io.ooru.face.liveness.frontend

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.NumberPicker
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.ooru.face.liveliness.frontend.R
import io.ooru.face.liveness.frontend.SettingsActivity.SettingsAdapter.SettingsViewHolder
import io.ooru.face.liveness.frontend.constant.SettingType
import io.ooru.face.liveness.frontend.constant.Settings.Companion.getSettingsFor
import io.ooru.face.liveness.frontend.db.SettingsDBHelper
import io.ooru.face.liveness.frontend.db.entity.Setting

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

        internal inner class SettingsViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val keyTextView: TextView = itemView.findViewById(R.id.keyTextView)
            private val valueSwitch: Switch = itemView.findViewById(R.id.valueSwitch)
            private val valueNumberPicker: NumberPicker = itemView.findViewById(R.id.valueNumberPicker)
            private val valueEditText: EditText = itemView.findViewById(R.id.valueEditText)
            private val valueSpinner: Spinner = itemView.findViewById(R.id.valueSpinner)

            fun bind(setting: Setting) {
                val settingEnum = getSettingsFor(setting.property).orElse(null)
                keyTextView.text = settingEnum?.settingName ?: setting.property

                when (settingEnum?.type) {
                    SettingType.BOOLEAN -> {
                        valueSwitch.visibility = View.VISIBLE
                        valueNumberPicker.visibility = View.GONE
                        valueEditText.visibility = View.GONE
                        valueSpinner.visibility = View.GONE
                        valueSwitch.isChecked = setting.value.toBoolean()
                        valueSwitch.setOnCheckedChangeListener { _, isChecked ->
                            dbHelper!!.saveSetting(setting.property, isChecked.toString())
                        }
                    }
                    SettingType.INT -> {
                        valueSwitch.visibility = View.GONE
                        valueNumberPicker.visibility = View.VISIBLE
                        valueEditText.visibility = View.GONE
                        valueSpinner.visibility = View.GONE

                        val minValue = settingEnum.minValue?.toInt() ?: 0
                        val maxValue = settingEnum.maxValue?.toInt() ?: 100
                        val step = settingEnum.step?.toInt() ?: 1

                        val displayedValues = (minValue..maxValue step step).map { it.toString() }.toTypedArray()
                        valueNumberPicker.minValue = 0
                        valueNumberPicker.maxValue = displayedValues.size - 1
                        valueNumberPicker.displayedValues = displayedValues

                        val currentValue = setting.value.toInt()
                        val currentIndex = (currentValue - minValue) / step
                        valueNumberPicker.value = currentIndex

                        valueNumberPicker.setOnValueChangedListener { _, _, newVal ->
                            val newValue = minValue + (newVal * step)
                            dbHelper!!.saveSetting(setting.property, newValue.toString())
                        }
                    }
                    SettingType.DOUBLE -> {
                        valueSwitch.visibility = View.GONE
                        valueNumberPicker.visibility = View.VISIBLE
                        valueEditText.visibility = View.GONE
                        valueSpinner.visibility = View.GONE

                        val minValue = settingEnum.minValue?.toDouble() ?: 0.0
                        val maxValue = settingEnum.maxValue?.toDouble() ?: 100.0
                        val step = settingEnum.step?.toDouble() ?: 1.0

                        val displayedValues = generateSequence(minValue) { it + step }
                            .takeWhile { it <= maxValue }
                            .map { String.format("%.2f", it) }
                            .toList()
                            .toTypedArray()

                        valueNumberPicker.minValue = 0
                        valueNumberPicker.maxValue = displayedValues.size - 1
                        valueNumberPicker.displayedValues = displayedValues

                        val currentValue = setting.value.toDouble()
                        val currentIndex = ((currentValue - minValue) / step).toInt()
                        valueNumberPicker.value = currentIndex

                        valueNumberPicker.setOnValueChangedListener { _, _, newVal ->
                            val newValue = minValue + (newVal * step)
                            dbHelper!!.saveSetting(setting.property, newValue.toString())
                        }
                    }
                    SettingType.OPTIONS -> {
                        valueSwitch.visibility = View.GONE
                        valueNumberPicker.visibility = View.GONE
                        valueEditText.visibility = View.GONE
                        valueSpinner.visibility = View.VISIBLE
                        val options = settingEnum.options ?: arrayOf()
                        val adapter = ArrayAdapter(itemView.context, android.R.layout.simple_spinner_item, options)
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        valueSpinner.adapter = adapter
                        valueSpinner.setSelection(options.indexOf(setting.value))
                        valueSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                            override fun onItemSelected(parent: AdapterView<*>, view: View, position: Int, id: Long) {
                                dbHelper!!.saveSetting(setting.property, options[position])
                            }
                            override fun onNothingSelected(parent: AdapterView<*>) {}
                        }
                    }
                    SettingType.OTHER -> {
                        valueSwitch.visibility = View.GONE
                        valueNumberPicker.visibility = View.GONE
                        valueEditText.visibility = View.VISIBLE
                        valueSpinner.visibility = View.GONE
                        valueEditText.setText(setting.value)
                        valueEditText.addTextChangedListener(object : TextWatcher {
                            override fun afterTextChanged(s: Editable) {
                                dbHelper!!.saveSetting(setting.property, s.toString())
                            }
                            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
                            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
                        })
                    }
                    else -> {
                        valueSwitch.visibility = View.GONE
                        valueNumberPicker.visibility = View.GONE
                        valueEditText.visibility = View.GONE
                        valueSpinner.visibility = View.GONE
                    }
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
