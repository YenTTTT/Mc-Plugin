package com.customrpg.talents.series.fire;

import com.customrpg.balance.DamagePool;
import com.customrpg.managers.TalentSkillManager;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FireSeriesTest {
    private static final String HEART = "fire_heart", STAR = "fire_starfall";
    private static final int FALL = FireVfx.Star.FALL;
    private static Arena knowing(int rank, String... known) {
        Arena arena = Arena.of(TalentBranch.FIRE, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, rank);
        return arena;
    }
    private static Fighter boss(Arena arena, double x, double z) { Fighter foe = arena.foe(x, z); foe.boss = true; return foe; }
    private static double power(Arena arena, String id) { Talent talent = arena.tree.talent(id); return talent.power(talent.maxRank()); }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.FIRE).gauge(player)); }
    private static int embers(Arena arena) { String text = gauge(arena, arena.player); return text.contains("餘燼") ? Integer.parseInt(text.replaceAll(".*餘燼 (\\d+).*", "$1")) : 0; }
    private static int seconds(Arena arena) { return (int) (arena.tree.talent(HEART).value("seconds", 1) * 20); }
    private static List<Hit> own(Fighter foe) { return foe.hits.stream().filter(hit -> hit.pool() == DamagePool.ULTIMATE).toList(); }
    /** Weapon hits arrive with the next tick. */
    private static void hits(Arena arena, Fighter foe, int times) { for (int i = 0; i < times; i++) arena.basic(foe); arena.tick(1); }
    private static void light(Arena arena) { assertTrue(arena.cast(HEART)); arena.tick(FireSeries.WAKE - 1); }

    @Test void fireSkillsAreReadyFreeAndTwiceAsFastWhileTheHeartBurns() {
        Arena arena = knowing(1, HEART);
        var cooldowns = mock(TalentSkillManager.class); when(arena.plugin.getTalentSkillManager()).thenReturn(cooldowns);
        Talent spark = arena.tree.talent("fire_spark"), other = Arena.bundled(TalentBranch.BOW).talents().values().stream().filter(t -> t.type() == TalentType.ACTIVE).findFirst().orElseThrow();
        assertEquals(1, arena.hub.price(arena.player, spark));
        assertTrue(arena.cast(HEART));
        for (Talent talent : arena.tree.talents().values()) if (talent.type() == TalentType.ACTIVE) verify(cooldowns).reduceCooldown(arena.player, talent.id(), talent.cooldown());
        verifyNoMoreInteractions(cooldowns);
        assertEquals(0, arena.hub.price(arena.player, spark)); assertEquals(.5, arena.hub.cooling(arena.player, spark));
        for (Talent foreign : List.of(other, arena.tree.talent(HEART))) { assertEquals(1, arena.hub.price(arena.player, foreign)); assertEquals(1, arena.hub.cooling(arena.player, foreign)); }
        arena.tick(seconds(arena) - 1); assertTrue(gauge(arena, arena.player).contains("焚心"));
        arena.tick(2);
        assertEquals(1, arena.hub.price(arena.player, spark)); assertEquals(1, arena.hub.cooling(arena.player, spark));
        assertFalse(gauge(arena, arena.player).contains("焚心")); assertFalse(arena.open(HEART));
    }
    @Test void everyHitLeavesOneEmberMore() {
        Arena arena = knowing(1, HEART, STAR); Fighter foe = arena.foe(0, 5); arena.lookAt(foe);
        hits(arena, foe, 1); assertEquals(1, embers(arena));
        light(arena); hits(arena, foe, 1); assertEquals(3, embers(arena));
        assertTrue(arena.cast(STAR)); arena.tick(30);
        assertFalse(own(foe).isEmpty(), "every star leaves two and fills it to five");
    }
    @Test void fiveIsFullHereAndWhatIsAboveStays() {
        Arena arena = knowing(1, HEART); arena.talents.getPlayerTalents(arena.player).setTalentLevel("fire_kindling", 3);
        Fighter foe = boss(arena, 0, 5);
        hits(arena, foe, 8); assertEquals(8, embers(arena));
        light(arena); assertTrue(own(foe).isEmpty());
        arena.tick(1); assertEquals(3, embers(arena));
        arena.tick(FireVfx.Flares.FUSE);
        assertEquals(power(arena, HEART) / 6, foe.taken(DamagePool.ULTIMATE), 1e-6);
        // Fed at once, it still has to rest before it goes off again.
        hits(arena, foe, 4); arena.tick(12); assertEquals(1, own(foe).size());
        arena.tick(FireSeries.REST - 12); assertEquals(2, own(foe).size());
    }
    /** A player with the four skills that fit on the keys, and one with nothing but a weapon. */
    private static double fight(Arena arena, Fighter target, int pace, boolean skills) {
        Map<String, Integer> ready = new HashMap<>();
        assertTrue(arena.cast(HEART));
        for (int t = 0; t < seconds(arena); t++) {
            arena.lookAt(target);
            if (t % pace == pace - 1) arena.strike(target);
            if (skills && t % 20 == 10) for (String id : List.of("fire_serpent", STAR, "fire_wave", "fire_spark")) if (ready.getOrDefault(id, 0) <= t && arena.cast(id)) { ready.put(id, t + (int) (arena.tree.talent(id).cooldown() * 10)); break; }
            arena.tick(1);
        }
        arena.tick(30);
        return target.taken(DamagePool.ULTIMATE) / power(arena, HEART);
    }
    @Test void aLoneBossTakesWhatThePowerSays() {
        for (int pace : new int[]{10, 13, 20}) for (boolean skills : new boolean[]{true, false}) {
            Arena arena = Arena.of(TalentBranch.FIRE); Fighter boss = boss(arena, 0, 4);
            double share = fight(arena, boss, pace, skills);
            System.out.printf("heart: a hit every %d ticks, skills %s: %.2f of its power%n", pace, skills, share);
            assertTrue(share <= 1.001, "never more than six"); assertTrue(share >= (skills ? .8 : pace == 20 ? .5 : .65), pace + " " + skills + " " + share);
        }
    }
    @Test void threeEnemiesLightEachOtherAndFriendsStayCool() {
        Arena arena = Arena.of(TalentBranch.FIRE);
        Fighter main = arena.foe(0, 4), left = arena.foe(1.5, 4.5), right = arena.foe(-1.5, 4.5), friend = arena.friend(.5, 3.5);
        double share = fight(arena, main, 13, true), side = (left.taken(DamagePool.ULTIMATE) + right.taken(DamagePool.ULTIMATE)) / 2 / power(arena, HEART);
        System.out.printf("heart, three enemies: %.2f for the one in front, %.2f for the others%n", share, side);
        assertTrue(share >= .8 && share <= 1.001 && side >= .5 && side <= 1.001); assertTrue(friend.hits.isEmpty());
    }
    @Test void aChainRunsThroughTheCrowdAsAWaveAndEnds() {
        Arena arena = knowing(1, HEART);
        List<Fighter> row = new ArrayList<>(); for (int i = 0; i < 6; i++) row.add(arena.foe(0, 4 + i * 2.5));
        for (Fighter foe : row) hits(arena, foe, foe == row.getFirst() ? 5 : 3);
        light(arena); arena.tick(150);
        for (int i = 1; i < row.size(); i++) {
            long before = own(row.get(i - 1)).getFirst().tick(), here = own(row.get(i)).getFirst().tick();
            assertTrue(here - before >= FireSeries.LEAP + FireVfx.Flares.FUSE && here - before <= 16, "the fire reaches enemy " + i + " after " + (here - before) + " ticks");
        }
        // A dense crowd feeds itself, but nobody burns more than six times.
        Arena dense = knowing(1, HEART); List<Fighter> crowd = new ArrayList<>();
        for (int i = 0; i < 12; i++) crowd.add(dense.foe(-1.5 + i % 4, 4 + i / 4));
        for (Fighter foe : crowd) hits(dense, foe, 5);
        light(dense); dense.tick(seconds(dense) + 40);
        for (Fighter foe : crowd) assertTrue(own(foe).size() >= 2 && own(foe).size() <= 6, own(foe).size() + " times");
        assertEquals(0, dense.refused); assertEquals(0, dense.rejectedModels);
    }
    @Test void theHeartCanBeThrownButPlayingOnIsWorthMore() {
        double early = 0, late = 0;
        for (int wait : new int[]{30, 150}) {
            Arena arena = knowing(1, HEART); Fighter boss = boss(arena, 0, 7), near = arena.foe(1.5, 7.5), far = arena.foe(6, 7), friend = arena.friend(-1, 7);
            arena.cast(HEART); arena.tick(5); assertTrue(arena.again(HEART)); arena.tick(3);
            assertTrue(arena.open(HEART) && gauge(arena, arena.player).contains("焚心"), "a double press does not throw it away");
            arena.tick(wait - 8); arena.lookAt(boss); assertTrue(arena.again(HEART)); assertFalse(arena.open(HEART));
            assertEquals(1, arena.hub.price(arena.player, arena.tree.talent("fire_spark")));
            arena.tick(12);
            double got = boss.taken(DamagePool.ULTIMATE);
            assertEquals(.6 * (seconds(arena) - wait) / seconds(arena), got / power(arena, HEART), .01);
            assertEquals(got * .6, near.taken(), 1e-6); assertTrue(far.hits.isEmpty() && friend.hits.isEmpty());
            if (wait == 30) early = got; else late = got;
            arena.settle(240); assertEquals(0, arena.recorder.models());
        }
        assertTrue(early > late * 3); assertTrue(early < .55 * 6);
    }
    @Test void theHeartGoesOutWithItsOwnerAndBelongsToOnePlayer() {
        Arena arena = knowing(1, HEART); Fighter boss = boss(arena, 0, 5);
        Player second = (Player) arena.friend(2, 0).body; arena.talents.getPlayerTalents(second).setTalentLevel(HEART, 1);
        light(arena); assertTrue(arena.hub.cast(second, arena.tree.talent(HEART), 1)); arena.tick(12);
        hits(arena, boss, 3); arena.tick(2);
        arena.hub.cancel(arena.player); arena.tick(60);
        assertTrue(boss.hits.isEmpty(), "the fuse was cut"); assertEquals(1, arena.hub.price(arena.player, arena.tree.talent("fire_spark"))); assertFalse(arena.open(HEART));
        assertEquals(0, arena.hub.price(second, arena.tree.talent("fire_spark"))); assertTrue(gauge(arena, second).contains("焚心"));
        for (int i = 0; i < 3; i++) arena.hub.basicHit(second, boss.body, 20);
        arena.tick(10); assertEquals(1, own(boss).size());
        arena.hub.cancel(second); arena.settle(240); assertEquals(0, arena.recorder.models());
    }

    /** Once the opening is over, nothing of it may hang in front of the eyes. */
    @Test void theCasterStillSeesTheFight() {
        for (int pitch : new int[]{0, 20, 40}) {
            Arena arena = knowing(1, HEART); arena.look(0, pitch); assertTrue(arena.cast(HEART)); arena.keepFrames = true; arena.tick(seconds(arena) + 25);
            V eye = new V(0, Arena.FLOOR + 1.62, 0), look = new V(0, -Math.sin(Math.toRadians(pitch)), Math.cos(Math.toRadians(pitch)));
            for (var frame : arena.frames.subList(FireSeries.WAKE + 20, arena.frames.size())) for (var body : frame.bodies()) {
                V way = body.at().sub(eye);
                assertTrue(way.length() > 1.4 || way.unit().dot(look) < Math.cos(Math.toRadians(35)), "a model at " + way + " while looking down by " + pitch);
            }
        }
    }

    @Test void theStarLandsWhereOneLooksAtLast() {
        Arena arena = knowing(3, STAR); Fighter first = arena.foe(0, 10), next = arena.foe(6, 10);
        arena.lookAt(first); assertTrue(arena.cast(STAR));
        arena.tick(4); arena.lookAt(next); arena.tick(FALL - 5); assertTrue(next.hits.isEmpty());
        arena.tick(1);
        assertEquals(power(arena, STAR), next.taken(), 1e-6); assertTrue(first.hits.isEmpty()); assertEquals(2, embers(arena)); assertTrue(next.velocity.getY() > .3 || next.at.getY() > Arena.FLOOR);
    }
    @Test void theStarHasWeightAndDoesNotJumpThroughWalls() {
        Arena slow = knowing(3, STAR); Fighter near = slow.foe(0, 4), away = slow.foe(0, 17.5);
        slow.look(0, 60); assertTrue(slow.cast(STAR)); slow.tick(FALL - 8); near.at.setX(12); slow.lookAt(away); slow.tick(10);
        assertTrue(away.hits.isEmpty(), "eight ticks are too short for that way");
        Arena walled = knowing(3, STAR); Fighter hidden = walled.foe(4, 8);
        walled.wall(2, 2, 2.4, 14, 1.2);
        walled.look(0, 11); assertTrue(walled.cast(STAR)); walled.tick(2); walled.lookAt(hidden); walled.tick(FALL);
        assertTrue(hidden.hits.isEmpty(), "the mark stops at the wall");
    }
    @Test void aBurningHeartCallsThreeStarsThatShareOneCrosshair() {
        Arena arena = Arena.of(TalentBranch.FIRE); Fighter boss = boss(arena, 0, 9);
        light(arena); arena.lookAt(boss); assertTrue(arena.cast(STAR)); arena.tick(FALL + 12);
        List<Hit> hits = boss.hits.stream().filter(hit -> hit.pool() == DamagePool.TALENT).toList();
        assertEquals(3, hits.size()); assertEquals(power(arena, STAR), boss.taken(DamagePool.TALENT), 1e-6);
        assertEquals(3, hits.stream().map(Hit::tick).distinct().count());
        // Together they cover more ground than one.
        Arena wide = Arena.of(TalentBranch.FIRE); wide.lookAt(wide.foe(0, 9)); Fighter side = wide.foe(4.6, 8.4);
        light(wide); wide.cast(STAR); wide.tick(FALL + 12); assertFalse(side.hits.isEmpty());
        Arena single = Arena.of(TalentBranch.FIRE); single.lookAt(single.foe(0, 9)); Fighter cold = single.foe(4.6, 8.4);
        single.cast(STAR); single.tick(FALL + 12); assertTrue(cold.hits.isEmpty());
    }

    // ---- breath, keg, stove

    private static final String BREATH = "fire_breath", FUSE = "fire_fuse", HEARTH = "fire_hearth";
    private static double pace(Arena arena) { var speed = arena.player.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED); return speed.getValue() / speed.getBaseValue(); }

    @Test void aLongerBreathReachesFartherAndBurnsHotter() {
        double[] near = new double[2], away = new double[2]; int[] left = new int[2];
        for (int i = 0; i < 2; i++) {
            Arena arena = knowing(3, BREATH); Fighter close = arena.foe(0, 4), far = arena.foe(0, 9), behind = arena.foe(0, -3);
            arena.look(0, 5); assertTrue(arena.cast(BREATH)); arena.tick(2);
            assertEquals(.5, pace(arena), 1e-6);
            if (i == 0) { arena.again(BREATH); arena.tick(6); assertTrue(close.hits.isEmpty(), "half a second is the least"); }
            arena.tick(70);
            assertEquals(1, pace(arena), 1e-6); assertTrue(behind.hits.isEmpty());
            near[i] = close.taken(); away[i] = far.taken(); left[i] = embers(arena);
        }
        double power = power(knowing(3, BREATH), BREATH);
        assertEquals(.55 * power, near[0], 1e-6); assertEquals(0, away[0]); assertEquals(1, left[0]);
        assertEquals(power, near[1], 1e-6); assertTrue(away[1] >= .45 * power); assertTrue(left[1] >= 5, "three and at least two: " + left[1]);
    }
    @Test void theStreamFollowsTheCrosshairAndStopsAtWalls() {
        Arena arena = knowing(3, BREATH); Fighter left = arena.foe(5, 5), right = arena.foe(-5, 5);
        arena.lookAt(left); arena.cast(BREATH); arena.tick(46); assertFalse(left.hits.isEmpty()); assertTrue(right.hits.isEmpty());
        arena.lookAt(right); arena.tick(20); assertFalse(right.hits.isEmpty()); assertTrue(left.taken() < power(arena, BREATH));
        Arena walled = knowing(3, BREATH); Fighter hidden = walled.foe(0, 6); walled.wall(-3, 3, 3, 3.5, 4); walled.look(0, 0);
        walled.cast(BREATH); walled.tick(70); assertTrue(hidden.hits.isEmpty());
    }
    @Test void aStunMakesTheBreathGoDownTheWrongWay() {
        Arena arena = knowing(3, BREATH); Fighter foe = arena.foe(0, 4);
        var cooldowns = mock(TalentSkillManager.class); when(arena.plugin.getTalentSkillManager()).thenReturn(cooldowns);
        arena.cast(BREATH); arena.tick(15); arena.hub.controls().stun(null, arena.player, 10); arena.tick(60);
        assertTrue(foe.hits.isEmpty()); assertFalse(arena.open(BREATH)); assertEquals(1, pace(arena), 1e-6);
        verify(cooldowns).reduceCooldown(arena.player, BREATH, 4.5);
        assertTrue(arena.cast(BREATH), "one can try again");
        arena.tick(5); arena.hub.cancel(arena.player); arena.tick(80);
        assertTrue(foe.hits.isEmpty()); assertEquals(1, pace(arena), 1e-6); assertFalse(gauge(arena, arena.player).contains("吸氣"));
    }
    @Test void aStunInTheMiddleOfTheStreamEndsIt() {
        Arena arena = knowing(3, BREATH); Fighter foe = arena.foe(0, 4);
        arena.lookAt(foe); arena.cast(BREATH); arena.tick(46); int before = foe.hits.size(); assertTrue(before > 0 && before < 4);
        arena.hub.controls().stun(null, arena.player, 6); arena.tick(40);
        assertEquals(before, foe.hits.size()); assertEquals(1, pace(arena), 1e-6); assertTrue(arena.cast(BREATH));
    }
    private static long bang(Fighter foe) { return foe.hits.stream().mapToLong(Hit::tick).min().orElse(-1); }
    @Test void embersEatTheCordAndMakeTheBangLarger() {
        Arena slow = knowing(3, FUSE), fed = knowing(3, FUSE); Fighter calm = boss(slow, 0, 5), hot = boss(fed, 0, 5);
        for (Arena arena : List.of(slow, fed)) { arena.lookAt(arena == slow ? calm : hot); assertTrue(arena.cast(FUSE)); assertFalse(arena.cast(FUSE), "one keg on a body"); }
        fed.tick(20); hits(fed, hot, 8);
        slow.tick(200); fed.tick(200);
        double power = power(slow, FUSE);
        assertEquals(power, calm.taken(), 1e-6); assertEquals(power * 1.3, hot.taken(), 1e-6);
        assertTrue(Math.abs(bang(calm) - bang(hot) - 64) <= 1, bang(calm) + " " + bang(hot));
    }
    @Test void theBangHandsOutShortCordsThatEndThere() {
        Arena arena = Arena.of(TalentBranch.FIRE); List<Fighter> crowd = new ArrayList<>();
        for (int i = 0; i < 5; i++) crowd.add(arena.foe(-1 + i * .5, 5 + i % 2 * .8));
        arena.lookAt(crowd.getFirst()); assertTrue(arena.cast(FUSE));
        for (int t = 0; t < 300; t++) { arena.tick(1); if (t % 12 == 0 && t < 100) arena.basic(crowd.getFirst()); }
        double power = power(arena, FUSE), all = crowd.stream().mapToDouble(Fighter::taken).sum();
        System.out.printf("fuse, five close together: %.2f of its power at most, %.2f in all%n", crowd.stream().mapToDouble(Fighter::taken).max().orElseThrow() / power, all / power);
        for (Fighter foe : crowd) assertTrue(foe.hits.size() <= 2 && foe.taken() <= power * 1.6, foe.hits.size() + " hits, " + foe.taken());
        arena.tick(300); assertEquals(all, crowd.stream().mapToDouble(Fighter::taken).sum(), 1e-9, "it is over");
    }
    /** Heart, keg, breath, stove and detonation on five enemies who stand on each other's feet: every chain has to end. */
    @Test void nothingFeedsItselfForEver() {
        Arena arena = Arena.of(TalentBranch.FIRE); List<Fighter> crowd = new ArrayList<>();
        for (int i = 0; i < 5; i++) crowd.add(arena.foe(-1 + i * .5, 4 + i % 2 * .8));
        arena.lookAt(crowd.getFirst()); assertTrue(arena.cast(HEART));
        for (String id : List.of(FUSE, HEARTH, "fire_wave", BREATH, "fire_spark", "fire_detonate")) { arena.cast(id); arena.tick(18); }
        arena.tick(260);
        for (Fighter foe : crowd) assertTrue(own(foe).size() <= 6, own(foe).size() + " times");
        double before = crowd.stream().mapToDouble(Fighter::taken).sum(); arena.tick(300);
        assertEquals(before, crowd.stream().mapToDouble(Fighter::taken).sum(), 1e-9); assertEquals(0, arena.refused);
        System.out.printf("everything on five enemies: %.1f for each of them, %.1f of it by the heart%n", before / 5, crowd.stream().mapToDouble(foe -> foe.taken(DamagePool.ULTIMATE)).sum() / 5);
    }
    @Test void aKegIsLeftBehindByWhoeverGoesToAnotherWorld() {
        Arena arena = Arena.of(TalentBranch.FIRE); Fighter bearer = arena.foe(0, 5), beside = arena.foe(1, 5.5);
        arena.lookAt(bearer); assertTrue(arena.cast(FUSE)); arena.tick(10); arena.depart(bearer); arena.tick(160);
        assertEquals(0, bearer.taken(), 1e-9); assertEquals(0, beside.taken(), 1e-9); assertEquals(0, arena.recorder.models());
    }
    @Test void aKegGoesOffWhenItsBearerFalls() {
        Arena arena = knowing(3, FUSE); Fighter bearer = arena.foe(0, 5), near = arena.foe(2, 5), far = arena.foe(6, 5);
        arena.lookAt(bearer); arena.cast(FUSE); arena.tick(20); assertTrue(near.hits.isEmpty());
        arena.kill(bearer); arena.tick(3);
        assertEquals(.6 * power(arena, FUSE), near.taken(), 1e-6); assertTrue(far.hits.isEmpty());
        arena.tick(80); assertEquals(power(arena, FUSE), near.taken(), 1e-6);
        // Whoever cancels takes the kegs along.
        arena.lookAt(near); arena.cast(FUSE); arena.tick(10); arena.hub.cancel(arena.player); double before = near.taken(); arena.tick(200); assertEquals(before, near.taken(), 1e-9);
        arena.settle(100); assertEquals(0, arena.recorder.models());
    }
    @Test void everybodyAtTheStoveLeavesEmbersOfItsHost() {
        Arena arena = knowing(3, HEARTH); Fighter foe = boss(arena, 0, 6), friend = arena.friend(1, 2), stranger = arena.friend(12, 0);
        friend.health = arena.hero.health = 50;
        assertTrue(arena.cast(HEARTH)); arena.tick(1);
        arena.basic(friend, foe); arena.basic(friend, foe); arena.basic(stranger, foe); arena.tick(2); assertEquals(1, embers(arena), "one in twelve ticks, and only from those who sit there");
        arena.tick(12); arena.basic(friend, foe); arena.tick(2); assertEquals(2, embers(arena));
        arena.basic(foe); arena.tick(2); assertEquals(4, embers(arena), "the host leaves his own and one more");
        arena.tick(200);
        assertEquals(58, friend.health, 1e-6); assertEquals(58, arena.hero.health, 1e-6); assertEquals(0, stranger.healed);
        assertTrue(foe.taken() < .25 * power(arena, HEARTH)); assertFalse(arena.open(HEARTH));
    }
    @Test void embersNeverStickToFriends() {
        Arena arena = knowing(3, HEARTH); Fighter friend = arena.friend(1, 2), other = arena.friend(0, 3);
        assertTrue(arena.cast(HEARTH)); arena.tick(1);
        arena.basic(friend, other); arena.basic(other); arena.tick(3);
        assertEquals(0, embers(arena));
    }
    @Test void theKickCarriesMostOfItAndGoesWhereOneLooks() {
        Arena arena = knowing(3, HEARTH); Fighter ahead = arena.foe(0, 7), side = arena.foe(7, 2), friend = arena.friend(0, 4);
        arena.cast(HEARTH); arena.tick(4); assertTrue(arena.again(HEARTH)); arena.tick(10); assertTrue(ahead.hits.isEmpty() && arena.open(HEARTH), "not at once");
        arena.hero.at.setX(20); arena.again(HEARTH); arena.tick(20); assertTrue(ahead.hits.isEmpty() && arena.open(HEARTH), "not from afar");
        arena.hero.at.setX(0); arena.look(0, 10); arena.again(HEARTH); arena.tick(20);
        assertTrue(ahead.taken() >= .85 * power(arena, HEARTH) - 1e-6); assertTrue(side.taken() < .1); assertTrue(friend.hits.isEmpty()); assertFalse(arena.open(HEARTH));
        double healed = friend.healed; arena.tick(100); assertEquals(healed, friend.healed, 1e-9);
        assertEquals(0, arena.recorder.models() - embers(arena), 5, "only the embers are left");
    }

    // ---- variants

    @Test void aSparkSkipsToTwoMoreButNotToTheSameOne() {
        Arena arena = Arena.of(TalentBranch.FIRE), plain = Arena.of(TalentBranch.FIRE).without("fire_spark_skip");
        double power = power(arena, "fire_spark");
        for (Arena one : List.of(arena, plain)) {
            Fighter first = one.foe(0, 6), second = one.foe(2.5, 7), third = one.foe(-1, 9), late = one.foe(-3, 10);
            one.lookAt(first); one.cast("fire_spark"); one.tick(70);
            assertEquals(power, first.taken(), 1e-6);
            for (Fighter other : List.of(second, third)) assertEquals(one == arena ? .4 * power : 0, other.taken(), 1e-6);
            assertTrue(late.hits.isEmpty());
        }
    }
    @Test void theReturningWallBringsThemHalfWayBack() {
        for (double far : new double[]{4, 6}) {
            Arena arena = Arena.of(TalentBranch.FIRE), plain = Arena.of(TalentBranch.FIRE).without("fire_wave_back");
            Fighter foe = arena.foe(0, far), other = plain.foe(0, far);
            for (Arena one : List.of(arena, plain)) { one.look(0, 0); one.cast("fire_wave"); one.tick(50); }
            System.out.printf("wall from %.0f: back at %.1f, without %.1f%n", far, foe.at.getZ(), other.at.getZ());
            assertTrue(foe.at.getZ() > 1 && foe.at.getZ() < far * .75, "stands at " + foe.at.getZ()); assertTrue(other.at.getZ() > far);
            assertEquals(1.25, foe.taken() / other.taken(), .001);
        }
    }
    @Test void theFootprintsGoOffInOrder() {
        Arena arena = Arena.of(TalentBranch.FIRE); Fighter early = arena.foe(1.6, 1), late = arena.foe(1.6, 7), wide = arena.foe(4, 4);
        arena.look(0, 0); assertTrue(arena.cast("fire_rush")); arena.tick(3); assertFalse(arena.open("fire_rush"));
        arena.tick(6); early.hits.clear(); late.hits.clear(); int marks = embers(arena);
        assertTrue(arena.again("fire_rush")); arena.tick(24);
        assertEquals(1, early.hits.size()); assertEquals(1, late.hits.size()); assertTrue(wide.hits.isEmpty());
        assertTrue(late.hits.getFirst().tick() - early.hits.getFirst().tick() >= 6);
        assertEquals(.3 * power(arena, "fire_rush"), early.taken(), 1e-6); assertTrue(embers(arena) > marks); assertFalse(arena.open("fire_rush"));
        int now = embers(arena); arena.tick(60); assertEquals(now, embers(arena), "burnt out prints lay no more embers");
        Arena plain = Arena.of(TalentBranch.FIRE).without("fire_rush_trail"); plain.cast("fire_rush"); plain.tick(10); assertFalse(plain.open("fire_rush"));
    }
}
