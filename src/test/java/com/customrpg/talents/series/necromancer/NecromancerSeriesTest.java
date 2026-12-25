package com.customrpg.talents.series.necromancer;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.talents.runtime.Summons.Summon;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What the necromancer promises: souls and graves come from the fallen, everything is fuel, and the bones go round. */
class NecromancerSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.NECROMANCER); }
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.NECROMANCER, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    /** {flames, graves, servants} as the player reads them on the bar. */
    private static List<Integer> bar(Arena arena, Player player) {
        String text = arena.hub.of(TalentBranch.NECROMANCER).gauge(player);
        List<Integer> out = new ArrayList<>();
        for (String word : new String[]{"魂火 ", "墳 ", "僕從 "}) {
            int at = text == null ? -1 : text.indexOf(word);
            out.add(at < 0 ? 0 : Integer.parseInt(text.substring(at + word.length()).split("\\D")[0]));
        }
        return out;
    }
    private static List<Integer> bar(Arena arena) { return bar(arena, arena.player); }
    private static List<Summon> servants(Arena arena) { return arena.hub.summons().of(arena.player); }
    private static double power(Arena arena, String id) { return arena.tree.talent(id).power(3); }
    private static double value(Arena arena, String id, String key) { return arena.tree.talent(id).value(key, 3); }
    private static void clean(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    private static void raise(Arena arena) { assertTrue(arena.cast("necro_summon")); arena.tick(30); }
    /** An enemy that falls at a place and leaves its grave there. */
    private static void fall(Arena arena, double x, double z) { arena.kill(arena.foe(x, z)); arena.tick(2); }

    @Test void everyCastFreesOneSoulAndEveryKillTwoAndAGrave() {
        Arena arena = beginner("necro_lance");
        Fighter foe = arena.foe(0, 4), behind = arena.foe(0, 6);
        arena.lookAt(foe);
        assertTrue(arena.cast("necro_lance")); arena.tick(20);
        assertTrue(foe.taken() > 0 && behind.taken() > 0, "a lance goes through");
        assertEquals(List.of(1, 0, 0), bar(arena), "one soul for one cast, however many it hits");
        arena.look(180, 0); arena.cast("necro_lance"); arena.tick(20);
        assertEquals(List.of(1, 0, 0), bar(arena), "a miss frees nobody");
        fall(arena, 3, 3);
        assertEquals(List.of(3, 1, 0), bar(arena));
        for (int i = 0; i < 8; i++) fall(arena, -4 + i, 8);
        assertEquals(List.of(6, 6, 0), bar(arena), "six of each are the most");
        arena.tick(305);
        assertEquals(0, bar(arena).get(1), "graves close after a while");

        Arena stranger = beginner();
        fall(stranger, 0, 3);
        assertEquals(List.of(0, 0, 0), bar(stranger), "no talent, no dead");
        clean(arena);
    }

    @Test void gravesAreUsedUpAndGiveStrongerServants() {
        Arena plain = beginner("necro_summon"), dug = beginner("necro_summon");
        fall(dug, 2, 4); fall(dug, -2, 4);
        raise(plain); raise(dug);
        // Four souls are there, but a beginner may burn only one of them.
        assertEquals(List.of(3, 0, 3), bar(dug));
        assertEquals(2, servants(dug).stream().filter(s -> s.body instanceof WitherSkeleton).count(), "one for every grave");
        assertEquals(List.of(0, 0, 2), bar(plain), "bare earth works too");
        assertTrue(servants(plain).stream().allMatch(s -> s.body instanceof Skeleton));
        Summon strong = servants(dug).stream().filter(s -> s.body instanceof WitherSkeleton).findFirst().orElseThrow(), weak = servants(plain).getFirst();
        assertTrue(strong.body.getHealth() > weak.body.getHealth() * 1.3 && strong.nature.power() > weak.nature.power() * 1.15);
        assertFalse(dug.cast("necro_summon"), "three are the most");
        clean(plain); clean(dug);
    }

    @Test void servantsAreAmmunitionAndLeaveNewGraves() {
        Arena arena = beginner("necro_summon", "necro_sacrifice", "necro_lance");
        Fighter boss = arena.foe(0, 5); boss.boss = true;
        assertFalse(arena.cast("necro_sacrifice"), "nobody to blow up yet");
        raise(arena); arena.tick(30);
        boss.hits.clear();
        double full = arena.tree.talent("necro_sacrifice").power(1);
        assertTrue(arena.cast("necro_sacrifice")); arena.tick(40);
        assertEquals(List.of(1, 2, 0), bar(arena), "two servants burst, two graves stay, one soul is free");
        assertTrue(boss.taken() > full * .6 && boss.taken() < full * 1.1, "two of three bursts: " + boss.taken());
        // The same bones again: now they are graves, and what climbs out is stronger.
        raise(arena); arena.tick(20);
        assertEquals(0, bar(arena).get(1));
        assertTrue(servants(arena).stream().filter(s -> s.body instanceof WitherSkeleton).count() == 2);
        clean(arena);
    }

    @Test void manyBurstsNeverMultiplyWithoutLimit() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 3); boss.boss = true;
        for (int i = 0; i < 6; i++) fall(arena, -1.2 + (i % 3) * 1.2, 2 + (i / 3) * 1.4);
        raise(arena); for (int i = 0; i < 4; i++) fall(arena, -1.2 + (i % 3) * 1.2, 2 + (i / 3) * 1.4);
        arena.tick(20); boss.hits.clear();
        assertTrue(arena.cast("necro_sacrifice")); arena.tick(80);
        assertTrue(boss.taken() > power(arena, "necro_sacrifice") && boss.taken() <= power(arena, "necro_sacrifice") * 1.6 + .1, "ten bodies on one target: " + boss.taken());
        clean(arena);
    }

    @Test void theBellCallsServantsAndTollsLouderForThem() {
        Arena alone = arena(), led = arena();
        Fighter one = alone.foe(0, 10), two = led.foe(0, 10);
        raise(led);
        for (Arena arena : List.of(alone, led)) { arena.lookAt(arena == alone ? one : two); assertTrue(arena.cast("necro_command")); }
        alone.tick(60);
        assertEquals(power(alone, "necro_command"), one.taken(), .01);
        led.tick(60);
        assertTrue(servants(led).stream().allMatch(s -> s.body.getLocation().distance(two.at) < 4), "all of them stand around the target");
        assertTrue(two.taken() > one.taken() * 1.15 && two.taken() < one.taken() * 1.6, "louder with company: " + two.taken());
        // A bell does not stop because its first target fell.
        Arena crowd = arena();
        Fighter first = crowd.foe(0, 6), next = crowd.foe(1.5, 6);
        crowd.lookAt(first); assertTrue(crowd.cast("necro_command")); crowd.tick(20); crowd.kill(first); next.hits.clear(); crowd.tick(40);
        assertEquals(2, next.hits.size());
        clean(led); clean(crowd);
    }

    @Test void theCoffinLeavesAGraveEvenUnderALoneBoss() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 6); boss.boss = true; boss.width = 2; boss.height = 3.5;
        arena.lookAt(boss);
        assertTrue(arena.cast("necro_prison")); arena.tick(80);
        assertEquals(power(arena, "necro_prison"), boss.taken(), .01);
        assertEquals(List.of(1, 1, 0), bar(arena));
        clean(arena);
    }

    @Test void aFedGiantHitsHarderAndKeepsTheBones() {
        double[] taken = new double[2];
        for (int fed = 0; fed < 2; fed++) {
            Arena arena = arena();
            Fighter boss = arena.foe(0, 6); boss.boss = true;
            if (fed == 1) raise(arena);
            arena.lookAt(boss);
            assertTrue(arena.cast("necro_colossus")); arena.tick(5);
            if (fed == 1) {
                int before = servants(arena).size();
                assertTrue(before >= 2 && arena.again("necro_colossus"));
                assertEquals(0, servants(arena).size()); assertEquals(0, bar(arena).get(1), "fed bones leave no grave");
            } else {
                assertTrue(arena.again("necro_colossus"));
                assertTrue(arena.open("necro_colossus"), "with nobody to feed the offer stays open");
            }
            boss.hits.clear(); arena.tick(230);
            taken[fed] = boss.taken();
            clean(arena);
        }
        assertTrue(taken[1] > taken[0] * 1.2 && taken[1] < taken[0] * 1.6, taken[0] + " and fed " + taken[1]);
    }

    @Test void theLanternTurnsFlamesIntoShieldsForFriends() {
        Arena arena = arena();
        Fighter friend = arena.friend(2, 1), far = arena.friend(12, 0);
        friend.health = 50;
        fall(arena, 0, 6); fall(arena, 1, 8);
        assertEquals(4, bar(arena).getFirst());
        assertTrue(arena.cast("necro_lantern")); arena.tick(12);
        double share = value(arena, "necro_lantern", "guard") + 3 * value(arena, "necro_lantern", "flame");
        assertEquals(1, bar(arena).getFirst());
        assertEquals(100 * share, friend.absorption, .5); assertEquals(100 * share, arena.hero.absorption, .5); assertEquals(0, far.absorption);
        arena.tick(140);
        assertEquals(100 * 3 * value(arena, "necro_lantern", "mend"), friend.healed, .5);
        assertTrue(friend.hits.isEmpty());
        clean(arena);
    }

    @Test void theGateTramplesEveryoneOnTheRoadAndLeavesAFullTroop() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 9), beside = arena.foe(8, 9), weak = arena.foe(1, 7), friend = arena.friend(-1, 8);
        boss.boss = true;
        arena.lookAt(boss);
        assertTrue(arena.cast("necro_gate")); arena.tick(70);
        arena.kill(weak); boss.hits.clear(); arena.tick(37);
        boss.hits.clear(); arena.tick(3);
        assertEquals(power(arena, "necro_gate") * .35 * (1 + value(arena, "necro_gate", "join")), boss.taken(), .01, "one more marches in the last blow");
        arena.tick(30);
        assertEquals(6, bar(arena).getFirst()); assertEquals(4, bar(arena).get(2));
        assertTrue(beside.hits.isEmpty() && friend.hits.isEmpty(), "only the road is trampled");
        clean(arena);
    }

    @Test void aServantDiesInsteadOfItsMasterOnce() {
        Arena arena = arena();
        var event = mock(EntityDamageEvent.class);
        assertFalse(arena.hub.lastStand(event, arena.player), "nobody there to die for him");
        raise(arena);
        int before = servants(arena).size(), souls = bar(arena).getFirst();
        arena.hero.health = 1;
        assertTrue(arena.hub.lastStand(event, arena.player));
        arena.tick(3);
        assertEquals(30, arena.hero.health, .5);
        assertEquals(List.of(Math.min(6, souls + 2), 1, before - 1), bar(arena), "the servant fell: a grave and its souls");
        assertFalse(arena.hub.lastStand(event, arena.player), "not twice");
        arena.hub.cancel(arena.player); raise(arena);
        assertFalse(arena.hub.lastStand(event, arena.player), "leaving the fight does not reset it");
        arena.tick(2500); raise(arena);
        assertTrue(arena.hub.lastStand(event, arena.player));
        clean(arena);
    }

    @Test void servantsEarnNothingAndHurtNoFriends() {
        Arena arena = arena();
        Fighter friend = arena.friend(0, 3), foe = arena.foe(0, 5);
        raise(arena); arena.tick(80);
        assertTrue(foe.taken() > 0, "they do fight"); assertTrue(friend.hits.isEmpty());
        Summon servant = servants(arena).getFirst();
        // Somebody else cuts it down: no drops, no experience, only a grave for its master.
        EntityDeathEvent death = mock(EntityDeathEvent.class);
        List<org.bukkit.inventory.ItemStack> drops = new ArrayList<>(Collections.nCopies(2, null));
        when(death.getEntity()).thenReturn(servant.body); when(death.getDrops()).thenReturn(drops);
        arena.fighters.stream().filter(f -> f.body == servant.body).findFirst().orElseThrow().removed = true;
        List<Integer> before = bar(arena);
        arena.hub.summons().onDeath(death);
        assertTrue(drops.isEmpty()); verify(death).setDroppedExp(0);
        assertEquals(before.get(1) + 1, bar(arena).get(1));
        // What a servant kills counts as its master's: another grave.
        foe.health = 1; arena.tick(60);
        assertTrue(foe.dead()); assertEquals(before.get(1) + 2, bar(arena).get(1));
        clean(arena);
    }

    @Test void twoNecromancersKeepTheirOwnDeadAndLeaveNothingBehind() {
        for (int way = 0; way < 2; way++) {
            Arena arena = arena();
            Player second = (Player) arena.friend(10, 0).body;
            for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank());
            fall(arena, 0, 4);
            assertEquals(List.of(2, 1, 0), bar(arena)); assertEquals(List.of(0, 0, 0), bar(arena, second));
            assertTrue(arena.hub.cast(second, arena.tree.talent("necro_summon"), 3)); arena.tick(30);
            assertEquals(List.of(0, 0, 2), bar(arena, second)); assertEquals(1, bar(arena).get(1), "a stranger's grave is not his to open");
            raise(arena); fall(arena, 0, 6);
            assertTrue(arena.cast("necro_colossus") && arena.cast("necro_gate")); arena.tick(30);
            if (way == 0) {
                PlayerQuitEvent event = mock(PlayerQuitEvent.class); when(event.getPlayer()).thenReturn(arena.player);
                arena.hub.onQuit(event); arena.hero.removed = true;
            } else { arena.hero.health = 0; EntityDeathEvent event = mock(EntityDeathEvent.class); when(event.getEntity()).thenReturn(arena.player); arena.hub.onDeath(event); }
            arena.tick(2);
            assertTrue(servants(arena).isEmpty()); assertEquals(List.of(0, 0, 0), bar(arena));
            assertEquals(2, bar(arena, second).get(2), "the other one goes on");
            arena.hub.cancel(second); arena.tick(3);
            assertEquals(0, arena.recorder.models()); assertTrue(arena.hub.summons().of(second).isEmpty());
            clean(arena);
        }
    }
}
