import XCTest
@testable import RoyaleCore

final class TagTests: XCTestCase {
    func testNormalizeTag() {
        XCTAssertEqual(RoyaleAPIClient.normalize(tag: "#Q0L0PVLR2"), "Q0L0PVLR2")
        // La letra O se convierte en cero
        XCTAssertEqual(RoyaleAPIClient.normalize(tag: " #qOLOpvlr2 "), "Q0L0PVLR2")
        XCTAssertNil(RoyaleAPIClient.normalize(tag: "#ABC!"))
        XCTAssertNil(RoyaleAPIClient.normalize(tag: ""))
    }
}

final class DecodingTests: XCTestCase {
    func testDecodeBattleLog() throws {
        let json = """
        [{
          "type": "PvP",
          "battleTime": "20261206T183012.000Z",
          "gameMode": {"id": 72000006, "name": "Ladder"},
          "team": [{"tag": "#Q0L0PVLR2", "name": "Yo", "crowns": 1, "trophyChange": -30,
                    "cards": [{"name": "Hog Rider", "id": 26000021, "level": 14, "maxLevel": 14, "elixirCost": 4,
                               "iconUrls": {"medium": "https://example.com/hog.png"}}]}],
          "opponent": [{"tag": "#2PP", "name": "Rival", "crowns": 2,
                        "cards": [{"name": "Balloon", "id": 26000006, "level": 11, "maxLevel": 11}]}]
        }]
        """
        let battles = try JSONDecoder().decode([Battle].self, from: Data(json.utf8))
        XCTAssertEqual(battles.count, 1)
        XCTAssertEqual(battles[0].result, .loss)
        XCTAssertNotNil(battles[0].date)
        XCTAssertEqual(battles[0].opponent[0].cards?.first?.cost, 5) // desde la tabla interna
    }
}

final class DeckAnalyzerTests: XCTestCase {
    func deck(_ names: [String]) -> [Card] {
        names.enumerated().map { Card(name: $1, id: $0, level: 14, maxLevel: 16) }
    }

    func testHogCycle() {
        let d = deck(["Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log"])
        let a = DeckAnalyzer.analyze(d)
        XCTAssertEqual(a.archetype, .cycle)
        XCTAssertEqual(a.averageElixir, 2.625, accuracy: 0.001)
        XCTAssertEqual(a.cycleCost, 6)
        XCTAssertFalse(a.insights.contains { $0.severity == .critical })
    }

    func testMissingWinConditionAndAir() {
        let d = deck(["Knight", "Valkyrie", "Mini P.E.K.K.A", "Bandit", "Fisherman", "Guards", "Fireball", "Zap"])
        let a = DeckAnalyzer.analyze(d)
        XCTAssertTrue(a.insights.contains { $0.title == "Sin condición de victoria" })
        XCTAssertTrue(a.insights.contains { $0.title == "Poca defensa aérea" })
        XCTAssertLessThan(a.score, 60)
    }

    func testBeatdownAndSiege() {
        let golem = deck(["Golem", "Night Witch", "Baby Dragon", "Lumberjack", "Tornado", "Lightning", "Barbarian Barrel", "Mega Minion"])
        XCTAssertEqual(DeckAnalyzer.analyze(golem).archetype, .beatdown)
        let xbow = deck(["X-Bow", "Tesla", "Archers", "Knight", "Skeletons", "Ice Spirit", "Fireball", "The Log"])
        XCTAssertEqual(DeckAnalyzer.analyze(xbow).archetype, .siege)
    }

    func testUpgradePriorities() {
        var d = deck(["Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log"])
        d[0] = Card(name: "Hog Rider", id: 0, level: 10, maxLevel: 14) // normalizado: 12, el resto 14
        let a = DeckAnalyzer.analyze(d)
        XCTAssertEqual(a.upgradePriorities.first?.hasPrefix("Hog Rider"), true)
    }
}

final class TrackerTests: XCTestCase {
    func testElixirRegen() {
        let s = ElixirSchedule.standard
        XCTAssertEqual(s.regenerated(from: 0, to: 28), 10, accuracy: 0.001)
        // 110→130: 10 s normal + 10 s doble = (10 + 20) / 2.8
        XCTAssertEqual(s.regenerated(from: 110, to: 130), 30 / 2.8, accuracy: 0.001)
    }

