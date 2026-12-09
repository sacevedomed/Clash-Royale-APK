package com.royalecoach.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TagTests {
    @Test
    fun normalizeTag() {
        assertEquals("Q0L0PVLR2", RoyaleApiClient.normalizeTag("#Q0L0PVLR2"))
        // La letra O se convierte en cero
        assertEquals("Q0L0PVLR2", RoyaleApiClient.normalizeTag(" #qOLOpvlr2 "))
        assertNull(RoyaleApiClient.normalizeTag("#ABC!"))
        assertNull(RoyaleApiClient.normalizeTag(""))
    }
}

class DecodingTests {
    @Test
    fun decodeBattleLog() {
        val json = """
        [{
          "type": "PvP",
          "battleTime": "20261206T183012.000Z",
          "gameMode": {"id": 72000006, "name": "Ladder"},
          "arena": {"id": 54000000, "name": "Algo nuevo que no conocemos"},
          "team": [{"tag": "#Q0L0PVLR2", "name": "Yo", "crowns": 1, "trophyChange": -30,
                    "cards": [{"name": "Hog Rider", "id": 26000021, "level": 14, "maxLevel": 14, "elixirCost": 4,
                               "iconUrls": {"medium": "https://example.com/hog.png"}}]}],
          "opponent": [{"tag": "#2PP", "name": "Rival", "crowns": 2,
                        "cards": [{"name": "Balloon", "id": 26000006, "level": 11, "maxLevel": 11}]}]
        }]
        """
        val battles = RoyaleApiClient.json.decodeFromString<List<Battle>>(json)
        assertEquals(1, battles.size)
        assertEquals(BattleResult.LOSS, battles[0].result)
        assertNotNull(battles[0].dateTimeUtc)
        assertEquals(5, battles[0].opponent[0].cards.first().cost) // desde la tabla interna
    }
}

class DeckAnalyzerTests {
    private fun deck(vararg names: String) = names.mapIndexed { i, n -> Card(n, i, level = 14, maxLevel = 16) }

    @Test
    fun hogCycle() {
        val a = DeckAnalyzer.analyze(deck("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log"))
        assertEquals(Archetype.CYCLE, a.archetype)
        assertEquals(2.625, a.averageElixir, 0.001)
        assertEquals(6, a.cycleCost)
        assertFalse(a.insights.any { it.severity == Severity.CRITICAL })
    }

    @Test
    fun missingWinConditionAndAir() {
        val a = DeckAnalyzer.analyze(deck("Knight", "Valkyrie", "Mini P.E.K.K.A", "Bandit", "Fisherman", "Guards", "Fireball", "Zap"))
        assertTrue(a.insights.any { it.title == "Sin condición de victoria" })
        assertTrue(a.insights.any { it.title == "Poca defensa aérea" })
        assertTrue(a.score < 60)
    }

    @Test
    fun beatdownAndSiege() {
        val golem = deck("Golem", "Night Witch", "Baby Dragon", "Lumberjack", "Tornado", "Lightning", "Barbarian Barrel", "Mega Minion")
        assertEquals(Archetype.BEATDOWN, DeckAnalyzer.analyze(golem).archetype)
        val xbow = deck("X-Bow", "Tesla", "Archers", "Knight", "Skeletons", "Ice Spirit", "Fireball", "The Log")
        assertEquals(Archetype.SIEGE, DeckAnalyzer.analyze(xbow).archetype)
    }

    @Test
    fun upgradePriorities() {
        val d = deck("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log").toMutableList()
        d[0] = Card("Hog Rider", 0, level = 10, maxLevel = 14) // normalizado: 12; el resto 14
        val a = DeckAnalyzer.analyze(d)
        assertTrue(a.upgradePriorities.first().startsWith("Hog Rider"))
    }
}

