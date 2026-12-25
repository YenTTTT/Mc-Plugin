package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena.Fighter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** What every skill of a bundled weapon has to keep. */
class WeaponArtsTest {
    static Stream<String> armed() { ArtStage stage = new ArtStage(); return stage.weapons.getWeaponKeys().stream().filter(id -> stage.weapon(id).art() != null).sorted(); }

    @ParameterizedTest @MethodSource("armed") void dealsWhatItSaysAndEndsCleanly(String id) {
        ArtStage stage = new ArtStage(); var arena = stage.arena;
        Fighter foe = arena.foe(0, 2.8), other = arena.foe(1, 3.6), friend = arena.friend(.7, 1.6);
        for (Fighter each : List.of(foe, other)) each.health(1e6);
        arena.lookAt(foe); double health = arena.hero.health;
        assertTrue(stage.perform(id), "it finds its target"); arena.tick(260);
        double power = stage.weapon(id).art().skill().power(1);
        // A skill that pulls enemies together may give the full share to either of them, but never to both.
        double most = Math.max(foe.taken(), other.taken()), least = Math.min(foe.taken(), other.taken());
        assertEquals(power, most, power * .2 + 1e-9, () -> "hits " + foe.hits + " and " + other.hits);
        assertTrue(power == 0 || least < most, "the second one takes less");
        assertEquals(0, friend.taken(), "friends are safe");
        assertTrue(arena.hero.health >= health * .85, "it does not cost more than it says");
        assertEquals(List.of(), arena.recorder.failures); assertEquals(Set.of(), new TreeSet<>(arena.recorder.unknown), "sounds, blocks and items that exist");
        assertEquals(0, arena.rejectedModels, "models fit the limits"); assertEquals(0, arena.refused, "no effect is turned away");
        assertEquals(0, arena.vfx.stats().active(), "nothing stays behind");
    }
    @ParameterizedTest @MethodSource("armed") void stopsAtOnce(String id) {
        ArtStage stage = new ArtStage(); var arena = stage.arena; Fighter foe = arena.foe(0, 4).health(1e6); arena.lookAt(foe);
        stage.perform(id); arena.tick(5); arena.hub.cancel(arena.player); double before = foe.taken(); arena.tick(3);
        assertEquals(0, arena.vfx.stats().active()); arena.tick(120); assertEquals(before, foe.taken());
    }
    @ParameterizedTest @MethodSource("armed") void worksWithNobodyAround(String id) {
        ArtStage stage = new ArtStage(); stage.arena.look(0, 35); stage.perform(id); stage.arena.tick(260);
        assertEquals(List.of(), stage.arena.recorder.failures); assertEquals(0, stage.arena.vfx.stats().active());
    }
    @Test void theSilentBulletGivesTheFirstItMeetsAllOfItAlsoBesideTheCrosshair() {
        ArtStage stage = new ArtStage(); Fighter near = stage.arena.foe(-.8, 6), behind = stage.arena.foe(-.8, 9); stage.arena.look(0, 0);
        assertTrue(stage.perform("gun_silent")); stage.arena.tick(40);
        double power = stage.weapon("gun_silent").art().skill().power(1); assertEquals(power, near.taken(), 1e-9); assertEquals(power * .6, behind.taken(), 1e-9);
    }
    @Test void theOldLampMakesThemForgetAgainAndAgain() {
        ArtStage stage = new ArtStage(); var arena = stage.arena; Fighter one = arena.monster(org.bukkit.entity.Husk.class, org.bukkit.entity.EntityType.HUSK, 0, 4).health(1e6), boss = arena.monster(org.bukkit.entity.Warden.class, org.bukkit.entity.EntityType.WARDEN, 3, 3).health(1e6);
        assertTrue(stage.perform("relic_nameless"));
        for (int second = 0; second < 4; second++) {
            one.memory.put("Target", arena.player); boss.memory.put("Target", arena.player); arena.tick(20);
            assertNull(one.memory.get("Target"), "second " + second); assertNotNull(boss.memory.get("Target"), "bosses do not forget");
        }
    }
    /** Skills that need somebody under the crosshair say how far that may be, and it is true. */
    @ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(strings = {"relic_dwarf", "relic_golem", "relic_dark_elf", "tax_sword", "usher_scepter", "gun_bell", "lookout_dagger", "mist_fang", "relic_beast"})
    void reachesAsFarAsTheTextSays(String id) {
        ArtStage stage = new ArtStage(); var said = java.util.regex.Pattern.compile("(\\d+) 格內").matcher(String.join(" ", stage.weapon(id).art().text()));
        assertTrue(said.find(), id); int range = Integer.parseInt(said.group(1));
        Fighter foe = stage.arena.foe(0, range + 1); stage.arena.lookAt(foe); assertFalse(stage.perform(id), "too far");
        foe.at.setZ(range - .5); stage.arena.lookAt(foe); assertTrue(stage.perform(id), "near enough"); stage.arena.tick(40); assertTrue(foe.taken() > 0);
    }
    @Test void everythingIsInTheGuideAndEverySpecialWeaponHasASkillOfItsOwn() throws Exception {
        String guide = java.nio.file.Files.readString(java.nio.file.Path.of("docs/WEAPONS.md")); ArtStage stage = new ArtStage();
        for (String type : stage.arts.types()) assertTrue(guide.contains("`" + type + "`"), type);
        for (var kind : com.customrpg.items.weapon.EffectKind.values()) assertTrue(guide.contains("`" + kind.name().toLowerCase(Locale.ROOT) + "`"), kind.name());
        Set<String> used = new HashSet<>();
        for (String id : stage.weapons.getWeaponKeys()) {
            var art = stage.weapon(id).art();
            assertEquals(id.startsWith("star_") && !id.startsWith("star_iron_"), art == null, id);
            if (art != null) assertTrue(used.add(art.type()), () -> art.type() + " twice");
        }
        assertEquals(stage.arts.types(), new TreeSet<>(used));
    }
}
