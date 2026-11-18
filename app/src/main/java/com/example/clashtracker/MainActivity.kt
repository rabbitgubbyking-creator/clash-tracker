package com.example.clashtracker

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.media.projection.MediaProjectionManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var recordingButton: Button
    private lateinit var openRecordingButton: Button

    private val recordingPrefs by lazy {
        getSharedPreferences("recording_state", MODE_PRIVATE)
    }

    private val screenCaptureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val captureData = result.data
            if (result.resultCode == Activity.RESULT_OK && captureData != null) {
                val serviceIntent = Intent(this, ScreenRecordService::class.java).apply {
                    action = ScreenRecordService.ACTION_START
                    putExtra(ScreenRecordService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenRecordService.EXTRA_RESULT_DATA, captureData)
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                    statusText.text = "Recording is starting. Android will show a recording notification."
                } catch (error: Exception) {
                    statusText.text = "Could not start recording: " + (error.localizedMessage ?: "unknown error")
                    recordingPrefs.edit().putBoolean("active", false).apply()
                    refreshRecordingControls()
                }
            } else {
                statusText.text = "Screen recording was cancelled. Nothing was recorded."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        recordingButton = findViewById(R.id.recordingButton)
        openRecordingButton = findViewById(R.id.openRecordingButton)

        findViewById<Button>(R.id.startButton).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val permissionIntent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + packageName)
                )
                startActivity(permissionIntent)
                statusText.text = "Allow Clash Tracker to display over other apps, then tap Start."
                return@setOnClickListener
            }

            val serviceIntent = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            statusText.text = "Floating menu started."
        }

        findViewById<Button>(R.id.stopButton).setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            statusText.text = "Floating menu stopped."
        }

        recordingButton.setOnClickListener {
            if (recordingPrefs.getBoolean("active", false)) {
                val stopIntent = Intent(this, ScreenRecordService::class.java).apply {
                    action = ScreenRecordService.ACTION_STOP
                }
                startService(stopIntent)
                statusText.text = "Stopping recording and saving the video…"
                recordingButton.isEnabled = false
            } else {
                val manager = getSystemService(MediaProjectionManager::class.java)
                screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
            }
        }

        openRecordingButton.setOnClickListener {
            val savedUri = recordingPrefs.getString("last_uri", null)
            if (savedUri.isNullOrBlank()) {
                statusText.text = "No saved recording yet."
                return@setOnClickListener
            }
            try {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(savedUri), "video/mp4")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(viewIntent)
            } catch (_: ActivityNotFoundException) {
                statusText.text = "No video player is available on this phone."
            } catch (error: Exception) {
                statusText.text = "Could not open the recording: " + (error.localizedMessage ?: "unknown error")
            }
        }

        refreshRecordingControls()
    }

    override fun onResume() {
        super.onResume()
        refreshRecordingControls()
    }

    private fun refreshRecordingControls() {
        if (!::recordingButton.isInitialized) return
        val active = recordingPrefs.getBoolean("active", false)
        val lastUri = recordingPrefs.getString("last_uri", null)
        recordingButton.text = if (active) "STOP RECORDING" else "RECORD MATCH"
        recordingButton.isEnabled = true
        openRecordingButton.isEnabled = !lastUri.isNullOrBlank()

        if (active) {
            statusText.text = "Recording this screen. Stop it here or from the recording notification."
        } else if (!lastUri.isNullOrBlank()) {
            statusText.text = "Ready. Your latest match recording is saved."
        } else if (Settings.canDrawOverlays(this)) {
            statusText.text = "Ready. Record a match to save it for replay analysis."
        }
    }
}
