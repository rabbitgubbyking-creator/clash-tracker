package com.example.clashtracker

import android.content.Context
import org.json.JSONObject

object CardDatabase {
    private var costs: Map<String, Int> = emptyMap()
    private var names: List<String> = emptyList()
    var loaded = false
        private set

    fun load(context: Context) {
        if (loaded) return
        val json = context.assets.open("elixir_costs.json")
            .bufferedReader()
            .use { it.readText() }
        val cards = JSONObject(json).getJSONArray("cards")
        val costMap = mutableMapOf<String, Int>()
        val cardNames = mutableListOf<String>()

        for (index in 0 until cards.length()) {
            val card = cards.getJSONObject(index)
            val name = card.getString("name")
            cardNames.add(name)
            if (!card.isNull("elixir")) {
                costMap[name] = card.getInt("elixir")
            }
        }
        costs = costMap
        names = cardNames.distinct().sortedBy { it.lowercase() }
        loaded = true
    }

    fun costOf(cardName: String): Int? = costs[cardName]
    fun allCardNames(): List<String> = names
}
