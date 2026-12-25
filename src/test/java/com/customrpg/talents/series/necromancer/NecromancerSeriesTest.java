package com.customrpg.talents.series.necromancer;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.talents.runtime.Summons.Summon;
import org.bukkit.Location;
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
    private static List<Summon> servants(Arena arena) { return arena.hub.summons().of(arena.player, "bones"); }
    private static Fighter figure(Arena arena, Summon summon) { return arena.fighters.stream().filter(f -> f.body == summon.body).findFirst().orElseThrow(); }
    private static String worn(Arena arena, Summon summon) { return new TreeMap<>(figure(arena, summon).worn).entrySet().stream().map(piece -> piece.getKey() + "=" + piece.getValue().getType()).toList().toString(); }
    /** Came out of a grave: it wears what it was buried in. */
    private static boolean buried(Arena arena, Summon summon) { return worn(arena, summon).contains("Helmet"); }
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
        assertEquals(2, servants(dug).stream().filter(s -> buried(dug, s)).count(), "one for every grave");
        assertEquals(List.of(0, 0, 2), bar(plain), "bare earth works too");
        assertTrue(servants(plain).stream().noneMatch(s -> buried(plain, s)));
        Summon strong = servants(dug).stream().filter(s -> buried(dug, s)).findFirst().orElseThrow(), weak = servants(plain).getFirst();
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
        assertTrue(servants(arena).stream().filter(s -> buried(arena, s)).count() == 2);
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
                assertEquals(0, bar(arena).get(2), "they are on their way"); arena.tick(NecromancerVfx.Feed.CLIMB + 1);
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

    // ---- the gate

    private static List<Summon> soldiers(Arena arena, Player owner) { return arena.hub.summons().of(owner, "legion").stream().filter(Summon::free).toList(); }
    private static List<Summon> soldiers(Arena arena) { return soldiers(arena, arena.player); }
    private static int open(Arena arena) { return (int) (20 * value(arena, "necro_gate", "open")); }

    @Test void eightDifferentSoldiersComeOutBehindTheirMasterBesideHisServants() {
        Arena arena = arena();
        arena.foe(0, 8);
        raise(arena); int servants = arena.hub.summons().of(arena.player, "bones").size();
        assertTrue(servants >= 2 && arena.cast("necro_gate"));
        arena.tick(GateVfx.OPEN + 1);
        assertTrue(soldiers(arena).getFirst().body.getLocation().getZ() < -2, "the gate is behind him");
        arena.tick(GateVfx.STEP * 7 + 1);
        assertEquals(8, soldiers(arena).size());
        assertEquals(3, soldiers(arena).stream().map(s -> worn(arena, s)).distinct().count(), "swords, throwers and a captain");
        assertEquals(1, soldiers(arena).stream().filter(s -> worn(arena, s).contains("Helmet=CYAN_BANNER") && s.body.getHeight() > 2.4).count(), "one carries the colours");
        assertEquals(servants, arena.hub.summons().of(arena.player, "bones").size(), "nobody was thrown out");
        assertTrue(arena.cast("necro_summon") || servants >= 4, "and the soldiers take nobody's place"); arena.tick(30);
        assertTrue(arena.hub.summons().of(arena.player, "bones").size() >= servants);
        assertTrue(arena.hub.of(TalentBranch.NECROMANCER).gauge(arena.player).contains("士兵 8"));
        clean(arena);
    }

    @Test void soulFireSendsTheFirstOnesOutAtOnceAndComesBackAtTheEnd() {
        Arena arena = arena(), empty = arena();
        for (int i = 0; i < 3; i++) fall(arena, -4 + i, 9);
        assertEquals(6, bar(arena).getFirst());
        assertTrue(arena.cast("necro_gate") && empty.cast("necro_gate"));
        assertEquals(0, bar(arena).getFirst());
        arena.tick(GateVfx.OPEN + 3 * GateVfx.HURRY + 1); empty.tick(GateVfx.OPEN + 3 * GateVfx.HURRY + 1);
        assertEquals(4, soldiers(arena).size()); assertEquals(2, soldiers(empty).size());
        empty.tick(open(empty) + 80);
        assertEquals(6, bar(empty).getFirst()); assertTrue(soldiers(empty).isEmpty());
        assertFalse(empty.open("necro_gate"));
        clean(arena); clean(empty);
    }

    @Test void aLoneBossGetsWhatThePowerSaysNearOrFarInTheAirOrOverAChasm() {
        for (int way = 0; way < 4; way++) {
            Arena arena = arena();
            Fighter boss = arena.foe(0, way == 1 ? 15 : 4); boss.boss = true; boss.width = 2; boss.height = 3;
            if (way == 2) { boss.at.setY(Arena.FLOOR + 6); boss.memory.put("Flying", true); }
            // A fence nobody can walk through, but low enough to look over.
            if (way == 3) arena.wall(-30, 1.8, 30, 2.4, 1.2);
            arena.lookAt(boss);
            assertTrue(arena.cast("necro_gate"));
            int first = 0;
            for (int i = 0; i < open(arena) + 100; i++) { arena.tick(1); if (first == 0 && !boss.hits.isEmpty()) first = i; }
            double k = boss.taken();
            assertEquals(k, boss.taken(DamagePool.ULTIMATE), .01);
            assertTrue(k > power(arena) * .85 && k < power(arena) * 1.1, "way " + way + ": " + k);
            assertTrue(first < 90, "nobody stands around: " + first);
            clean(arena);
        }
    }
    private static double power(Arena arena) { return arena.tree.talent("necro_gate").power(1); }

    @Test void theGateFindsAPlaceInNarrowRoomsAndNobodyWalksThroughHisMaster() {
        Arena open = arena(), room = arena(), hole = arena();
        room.wall(-20, -2.6, 20, -2, 9);
        for (double[] wall : new double[][]{{-1.2, -1.2, 1.2, -.9}, {-1.2, .9, 1.2, 1.2}, {-1.2, -1.2, -.9, 1.2}, {.9, -1.2, 1.2, 1.2}}) hole.wall(wall[0], wall[1], wall[2], wall[3], 9);
        assertTrue(open.cast("necro_gate") && room.cast("necro_gate"));
        assertFalse(hole.cast("necro_gate"), "no room at all"); assertEquals(0, soldiers(hole).size());
        open.foe(0, 6);
        double nearest = 9;
        for (int i = 0; i < 230; i++) {
            open.tick(1); room.tick(1);
            for (Summon soldier : soldiers(open)) nearest = Math.min(nearest, soldier.body.getLocation().distance(open.hero.at));
            for (Summon soldier : soldiers(room)) assertTrue(soldier.body.getLocation().getZ() > -2, "nobody comes out of the wall");
        }
        assertTrue(nearest > .8, "they pass beside him: " + nearest);
        assertEquals(8, soldiers(room).size());
        clean(open); clean(room);
    }

    @Test void inATownTheArmyIsGone() {
        Arena arena = arena();
        arena.foe(0, 5);
        assertTrue(arena.cast("necro_gate")); arena.tick(90);
        assertEquals(3, soldiers(arena).size());
        var zones = mock(com.customrpg.managers.WorldZoneManager.class);
        when(zones.isSafeZone(any(org.bukkit.Location.class))).thenReturn(true);
        when(arena.plugin.getWorldZoneManager()).thenReturn(zones);
        arena.tick(60);
        assertTrue(soldiers(arena).isEmpty() && !arena.open("necro_gate")); assertEquals(0, bar(arena).get(2));
        assertTrue(arena.recorder.models() <= 6, "only soul fire is left: " + arena.recorder.models());
        when(arena.plugin.getWorldZoneManager()).thenReturn(null); arena.tick(120);
        assertTrue(soldiers(arena).isEmpty(), "and it does not come back");
        clean(arena);
    }

    @Test void theyGoForWhomTheirMasterStrikesOrPointsAt() {
        Arena arena = arena();
        Fighter near = arena.foe(2, 3), far = arena.foe(-3, 10);
        arena.lookAt(far);
        assertTrue(arena.cast("necro_gate")); arena.tick(100);
        assertTrue(far.taken() > 0 && near.hits.isEmpty(), "the one he looked at first");
        arena.lookAt(near); arena.swing(); double before = far.taken(); arena.tick(8); before = Math.max(before, far.taken());
        for (int i = 0; i < 40; i++) { if (i % 10 == 0) arena.swing(); arena.tick(1); }
        assertEquals(before, far.taken(), .01); assertTrue(near.taken() > 0, "a wave of the hand is enough");
        arena.look(180, 0); arena.basic(far); arena.tick(60);
        assertTrue(far.taken() > before, "or an arrow");
        clean(arena);
    }

    @Test void closingEarlyPaysWhatTheSoldiersStillHaveInThem() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 4), beside = arena.foe(1.4, 4), far = arena.foe(9, 9), friend = arena.friend(-1, 4); boss.boss = true;
        arena.lookAt(boss);
        assertTrue(arena.cast("necro_gate"));
        assertFalse(arena.open("necro_gate"), "nobody is out yet");
        arena.tick(GateVfx.OPEN + 3 * GateVfx.STEP + 10);
        assertEquals(4, soldiers(arena).size());
        double blows = boss.taken();
        assertTrue(arena.again("necro_gate")); arena.tick(80);
        double burst = boss.taken() - blows;
        // Four of them carry five ninths of the power.
        assertTrue(boss.taken() > power(arena) * 5 / 9 * .85 && boss.taken() < power(arena) * 5 / 9 * 1.35, boss.taken() + " with " + burst + " at the end");
        assertTrue(burst > blows, "there was much left");
        assertTrue(beside.taken() > 0 && far.hits.isEmpty() && friend.hits.isEmpty());
        assertTrue(soldiers(arena).isEmpty() && !arena.open("necro_gate")); assertEquals(6, bar(arena).getFirst());
        double done = boss.taken(); arena.tick(200); assertEquals(done, boss.taken(), .01, "nobody comes after the gate is shut");
        assertEquals(0, arena.recorder.models() - bar(arena).getFirst(), "only the soul fire is left");
        clean(arena);
    }

    @Test void threeOfTheFallenChangeSidesButNoBossAndNobodyFromTheStory() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 6); boss.boss = true;
        Fighter story = arena.foe(3, 6);
        com.customrpg.crown.CrownTags.own(story.body, "npc");
        assertTrue(arena.cast("necro_gate")); arena.tick(2);
        arena.kill(story); arena.kill(boss); arena.tick(18);
        assertTrue(soldiers(arena).isEmpty());
        for (int i = 0; i < 5; i++) arena.kill(arena.foe(-4 + i * 2, 8));
        arena.tick(20);
        assertEquals(3, soldiers(arena).stream().filter(s -> worn(arena, s).equals("[]")).count(), "bare zombies");
        clean(arena);
    }

    @Test void aSoldierCutDownGoesOffWithHalfOfWhatItHad() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 5);
        arena.lookAt(foe);
        assertTrue(arena.cast("necro_gate")); arena.tick(80);
        Summon one = soldiers(arena).stream().filter(s -> s.nature.reach() < 4 && s.body.getLocation().distance(foe.at) < 2.8).findFirst().orElseThrow();
        foe.hits.clear();
        arena.fighters.stream().filter(f -> f.body == one.body).findFirst().orElseThrow().removed = true;
        arena.tick(3);
        double share = power(arena) / 9 * .5;
        assertTrue(foe.hits.stream().anyMatch(hit -> hit.k() > share * .5 && hit.k() <= share + .01), foe.hits.toString());
        clean(arena);
    }

    @Test void twoGatesAtOnceStayApartAndVanishWithTheirMasters() {
        Arena arena = arena();
        Player second = (Player) arena.friend(7, 0).body;
        for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank());
        Fighter foe = arena.foe(3, 6);
        raise(arena);
        assertTrue(arena.cast("necro_gate") && arena.hub.cast(second, arena.tree.talent("necro_gate"), 1));
        arena.tick(GateVfx.OPEN + 7 * GateVfx.STEP + 2);
        assertEquals(8, soldiers(arena).size()); assertEquals(8, soldiers(arena, second).size());
        assertEquals(0, arena.refused); assertEquals(0, arena.rejectedModels); assertTrue(foe.taken() > 0);
        for (Player owner : List.of(arena.player, second)) for (Summon soldier : soldiers(arena, owner)) {
            Fighter body = arena.fighters.stream().filter(f -> f.body == soldier.body).findFirst().orElseThrow();
            assertTrue(body.hits.isEmpty(), "the dead do not fight each other");
            assertTrue(soldier.target == null || soldier.target == foe.body);
        }
        arena.hub.cancel(arena.player); arena.tick(3);
        assertTrue(arena.hub.summons().of(arena.player).isEmpty()); assertEquals(8, soldiers(arena, second).size(), "the other gate stays");
        foe.hits.clear(); arena.tick(20); assertTrue(foe.taken() > 0);
        // The second one leaves while his soldiers are already running at the enemy.
        arena.tick(20 + GateVfx.FUSE); arena.hub.cancel(second); foe.hits.clear(); arena.tick(40);
        assertTrue(soldiers(arena, second).isEmpty() && foe.hits.isEmpty());
        assertEquals(0, arena.recorder.models());
        clean(arena);
    }

    // ---- the soul drain

    @Test void aSoulIsDrunkWhileOneWalksSlowly() {
        Arena arena = beginner(); arena.talents.getPlayerTalents(arena.player).setTalentLevel("necro_drain", 3);
        Fighter boss = arena.foe(0, 8), beside = arena.foe(2, 8); boss.boss = true;
        arena.hero.health = 40;
        arena.lookAt(boss);
        double pace = pace(arena);
        assertTrue(arena.cast("necro_drain")); arena.tick(2);
        assertEquals(pace / 2, pace(arena), 1e-6);
        arena.tick(70);
        assertEquals(power(arena, "necro_drain"), boss.taken(), .01); assertTrue(beside.hits.isEmpty());
        assertEquals(List.of(3, 0, 0), bar(arena));
        assertEquals(100 * 6 * value(arena, "necro_drain", "mend"), arena.hero.healed, .5);
        assertEquals(pace, pace(arena), 1e-6); assertFalse(arena.open("necro_drain"));
        clean(arena);
    }
    private static double pace(Arena arena) { return arena.player.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue(); }

    @Test void theThreadEndsByChoiceByAThrowBehindAWallAndWithAnotherSkill() {
        for (int way = 0; way < 5; way++) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 8);
            arena.lookAt(foe); double pace = pace(arena);
            assertTrue(arena.cast("necro_drain")); arena.tick(22);
            double before = foe.taken(); assertTrue(before > 0);
            switch (way) {
                case 0 -> assertTrue(arena.again("necro_drain"));
                case 1 -> arena.hero.velocity = new org.bukkit.util.Vector(1.4, .4, 0);
                case 2 -> arena.wall(-5, 4, 5, 4.6, 5);
                case 3 -> { arena.look(180, 0); assertTrue(arena.cast("necro_lance")); }
                default -> arena.hub.cancel(arena.player);
            }
            arena.tick(80);
            assertEquals(before, foe.taken(), .01, "way " + way); assertEquals(pace, pace(arena), 1e-6, "way " + way);
            clean(arena);
        }
    }

    @Test void whoeverDiesInTheThreadLeavesAGraveAndTwoMoreSouls() {
        for (int way = 0; way < 2; way++) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 8);
            arena.lookAt(foe);
            assertTrue(arena.cast("necro_drain")); arena.tick(12);
            // By the caster's hand, or by somebody else's.
            if (way == 0) arena.kill(foe); else arena.fall(foe);
            arena.tick(4);
            assertEquals(List.of(way == 0 ? 4 : 2, 1, 0), bar(arena));
            clean(arena);
        }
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

    // ---- the plague

    private static int sick(Arena arena) { return number(arena, "屍毒 "); }
    private static int number(Arena arena, String word) {
        String text = arena.hub.of(TalentBranch.NECROMANCER).gauge(arena.player);
        int at = text == null ? -1 : text.indexOf(word);
        return at < 0 ? 0 : Integer.parseInt(text.substring(at + word.length()).split("\\D")[0]);
    }
    private static Arena novice(String... known) {
        Arena arena = Arena.of(TalentBranch.NECROMANCER, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, arena.tree.talent(id).maxRank());
        return arena;
    }

    @Test void theRotWandersToTheNearestAndNobodyHasItTwice() {
        Arena arena = novice("necro_plague");
        Fighter first = arena.foe(0, 6), next = arena.foe(2, 6), third = arena.foe(5, 6), far = arena.foe(-9, 6), friend = arena.friend(0, 5);
        arena.lookAt(first);
        assertTrue(arena.cast("necro_plague"));
        arena.tick(45);
        assertTrue(first.taken() > 0 && next.hits.isEmpty(), "two seconds until it jumps");
        assertEquals(List.of(1, 0, 0), bar(arena));
        arena.tick(400);
        double full = power(arena, "necro_plague");
        assertEquals(full, first.taken(), .01, "once and no more, whoever stands beside him");
        assertEquals(full * .6, next.taken(), .01); assertEquals(full * .6, third.taken(), .01, "from the second one to the third");
        assertEquals(first.taken(), first.taken(DamagePool.DOT), .001);
        assertTrue(far.hits.isEmpty() && friend.hits.isEmpty());
        assertEquals(0, sick(arena));
        clean(arena);
    }

    @Test void whoDiesSickLeavesOneGraveAndInfectsHisNeighboursAtOnce() {
        for (int way = 0; way < 2; way++) {
            Arena arena = novice("necro_plague");
            Fighter first = arena.foe(0, 6);
            for (int i = 0; i < 7; i++) arena.foe(-3 + i, 7.5);
            arena.lookAt(first);
            assertTrue(arena.cast("necro_plague")); arena.tick(15);
            assertEquals(1, sick(arena));
            // By the caster's hand, or by somebody else's.
            if (way == 0) arena.kill(first); else arena.fall(first);
            arena.tick(2);
            assertEquals(List.of(way == 0 ? 3 : 1, 1, 0), bar(arena), "one soul more than usual, and never two graves");
            assertEquals(5, sick(arena), "five at most");
            int most = 0;
            for (int i = 0; i < 400; i++) { arena.tick(1); most = Math.max(most, sick(arena)); }
            assertEquals(5, most); assertEquals(0, sick(arena), "and it ends");
            clean(arena);
        }
    }

    @Test void aSecondDoseBeginsAgainAndTheRotEndsWithItsMaster() {
        Arena arena = novice("necro_plague");
        Fighter boss = arena.foe(0, 6); boss.boss = true; boss.width = 2; boss.height = 3.5;
        arena.lookAt(boss);
        assertTrue(arena.cast("necro_plague")); arena.tick(100);
        double before = boss.taken();
        assertTrue(arena.cast("necro_plague")); arena.tick(300);
        assertEquals(before + power(arena, "necro_plague"), boss.taken(), .01, "renewed, not stacked");
        assertTrue(arena.cast("necro_plague")); arena.tick(50); arena.hub.cancel(arena.player);
        before = boss.taken(); arena.tick(100);
        assertEquals(before, boss.taken(), .001); assertEquals(0, arena.recorder.models());
        clean(arena);
    }

    // ---- the bone armour

    private static double struck(Arena arena, LivingEntity attacker) {
        double[] damage = {10};
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        when(event.getDamage()).thenAnswer(call -> damage[0]);
        doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, arena.player, attacker, 10);
        return damage[0];
    }

    @Test void everyBoneTakesOneBlowAndFliesBack() {
        Arena arena = novice("necro_bones");
        Fighter foe = arena.foe(0, 3);
        for (int i = 0; i < 6; i++) fall(arena, -4 + i * 1.5, 6);
        int graves = bar(arena).get(1);
        assertTrue(arena.cast("necro_bones")); arena.tick(14);
        assertEquals(5, number(arena, "骨甲 ")); assertEquals(graves, bar(arena).get(1), "the graves stay whole");
        assertEquals(10, struck(arena, null), LITTLE, "a fall breaks no bone");
        double guard = value(arena, "necro_bones", "guard");
        EntityDamageEvent burn = mock(EntityDamageEvent.class); when(burn.getDamage()).thenReturn(2.0); when(burn.getCause()).thenReturn(EntityDamageEvent.DamageCause.FIRE_TICK);
        arena.hub.mitigate(burn, arena.player, foe.body, 2); assertEquals(5, number(arena, "骨甲 "), "fire breaks none either");
        for (int i = 0; i < 5; i++) {
            assertEquals(10 * (1 - guard), struck(arena, foe.body), LITTLE);
            assertEquals(10, struck(arena, foe.body), LITTLE, "one bone at a time");
            assertEquals(4 - i, number(arena, "骨甲 "));
            arena.tick(7);
        }
        assertEquals(10, struck(arena, foe.body), LITTLE);
        arena.tick(20);
        double k = foe.taken(), full = power(arena, "necro_bones");
        assertTrue(k > full && k < full * 1.6, "five splinters: " + k);
        clean(arena);
    }

    @Test void withoutTheDeadTwoBonesComeFromTheGroundAndTheyFallInTime() {
        Arena arena = novice("necro_bones", "necro_summon");
        Fighter foe = arena.foe(0, 14);
        assertTrue(arena.cast("necro_bones")); arena.tick(12);
        assertEquals(2, number(arena, "骨甲 "));
        raise(arena);
        int up = servants(arena).size();
        assertTrue(arena.cast("necro_bones")); arena.tick(12);
        assertEquals(Math.max(2, up), number(arena, "骨甲 "), "one from every servant"); assertEquals(up, servants(arena).size());
        arena.tick((int) (20 * value(arena, "necro_bones", "last")));
        assertEquals(0, number(arena, "骨甲 ")); assertEquals(10, struck(arena, foe.body), LITTLE);
        clean(arena);
    }

    // ---- the scythe

    @Test void theScytheCutsHalfACircleAndTwiceAsDeepIntoTheWeak() {
        Arena arena = novice("necro_reap");
        Fighter ahead = arena.foe(0, 4), left = arena.foe(4, .5), behind = arena.foe(0, -3), far = arena.foe(0, 7);
        Fighter weak = arena.foe(-3, 1); weak.health = weak.maxHealth * .3;
        assertTrue(arena.cast("necro_reap")); arena.tick(ReapVfx.DRAW);
        assertTrue(arena.fighters.stream().allMatch(f -> f.hits.isEmpty()), "half a second of drawing back");
        arena.tick(50);
        double full = power(arena, "necro_reap");
        // From his right to his left: the weak one is the first.
        assertEquals(full, weak.taken(), .01); assertEquals(full * .5 * .6, ahead.taken(), .01); assertEquals(full * .5 * .6, left.taken(), .01);
        assertTrue(weak.hits.getFirst().tick() < ahead.hits.getFirst().tick() && ahead.hits.getFirst().tick() < left.hits.getFirst().tick(), "one after the other");
        assertTrue(behind.hits.isEmpty() && far.hits.isEmpty()); assertEquals(1, ahead.hits.size(), "nobody fell, so it does not come back");
        clean(arena);
    }

    @Test void whoFallsByTheScytheBringsItBackOnce() {
        Arena arena = novice("necro_reap");
        Fighter boss = arena.foe(0, 4), poor = arena.foe(-3, 2), second = arena.foe(3, 2);
        boss.boss = true; poor.health = 1;
        assertTrue(arena.cast("necro_reap")); arena.tick(ReapVfx.DRAW + ReapVfx.SWEEP + 1);
        assertTrue(poor.dead()); second.health = 1;
        arena.tick(60);
        double full = power(arena, "necro_reap");
        assertTrue(second.dead(), "the way back kills as well");
        assertEquals(2, boss.hits.size(), "but there is no third cut");
        assertEquals(full * .5 * .6 * (1 + value(arena, "necro_reap", "back")), boss.taken(), .01);
        assertEquals(2, bar(arena).get(1)); assertEquals(5, bar(arena).getFirst(), "one for the cast, two for each of the dead");
        clean(arena);
    }

    @Test void theScytheTurnsWithItsMasterUntilItCuts() {
        Arena arena = novice("necro_reap");
        Fighter ahead = arena.foe(0, 4), behind = arena.foe(0, -4);
        assertTrue(arena.cast("necro_reap")); arena.tick(5); arena.look(180, 0); arena.tick(40);
        assertTrue(ahead.hits.isEmpty() && behind.taken() > 0);
        assertEquals(0, arena.recorder.models() - bar(arena).getFirst());
        clean(arena);
    }

    // ---- variants

    @Test void gravesStabAtWhomTheLanceStruckAndStay() {
        double[] taken = new double[2];
        for (int way = 0; way < 2; way++) {
            Arena arena = way == 1 ? arena() : arena().without("necro_lance_graves");
            for (int i = 0; i < 4; i++) fall(arena, -3 + i * 2, 8);
            Fighter boss = arena.foe(0, 5), beside = arena.foe(3, 5); boss.boss = true;
            arena.lookAt(boss);
            assertTrue(arena.cast("necro_lance")); arena.tick(40);
            taken[way] = boss.taken(); assertEquals(4, bar(arena).get(1)); assertTrue(beside.hits.isEmpty());
            clean(arena);
        }
        assertEquals(taken[0] * 1.3, taken[1], .01, "three spines of a tenth each");
    }

    @Test void everySecondSkeletonShootsAndKeepsItsDistance() {
        Arena arena = arena(), plain = arena().without("necro_summon_archers");
        Fighter boss = arena.foe(0, 7), same = plain.foe(0, 7); boss.boss = same.boss = true;
        for (Arena one : List.of(arena, plain)) { for (int i = 0; i < 3; i++) one.kill(one.foe(-3 + i, 12)); one.tick(2); raise(one); }
        List<Summon> archers = servants(arena).stream().filter(s -> s.nature.reach() > 5).toList();
        assertEquals(4, servants(arena).size()); assertEquals(2, archers.size()); assertTrue(servants(plain).stream().noneMatch(s -> s.nature.reach() > 5));
        arena.tick(60); plain.tick(60);
        for (Summon archer : archers) assertTrue(archer.body.getLocation().distance(boss.at) > 3.5, "keeps away: " + archer.body.getLocation().distance(boss.at));
        arena.tick(300); plain.tick(300);
        assertTrue(boss.taken() > same.taken() * .85 && boss.taken() < same.taken() * 1.25, boss.taken() + " with archers, without " + same.taken());
        assertEquals(boss.taken(), boss.taken(DamagePool.TALENT), .01);
        clean(arena);
    }

    @Test void anArcherJumpsAwayFromWhoeverComesClose() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 9);
        raise(arena); arena.tick(20);
        Summon archer = servants(arena).stream().filter(s -> s.nature.reach() > 5).findFirst().orElseThrow();
        foe.at = archer.body.getLocation().add(1, 0, 1);
        arena.tick(16);
        double away = archer.body.getLocation().distance(foe.at);
        assertTrue(away > 3.5, "after the jump: " + away);
        assertTrue(archer.body.getLocation().distance(arena.hero.at) < 16);
        clean(arena);
    }

    @Test void burstBodiesSendTheirBonesHomeAsAShield() {
        Arena arena = novice("necro_summon", "necro_sacrifice", "necro_sacrifice_bones");
        Fighter foe = arena.foe(0, 5);
        raise(arena); fall(arena, 2, 6); fall(arena, -2, 6); fall(arena, 0, 7);
        assertTrue(servants(arena).size() + bar(arena).get(1) >= 5);
        assertTrue(arena.cast("necro_sacrifice")); arena.tick(60);
        assertEquals(8, arena.hero.absorption, .01, "four of them are the most");
        arena.tick(120);
        assertEquals(0, arena.hero.absorption, .01);
        // With nobody left to blow up, an old grave under the enemy has to do.
        arena.hub.cancel(arena.player); arena.tick(5); foe.hits.clear(); arena.lookAt(foe);
        assertTrue(arena.cast("necro_sacrifice")); arena.tick(40);
        assertEquals(power(arena, "necro_sacrifice") / 3, foe.taken(), .01); assertEquals(2, arena.hero.absorption, .01);
        arena.look(180, 0); arena.hub.cancel(arena.player);
        assertFalse(arena.cast("necro_sacrifice"), "nobody in sight");
        clean(arena);
    }

    @Test void twoOfThemKeepTheirRotAndTheirBonesApart() {
        Arena arena = novice("necro_plague", "necro_bones");
        Player second = (Player) arena.friend(0, -1.5).body;
        for (String id : List.of("necro_plague", "necro_bones")) arena.talents.getPlayerTalents(second).setTalentLevel(id, 3);
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
        assertTrue(arena.cast("necro_plague") && arena.hub.cast(second, arena.tree.talent("necro_plague"), 3));
        assertTrue(arena.cast("necro_bones") && arena.hub.cast(second, arena.tree.talent("necro_bones"), 3));
        arena.tick(14);
        struck(arena, foe.body); assertEquals(1, number(arena, "骨甲 "));
        assertTrue(arena.hub.of(TalentBranch.NECROMANCER).gauge(second).contains("骨甲 2"));
        arena.hub.cancel(arena.player); arena.tick(40);
        assertNull(arena.hub.of(TalentBranch.NECROMANCER).gauge(arena.player));
        foe.hits.clear(); arena.tick(40); assertTrue(foe.taken() > 0, "the other one's rot goes on");
        clean(arena);
    }
    @Test void oneBodyFillsOneGraveHoweverManySkillsAskForIt() {
        for (int way = 0; way < 3; way++) {
            Arena arena = novice("necro_plague", "necro_drain");
            Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
            assertTrue(arena.cast("necro_plague")); arena.tick(15); arena.lookAt(foe);
            assertTrue(arena.cast("necro_drain")); arena.tick(13);
            // Somebody else's blow, one's own, or the poison itself.
            if (way == 0) arena.fall(foe); else if (way == 1) arena.kill(foe); else foe.health = 1;
            arena.tick(25);
            assertTrue(foe.dead()); assertEquals(1, bar(arena).get(1), "way " + way); assertEquals(0, sick(arena));
            clean(arena);
        }
    }
    @Test void anArcherDoesNotJumpIntoAPit() {
        Arena arena = arena();
        // A roof with a gap in it, two blocks behind the archer.
        arena.wall(-9, -9, 9, 4, 5); arena.wall(-9, 7, 9, 20, 5);
        arena.hero.at.setY(Arena.FLOOR + 5); arena.hero.at.setZ(-3); arena.tick(1);
        raise(arena); arena.tick(20);
        Summon archer = servants(arena).stream().filter(s -> s.nature.reach() > 5).findFirst().orElseThrow();
        Fighter foe = arena.foe(0, 0); foe.at.setY(Arena.FLOOR + 5);
        for (int i = 0; i < 6; i++) {
            archer.body.teleport(new Location(arena.world, 0, Arena.FLOOR + 5, 3.4)); foe.at.setZ(2); foe.at.setX(0);
            for (int t = 0; t < 35; t++) { arena.tick(1); assertTrue(archer.body.getLocation().getY() > Arena.FLOOR + 4.9, "fell at " + archer.body.getLocation()); }
        }
        clean(arena);
    }

    // ---- the bodies

    @Test void onlyZombiesAndSkeletonsEverComeInTurns() {
        Arena arena = arena(), plain = arena().without("necro_summon_archers");
        fall(arena, 2, 4); fall(arena, -2, 4); fall(plain, 2, 4); fall(plain, -2, 4);
        raise(arena); raise(plain);
        assertEquals(List.of("[Chestplate=IRON_CHESTPLATE, Helmet=IRON_HELMET]", "[Helmet=IRON_HELMET, ItemInMainHand=BOW]", "[]", "[ItemInMainHand=BOW]"), servants(arena).stream().map(s -> worn(arena, s)).toList());
        assertEquals(List.of("[Chestplate=IRON_CHESTPLATE, Helmet=IRON_HELMET]", "[Helmet=IRON_HELMET, ItemInMainHand=IRON_SWORD]", "[]", "[ItemInMainHand=STONE_SWORD]"), servants(plain).stream().map(s -> worn(plain, s)).toList());
        for (Summon gone : servants(plain).stream().filter(s -> s.body instanceof Skeleton).toList()) figure(plain, gone).removed = true;
        plain.tick(2); raise(plain);
        assertEquals(2, servants(plain).stream().filter(s -> s.body instanceof Skeleton).count(), "the missing ones come back");
        // Everything the branch can call, with somebody to change sides.
        arena.foe(0, 6); assertTrue(arena.cast("necro_colossus") && arena.cast("necro_gate"));
        Set<Class<?>> kinds = new HashSet<>();
        for (int i = 0; i < 330; i++) {
            if (i == 60) arena.kill(arena.monster(Stray.class, EntityType.STRAY, 4, 6)); if (i == 80) arena.kill(arena.monster(Spider.class, EntityType.SPIDER, -4, 6));
            arena.tick(1);
            for (Summon summon : arena.hub.summons().of(arena.player)) kinds.add(summon.body.getType().getEntityClass());
        }
        assertEquals(Set.of(Zombie.class, Skeleton.class), kinds);
        clean(arena); clean(plain);
    }

    @Test void theyClimbOutOfTheGroundAndNobodyTouchesThemOnTheWay() {
        Arena arena = arena();
        arena.foe(0, 5);
        assertTrue(arena.cast("necro_summon")); arena.tick(1);
        Summon first = servants(arena).getFirst();
        assertTrue(first.rising() && first.body.isInvulnerable() && first.body.getLocation().getY() < Arena.FLOOR - 1.9);
        assertEquals(0, bar(arena).get(2));
        double before = first.body.getLocation().getY();
        for (int i = 2; i < NecromancerVfx.Rise.OUT; i++) { arena.tick(1); double y = first.body.getLocation().getY(); assertTrue(y >= before - 1e-9 && y <= Arena.FLOOR + .05, i + ": " + before + " " + y); before = y; }
        arena.tick(1);
        assertTrue(first.free() && !first.body.isInvulnerable()); assertEquals(Arena.FLOOR, first.body.getLocation().getY(), .05);
        // The master falls while others are still half in the ground.
        arena.tick(400); arena.hub.cancel(arena.player); arena.tick(5);
        assertTrue(arena.cast("necro_summon")); arena.tick(6); arena.hub.cancel(arena.player); arena.tick(40);
        assertTrue(arena.hub.summons().of(arena.player).isEmpty()); assertEquals(0, bar(arena).get(1), "and leaves no graves");
        assertEquals(0, arena.recorder.models());
        clean(arena);
    }

    @Test void theGiantIsARealSkeletonNobodyCanHurtAndNothingStaysOfIt() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6);
        raise(arena); arena.lookAt(foe);
        assertTrue(arena.cast("necro_colossus")); arena.tick(Titan.RISE);
        Summon giant = arena.hub.summons().of(arena.player, "giant").getFirst();
        assertTrue(giant.body instanceof Skeleton && giant.body.getHeight() > 5.5 && worn(arena, giant).equals("[ItemInMainHand=MACE]"));
        assertFalse(giant.free() || arena.hub.targeting().enemy(arena.player, giant.body) || servants(arena).contains(giant));
        var hit = mock(EntityDamageEvent.class); when(hit.getEntity()).thenReturn(giant.body); when(hit.getCause()).thenReturn(EntityDamageEvent.DamageCause.VOID);
        arena.hub.summons().onDamage(hit); verify(hit).setCancelled(true);
        double small = giant.body.getHeight(), y = giant.body.getLocation().getY();
        assertTrue(y < Arena.FLOOR - 2 && y > Arena.FLOOR - 2.8, "up to the waist: " + y);
        assertTrue(arena.again("necro_colossus")); arena.tick(40);
        assertTrue(giant.body.getHeight() > small + 1, "it grows"); assertTrue(worn(arena, giant).contains("Chestplate=IRON_CHESTPLATE"), worn(arena, giant));
        arena.tick(140);
        assertTrue(giant.gone() && arena.hub.summons().of(arena.player).isEmpty());
        // A second one takes the place of the first, also in the middle of its meal, and a low roof keeps it small.
        arena.wall(-9, 2, 9, 12, 0); raise(arena); assertTrue(arena.cast("necro_colossus")); arena.tick(3); assertTrue(arena.again("necro_colossus")); arena.tick(2);
        assertTrue(arena.cast("necro_colossus")); arena.tick(2);
        assertEquals(1, arena.hub.summons().of(arena.player).size());
        arena.hub.cancel(arena.player); arena.tick(30); assertTrue(arena.hub.summons().of(arena.player).isEmpty()); assertEquals(0, arena.recorder.models());
        clean(arena);
    }

    @Test void aLowRoofKeepsTheGiantSmall() {
        Titan free = new Titan(new com.customrpg.vfx.VfxMath.V(0, 0, 1), 9), low = new Titan(new com.customrpg.vfx.VfxMath.V(0, 0, 1), 3);
        for (int i = 0; i < 4; i++) { free.eat(); low.eat(); }
        for (int t = 0; t < 60; t++) { free.tick(t, null); low.tick(t, null); }
        assertEquals(4.5, free.size, .01); assertTrue(low.size * 2 - low.sunk < 3, "its head stays under the roof");
    }

    @Test void aFlameOverTheHeadTellsFriendFromFoe() {
        Arena arena = arena().without("necro_return");
        fall(arena, 2, 4); raise(arena); arena.keepFrames = true; arena.tick(1);
        for (Summon servant : servants(arena)) {
            Location at = servant.body.getLocation();
            var signs = arena.frames.getLast().bodies().stream().filter(b -> b.look().id().equals("soul_fire") && Math.hypot(b.at().x() - at.getX(), b.at().z() - at.getZ()) < .3 && b.at().y() > at.getY()).toList();
            assertEquals(1, signs.size()); assertTrue(signs.getFirst().at().y() - signs.getFirst().scale().y() / 2 > at.getY() + 2, "above the head, not in the chest");
            assertEquals(buried(arena, servant), signs.getFirst().scale().y() > .38, "larger for those from graves");
        }
        clean(arena);
    }
}
