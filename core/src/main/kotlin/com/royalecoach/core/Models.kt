package com.royalecoach.core

import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// Modelos de la API oficial de Clash Royale (https://developer.clashroyale.com).
// Todo lo que la API puede omitir tiene valor por defecto.

@Serializable
data class IconUrls(
    val medium: String? = null,
    val evolutionMedium: String? = null,
)

/** Carta tal como la devuelve la API (mazo del jugador, batalla o /cards). */
@Serializable
data class Card(
    val name: String,
    val id: Int = 0,
    /** Nivel relativo a la rareza: la API no lo normaliza. Ver [normalizedLevel]. */
    val level: Int? = null,
    val maxLevel: Int? = null,
    val elixirCost: Int? = null,
    val rarity: String? = null,
    val evolutionLevel: Int? = null,
    val iconUrls: IconUrls? = null,
) {
    /** Coste de elixir: el de la API o, si falta, el de la tabla interna. */
    val cost: Int? get() = elixirCost ?: CardKnowledge.cost(name)

    val roles: Set<CardRole> get() = CardKnowledge.roles(name)

    /** Convierte el nivel relativo a la escala de las comunes (nivel de rey). */
    fun normalizedLevel(topMaxLevel: Int): Int? {
        val l = level ?: return null
        val m = maxLevel ?: return null
        return l + (topMaxLevel - m)
    }
}

@Serializable
data class Arena(val id: Int? = null, val name: String? = null)

@Serializable
data class ClanRef(val tag: String? = null, val name: String? = null)

@Serializable
data class Player(
    val tag: String,
    val name: String,
    val expLevel: Int? = null,
    val trophies: Int? = null,
    val bestTrophies: Int? = null,
    val wins: Int? = null,
    val losses: Int? = null,
    val battleCount: Int? = null,
    val arena: Arena? = null,
    val clan: ClanRef? = null,
    val currentDeck: List<Card> = emptyList(),
    val cards: List<Card> = emptyList(),
)

@Serializable
data class GameMode(val id: Int? = null, val name: String? = null)

@Serializable
data class Participant(
    val tag: String? = null,
    val name: String? = null,
    val crowns: Int? = null,
    val startingTrophies: Int? = null,
    val trophyChange: Int? = null,
    val cards: List<Card> = emptyList(),
)

enum class BattleResult { WIN, LOSS, DRAW }

@Serializable
data class Battle(
    val type: String? = null,
    val battleTime: String,
    val gameMode: GameMode? = null,
    val team: List<Participant> = emptyList(),
    val opponent: List<Participant> = emptyList(),
) {
    val id: String get() = battleTime + (opponent.firstOrNull()?.tag ?: "")

    /** Solo las batallas 1 contra 1 sirven para analizar mazos. */
    val isOneVsOne: Boolean get() = team.size == 1 && opponent.size == 1

    val result: BattleResult
        get() {
            val mine = team.firstOrNull()?.crowns ?: 0
            val theirs = opponent.firstOrNull()?.crowns ?: 0
            return when {
                mine > theirs -> BattleResult.WIN
                mine < theirs -> BattleResult.LOSS
                else -> BattleResult.DRAW
            }
        }

    /** battleTime viene como "20261206T183012.000Z" (UTC). */
    val dateTimeUtc: LocalDateTime?
        get() = runCatching {
            LocalDateTime.parse(battleTime, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSS'Z'"))
        }.getOrNull()
}

@Serializable
internal data class CardList(val items: List<Card> = emptyList())
