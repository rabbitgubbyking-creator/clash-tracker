package com.example.clashtracker

import java.util.ArrayDeque

/**
 * Tracks the opponent's observed card cycle. Predictions are estimates only.
 */
class CycleTracker {

    private val recentUnique = ArrayDeque<String>()
    private val seenOrder = mutableListOf<String>()

    fun reset() {
        recentUnique.clear()
        seenOrder.clear()
    }

    fun onCardPlayed(cardName: String) {
        if (!seenOrder.contains(cardName)) seenOrder.add(cardName)
        recentUnique.remove(cardName)
        recentUnique.addFirst(cardName)
        while (recentUnique.size > 4) recentUnique.removeLast()
    }

    fun lastFour(): List<String> = recentUnique.toList()

    fun likelyNext(): List<String> {
        if (seenOrder.size <= 4) return emptyList()
        return seenOrder.filter { it !in recentUnique }
    }
}
