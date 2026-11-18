package com.example.clashtracker

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScreenRecordService : Service() {
    companion object {
        const val ACTION_START = "com.example.clashtracker.action.START_RECORDING"
        const val ACTION_STOP = "com.example.clashtracker.action.STOP_RECORDING"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"

        private const val CHANNEL_ID = "clash_tracker_recording"
        private const val NOTIFICATION_ID = 2042
        private const val PREFS_NAME = "recording_state"
    }

    private var mediaProjection: MediaProjection? = null
    private var mediaRecorder: MediaRecorder? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var outputUri: Uri? = null
    private var outputDescriptor: android.os.ParcelFileDescriptor? = null
    private var legacyOutputStream: FileOutputStream? = null
    private var legacyOutputFile: File? = null
    private var isStopping = false
    private var startedAtMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecording()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForeground(NOTIFICATION_ID, buildNotification())
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = getResultData(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    failStart()
                    return START_NOT_STICKY
                }
                startRecording(resultCode, resultData)
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun getResultData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    private fun startRecording(resultCode: Int, resultData: Intent) {
        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Android did not grant screen capture access.")

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)

            val originalWidth = metrics.widthPixels.coerceAtLeast(2)
            val originalHeight = metrics.heightPixels.coerceAtLeast(2)
            val maxDimension = maxOf(originalWidth, originalHeight)
            val scale = if (maxDimension > 1920) 1920f / maxDimension.toFloat() else 1f
            val width = ((originalWidth * scale).toInt() / 2 * 2).coerceAtLeast(2)
            val height = ((originalHeight * scale).toInt() / 2 * 2).coerceAtLeast(2)

            createOutput()
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder = recorder

            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(width, height)
            recorder.setVideoFrameRate(30)
            recorder.setVideoEncodingBitRate(
                (width.toLong() * height.toLong() * 4L).coerceIn(3_000_000L, 9_000_000L).toInt()
            )

            val fd = outputDescriptor?.fileDescriptor ?: legacyOutputStream?.fd
                ?: throw IllegalStateException("Could not create the video file.")
            recorder.setOutputFile(fd)
            recorder.prepare()

            val projection = mediaProjection ?: throw IllegalStateException("Screen capture stopped.")
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopRecording()
                    stopSelf()
                }
            }, Handler(Looper.getMainLooper()))

            virtualDisplay = projection.createVirtualDisplay(
                "ClashTrackerScreenRecording",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                Handler(Looper.getMainLooper())
            ) ?: throw IllegalStateException("Could not create the recording display.")

            recorder.start()
            startedAtMs = System.currentTimeMillis()
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean("active", true)
                .remove("last_error")
                .apply()
        } catch (error: Exception) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean("active", false)
                .putString("last_error", error.localizedMessage ?: "Recording could not start.")
                .apply()
            releaseRecordingResources(deleteIncomplete = true)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createOutput() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "ClashTracker_$stamp.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Clash Tracker")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            outputUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create a video in Movies/Clash Tracker.")
            outputDescriptor = contentResolver.openFileDescriptor(outputUri!!, "w")
                ?: throw IllegalStateException("Could not open the new video file.")
        } else {
            val folder = getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: throw IllegalStateException("External storage is not available.")
            if (!folder.exists() && !folder.mkdirs()) {
                throw IllegalStateException("Could not create the recordings folder.")
            }
            legacyOutputFile = File(folder, fileName)
            legacyOutputStream = FileOutputStream(legacyOutputFile)
            outputUri = Uri.fromFile(legacyOutputFile)
        }
    }

    private fun stopRecording() {
        if (isStopping) return
        isStopping = true

        var saved = false
        try {
            val recorder = mediaRecorder
            if (recorder != null && startedAtMs > 0L) {
                try {
                    recorder.stop()
                    saved = true
                } catch (_: RuntimeException) {
                    saved = false
                }
            }
        } finally {
            val finishedUri = outputUri
            val finishedFile = legacyOutputFile
            releaseRecordingResources(deleteIncomplete = !saved)
            val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean("active", false)
            if (saved && finishedUri != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    contentResolver.update(finishedUri, values, null, null)
                } else {
                    finishedFile?.let { file ->
                        android.media.MediaScannerConnection.scanFile(
                            this,
                            arrayOf(file.absolutePath),
                            arrayOf("video/mp4"),
                            null
                        )
                    }
                }
                prefs.putString("last_uri", finishedUri.toString())
                    .remove("last_error")
            } else {
                prefs.putString("last_error", "The recording was too short or could not be saved. Try again.")
            }
            prefs.apply()
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun releaseRecordingResources(deleteIncomplete: Boolean) {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null

        try {
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null

        try {
            outputDescriptor?.close()
        } catch (_: Exception) {
        }
        outputDescriptor = null

        try {
            legacyOutputStream?.close()
        } catch (_: Exception) {
        }
        legacyOutputStream = null

        if (deleteIncomplete) {
            try {
                outputUri?.let { contentResolver.delete(it, null, null) }
            } catch (_: Exception) {
            }
        }
        outputUri = null
        legacyOutputFile = null
        startedAtMs = 0L
    }

    private fun failStart() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putBoolean("active", false)
            .putString("last_error", "Android did not approve screen recording.")
            .apply()
        releaseRecordingResources(deleteIncomplete = true)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Match recording",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while Clash Tracker is recording the screen."
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, ScreenRecordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2043,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2044,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Clash Tracker is recording")
            .setContentText("Your screen is being recorded. Tap Stop when the match ends.")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop recording", stopPendingIntent)
            .build()
    }

    override fun onDestroy() {
        if (!isStopping && (mediaRecorder != null || mediaProjection != null)) {
            stopRecording()
        }
        super.onDestroy()
    }
}
