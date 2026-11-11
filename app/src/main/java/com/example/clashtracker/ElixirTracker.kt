package com.example.clashtracker

import android.os.SystemClock
import kotlin.math.min

/**
 * Best-effort opponent elixir estimate. Match time only advances while the
 * game is foreground, so leaving the app cannot falsely trigger faster regen.
 */
class ElixirTracker {

    companion object {
        const val NORMAL_REGEN_MS = 2800L
        const val DOUBLE_REGEN_MS = 1400L
        const val TRIPLE_REGEN_MS = 930L
        const val MAX_ELIXIR = 10.0

        // A standard match has 3:00 regulation, then overtime begins.
        const val DOUBLE_ELIXIR_AT_MS = 180_000L
        const val TRIPLE_ELIXIR_AT_MS = 300_000L
    }

    private var elixir = 5.0
    private var lastUpdateMs = 0L
    private var activeMatchMs = 0L
    private var running = false
    private var lastNonMirrorCardCost: Int? = null

    var confidence = 1.0
        private set

    fun startMatch() {
        elixir = 5.0
        activeMatchMs = 0L
        lastUpdateMs = SystemClock.elapsedRealtime()
        lastNonMirrorCardCost = null
        confidence = 1.0
        running = true
    }

    /** Resume without awarding elixir or match time for the paused interval. */
    fun resume() {
        if (!running) {
            lastUpdateMs = SystemClock.elapsedRealtime()
            running = true
        }
    }

    fun pause() {
        running = false
    }

    /** Add regeneration across phase boundaries using each phase's true rate. */
    fun tick() {
        if (!running) return

        val now = SystemClock.elapsedRealtime()
        var remainingMs = (now - lastUpdateMs).coerceAtLeast(0L)
        lastUpdateMs = now

        while (remainingMs > 0L && elixir < MAX_ELIXIR) {
            val regenMs: Long
            val nextBoundary: Long

            when {
                activeMatchMs >= TRIPLE_ELIXIR_AT_MS -> {
                    regenMs = TRIPLE_REGEN_MS
                    nextBoundary = Long.MAX_VALUE
                }
                activeMatchMs >= DOUBLE_ELIXIR_AT_MS -> {
                    regenMs = DOUBLE_REGEN_MS
                    nextBoundary = TRIPLE_ELIXIR_AT_MS
                }
                else -> {
                    regenMs = NORMAL_REGEN_MS
                    nextBoundary = DOUBLE_ELIXIR_AT_MS
                }
            }

            val untilBoundary = if (nextBoundary == Long.MAX_VALUE) {
                remainingMs
            } else {
                (nextBoundary - activeMatchMs).coerceAtLeast(0L)
            }
            val stepMs = min(remainingMs, untilBoundary)
            if (stepMs <= 0L) break

            elixir = min(MAX_ELIXIR, elixir + stepMs.toDouble() / regenMs)
            activeMatchMs += stepMs
            remainingMs -= stepMs
        }

        // Keep match time accurate even while already at the 10-elixir cap.
        if (remainingMs > 0L) activeMatchMs += remainingMs
    }

    fun onCardPlayed(cardName: String, detectionConfidence: Double) {
        val cost = if (cardName.equals("Mirror", ignoreCase = true)) {
            lastNonMirrorCardCost?.let { (it + 1).coerceAtMost(6) }
        } else {
            CardDatabase.costOf(cardName)
        }

        if (cost != null) {
            elixir = (elixir - cost).coerceAtLeast(0.0)
            if (!cardName.equals("Mirror", ignoreCase = true)) {
                lastNonMirrorCardCost = cost
            }
        }

        confidence = ((confidence * 0.8) + (detectionConfidence * 0.2))
            .coerceIn(0.0, 1.0)
    }

    fun currentEstimate(): Double = elixir
}
