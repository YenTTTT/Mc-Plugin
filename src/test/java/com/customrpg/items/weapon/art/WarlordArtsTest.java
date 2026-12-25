package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** What the player decides with the weapons of the later bosses, and what it changes. */
class WarlordArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private double art(String id) { return stage.weapon(id).art().skill().power(1); }
    private double second(String id) { return stage.weapon(id).art().again().power(1); }
    private Fighter boss(double x, double z) { Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); boss.boss = true; return boss; }
    /** Casts at somebody, waits, looks somewhere and presses again. */
    private void play(String id, Fighter at, int wait, Runnable look) {
        arena.lookAt(at); assertTrue(stage.perform(id), () -> "" + arena.messages); arena.tick(wait); look.run(); assertTrue(stage.again(id));
    }
    private static double far(Fighter one, Fighter other) { return Math.hypot(one.at.getX() - other.at.getX(), one.at.getZ() - other.at.getZ()); }

    // ---- 跳起來砍 → 拔斧

    @ParameterizedTest @ValueSource(ints = {-90, 90}) void theAxeThrowsThemWhereTheHolderLooks(int yaw) {
        Fighter foe = arena.foe(0, 5); play("champion_greataxe", foe, 30, () -> arena.look(yaw, 0)); double before = foe.at.getX(); arena.tick(40);
        assertTrue((foe.at.getX() - before) * -Math.signum(yaw) > 1.5, "thrown by " + (foe.at.getX() - before)); assertEquals(art("champion_greataxe") + second("champion_greataxe"), foe.taken(), 1e-9);
    }
    @Test void theAxeStaysForThreeSecondsAndReachesOnlyThoseAroundIt() {
        Fighter foe = arena.foe(0, 5), away = arena.foe(0, 13); arena.lookAt(foe); assertTrue(stage.perform("champion_greataxe")); arena.tick(70); assertTrue(stage.open("champion_greataxe")); arena.tick(6); assertFalse(stage.open("champion_greataxe")); assertEquals(0, away.taken());
    }

    // ---- 座無虛席 → 謝幕

    @Test void nobodyLeavesBeforeTheShowIsOver() {
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe); assertTrue(stage.perform("crowd_roar")); arena.tick(10); foe.walking(.2, 0);
        for (int i = 0; i < 100; i++) { arena.tick(1); assertTrue(Math.hypot(foe.at.getX(), foe.at.getZ() - 3) < 6, "he is at " + foe.at.getX()); }
        arena.tick(60); assertTrue(foe.at.getX() > 8, "then he may go");
    }
    @Test void everyHitCallsTheNextStamp() {
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe); assertTrue(stage.perform("crowd_roar")); arena.tick(15); double one = art("crowd_roar") / 5; assertEquals(one, foe.taken(), 1e-9);
        for (int i = 2; i <= 5; i++) { arena.tick(5); arena.basic(foe); arena.tick(1); assertEquals(i * one, foe.taken(), 1e-9); }
        arena.tick(6); arena.basic(foe); arena.tick(100); assertEquals(art("crowd_roar"), foe.taken(), 1e-9, "five and no more");
    }
    @Test void theLongerTheShowTheMoreIsThrownAndTheFlowersHeal() {
        double[] thrown = new double[2];
        for (int late = 0; late < 2; late++) {
            ArtStage stage = new ArtStage(); Fighter foe = stage.arena.foe(0, 3), hero = stage.arena.hero; stage.arena.lookAt(foe); hero.health = hero.maxHealth / 2;
            assertTrue(stage.perform("crowd_roar")); stage.arena.tick(late == 0 ? 16 : 114); double before = foe.taken(); assertTrue(stage.again("crowd_roar")); stage.arena.tick(40); thrown[late] = foe.taken() - before;
            assertTrue(hero.healed > 0);
        }
        assertEquals(second("crowd_roar"), thrown[1], 1e-9); assertTrue(thrown[0] < thrown[1] * .8);
    }

    // ---- 哭牆 → 凝固

    @Test void theWallStandsWhereTheWaveWas() {
        for (int wait : new int[]{5, 24}) {
            ArtStage stage = new ArtStage(); Arena arena = stage.arena; arena.look(0, 0); assertTrue(stage.perform("weeping_greatsword")); arena.tick(wait); assertTrue(stage.again("weeping_greatsword")); double wall = GoldVfx.crest(wait, 18, 10);
            Fighter foe = arena.foe(0, 14); foe.walking(0, -.2); arena.tick(80); assertTrue(foe.at.getZ() > wall, "stopped at " + foe.at.getZ() + ", the wall is at " + wall); assertTrue(foe.at.getZ() < wall + 1.5);
            var shot = arena.arrow(foe, 1.6); arena.tick(12); assertTrue(shot.gone && !shot.struck, "no arrow comes through");
            arena.tick(60); assertTrue(foe.at.getZ() < wall - 1, "it does not stand for ever: " + foe.at.getZ());
        }
    }
    @Test void bossesWalkThroughTheGlassButFeelIt() {
        Fighter boss = boss(0, 4); play("weeping_greatsword", boss, 7, () -> {}); double before = boss.taken(); assertTrue(before > 0); boss.walking(0, -.05); arena.tick(60); assertTrue(boss.at.getZ() < 2);
    }

    // ---- 倒過來拿 → 澆冷水

    @ParameterizedTest @ValueSource(ints = {22, 60, 95}) void coldWaterCashesWhatThePoolStillHeld(int wait) {
        Fighter foe = arena.foe(0, 7); play("crucible_staff", foe, wait, () -> {}); double high = 0; for (int i = 0; i < 20; i++) { arena.tick(1); high = Math.max(high, foe.at.getY() - Arena.FLOOR); }
        arena.tick(100); assertEquals(art("crucible_staff") + second("crucible_staff"), foe.taken(), 1e-9); assertTrue(high > 1.5, "up by " + high);
    }

    // ---- 先坐下來談 → 談完了

    @Test void theShieldsGoWhereTheHolderLooksOneByOne() {
        Fighter left = arena.foe(6, 8), right = arena.foe(-6, 8); play("truce_sword", left, 40, () -> arena.lookAt(left)); arena.tick(9); arena.lookAt(right); arena.tick(40);
        assertTrue(left.taken() > .4 && right.taken() > .4, left.taken() + " and " + right.taken()); assertEquals(art("truce_sword") + second("truce_sword"), left.taken() + right.taken(), 1e-9);
    }
    @Test void whoeverThrowsTheShieldsHasNone() {
        Fighter foe = arena.foe(0, 8); arena.lookAt(foe); assertTrue(stage.perform("truce_sword")); arena.tick(30); assertEquals(.15, stage.effects.wards.less(arena.player), 1e-9);
        assertTrue(stage.again("truce_sword")); arena.tick(16); assertEquals(0, stage.effects.wards.less(arena.player)); var shot = arena.arrow(foe, 1.6); arena.tick(10); assertTrue(shot.struck, "nothing stops it");
    }

    // ---- 總算同時到 → 哪一隊再來

    /** The third volley lands after 26 ticks; from the tick after it each army has its flag up for a second. */
    @ParameterizedTest @CsvSource({"10,true,false,false", "30,false,true,false", "50,false,false,true", "70,true,false,false", "21,true,true,false", "38,false,true,true", "61,true,false,true"})
    void theArmyWhoseTurnItIsShoots(int age, boolean blue, boolean purple, boolean red) {
        Fighter foe = arena.foe(0, 9); arena.lookAt(foe); assertTrue(stage.perform("three_army_bow")); arena.tick(27 + age); assertTrue(stage.again("three_army_bow")); int fires = arena.ignited.size(); double before = foe.taken(); arena.tick(10);
        assertEquals(second("three_army_bow"), foe.taken() - before, 1e-9, "one army or two, it is the same damage");
        assertEquals(blue, arena.hub.controls().held(foe.body)); assertEquals(purple, arena.hub.controls().incoming(foe.body) > 1.12); assertEquals(red, arena.ignited.size() > fires);
    }
    @Test void theLineAboveTheHotbarSaysWhoseTurnItIs() {
        doReturn(stage.weapons).when(arena.plugin).getWeaponManager(); doAnswer(call -> stage.weapon("three_army_bow")).when(stage.weapons).held(any());
        Fighter foe = arena.foe(0, 9); arena.lookAt(foe); stage.perform("three_army_bow"); arena.tick(27);
        for (String army : new String[]{"藍隊", "紫隊", "紅隊", "藍隊"}) { arena.messages.clear(); arena.tick(MarshalVfx.TURN); assertTrue(arena.messages.toString().contains("左鍵") && arena.messages.toString().contains(army), arena.messages.toString()); }
        doAnswer(call -> stage.weapon("star_sword")).when(stage.weapons).held(any()); arena.messages.clear(); arena.tick(MarshalVfx.TURN); assertEquals(java.util.List.of(), arena.messages, "with something else in hand it says nothing");
    }
    @Test void theVolleyComesDownWhereTheHolderLooksNow() {
        Fighter first = arena.foe(0, 9), other = arena.foe(9, 9); play("three_army_bow", first, 40, () -> arena.lookAt(other)); double before = first.taken(); arena.tick(20); assertEquals(before, first.taken()); assertEquals(second("three_army_bow"), other.taken(), 1e-9);
    }

    // ---- 碎冠 → 戴一下

    @Test void theSixthHitCrownsHim() {
        Fighter foe = arena.foe(0, 3); play("crown_of_none", foe, 40, () -> {}); double before = foe.taken(), all = second("crown_of_none"); arena.tick(10);
        for (int i = 1; i <= 5; i++) { arena.basic(foe); arena.tick(6); assertEquals(before + all * 2 / 3 * i / 5, foe.taken(), 1e-9); }
        arena.basic(foe); arena.tick(6); assertEquals(before + all * 2 / 3, foe.taken(), 1e-9, "it still hangs over him"); arena.tick(8); assertEquals(before + all, foe.taken(), 1e-9);
        for (int i = 0; i < 6; i++) { arena.basic(foe); arena.tick(6); } assertEquals(before + all, foe.taken(), 1e-9, "the crown is gone");
    }
    @Test void theCrownIsWornForEightSecondsAndIsNobodysAfterDeath() {
        Fighter foe = arena.foe(0, 3); play("crown_of_none", foe, 40, () -> {}); double before = foe.taken(); arena.tick(170); arena.basic(foe); arena.tick(10); assertEquals(before, foe.taken(), 1e-9, "too late");
        ArtStage stage = new ArtStage(); Fighter other = stage.arena.foe(0, 3); stage.arena.lookAt(other); stage.perform("crown_of_none"); stage.arena.tick(40); assertTrue(stage.again("crown_of_none")); stage.arena.tick(12); before = other.taken();
        stage.arena.hub.cancel(stage.arena.player); stage.arena.basic(other); stage.arena.tick(20); assertEquals(before, other.taken(), 1e-9);
    }
    @Test void aCrownForSomebodyWhoDiesFallsOnTheOthers() {
        Fighter foe = arena.foe(0, 3), beside = arena.foe(.9, 3); play("crown_of_none", foe, 40, () -> {}); arena.tick(10); for (int i = 0; i < 6; i++) { arena.basic(foe); arena.tick(5); }
        double before = beside.taken(); arena.kill(foe); arena.tick(20); assertEquals(second("crown_of_none") / 3, beside.taken() - before, 1e-9);
    }

    // ---- 點名 → 都過來

    @Test void theLampsProtectWhoeverTheyWereSentTo() {
        Fighter friend = arena.friend(0, 14); Fighter foe = arena.foe(1, 15); arena.lookAt(foe); assertTrue(stage.perform("lamp_of_thirteen")); arena.tick(45); assertTrue(stage.effects.wards.less(arena.player) > .2); assertEquals(0, stage.effects.wards.less((Player) friend.body)); assertEquals(0, foe.taken());
        arena.lookAt(foe); assertTrue(stage.again("lamp_of_thirteen")); arena.tick(50); assertTrue(stage.effects.wards.less((Player) friend.body) > .2); assertEquals(0, stage.effects.wards.less(arena.player), "it is dark where they were"); assertTrue(foe.taken() > second("lamp_of_thirteen"), "the light and the rays after it: " + foe.taken());
        assertFalse(stage.open("lamp_of_thirteen"), "once");
    }
    @Test void theLastLampBringsTheLight() {
        Fighter foe = arena.foe(0, 12); play("lamp_of_thirteen", foe, 45, () -> arena.lookAt(foe)); arena.tick(WarlordVfx.LAMPS_HERE - 1); double before = foe.taken(); arena.tick(1); assertTrue(foe.taken() - before >= second("lamp_of_thirteen") - 1e-9);
    }
}
