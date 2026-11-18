package com.example.clashtracker

class CycleTracker {
    private val plays = mutableListOf<String>()

    fun onCardPlayed(cardName: String) {
        plays.add(cardName)
    }

    fun undoLastPlay(): String? {
        if (plays.isEmpty()) return null
        return plays.removeAt(plays.lastIndex)
    }

    fun clear() {
        plays.clear()
    }

    fun recentPlays(): List<String> = plays.takeLast(4).reversed()

    fun cardBackInHandNow(): String? {
        if (plays.size < 5) return null
        return plays[plays.size - 5]
    }

    fun knownCards(): List<String> = plays.distinct()
}