    func testElixirSpendAndCap() {
        var t = OpponentTracker()
        t.advance(to: 100)
        XCTAssertEqual(t.elixir, 10)
        t.record("Golem", cost: 8, at: 100)
        XCTAssertEqual(t.elixir, 2, accuracy: 0.001)
        t.advance(to: 102.8)
        XCTAssertEqual(t.elixir, 3, accuracy: 0.001)
    }

    func testCycleAndHand() {
        var t = OpponentTracker()
        let deck = ["Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log"]
        var time: TimeInterval = 10
        for card in deck { t.record(card, at: time); time += 5 }
        XCTAssertTrue(t.deckComplete)
        // Últimas 4 jugadas: Skeletons, Cannon, Fireball, The Log → no están en mano
        XCTAssertEqual(Set(t.knownHand), Set(["Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit"]))
        XCTAssertEqual(t.nextCard, "Skeletons")
        XCTAssertEqual(t.playsUntilAvailable("The Log"), 4)
        XCTAssertEqual(t.playsUntilAvailable("Skeletons"), 1)
        XCTAssertEqual(t.playsUntilAvailable("Hog Rider"), 0)

        t.record("Hog Rider", at: time)
        XCTAssertFalse(t.knownHand.contains("Hog Rider"))
        XCTAssertTrue(t.knownHand.contains("Skeletons"))
    }

    func testDuplicateDetectionIgnored() {
        var t = OpponentTracker()
        t.record("Hog Rider", at: 10)
        t.record("Hog Rider", at: 10.5)
        XCTAssertEqual(t.plays.count, 1)
    }

    func testAdviceMentionsSpellWindow() {
        var t = OpponentTracker()
        t.record("The Log", at: 20)
        let tips = t.advice(myDeck: ["Goblin Barrel", "Princess", "Goblin Gang", "Knight", "Rocket", "Inferno Tower", "Ice Spirit", "The Log"])
        XCTAssertTrue(tips.contains { $0.contains("The Log") && $0.contains("ventana") })
    }

    func testMatchClock() {
        XCTAssertEqual(MatchClock.remainingSeconds(from: "2:34"), 154)
        XCTAssertNil(MatchClock.remainingSeconds(from: "2:3"))
        XCTAssertNil(MatchClock.remainingSeconds(from: "hola"))
        XCTAssertEqual(MatchClock.elapsed(remaining: 154, overtime: false), 26)
        XCTAssertEqual(MatchClock.elapsed(remaining: 120, overtime: true), 180)
    }
}

final class BattleLogAnalyzerTests: XCTestCase {
    func battle(_ result: BattleResult, opp: [String]) -> Battle {
        let mine = result == .win ? 1 : 0
        let theirs = result == .loss ? 1 : 0
        return Battle(
            type: "PvP", battleTime: "20261206T18\(Int.random(in: 10...59))00.000Z", gameMode: nil,
            team: [Participant(tag: "#A", name: "Yo", crowns: mine, startingTrophies: nil, trophyChange: result == .win ? 30 : -30, cards: [])],
            opponent: [Participant(tag: "#B", name: "Rival", crowns: theirs, startingTrophies: nil, trophyChange: nil,
                                   cards: opp.enumerated().map { Card(name: $1, id: $0) })]
        )
    }

    func testThreatDetection() {
        let balloon = ["Balloon", "Lumberjack", "Freeze", "Bomber", "Ice Golem", "Barbarian Barrel", "Mega Minion", "Inferno Dragon"]
        let other = ["Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log"]
        let battles = [battle(.loss, opp: balloon), battle(.loss, opp: balloon), battle(.loss, opp: balloon),
                       battle(.win, opp: other), battle(.win, opp: other)]
        let report = BattleLogAnalyzer.analyze(battles)
        XCTAssertEqual(report.wins, 2)
        XCTAssertEqual(report.losses, 3)
        XCTAssertEqual(report.trophyDelta, -30)
        XCTAssertTrue(report.threats.contains { $0.name == "Balloon" })
        XCTAssertFalse(report.threats.contains { $0.name == "Ice Golem" }) // aparece también en victorias
    }
}
