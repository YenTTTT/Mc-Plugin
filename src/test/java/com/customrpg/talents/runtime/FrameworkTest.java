package com.customrpg.talents.runtime;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The parts every branch is built from. Fire stands in for any branch. */
class FrameworkTest {
    Arena arena; SeriesRuntime series; Fighter near, far;
    @BeforeEach void setup() {
        arena = Arena.of(TalentBranch.FIRE); series = (SeriesRuntime) arena.hub.of(TalentBranch.FIRE);
        near = arena.foe(0, 4); far = arena.foe(0, 9);
        arena.tick(1);
    }
    private Cast cast() { return series.proc(arena.player, "fire_kindling"); }
    private Location chest(double z) { return new Location(arena.world, 0, Arena.FLOOR + 1, z); }

    @Test void aFastShotNeverSkipsATargetAndStopsAtTheFirst() {
        Cast cast = cast();
        series.launch(series.shoot(cast, chest(0), new Vector(0, 0, 8)).onHit((shot, target) -> { series.hit(cast, target, .5); return true; }));
        arena.tick(3);
        assertEquals(.5, near.taken(), 1e-9); assertEquals(0, far.taken());
    }
    @Test void aPiercingShotMeetsEveryTargetOnce() {
        Cast cast = cast();
        series.launch(series.shoot(cast, chest(0), new Vector(0, 0, .5)).life(40).onHit((shot, target) -> { series.hit(cast, target, .5); return false; }));
        arena.tick(40);
        assertEquals(1, near.hits.size()); assertEquals(1, far.hits.size());
    }
    @Test void wallsStopShotsAndSight() {
        arena.wall(-3, 6, 3, 7, 5); Cast cast = cast(); List<Location> walls = new ArrayList<>();
        series.launch(series.shoot(cast, chest(0), new Vector(0, 0, 3)).onHit((shot, target) -> false).onWall(walls::add));
        arena.tick(5);
        assertEquals(1, walls.size()); assertEquals(6, walls.getFirst().getZ(), .01);
        assertEquals(List.of(near.body), series.targeting.around(arena.player, new Location(arena.world, 0, 64, 5), 6));
    }
    @Test void aSlideNeverEndsHalfInsideAStep() {
        arena.wall(-3, 5, 3, 9, 1); arena.wall(-3, 9, 3, 10, 5);
        for (double far = .5; far <= 12; far += .25) {
            Location goal = series.targeting.slide(arena.player, new Vector(0, 0, 1), far);
            assertFalse(arena.player.collidesAt(goal), "after " + far + " at " + goal.toVector());
            assertEquals(far < 5 ? Arena.FLOOR : Arena.FLOOR + 1, goal.getY(), .05, "after " + far + " at " + goal.toVector());
        }
    }
    @Test void marksRunOutByThemselvesButStayReadableForTheKillThatEndsThem() {
        Marks marks = series.marks(null); List<Object> expired = new ArrayList<>(); marks.onExpire((source, target) -> expired.add(target));
        assertEquals(2, marks.add(arena.player, near.body, 2, 3, 10)); assertEquals(3, marks.add(arena.player, near.body, 5, 3, 10));
        arena.tick(11); assertEquals(0, marks.count(arena.player, near.body)); assertEquals(List.of(near.body), expired);
        marks.add(arena.player, far.body, 2, 3, 100); far.health = 0; arena.tick(1);
        assertEquals(2, marks.count(arena.player, far.body)); assertTrue(marks.targets(arena.player).isEmpty());
        arena.hub.of(TalentBranch.FIRE).forget(far.body); assertEquals(0, marks.count(arena.player, far.body)); assertEquals(1, expired.size());
    }
    @Test void aPlayerKeepsALimitedNumberOfThingsStanding() {
        Placed<String> placed = series.placed(); List<String> expired = new ArrayList<>(); placed.onExpire(item -> expired.add(item.data));
        var a = placed.add(cast(), chest(1), "a", 2, 30); placed.add(cast(), chest(2), "b", 2, 60); placed.add(cast(), chest(3), "c", 2, 60);
        assertTrue(a.gone()); assertTrue(a.anchor.ended()); assertEquals(List.of("b", "c"), placed.of(arena.player).stream().map(i -> i.data).toList());
        assertEquals("c", placed.near(arena.player, chest(3.2), 5).getFirst().data);
        arena.tick(61); assertEquals(List.of("b", "c"), expired); assertTrue(placed.of(arena.player).isEmpty());
        placed.add(cast(), chest(1), "d", 2, 60); arena.hub.cancel(arena.player); assertTrue(placed.of(arena.player).isEmpty()); assertEquals(2, expired.size());
    }
    @Test void aStoreDrainsOnlyWhenLeftAlone() {
        Gauge store = series.store(10, 20, 20);
        store.add(arena.player, 99); assertEquals(10, store.get(arena.player)); assertEquals(4, store.take(arena.player, 4)); assertEquals(6, store.get(arena.player));
        arena.tick(20); assertEquals(6, store.get(arena.player)); arena.tick(5); assertEquals(1, store.get(arena.player), 1e-9); arena.tick(5); assertEquals(0, store.get(arena.player));
    }
    @Test void aSecondPressWorksOnceAndOnlyInTime() {
        Talent talent = arena.tree.talent("fire_spark"); AtomicInteger count = new AtomicInteger();
        assertTrue(arena.cast("fire_spark")); assertFalse(arena.again("fire_spark"));
        Cast own = new Cast(arena.player, "fire_spark", talent, 1, DamagePool.TALENT, 1, false, 1, 0, "fire_spark");
        series.again(own, 10, count::incrementAndGet); arena.tick(5);
        assertTrue(arena.open("fire_spark")); assertTrue(arena.again("fire_spark")); assertFalse(arena.again("fire_spark")); assertEquals(1, count.get());
        series.again(own, 10, count::incrementAndGet); arena.tick(11); assertFalse(arena.again("fire_spark")); assertEquals(1, count.get());
        series.again(own, 10, count::incrementAndGet); series.close(own); assertFalse(arena.open("fire_spark"));
    }
    @Test void hardControlWearsOffWhenRepeated() {
        var controls = arena.hub.controls();
        assertTrue(controls.stun(arena.player, near.body, 40)); assertTrue(controls.stunned(near.body)); arena.tick(41); assertFalse(controls.stunned(near.body));
        assertTrue(controls.stun(arena.player, near.body, 40)); arena.tick(21); assertFalse(controls.stunned(near.body), "the second stun lasts half as long");
        for (int i = 0; i < 4; i++) controls.stun(arena.player, near.body, 40);
        arena.tick(200); assertTrue(controls.stun(arena.player, near.body, 40)); arena.tick(30); assertTrue(controls.stunned(near.body));
    }
    @Test void weakerControlNeverReplacesStronger() {
        var controls = arena.hub.controls();
        controls.slow(arena.player, near.body, .6, 40); controls.slow(arena.player, near.body, .2, 100);
        assertEquals(.6, controls.slowed(near.body)); arena.tick(41); assertEquals(.2, controls.slowed(near.body));
        controls.weaken(arena.player, near.body, .9, 20); assertEquals(.7, controls.outgoing(near.body), 1e-9);
        assertTrue(controls.cleanse(near.body)); assertEquals(0, controls.slowed(near.body)); assertEquals(1, controls.outgoing(near.body));
    }
    @Test void shieldsStopAtTheSharedCapAndEndOnTime() {
        Cast cast = cast(); Fighter friend = arena.friend(1, 0); var target = (org.bukkit.entity.Player) friend.body;
        for (int i = 0; i < 5; i++) arena.hub.shield(arena.player, target, "skill" + i, .15, 40);
        assertEquals(40, friend.absorption, 1e-9);
        arena.hub.shield(arena.player, target, "skill0", .1, 40); assertEquals(40, friend.absorption, 5.01);
        arena.tick(41); assertEquals(0, friend.absorption, 1e-9);
        assertNotNull(cast);
    }
    @Test void summonsFightForTheirOwnerAndNeverTurnOnFriends() {
        Cast cast = cast(); Fighter friend = arena.friend(1, 2);
        var summon = arena.hub.summons().call(cast, Zombie.class, chest(1), new Summons.Nature("test", .5, .2, 10, 2, 1, 200), body -> {});
        assertNotNull(summon); assertTrue(Summons.is(summon.body)); assertFalse(series.targeting.enemy(arena.player, summon.body));
        arena.tick(100);
        assertTrue(near.taken() > .5, "took " + near.taken()); assertTrue(friend.hits.isEmpty());
        arena.tick(101); assertTrue(arena.hub.summons().of(arena.player).isEmpty()); assertTrue(summon.gone());
    }
    /** A minute of fighting beside a summon: for how many ticks was the monster after it? */
    @Test void whoIsStillOnTheWayOrOnlySceneryIsOutOfEverybodysReach() {
        var nature = new Summons.Nature("test", .5, .2, 10, 2, 1, 100);
        Location at = chest(3); at.setY(Arena.FLOOR);
        var summon = arena.hub.summons().call(cast(), Zombie.class, at, nature, Summons.Entrance.climb(10, 2), body -> {});
        assertEquals(Arena.FLOOR - 2, summon.body.getLocation().getY(), .01);
        arena.tick(9); assertTrue(summon.rising() && !summon.free());
        for (boolean free : new boolean[]{false, true}) {
            var hurt = mock(org.bukkit.event.entity.EntityDamageEvent.class); when(hurt.getEntity()).thenReturn(summon.body); when(hurt.getCause()).thenReturn(org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK);
            arena.hub.summons().onDamage(hurt); verify(hurt, times(free ? 0 : 1)).setCancelled(true);
            var arrow = mock(org.bukkit.event.entity.ProjectileHitEvent.class); when(arrow.getHitEntity()).thenReturn(summon.body);
            arena.hub.summons().onProjectile(arrow); verify(arrow, times(free ? 0 : 1)).setCancelled(true);
            assertEquals(!free, summon.body.isInvulnerable());
            arena.tick(1);
        }
        assertEquals(Arena.FLOOR, summon.body.getLocation().getY(), .01);
        summon.puppet(); arena.tick(80); assertFalse(summon.free() || summon.gone());
        arena.tick(40); assertTrue(summon.gone(), "its time counts from the arrival");
    }
    private int lured(Fighter monster, Summons.Summon summon) {
        Mob body = (Mob) monster.body; int after = 0;
        for (int i = 0; i < 1200; i++) { arena.tick(1); if (summon.body.equals(body.getTarget())) after++; else assertSame(arena.player, body.getTarget()); }
        return after;
    }
    private Summons.Summon bait(boolean brave) {
        var summon = arena.hub.summons().call(cast(), Zombie.class, chest(2), new Summons.Nature("test", .5, .2, 10, 2, 1, 5000), body -> {});
        if (brave) summon.brave();
        near.memory.put("Target", arena.player);
        return summon;
    }
    @Test void aMonsterTurnsOnTheSummonThatHitItButOnlyHalfOfTheTime() {
        var summon = bait(true);
        // Every wound is dealt in the owner's name; vanilla turns a monster to whoever wounded it.
        int[] seen = {0}; series.every(cast(), 1, 1, 1200, i -> { if (near.hits.size() > seen[0]) { seen[0] = near.hits.size(); ((Mob) near.body).setTarget(arena.player); } });
        int after = lured(near, summon);
        assertTrue(after > 480 && after < 660, "after the summon for " + after + " of 1200 ticks");
    }
    @Test void whoeverLosesItsBaitGoesBackToItsPrey() {
        var summon = bait(true);
        for (int i = 0; i < 100 && !summon.body.equals(((Mob) near.body).getTarget()); i++) arena.tick(1);
        assertSame(summon.body, ((Mob) near.body).getTarget());
        arena.hub.summons().dismiss(summon); arena.tick(1);
        assertSame(arena.player, ((Mob) near.body).getTarget());
    }
    @Test void bossesKnowBetterAndOtherSummonsDoNotProvoke() {
        assertEquals(0, lured(near, bait(false)));
        arena.hub.summons().cancel(arena.player); near.removed = true;
        Fighter boss = arena.monster(Wither.class, org.bukkit.entity.EntityType.WITHER, 0, 4);
        var summon = arena.hub.summons().call(cast(), Zombie.class, chest(2), new Summons.Nature("test", .5, .2, 10, 2, 1, 5000), body -> {}).brave();
        assertEquals(0, lured(boss, summon)); assertTrue(boss.taken() > 1, "it was hit all the time: " + boss.taken());
    }
    /** A dark elf who turns into moths while the curtain is still falling stayed invisible for good. */
    @Test void hidingAgainWhileHiddenLeavesNobodyInvisible() {
        var stealth = arena.hub.stealth(); stealth.hide(arena.player, 100, () -> stealth.reveal(arena.player));
        stealth.hide(arena.player, 5, () -> {}); assertTrue(stealth.hidden(arena.player)); assertEquals(true, arena.hero.memory.get("Invisible"));
        arena.tick(6); assertFalse(stealth.hidden(arena.player)); assertNotEquals(true, arena.hero.memory.get("Invisible"));
    }
    @Test void attackingOrBeingHurtEndsStealth() {
        AtomicInteger ended = new AtomicInteger();
        arena.hub.stealth().hide(arena.player, 100, ended::incrementAndGet); assertTrue(arena.hub.stealth().hidden(arena.player));
        arena.basic(near); arena.tick(1); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(1, ended.get());
        arena.hub.stealth().hide(arena.player, 100, ended::incrementAndGet); arena.hurt(near, 5); assertFalse(arena.hub.stealth().hidden(arena.player));
        arena.hub.stealth().hide(arena.player, 5, ended::incrementAndGet); arena.tick(6); assertEquals(3, ended.get());
    }
    @Test void whoWasHiddenWhenTheServerCrashedIsSeenAgain() {
        var hero = arena.player; var join = org.mockito.Mockito.mock(org.bukkit.event.player.PlayerJoinEvent.class);
        org.mockito.Mockito.when(join.getPlayer()).thenReturn(hero);
        arena.hub.stealth().hide(hero, 100, () -> {}); assertEquals(true, arena.hero.memory.get("Invisible"));
        new Stealth(arena.hub).onJoin(join); // After the crash nobody remembers who was hidden.
        assertEquals(false, arena.hero.memory.get("Invisible"));
        hero.setInvisible(true); new Stealth(arena.hub).onJoin(join);
        assertEquals(true, arena.hero.memory.get("Invisible"), "Invisibility from somebody else stays");
    }
    @Test void cancellingEndsWorkInProgressAndLaterCastsStillRun() {
        Cast cast = cast(); AtomicInteger count = new AtomicInteger();
        series.every(cast, 2, 2, 10, i -> count.incrementAndGet()); series.dot(cast, near.body, 1, 100);
        arena.tick(5); assertEquals(2, count.get()); arena.hub.cancel(arena.player); arena.tick(60);
        assertEquals(2, count.get()); assertTrue(near.hits.isEmpty());
        series.later(cast(), 1, count::incrementAndGet); arena.tick(2); assertEquals(3, count.get());
    }
    @Test void oneFaultNeitherStopsTheReactionsOfOthersNorFillsTheLog() {
        arena.faulty = true;
        int[] hits = {0};
        arena.hub.add(new SeriesRuntime(arena.hub, "broken") { @Override protected void onTick(long now) { throw new IllegalStateException(); } });
        arena.hub.add(new SeriesRuntime(arena.hub, "counting") { @Override public void basicHit(org.bukkit.entity.Player source, org.bukkit.entity.LivingEntity target, double damage) { hits[0]++; } });
        arena.hub.stealth().hide(arena.player, 100, () -> { throw new IllegalStateException(); });
        arena.hub.basicHit(arena.player, near.body, 5); arena.hub.basicHit(arena.player, near.body, 5);
        arena.tick(200);
        assertEquals(2, hits[0]); assertEquals(2, arena.faults.size(), arena.faults.toString());
    }
    @Test void skillsOutsideTheTreesLiveByTheSameRules() {
        class Extra extends SeriesRuntime {
            int swings, cancelled;
            Extra(TalentRuntimes hub) {
                super(hub, "race");
                active("stomp", cast -> { if (targeting.around(cast.source, cast.origin, cast.value("radius"), 3).isEmpty()) return noTarget(cast.source);
                    later(cast, 5, () -> hitAll(cast, targeting.around(cast.source, cast.origin, cast.value("radius"), 3), cast.power())); return true; }).value("radius", 1, 6);
            }
            @Override public void swung(org.bukkit.entity.Player source) { swings++; }
            @Override protected void onCancel(org.bukkit.entity.Player player) { cancelled++; }
        }
        Extra extra = arena.hub.add(new Extra(arena.hub));
        Talent stomp = new Talent("stomp", "踏", List.of("踏"), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{.8}, Map.of("radius", new double[]{5}));
        extra.check(stomp); assertEquals("race", extra.name()); assertNull(extra.branch());
        assertThrows(IllegalArgumentException.class, () -> extra.check(new Talent("stomp", "踏", List.of("踏"), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{.8}, Map.of("radius", new double[]{50}))));
        assertFalse(arena.hub.cast(arena.player, stomp, 1), "no tree owns it"); assertTrue(arena.hub.cast(extra, arena.player, stomp, 1));
        arena.tick(6); assertEquals(.8, near.taken(), 1e-9); assertEquals(0, far.taken());
        arena.swing(); assertEquals(1, extra.swings); arena.hub.cast(extra, arena.player, stomp, 1); arena.hub.cancel(arena.player); assertEquals(1, extra.cancelled);
        arena.tick(10); assertEquals(.8, near.taken(), 1e-9, "a cancelled skill never lands");
        arena.hub.controls().stun(arena.player, arena.player, 20); assertFalse(arena.hub.cast(extra, arena.player, stomp, 1));
    }
    @Test void aSkillHurtsAsMuchAsItsAttributesSayAndKeepsThatUntilItEnds() {
        class Extra extends SeriesRuntime {
            private final boolean rides;
            Extra(TalentRuntimes hub, String name, boolean rides) { super(hub, name); this.rides = rides; active(name, cast -> { later(cast, 5, () -> hit(cast, near.body, cast.power())); return true; }); }
            @Override protected boolean rides() { return rides; }
        }
        Extra race = arena.hub.add(new Extra(arena.hub, "race", false)), gear = arena.hub.add(new Extra(arena.hub, "gear", true)); var both = com.customrpg.players.Scaling.of(com.customrpg.players.Stat.MAGIC, com.customrpg.players.Stat.SPIRIT);
        var balance = arena.plugin.getCombatBalance(); org.mockito.Mockito.when(balance.skillSecond(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(both))).thenReturn(3 * Arena.DPS);
        java.util.function.BiFunction<String, com.customrpg.players.Scaling, Talent> skill = (id, scaling) -> new Talent(id, "踏", List.of("踏"), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{.5}, Map.of(), "", scaling);
        assertTrue(arena.hub.cast(race, arena.player, skill.apply("race", com.customrpg.players.Scaling.BEST), 1)); arena.tick(6); assertEquals(.5, near.taken(), 1e-9);
        assertTrue(arena.hub.cast(race, arena.player, skill.apply("race", both), 1)); org.mockito.Mockito.when(balance.skillSecond(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(both))).thenReturn(9 * Arena.DPS);
        arena.tick(6); assertEquals(2, near.taken(), 1e-9, "another weapon in the hand changes nothing about what is already on its way");
        assertTrue(arena.hub.cast(gear, arena.player, skill.apply("gear", both), 1)); arena.tick(6); assertEquals(2.5, near.taken(), 1e-9, "what rides on basic attacks does not grow with skills");
    }
    /** The client was late: for three ticks the runner seems to stand still, then all steps arrive at once. */
    @Test void aRushJumpsOverNobodyWhenTheStepsArriveTogether() {
        List<org.bukkit.Location> passed = new ArrayList<>(); boolean[] arrived = {false};
        SeriesRuntime runner = arena.hub.add(new SeriesRuntime(arena.hub, "runner") {{ active("runner", cast -> rush(cast, new Vector(0, 0, 1), 7, 4, passed::add, () -> arrived[0] = true)); }});
        var skill = new Talent("runner", "跑", List.of("跑"), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{.5}, Map.of(), "", com.customrpg.players.Scaling.BEST);
        assertTrue(arena.hub.cast(runner, arena.player, skill, 1)); var start = arena.hero.at.clone();
        for (int i = 0; i < 3; i++) { arena.tick(1); arena.hero.at = start.clone(); arena.hero.velocity = new Vector(); }
        arena.hero.at = start.clone().add(0, 0, 5.2); arena.tick(1); arena.hero.at = start.clone().add(0, 0, 7); arena.hero.velocity = new Vector(); arena.tick(2); assertTrue(arrived[0]);
        for (double z = 0; z <= 7; z += .25) { double there = z; assertTrue(passed.stream().anyMatch(at -> Math.abs(at.getZ() - start.getZ() - there) <= .51), "nobody looked at " + z + ": " + passed.stream().map(at -> at.getZ() - start.getZ()).toList()); }
        assertEquals(List.of(start), SeriesRuntime.between(start.clone().add(40, 0, 0), start), "who was taken somewhere else passed nobody");
    }
    @Test void payingWithHealthNeverKills() {
        arena.hero.health = 30; assertTrue(series.bleed(arena.player, .2)); assertEquals(10, arena.hero.health); assertFalse(series.bleed(arena.player, .2)); assertEquals(10, arena.hero.health);
    }
    @Test void aBrokenSkillStopsAloneAndIsReported() {
        Cast broken = cast(); AtomicInteger count = new AtomicInteger();
        series.later(broken, 1, () -> { throw new IllegalStateException("test"); }); series.later(broken, 2, count::incrementAndGet); series.later(cast(), 2, count::incrementAndGet);
        arena.faulty = true; arena.tick(4);
        assertEquals(1, count.get()); assertEquals(1, arena.faults.size(), arena.faults.toString());
    }
}
