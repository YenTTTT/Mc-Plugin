package com.customrpg.crown.music;

import com.customrpg.crown.music.MusicBook.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What one player hears, second by second. */
class DeckTest {
    private final MusicBook book = book("""
            volumes: {cues: 0.8, places: 0.5}
            pause: [40, 40]
            tracks:
              a.fight: {seconds: 20}
              a.rage: {seconds: 20}
              a.horn: {seconds: 5}
              a.road: {seconds: 100}
              a.inn1: {seconds: 100}
              a.inn2: {seconds: 100}
              a.owl: {seconds: 100}
              a.cave: {seconds: 100}
            cues:
              boss.x: {track: a.fight, last: a.rage, volume: 1}
              single: {track: a.fight, loop: false}
              horn: {track: a.horn}
              hush: {track: none}
            places:
              default: {tracks: [a.road], night: [a.owl]}
              inn: {tracks: [a.inn1, a.inn2]}
              cave: {tracks: [a.cave], strong: true}
              silent: {tracks: []}
            """);
    private final List<String> heard = new ArrayList<>();
    private long now;
    private Spot here = book.road();
    private Cue wanted;
    private boolean dark;
    private final Deck deck = new Deck(book, new Deck.Speaker() {
        @Override public void play(String sound, float volume) { heard.add(now + " " + sound.substring(2) + " " + volume); }
        @Override public void stop(String sound) { heard.add(now + " -" + sound.substring(2)); }
    }, new Random(1), 0);

    private static MusicBook book(String text) {
        var yaml = new YamlConfiguration();
        try { yaml.loadFromString(text); } catch (Exception bad) { throw new AssertionError(bad); }
        return new MusicBook(yaml, problem -> fail(problem));
    }
    private Spot spot(String id) { return book.spot(new com.customrpg.world.Zone(id, id, com.customrpg.world.Zone.Kind.TOWN, 1, 1, id, "")); }
    /** Lets the clock run up to and including this second. */
    private void until(long end) { while (now < end) { now++; deck.second(now, wanted, here, dark); } }
    private void heard(String... what) { assertEquals(List.of(what), heard); heard.clear(); }

    @Test void theRoadBeginsAfterSixSecondsAndPausesBetweenPieces() {
        until(200);
        heard("6 road 0.5", "146 road 0.5");
        dark = true; until(300);
        heard("286 owl 0.5");
    }
    @Test void aCueStartsAtOnceAndLoopsASecondAfterItsEnd() {
        until(10); heard.clear();
        wanted = book.cue("boss.x"); until(35);
        heard("11 -road", "11 fight 1.0", "32 fight 1.0");
        wanted = book.cue("boss.x.last"); until(36);
        heard("36 -fight", "36 rage 1.0");
    }
    @Test void aFlickerDoesNotStartThePieceAgain() {
        wanted = book.cue("boss.x"); until(10); heard("2 fight 1.0");
        wanted = null; until(12); wanted = book.cue("boss.x"); until(15);
        heard();
        wanted = null; until(30);
        heard("18 -fight", "22 road 0.5");
    }
    @Test void aCueWithoutLoopStaysSilentWhileItIsAskedFor() {
        wanted = book.cue("single"); until(60);
        heard("2 fight 0.8");
        wanted = null; until(70);
        heard("63 -fight", "67 road 0.5");
    }
    @Test void anOccasionCanAskForSilence() {
        until(10); heard.clear();
        wanted = book.cue("hush"); until(200);
        heard("11 -road");
        assertNull(deck.playing(now));
        wanted = book.cue("boss.x"); until(201);
        heard("201 fight 1.0");
        wanted = book.cue("hush"); until(202);
        heard("202 -fight");
        wanted = null; until(220);
        heard("209 road 0.5");
    }
    @Test void aShortPieceSilencesThePlaceButNoFight() {
        until(10); heard.clear();
        deck.once(now, book.cue("horn")); until(30);
        heard("11 -road", "11 horn 0.8", "16 -horn", "20 road 0.5");
        wanted = book.cue("boss.x"); until(31); heard.clear();
        deck.once(now, book.cue("horn")); until(40); wanted = null; until(42);
        heard();
    }
    @Test void aShortPieceTakesOverTheMomentAFightEnds() {
        wanted = book.cue("boss.x"); until(10); heard.clear();
        deck.once(now, book.cue("horn")); wanted = null; until(11);
        heard("11 -fight", "11 horn 0.8");
    }
    @Test void walkingFromTownToTownLetsThePieceEnd() {
        until(10); heard.clear();
        here = spot("inn"); until(105); heard();
        until(420);
        assertEquals(2, heard.size(), heard.toString());
        assertTrue(heard.get(0).startsWith("146 inn"));
        assertNotEquals(heard.get(0).split(" ")[1], heard.get(1).split(" ")[1], "never the same twice in a row");
    }
    @Test void aDungeonChangesTheMusicAfterFourSeconds() {
        until(10); heard.clear();
        here = spot("cave"); until(13); here = book.road(); until(20); heard();
        here = spot("cave"); until(30);
        heard("25 -road", "25 cave 0.5");
        here = book.road(); until(40);
        heard("35 -cave", "35 road 0.5");
        until(140); heard(); // the pause after the road
        here = spot("cave"); until(150);
        heard("145 -road", "145 cave 0.5");
        here = spot("silent"); until(400);
        heard("155 -cave");
    }
}
