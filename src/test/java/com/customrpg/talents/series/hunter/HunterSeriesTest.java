package com.customrpg.talents.series.hunter;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What aura promises: waiting makes everything bigger, one technique takes it all, strings pull, chains judge, and nobody else pays for it. */
class HunterSeriesTest {
    private static final double CLOSE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.HUNTER); }
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.HUNTER, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static String gauge(Arena arena) { return String.valueOf(arena.hub.of(TalentBranch.HUNTER).gauge(arena.player)); }
    private static double power(Arena arena, String talent) { return arena.tree.talent(talent).power(3); }
    private static double speed(Arena arena) { return Objects.requireNonNull(arena.player.getAttribute(Attribute.MOVEMENT_SPEED)).getValue(); }
    /** Gathers until the body is hard, then stands up again. */
    private static void harden(Arena arena) { arena.crouch(true); arena.tick(70); arena.crouch(false); assertEquals("§f§l氣・硬 100", gauge(arena)); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    private static double struck(Arena arena, Fighter attacker, double amount) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        var damage = new AtomicReference<>(amount);
        when(event.getDamage()).thenAnswer(call -> damage.get()); when(event.getFinalDamage()).thenAnswer(call -> damage.get());
        doAnswer(call -> { damage.set(call.getArgument(0)); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, arena.player, attacker.body, amount);
        return damage.get();
    }

    @Test void auraGathersWhileCrouchingAndDrainsWhenNobodyUsesIt() {
        Arena arena = beginner("nen_cards");
        Fighter foe = arena.foe(0, 3);
        arena.tick(40);
        assertEquals("null", gauge(arena), "standing around gathers nothing");
        arena.crouch(true); arena.tick(10);
        assertTrue(gauge(arena).startsWith("§a氣・纏"), gauge(arena));
        arena.tick(20);
        assertTrue(gauge(arena).startsWith("§e氣・練"), gauge(arena));
        // A swing interrupts the breath for half a second.
        String before = gauge(arena);
        arena.swing(); arena.tick(8);
        assertEquals(before, gauge(arena));
        arena.tick(40);
        assertEquals("§f§l氣・硬 100", gauge(arena));
        arena.crouch(false); arena.tick(300);
        assertEquals("null", gauge(arena));
        arena.basic(foe); arena.tick(1);
        assertEquals("§7氣 8", gauge(arena), "a blow that lands brings a little back");
        unharmed(arena);
    }

    @Test void oneTechniqueTakesAllAuraAndIsWorthWhatWasGathered() {
        double[] dealt = new double[3];
        int[] wait = {0, 30, 70};
        for (int form = 0; form < 3; form++) {
            Arena arena = beginner("nen_janken");
            Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
            arena.crouch(true); arena.tick(wait[form]); arena.crouch(false);
            assertTrue(arena.cast("nen_janken")); arena.tick(1);
            assertEquals("null", gauge(arena), "nothing is left over");
            arena.tick(30);
            dealt[form] = foe.taken();
            unharmed(arena);
        }
        double whole = beginner().tree.talent("nen_janken").power(1);
        assertEquals(.7 * whole, dealt[0], CLOSE); assertEquals(whole, dealt[1], CLOSE); assertEquals(1.4 * whole, dealt[2], CLOSE);
    }

    @Test void aLittleAuraIsWorthNoMoreThanNone() {
        Arena arena = beginner("nen_janken");
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe);
        arena.crouch(true); arena.tick(12); arena.crouch(false);
        assertTrue(gauge(arena).startsWith("§a氣・纏"), gauge(arena));
        assertTrue(arena.cast("nen_janken")); arena.tick(20);
        assertEquals(.7 * arena.tree.talent("nen_janken").power(1), foe.taken(), CLOSE);
    }
    @Test void blowsScatterWhatIsBeingGatheredUnlessAnOathHoldsIt() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 3);
        arena.basics(foe, 5);
        assertEquals("§e氣・練 40", gauge(arena));
        arena.hurt(foe, 4); arena.tick(1);
        assertEquals("§e氣・練 40", gauge(arena), "standing, it is safe");
        // The swing keeps the breath still, so only the blow changes it.
        arena.swing(); arena.crouch(true); arena.hurt(foe, 4); arena.tick(1);
        assertEquals("§a氣・纏 28", gauge(arena));
        arena.tick(12); arena.hero.health = 30;
        arena.swing(); arena.tick(1);
        String before = gauge(arena);
        arena.hurt(foe, 4); arena.tick(1);
        assertEquals(before, gauge(arena));
        unharmed(arena);
    }

    @Test void theDistanceChoosesBetweenRockScissorsAndPaper() {
        Arena arena = arena();
        Fighter near = arena.foe(0, 2.5); arena.lookAt(near);
        assertTrue(arena.cast("nen_janken")); arena.tick(6);
        assertEquals(0, near.taken(), CLOSE, "the fist is still on its way");
        arena.tick(14);
        assertTrue(near.taken() > 0); assertTrue(near.at.getZ() > 3.5, "a rock throws: " + near.at.getZ());

        arena = arena();
        Fighter left = arena.foe(.8, 6), right = arena.foe(-.8, 6), outside = arena.foe(6, 3); arena.lookAt(left);
        assertTrue(arena.cast("nen_janken")); arena.tick(HandVfx.Scissors.SNIP + 1);
        assertTrue(left.taken() > 0 && right.taken() > 0, "scissors take everything between the blades");
        assertEquals(0, outside.taken(), CLOSE); assertEquals(6, left.at.getZ(), .1);

        arena = arena();
        Fighter far = arena.foe(0, 13); arena.lookAt(far);
        assertTrue(arena.cast("nen_janken")); arena.tick(HandVfx.Scissors.SNIP + 1);
        assertEquals(0, far.taken(), CLOSE, "paper has to fly");
        arena.tick(12);
        assertTrue(far.taken() > 0);
        unharmed(arena);
    }

    @Test void theStringPullsOneAndCrashesTwoTogether() {
        Arena arena = arena();
        Fighter one = arena.foe(0, 9); arena.lookAt(one);
        assertFalse(arena.again("nen_bungee"));
        assertTrue(arena.cast("nen_bungee")); arena.tick(15);
        double stuck = one.taken();
        assertTrue(stuck > 0); assertTrue(arena.open("nen_bungee"));
        assertTrue(arena.again("nen_bungee")); arena.tick(20);
        assertTrue(one.at.getZ() < 4.5, "it flies to the hand: " + one.at.getZ()); assertTrue(one.at.getZ() > 0, "and not past it: " + one.at.getZ()); assertTrue(one.taken() > stuck * 2);
        assertFalse(arena.again("nen_bungee"), "a string snaps only once");

        arena = arena();
        Fighter left = arena.foe(2.5, 8), right = arena.foe(-2.5, 8); arena.lookAt(left);
        arena.crouch(true); arena.tick(30); arena.crouch(false);
        assertTrue(arena.cast("nen_bungee")); arena.tick(15);
        assertTrue(arena.again("nen_bungee")); arena.tick(BondVfx.Gum.CRASH + 2);
        assertTrue(left.at.distance(right.at) < 2.5, "they meet in the middle: " + left.at.distance(right.at));
        assertEquals(2, left.hits.size()); assertEquals(2, right.hits.size());

        arena = arena();
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 9); boss.width = 2; boss.height = 4; arena.lookAt(boss);
        assertTrue(arena.cast("nen_bungee")); arena.tick(15); assertTrue(arena.again("nen_bungee")); arena.tick(15);
        assertEquals(9, boss.at.getZ(), .3, "too heavy to pull"); assertEquals(2, boss.hits.size());
        unharmed(arena);
    }

    @Test void aStringNobodyPullsSnapsByItself() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 9); arena.lookAt(foe);
        assertTrue(arena.cast("nen_bungee")); arena.tick(110);
        assertEquals(1, foe.hits.size());
        arena.tick(30);
        assertEquals(2, foe.hits.size()); assertFalse(arena.open("nen_bungee"));
        unharmed(arena);
    }

    @Test void aStringWithNobodyAtItsEndOffersNoSecondPress() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 7); arena.lookAt(foe);
        assertTrue(arena.cast("nen_bungee")); arena.tick(12);
        assertTrue(arena.open("nen_bungee"));
        arena.kill(foe); arena.tick(2);
        assertFalse(arena.open("nen_bungee"));
        unharmed(arena);
    }

    @Test void cardsFindTheirManAndAStringThrowsThemBackThroughHim() {
        Arena plain = arena().without("nen_cards_joker");
        Fighter bystander = plain.foe(1.2, 5), goal = plain.foe(0, 8); plain.lookAt(goal);
        assertTrue(plain.cast("nen_cards")); plain.tick(50);
        assertEquals(power(plain, "nen_cards"), goal.taken(), CLOSE); assertEquals(0, bystander.taken(), CLOSE, "they slip past everybody else");

        Arena tied = arena().without("nen_cards_joker");
        Fighter held = tied.foe(0, 8); tied.lookAt(held);
        assertTrue(tied.cast("nen_bungee")); tied.tick(12); held.hits.clear();
        assertTrue(tied.cast("nen_cards")); tied.tick(60);
        assertEquals(1.5 * power(tied, "nen_cards"), held.taken(), CLOSE); assertEquals(8, held.hits.size());
        unharmed(plain); unharmed(tied);
    }

    @Test void onlyAFullChainPassesJudgementAndItWearsOut() {
        for (boolean full : new boolean[]{false, true}) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
            if (full) harden(arena);
            assertTrue(arena.cast("nen_chain")); arena.tick(60);
            assertEquals((full ? 1.4 : .7) * power(arena, "nen_chain"), foe.taken(), CLOSE);
            foe.hits.clear();
            for (int i = 0; i < 8; i++) { arena.hero.health = 100; arena.hurt(foe, 4); arena.tick(10); }
            assertEquals(full ? 5 : 0, foe.hits.size());
            assertEquals(foe.taken(), foe.taken(DamagePool.PROC), CLOSE);
            unharmed(arena);
        }
    }

    @Test void theGreatPunchIsDangerousForTheOneWhoWaitsForIt() {
        Arena arena = arena();
        Fighter front = arena.foe(0, 4), behind = arena.foe(0, -2), friend = arena.friend(.5, 3);
        double calm = speed(arena), guarded = struck(arena, front, 10);
        assertTrue(arena.cast("nen_ko")); arena.tick(5);
        assertTrue(speed(arena) < calm * .5);
        assertEquals(guarded * 1.2, struck(arena, front, 10), .05);
        arena.tick(30);
        assertEquals(.7 * power(arena, "nen_ko"), front.taken(), CLOSE);
        assertEquals(0, behind.taken() + friend.taken(), CLOSE);
        assertEquals(calm, speed(arena), CLOSE);
        // Interrupted, it never lands and the legs are free again.
        front.hits.clear();
        assertTrue(arena.cast("nen_ko")); arena.tick(10); arena.hub.cancel(arena.player); arena.tick(40);
        assertEquals(0, front.taken(), CLOSE); assertEquals(calm, speed(arena), CLOSE);
        unharmed(arena);
    }

    @Test void aBodyOnCurrentAnswersACountedNumberOfBlows() {
        Arena arena = beginner("nen_godspeed");
        Fighter foe = arena.foe(0, 8); arena.lookAt(foe);
        double calm = speed(arena);
        assertTrue(arena.cast("nen_godspeed")); arena.tick(5);
        assertTrue(arena.hero.at.distance(foe.at) < 3, "one step and there"); assertTrue(speed(arena) > calm);
        foe.hits.clear();
        assertEquals(5, struck(arena, foe, 10), CLOSE); arena.tick(10);
        assertEquals(5, struck(arena, foe, 10), CLOSE); arena.tick(10);
        assertEquals(10, struck(arena, foe, 10), CLOSE, "without aura it has two answers"); arena.tick(10);
        assertEquals(2, foe.hits.size());
        arena.tick(200);
        assertEquals(calm, speed(arena), CLOSE);
        unharmed(arena);
    }

    @Test void theCircleFeelsThroughWallsAndFeedsAura() {
        Arena arena = beginner("nen_en");
        arena.wall(-3, 2, 3, 2.5, 4);
        arena.foe(0, 4); arena.foe(40, 40);
        assertTrue(arena.cast("nen_en")); arena.tick(20);
        assertEquals("§7氣 8", gauge(arena), "one enemy felt, once");
        Arena alone = beginner("nen_en");
        alone.monster(Warden.class, EntityType.WARDEN, 0, 4);
        assertTrue(alone.cast("nen_en")); alone.tick(20);
        assertEquals("§a氣・纏 24", gauge(alone), "a boss is worth three");
        unharmed(arena); unharmed(alone);
    }

    @Test void whoCrouchesStillVanishesUntilTheyMove() {
        Arena arena = arena();
        arena.hero.health = 50;
        arena.crouch(true); arena.tick(45);
        assertTrue(arena.hub.stealth().hidden(arena.player));
        arena.tick(60);
        assertTrue(arena.hero.health > 52, "and recovers: " + arena.hero.health);
        arena.hero.at.add(1, 0, 0); arena.tick(2);
        assertFalse(arena.hub.stealth().hidden(arena.player));
        unharmed(arena);
    }

    @Test void standingStillDoesNotCountAsCrouchingStill() {
        Arena arena = arena();
        arena.basic(arena.foe(0, 3)); arena.tick(60);
        arena.crouch(true); arena.tick(5);
        assertFalse(arena.hub.stealth().hidden(arena.player), "two seconds on the ground, not at once");
        arena.tick(40);
        assertTrue(arena.hub.stealth().hidden(arena.player));
        unharmed(arena);
    }

    @Test void twoHuntersDoNotShareTheirBreathAndLeaveNothingBehind() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6), other = arena.friend(2, 0);
        Player second = (Player) other.body;
        harden(arena); arena.lookAt(foe);
        assertTrue(arena.hub.cast(second, arena.tree.talent("nen_bungee"), 3)); arena.tick(2);
        assertEquals("§f§l氣・硬 100", gauge(arena), "a friend spends only their own aura");
        assertTrue(arena.cast("nen_kannon")); arena.tick(50);
        assertTrue(foe.taken() > 0);
        arena.hub.cancel(arena.player); arena.hub.cancel(second); foe.hits.clear();
        arena.tick(80);
        assertEquals(0, foe.taken() + other.taken() + arena.hero.taken(), CLOSE);
        arena.hub.clear(); arena.tick(20);
        assertEquals(0, arena.vfx.stats().active());
        unharmed(arena);
    }

    // ---- the ultimate

    private static final int BLOW = KannonVfx.Zero.STROKE;
    private static double palm(Arena arena) { return power(arena, "nen_kannon") * .54 / 20; }
    private static double zero(Arena arena) { return power(arena, "nen_kannon") * .54; }
    /** Full aura, hands together, ready for the first palm. */
    private static void pray(Arena arena) { harden(arena); assertTrue(arena.cast("nen_kannon")); arena.tick(KannonVfx.RISE); }
    /** Clicks every so many ticks for a while. */
    private static void click(Arena arena, int gap, int ticks) { for (int i = 0; i < ticks; i++) { if (i % gap == 0) arena.swing(); arena.tick(1); } }

    @Test void everyClickIsOnePalmAfterARestTwoAndNoneComesFasterThanFourTicks() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 9); arena.lookAt(foe);
        pray(arena);
        // The arm and the blow of the weapon are one click. Before the first one there was time enough for both hands.
        arena.strike(foe); arena.tick(KannonVfx.Palm.HIT);
        assertEquals(1, foe.hits.size(), "it lands at once"); assertEquals(2 * palm(arena), foe.taken(DamagePool.ULTIMATE), CLOSE);
        arena.swing(); arena.tick(1); arena.swing(); arena.swing(); arena.tick(2); arena.swing(); arena.tick(KannonVfx.Palm.HIT + 1);
        assertEquals(2, foe.hits.size()); assertEquals(palm(arena), foe.hits.getLast().k(), CLOSE);
        assertTrue(gauge(arena).endsWith("剩 17 掌"), gauge(arena));
        arena.tick(9 - KannonVfx.Palm.HIT - 1); arena.swing(); arena.tick(KannonVfx.Palm.HIT);
        assertEquals(3, foe.hits.size()); assertEquals(2 * palm(arena), foe.hits.getLast().k(), CLOSE);
        unharmed(arena);
    }

    @Test void whoClicksGetsTwentyPalmsAndTheLastBlowInWhateverRhythm() {
        // A machine, a hand that hammers, a sword, and the worst rhythm: too slow for twenty single palms, too fast for two at once.
        int[] gaps = {1, 6, 10, 13, 8}; double[] dealt = new double[gaps.length];
        for (int i = 0; i < gaps.length; i++) {
            Arena arena = arena();
            Fighter foe = arena.monster(Warden.class, EntityType.WARDEN, 0, 5); arena.lookAt(foe);
            pray(arena); click(arena, gaps[i], 200);
            dealt[i] = foe.taken(DamagePool.ULTIMATE);
            assertTrue(foe.hits.size() <= 21, foe.hits.size() + " blows"); assertEquals(foe.taken(), dealt[i], CLOSE);
            assertFalse(gauge(arena).startsWith("§6觀音"), "it is over");
            assertTrue(arena.worstModels <= 75, "models at once: " + arena.worstModels);
            unharmed(arena);
        }
        double power = power(arena(), "nen_kannon");
        for (int i = 0; i < 4; i++) assertEquals(1.08 * power, dealt[i], CLOSE, "a click every " + gaps[i]);
        assertTrue(dealt[4] > .85 * dealt[0] && dealt[4] < dealt[0], "between the rhythms: " + dealt[4]);
    }

    @Test void whoOnlyWatchesGetsSlowPalmsAndAuraDecidesTheirWeight() {
        double[] dealt = new double[3]; int[] wait = {0, 30, 70};
        for (int form = 0; form < 3; form++) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
            arena.crouch(true); arena.tick(wait[form]); arena.crouch(false);
            assertTrue(arena.cast("nen_kannon")); arena.tick(200);
            assertEquals(10, foe.hits.size(), "nine slow palms and the last blow");
            for (int i = 1; i < 9; i++) assertEquals(14, foe.hits.get(i).tick() - foe.hits.get(i - 1).tick());
            dealt[form] = foe.taken(DamagePool.ULTIMATE);
        }
        assertEquals(.7 / 1.4, dealt[0] / dealt[2], CLOSE); assertEquals(1 / 1.4, dealt[1] / dealt[2], CLOSE);
    }

    @Test void onlyTheOneInTheCrosshairIsStruck() {
        Arena arena = arena();
        Fighter left = arena.foe(1.2, 6), right = arena.foe(-1.2, 6), friend = arena.friend(0, 3);
        arena.lookAt(left); pray(arena);
        click(arena, 5, 20);
        assertEquals(4, left.hits.size()); assertEquals(0, right.hits.size());
        // The palms follow the eye, and so does the last blow.
        arena.lookAt(right); click(arena, 5, 15);
        assertEquals(4, left.hits.size()); assertEquals(3, right.hits.size());
        arena.look(180, 0); String before = gauge(arena);
        arena.swing(); arena.tick(1);
        assertEquals(before, gauge(arena), "a click at nobody costs no palm");
        assertTrue(arena.again("nen_kannon")); arena.tick(BLOW + 2);
        assertEquals(4, left.hits.size()); assertEquals(4, right.hits.size()); assertEquals(0, friend.hits.size());
        unharmed(arena);
    }

    @Test void calledEarlyTheLastBlowIsWorthWhatWasFoughtFor() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
        pray(arena); click(arena, 4, 40);
        assertEquals(10, foe.hits.size());
        assertTrue(arena.again("nen_kannon")); assertEquals("§f§l零式", gauge(arena));
        click(arena, 4, BLOW - 1);
        assertEquals(10, foe.hits.size(), "silence before it falls");
        arena.tick(2);
        assertEquals(11, foe.hits.size()); assertEquals(zero(arena) * 11 / 20, foe.hits.getLast().k(), CLOSE, "half the palms, half the blow");
        assertFalse(arena.open("nen_kannon")); arena.tick(60);
        assertEquals(11, foe.hits.size());
        unharmed(arena);
    }

    @Test void theLastBlowLooksForAnotherWhenItsEnemyIsDead() {
        Arena arena = arena();
        Fighter first = arena.foe(0, 5), second = arena.foe(3, 5); arena.lookAt(first);
        pray(arena); click(arena, 4, 60);
        assertTrue(arena.again("nen_kannon")); arena.tick(12);
        arena.kill(first); arena.tick(BLOW + 3);
        assertEquals(1, second.hits.size()); assertEquals(zero(arena) * 16 / 20, second.taken(), CLOSE);
        unharmed(arena);
    }

    @Test void withoutAnEnemyItWaitsAWhileAndAnEarlyCallIsRefused() {
        Arena arena = arena();
        double calm = speed(arena);
        pray(arena); assertTrue(speed(arena) < calm);
        assertTrue(arena.again("nen_kannon")); arena.tick(1);
        assertTrue(gauge(arena).startsWith("§6觀音"), gauge(arena)); assertTrue(arena.open("nen_kannon"));
        arena.tick(130);
        Fighter late = arena.foe(0, 5); arena.tick(BLOW + 3);
        assertEquals(1, late.hits.size()); assertEquals(zero(arena), late.taken(), CLOSE);
        assertEquals(calm, speed(arena), CLOSE);
        Arena empty = arena();
        pray(empty); empty.tick(200);
        assertEquals(calm, speed(empty), CLOSE); assertFalse(empty.open("nen_kannon")); empty.settle(60);
        unharmed(arena); unharmed(empty);
    }

    @Test void twoStatuesDoNotKnowEachOtherAndABrokenOneGivesTheLegsBack() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6), other = arena.friend(2, 0);
        Player second = (Player) other.body;
        double calm = speed(arena);
        arena.lookAt(foe); pray(arena);
        assertTrue(arena.hub.cast(second, arena.tree.talent("nen_kannon"), 1));
        click(arena, 4, 10);
        arena.hub.cancel(arena.player);
        assertEquals(calm, speed(arena), CLOSE); foe.hits.clear();
        arena.swing(); arena.tick(6);
        assertEquals(0, arena.hero.taken() + other.taken(), CLOSE);
        assertFalse(gauge(arena).startsWith("§6觀音")); assertFalse(arena.open("nen_kannon"));
        arena.tick(30);
        assertTrue(foe.hits.size() >= 2, "the friend goes on");
        arena.hub.clear(); foe.hits.clear(); arena.tick(60);
        assertEquals(0, foe.taken(), CLOSE); assertEquals(0, arena.vfx.stats().active());
        unharmed(arena);
    }

    // ---- all aura outside

    @Test void theShellGuardsHoldsItsGroundAndGivesBackWhatItKept() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 2), far = arena.foe(0, 4.5); arena.lookAt(foe);
        harden(arena);
        double before = struck(arena, foe, 10);
        assertTrue(arena.cast("nen_ken")); arena.tick(10);
        assertTrue(gauge(arena).startsWith("§b§l氣・堅"), gauge(arena));
        assertEquals(before * .7, struck(arena, foe, 10), .3);
        assertEquals(1, Objects.requireNonNull(arena.player.getAttribute(Attribute.KNOCKBACK_RESISTANCE)).getValue(), CLOSE);
        for (int i = 0; i < 5; i++) struck(arena, foe, 20);
        assertTrue(arena.again("nen_ken")); arena.tick(12);
        assertEquals(.6, foe.taken(), CLOSE, "never more than that"); assertEquals(0, far.taken(), CLOSE);
        assertTrue(foe.at.getZ() > 3, "thrown back: " + foe.at.getZ());
        assertEquals(0, Objects.requireNonNull(arena.player.getAttribute(Attribute.KNOCKBACK_RESISTANCE)).getValue(), CLOSE);
        assertEquals(before, struck(arena, foe, 10), .7, "and the guard is gone");
        unharmed(arena);
    }
    @Test void theShellBurnsAuraEvenWhoCrouchesAndEndsWithItOrWithTheNextTechnique() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
        assertFalse(arena.cast("nen_ken"), "without aura there is nothing to wear");
        harden(arena); assertTrue(arena.cast("nen_ken"));
        arena.crouch(true); arena.tick(99); arena.crouch(false);
        assertEquals("§b§l氣・堅 60", gauge(arena), "eight a second, and no breath comes in");
        arena.tick(155);
        assertFalse(arena.open("nen_ken")); assertFalse(gauge(arena).contains("堅"));
        assertEquals(0, foe.taken(), CLOSE, "nobody struck, nothing to give back");
        harden(arena); assertTrue(arena.cast("nen_ken")); arena.tick(20);
        assertTrue(arena.cast("nen_janken")); arena.tick(1);
        assertFalse(gauge(arena).contains("堅"), "one technique takes it all"); assertFalse(arena.open("nen_ken"));
        unharmed(arena);
    }
    @Test void aShellInTheMiddleOfTheUltimateDoesNotEndIt() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe);
        pray(arena); arena.basics(foe, 2);
        assertTrue(arena.cast("nen_ken")); arena.tick(12);
        assertTrue(gauge(arena).startsWith("§6觀音"), gauge(arena));
        assertTrue(arena.again("nen_ken")); arena.tick(10);
        assertTrue(gauge(arena).startsWith("§6觀音"), gauge(arena));
        arena.hub.cancel(arena.player); arena.tick(2);
        assertEquals(0, Objects.requireNonNull(arena.player.getAttribute(Attribute.KNOCKBACK_RESISTANCE)).getValue(), CLOSE);
        unharmed(arena);
    }

    @Test void theShellCoolsDownOnlyFromItsEndOn() {
        Arena arena = arena();
        var skills = mock(com.customrpg.managers.TalentSkillManager.class);
        when(arena.plugin.getTalentSkillManager()).thenReturn(skills); when(skills.remaining(arena.player, "nen_ken")).thenReturn(22_000L);
        assertEquals(2.5, arena.hub.cooling(arena.player, arena.tree.talent("nen_ken")), CLOSE); assertEquals(1, arena.hub.cooling(arena.player, arena.tree.talent("nen_ko")), CLOSE);
        harden(arena); assertTrue(arena.cast("nen_ken")); arena.tick(60);
        verify(skills, never()).reduceCooldown(any(), eq("nen_ken"), anyDouble());
        assertTrue(arena.again("nen_ken"));
        verify(skills).reduceCooldown(arena.player, "nen_ken", 12);
        unharmed(arena);
    }

    // ---- lent aura

    @Test void aDebtGrowsWithTimeAndBlowsAndComesHomeWithInterest() {
        double[] dealt = new double[3];
        for (int way = 0; way < 3; way++) {
            Arena arena = arena().without("nen_ten");
            Fighter foe = arena.monster(Warden.class, EntityType.WARDEN, 0, 3); arena.lookAt(foe);
            harden(arena);
            assertTrue(arena.cast("nen_loan")); arena.tick(1);
            assertEquals("§e氣・練 80", gauge(arena));
            assertTrue(arena.cast("nen_ko")); arena.tick(40);
            assertEquals("null", gauge(arena)); foe.hits.clear();
            if (way == 2) for (int i = 0; i < 12; i++) { arena.basic(foe); arena.tick(12); }
            if (way == 0) { assertTrue(arena.again("nen_loan")); arena.tick(10); assertTrue(gauge(arena).startsWith("§a氣・纏 2"), gauge(arena)); }
            arena.tick(200);
            dealt[way] = foe.taken(); assertEquals(1, foe.hits.size());
            unharmed(arena);
        }
        double power = power(arena(), "nen_loan");
        assertTrue(dealt[0] < .4 * power && dealt[0] > .24 * power, "early: " + dealt[0]);
        assertEquals((.24 + .3 + .035) * power, dealt[1], .02 * power, "patience and one punch");
        assertEquals(power, dealt[2], .03 * power, "and never more than its power");
    }
    @Test void whoOwesPaysWithBlowsAndTheNearestInherits() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 4), heir = arena.foe(2, 6), other = arena.foe(-4, 9); arena.lookAt(foe);
        arena.basics(foe, 5);
        assertTrue(arena.cast("nen_loan")); arena.tick(20);
        for (int i = 0; i < 20; i++) arena.hurt(foe, 1);
        arena.tick(2); arena.hero.health = 100;
        arena.kill(foe); arena.tick(3);
        assertTrue(arena.open("nen_loan")); assertTrue(arena.again("nen_loan")); arena.tick(10);
        assertEquals(.1 * power(arena, "nen_loan"), heir.taken(), .02, "paid off down to the last tenth"); assertEquals(0, other.taken(), CLOSE);
        unharmed(arena);
    }
    @Test void withoutAnHeirTheAuraComesBackAndNothingIsLentWithoutAura() {
        Arena arena = arena().without("nen_ten");
        Fighter foe = arena.foe(0, 4); arena.lookAt(foe);
        arena.basics(foe, 2);
        assertFalse(arena.cast("nen_loan"));
        arena.basic(foe); arena.tick(1);
        assertTrue(arena.cast("nen_loan")); arena.tick(1);
        assertEquals("§7氣 4", gauge(arena));
        arena.kill(foe); arena.tick(3);
        assertEquals("§a氣・纏 24", gauge(arena)); assertFalse(arena.open("nen_loan"));
        unharmed(arena);
    }
    @Test void twoLendersKeepTwoLedgers() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 5), friend = arena.friend(1, 0); arena.lookAt(foe);
        arena.talents.getPlayerTalents((Player) friend.body).setTalentLevel("nen_loan", 1);
        for (int i = 0; i < 3; i++) { arena.basic(foe); arena.basic(friend, foe); arena.tick(10); }
        assertTrue(arena.cast("nen_loan")); assertTrue(arena.hub.cast((Player) friend.body, arena.tree.talent("nen_loan"), 1)); arena.tick(12);
        assertTrue(arena.again("nen_loan")); arena.tick(10);
        assertEquals(1, foe.hits.size());
        arena.hub.cancel(arena.player); arena.tick(200);
        assertEquals(2, foe.hits.size());
        unharmed(arena);
    }

    // ---- the wound-up arm

    /** Presses every so many ticks until the arm lets go; returns what one enemy took. */
    private static double wound(Arena arena, Fighter foe, int gap, int presses) {
        assertTrue(arena.cast("nen_wind"));
        for (int t = 1; t < 80; t++) { if (t % gap == 0 && t / gap <= presses) arena.again("nen_wind"); arena.tick(1); }
        return foe.taken();
    }
    @Test void everyPressIsATurnAndACalmHandGetsAsFarAsAFastOne() {
        double power = power(arena(), "nen_wind");
        for (int gap : new int[]{2, 3, 4, 5, 6, 7, 8, 9}) {
            Arena arena = arena(); Fighter foe = arena.foe(0, 3); arena.lookAt(foe);
            double dealt = wound(arena, foe, gap, 99);
            assertTrue(dealt >= .92 * power && dealt <= power + CLOSE, "a press every " + gap + " ticks: " + dealt / power);
            assertEquals(1, foe.hits.size()); unharmed(arena);
        }
        Arena arena = arena(); Fighter foe = arena.foe(0, 3); arena.lookAt(foe);
        assertEquals(.325 * power, wound(arena, foe, 4, 0), CLOSE, "one press alone");
        arena = arena(); foe = arena.foe(0, 3); arena.lookAt(foe);
        assertEquals(.625 * power, wound(arena, foe, 4, 4), CLOSE, "five presses");
        assertTrue(foe.at.getZ() < 7);
    }
    @Test void auraWindsTheArmAndAFullOneThrowsEightBlocks() {
        Arena arena = arena(); Fighter foe = arena.foe(0, 3), behind = arena.foe(0, -2), out = arena.foe(0, 9); arena.lookAt(foe);
        harden(arena);
        assertEquals(.775 * power(arena, "nen_wind"), wound(arena, foe, 3, 2), CLOSE, "four turns for nothing");
        assertEquals(0, behind.taken() + out.taken(), CLOSE);
        arena = arena(); foe = arena.foe(0, 3); arena.lookAt(foe);
        wound(arena, foe, 3, 99);
        assertEquals(8, foe.at.getZ() - 3, 1, "it flies eight blocks");
        unharmed(arena);
    }
    /** A stunned player deals no damage at all, so nothing that was paid for may go off meanwhile. */
    @Test void whoIsStunnedKeepsTheArmAndTheDebtUntilItIsOver() {
        Arena arena = arena(); Fighter foe = arena.foe(0, 3); arena.lookAt(foe); harden(arena);
        assertTrue(arena.cast("nen_loan")); arena.tick(190);
        foe.hits.clear();
        assertTrue(arena.cast("nen_wind"));
        arena.hub.controls().stun(null, arena.player, 30);
        for (int t = 0; t < 29; t++) { arena.tick(1); assertEquals(0, foe.taken(), CLOSE, "tick " + t); }
        arena.tick(20);
        assertEquals(2, foe.hits.size(), "the arm and the debt");
        unharmed(arena);
    }
    @Test void anArmCutOffStrikesNobody() {
        Arena arena = arena(); Fighter foe = arena.foe(0, 3); arena.lookAt(foe);
        assertTrue(arena.cast("nen_wind")); arena.tick(4); arena.hub.cancel(arena.player); arena.tick(40);
        assertEquals(0, foe.taken(), CLOSE); assertFalse(arena.open("nen_wind"));
        unharmed(arena);
    }

    // ---- variants

    @Test void theJokerPlaysOneOfFourTricksAndIsNeverThrownBack() {
        var seen = new java.util.HashSet<String>();
        for (int i = 0; i < 40 && seen.size() < 4; i++) {
            Arena arena = arena().without("nen_ten"); arena.hero.health = 50;
            Fighter foe = arena.foe(0, 8), beside = arena.foe(1.2, 8.6); arena.lookAt(foe);
            // Every cast is another draw.
            for (int k = 0; k < i; k++) { arena.cast("nen_cards"); arena.tick(60); }
            foe.hits.clear(); beside.hits.clear(); arena.tick(300); double life = arena.hero.health;
            assertTrue(arena.cast("nen_cards"));
            boolean stunned = false;
            for (int t = 0; t < 50; t++) { arena.tick(1); stunned |= arena.hub.controls().stunned(foe.body); }
            boolean bang = beside.taken() > 0, healed = arena.hero.health > life;
            assertEquals(power(arena, "nen_cards") * (bang ? 1.125 : 1), foe.taken(), CLOSE);
            String trick = bang ? "bang" : healed ? "life" : stunned ? "stars" : "aura";
            if (trick.equals("aura")) assertEquals("§a氣・纏 35", gauge(arena));
            seen.add(trick);
            unharmed(arena);
        }
        assertEquals(java.util.Set.of("bang", "life", "stars", "aura"), seen);
    }
    @Test void theCircleSnapsHomeAndBringsThemAlong() {
        Arena arena = arena().without("nen_ten");
        Fighter near = arena.foe(0, 6), side = arena.foe(5, 0), boss = arena.monster(Warden.class, EntityType.WARDEN, -4, 4), outside = arena.foe(0, 14);
        assertTrue(arena.cast("nen_en")); assertFalse(arena.again("nen_en")); arena.tick(20);
        String before = gauge(arena);
        assertEquals("§e氣・練 60", before);
        assertTrue(arena.again("nen_en")); arena.tick(15);
        assertEquals("§f§l氣・硬 90", gauge(arena), "six each, and a boss is worth three");
        assertEquals(3.5, near.at.getZ(), .6, "dragged: " + near.at.getZ()); assertEquals(2.5, side.at.getX(), .6);
        assertEquals(-4, boss.at.getX(), .1); assertEquals(14, outside.at.getZ(), CLOSE);
        assertFalse(arena.again("nen_en"));
        unharmed(arena);
    }
    @Test void theHolyChainHealsAFriendOrOneselfAndElseItStillBinds() {
        Arena arena = arena();
        Fighter foe = arena.foe(-3, 6), friend = arena.friend(2, 5);
        friend.health = 40; arena.lookAt(friend); harden(arena);
        assertTrue(arena.cast("nen_chain")); arena.tick(12);
        double healed = friend.health - 40;
        assertTrue(healed >= friend.maxHealth * .14 - CLOSE && healed < friend.maxHealth * .2, "with full aura: " + healed); assertEquals(0, foe.taken(), CLOSE);
        arena = arena(); foe = arena.foe(0, 5); arena.lookAt(foe); arena.hero.health = 40;
        arena.hub.controls().slow(null, arena.player, .3, 200); assertTrue(arena.hub.controls().slowed(arena.player) > 0);
        arena.crouch(true); assertTrue(arena.cast("nen_chain")); arena.tick(8);
        assertTrue(arena.hero.health >= 48 - CLOSE, "oneself: " + arena.hero.health); assertEquals(0, arena.hub.controls().slowed(arena.player), CLOSE); assertEquals(0, foe.taken(), CLOSE);
        arena = arena(); foe = arena.foe(0, 5); arena.lookAt(foe); arena.crouch(true);
        assertTrue(arena.cast("nen_chain")); arena.tick(60);
        assertTrue(foe.taken() > 0, "unhurt, it binds as ever");
        unharmed(arena);
    }
}
