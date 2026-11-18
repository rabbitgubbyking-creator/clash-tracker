package com.example.clashtracker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale

class OverlayService : Service() {
    companion object {
        private const val CHANNEL_ID = "clash_tracker_manual"
        private const val NOTIFICATION_ID = 2041
    }

    private lateinit var windowManager: WindowManager
    private lateinit var root: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var elixirValue: TextView
    private lateinit var elixirBar: ProgressBar
    private val handler = Handler(Looper.getMainLooper())
    private val tracker = ElixirTracker()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CardDatabase.load(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        tracker.startMatch()
        createOverlay()
        handler.post(updateLoop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    private fun createOverlay() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(7))
            background = rounded(Color.argb(217, 18, 20, 27), dp(11))
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        elixirValue = TextView(this).apply {
            text = "ELIXIR  5.0"
            textSize = 12f
            setTextColor(Color.rgb(224, 170, 255))
            setTypeface(null, Typeface.BOLD)
        }
        top.addView(elixirValue, LinearLayout.LayoutParams(0, dp(22), 1f))
        val close = TextView(this).apply {
            text = "×"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            isClickable = true
            setPadding(dp(5), 0, dp(3), 0)
            setOnClickListener { stopSelf() }
        }
        top.addView(close, LinearLayout.LayoutParams(dp(24), dp(24)))
        root.addView(top)

        elixirBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 50
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(190, 112, 235))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.argb(110, 255, 255, 255))
        }
        root.addView(elixirBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(5)
        ).apply { bottomMargin = dp(7) })

        val cardsTitle = TextView(this).apply {
            text = "OPPONENT HAND"
            textSize = 8f
            letterSpacing = 0.08f
            setTextColor(Color.argb(205, 240, 240, 245))
            setPadding(dp(1), 0, 0, dp(4))
        }
        root.addView(cardsTitle)

        val cards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        repeat(4) { index ->
            val slot = TextView(this).apply {
                text = "?"
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded(Color.argb(150, 74, 77, 91), dp(6))
                contentDescription = "Opponent card slot ${index + 1}, not detected yet"
            }
            cards.addView(slot, LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                if (index > 0) leftMargin = dp(4)
            })
        }
        root.addView(cards)

        params = WindowManager.LayoutParams(
            dp(224),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8)
            y = dp(105)
        }

        root.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var downX = 0f
            private var downY = 0f
            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        downX = event.rawX
                        downY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = (startX - (event.rawX - downX).toInt()).coerceAtLeast(0)
                        params.y = (startY + (event.rawY - downY).toInt()).coerceAtLeast(0)
                        windowManager.updateViewLayout(root, params)
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
                }
                return false
            }
        })

        windowManager.addView(root, params)
    }

    private val updateLoop = object : Runnable {
        override fun run() {
            if (!::root.isInitialized) return
            val value = tracker.currentEstimate()
            elixirValue.text = "ELIXIR  " + String.format(Locale.US, "%.1f", value)
            elixirBar.progress = (value * 10).toInt().coerceIn(0, 100)
            handler.postDelayed(this, 500L)
        }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Clash Tracker overlay", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Clash Tracker")
                .setContentText("Compact opponent tracker is active")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Clash Tracker")
                .setContentText("Compact opponent tracker is active")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        }

    override fun onDestroy() {
        handler.removeCallbacks(updateLoop)
        if (::root.isInitialized) windowManager.removeView(root)
        super.onDestroy()
    }
}
