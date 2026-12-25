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

    // ---- 獸王降臨

    private static Summon king(Arena arena, Player player) { return arena.hub.summons().of(player, "king").stream().findFirst().orElse(null); }
    private static Fighter body(Arena arena, Summon summon) { return arena.fighters.stream().filter(fighter -> fighter.body == summon.body).findFirst().orElseThrow(); }
    /** Calls the king and waits until it has landed and may fight. */
    private static Summon reigning(Arena arena) {
        assertTrue(arena.cast("beast_sovereign"), () -> String.valueOf(arena.messages));
        arena.tick(KingVfx.BURST + KingVfx.LANDS + 2);
        return Objects.requireNonNull(king(arena, arena.player));
    }
    private static int stay(Arena arena) { return KingVfx.BURST + (int) value(arena, "beast_sovereign", "stay") * 20; }

    @Test void theKingComesOutOfTheGrassAsOneHugeRealWolf() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 8), friend = arena.friend(1.5, 5);
        assertTrue(arena.cast("beast_sovereign"));
        arena.tick(KingVfx.BURST - 1);
        assertNull(king(arena, arena.player), "first the ground trembles"); assertEquals(0, foe.taken(), LITTLE);
        arena.tick(1);
        Summon king = king(arena, arena.player);
        assertInstanceOf(org.bukkit.entity.Wolf.class, king.body);
        assertEquals(2.6, king.body.getAttribute(Attribute.SCALE).getValue(), LITTLE);
        assertEquals(3 * arena.hero.maxHealth, king.body.getAttribute(Attribute.MAX_HEALTH).getValue(), LITTLE);
        assertTrue(gauge(arena).contains("獸王 20") && gauge(arena).contains("♥100%"), gauge(arena));
        arena.tick(140);
        assertTrue(foe.taken(DamagePool.ULTIMATE) > .8, "it bites by itself: " + foe.taken());
        assertEquals(foe.taken(), foe.taken(DamagePool.ULTIMATE), .3, "the ultimate pays for it, only the leap of the pack is extra");
        assertTrue(gauge(arena).contains("爪印"), "whoever it bites is the prey");
        assertTrue(friend.hits.isEmpty() && arena.hero.hits.isEmpty(), "no friend is hurt");
        unharmed(arena);
    }

    @Test void theKingHuntsThePreyAndNobodyElse() {
        Arena arena = arena();
        Fighter near = arena.foe(6, 1), prey = arena.foe(-4, 11);
        arena.basic(prey);
        reigning(arena); near.hits.clear(); prey.hits.clear();
        arena.tick(160);
        assertTrue(near.hits.isEmpty()); assertTrue(prey.hits.size() >= 4, prey.hits.size() + " bites");
        assertEquals(prey.body, king(arena, arena.player).target);
        arena.basic(near); arena.tick(100);
        assertTrue(near.taken(DamagePool.ULTIMATE) > 0, "a blow at another one sends it there");
        unharmed(arena);
    }

    /** What the king does to two enemies side by side in five seconds of one form. */
    private static List<Fighter> fought(Arena arena, String form) {
        Fighter foe = arena.foe(0, 7), beside = arena.foe(1.7, 7);
        arena.basic(foe); arena.tick(1);
        reigning(arena); arena.tick(20);
        if (form != null) assertTrue(arena.cast(form));
        arena.tick(40); foe.hits.clear(); beside.hits.clear();
        arena.tick(110);
        unharmed(arena);
        return List.of(foe, beside);
    }
    @Test void itFightsInTheFormOfThePlayer() {
        Arena none = arena(), wolf = arena(), bear = arena(), fox = arena();
        double power = power(none, "beast_sovereign");
        List<Fighter> bitten = fought(none, null), torn = fought(wolf, "beast_wolf"), struck = fought(bear, "beast_bear"), burnt = fought(fox, "beast_fox");
        assertTrue(bitten.get(0).hits.stream().anyMatch(hit -> Math.abs(hit.k() - power * .05) < LITTLE), "one heavy bite"); assertEquals(0, bitten.get(1).taken(), LITTLE);
        assertTrue(torn.get(0).hits.size() > 2 * bitten.get(0).hits.size(), "a wolf bites faster and draws blood: " + torn.get(0).hits.size());
        assertEquals(0, torn.get(1).taken(), LITTLE);
        assertTrue(struck.get(1).taken(DamagePool.ULTIMATE) > 0, "the paw of a bear meets everybody in front");
        for (Fighter each : struck) assertEquals(king(bear, bear.player).body, bear.hub.taunts().bait(each.body), "and all of them turn on it");
        Fighter spirit = body(fox, king(fox, fox.player));
        assertTrue(spirit.at.distance(burnt.get(0).at) > 3.5, "a fox stays on its circle, " + spirit.at.distance(burnt.get(0).at));
        assertTrue(burnt.get(0).taken(DamagePool.ULTIMATE) > .3, "and lets its fires do the work: " + burnt.get(0).taken());
        for (List<Fighter> foes : List.of(bitten, torn, struck, burnt)) assertEquals(.036 * power * 5.5, foes.getFirst().taken(DamagePool.ULTIMATE), .55, "all forms are worth about the same");
        // The king changes with the player at any time.
        double speed = king(wolf, wolf.player).body.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
        assertTrue(wolf.cast("beast_bear")); wolf.tick(2);
        assertTrue(king(wolf, wolf.player).body.getAttribute(Attribute.MOVEMENT_SPEED).getValue() < speed);
    }

    @Test void theSecondPressIsALeapToWhereThePlayerLooks() {
        Arena arena = arena();
        Fighter prey = arena.foe(0, 6), far = arena.foe(-7, 12), beside = arena.foe(-7, 14.8);
        arena.basic(prey); arena.tick(1);
        assertTrue(arena.cast("beast_sovereign"));
        arena.tick(KingVfx.BURST);
        assertFalse(arena.open("beast_sovereign"), "not before it has landed");
        arena.tick(KingVfx.LANDS + 24);
        assertTrue(arena.open("beast_sovereign"));
        far.hits.clear();
        arena.lookAt(far);
        assertTrue(arena.again("beast_sovereign"));
        assertFalse(arena.open("beast_sovereign"), "once in four seconds");
        double high = 0;
        for (int i = 0; i < 40 && far.hits.isEmpty(); i++) { arena.tick(1); high = Math.max(high, body(arena, king(arena, arena.player)).at.getY() - Arena.FLOOR); }
        assertTrue(high > 1.5, "it flies in an arc, " + high);
        assertEquals(.064 * power(arena, "beast_sovereign"), far.hits.getFirst().k(), LITTLE);
        assertEquals(0, beside.taken(), LITTLE, "only what it lands on is hurt");
        assertTrue(gauge(arena).contains("爪印"));
        arena.tick(4);
        assertEquals(far.body, king(arena, arena.player).target, "the one it was sent at is the new prey");
        arena.tick(80);
        assertTrue(arena.open("beast_sovereign"), "then it can be sent again");
        // At the ground, without any enemy there.
        arena.look(-60, 12); far.hits.clear();
        assertTrue(arena.again("beast_sovereign"));
        double reached = -99;
        for (int i = 0; i < 40; i++) { arena.tick(1); reached = Math.max(reached, body(arena, king(arena, arena.player)).at.getX()); }
        assertEquals(6.6 - 1.4, reached, .6, "it goes where it is told, paws first");
        unharmed(arena);
    }

    @Test void theKingAnswersTheOrderOfItsLeader() {
        Arena arena = arena();
        Fighter prey = arena.foe(0, 6);
        arena.basics(prey, 5);
        reigning(arena); arena.tick(40);
        for (int i = 0; i < 40; i++) {
            arena.lookAt(prey); prey.hits.clear();
            // Between two of its own bites, or it has its mouth full.
            assertTrue(arena.cast("beast_hunt")); arena.tick(BeastVfx.Hunt.STRIKE);
            if (prey.hits.stream().anyMatch(hit -> hit.pool() == DamagePool.ULTIMATE && Math.abs(hit.k() - .055 * power(arena, "beast_sovereign")) < LITTLE)) { unharmed(arena); return; }
            arena.tick(3);
        }
        fail("the king never joins a hunt");
    }

    @Test void whenTheKingFallsThePackGoesWild() {
        Arena arena = arena();
        Fighter prey = arena.foe(0, 7);
        arena.basic(prey); arena.tick(1);
        Summon king = reigning(arena); arena.tick(30);
        arena.kill(body(arena, king)); arena.tick(1);
        assertNull(king(arena, arena.player)); assertFalse(arena.open("beast_sovereign"), "nobody is left to leap");
        assertTrue(gauge(arena).contains("狼群狂暴"), gauge(arena));
        arena.tick(KingVfx.Fallen.CRY + 10);
        assertEquals(2, wolves(arena, arena.player).size(), "two wolves take its place");
        prey.hits.clear(); arena.tick(200);
        double wild = prey.taken(DamagePool.ULTIMATE);
        assertTrue(wild > 1 && wild < .3 * 10, "they bite twice as often: " + wild);
        arena.tick(stay(arena));
        assertEquals("null", gauge(arena).replaceAll("§c爪印.*", "null"), "all of it ends when the king would have gone"); assertTrue(wolves(arena, arena.player).isEmpty());
        // A pack that is there already needs no help.
        Arena many = arena(); Fighter foe = many.foe(0, 7);
        assertTrue(many.cast("beast_call")); many.tick(24); many.basic(foe);
        Summon second = reigning(many); many.kill(body(many, second)); many.tick(30);
        assertEquals(3, wolves(many, many.player).size());
        unharmed(arena); unharmed(many);
    }

    @Test void itHowlsAndTheGrassTakesItBack() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 7);
        assertTrue(arena.cast("beast_sovereign"));
        arena.tick(stay(arena) - KingVfx.HOWL + 8);
        Summon king = king(arena, arena.player);
        assertTrue(((org.bukkit.entity.Wolf) king.body).isSitting()); assertFalse(arena.open("beast_sovereign"));
        foe.hits.clear();
        arena.tick(KingVfx.HOWL - 9);
        assertFalse(king.gone()); assertEquals(0, foe.taken(DamagePool.ULTIMATE), LITTLE, "its hunt is over");
        arena.tick(1);
        assertTrue(king.gone()); assertFalse(gauge(arena).contains("獸王"));
        arena.tick(60);
        assertTrue(wolves(arena, arena.player).isEmpty(), "nobody comes in its place"); assertEquals(0, foe.taken(DamagePool.ULTIMATE), LITTLE);
        unharmed(arena);
    }

    @Test void aLoneBossTakesWhatThePowerSaysInEveryForm() {
        for (String form : Arrays.asList(null, "beast_wolf", "beast_bear", "beast_fox")) {
            Arena arena = arena();
            Fighter boss = arena.foe(0, 7); boss.boss = true; boss.width = 2; boss.height = 3.5;
            assertTrue(arena.cast("beast_sovereign"));
            for (int t = 0; t < stay(arena) + 40; t++) {
                arena.lookAt(boss);
                if (form != null && t % 200 == 30) assertTrue(arena.cast(form));
                if (t % 140 == 60) assertTrue(arena.cast("beast_hunt"));
                if (t % 12 == 0) arena.basic(boss);
                if (arena.open("beast_sovereign")) arena.again("beast_sovereign");
                arena.tick(1);
            }
            double share = boss.taken(DamagePool.ULTIMATE) / power(arena, "beast_sovereign");
            assertTrue(share > .85 && share < 1.35, form + " is worth " + share + " of the power");
            unharmed(arena);
        }
    }

    @Test void itDoesNotStandBetweenTheLeaderAndThePrey() {
        Arena arena = arena();
        Fighter prey = arena.foe(0, 5);
        arena.basic(prey);
        Summon king = reigning(arena); body(arena, king).at = new org.bukkit.Location(arena.world, 0, Arena.FLOOR, 2.6);
        arena.tick(40);
        assertTrue(Math.abs(body(arena, king).at.getX()) > 1.5, "it makes room: " + body(arena, king).at);
        prey.hits.clear(); arena.tick(60);
        assertTrue(prey.taken(DamagePool.ULTIMATE) > .25, "and bites from the flank");
        unharmed(arena);
    }

    @Test void underALowCeilingItComesSmaller() {
        Arena arena = arena();
        arena.walls.add(new org.bukkit.util.BoundingBox(-20, Arena.FLOOR + 2, -20, 20, Arena.FLOOR + 3, 20));
        assertTrue(reigning(arena).body.getAttribute(Attribute.SCALE).getValue() < 2.3);
        unharmed(arena);
    }

    @Test void twoKingsServeTheirOwnLeaders() {
        Arena arena = arena();
        Fighter other = arena.friend(12, 0); Player second = (Player) other.body;
        arena.tree.talents().values().forEach(talent -> arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank()));
        Fighter mine = arena.foe(0, 7), theirs = arena.foe(12, 7);
        arena.basic(mine); arena.hub.basicHit(second, theirs.body, 20); arena.tick(1);
        assertTrue(arena.cast("beast_sovereign")); assertTrue(arena.hub.cast(second, arena.tree.talent("beast_sovereign"), 1));
        arena.tick(90);
        assertEquals(mine.body, king(arena, arena.player).target); assertEquals(theirs.body, king(arena, second).target);
        arena.hub.cancel(arena.player);
        assertNull(king(arena, arena.player)); assertNotNull(king(arena, second)); assertFalse(arena.open("beast_sovereign"));
        mine.hits.clear(); theirs.hits.clear(); arena.tick(90);
        assertEquals(0, mine.taken(), LITTLE); assertTrue(theirs.taken() > 0);
        assertTrue(arena.hero.hits.isEmpty() && other.hits.isEmpty());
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
        for (String way : List.of("death", "logout")) for (String last : List.of("beast_hunt", "beast_fox", "beast_sovereign", "beast_bees")) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 4);
            double speed = attribute(arena, Attribute.MOVEMENT_SPEED), firm = attribute(arena, Attribute.KNOCKBACK_RESISTANCE);
            arena.lookAt(foe);
            for (String id : List.of("beast_call", last.equals("beast_fox") ? "beast_bear" : "beast_wolf", "beast_roar")) { assertTrue(arena.cast(id)); arena.tick(9); }
            arena.basics(foe, 3);
            assertTrue(arena.cast(last), last); arena.tick(last.equals("beast_sovereign") ? 60 : 10);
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
            if (t >= next) for (String id : List.of("beast_call", "beast_hunt", "beast_wolf", "beast_bees", "beast_roar", "beast_sovereign")) {
                if (ready.getOrDefault(id, id.equals("beast_sovereign") ? 300 : 0) > t || id.equals("beast_hunt") && !gauge(arena).contains("全紅") || !arena.cast(id)) continue;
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
