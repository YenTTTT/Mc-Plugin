package com.customrpg.items.weapon.art;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

/** What every skill of a bundled weapon and its second press have to keep. -Dweapons=id,id checks only those. */
class WeaponArtsTest {
    /** Longer than any skill with its second press lasts. */
    private static final int WATCH = 320;
    /** When somebody may press again, in ticks after the first press. */
    private static final int[] MOMENTS = {3, 6, 10, 14, 18, 22, 26, 30, 35, 40, 50, 60, 80, 100, 120};
    static List<String> armed() { return ArtStage.armed(); }
    static List<String> answered() { ArtStage stage = new ArtStage(); return armed().stream().filter(id -> stage.weapon(id).art().again() != null).toList(); }

    /** The main enemy, a second one beside him and a friend right between them. */
    private static final class Scene {
        final ArtStage stage = new ArtStage(); final Arena arena = stage.arena; final String id;
        final Fighter foe = arena.foe(0, 2.8), other = arena.foe(1, 3.6), friend = arena.friend(.7, 1.6);
        int pressed;
        Scene(String id) { this.id = id; for (Fighter each : List.of(foe, other)) each.health(1e6); arena.lookAt(foe); }
        /** Goes on after the cast. Presses whenever the test asks for it and something is offered; the holder looks at the main enemy and may keep striking him. */
        Scene play(IntPredicate press, boolean fights) {
            assertTrue(stage.perform(id), () -> "it finds its target: " + arena.messages);
            for (int i = 1; i <= WATCH; i++) {
                arena.tick(1);
                if (fights && i % 12 == 6) { arena.lookAt(foe); arena.strike(foe); }
                if (press.test(i) && stage.open(id)) { arena.lookAt(foe); assertTrue(stage.again(id)); pressed++; }
            }
            return this;
        }
        /** Friends are safe, nothing breaks, nothing stays. */
        Scene clean(String how) {
            assertEquals(0, friend.taken(), how + ": friends are safe");
            assertEquals(List.of(), arena.recorder.failures, how); assertEquals(Set.of(), new TreeSet<>(arena.recorder.unknown), how + ": sounds, blocks and items that exist");
            assertEquals(List.of(), arena.faults, how);
            assertEquals(0, arena.rejectedModels, how + ": models fit the limits"); assertEquals(0, arena.refused, () -> how + ": no effect is turned away " + arena.refusals);
            assertEquals(List.of(), arena.onStage(), how + ": nothing stays behind"); assertEquals(0, arena.recorder.models(), how); assertFalse(stage.open(id), how + ": the offer ends");
            assertEquals(List.of(), arena.hero.changed(), how + ": the holder is as before"); assertFalse(arena.flying(), how); assertTrue(arena.hub.summons().of(arena.player).isEmpty(), how);
            return this;
        }
        double most() { return Math.max(foe.taken(), other.taken()); }
        double least() { return Math.min(foe.taken(), other.taken()); }
    }

