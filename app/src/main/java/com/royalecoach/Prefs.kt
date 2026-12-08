package com.royalecoach

import android.content.Context
import com.royalecoach.core.Card
import com.royalecoach.core.RoyaleApiClient

/**
 * Ajustes guardados en el almacenamiento privado de la app (otras apps no pueden leerlo).
 */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("royalecoach", Context.MODE_PRIVATE)

    var playerTag: String
        get() = sp.getString("playerTag", "#Q0L0PVLR2") ?: "#Q0L0PVLR2"
        set(v) = sp.edit().putString("playerTag", v).apply()

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) = sp.edit().putString("apiKey", v).apply()

    var saveCalibration: Boolean
        get() = sp.getBoolean("saveCalibration", true)
        set(v) = sp.edit().putBoolean("saveCalibration", v).apply()

    var myDeck: List<String>
        get() = sp.getString("myDeck", "").orEmpty().split("|").filter { it.isNotBlank() }
        set(v) = sp.edit().putString("myDeck", v.joinToString("|")).apply()

    fun catalog(): List<Card> {
        val text = sp.getString("catalog", null) ?: return emptyList()
        return runCatching { RoyaleApiClient.json.decodeFromString<List<Card>>(text) }.getOrDefault(emptyList())
    }

    fun saveCatalog(cards: List<Card>) {
        sp.edit().putString("catalog", RoyaleApiClient.json.encodeToString(cards)).apply()
    }
}
