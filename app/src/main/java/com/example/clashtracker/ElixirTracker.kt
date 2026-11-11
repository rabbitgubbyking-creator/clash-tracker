package com.example.clashtracker

import android.os.SystemClock
import kotlin.math.min

/**
 * Best-effort opponent elixir estimate. Accuracy depends on card detection.
 * The clock is monotonic and is paused whenever Clash Royale is not foreground.
 */
class ElixirTracker {

    companion object {
        const val NORMAL_REGEN_MS = 2800L
        const val DOUBLE_REGEN_MS = 1400L
        const val TRIPLE_REGEN_MS = 930L
        const val MAX_ELIXIR = 10.0
        const val DOUBLE_ELIXIR_AT_MS = 120_000L
        const val TRIPLE_ELIXIR_AT_MS = 300_000L
    }

    private var elixir = 5.0
    private var lastUpdateMs = 0L
    private var matchStartMs = 0L
    private var running = false

    var confidence = 1.0
        private set

    fun startMatch() {
        elixir = 5.0
        matchStartMs = SystemClock.elapsedRealtime()
        lastUpdateMs = matchStartMs
        confidence = 1.0
        running = true
    }

    /** Resume without awarding elixir for time spent outside the match. */
    fun resume() {
        if (!running) {
            lastUpdateMs = SystemClock.elapsedRealtime()
            running = true
        }
    }

    /** Stop the game clock while another app or menu is foreground. */
    fun pause() {
        running = false
    }

    fun tick() {
        if (!running) return
        val now = SystemClock.elapsedRealtime()
        val elapsedSinceMatchStart = now - matchStartMs
        val regenMs = when {
            elapsedSinceMatchStart >= TRIPLE_ELIXIR_AT_MS -> TRIPLE_REGEN_MS
            elapsedSinceMatchStart >= DOUBLE_ELIXIR_AT_MS -> DOUBLE_REGEN_MS
            else -> NORMAL_REGEN_MS
        }
        val deltaMs = (now - lastUpdateMs).coerceAtLeast(0L)
        elixir = min(MAX_ELIXIR, elixir + deltaMs.toDouble() / regenMs)
        lastUpdateMs = now
    }

    fun onCardPlayed(cardName: String, detectionConfidence: Double) {
        val cost = CardDatabase.costOf(cardName)
        if (cost != null) {
            elixir = (elixir - cost).coerceAtLeast(0.0)
        }
        confidence = ((confidence * 0.8) + (detectionConfidence * 0.2))
            .coerceIn(0.0, 1.0)
    }

    fun currentEstimate(): Double = elixir
}