    @ParameterizedTest @MethodSource("armed") void dealsWhatItSaysAndEndsCleanly(String id) {
        Scene scene = new Scene(id); double health = scene.arena.hero.health;
        scene.play(i -> false, false).clean("nobody presses again");
        double power = scene.stage.weapon(id).art().skill().power(1);
        // A skill that pulls enemies together may give the full share to either of them, but never to both.
        assertEquals(power, scene.most(), power * .2 + 1e-9, () -> "hits " + scene.foe.hits + " and " + scene.other.hits);
        assertTrue(power == 0 || scene.least() < scene.most(), "the second one takes less");
        assertTrue(scene.arena.hero.health >= health * .85, "it does not cost more than it says");
    }
    /** Whoever plays well gets what both texts promise, and nobody gets more: pressed once at any moment or at every chance, while striking or not. */
    @ParameterizedTest @MethodSource("answered") void theSecondPressIsWorthWhatItSays(String id) {
        Map<String, Double> dealt = new LinkedHashMap<>(); int pressed = 0; double promised = 0;
        Map<String, IntPredicate> ways = new LinkedHashMap<>();
        for (int moment : MOMENTS) ways.put("at " + moment, i -> i == moment);
        for (int apart : new int[]{1, 5, 10, 20}) ways.put("every " + apart, i -> i % apart == 0);
        for (var way : ways.entrySet()) for (boolean fights : new boolean[]{false, true}) {
            if (fights && way.getKey().startsWith("at") && Integer.parseInt(way.getKey().substring(3)) % 20 != 0) continue;
            String how = way.getKey() + (fights ? " while striking" : ""); Scene scene = new Scene(id).play(way.getValue(), fights);
            if (scene.pressed == 0) continue;
            scene.clean(how); pressed++; dealt.put(how, scene.most());
            var art = scene.stage.weapon(id).art(); promised = art.skill().power(1) + art.again().power(1);
            assertTrue(promised == 0 || scene.least() < scene.most(), how + ": the second one takes less");
        }
        assertTrue(pressed > 0, "nobody is ever offered the second press");
        double best = Collections.max(dealt.values()), all = promised;
        assertTrue(best <= all * 1.25 + 1e-9, () -> "more than the " + all + " it promises: " + dealt);
        assertTrue(best >= all * .75 - 1e-9, () -> "nobody reaches the " + all + " it promises: " + dealt);
    }
    @ParameterizedTest @MethodSource("armed") void stopsAtOnce(String id) {
        for (int press : new int[]{0, 4, 15, 30, 45}) {
            Scene scene = new Scene(id); Arena arena = scene.arena; scene.foe.at.setZ(4); arena.lookAt(scene.foe);
            scene.stage.perform(id); arena.tick(press); if (press > 0 && !scene.stage.again(id)) continue;
            arena.tick(5); arena.hub.cancel(arena.player); double before = scene.foe.taken(); arena.tick(3);
            assertEquals(List.of(), arena.onStage(), "pressed at " + press); arena.tick(120); assertEquals(before, scene.foe.taken(), "pressed at " + press); assertFalse(scene.stage.open(id));
            assertEquals(List.of(), arena.hero.changed()); assertFalse(arena.flying());
        }
    }
    @ParameterizedTest @MethodSource("armed") void worksWithNobodyAround(String id) {
        for (int press : new int[]{0, 6, 25}) {
            ArtStage stage = new ArtStage(); stage.arena.look(0, 35); stage.perform(id);
            for (int i = 1; i <= WATCH; i++) { stage.arena.tick(1); if (press > 0 && i % press == 0) stage.again(id); }
            assertEquals(List.of(), stage.arena.recorder.failures); assertEquals(List.of(), stage.arena.faults); assertEquals(List.of(), stage.arena.onStage());
        }
    }
    /** What dies, or stands behind a wall, or cannot be moved does not break anything. */
    @ParameterizedTest @MethodSource("armed") void worksOnBossesAndOnTheDying(String id) {
        for (int press : new int[]{6, 20, 40}) {
            ArtStage stage = new ArtStage(); Arena arena = stage.arena; Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3).health(1e6), doomed = arena.foe(1.2, 3.2); boss.boss = true; arena.lookAt(boss);
            assertTrue(stage.perform(id), () -> "" + arena.messages);
            for (int i = 1; i <= WATCH; i++) { arena.tick(1); if (i == press - 2 && !doomed.dead()) arena.kill(doomed); if (i % press == 0) { arena.lookAt(boss); stage.again(id); } }
            double power = stage.weapon(id).art().skill().power(1); assertTrue(power == 0 || boss.taken() >= power * .5, () -> "a boss takes only " + boss.taken() + " of " + power);
            assertEquals(List.of(), arena.recorder.failures); assertEquals(List.of(), arena.faults); assertEquals(List.of(), arena.onStage());
        }
    }
    @ParameterizedTest @MethodSource("armed") void isWrittenSoThatEverybodyUnderstandsIt(String id) {
        ArtStage stage = new ArtStage(); var art = stage.weapon(id).art(); assertNotNull(art.again(), "a second press");
        for (Talent skill : List.of(art.skill(), art.again())) {
            assertTrue(Kinds.ALL.contains(skill.kind()), skill.id() + " kind " + skill.kind()); assertTrue(skill.name().length() <= 7, skill.name() + " is too long for the line above the hotbar");
            assertTrue(skill.text().size() <= 3, skill.id() + " needs too many lines"); String all = String.join(" ", skill.text());
            for (String line : skill.text()) assertTrue(line.replaceAll("\\{[^}]*}", "00").length() <= 36, skill.id() + ": a line is too long: " + line);
            assertEquals(skill.power(1) > 0, all.contains("{power%}"), skill.id() + ": the text says the damage, and only then");
            for (String key : skill.values().keySet()) assertTrue(all.contains("{" + key) || art.skill().values().containsKey(key), skill.id() + " never says what " + key + " is");
        }
        assertNotEquals(art.skill().kind(), art.again().kind(), "the second press is something else");
    }

    // ---- all of them together

    /** Two skills of one kind of weapon are never played the same way, and no two weapons share a skill or a name. */
    @Test void noTwoWeaponsOfOneKindPlayTheSame() {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("weapons", "").isBlank(), "only some weapons are looked at");
        ArtStage stage = new ArtStage(); Map<String, String> kinds = new HashMap<>(), names = new HashMap<>(); Set<String> used = new TreeSet<>(); List<String> wrong = new ArrayList<>();
        for (String id : new TreeSet<>(stage.weapons.getWeaponKeys())) {
            var weapon = stage.weapon(id); var art = weapon.art();
            if (art == null) { wrong.add(id + " has no skill"); continue; }
            if (!used.add(art.type())) wrong.add(art.type() + " twice");
            String same = kinds.put(weapon.getCategory() + art.skill().kind(), id); if (same != null) wrong.add(id + " and " + same + " are both " + art.skill().kind());
            for (Talent skill : art.again() == null ? List.of(art.skill()) : List.of(art.skill(), art.again())) { same = names.put(skill.name(), id); if (same != null) wrong.add(id + " and " + same + " are both called " + skill.name()); }
        }
        assertEquals(List.of(), wrong); assertEquals(stage.arts.types(), used, "nothing is left over");
    }
    @Test void theSilentBulletGivesTheFirstItMeetsAllOfItAlsoBesideTheCrosshair() {
        ArtStage stage = new ArtStage(); Fighter near = stage.arena.foe(-.8, 6), behind = stage.arena.foe(-.8, 9); stage.arena.look(0, 0);
        assertTrue(stage.perform("gun_silent")); stage.arena.tick(40);
        double power = stage.weapon("gun_silent").art().skill().power(1); assertEquals(power, near.taken(), 1e-9); assertEquals(power * .6, behind.taken(), 1e-9);
    }
    @Test void theOldLampMakesThemForgetAgainAndAgain() {
        ArtStage stage = new ArtStage(); var arena = stage.arena; Fighter one = arena.monster(Husk.class, EntityType.HUSK, 0, 4).health(1e6), boss = arena.monster(Warden.class, EntityType.WARDEN, 2, 4).health(1e6); boss.boss = true;
        assertTrue(stage.perform("relic_nameless"));
        for (int second = 0; second < 4; second++) {
            one.memory.put("Target", arena.player); boss.memory.put("Target", arena.player); arena.tick(20);
            assertNull(one.memory.get("Target"), "second " + second); assertNotNull(boss.memory.get("Target"), "bosses do not forget");
        }
    }
    /** Skills that need somebody under the crosshair say how far that may be, and it is true. */
    @Test void reachesAsFarAsTheTextSays() {
        ArtStage stage = new ArtStage(); stage.arena.look(0, 0);
        assertAll(armed().stream().filter(id -> { stage.arena.messages.clear(); return String.join(" ", stage.weapon(id).art().text()).matches(".*\\d+ 格內.*") && !stage.perform(id) && stage.arena.messages.toString().contains("看得見的敵人"); })
                .map(id -> () -> reachesAsFarAsItSays(id)));
    }
    private static void reachesAsFarAsItSays(String id) {
        ArtStage stage = new ArtStage(); var said = java.util.regex.Pattern.compile("(\\d+) 格內").matcher(String.join(" ", stage.weapon(id).art().text()));
        assertTrue(said.find(), id); int range = Integer.parseInt(said.group(1));
        Fighter foe = stage.arena.foe(0, range + 1).health(1e6); stage.arena.lookAt(foe); stage.perform(id); stage.arena.tick(WATCH); assertEquals(0, foe.taken(), id + " reaches further than it says");
        stage = new ArtStage(); foe = stage.arena.foe(0, range - .5).health(1e6); stage.arena.lookAt(foe); assertTrue(stage.perform(id), id + " does not reach as far as it says"); stage.arena.tick(WATCH); assertTrue(foe.taken() > 0, id);
    }
}
