package com.customrpg.talents.series.beast;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.talents.runtime.Summons.Summon;
import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.balance.DamagePool;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What the pack promises: one prey, a print that tells the moment, wolves that obey, forms that change the blows, and nobody left behind. */
class BeastSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.BEAST); }
    /** A beginner: only these talents, each at its first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.BEAST, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static String gauge(Arena arena) { return gauge(arena, arena.player); }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.BEAST).gauge(player)); }
    private static List<Summon> wolves(Arena arena, Player player) { return arena.hub.summons().of(player); }
    private static double value(Arena arena, String talent, String key) { return arena.tree.talent(talent).value(key, 3); }
    private static double power(Arena arena, String talent) { return arena.tree.talent(talent).power(3); }
    private static double attribute(Arena arena, Attribute attribute) { return Objects.requireNonNull(arena.player.getAttribute(attribute)).getValue(); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }

    @Test void theScentStaysOnOneEnemyAndAFullPrintSendsThePack() {
        Arena arena = arena();
        Fighter first = arena.foe(0, 3), second = arena.foe(2, 4);
        arena.basics(first, 3);
        assertEquals("§c爪印 3/5", gauge(arena));
        // A swing that reaches both was meant for the one it met first.
        arena.basic(first); arena.basic(second); arena.tick(10);
        assertEquals("§c爪印 4/5", gauge(arena));
        // Whoever is hit on purpose becomes the prey, and the old blood is lost.
        arena.basic(second); arena.tick(10);
        assertEquals("§c爪印 1/5", gauge(arena));
        assertEquals(0, first.taken() + second.taken(), LITTLE, "the print alone does not hurt");

        arena.basics(second, 4);
        assertEquals("§c爪印全紅", gauge(arena));
        arena.tick(BeastVfx.Leap.STRIKE);
        assertEquals(.25, second.taken(), LITTLE, "the spirits of the pack leap once");
        assertEquals(0, first.taken(), LITTLE);
        // It stays red for four seconds, and while it is red nothing can fill it again.
        arena.basics(second, 5);
        assertEquals("§c爪印全紅", gauge(arena));
        assertEquals(.25, second.taken(), LITTLE);
        arena.tick(20);
        assertEquals("§c爪印 0/5", gauge(arena));
        arena.basics(second, 5); arena.tick(BeastVfx.Leap.STRIKE);
        assertEquals(.5, second.taken(), LITTLE, "a washed print can be filled anew");
        unharmed(arena);
    }

    @Test void theHuntIsWorthWhatThePrintShowsAndSpendsIt() {
        Arena cold = arena();
        Fighter foe = cold.foe(0, 9);
        cold.lookAt(foe);
        assertTrue(cold.cast("beast_hunt"));
        cold.tick(BeastVfx.Hunt.STRIKE);
        double step = value(cold, "beast_hunt", "step"), full = power(cold, "beast_hunt");
        assertEquals(full * (1 - 5 * step), foe.taken(), LITTLE);
        assertTrue(cold.hero.at.distance(foe.at) < 2.5, "the leader lands beside the prey, not " + cold.hero.at.distance(foe.at) + " away");

        Arena hot = arena();
        Fighter prey = hot.foe(0, 3), other = hot.foe(1.2, 3.6);
        hot.basics(prey, 5);
        prey.hits.clear(); other.hits.clear();
        // The prey is found without aiming at it.
        hot.look(120, 0);
        assertTrue(hot.cast("beast_hunt"));
        hot.tick(BeastVfx.Hunt.STRIKE);
        assertEquals(full, prey.taken(DamagePool.TALENT), LITTLE);
        assertTrue(other.taken() > 0 && other.taken() < prey.taken() * .5, "only a splash for the neighbour");
        assertEquals("§c爪印 0/5", gauge(hot), "the blood is spent");
        unharmed(hot);
    }

    @Test void wolvesHuntOnlyThePreyAndLeaveOnTime() {
        Arena arena = arena();
        Fighter near = arena.foe(2.5, 1.5), prey = arena.foe(-3, 8);
        assertTrue(arena.cast("beast_call"));
        arena.tick(24);
        assertEquals(3, wolves(arena, arena.player).size(), "two, and one more for the leader of the pack");
        arena.basic(prey); arena.tick(20);
        near.hits.clear();
        arena.tick(160);
        assertTrue(near.hits.isEmpty(), "they leave everybody else alone");
        assertTrue(prey.hits.size() >= 9, "every wolf bites every two seconds, not " + prey.hits.size() + " times in all");
        assertTrue(prey.at.distance(new org.bukkit.Location(prey.at.getWorld(), -3, Arena.FLOOR, 8)) < .01, "bites do not move the prey");

        // Called again, the pack grows to its limit, heals and stays longer.
        int most = (int) (value(arena, "beast_call", "pack") + value(arena, "beast_pack", "wolves")), stay = (int) value(arena, "beast_call", "stay") * 20;
        Summon tired = wolves(arena, arena.player).getFirst();
        tired.body.setHealth(1);
        assertTrue(arena.cast("beast_call")); arena.tick(24);
        assertEquals(most, wolves(arena, arena.player).size());
        assertTrue(tired.body.getHealth() > 10);
        assertTrue(arena.cast("beast_call")); arena.tick(24);
        assertEquals(most, wolves(arena, arena.player).size(), "never more than the limit");
        arena.tick(stay - 30);
        assertEquals(most, wolves(arena, arena.player).size(), "the old ones stay as long as the new ones");
        arena.tick(10);
        assertTrue(wolves(arena, arena.player).isEmpty(), "and all of them go when their time is over");
        assertTrue(tired.body.isDead());
        unharmed(arena);
    }

    @Test void theFirstTwoSkillsAreEnoughAgainstALoneBoss() {
        Arena arena = beginner("beast_call", "beast_hunt");
        Fighter boss = arena.foe(0, 3); boss.boss = true; boss.width = 2; boss.height = 3.5;
        int hunts = 0, full = 0; boolean red = false;
        for (int t = 0; t < 600; t++) {
            arena.lookAt(boss);
            if (t % 360 == 0) assertTrue(arena.cast("beast_call"));
            if (t % 12 == 0) arena.basic(boss);
            boolean now = gauge(arena).contains("全紅");
            if (now && !red) full++;
            red = now;
            if (now && t / 140 >= hunts) { assertTrue(arena.cast("beast_hunt")); hunts++; }
            arena.tick(1);
        }
        assertTrue(hunts >= 4, "a full print for every hunt, not only for " + hunts);
        assertTrue(full >= hunts, full + " full prints");
        double expected = hunts * arena.tree.talent("beast_hunt").power(1) + full * .25;
        assertTrue(boss.taken() > expected, "bites come on top of hunts and leaps: " + boss.taken() + " of " + expected);
        assertTrue(boss.taken() < expected + 2 * 1.2 * arena.tree.talent("beast_call").power(1), "and stay within what the call is worth: " + boss.taken());
        unharmed(arena);
    }

    @Test void oneFormAtATimeAndEachChangesTheBlows() {
        Arena arena = arena();
        Fighter prey = arena.foe(0, 3), beside = arena.foe(1.6, 2.6);
        double speed = attribute(arena, Attribute.MOVEMENT_SPEED), firm = attribute(arena, Attribute.KNOCKBACK_RESISTANCE);
        arena.lookAt(prey);
        assertTrue(arena.cast("beast_wolf"));
        arena.tick(FormVfx.Maw.SNAP);
        assertEquals(power(arena, "beast_wolf"), prey.taken(), LITTLE);
        assertTrue(gauge(arena).contains("狼形") && gauge(arena).contains("2/5"), gauge(arena));
        assertEquals(speed * (1 + value(arena, "beast_wolf", "speed")), attribute(arena, Attribute.MOVEMENT_SPEED), LITTLE);
        arena.basic(prey); arena.tick(10);
        assertTrue(gauge(arena).contains("4/5"), "the blow of a wolf draws twice the blood: " + gauge(arena));
        arena.tick(70);
        assertEquals(value(arena, "beast_wolf", "bleed"), prey.taken(DamagePool.DOT), LITTLE, "and the wound bleeds");

        assertTrue(arena.cast("beast_bear"));
        assertFalse(gauge(arena).contains("狼形")); assertTrue(gauge(arena).contains("熊形"));
        assertEquals(speed, attribute(arena, Attribute.MOVEMENT_SPEED), LITTLE, "the speed goes with the wolf");
        assertTrue(attribute(arena, Attribute.KNOCKBACK_RESISTANCE) > firm);
        arena.tick(30); prey.hits.clear(); beside.hits.clear();
        arena.basic(prey); arena.tick(3);
        assertTrue(!prey.hits.isEmpty() && !beside.hits.isEmpty(), "the blow of a bear reaches everybody in front");

        arena.tick(80); arena.lookAt(prey);
        assertTrue(arena.cast("beast_fox"));
        assertEquals(firm, attribute(arena, Attribute.KNOCKBACK_RESISTANCE), LITTLE);
        assertTrue(slips(arena, prey), "a fox slips out of the first blow"); assertFalse(slips(arena, prey), "but not out of the second");
        arena.tick(60);
        arena.hero.at = new org.bukkit.Location(arena.world, 0, Arena.FLOOR, .5); prey.hits.clear();
        arena.basic(prey); arena.tick(8);
        assertTrue(arena.hero.at.getZ() < -.5, "it springs back after a blow, to " + arena.hero.at.getZ());
        arena.tick(30);
        assertEquals(value(arena, "beast_fox", "wisp"), prey.hits.getLast().k(), LITTLE, "and leaves a fire that follows the prey");
        // Crouching keeps the fox where it is, the fire comes all the same.
        arena.hero.at = new org.bukkit.Location(arena.world, 0, Arena.FLOOR, .5); arena.crouch(true); prey.hits.clear();
        arena.basic(prey); arena.tick(30);
        assertEquals(.5, arena.hero.at.getZ(), .01); assertEquals(1, prey.hits.stream().filter(hit -> Math.abs(hit.k() - value(arena, "beast_fox", "wisp")) < LITTLE).count());

        arena.tick((int) value(arena, "beast_fox", "duration") * 20);
        assertFalse(gauge(arena).contains("形"), "a form ends by itself");
        assertFalse(slips(arena, prey));
        unharmed(arena);
    }
    /** Whether a blow that is on its way is taken back altogether. */
    private static boolean slips(Arena arena, Fighter attacker) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        boolean[] cancelled = {false};
        when(event.getDamage()).thenReturn(10.0); when(event.getFinalDamage()).thenReturn(10.0);
        when(event.isCancelled()).thenAnswer(call -> cancelled[0]);
        doAnswer(call -> { cancelled[0] = call.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
        arena.hub.mitigate(event, arena.player, attacker.body, 10);
        return cancelled[0];
    }

    @Test void beesChangeOverWhenThePreyDoes() {
        Arena arena = arena();
        Fighter first = arena.foe(-2, 8), second = arena.foe(3, 8);
        arena.lookAt(first);
        assertTrue(arena.cast("beast_bees"));
        arena.tick(50);
        assertTrue(first.hits.size() >= 3, "the nest breaks over the one it hits, and its bees stay there");
        assertEquals(0, second.taken(), LITTLE);
        arena.basic(second); arena.tick(25);
        int bitten = first.hits.size(), stung = second.hits.size();
        arena.tick(36);
        assertEquals(bitten, first.hits.size(), "nobody stings the old one any more");
        assertTrue(second.hits.size() >= stung + 3);
        assertFalse(gauge(arena).contains("1/5"), "every second sting colours the print: " + gauge(arena));
        unharmed(arena);
    }

    @Test void theScentRunsOnWhenThePreyDies() {
        Arena arena = arena();
        Fighter prey = arena.foe(0, 3), next = arena.foe(4, 5), far = arena.foe(0, 30);
        arena.basics(prey, 4);
        arena.kill(prey); arena.tick(2);
        assertEquals("null", gauge(arena), "the scent is on its way");
        arena.tick(BeastVfx.Trail.RUN);
        assertEquals("§c爪印 " + (int) value(arena, "beast_trail", "blood") + "/5", gauge(arena));
        assertEquals(0, next.taken(), LITTLE);
        // With nobody in reach it ends.
        arena.kill(next); arena.tick(BeastVfx.Trail.RUN + 4);
        assertEquals("null", gauge(arena));
        assertEquals(0, far.taken(), LITTLE);
        // Without the talent it never runs.
        Arena young = beginner("beast_call");
        Fighter one = young.foe(0, 3); young.foe(1, 4);
        young.basics(one, 2); young.kill(one); young.tick(30);
        assertEquals("null", gauge(young));
    }

    @Test void theStampedeComesInThreeWavesAndEndsWithThePack() {
        Arena arena = arena();
        Fighter close = arena.foe(0, 4), prey = arena.foe(2, 12), edge = arena.foe(-4, 18), aside = arena.foe(8, 10), friend = arena.friend(1, 8);
        arena.hub.basicHit(arena.player, prey.body, 20); arena.tick(1);
        arena.look(0, 0);
        assertTrue(arena.cast("beast_king"));
        arena.tick(KingVfx.START[2] + KingVfx.SLAM + KingVfx.TEAR + 2);
        double power = power(arena, "beast_king");
        assertEquals(3, prey.hits.size(), "every wave meets it once");
        assertEquals(power, prey.taken(), LITTLE, "the prey takes all of it, wherever it stands");
        for (Fighter other : List.of(close, edge)) assertTrue(other.taken() > power * .55 && other.taken() <= power + LITTLE, "everybody on the lane is trampled: " + other.taken());
        assertEquals(0, aside.taken() + friend.taken(), LITTLE, "nobody beside it, and no friend");
        assertTrue(prey.hits.get(2).tick() >= KingVfx.START[2] + KingVfx.SLAM, "the bear comes last");
        arena.tick(3);
        assertTrue(gauge(arena).contains("爪印全紅"), gauge(arena));
        arena.tick(BeastVfx.Leap.STRIKE);
        assertEquals(power + .25, prey.taken(), LITTLE, "the full print sends the pack after them");
        // No room for a herd: nothing is paid.
        arena.wall(-10, 4, 10, 5, 4);
        assertFalse(arena.cast("beast_king"));
        unharmed(arena);
    }

    @Test void twoLeadersKeepTheirOwnPacks() {
        Arena arena = arena();
        Fighter other = arena.friend(6, 0); Player second = (Player) other.body;
        arena.tree.talents().values().forEach(talent -> arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank()));
        Fighter mine = arena.foe(0, 4), theirs = arena.foe(6, 4);
        assertTrue(arena.cast("beast_call")); assertTrue(arena.hub.cast(second, arena.tree.talent("beast_call"), 3));
        arena.tick(24);
        for (int i = 0; i < 2; i++) { arena.basic(mine); arena.hub.basicHit(second, theirs.body, 20); arena.tick(10); }
        assertEquals(3, wolves(arena, arena.player).size()); assertEquals(3, wolves(arena, second).size());
        assertTrue(arena.cast("beast_wolf"));
        arena.tick(60);
        assertTrue(gauge(arena).contains("狼形")); assertFalse(gauge(arena, second).contains("狼形"), "a form belongs to one player");
        assertEquals(mine.body, wolves(arena, arena.player).getFirst().target); assertEquals(theirs.body, wolves(arena, second).getFirst().target);
        // One of them leaves; the other fights on.
        arena.hub.cancel(arena.player);
        assertTrue(wolves(arena, arena.player).isEmpty()); assertEquals("null", gauge(arena));
        mine.hits.clear(); theirs.hits.clear();
        arena.tick(90);
        assertEquals(0, mine.taken(), LITTLE); assertTrue(theirs.taken() > 0);
        assertEquals(3, wolves(arena, second).size());
        assertTrue(arena.hero.hits.isEmpty() && other.hits.isEmpty(), "wolves never bite a friend");
        unharmed(arena);
    }

    @Test void nothingStaysAfterDeathOrLogout() {
        for (String way : List.of("death", "logout")) for (String last : List.of("beast_hunt", "beast_fox", "beast_king", "beast_bees")) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 4);
            double speed = attribute(arena, Attribute.MOVEMENT_SPEED), firm = attribute(arena, Attribute.KNOCKBACK_RESISTANCE);
            arena.lookAt(foe);
            for (String id : List.of("beast_call", last.equals("beast_fox") ? "beast_bear" : "beast_wolf", "beast_roar")) { assertTrue(arena.cast(id)); arena.tick(9); }
            arena.basics(foe, 3);
            assertTrue(arena.cast(last), last); arena.tick(10);
            List<Summon> wolves = List.copyOf(wolves(arena, arena.player));
            assertFalse(wolves.isEmpty());
            if (way.equals("death")) {
                EntityDeathEvent event = mock(EntityDeathEvent.class); when(event.getEntity()).thenReturn(arena.player);
                arena.hub.onDeath(event);
            } else {
                PlayerQuitEvent event = mock(PlayerQuitEvent.class); when(event.getPlayer()).thenReturn(arena.player);
                arena.hub.onQuit(event);
            }
            foe.hits.clear();
            assertEquals("null", gauge(arena), way);
            for (Summon wolf : wolves) assertTrue(wolf.body.isDead(), "a wolf stays after " + way);
            assertEquals(speed, attribute(arena, Attribute.MOVEMENT_SPEED), LITTLE); assertEquals(firm, attribute(arena, Attribute.KNOCKBACK_RESISTANCE), LITTLE);
            arena.tick(120);
            assertEquals(0, foe.hits.size(), last + " still hits after " + way);
            assertEquals(0, arena.recorder.models(), last + " leaves models after " + way);
            unharmed(arena);
        }
    }

    /** Skills are used one after another in a fight, and all of them share one stage. */
    @Test void aWholeFightFitsOnTheStage() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 3);
        Map<String, Integer> ready = new HashMap<>();
        for (int t = 0, next = 0; t < 600; t++) {
            arena.lookAt(foe);
            if (foe.at.distance(arena.hero.at) > 2.8) arena.hero.velocity.add(foe.at.toVector().subtract(arena.hero.at.toVector()).setY(0).normalize().multiply(.2));
            if (t % 12 == 0) arena.basic(foe);
            if (t >= next) for (String id : List.of("beast_call", "beast_hunt", "beast_wolf", "beast_bees", "beast_roar", "beast_king")) {
                if (ready.getOrDefault(id, id.equals("beast_king") ? 300 : 0) > t || id.equals("beast_hunt") && !gauge(arena).contains("全紅") || !arena.cast(id)) continue;
                ready.put(id, t + (int) (arena.tree.talent(id).cooldown() * 20)); next = t + 15;
                break;
            }
            arena.tick(1);
        }
        assertEquals(0, arena.refused, "every effect finds its place");
        // The worst moments may cost a few parts for a few ticks, but a wolf without legs must stay an exception.
        assertTrue(arena.rejectedModels < 500, arena.rejectedModels + " parts were missing in half a minute");
        unharmed(arena);
    }

    /** Effects follow anchors in the world, demonstrations follow them on a small stage. Both must work wherever that stage stands. */
    @Test void demonstrationsLookTheSameEverywhere() {
        Arena arena = arena();
        for (String id : arena.tree.talents().keySet()) {
            TalentRuntime.Preview here = arena.hub.preview(TalentBranch.BEAST, id, 42), there = arena.hub.preview(TalentBranch.BEAST, id, 42);
            V far = new V(1000, 70, -500);
            VfxSheet.Recorder[] recorders = {new VfxSheet.Recorder(), new VfxSheet.Recorder()};
            VfxRuntime[] stages = {new VfxRuntime(recorders[0], VfxRuntime.Limits.defaults(), () -> 0), new VfxRuntime(recorders[1], VfxRuntime.Limits.defaults(), () -> 0)};
            assertNotNull(stages[0].play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, here.effect(), 42, false, 0, 2));
            assertNotNull(stages[1].play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), far, new V(1, 0, 0), 0, null), VfxRuntime.Mode.PREVIEW, there.effect(), 42, false, 0, 2));
            for (int t = 0; t < here.effect().duration(); t++) {
                stages[0].tick(); stages[1].tick();
                double[] near = reach(recorders[0].capture(List.of()), V.ZERO), away = reach(recorders[1].capture(List.of()), far);
                assertArrayEquals(near, away, 1e-3, id + " at tick " + t);
            }
            assertTrue(recorders[1].failures.isEmpty(), () -> String.valueOf(recorders[1].failures));
        }
    }
    private static double[] reach(VfxSheet.Frame frame, V from) { return frame.bodies().stream().mapToDouble(body -> body.at().sub(from).length()).sorted().toArray(); }
}
