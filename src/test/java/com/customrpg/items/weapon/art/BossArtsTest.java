package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What the player decides with the second press of the weapons that bosses drop. */
class BossArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double more(String id) { return stage.weapon(id).art().again().power(1); }
    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }
    private Fighter boss(double x, double z) { Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); boss.boss = true; return boss; }
    private void begin(String id, Fighter at, int ticks) { arena.lookAt(at); assertTrue(stage.perform(id), () -> "" + arena.messages); arena.tick(ticks); }
    private void press(String id, int ticks) { assertTrue(stage.again(id), "the second press is offered"); arena.tick(ticks); }
    private static double apart(Fighter a, Fighter b) { return Math.hypot(a.at.getX() - b.at.getX(), a.at.getZ() - b.at.getZ()); }

    // ---- the hollow sword

    @Test void theArmourProtectsForItsTimeAndDoublesOnlyTheNextBlow() {
        Fighter foe = foe(0, 2.8); begin("hollow_sword", foe, 30); double before = foe.taken(); press("hollow_sword", 10);
        assertEquals(.15, stage.effects.wards.less(arena.player), 1e-9); assertEquals(before, foe.taken(), "nothing happens to him yet");
        arena.strike(foe); arena.tick(12); assertEquals(before + more("hollow_sword"), foe.taken(), 1e-9);
        arena.strike(foe); arena.tick(12); assertEquals(before + more("hollow_sword"), foe.taken(), 1e-9, "only once");
        arena.tick(80); assertEquals(0, stage.effects.wards.less(arena.player));
    }
    @Test void anArmourThatIsTakenOffStrikesNobody() {
        Fighter foe = foe(0, 2.8); begin("hollow_sword", foe, 30); double before = foe.taken(); press("hollow_sword", 110);
        arena.strike(foe); arena.tick(12); assertEquals(before, foe.taken(), "its time is over");
        stage.perform("hollow_sword"); arena.tick(30); before = foe.taken(); press("hollow_sword", 5); arena.hub.cancel(arena.player);
        arena.strike(foe); arena.tick(12); assertEquals(before, foe.taken(), "cancelled"); assertEquals(0, stage.effects.wards.less(arena.player));
    }

    // ---- the millstone

    @Test void theRiderSteersWithHisEyes() {
        Fighter side = foe(-9, 1); arena.look(0, 0); assertTrue(stage.perform("millstone_hammer")); arena.tick(40); assertEquals(0, side.taken());
        arena.look(90, 0); press("millstone_hammer", 9); assertTrue(arena.hero.at.getY() > Arena.FLOOR + 1.6, "he stands on it"); arena.tick(30);
        assertTrue(arena.hero.at.getX() < -6, "carried to where he looks: " + arena.hero.at); assertEquals(more("millstone_hammer"), side.taken(), 1e-9);
        arena.tick(30); assertEquals(Arena.FLOOR, arena.hero.at.getY(), .05, "down again");
    }
    @Test void theStoneTakesHimAlongFromWhereverItIs() {
        arena.look(0, 0); stage.perform("millstone_hammer"); arena.tick(16); press("millstone_hammer", 9);
        assertTrue(arena.hero.at.getZ() > 5.5, "he jumps to it: " + arena.hero.at);
    }
    @Test void aWallEndsTheRide() {
        arena.wall(-8, 7, 8, 8, 6); arena.look(0, 0); stage.perform("millstone_hammer"); arena.tick(40); press("millstone_hammer", 60);
        assertTrue(arena.hero.at.getZ() < 7, "in front of the wall"); assertEquals(Arena.FLOOR, arena.hero.at.getY(), .05); assertEquals(java.util.List.of(), arena.onStage());
    }

    // ---- the seeds

    @Test void aHarvestIsWorthWhatWasSownAndTheRainGoesOn() {
        Fighter foe = boss(0, 6); begin("rotheart_bow", foe, 20); press("rotheart_bow", 60);
        assertEquals(power("rotheart_bow") + more("rotheart_bow") / 2, foe.taken(), 1e-9, "two of four showers, and none of the rain is lost");
    }
    @Test void whoeverStandsInTheFieldLaterIsHarvestedToo() {
        Fighter foe = foe(0, 6); Fighter late = foe(12, 6); begin("rotheart_bow", foe, 50); late.at.setX(1); foe.at.setX(-12); double before = foe.taken(); press("rotheart_bow", 8);
        assertEquals(more("rotheart_bow"), late.taken(), 1e-9); assertEquals(before, foe.taken(), "he has left"); assertTrue(late.at.getY() > Arena.FLOOR, "lifted out of the ground");
    }

    // ---- the tree

    @Test void fruitForFriendsNestsForEnemiesAndNoMoreShelter() {
        Fighter friend = arena.friend(-1, 1), foe = foe(1, 3), away = foe(0, 12); friend.health = 50; begin("thirteenth_branch", foe, 30); assertTrue(stage.effects.wards.less(arena.player) > 0);
        double before = friend.healed; press("thirteenth_branch", 14); assertEquals(more("thirteenth_branch"), foe.taken(), 1e-9); assertEquals(0, away.taken());
        double fruit = stage.weapon("thirteenth_branch").art().again().value("heal", 1) * 100; assertEquals(fruit, friend.healed - before, fruit * .5);
        arena.tick(10); assertEquals(0, stage.effects.wards.less(arena.player), "the tree is bare"); before = friend.healed; arena.tick(60); assertEquals(before, friend.healed);
    }

    // ---- the bell

    @Test void theSecondBlowSendsTheSoundWhereHeLooks() {
        Fighter under = foe(0, 5), left = foe(9, 5), behind = foe(0, 14); begin("bell_hammer", under, 50); arena.look(-90, 0); press("bell_hammer", 30);
        assertEquals(power("bell_hammer") + more("bell_hammer"), under.taken(), 1e-9); assertEquals(0, behind.taken()); assertEquals(more("bell_hammer") * .6, left.taken(), 1e-9); assertTrue(left.at.getX() > 10, "pushed along");
    }
    @Test void anEchoThatIsInterruptedIsHeardTogetherWithTheBlow() {
        Fighter boss = boss(0, 5); begin("bell_hammer", boss, 26); press("bell_hammer", 40); assertEquals(power("bell_hammer") + more("bell_hammer"), boss.taken(), 1e-9);
    }

    // ---- the clapper

    @Test void theLinesMeetAtTheOneHeLooksAt() {
        Fighter one = foe(0, 6), two = foe(4, 8), three = foe(-3, 9), stranger = foe(-12, 4); begin("clapper_spear", one, 40); assertEquals(0, stranger.taken());
        double before = two.taken(), at = two.at.getX(); arena.lookAt(two); press("clapper_spear", 20);
        assertEquals(before + more("clapper_spear"), two.taken(), 1e-9, "he takes all of it"); assertEquals(at, two.at.getX(), .3); assertEquals(0, stranger.taken(), "never touched");
        assertTrue(apart(one, two) < 1.8 && apart(three, two) < 1.8, "together: " + one.at + three.at);
    }
    @Test void aSingleOneComesToTheHolderAndABossStays() {
        Fighter foe = foe(0, 9); begin("clapper_spear", foe, 25); press("clapper_spear", 20); assertTrue(apart(arena.hero, foe) < 3.2, "" + foe.at); foe.at.setX(-40);
        Fighter boss = boss(0, 9); begin("clapper_spear", boss, 25); press("clapper_spear", 20); assertTrue(boss.at.getZ() > 7.5, "" + boss.at); assertEquals(power("clapper_spear") + more("clapper_spear"), boss.taken(), 1e-9);
    }

    // ---- the verdict

    @Test void theAppealMeetsLatecomersAndIsHarderOnTheWeak() {
        Fighter foe = foe(0, 5), late = foe(14, 5), far = foe(0, 10); begin("confession_scythe", foe, 40); late.at.setX(3); double before = foe.taken(); foe.health = foe.maxHealth * .5; arena.lookAt(foe); press("confession_scythe", 20);
        assertEquals(before + more("confession_scythe") * 1.25, foe.taken(), .01); assertEquals(more("confession_scythe") * .6, late.taken(), 1e-6); assertEquals(0, far.taken());
    }

    // ---- the door

    @Test void heComesOutBehindHimAndFacesHim() {
        Fighter boss = boss(0, 6); begin("tomb_key_sword", boss, 45); double before = boss.taken(); press("tomb_key_sword", 5);
        assertTrue(arena.hero.at.getZ() > boss.at.getZ() + 1, "behind: " + arena.hero.at); assertEquals(180, Math.abs(arena.hero.at.getYaw()), 1, "face to his back"); assertEquals(before, boss.taken(), "not yet");
        arena.tick(10); assertEquals(before + more("tomb_key_sword"), boss.taken(), 1e-9);
    }
    @Test void leavingEarlyShutsTheDoorOnThemAtOnce() {
        Fighter boss = boss(0, 6); begin("tomb_key_sword", boss, 16); press("tomb_key_sword", 12); assertEquals(power("tomb_key_sword") + more("tomb_key_sword"), boss.taken(), 1e-9);
    }
    @Test void withoutATargetHeStillGetsThrough() {
        Fighter foe = foe(0, 6); begin("tomb_key_sword", foe, 40); arena.kill(foe); press("tomb_key_sword", 10); assertTrue(arena.hero.at.getZ() > 6, "" + arena.hero.at); arena.tick(60); assertEquals(java.util.List.of(), arena.onStage());
    }
}
