package com.example.clashtracker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

class OverlayService : Service() {
    companion object {
        private const val CHANNEL_ID = "clash_tracker_manual"
        private const val NOTIFICATION_ID = 2041
    }

    private lateinit var windowManager: WindowManager
    private lateinit var overlayRoot: LinearLayout
    private lateinit var panelBody: LinearLayout
    private lateinit var overlayParams: WindowManager.LayoutParams
    private lateinit var elixirLabel: TextView
    private lateinit var compactElixirLabel: TextView
    private lateinit var cycleLabel: TextView
    private lateinit var returnedCardLabel: TextView
    private lateinit var deckLabel: TextView
    private lateinit var statusLabel: TextView
    private lateinit var cardRows: LinearLayout
    private lateinit var startPauseButton: Button
    private lateinit var doubleButton: Button

    private val handler = Handler(Looper.getMainLooper())
    private val elixirTracker = ElixirTracker()
    private val cycleTracker = CycleTracker()
    private val paidCosts = mutableListOf<Int?>()
    private val previousCardCosts = mutableListOf<Int>()
    private var collapsed = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CardDatabase.load(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        createOverlay()
        startUiLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    private fun createOverlay() {
        overlayRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(10))
            background = rounded(Color.argb(242, 20, 24, 32), dp(16))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "CLASH TRACKER"
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(2), dp(7), dp(5), dp(7))
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(38), 1f))

        compactElixirLabel = TextView(this).apply {
            text = "5.0"
            setTextColor(Color.rgb(255, 190, 95))
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(3), 0, dp(6), 0)
        }
        header.addView(compactElixirLabel)

        val collapseButton = smallButton("−")
        header.addView(collapseButton, LinearLayout.LayoutParams(dp(34), dp(34)))
        collapseButton.setOnClickListener { setCollapsed(!collapsed, collapseButton) }

        val closeButton = smallButton("×")
        header.addView(closeButton, LinearLayout.LayoutParams(dp(34), dp(34)))
        closeButton.setOnClickListener { stopSelf() }

        title.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = overlayParams.x
                        startY = overlayParams.y
                        touchX = event.rawX
                        touchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        overlayParams.x = (startX - (event.rawX - touchX).toInt()).coerceAtLeast(0)
                        overlayParams.y = (startY + (event.rawY - touchY).toInt()).coerceAtLeast(0)
                        windowManager.updateViewLayout(overlayRoot, overlayParams)
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
                }
                return false
            }
        })

        overlayRoot.addView(header)
        panelBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, 0)
        }

        elixirLabel = label("OPPONENT ELIXIR  5.0 / 10", 15f, Color.rgb(255, 190, 95), true)
        panelBody.addView(elixirLabel)

        val matchRow = horizontalRow()
        startPauseButton = actionButton("START MATCH")
        matchRow.addView(startPauseButton, weightedButtonParams())
        startPauseButton.setOnClickListener { toggleMatchClock() }

        doubleButton = actionButton("1×")
        matchRow.addView(doubleButton, weightedButtonParams())
        doubleButton.setOnClickListener {
            elixirTracker.setDoubleElixir(!elixirTracker.isDoubleElixir())
            updateStats()
        }
        panelBody.addView(matchRow)

        val correctionRow = horizontalRow()
        val minusButton = actionButton("− 0.5")
        minusButton.setOnClickListener {
            elixirTracker.adjust(-0.5)
            updateStats()
        }
        correctionRow.addView(minusButton, weightedButtonParams())

        val plusButton = actionButton("+ 0.5")
        plusButton.setOnClickListener {
            elixirTracker.adjust(0.5)
            updateStats()
        }
        correctionRow.addView(plusButton, weightedButtonParams())

        val undoButton = actionButton("UNDO")
        undoButton.setOnClickListener { undoLastCard() }
        correctionRow.addView(undoButton, weightedButtonParams())

        val resetButton = actionButton("RESET")
        resetButton.setOnClickListener { resetMatch() }
        correctionRow.addView(resetButton, weightedButtonParams())
        panelBody.addView(correctionRow)

        cycleLabel = label("Recent plays: —", 11f, Color.WHITE, false)
        cycleLabel.setPadding(0, dp(7), 0, dp(1))
        panelBody.addView(cycleLabel)

        returnedCardLabel = label("Back in hand: waiting for 5 plays", 11f, Color.rgb(155, 225, 165), false)
        panelBody.addView(returnedCardLabel)

        deckLabel = label("Cards seen: 0 / 8", 10f, Color.LTGRAY, false)
        panelBody.addView(deckLabel)

        statusLabel = label("Tap a card below when your opponent plays it.", 10f, Color.LTGRAY, false)
        statusLabel.setPadding(0, dp(5), 0, dp(4))
        panelBody.addView(statusLabel)

        val searchInput = EditText(this).apply {
            hint = "Search cards"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            textSize = 13f
            setSingleLine(true)
            background = rounded(Color.rgb(40, 46, 58), dp(9))
            setPadding(dp(10), 0, dp(10), 0)
        }
        panelBody.addView(searchInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(42)
        ))

        val cardScroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        cardRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        cardScroll.addView(cardRows)
        panelBody.addView(cardScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(195)
        ))

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refreshCardRows(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        overlayRoot.addView(panelBody)
        overlayParams = WindowManager.LayoutParams(
            dp(286),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(115)
        }
        windowManager.addView(overlayRoot, overlayParams)
        refreshCardRows("")
        updateStats()
    }

    private fun toggleMatchClock() {
        when {
            !elixirTracker.hasStarted() -> elixirTracker.startMatch()
            elixirTracker.isRunning() -> elixirTracker.pause()
            else -> elixirTracker.resume()
        }
        updateStats()
    }

    private fun resetMatch() {
        elixirTracker.startMatch()
        cycleTracker.clear()
        paidCosts.clear()
        previousCardCosts.clear()
        statusLabel.text = "New match started. Opponent elixir set to 5."
        updateStats()
    }

    private fun recordCard(cardName: String) {
        previousCardCosts.add(elixirTracker.lastCardCost())
        val cost = elixirTracker.onCardPlayed(cardName)
        paidCosts.add(cost)
        cycleTracker.onCardPlayed(cardName)
        statusLabel.text = if (cost == null) {
            "Logged " + cardName + ". Mirror cost is unknown until a card is recorded."
        } else {
            "Logged " + cardName + "  (−" + cost + " elixir)"
        }
        updateStats()
    }

    private fun undoLastCard() {
        val removed = cycleTracker.undoLastPlay()
        if (removed == null) {
            statusLabel.text = "No card to undo."
            return
        }
        val cost = if (paidCosts.isNotEmpty()) paidCosts.removeAt(paidCosts.lastIndex) else null
        val previousCost = if (previousCardCosts.isNotEmpty()) {
            previousCardCosts.removeAt(previousCardCosts.lastIndex)
        } else 0
        if (cost != null) elixirTracker.adjust(cost.toDouble())
        elixirTracker.restoreLastCardCost(previousCost)
        statusLabel.text = "Removed " + removed + " from the log."
        updateStats()
    }

    private fun refreshCardRows(query: String) {
        cardRows.removeAllViews()
        val names = CardDatabase.allCardNames().filter { it.contains(query, ignoreCase = true) }
        var row: LinearLayout? = null

        for ((index, name) in names.withIndex()) {
            if (index % 2 == 0) {
                row = horizontalRow()
                cardRows.addView(row)
            }
            val costText = if (name == "Mirror") "variable" else {
                (CardDatabase.costOf(name)?.toString() ?: "?") + " elixir"
            }
            val cardView = TextView(this).apply {
                text = name + "\n" + costText
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 10f
                setPadding(dp(3), dp(4), dp(3), dp(4))
                background = rounded(Color.rgb(43, 50, 63), dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener { recordCard(name) }
            }
            row?.addView(cardView, weightedButtonParams(dp(46)))
        }

        if (names.isEmpty()) {
            cardRows.addView(label("No matching card.", 11f, Color.LTGRAY, false))
        }
    }

    private fun updateStats() {
        val estimate = String.format(Locale.US, "%.1f", elixirTracker.currentEstimate())
        elixirLabel.text = "OPPONENT ELIXIR  " + estimate + " / 10"
        compactElixirLabel.text = estimate

        val recent = cycleTracker.recentPlays()
        cycleLabel.text = "Recent plays: " + if (recent.isEmpty()) "—" else recent.joinToString("  ›  ")

        val returned = cycleTracker.cardBackInHandNow()
        returnedCardLabel.text = if (returned == null) {
            "Back in hand: waiting for 5 plays"
        } else {
            "Back in hand: " + returned
        }

        deckLabel.text = "Cards seen: " + cycleTracker.knownCards().size + " / 8"
        startPauseButton.text = when {
            !elixirTracker.hasStarted() -> "START MATCH"
            elixirTracker.isRunning() -> "PAUSE"
            else -> "RESUME"
        }
        doubleButton.text = if (elixirTracker.isDoubleElixir()) "2× ON" else "1×"
        doubleButton.setTextColor(
            if (elixirTracker.isDoubleElixir()) Color.rgb(160, 235, 170) else Color.WHITE
        )
    }

    private fun startUiLoop() {
        handler.post(object : Runnable {
            override fun run() {
                if (elixirTracker.hasStarted() && elixirTracker.isRunning()) updateStats()
                handler.postDelayed(this, 500L)
            }
        })
    }

    private fun setCollapsed(value: Boolean, button: TextView) {
        collapsed = value
        panelBody.visibility = if (collapsed) View.GONE else View.VISIBLE
        button.text = if (collapsed) "+" else "−"
        overlayParams.width = if (collapsed) dp(154) else dp(286)
        windowManager.updateViewLayout(overlayRoot, overlayParams)
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
        }
    }

    private fun horizontalRow(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun weightedButtonParams(height: Int = dp(38)): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, height, 1f).apply {
            setMargins(dp(2), dp(3), dp(2), dp(3))
        }
    }

    private fun actionButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(54, 63, 79), dp(8))
            minHeight = dp(34)
            minimumHeight = dp(34)
            stateListAnimator = null
            setPadding(dp(2), 0, dp(2), 0)
        }
    }

    private fun smallButton(textValue: String): TextView {
        return TextView(this).apply {
            text = textValue
            gravity = Gravity.CENTER
            textSize = 19f
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(54, 63, 79), dp(8))
            isClickable = true
            isFocusable = true
        }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Clash Tracker overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Clash Tracker")
                .setContentText("Manual overlay is active")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Clash Tracker")
                .setContentText("Manual overlay is active")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::overlayRoot.isInitialized) {
            windowManager.removeView(overlayRoot)
        }
        super.onDestroy()
    }
}
