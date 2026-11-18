package com.example.clashtracker

import android.os.SystemClock
import kotlin.math.min

class ElixirTracker {
    companion object {
        const val NORMAL_REGEN_MS = 2800L
        const val DOUBLE_REGEN_MS = 1400L
        const val MAX_ELIXIR = 10.0
    }

    private var elixir = 5.0
    private var lastUpdateMs = 0L
    private var running = false
    private var started = false
    private var doubleElixir = false
    private var lastCardCost = 0

    fun isRunning(): Boolean = running
    fun hasStarted(): Boolean = started
    fun isDoubleElixir(): Boolean = doubleElixir
    fun lastCardCost(): Int = lastCardCost

    fun startMatch() {
        elixir = 5.0
        lastCardCost = 0
        doubleElixir = false
        lastUpdateMs = SystemClock.elapsedRealtime()
        running = true
        started = true
    }

    fun resume() {
        if (!started) {
            startMatch()
            return
        }
        if (!running) {
            lastUpdateMs = SystemClock.elapsedRealtime()
            running = true
        }
    }

    fun pause() {
        tick()
        running = false
    }

    fun setDoubleElixir(enabled: Boolean) {
        tick()
        doubleElixir = enabled
    }

    fun tick() {
        if (!running) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - lastUpdateMs).coerceAtLeast(0L)
        val interval = if (doubleElixir) DOUBLE_REGEN_MS else NORMAL_REGEN_MS
        elixir = min(MAX_ELIXIR, elixir + elapsed.toDouble() / interval.toDouble())
        lastUpdateMs = now
    }

    fun onCardPlayed(cardName: String): Int? {
        tick()
        val cost = if (cardName == "Mirror") {
            if (lastCardCost > 0) (lastCardCost + 1).coerceAtMost(6) else null
        } else {
            CardDatabase.costOf(cardName)
        }
        if (cost != null) {
            elixir = (elixir - cost).coerceAtLeast(0.0)
            lastCardCost = cost
        }
        return cost
    }

    fun adjust(amount: Double) {
        tick()
        elixir = (elixir + amount).coerceIn(0.0, MAX_ELIXIR)
    }

    fun restoreLastCardCost(value: Int) {
        lastCardCost = value.coerceAtLeast(0)
    }

    fun currentEstimate(): Double {
        tick()
        return elixir
    }
}
