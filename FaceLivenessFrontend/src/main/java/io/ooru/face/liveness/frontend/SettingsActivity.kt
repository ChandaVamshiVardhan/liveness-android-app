package io.ooru.face.liveness.frontend

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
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
        
        Log.d("FaceLivenessSettings", "═══════════════════════════════════════")
        Log.d("FaceLivenessSettings", "🔧 FACE LIVENESS SETTINGS ACTIVITY STARTED")
        Log.d("FaceLivenessSettings", "═══════════════════════════════════════")
        
        try {
            setContentView(R.layout.activity_face_liveness_settings)
            Log.d("FaceLivenessSettings", "✅ Layout set successfully")
        } catch (e: Exception) {
            Log.e("FaceLivenessSettings", "❌ Failed to set content view", e)
            finish()
            return
        }

        title = "Face Liveness Settings"
        Log.d("FaceLivenessSettings", "Activity title set to: Face Liveness Settings")

        try {
            dbHelper = SettingsDBHelper(this)
            Log.d("FaceLivenessSettings", "✅ SettingsDBHelper initialized successfully")
        } catch (e: Exception) {
            Log.e("FaceLivenessSettings", "❌ Failed to initialize SettingsDBHelper", e)
            finish()
            return
        }

        try {
            recyclerView = findViewById(R.id.settingsRecyclerView)
            if (recyclerView == null) {
                Log.e("FaceLivenessSettings", "❌ RecyclerView not found in layout! ID: R.id.settingsRecyclerView")
                // Try to find all views in the layout for debugging
                val rootView = findViewById<View>(android.R.id.content)
                Log.e("FaceLivenessSettings", "Root view: $rootView")
                finish()
                return
            }
            recyclerView?.layoutManager = LinearLayoutManager(this)
            Log.d("FaceLivenessSettings", "✅ RecyclerView configured successfully")
        } catch (e: Exception) {
            Log.e("FaceLivenessSettings", "❌ Failed to initialize RecyclerView", e)
            finish()
            return
        }

        if (supportActionBar != null) {
            supportActionBar!!.setDisplayHomeAsUpEnabled(true)
            Log.d("FaceLivenessSettings", "✅ Back button enabled in action bar")
        } else {
            Log.w("FaceLivenessSettings", "⚠️ supportActionBar is null - this might indicate a theme issue")
        }

        loadSettings()
        Log.d("FaceLivenessSettings", "Settings loading completed")
    }

    private fun loadSettings() {
        Log.d("FaceLivenessSettings", "🔄 Starting to load settings...")
        
        val dbHelperInstance = dbHelper
        val recyclerViewInstance = recyclerView
        
        if (dbHelperInstance == null) {
            Log.e("FaceLivenessSettings", "❌ dbHelper is null! Creating fallback settings")
            createFallbackSettings()
            return
        }
        
        if (recyclerViewInstance == null) {
            Log.e("FaceLivenessSettings", "❌ recyclerView is null! Cannot display settings")
            finish()
            return
        }
        
        Log.d("FaceLivenessSettings", "✅ Both dbHelper and recyclerView are initialized")
        
        try {
            Log.d("FaceLivenessSettings", "📊 Retrieving settings from database...")
            val settings = dbHelperInstance.allSettings
            Log.d("FaceLivenessSettings", "✅ Retrieved ${settings.size} settings from database:")
            
            if (settings.isEmpty()) {
                Log.w("FaceLivenessSettings", "⚠️ No settings found in database! Creating fallback settings")
                createFallbackSettings()
                return
            }
            
            settings.forEach { setting ->
                Log.d("FaceLivenessSettings", "  📝 ${setting.property}: ${setting.value}")
            }
            
            Log.d("FaceLivenessSettings", "🔧 Sorting settings...")
            val sortedSettings = settings.sortedWith(SettingsOrderComparator())
            Log.d("FaceLivenessSettings", "✅ Settings sorted successfully")
            
            Log.d("FaceLivenessSettings", "🎨 Creating adapter with ${sortedSettings.size} settings...")
            val adapter = SettingsAdapter(sortedSettings)
            
            Log.d("FaceLivenessSettings", "🔗 Setting adapter to RecyclerView...")
            recyclerViewInstance.adapter = adapter
            Log.d("FaceLivenessSettings", "✅ Adapter set successfully! Settings page should now be functional")
            
        } catch (e: Exception) {
            Log.e("FaceLivenessSettings", "❌ Critical error loading settings", e)
            e.printStackTrace()
            
            // Try fallback settings instead of closing
            Log.d("FaceLivenessSettings", "🔄 Attempting fallback settings...")
            createFallbackSettings()
        }
    }
    
    private fun createFallbackSettings() {
        Log.d("FaceLivenessSettings", "🆘 Creating fallback settings for user")
        
        val recyclerViewInstance = recyclerView
        if (recyclerViewInstance == null) {
            Log.e("FaceLivenessSettings", "❌ Cannot create fallback - recyclerView is null")
            // Show error message and close
            runOnUiThread {
                android.widget.Toast.makeText(
                    this, 
                    "Settings interface failed to initialize. Please restart the app.", 
                    android.widget.Toast.LENGTH_LONG
                ).show()
                finish()
            }
            return
        }
        
        try {
            // Create minimal fallback settings from the Settings enum
            val fallbackSettings = mutableListOf<Setting>()
            
            // Add a few essential settings manually
            fallbackSettings.add(Setting("desiredFPS", "10"))
            fallbackSettings.add(Setting("saveResults", "true"))
            fallbackSettings.add(Setting("testingMode", "false"))
            fallbackSettings.add(Setting("overallThreshold", "0.75"))
            fallbackSettings.add(Setting("exportImages", "false"))
            
            Log.d("FaceLivenessSettings", "✅ Created ${fallbackSettings.size} fallback settings")
            
            val adapter = SettingsAdapter(fallbackSettings)
            recyclerViewInstance.adapter = adapter
            
            Log.d("FaceLivenessSettings", "✅ Fallback settings loaded successfully")
            
            // Show warning to user
            runOnUiThread {
                android.widget.Toast.makeText(
                    this, 
                    "Settings loaded in fallback mode. Some settings may not persist.", 
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            
        } catch (e: Exception) {
            Log.e("FaceLivenessSettings", "❌ Even fallback settings failed", e)
            runOnUiThread {
                android.widget.Toast.makeText(
                    this, 
                    "Settings system failed completely. Please restart the app.", 
                    android.widget.Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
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
                            dbHelper?.saveSetting(setting.property, isChecked.toString())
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
                            dbHelper?.saveSetting(setting.property, newValue.toString())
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
                            dbHelper?.saveSetting(setting.property, newValue.toString())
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
                                dbHelper?.saveSetting(setting.property, options[position])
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
                                dbHelper?.saveSetting(setting.property, s.toString())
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
