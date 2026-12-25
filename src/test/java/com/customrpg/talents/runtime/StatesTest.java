package com.customrpg.talents.runtime;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What ultimates lend to a player for a while, and that all of it comes back. */
class StatesTest {
    final Arena arena = Arena.of(TalentBranch.FIRE);
    final SeriesRuntime series = (SeriesRuntime) arena.hub.of(TalentBranch.FIRE);
    final List<Mode.End> ends = new ArrayList<>();
    final List<Integer> ages = new ArrayList<>();

    private Mode enter(int ticks) { return series.enter(series.proc(arena.player, "fire_kindling"), ticks).each(ages::add).onEnd(ends::add); }

    @Test void aStateRunsEveryTickAndEndsOnce() {
        Mode mode = enter(5);
        assertSame(mode, series.mode(arena.player)); arena.tick(3); assertEquals(List.of(1, 2, 3), ages); assertEquals(2, mode.left()); assertEquals("焚心 1", mode.bar("焚心"));
        arena.tick(10); assertEquals(List.of(Mode.End.TIME), ends); assertNull(series.mode(arena.player)); assertTrue(mode.over());
        mode.stop(); arena.hub.cancel(arena.player); assertEquals(1, ends.size());
    }
    @Test void thePlayerOrTheWorldCanEndItEarly() {
        enter(50).stop(); assertEquals(List.of(Mode.End.CHOICE), ends);
        enter(50); arena.hub.cancel(arena.player); assertEquals(List.of(Mode.End.CHOICE, Mode.End.BROKEN), ends);
        enter(50); arena.hero.health = 0; arena.tick(1); assertEquals(3, ends.size()); assertEquals(Mode.End.BROKEN, ends.getLast());
    }
    @Test void aSecondStateReplacesTheFirstAndTimeCanBeAdded() {
        Mode first = enter(50), second = enter(5);
        assertEquals(List.of(Mode.End.BROKEN), ends); assertTrue(first.over()); assertSame(second, series.mode(arena.player));
        second.extend(10); arena.tick(12); assertFalse(second.over()); arena.tick(5); assertTrue(second.over());
    }
    @Test void nothingFollowsAnybodyIntoAnotherWorld() {
        Fighter foe = arena.foe(0, 5);
        var stays = series.follow(series.proc(arena.player, "fire_kindling"), foe.body, 0); arena.tick(2); assertFalse(stays.ended());
        arena.depart(foe); arena.tick(1); assertTrue(stays.ended(), "it would be drawn at the coordinates of the other world");
    }
    @Test void aBrokenStepEndsTheStateInsteadOfRepeatingTheFault() {
        arena.faulty = true;
        int[] runs = {0};
        series.enter(series.proc(arena.player, "fire_kindling"), 50).each(age -> { runs[0]++; throw new IllegalStateException("planned"); }).onEnd(ends::add);
        arena.tick(5); assertEquals(1, runs[0]); assertEquals(List.of(Mode.End.BROKEN), ends);
    }
    @Test void aBorrowedBodyIsGivenBack() {
        var physique = arena.hub.physique();
        physique.lend(arena.player, "titan", Attribute.SCALE, .75, AttributeModifier.Operation.ADD_SCALAR); assertEquals(1.75, arena.scale(), 1e-9);
        physique.lend(arena.player, "titan", Attribute.SCALE, .5, AttributeModifier.Operation.ADD_SCALAR); assertEquals(1.5, arena.scale(), 1e-9);
        physique.giveBack(arena.player, "somebody else"); assertEquals(1.5, arena.scale(), 1e-9); physique.giveBack(arena.player, "titan"); assertEquals(1, arena.scale(), 1e-9);
        physique.lend(arena.player, "titan", Attribute.SCALE, .75, AttributeModifier.Operation.ADD_SCALAR); arena.hub.cancel(arena.player); assertEquals(1, arena.scale(), 1e-9);
    }
    @Test void whatIsLentForAWhileComesBackByItself() {
        var physique = arena.hub.physique(); Player friend = (Player) arena.friend(2, 0).body; var speed = friend.getAttribute(Attribute.MOVEMENT_SPEED); double usual = speed.getValue();
        physique.lend(friend, "wind", Attribute.MOVEMENT_SPEED, .5, AttributeModifier.Operation.ADD_SCALAR, 20); assertEquals(usual * 1.5, speed.getValue(), 1e-9);
        arena.tick(15); physique.lend(friend, "wind", Attribute.MOVEMENT_SPEED, .5, AttributeModifier.Operation.ADD_SCALAR, 20);
        arena.hub.cancel(arena.player); arena.tick(15); assertEquals(usual * 1.5, speed.getValue(), 1e-9, "renewed, and whoever lent it may leave"); arena.tick(6); assertEquals(usual, speed.getValue(), 1e-9);
        physique.lend(friend, "titan", Attribute.SCALE, .75, AttributeModifier.Operation.ADD_SCALAR); arena.tick(200); assertEquals(1.75, friend.getAttribute(Attribute.SCALE).getValue(), 1e-9, "nobody said until when");
    }
    @Test void aLargeBodyNeedsRoom() {
        assertTrue(arena.hub.physique().fits(arena.player, 1.75));
        arena.wall(.4, -1, 1, 1, 5); assertTrue(arena.hub.physique().fits(arena.player, 1)); assertFalse(arena.hub.physique().fits(arena.player, 1.75));
    }
    @Test void whoIsThawedKeepsWhatOthersDidToThem() {
        Fighter foe = arena.foe(0, 4); Player friend = (Player) arena.friend(2, 0).body; var controls = arena.hub.controls();
        assertTrue(controls.freeze(arena.player, foe.body, 70)); controls.root(friend, foe.body, 60); controls.weaken(friend, foe.body, .2, 60);
        arena.tick(5); assertTrue(controls.stunned(foe.body));
        controls.thaw(friend, foe.body); assertTrue(controls.stunned(foe.body), "only the one who froze it may");
        controls.thaw(arena.player, foe.body); assertFalse(controls.stunned(foe.body)); assertTrue(controls.held(foe.body)); assertEquals(.8, controls.outgoing(foe.body), 1e-9);
    }
    @Test void midnightIsGivenBackWithTheHourThatWasThere() {
        arena.player.setPlayerTime(500, true); arena.hub.nights().darken(arena.player, 20);
        assertEquals(18000, arena.player.getPlayerTimeOffset()); assertFalse(arena.player.isPlayerTimeRelative()); assertTrue(arena.hub.nights().holds(arena.player));
        arena.tick(10); arena.hub.nights().darken(arena.player, 20); arena.tick(15); assertTrue(arena.hub.nights().holds(arena.player));
        arena.tick(10); assertFalse(arena.hub.nights().holds(arena.player)); assertEquals(500, arena.player.getPlayerTimeOffset()); assertTrue(arena.player.isPlayerTimeRelative());
    }
    @Test void aPlayerWhoCallsAMonsterIsHeard() {
        Fighter foe = arena.foe(0, 4), friend = arena.friend(2, 0); Mob mob = (Mob) foe.body; mob.setTarget(friend.body);
        var taunts = arena.hub.taunts();
        assertTrue(taunts.draw(mob, arena.player, 40)); assertSame(arena.player, mob.getTarget()); assertSame(arena.player, taunts.bait(mob));
        mob.setTarget(friend.body); arena.tick(1); assertSame(arena.player, mob.getTarget(), "it is reminded");
        arena.tick(41); assertNull(taunts.bait(mob)); assertSame(friend.body, mob.getTarget(), "then it goes back to whom it was after");
        arena.tick(5); mob.setTarget(arena.player); arena.tick(1); assertSame(arena.player, mob.getTarget(), "and chooses for itself again");
        assertTrue(taunts.draw(mob, arena.player, 40), "and may be called again at once");
    }
    @Test void aFrightenedMonsterRunsAndComesBack() {
        Fighter foe = arena.foe(0, 4), boss = arena.foe(3, 4); boss.boss = true; Mob mob = (Mob) foe.body; mob.setTarget(arena.player);
        var taunts = arena.hub.taunts();
        assertFalse(taunts.scare(boss.body, arena.hero.at, 40)); assertTrue(taunts.scare(mob, arena.hero.at, 40)); assertTrue(taunts.scared(mob)); assertNull(mob.getTarget());
        double near = foe.at.distance(arena.hero.at); mob.setTarget(arena.player); arena.tick(20);
        assertTrue(foe.at.distance(arena.hero.at) > near + 4); assertNull(mob.getTarget()); assertTrue(arena.hub.overlooked(mob, arena.player));
        arena.tick(21); assertFalse(taunts.scared(mob)); assertSame(arena.player, mob.getTarget()); assertFalse(arena.hub.overlooked(mob, arena.player));
        taunts.scare(mob, arena.hero.at, 40); assertTrue(taunts.draw(mob, arena.player, 40), "a player who calls it is heard all the same"); assertFalse(taunts.scared(mob));
    }
    @Test void aMountCarriesItsOwnerAndHasNoWillOfItsOwn() {
        arena.foe(0, 6);
        var boar = arena.hub.summons().call(series.proc(arena.player, "fire_kindling"), Hoglin.class, arena.hero.at.clone(), new Summons.Nature("boar", 1, 1, 10, 2, 1, 100), body -> {});
        assertFalse(boar.ridden()); assertTrue(boar.ride()); assertTrue(boar.ridden());
        arena.tick(20); assertNull(boar.target); assertEquals(0, boar.body.getLocation().getZ(), 1e-9);
        for (int i = 0; i < 10; i++) { boar.body.setVelocity(new org.bukkit.util.Vector(0, 0, .5)); arena.tick(1); }
        assertTrue(arena.hero.at.getZ() > 4 && arena.hero.at.getY() > Arena.FLOOR + .5); arena.crouch(true); assertFalse(boar.ridden()); arena.tick(5); assertFalse(boar.gone(), "it goes on without a rider");
        arena.tick(90); assertTrue(boar.gone());
    }
    @Test void whatFliesTowardThePlayerCanBeCaught() {
        var at = new Location(arena.world, 0, Arena.FLOOR + 1, 4); var shot = arena.combat.launch(at, new org.bukkit.util.Vector(0, 0, -.1)); arena.combat.launch(at.clone().add(9, 0, 0), new org.bukkit.util.Vector(0, 0, -.1));
        var seen = series.incoming(arena.player, at, 3); assertEquals(1, seen.size()); assertNull(seen.getFirst().shooter()); assertEquals(-.1, seen.getFirst().velocity().getZ(), 1e-9);
        seen.getFirst().stop().run(); assertTrue(shot.finished()); assertTrue(series.incoming(arena.player, at, 3).isEmpty());
    }
    @Test void aCaughtShotNeverCostsAnotherPlayerAnItem() {
        arena.pvp = true; Fighter rival = arena.rival(0, 8), drowned = arena.foe(2, 8);
        World sky = mock(World.class); Location at = new Location(sky, 0, 66, 0); List<Entity> flying = new ArrayList<>();
        when(sky.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble())).thenReturn(flying);
        Arrow arrow = flying(Arrow.class, rival, at); Trident thrown = flying(Trident.class, rival, at), drownedOnes = flying(Trident.class, drowned, at); EnderPearl pearl = flying(EnderPearl.class, rival, at);
        flying.addAll(List.of(arrow, thrown, drownedOnes, pearl));
        for (var shot : series.incoming(arena.player, at, 3)) shot.stop().run();
        verify(arrow).remove(); verify(drownedOnes).remove(); verify(thrown, never()).remove(); verify(pearl, never()).remove();
    }
    private static <T extends Projectile> T flying(Class<T> type, Fighter shooter, Location at) {
        T shot = mock(type); when(shot.getShooter()).thenReturn((org.bukkit.projectiles.ProjectileSource) shooter.body); when(shot.getLocation()).thenReturn(at.clone()); when(shot.getVelocity()).thenReturn(new org.bukkit.util.Vector(0, 0, -1)); return shot;
    }
    @Test void aMonsterFallsForACreatureOnlyNowAndThen() {
        Fighter foe = arena.foe(0, 4), wolf = arena.foe(1, 4); Mob mob = (Mob) foe.body; mob.setTarget(arena.player);
        var taunts = arena.hub.taunts();
        assertTrue(taunts.draw(mob, wolf.body, 20)); assertFalse(taunts.draw(mob, wolf.body, 20)); arena.tick(22);
        assertSame(arena.player, mob.getTarget(), "back to its old prey"); assertFalse(taunts.draw(mob, wolf.body, 20)); arena.tick(60); assertTrue(taunts.draw(mob, wolf.body, 20));
    }
    @Test void whoIsStillOnTheDeathScreenStandsUpBesideTheHealer() {
        Fighter friend = arena.friend(6, 0); Player fallen = (Player) friend.body; arena.fall(friend);
        assertEquals(List.of(fallen), arena.hub.fallen().near(arena.player, 24)); assertEquals(6, arena.hub.fallen().body(fallen).getX(), 1e-9);
        Location side = new Location(arena.world, 1, Arena.FLOOR, 1);
        assertTrue(arena.hub.fallen().raise(arena.player, fallen, side, .4)); assertFalse(fallen.isDead()); assertEquals(1, friend.at.getX(), 1e-9);
        assertTrue(arena.hub.fallen().rising(fallen)); arena.tick(6); assertEquals(40, friend.health, 1e-9); assertFalse(arena.hub.fallen().rising(fallen));
        assertFalse(arena.hub.fallen().raise(arena.player, fallen, side, .4), "once for each death");
    }
    @Test void whoHasGoneToAWaystoneIsAskedFirst() {
        Fighter friend = arena.friend(6, 0); Player fallen = (Player) friend.body; arena.fall(friend); fallen.spigot().respawn(); assertEquals(200, friend.at.getX(), 1e-9);
        assertTrue(arena.hub.fallen().raise(arena.player, fallen, new Location(arena.world, 1, Arena.FLOOR, 1), .4)); assertEquals(200, friend.at.getX(), 1e-9);
        arena.hub.fallen().crouched(fallen); assertEquals(1, friend.at.getX(), 1e-9);
    }
    @Test void aBodyGrowsColdAndStrangersAreLeftAlone() {
        Fighter friend = arena.friend(6, 0); arena.fall(friend); arena.tick(Fallen.REMEMBERED + 2); assertTrue(arena.hub.fallen().near(arena.player, 24).isEmpty());
        Fighter second = arena.friend(40, 0); arena.fall(second); assertTrue(arena.hub.fallen().near(arena.player, 24).isEmpty(), "too far away");
        arena.hub.targeting().party((a, b) -> false); assertTrue(arena.hub.fallen().near(arena.player, 60).isEmpty());
    }
    @Test void timeStopsAsLongAsItWasPaidFor() {
        Fighter foe = arena.foe(0, 4); var controls = arena.hub.controls();
        for (int i = 0; i < 3; i++) controls.stun(arena.player, foe.body, 10);
        assertTrue(controls.freeze(arena.player, foe.body, 70)); arena.tick(65); assertTrue(controls.stunned(foe.body)); arena.tick(10); assertFalse(controls.stunned(foe.body));
    }
    @Test void whoeverIsThrownComesToRestWhereTheTextSays() {
        for (double lift : new double[]{0, .24, .45, .8}) for (String how : List.of("walks", "falls slowly", "floats", "in the air", "a player")) {
            Fighter foe = how.equals("a player") ? arena.friend(0, 0) : arena.foe(0, 0);
            if (how.equals("falls slowly")) foe.potions.put(org.bukkit.potion.PotionEffectType.SLOW_FALLING, 100000L);
            if (how.equals("floats")) foe.body.setGravity(false);
            if (lift == 0 && (how.equals("floats") || how.equals("in the air"))) continue;
            if (how.equals("in the air")) foe.at.setY(Arena.FLOOR + .05);
            arena.hub.controls().hurl(foe.body, new org.bukkit.util.Vector(0, 0, 1), 5, lift);
            arena.tick(120); assertEquals(5, foe.at.getZ(), .4, how + " thrown with " + lift); foe.removed = true;
        }
    }
    @Test void everythingATargetLosesIsCounted() {
        Fighter foe = arena.foe(0, 4); var tally = new SeriesRuntime.Tally(foe.body);
        foe.health -= 70; assertEquals(70, tally.take(), 1e-9); assertEquals(0, tally.take(), 1e-9); foe.health += 50; assertEquals(0, tally.take(), 1e-9); foe.health -= 20; assertEquals(20, tally.take(), 1e-9);
    }
}
