package com.customrpg.talents.series;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A player may spend points in two branches, and a party has all of them. Here one hero knows everything and plays at random:
 * skills on top of each other, second presses, crouching, blows, arrows, falling enemies. Nothing may break, and nothing may stay behind.
 * More games than usual: -Dmixed.games=300, a certain one: -Dmixed.first=17 -Dmixed.games=1
 */
class MixedSeriesTest {
    private static final int LENGTH = 1200, REMEMBERED = 14;
    static IntStream games() { int first = Integer.getInteger("mixed.first", 1); return IntStream.range(first, first + Integer.getInteger("mixed.games", 12)); }

    @ParameterizedTest @MethodSource("games")
    void anythingGoesTogether(int game) {
        Random luck = new Random(game * 7919L);
        TalentBranch[] all = TalentBranch.values();
        // Every second game mixes only two branches, as one player can: their skills meet much more often.
        TalentBranch first = all[luck.nextInt(all.length)], second = all[luck.nextInt(all.length)];
        List<Talent> skills = new ArrayList<>();
        for (TalentBranch branch : game % 2 == 0 ? List.of(all) : List.of(first, second)) Arena.bundled(branch).talents().values().stream().filter(t -> t.type().castable()).forEach(skills::add);
        Arena arena = Arena.of(first).master();
        Deque<String> history = new ArrayDeque<>();
        try { play(arena, luck, skills, history); }
        catch (AssertionError | RuntimeException error) {
            throw new AssertionError("game " + game + (game % 2 == 0 ? " of all branches" : " of " + first + " and " + second) + ", tick " + arena.now() + ", after " + history + ": " + error.getMessage(), error);
        }
    }
    private static void play(Arena arena, Random luck, List<Talent> skills, Deque<String> history) {
        arena.wall(-9, 9, 5, 10, 5); arena.wall(8, -6, 9, 6, 1); arena.wall(-10, -6, -9, 2, 3);
        Fighter friend = arena.friend(3, 2), boss = arena.foe(1, 7), large = arena.monster(Ravager.class, EntityType.RAVAGER, -4, 5); boss.boss = true; large.width = 1.9; large.height = 2.2;
        List<Fighter> foes = new ArrayList<>(List.of(boss, large, arena.foe(0, 3).health(4000), arena.foe(-2, 4).health(2500), arena.foe(3, 5).health(1500)));
        List<Fighter> own = List.copyOf(arena.fighters);
        List<String> recent = new ArrayList<>();
        boolean down = false; int next = 0;
        for (int t = 0; t < LENGTH; t++) {
            Fighter foe = foes.get(luck.nextInt(foes.size()));
            if (t >= next) {
                next = t + 3 + luck.nextInt(12);
                arena.hero.health = Math.max(arena.hero.health, 20 + luck.nextInt(80)); friend.health = 15 + luck.nextInt(85);
                if (luck.nextInt(8) == 0) arena.look(luck.nextInt(360), luck.nextInt(120) - 60); else arena.lookAt(luck.nextInt(7) == 0 ? friend : foe);
                arena.hero.walking(luck.nextInt(3) == 0 ? 0 : luck.nextDouble() * .3 - .15, luck.nextDouble() * .3 - .15);
                int choice = luck.nextInt(100); String told;
                if (choice < 48) {
                    String id = skills.get(luck.nextInt(skills.size())).id();
                    told = (arena.open(id) ? "again " + arena.again(id) : "cast " + arena.cast(id)) + " " + id;
                    recent.remove(id); recent.add(id); if (recent.size() > 5) recent.removeFirst();
                } else if (choice < 66 && !recent.isEmpty()) { String id = recent.get(luck.nextInt(recent.size())); told = "again " + arena.again(id) + " " + id; }
                else if (choice < 72) { down = !down; arena.crouch(down); told = down ? "crouch" : "stand up"; }
                else if (choice < 82) { arena.strike(foe); told = "strike"; }
                else if (choice < 89) { arena.blow(foe, 3 + luck.nextInt(40)); told = "blow"; }
                else if (choice < 92) { arena.arrow(foe, 1.6); told = "arrow"; }
                else if (choice < 94) { arena.press(luck.nextInt(4)); told = "key"; }
                else if (choice < 96) { arena.basic(friend, foe); told = "friend strikes"; }
                else if (choice < 99) { if (foe != boss && foe != large) arena.kill(foe); told = "kill"; }
                else { arena.fall(arena.hero); arena.tick(1); arena.hero.health = 100; told = "the hero falls"; }
                history.addLast(t + " " + told); if (history.size() > REMEMBERED) history.removeFirst();
                // Whoever fell is replaced at once.
                for (int i = 0; i < foes.size(); i++) if (foes.get(i).dead()) { double x = luck.nextDouble() * 8 - 4, z = 2 + luck.nextDouble() * 5; foes.set(i, arena.foe(x, z).health(1500 + luck.nextInt(3000))); }
            }
            arena.tick(1);
            for (Fighter one : arena.fighters) {
                if (one.removed) continue;
                String who = one == arena.hero ? "the hero" : one == friend ? "the friend" : one.body.getType().name();
                assertTrue(Double.isFinite(one.at.getX() + one.at.getY() + one.at.getZ() + one.velocity.lengthSquared()), () -> who + " is nowhere: " + one.at + " " + one.velocity);
                assertTrue(one.at.getY() > Arena.FLOOR - .01 && one.at.getY() < Arena.FLOOR + 45, () -> who + " is at height " + one.at.getY());
                assertTrue(one.velocity.length() < 6, () -> who + " is thrown with " + one.velocity);
                if (own.contains(one) || foes.contains(one)) assertFalse(!one.dead() && one.buried(), () -> who + " stands in a wall at " + one.at.toVector());
            }
        }
        history.addLast("the end");
        long over = arena.now();
        arena.crouch(false); arena.hub.cancel(arena.player); arena.hero.walking(0, 0);
        assertNull(arena.player.getVehicle(), "the hero still rides"); assertNull(arena.hub.keys(arena.player), "the keys are not back");
        arena.tick(60);
        // What a passive talent shows of its own may come back while the fight is still fresh.
        List<String> old = arena.onStage().stream().filter(effect -> Long.parseLong(effect.substring(effect.lastIndexOf(' ') + 1)) <= over).toList();
        assertEquals(List.of(), old, "effects outlive their caster"); assertTrue(arena.hub.summons().of(arena.player).isEmpty(), "summons stay behind");
        assertFalse(arena.flying(), "the hero may still fly"); assertEquals(1, arena.scale(), 1e-9); assertFalse(arena.hub.nights().holds(arena.player), "it is still night for the hero");
        assertEquals(List.of(), arena.hero.changed(), "the hero is still changed"); assertNotEquals(true, arena.hero.memory.get("Invisible"), "the hero is still hidden"); assertNotEquals(true, arena.hero.memory.get("Invulnerable"));
        arena.tick(700);
        assertEquals(0, arena.recorder.models(), () -> "models stay behind: " + arena.onStage());
        for (Fighter foe : foes) {
            if (foe.dead()) continue;
            assertTrue(foe.body.hasGravity(), "a foe still floats"); assertTrue(((Mob) foe.body).isAware(), "a foe still dreams");
            assertFalse(arena.hub.controls().held(foe.body), "a foe is still held"); assertEquals(0, arena.hub.controls().slowed(foe.body), 1e-9, "a foe is still slowed");
            assertEquals(List.of(), foe.changed(), "a foe is still changed"); assertNotEquals(true, foe.memory.get("Invisible"), "a foe is still invisible"); assertNotEquals(true, foe.memory.get("Silent"), "a foe is still silent");
            assertTrue(foe.body.getPassengers().isEmpty(), "somebody still sits on a foe"); assertNull(foe.body.getVehicle(), "a foe still rides");
        }
        assertEquals(List.of(), friend.changed(), "the friend is still changed"); assertNotEquals(true, friend.memory.get("AllowFlight"), "the friend may still fly");
        assertEquals(0, arena.fighters.stream().filter(f -> !f.removed && !f.dead() && !own.contains(f) && !foes.contains(f)).count(), "creatures stay behind");
    }
}
