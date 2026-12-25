package com.customrpg.crown.music;

import com.customrpg.crown.*;
import com.customrpg.crown.music.MusicBook.*;
import com.customrpg.testing.VanillaNames;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MusicTest {
    @TempDir Path folder;

    // ---- the file

    @Test void everyPieceExistsAndTheWholeMapHasMusic() {
        List<String> problems = new ArrayList<>();
        MusicBook book = new MusicBook(CrownFiles.yaml("music.yml"), problems::add);
        assertEquals(List.of(), problems);
        for (Track track : book.tracks()) {
            assertTrue(VanillaNames.sounds().contains(track.sound()), track.sound());
            assertTrue(track.seconds() > 5 && !track.title().isBlank(), track.sound());
        }
        CrownData data = CrownFiles.data();
        for (String place : data.places().keySet()) assertTrue(book.places().contains(place), place);
        for (String area : data.areas().keySet()) assertTrue(book.places().contains(area), area);
        for (String place : book.places()) assertTrue(place.equals("default") || data.places().containsKey(place) || data.areas().containsKey(place), place);
        for (String boss : data.bosses().keySet()) assertNotNull(book.cue("boss." + boss), boss);
        var events = YamlConfiguration.loadConfiguration(new java.io.File("src/main/resources/config/world_events.yml")).getConfigurationSection("world-events.events").getKeys(false);
        assertFalse(events.isEmpty());
        for (String event : events) assertNotNull(book.cue("event." + event), event);
        for (String cue : List.of("ending", "chapter", "victory")) assertNotNull(book.cue(cue), cue);
        for (String cue : book.cues()) if (book.cue(cue).track() != null) assertEquals(1, book.cue(cue).track().pieces(), cue + " would be silent for minutes");
        for (var place : data.places().values()) {
            boolean fight = place.type() == CrownData.PlaceType.DUNGEON || place.type() == CrownData.PlaceType.FINAL_DUNGEON || place.type() == CrownData.PlaceType.BATTLEFIELD;
            assertEquals(fight, book.spot(new com.customrpg.world.Zone("x", "x", com.customrpg.world.Zone.Kind.WILD, 1, 1, place.id(), "")).strong(), place.id());
        }
    }
    @Test void aBrokenEntryIsNamedAndTheOthersStay() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
                pause: [9, 2]
                tracks: {a.b: {seconds: 9}, a.long: {seconds: many}, a.word: hello}
                cues: {good.one: {track: a.b}, bad.one: {track: a.long}, bad.two: {track: a.b, volume: 3}, bad.three: {}}
                places: {default: {tracks: [a.b]}, inn: {track: a.b}}
                """);
        List<String> problems = new ArrayList<>();
        MusicBook book = new MusicBook(yaml, problems::add);
        assertEquals(Set.of("good.one"), book.cues()); assertEquals(Set.of("default"), book.places());
        String all = String.join("\n", problems);
        for (String name : List.of("pause", "tracks.a.long", "tracks.a.word", "cues.bad.one", "cues.bad.two", "cues.bad.three", "places.inn")) assertTrue(all.contains(name), name + " in\n" + all);
        assertEquals(7, problems.size(), all);
    }

    // ---- the story

    private StoryStage stage;
    private StoryStage.Hero hero;
    private Music music;
    private String first, second;
    private void begin() {
        stage = new StoryStage(folder).start();
        music = stage.crown.music();
        hero = stage.join("阿拾");
        hero.log().step(5);
        hero.log().mark("scene.woken");
        music.source(30, player -> second);
        music.source(20, player -> first);
    }
    private void seconds(int count) { stage.tick(count * 20); }
    private List<String> pieces() { return hero.sounds.stream().filter(sound -> sound.startsWith("music") || sound.startsWith("item.goat_horn")).toList(); }
    private void type(String... words) { hero.chat.clear(); music.onCommand(hero.player, null, "music", words); }

    @Test void theVillageHasMusicAndTheGameKeepsItsOwnToItself() {
        begin(); seconds(10);
        assertEquals(List.of("music.overworld.meadow"), pieces());
        assertEquals(5, Collections.frequency(hero.stopped, "MUSIC"), 1.0 * hero.stopped.size() + "");
    }
    @Test void theSmallestOrderWinsAndAnUnknownCueIsToldOnce() {
        begin(); second = "boss.tree"; seconds(4);
        first = "boss.mill"; seconds(2);
        first = "boss.nobody"; seconds(5);
        assertEquals(List.of("music_disc.ward", "music_disc.stal", "music_disc.ward"), pieces());
        assertEquals(1, stage.warnings.size(), stage.warnings.toString());
        assertTrue(stage.warnings.getFirst().contains("boss.nobody"));
    }
    @Test void offIsSilentAtOnceAndRememberedAndOnBringsItBack() {
        begin(); seconds(10);
        type("off");
        assertTrue(hero.stopped.contains("music.overworld.meadow")); assertFalse(music.on(hero.player));
        hero.sounds.clear(); hero.stopped.clear(); first = "boss.mill";
        music.once(hero.player, "chapter"); seconds(20);
        assertEquals(List.of(), pieces()); assertEquals(List.of(), hero.stopped, "the music of the game may play again");
        type(); assertTrue(hero.said().contains("/music on"), hero.said());
        type("on"); seconds(3);
        assertEquals(List.of("music_disc.stal"), pieces());
        type(); assertTrue(hero.said().contains("stal") && hero.said().contains("C418"), hero.said());
    }
    @Test void aRespawnBeginsAnew() {
        begin(); first = "boss.mill"; seconds(5);
        var event = org.mockito.Mockito.mock(PlayerRespawnEvent.class);
        org.mockito.Mockito.when(event.getPlayer()).thenReturn(hero.player);
        music.onRespawn(event); seconds(5);
        assertTrue(hero.stopped.contains("music_disc.stal"));
        assertEquals(List.of("music_disc.stal", "music_disc.stal"), pieces());
    }
    @Test void theEndingHasItsOwnPiece() {
        begin(); hero.log().step(41);
        stage.crown.command().onCommand(admin(), null, "crown", new String[]{"scene", "end", "阿拾"});
        seconds(8);
        assertTrue(stage.crown.travel().ending(hero.player));
        assertTrue(pieces().contains("music.credits"), pieces().toString());
        seconds(120);
        assertFalse(stage.crown.travel().ending(hero.player));
        assertTrue(hero.stopped.contains("music.credits"));
    }
    @Test void aBeatenBossIsAnsweredWithAHorn() {
        begin(); first = "boss.mill"; seconds(4);
        first = null; hero.slays("boss_mill", "mill", List.of(hero.player)); seconds(1);
        assertEquals(List.of("music_disc.stal", "item.goat_horn.sound.4"), pieces());
    }
    @Test void aNewChapterHasItsOwnPiece() {
        begin();
        var steps = stage.crown.data().steps();
        var end = java.util.stream.IntStream.range(0, steps.size() - 1).filter(i -> steps.get(i).goal() == CrownData.Goal.TALK && !steps.get(i).chapter().equals(steps.get(i + 1).chapter())).mapToObj(steps::get).findFirst().orElseThrow();
        hero.log().step(end.number());
        hero.talkTo(end.npc()); seconds(10);
        assertTrue(pieces().contains("music_disc.creator_music_box"), pieces().toString());
    }
    @Test void anAdminLetsSomebodyListen() {
        begin(); first = "boss.mill";
        stage.crown.command().onCommand(admin(), null, "crown", new String[]{"music", "阿拾", "boss.nameless.last"}); seconds(4);
        stage.crown.command().onCommand(admin(), null, "crown", new String[]{"music", "阿拾", "stop"}); seconds(2);
        assertEquals(List.of("music_disc.relic", "music_disc.stal"), pieces());
    }
    @Test void readingTheFileAgainStartsWithTheNewOne() {
        begin(); first = "boss.mill"; seconds(4);
        music.reload(); seconds(4);
        assertEquals(List.of("music_disc.stal", "music_disc.stal"), pieces());
        stage.stop();
        assertEquals("music_disc.stal", hero.stopped.getLast());
    }
    private StoryStage.Hero admin;
    private org.bukkit.entity.Player admin() {
        if (admin == null) { admin = stage.join("管理員"); admin.allowed.add("customrpg.admin"); }
        return admin.player;
    }
}
