package com.customrpg.talents.series.chicken;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.talents.runtime.Summons.Summon;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What the flock promises: it hatches, eats, grows, pecks within reason, is thrown at people, and goes home. */
class ChickenSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.CHICKEN); }
    /** A beginner: only these talents, each at its first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.CHICKEN, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static ChickenSeries series(Arena arena) { return (ChickenSeries) arena.hub.of(TalentBranch.CHICKEN); }
    private static Flock flock(Arena arena) { return series(arena).flock(arena.player); }
    private static List<Summon> birds(Arena arena, Player player) { return arena.hub.summons().of(player); }
    private static double value(Arena arena, String talent, String key) { return arena.tree.talent(talent).value(key, 3); }
    private static double power(Arena arena, String talent) { return arena.tree.talent(talent).power(3); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    /** Hits somebody far away until this many chicks are there. */
    private static void raise(Arena arena, int chicks) {
        Fighter dummy = arena.foe(0, 60);
        for (int i = 0; i < chicks * 5 && flock(arena).birds.size() < chicks; i++) { arena.basic(dummy); arena.tick(1); }
        assertEquals(chicks, flock(arena).birds.size());
        dummy.removed = true; dummy.health = 0;
        arena.tick(2);
    }

    @Test void weaponHitsHatchChicksAndAFullCoopRaisesHens() {
        Arena arena = beginner("chicken_egg");
        Fighter dummy = arena.foe(0, 60);
        for (int i = 0; i < 4; i++) { arena.basic(dummy); arena.tick(1); }
        assertTrue(flock(arena).birds.isEmpty());
        arena.basic(dummy); arena.tick(1);
        assertEquals("§e小雞 1", series(arena).gauge(arena.player));
        for (int i = 0; i < 11 * 5; i++) { arena.basic(dummy); arena.tick(1); }
        assertEquals("§e小雞 12", series(arena).gauge(arena.player));
        for (int i = 0; i < 5; i++) { arena.basic(dummy); arena.tick(1); }
        assertEquals("§e小雞 11 §6母雞 1", series(arena).gauge(arena.player), "no room: the oldest grows up instead");
        assertEquals(0, dummy.taken(), LITTLE, "hatching does not hurt anybody");

        Arena stranger = beginner();
        Fighter other = stranger.foe(0, 3);
        for (int i = 0; i < 20; i++) { stranger.basic(other); stranger.tick(1); }
        assertTrue(flock(stranger).birds.isEmpty(), "no talent, no poultry");
        unharmed(arena);
    }

    @Test void everyThirdEggIsAlive() {
        Arena arena = beginner("chicken_egg");
        Fighter foe = arena.foe(0, 8);
        for (int i = 1; i <= 6; i++) {
            arena.lookAt(foe);
            assertTrue(arena.cast("chicken_egg"));
            arena.tick(20);
            assertEquals(i / 3, flock(arena).birds.size(), "after egg " + i);
        }
        // A miss hatches as well.
        arena.look(180, 10);
        for (int i = 0; i < 3; i++) { assertTrue(arena.cast("chicken_egg")); arena.tick(55); }
        assertEquals(3, flock(arena).birds.size());
        unharmed(arena);
    }

    @Test void aFlockPecksTheEggedOneHarderButNeverWithoutLimit() {
        Arena arena = beginner("chicken_egg");
        raise(arena, 12);
        Fighter foe = arena.foe(0, 4);
        arena.tick(60); foe.hits.clear();
        arena.tick(100);
        double plain = foe.taken() / 5;
        assertTrue(plain > .04 && plain <= .1 + LITTLE, "twelve chicks peck for " + plain + " a second");
        arena.lookAt(foe);
        assertTrue(arena.cast("chicken_egg")); arena.tick(14); foe.hits.clear();
        arena.tick(60);
        assertTrue(foe.taken() / 3 > plain * 1.6, "a fried egg on the head is an invitation");

        Arena crowd = arena();
        raise(crowd, 40);
        for (Flock.Bird bird : flock(crowd).birds) bird.hen = true;
        Fighter boss = crowd.foe(0, 4); boss.boss = true; boss.width = 2; boss.height = 3.5;
        crowd.lookAt(boss);
        crowd.cast("chicken_dawn"); crowd.tick(50); crowd.cast("chicken_egg"); crowd.tick(20); boss.hits.clear();
        crowd.tick(60);
        assertTrue(boss.taken() > .5 && boss.taken() / 3 <= .35 + .03, "forty excited hens peck for " + boss.taken() / 3 + " a second");
        unharmed(crowd);
    }

    @Test void grainTurnsChicksIntoHens() {
        Arena arena = arena();
        raise(arena, 6);
        arena.look(0, 20);
        assertTrue(arena.cast("chicken_feed"));
        arena.tick(130);
        assertEquals((int) value(arena, "chicken_feed", "meals"), flock(arena).hens());
        assertEquals(6, flock(arena).birds.size());

        Arena empty = arena();
        empty.look(0, 20);
        assertTrue(empty.cast("chicken_feed"));
        empty.tick(130);
        assertTrue(flock(empty).birds.size() >= 2, "without a flock the smell brings one");
        unharmed(arena);
    }

    @Test void theChargeIsWorthWhatRunsInItAndSpendsIt() {
        Arena alone = arena();
        Fighter foe = alone.foe(0, 6);
        assertTrue(alone.cast("chicken_stampede")); alone.tick(60);
        double power = power(alone, "chicken_stampede");
        assertEquals(power * .4, foe.taken(), .01, "the rooster comes even without troops");

        Arena arena = arena();
        raise(arena, 14);
        Fighter boss = arena.foe(0, 6), friend = arena.friend(.5, 5), behind = arena.foe(0, 11);
        boss.boss = true; boss.width = 2; boss.height = 3.5;
        arena.wall(-5, 8, 5, 9, 4);
        assertTrue(arena.cast("chicken_stampede")); arena.tick(70);
        double talents = boss.taken(DamagePool.TALENT);
        assertTrue(talents >= power - .01 && talents < power * 1.3, "six ranks and nothing much else: " + talents);
        assertEquals(0, friend.taken(), LITTLE);
        assertEquals(0, behind.taken(DamagePool.TALENT), LITTLE, "chickens do not run through walls");
        assertEquals(2, flock(arena).birds.size(), "twelve went home");

        // Hens pay first and come back as chicks.
        Arena hens = arena();
        raise(hens, 8);
        for (Flock.Bird bird : flock(hens).birds) bird.hen = true;
        assertTrue(hens.cast("chicken_stampede")); hens.tick(70);
        assertEquals(0, flock(hens).hens());
        assertEquals(4, flock(hens).birds.size());
        unharmed(arena);
    }

    @Test void theNestPushesOutGuardsAndHoldsAGrudge() {
        Arena arena = arena();
        Fighter close = arena.foe(1, 1), thug = arena.foe(0, 5), friend = arena.friend(-1, 0);
        assertTrue(arena.cast("chicken_nest"));
        arena.tick(ChickenVfx.Brood.LAND + 8);
        assertTrue(Math.hypot(close.at.getX(), close.at.getZ()) > 2.2, "out of the nest");
        thug.at = new Location(arena.world, 0, Arena.FLOOR, 5); close.at = new Location(arena.world, 3.5, Arena.FLOOR, 0);
        close.hits.clear(); thug.hits.clear();
        arena.hurt(thug, 5);
        arena.tick(60);
        assertTrue(thug.taken() > 0, "whoever hit somebody in the nest is pecked");
        assertEquals(0, close.taken(), LITTLE);
        assertEquals(0, friend.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void bothYolksGoToWhoeverNeedsThem() {
        Arena arena = arena();
        arena.hero.health = 50;
        assertTrue(arena.cast("chicken_supply")); arena.tick(45);
        assertEquals(50 + 200 * value(arena, "chicken_supply", "heal"), arena.hero.health, .2);
        assertEquals(200 * value(arena, "chicken_supply", "shell"), arena.hero.absorption, .2);

        Arena pair = arena();
        Fighter friend = pair.friend(3, 0);
        pair.hero.health = friend.health = 50;
        assertTrue(pair.cast("chicken_supply")); pair.tick(45);
        assertEquals(50 + 100 * value(pair, "chicken_supply", "heal"), friend.health, .2);
        assertEquals(pair.hero.health, friend.health, .2);
        unharmed(pair);
    }

    // ---- the capsule machine

    private static final String GACHA = "chicken_gacha";
    /** Puts a coin in and stops the reel by hand on this egg. The last few ticks before it opens are still to come. */
    private static void turn(Arena arena, Prize wanted) {
        assertTrue(arena.cast(GACHA));
        arena.tick(GachaVfx.Machine.LAND + 1);
        for (int i = 0; i < GachaVfx.Machine.SLOT * 5 && series(arena).shown(arena.player) != wanted; i++) arena.tick(1);
        assertEquals(wanted, series(arena).shown(arena.player), "every egg comes by once");
        arena.tick(2);
        assertTrue(arena.again(GACHA));
        assertEquals(wanted, series(arena).shown(arena.player), "it stops on what was to be seen");
        assertFalse(arena.open(GACHA), "one press is enough");
    }
    private static void draw(Arena arena, Prize wanted) { turn(arena, wanted); arena.tick(GachaVfx.Machine.HATCH); }
    private static Fighter boss(Arena arena, double x, double z) { Fighter boss = arena.foe(x, z); boss.boss = true; boss.width = 2; boss.height = 3.5; return boss; }
    /** Nothing is left of any prize: no state, no machine, no crazy hens. */
    private static void over(Arena arena) {
        assertNull(series(arena).shown(arena.player));
        assertNull(flock(arena).rampage);
        String bar = series(arena).gauge(arena.player);
        assertTrue(bar == null || !bar.contains("蛋") && !bar.contains("辣") && !bar.contains("暴走"), bar);
        unharmed(arena);
    }

    @Test void theMachineNeverRepeatsItselfAndIsFairAfterAQuietEgg() {
        assertEquals(5, Prize.reel(null).size());
        for (Prize last : Prize.values()) assertFalse(Prize.reel(last).contains(last));
        for (Prize quiet : List.of(Prize.GOLD, Prize.DUD)) assertEquals(List.of(Prize.DIVE, Prize.CHILI, Prize.RAMPAGE), Prize.reel(quiet));
        Map<Prize, Integer> drawn = new EnumMap<>(Prize.class);
        for (int i = 0; i < 1000; i++) drawn.merge(Prize.draw(Prize.reel(null), i / 1000.0), 1, Integer::sum);
        assertEquals(Map.of(Prize.DIVE, 250, Prize.CHILI, 250, Prize.GOLD, 250, Prize.RAMPAGE, 150, Prize.DUD, 100), drawn);

        Arena arena = arena();
        arena.look(0, 10);
        Prize last = null; Set<Prize> seen = EnumSet.noneOf(Prize.class);
        for (int i = 0; i < 14; i++) {
            List<Prize> allowed = Prize.reel(last);
            assertTrue(arena.cast(GACHA));
            Prize shown = null;
            for (int t = 0; t < GachaVfx.Machine.LAND + GachaVfx.Machine.SLOT * GachaVfx.Machine.SLOTS + 2; t++) {
                shown = series(arena).shown(arena.player);
                assertTrue(allowed.contains(shown), shown + " after " + last);
                arena.tick(1);
            }
            assertFalse(arena.open(GACHA), "it stopped by itself");
            last = shown; seen.add(shown);
            // Neither death nor a town makes her forget.
            arena.hub.cancel(arena.player); arena.tick(2);
        }
        assertTrue(seen.size() >= 4, "only " + seen);
        over(arena);
    }

    @Test void theDivineHenHurtsTwiceAndLeavesChicks() {
        Arena arena = arena();
        Fighter boss = boss(arena, 0, 8);
        arena.look(0, 11);
        draw(arena, Prize.DIVE);
        arena.tick(ChickenVfx.Descent.LAND - 2);
        assertEquals(0, boss.taken(), LITTLE, "first only a shadow");
        arena.tick(4);
        assertEquals(power(arena, GACHA) * .6, boss.taken(), .01);
        boss.at = new Location(arena.world, 0, Arena.FLOOR, 8); boss.velocity.zero();
        arena.tick(ChickenVfx.Descent.BURST - ChickenVfx.Descent.LAND + 1);
        assertEquals(power(arena, GACHA), boss.taken(DamagePool.ULTIMATE), .01);
        assertEquals(8, flock(arena).birds.size());
        over(arena);

        // Nobody has to look at the ground for it.
        Arena sky = arena();
        Fighter foe = sky.foe(5, 6);
        sky.look(0, -60);
        draw(sky, Prize.DIVE); sky.tick(ChickenVfx.Descent.LAND + 2);
        assertEquals(power(sky, GACHA) * .6, foe.taken(), .01);
    }

    @Test void theChiliChickenBurnsWhatYouLookAt() {
        Arena arena = arena();
        Fighter boss = boss(arena, 0, 6), aside = arena.foe(6, 0), friend = arena.friend(0, 3);
        double power = power(arena, GACHA);
        arena.lookAt(boss);
        draw(arena, Prize.CHILI);
        assertEquals(0, boss.taken(), LITTLE);
        arena.tick(GachaVfx.Chili.BITE + 60);
        assertTrue(series(arena).gauge(arena.player).contains("辣椒雞 3"), series(arena).gauge(arena.player));
        assertEquals(power / 2, boss.taken(), power * .06);
        assertEquals(0, aside.taken(), LITTLE);
        // Turning the head turns the fire.
        double before = boss.taken();
        arena.lookAt(aside); arena.tick(40);
        assertEquals(before, boss.taken(), power * .05); assertTrue(aside.taken() > power * .3);
        arena.lookAt(boss); arena.tick(30);
        assertEquals(power * (2 / 3.0 + .15), boss.taken(DamagePool.ULTIMATE), power * .1, "the last breath is the biggest");
        assertEquals(0, friend.taken(), LITTLE);
        over(arena);

        Arena walled = arena();
        Fighter hidden = walled.foe(0, 6);
        walled.wall(-5, 4, 5, 4.6, 4);
        walled.look(0, 0);
        draw(walled, Prize.CHILI); walled.tick(150);
        assertEquals(0, hidden.taken(DamagePool.ULTIMATE), LITTLE);
    }

    @Test void theGoldenEggFeedsEverybody() {
        Arena arena = arena();
        Fighter near = arena.friend(4, 0), edge = arena.friend(0, 15), far = arena.friend(0, 20), foe = arena.foe(0, 5);
        for (Fighter one : List.of(arena.hero, near, edge, far)) one.health = 40;
        draw(arena, Prize.GOLD); arena.tick(GachaVfx.Rain.BURST + 2);
        for (Fighter one : List.of(arena.hero, near, edge)) {
            assertEquals(40 + 100 * value(arena, GACHA, "heal"), one.health, .01);
            assertEquals(100 * value(arena, GACHA, "shell"), one.absorption, .01);
        }
        assertEquals(40, far.health, .01); assertEquals(0, far.absorption, .01);
        assertEquals(0, foe.taken(DamagePool.ULTIMATE), LITTLE);
        arena.tick(20);
        assertEquals(12 + 28, flock(arena).birds.size(), "a full coop");
        arena.tick(200);
        assertEquals(0, arena.hero.absorption, .01, "the shell does not last for ever");
        over(arena);
    }

    @Test void inARampageTheFlockTakesWhomYouLookAt() {
        Arena arena = arena();
        Fighter boss = boss(arena, 0, 6), other = arena.foe(7, 4), friend = arena.friend(-3, 2);
        double power = power(arena, GACHA);
        arena.lookAt(boss);
        draw(arena, Prize.RAMPAGE);
        arena.tick(80);
        assertEquals(40, flock(arena).birds.size());
        double first = boss.taken(DamagePool.ULTIMATE), second = other.taken(DamagePool.ULTIMATE);
        assertTrue(first > second * 1.5, first + " and " + second);
        arena.lookAt(other); arena.tick(20);
        double from = boss.taken(), to = other.taken();
        arena.tick(50);
        assertTrue(other.taken() - to > (boss.taken() - from) * 1.5, "they follow your eyes");
        arena.tick(15);
        assertEquals(0, friend.taken() + arena.hero.taken(), LITTLE);
        over(arena);
        // Afterwards they are ordinary chickens again, paid by nobody's ultimate.
        double paid = boss.taken(DamagePool.ULTIMATE) + other.taken(DamagePool.ULTIMATE);
        arena.tick(60);
        assertEquals(paid, boss.taken(DamagePool.ULTIMATE) + other.taken(DamagePool.ULTIMATE), LITTLE);
        assertTrue(boss.taken(DamagePool.PROC) + other.taken(DamagePool.PROC) > 0);
        assertTrue(Math.max(boss.taken(DamagePool.ULTIMATE), other.taken(DamagePool.ULTIMATE)) <= power * 1.3);
    }

    @Test void everyEggThatHurtsIsWorthTheSameAgainstOneEnemy() {
        for (boolean coop : new boolean[]{true, false}) for (Prize prize : List.of(Prize.DIVE, Prize.CHILI, Prize.RAMPAGE)) for (int crowd : new int[]{1, 3}) {
            Arena arena = arena();
            if (!coop) arena.talents.getPlayerTalents(arena.player).setTalentLevel("chicken_coop", 0);
            Fighter foe = boss(arena, 0, 5);
            if (crowd == 3) { arena.foe(2.6, 6); arena.foe(-2.6, 6.5); }
            arena.lookAt(foe);
            draw(arena, prize);
            for (int t = 0; t < 200; t++) { arena.lookAt(foe); if (t % 12 == 0) arena.strike(foe); arena.tick(1); }
            double dealt = foe.taken(DamagePool.ULTIMATE) / power(arena, GACHA);
            assertTrue(dealt > (crowd == 1 ? .8 : .6) && dealt < 1.3, prize + " is worth " + dealt + " of its power, coop " + coop);
            over(arena);
        }
    }

    @Test void anEmptyEggGivesTheCoinBack() {
        Arena arena = arena();
        var skills = mock(com.customrpg.managers.TalentSkillManager.class); var mana = mock(com.customrpg.managers.ManaManager.class);
        when(arena.plugin.getTalentSkillManager()).thenReturn(skills); when(arena.plugin.getManaManager()).thenReturn(mana);
        when(skills.remaining(arena.player, GACHA)).thenReturn(77_000L);
        Fighter foe = arena.foe(0, 5);
        draw(arena, Prize.DUD); arena.tick(1);
        verify(skills).reduceCooldown(arena.player, GACHA, 72.0);
        verify(mana).restoreMana(arena.player, arena.tree.talent(GACHA).mana());
        arena.tick(80);
        assertEquals(0, foe.taken(), LITTLE); assertTrue(flock(arena).birds.isEmpty());
        assertEquals(0, arena.vfx.stats().active(), "she has gone home");
        over(arena);
        assertEquals(List.of(Prize.DIVE, Prize.CHILI, Prize.RAMPAGE), Prize.reel(Prize.DUD));
        assertTrue(arena.cast(GACHA)); arena.tick(4);
        assertNotEquals(Prize.DUD, series(arena).shown(arena.player));
    }

    @Test void whateverCutsItOffNothingKeepsRunning() {
        for (Prize prize : Prize.values()) for (int wait : new int[]{0, GachaVfx.Machine.HATCH + 30}) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 5);
            arena.lookAt(foe);
            turn(arena, prize); arena.tick(wait);
            arena.hub.cancel(arena.player);
            foe.hits.clear();
            arena.tick(120);
            assertEquals(0, foe.taken(), LITTLE, prize + " goes on after " + wait);
            assertEquals(0, arena.recorder.models(), prize + " leaves something behind");
            assertTrue(birds(arena, arena.player).isEmpty());
            over(arena);
        }
        // Before it stopped as well; and dying is no way around the rule against repeats.
        Arena arena = arena();
        arena.look(0, 10);
        draw(arena, Prize.CHILI);
        arena.hub.cancel(arena.player);
        assertTrue(arena.cast(GACHA)); arena.tick(12);
        for (int i = 0; i < 20; i++) { assertNotEquals(Prize.CHILI, series(arena).shown(arena.player)); arena.tick(1); }
        arena.hub.cancel(arena.player); arena.tick(5);
        assertFalse(arena.open(GACHA));
        over(arena);
    }

    @Test void twoMachinesDoNotKnowEachOther() {
        Arena arena = arena();
        Fighter other = arena.friend(8, 0); Player second = (Player) other.body;
        for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank());
        Fighter foe = arena.foe(0, 5);
        arena.lookAt(foe);
        turn(arena, Prize.CHILI);
        assertTrue(arena.hub.cast(second, arena.tree.talent(GACHA), 1));
        arena.tick(GachaVfx.Machine.HATCH + 4);
        assertNull(series(arena).shown(arena.player)); assertNotNull(series(arena).shown(second));
        arena.hub.cancel(second);
        arena.tick(150);
        assertEquals(power(arena, GACHA) * 1.15, foe.taken(DamagePool.ULTIMATE), .3);
        assertEquals(0, other.taken() + arena.hero.taken(), LITTLE);
        over(arena);
    }

    @Test void everyEggCanBeShownInTheMenu() {
        for (Prize prize : Prize.values()) {
            var recorder = new com.customrpg.vfx.VfxSheet.Recorder();
            var runtime = new com.customrpg.vfx.VfxRuntime(recorder, com.customrpg.vfx.VfxRuntime.Limits.defaults(), () -> 0);
            var scene = ChickenSeries.show(prize);
            runtime.play(GACHA, new com.customrpg.vfx.VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), com.customrpg.vfx.VfxMath.V.ZERO, com.customrpg.vfx.VfxMath.V.FORWARD, 0, null), com.customrpg.vfx.VfxRuntime.Mode.PREVIEW, scene, 42, false, 0, 2);
            int refused = 0; List<String> when = new ArrayList<>();
            for (int i = 0; i < scene.duration() + 2; i++) { runtime.tick(); recorder.capture(List.of()); refused += runtime.stats().rejectedModels(); if (runtime.stats().rejectedModels() > 0) when.add(i + ":" + runtime.stats().rejectedModels()); }
            assertEquals(0, refused, prize + " needs more models than a demonstration has at " + when);
            assertTrue(recorder.failures.isEmpty() && recorder.unknown.isEmpty(), prize + ": " + recorder.failures + recorder.unknown);
            assertEquals(0, recorder.models());
        }
    }

    // ---- the games

    /** Presses the duster so often, with a pause between two presses. */
    private static void smacks(Arena arena, int presses, int pause) {
        assertTrue(arena.cast("chicken_duster")); arena.tick(pause);
        for (int i = 1; i < presses; i++) { assertTrue(arena.again("chicken_duster"), "press " + (i + 1)); arena.tick(pause); }
    }
    @Test void theDusterSmacksThreeTimesAndTheLastOneFlies() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 2.5), aside = arena.foe(1.2, 2.6), friend = arena.friend(-1, 2.2);
        double power = power(arena, "chicken_duster");
        smacks(arena, 3, 12);
        assertEquals(power, foe.taken(DamagePool.TALENT), .01);
        assertEquals(power * .6, aside.taken(DamagePool.TALENT), .01);
        assertEquals(0, friend.taken(), LITTLE);
        arena.tick(30);
        assertTrue(foe.at.getZ() > 6, "he flew to " + foe.at.getZ());
        assertFalse(arena.open("chicken_duster"), "three are enough");

        // Hammering on the key loses nothing.
        Arena fast = arena(); foe = fast.foe(0, 2.5);
        smacks(fast, 3, 1); fast.tick(40);
        assertEquals(power, foe.taken(DamagePool.TALENT), .01);

        // Whoever stops gets no third one, and may turn to somebody else in between.
        Arena slow = arena(); foe = slow.foe(0, 2.5); Fighter other = slow.foe(-2.5, 0);
        smacks(slow, 1, 12); slow.lookAt(other); assertTrue(slow.again("chicken_duster")); slow.tick(40);
        assertFalse(slow.again("chicken_duster"));
        assertEquals(power * .28, foe.taken(DamagePool.TALENT), .01); assertEquals(power * .28, other.taken(DamagePool.TALENT), .01);
        slow.tick(20); assertEquals(0, slow.recorder.models());
        unharmed(slow);
    }
    @Test void aFriedEggShakesOneChickOutOfTheDuster() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 2.5);
        smacks(arena, 3, 12); arena.tick(20);
        assertEquals(0, flock(arena).birds.size());
        foe.at = new Location(arena.world, 0, Arena.FLOOR, 2.5); foe.velocity.zero();
        arena.lookAt(foe); assertTrue(arena.cast("chicken_egg")); arena.tick(8);
        arena.look(0, 0); smacks(arena, 3, 12); arena.tick(20);
        assertEquals(1, flock(arena).birds.size(), "one a cast");
    }

    private static final org.bukkit.potion.PotionEffectType UNSEEN = org.bukkit.potion.PotionEffectType.INVISIBILITY;
    private static void hexed(Arena arena, Fighter foe, boolean yes) {
        assertEquals(yes, series(arena).family(foe.body)); assertEquals(yes, foe.potion(UNSEEN) > 0); assertEquals(yes, arena.hub.controls().stunned(foe.body));
    }
    @Test void aChickenIsLeftInPeaceByTheFlockAndLaysAnEgg() {
        Arena arena = arena();
        raise(arena, 6);
        Fighter foe = arena.foe(0, 4);
        arena.tick(30); assertTrue(foe.taken() > 0);
        arena.lookAt(foe);
        assertTrue(arena.cast("chicken_hex")); arena.tick(1);
        foe.hits.clear(); hexed(arena, foe, true);
        assertFalse(arena.cast("chicken_hex"), "he is one already");
        assertTrue(series(arena).gauge(arena.player).contains("變雞 4"));
        arena.tick(74);
        hexed(arena, foe, true); assertEquals(0, foe.taken(), LITTLE, "family is not pecked");
        arena.tick(8);
        hexed(arena, foe, false);
        assertEquals(7, flock(arena).birds.size()); assertEquals(0, foe.taken(DamagePool.TALENT), LITTLE);
        arena.tick(40); assertTrue(foe.taken() > 0, "and now they know him again");
        unharmed(arena);
    }
    @Test void theFirstHitTurnsHimBack() {
        for (boolean friendly : new boolean[]{true, false}) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 4);
            arena.lookAt(foe); assertTrue(arena.cast("chicken_hex")); arena.tick(30);
            if (friendly) foe.health -= 5; else arena.cast("chicken_egg");
            arena.tick(friendly ? 1 : 8);
            hexed(arena, foe, false);
            assertEquals(power(arena, "chicken_hex") + (friendly ? 0 : power(arena, "chicken_egg")), foe.taken(DamagePool.TALENT), .01);
            assertEquals(0, flock(arena).birds.size());
            arena.tick(60); assertEquals(1, foe.hits.stream().filter(hit -> Math.abs(hit.k() - power(arena, "chicken_hex")) < .01).count(), "only once");
        }
    }
    @Test void bossesOnlyWearAHen() {
        Arena arena = arena();
        Fighter boss = boss(arena, 0, 5);
        arena.lookAt(boss); assertTrue(arena.cast("chicken_hex")); arena.tick(40);
        assertFalse(series(arena).family(boss.body)); assertEquals(0, boss.potion(UNSEEN));
        assertEquals(.75, arena.hub.controls().outgoing(boss.body), LITTLE); assertEquals(0, boss.taken(), LITTLE);
        arena.tick(42);
        assertEquals(power(arena, "chicken_hex"), boss.taken(), .01); assertEquals(1, arena.hub.controls().outgoing(boss.body), LITTLE);
        arena.tick(20); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }
    @Test void nobodyStaysAChicken() {
        List<java.util.function.BiConsumer<Arena, Fighter>> ends = List.of((arena, foe) -> arena.hub.cancel(arena.player), (arena, foe) -> arena.hub.clear(), (arena, foe) -> arena.kill(foe), (arena, foe) -> foe.removed = true, (arena, foe) -> arena.hub.controls().cleanse(foe.body));
        for (var end : ends) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 4);
            arena.lookAt(foe); assertTrue(arena.cast("chicken_hex")); arena.tick(20);
            end.accept(arena, foe); arena.tick(2);
            hexed(arena, foe, false);
            arena.hub.cancel(arena.player);
            arena.tick(40); assertEquals(0, arena.recorder.models()); unharmed(arena);
        }
        // Whoever was invisible before stays it.
        Arena arena = arena(); Fighter ghost = arena.foe(0, 4);
        ghost.body.addPotionEffect(new org.bukkit.potion.PotionEffect(UNSEEN, 9000, 0));
        arena.lookAt(ghost); assertTrue(arena.cast("chicken_hex")); arena.tick(100);
        assertTrue(ghost.potion(UNSEEN) > 8000);
    }

    /** The hero runs a circle around a place that may move, not very exactly. */
    private static void circle(Arena arena, java.util.function.Supplier<Location> middle, double radius, double sloppy, int ticks) {
        double angle = Math.atan2(arena.hero.at.getX() - middle.get().getX(), arena.hero.at.getZ() - middle.get().getZ());
        for (int t = 0; t < ticks; t++) {
            double far = radius + sloppy * Math.sin(t * .37); angle += .27 / radius;
            Location wish = middle.get().clone().add(Math.sin(angle) * far, 0, Math.cos(angle) * far);
            var step = wish.toVector().subtract(arena.hero.at.toVector()).setY(0);
            if (step.length() > .3) step.normalize().multiply(.3);
            arena.hero.at.add(step); arena.hero.velocity.zero(); arena.tick(1);
        }
    }
    private static long pounces(Arena arena, Fighter foe) { double ring = power(arena, "chicken_line") * .5; return foe.hits.stream().filter(hit -> Math.abs(hit.k() - ring) < .01).count(); }
    @Test void aRingAroundSomebodyBringsAllOfThem() {
        Arena arena = arena();
        Fighter boss = boss(arena, 0, 3), far = arena.foe(8, 3);
        assertTrue(arena.cast("chicken_line"));
        circle(arena, () -> boss.at, 2.2, .2, 118); arena.tick(30);
        assertEquals(1, pounces(arena, boss));
        double worth = boss.taken(DamagePool.TALENT) / power(arena, "chicken_line");
        assertTrue(worth >= .74 && worth <= 1.26, "worth " + worth + " of its power"); assertEquals(0, far.taken(DamagePool.TALENT), LITTLE);
        assertEquals(0, arena.recorder.models());

        // A monster that follows ends up in the ring as well, even in a crooked one and with the smallest flock.
        for (double sloppy : new double[]{0, .35}) {
            Arena chase = arena();
            Fighter foe = chase.foe(0, 2.5);
            assertTrue(chase.cast("chicken_line"));
            for (int t = 0; t < 118; t++) {
                var way = chase.hero.at.toVector().subtract(foe.at.toVector()).setY(0);
                foe.walk = way.length() < 1.2 ? new org.bukkit.util.Vector() : way.normalize().multiply(.12);
                circle(chase, () -> foe.at, 1.7, sloppy, 1);
            }
            assertEquals(1, pounces(chase, foe), "sloppy by " + sloppy);
            double share = foe.taken(DamagePool.TALENT) / power(chase, "chicken_line"); assertTrue(share > .8 && share <= 1.26, "worth " + share);
        }
        unharmed(arena);
    }
    @Test void theLineAloneIsWorthHalf() {
        Arena arena = arena();
        Fighter foe = arena.foe(.7, 4);
        assertTrue(arena.cast("chicken_line"));
        // Up and down beside him, never around him.
        for (int t = 0; t < 130; t++) { double z = 7 - Math.abs((t * .28) % 14 - 7); arena.hero.at.setZ(z); arena.tick(1); if (t == 60) assertEquals(.2, arena.hub.controls().slowed(foe.body), LITTLE); }
        assertEquals(0, pounces(arena, foe));
        double dealt = foe.taken(DamagePool.TALENT) / power(arena, "chicken_line");
        assertTrue(dealt >= .3 && dealt <= .51, "the line alone deals " + dealt);
        assertEquals(.25, arena.player.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue(), LITTLE);
    }
    @Test void theFlockLendsItsChicksAndGetsThemBack() {
        Arena arena = arena();
        raise(arena, 4);
        assertTrue(arena.cast("chicken_line")); arena.tick(20);
        assertTrue(flock(arena).birds.stream().allMatch(Flock.Bird::lent)); assertTrue(flock(arena).birds.stream().allMatch(bird -> bird.body().isInvisible()));
        arena.tick(105);
        assertTrue(flock(arena).birds.stream().noneMatch(Flock.Bird::lent)); assertTrue(flock(arena).birds.stream().noneMatch(bird -> bird.body().isInvisible()));
        // A second line takes the place of the first, and nobody is lent twice.
        assertTrue(arena.cast("chicken_line")); arena.tick(10); assertTrue(arena.cast("chicken_line")); arena.tick(125);
        assertTrue(flock(arena).birds.stream().noneMatch(bird -> bird.lent() || bird.body().isInvisible()));
        assertEquals(4, flock(arena).birds.size());
        unharmed(arena);
    }

    @Test void twoFarmersShareTheFamilyButNotTheirGames() {
        Arena arena = arena();
        Fighter other = arena.friend(4, 0); Player second = (Player) other.body;
        for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank());
        raise(arena, 3);
        Fighter foe = arena.foe(2, 4);
        assertTrue(arena.cast("chicken_line"));
        other.at.setYaw((float) Math.toDegrees(Math.atan2(2, 4)));
        assertTrue(arena.hub.cast(second, arena.tree.talent("chicken_line"), 1)); arena.tick(5);
        assertTrue(arena.hub.cast(second, arena.tree.talent("chicken_hex"), 1)); arena.tick(1);
        hexed(arena, foe, true); foe.hits.clear();
        arena.lookAt(foe); assertFalse(arena.cast("chicken_hex"));
        arena.hub.cancel(arena.player); arena.tick(40);
        hexed(arena, foe, true); assertEquals(0, foe.taken(), LITTLE, "nobody's chicks peck him");
        assertTrue(series(arena).gauge(second).contains("排隊"));
        arena.hub.cancel(second); arena.tick(2);
        hexed(arena, foe, false);
        arena.tick(40); assertEquals(0, arena.recorder.models()); assertEquals(0, foe.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void aRottenEggDrivesThemAwayInsteadOfSticking() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 5), boss = boss(arena, 1.8, 6);
        arena.crouch(true); arena.lookAt(foe);
        for (int i = 0; i < 3; i++) { assertTrue(arena.cast("chicken_egg")); arena.tick(12); }
        assertEquals(power(arena, "chicken_egg") * 3, foe.taken(DamagePool.TALENT) + boss.taken(DamagePool.TALENT), .01);
        assertEquals(0, arena.hub.controls().slowed(foe.body), LITTLE); assertEquals(0, flock(arena).birds.size(), "nothing alive in there");
        assertEquals(.85, arena.hub.controls().outgoing(boss.body), LITTLE);
        assertTrue(foe.at.getZ() > 7, "he ran only to " + foe.at.getZ()); assertFalse(arena.hub.taunts().scared(boss.body));
        // He gets used to it.
        arena.tick(30); foe.at = new Location(arena.world, 0, Arena.FLOOR, 5); foe.walk.zero(); arena.lookAt(foe);
        assertTrue(arena.cast("chicken_egg")); arena.tick(12);
        assertFalse(arena.hub.taunts().scared(foe.body));
        arena.crouch(false); assertTrue(arena.cast("chicken_egg")); arena.tick(12);
        assertEquals(.3, arena.hub.controls().slowed(foe.body), LITTLE);
        unharmed(arena);
    }
    @Test void theRoosterFindsAnotherOneWhenHisOpponentFalls() {
        Arena arena = arena();
        Fighter first = arena.foe(0, 5), second = arena.foe(3, 6), third = arena.foe(5, 8), fourth = arena.foe(6, 5);
        for (Fighter one : List.of(first, second, third)) one.health(ONE_KICK);
        arena.lookAt(first); assertTrue(arena.cast("chicken_rooster")); arena.tick(110);
        assertTrue(first.dead() && second.dead() && third.dead()); assertEquals(0, fourth.taken(), LITTLE, "three rounds are enough");
        arena.tick(30);

        Arena one = arena(), plain = one.twin().without("chicken_rooster_streak");
        for (Arena each : List.of(one, plain)) { Fighter boss = boss(each, 0, 5); each.lookAt(boss); assertTrue(each.cast("chicken_rooster")); each.tick(110); assertEquals(power(each, "chicken_rooster") * (.6 + .4 * .5 + (each == one ? .2 : 0)), boss.taken(), .11); }
        unharmed(arena);
    }
    private static final double ONE_KICK = 20;
    @Test void theHenLeavesAGoldenEggForEverybodyWhoSatThere() {
        Arena arena = arena();
        Fighter friend = arena.friend(1.5, 0), away = arena.friend(9, 0);
        arena.hero.health = friend.health = away.health = 40;
        assertTrue(arena.cast("chicken_nest"));
        arena.tick(ChickenVfx.Brood.LAND + 7 * 20 + 4);
        for (Fighter one : List.of(friend, away)) one.at = new Location(arena.world, 0, Arena.FLOOR, 9);
        arena.tick(20);
        assertEquals(40, arena.hero.health, .01, "they lie in front of him, not under him");
        Location nest = arena.hero.at.clone();
        // Two eggs, one for each. Whoever has had his does not get the other one.
        for (double x : new double[]{.8, -.8}) { arena.hero.at = nest.clone().add(x, 0, 1.3); arena.tick(3); }
        assertEquals(44, arena.hero.health, .01); assertEquals(4, arena.hero.absorption, .01);
        arena.hero.at = nest.clone();
        for (double x : new double[]{.8, -.8}) { away.at = nest.clone().add(x, 0, 1.3); arena.tick(3); }
        assertEquals(44, away.health, .01);
        for (double x : new double[]{.8, -.8}) { friend.at = nest.clone().add(x, 0, 1.3); arena.tick(3); }
        assertEquals(40, friend.health, .01, "none left");
        arena.tick(40); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }

    @Test void aFlockCarriesItsFarmerOutOnce() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 1.5);
        assertFalse(saved(arena, foe), "nobody there to carry");
        raise(arena, 3);
        assertTrue(saved(arena, foe));
        assertEquals(100 * value(arena, "chicken_rescue", "health"), arena.hero.health, .01);
        arena.tick(ChickenVfx.Litter.TICKS + 4);
        assertTrue(arena.hero.at.getZ() < -4, "away from the enemy, not to " + arena.hero.at.getZ());
        assertFalse(saved(arena, foe), "the flock needs a rest");
        unharmed(arena);
    }
    private static boolean saved(Arena arena, Fighter attacker) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getEntity()).thenReturn(arena.player); when(event.getDamager()).thenReturn(attacker.body);
        when(event.getFinalDamage()).thenReturn(500.0); when(event.getDamage()).thenReturn(500.0);
        when(event.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        return series(arena).lastStand(event, arena.player);
    }

    @Test void chicksLetYouDownSlowly() {
        Arena arena = arena();
        arena.hero.at.setY(Arena.FLOOR + 9);
        arena.crouch(true);
        arena.tick(16);
        assertTrue(arena.hero.at.getY() < Arena.FLOOR + 5, "no flock, no lift");
        raise(arena, 1);
        arena.hero.at.setY(Arena.FLOOR + 9); arena.hero.velocity.zero();
        arena.crouch(true);
        arena.tick(40);
        assertTrue(arena.hero.at.getY() > Arena.FLOOR + 2, "still in the air after two seconds");
        arena.tick(120);
        assertEquals(Arena.FLOOR, arena.hero.at.getY(), .05);
        unharmed(arena);
    }

    @Test void whoeverComesLateStillGetsAFlock() {
        Arena arena = arena();
        List<Player> farmers = new ArrayList<>(List.of(arena.player));
        for (int i = 1; i < 4; i++) farmers.add((Player) arena.friend(i * 3, 0).body);
        for (Player farmer : farmers) for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(farmer).setTalentLevel(talent.id(), talent.maxRank());
        Fighter dummy = arena.foe(0, 60);
        for (Player farmer : farmers) for (int i = 0; i < 220; i++) { arena.hub.basicHit(farmer, dummy.body, 20); if (i % 20 == 0) arena.tick(1); }
        int all = farmers.stream().mapToInt(farmer -> birds(arena, farmer).size()).sum();
        assertTrue(all <= ChickenSeries.ALL_FLOCKS, "never too many: " + all);
        for (Player farmer : farmers) assertTrue(birds(arena, farmer).size() >= ChickenSeries.ALL_FLOCKS / farmers.size() - 3, () -> farmers.stream().map(one -> birds(arena, one).size()).toList().toString());
        unharmed(arena);
    }

    @Test void twoFarmersKeepTheirFlocksApartAndNothingStaysBehind() {
        Arena arena = arena();
        Fighter other = arena.friend(6, 0); Player second = (Player) other.body;
        for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank());
        Fighter dummy = arena.foe(0, 60);
        for (int i = 0; i < 9; i++) { arena.basic(dummy); if (i < 6) arena.hub.basicHit(second, dummy.body, 20); arena.tick(1); }
        assertEquals(3, birds(arena, arena.player).size()); assertEquals(2, birds(arena, second).size());
        List<Summon> mine = birds(arena, arena.player);
        assertTrue(arena.cast("chicken_nest")); arena.tick(20);
        assertTrue(arena.cast("chicken_stampede")); arena.tick(4);
        PlayerQuitEvent event = mock(PlayerQuitEvent.class); when(event.getPlayer()).thenReturn(arena.player);
        arena.hub.onQuit(event);
        assertTrue(mine.stream().allMatch(Summon::gone));
        assertNull(series(arena).gauge(arena.player));
        Fighter foe = arena.foe(0, 5);
        arena.tick(60);
        assertTrue(foe.hits.stream().allMatch(hit -> hit.k() <= .04), "only the friend's chicks are still at it");
        assertEquals(2, birds(arena, second).size());
        assertEquals(0, arena.hero.taken() + other.taken(), LITTLE, "chickens never peck a friend");
        arena.hub.cancel(second);
        assertTrue(birds(arena, second).isEmpty());
        assertTrue(arena.fighters.stream().noneMatch(f -> f.body instanceof org.bukkit.entity.Chicken && !f.removed));
        unharmed(arena);
    }
}