class TrackerTests {
    @Test
    fun elixirRegen() {
        val s = ElixirSchedule.STANDARD
        assertEquals(10.0, s.regenerated(0.0, 28.0), 0.001)
        // 110→130: 10 s normal + 10 s doble = (10 + 20) / 2.8
        assertEquals(30 / 2.8, s.regenerated(110.0, 130.0), 0.001)
    }

    @Test
    fun elixirSpendAndCap() {
        val t = OpponentTracker()
        t.advance(100.0)
        assertEquals(10.0, t.elixir)
        t.record("Golem", 8, 100.0)
        assertEquals(2.0, t.elixir, 0.001)
        t.advance(102.8)
        assertEquals(3.0, t.elixir, 0.001)
    }

    @Test
    fun cycleAndHand() {
        val t = OpponentTracker()
        val deck = listOf("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log")
        var time = 10.0
        for (card in deck) { t.record(card, t = time); time += 5 }
        assertTrue(t.deckComplete)
        // Últimas 4 jugadas: Skeletons, Cannon, Fireball, The Log → no están en la mano
        assertEquals(setOf("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit"), t.knownHand.toSet())
        assertEquals("Skeletons", t.nextCard)
        assertEquals(4, t.playsUntilAvailable("The Log"))
        assertEquals(1, t.playsUntilAvailable("Skeletons"))
        assertEquals(0, t.playsUntilAvailable("Hog Rider"))

        t.record("Hog Rider", t = time)
        assertFalse("Hog Rider" in t.knownHand)
        assertTrue("Skeletons" in t.knownHand)
    }

    @Test
    fun undoRestoresState() {
        val t = OpponentTracker()
        t.record("Hog Rider", t = 10.0)
        t.record("Fireball", t = 12.0)
        t.undoLast()
        assertEquals(listOf("Hog Rider"), t.knownDeck)
        assertEquals(1, t.plays.size)
        assertEquals(12.0, t.clock, 0.001)
    }

    @Test
    fun duplicateDetectionIgnored() {
        val t = OpponentTracker()
        t.record("Hog Rider", t = 10.0)
        t.record("Hog Rider", t = 10.5)
        assertEquals(1, t.plays.size)
    }

    @Test
    fun adviceMentionsSpellWindow() {
        val t = OpponentTracker()
        t.record("The Log", t = 20.0)
        val tips = t.advice(listOf("Goblin Barrel", "Princess", "Goblin Gang", "Knight", "Rocket", "Inferno Tower", "Ice Spirit", "The Log"))
        assertTrue(tips.any { "The Log" in it && "ventana" in it })
    }

    @Test
    fun responseAndAverage() {
        val t = OpponentTracker()
        t.record("Hog Rider", t = 10.0)
        t.record("The Log", t = 14.0)
        assertEquals(3.0, t.knownAverageElixir!!, 0.001)
        val tip = t.responseTo("Hog Rider", listOf("Cannon", "Musketeer", "Skeletons", "Fireball"))
        assertTrue(tip.startsWith("Defiende con Cannon (3) y ganas 1 de elixir."), tip)
    }

    @Test
    fun matchClock() {
        assertEquals(154, MatchClock.remainingSeconds("2:34"))
        assertEquals(154, MatchClock.remainingSeconds("Tiempo restante 2:34"))
        assertNull(MatchClock.remainingSeconds("2:3"))
        assertNull(MatchClock.remainingSeconds("hola"))
        assertEquals(26.0, MatchClock.elapsed(154, overtime = false))
        assertEquals(180.0, MatchClock.elapsed(120, overtime = true))
    }
}

class BattleLogAnalyzerTests {
    private var counter = 10

    private fun battle(result: BattleResult, opp: List<String>): Battle {
        counter++
        return Battle(
            type = "PvP",
            battleTime = "20261206T18${counter}00.000Z",
            team = listOf(Participant(tag = "#A", name = "Yo",
                crowns = if (result == BattleResult.WIN) 1 else 0,
                trophyChange = if (result == BattleResult.WIN) 30 else -30)),
            opponent = listOf(Participant(tag = "#B", name = "Rival",
                crowns = if (result == BattleResult.LOSS) 1 else 0,
                cards = opp.mapIndexed { i, n -> Card(n, i) })),
        )
    }

