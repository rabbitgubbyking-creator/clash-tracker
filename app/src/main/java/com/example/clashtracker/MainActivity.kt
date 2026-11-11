package com.example.clashtracker

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var sizeValue: TextView

    private val prefs by lazy {
        getSharedPreferences("overlay_settings", MODE_PRIVATE)
    }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val serviceIntent = Intent(this, OverlayService::class.java).apply {
                    putExtra(OverlayService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(OverlayService.EXTRA_RESULT_DATA, result.data)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
                statusText.text = "Overlay running — switch to Clash Royale"
            } else {
                statusText.text = "Screen capture permission denied"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        sizeValue = findViewById(R.id.sizeValue)
        val startButton = findViewById<Button>(R.id.startButton)
        val sizeSeekBar = findViewById<SeekBar>(R.id.sizeSeekBar)
        val transparentSwitch = findViewById<SwitchCompat>(R.id.transparentSwitch)

        val savedSize = prefs.getInt("overlay_size", 100).coerceIn(70, 140)
        sizeSeekBar.progress = savedSize - 70
        updateSizeLabel(savedSize)
        transparentSwitch.isChecked = prefs.getBoolean("transparent_background", true)

        sizeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val size = progress + 70
                updateSizeLabel(size)
                prefs.edit().putInt("overlay_size", size).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        transparentSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("transparent_background", checked).apply()
        }

        startButton.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                statusText.text = "Grant the overlay permission, then tap the button again"
                return@setOnClickListener
            }

            if (!ForegroundAppChecker.hasUsageAccess(this)) {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                statusText.text =
                    "Find \"Clash Tracker\" in the list and enable usage access, " +
                    "then come back and tap the button again. This is what lets " +
                    "the app tell when Clash Royale is actually open."
                return@setOnClickListener
            }

            requestScreenCapture()
        }
    }

    private fun updateSizeLabel(size: Int) {
        sizeValue.text = "Overlay size: $size%"
    }

    private fun requestScreenCapture() {
        val projectionManager =
            getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }
}