    @Test
    fun threatDetection() {
        val balloon = listOf("Balloon", "Lumberjack", "Freeze", "Bomber", "Ice Golem", "Barbarian Barrel", "Mega Minion", "Inferno Dragon")
        val other = listOf("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log")
        val battles = listOf(
            battle(BattleResult.LOSS, balloon), battle(BattleResult.LOSS, balloon), battle(BattleResult.LOSS, balloon),
            battle(BattleResult.WIN, other), battle(BattleResult.WIN, other),
        )
        val report = BattleLogAnalyzer.analyze(battles)
        assertEquals(2, report.wins)
        assertEquals(3, report.losses)
        assertEquals(-30, report.trophyDelta)
        assertTrue(report.threats.any { it.name == "Balloon" })
        assertFalse(report.threats.any { it.name == "Ice Golem" }) // también aparece en victorias
    }
}

class MetaAnalyzerTests {
    private val hog = listOf("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log")
    private val bait = listOf("Goblin Barrel", "Princess", "Goblin Gang", "Knight", "Inferno Tower", "Rocket", "Ice Spirit", "The Log")

    private fun battle(time: String, a: String, aDeck: List<String>, b: String, bDeck: List<String>, aWins: Boolean) = Battle(
        type = "PvP", battleTime = time,
        team = listOf(Participant(tag = a, crowns = if (aWins) 1 else 0, startingTrophies = 5000, cards = aDeck.map { Card(it) })),
        opponent = listOf(Participant(tag = b, crowns = if (aWins) 0 else 1, startingTrophies = 5050, cards = bDeck.map { Card(it) })),
    )

    @Test
    fun countsBothSidesAndDeduplicates() {
        val b1 = battle("20261209T100000.000Z", "#A", hog, "#B", bait, aWins = true)
        // La misma partida vista desde el historial del rival
        val b1Mirror = battle("20261209T100000.000Z", "#B", bait, "#A", hog, aWins = false)
        val b2 = battle("20261209T110000.000Z", "#C", hog, "#D", bait, aWins = true)
        val b3 = battle("20261209T120000.000Z", "#E", bait, "#F", hog, aWins = true)
        val report = MetaAnalyzer.analyze(listOf(b1, b1Mirror, b2, b3), aroundTrophies = 5000)
        assertEquals(3, report.battlesAnalyzed)
        val hogStat = report.decks.first { it.cards == hog.sorted() }
        assertEquals(3, hogStat.uses)
        assertEquals(2, hogStat.wins)
        assertEquals(hog.sorted(), report.decks.first().cards) // mejor % de victoria primero
    }

    @Test
    fun filtersByTrophies() {
        val far = battle("20261209T100000.000Z", "#A", hog, "#B", bait, aWins = true)
        assertEquals(0, MetaAnalyzer.analyze(listOf(far), aroundTrophies = 1000).battlesAnalyzed)
    }

    @Test
    fun recommendsBuildableFirst() {
        val owned = hog.map { Card(it, level = 14, maxLevel = 16) }
        val recs = MetaAnalyzer.recommend(listOf("Bait" to bait, "Hog" to hog), emptyMap(), owned)
        assertEquals("Hog", recs.first().name)
        assertTrue(recs.first().buildable)
        assertTrue("Goblin Barrel" in recs.last().missing)
    }

    @Test
    fun copyLink() {
        val catalog = hog.mapIndexed { i, n -> Card(n, 26000000 + i) }
        val link = MetaAnalyzer.copyDeckLink(hog, catalog)!!
        assertTrue(link.endsWith("deck=26000000;26000001;26000002;26000003;26000004;26000005;26000006;26000007"))
        assertNull(MetaAnalyzer.copyDeckLink(bait, catalog))
    }
}
