package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.items.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What every ability promises, checked over the whole registry with the numbers its document recommends. */
class AbilitiesTest {
    /** How a player gets away, in blocks per tick while walking. Away from the monster unless something else is better. */
    private static final double WALK = .22;
    private static double[] escape(String type) {
        return switch (type) {
            case "lunge", "volley", "bolt", "quake", "trail", "beam", "pull" -> new double[]{WALK, 0};
            case "ring", "blink" -> new double[]{0, WALK};
            default -> new double[]{0, -WALK};
        };
    }
    private Actor opponent(AbilitySpec spec) { return duel.opponent(spec, Duel.SOLDIER); }
    static List<String> all() { return Abilities.all().stream().map(ability -> ability.type).toList(); }
    static List<String> strikes() { return Abilities.all().stream().filter(ability -> ability.usual.damage() > 0).map(ability -> ability.type).toList(); }

    /** All but the one that begins with the death. */
    static List<String> living() { return all().stream().filter(type -> !type.equals("burst")).toList(); }
    static List<String> others() { return all().stream().filter(type -> !strikes().contains(type)).toList(); }

    private final Duel duel = new Duel();
    private final Arena arena = duel.arena;
    private void clean(Actor actor) {
        assertEquals(0, arena.vfx.stats().active(), "effects are left over");
        assertEquals(0, arena.vfx.stats().models(), "models are left over");
        assertTrue(actor.body.getAttribute(Attribute.MOVEMENT_SPEED).getModifiers().isEmpty(), "the monster can walk again");
        assertEquals(List.of(), arena.recorder.failures);
        assertEquals(Set.of(), arena.recorder.unknown, "names the game does not know");
        assertEquals(0, arena.refused, "effects without room");
        assertEquals(0, arena.rejectedModels, "models beyond a limit");
        assertEquals(0, arena.rejectedSamples, "particles beyond a limit");
        assertTrue(arena.worstModels <= 110, "models at once: " + arena.worstModels);
    }

    @ParameterizedTest @MethodSource("strikes") void hitsWhoeverStandsStillAfterAWarning(String type) {
        AbilitySpec spec = Duel.spec(type);
        Actor actor = opponent(spec);
        duel.cast(actor, spec);
        arena.tick(4);
        assertTrue(arena.vfx.stats().models() >= 8, "nothing to see");
        arena.settle(400);
        assertFalse(arena.hero.hits.isEmpty(), "missed");
        assertTrue(arena.hero.hits.getFirst().tick() >= spec.windup(), "struck after " + arena.hero.hits.getFirst().tick());
        assertTrue(arena.hero.taken() <= spec.damage() + 1e-6, "did " + arena.hero.taken() + " of " + spec.damage());
        assertTrue(arena.hero.taken() >= spec.damage() * .6, "did only " + arena.hero.taken() + " of " + spec.damage());
        actor.calm();
        arena.settle(60);
        clean(actor);
    }
    @ParameterizedTest @MethodSource("strikes") void missesWhoeverWalksAway(String type) {
        AbilitySpec spec = Duel.spec(type);
        Actor actor = opponent(spec);
        duel.cast(actor, spec);
        arena.tick(4);
        double[] way = escape(type);
        arena.hero.walking(way[0], way[1]);
        arena.settle(400);
        assertEquals(0, arena.hero.taken(), 1e-9);
        clean(actor);
    }
    @ParameterizedTest @MethodSource("living") void nothingHappensAfterDeath(String type) {
        AbilitySpec spec = Duel.spec(type);
        Actor actor = opponent(spec);
        duel.cast(actor, spec);
        arena.tick(Math.max(1, spec.windup() / 2));
        arena.kill(duel.last);
        actor.calm();
        arena.tick(2);
        arena.settle(400);
        assertEquals(0, arena.hero.taken(), 1e-9);
        assertEquals(0, arena.vfx.stats().active());
    }
    @ParameterizedTest @MethodSource("living") void aStunBreaksTheWindUpOff(String type) {
        AbilitySpec spec = Duel.spec(type);
        Assumptions.assumeTrue(spec.windup() >= 10);
        Actor actor = opponent(spec);
        Cast cast = duel.cast(actor, spec);
        List<Boolean> ends = new ArrayList<>();
        cast.onEnd(ends::add);
        arena.tick(spec.windup() - 3);
        arena.hub.controls().stun(arena.player, actor.body, 20);
        arena.tick(1);
        assertEquals(List.of(false), ends);
        assertTrue(cast.wasted());
        arena.settle(400);
        actor.calm();
        arena.settle(100);
        assertEquals(0, arena.hero.taken(), 1e-9);
        clean(actor);
    }
    @ParameterizedTest @MethodSource("all") void refusesWhatItDoesNotKnow(String type) {
        Ability ability = Abilities.of(type);
        AbilitySpec usual = ability.example();
        Abilities.validate(usual);
        assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec(type, "colour", "red")));
        for (Key key : ability.keys) {
            if (key instanceof Key.Number number) assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec(type, number.name(), number.max() + 1)));
            else assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec(type, key.name(), "No Such Thing")));
        }
        if (usual.damage() == 0) assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec(type, "damage", 1)));
        else if (!ability.harmless(usual)) assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec(type, "damage", 0)));
        if (ability.escape(usual) > 0) assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec(type, "windup", 5)), "too quick to leave");
    }
    @ParameterizedTest @ValueSource(strings = {"pool", "trail"}) void whatLiesOnTheGroundGoesWithTheMonster(String type) {
        AbilitySpec spec = Duel.spec(type);
        Actor actor = opponent(spec);
        duel.cast(actor, spec);
        while (arena.hero.hits.isEmpty()) arena.tick(1);
        arena.kill(duel.last);
        actor.calm();
        int hits = arena.hero.hits.size();
        arena.settle(200);
        assertEquals(hits, arena.hero.hits.size());
        assertEquals(0, arena.vfx.stats().active());
    }
    /** Fire burns on its own, and the number in the data file is still the whole damage. */
    @ParameterizedTest @MethodSource("strikes") void fireAndPoisonTakeTheirPartLater(String type) {
        Assumptions.assumeTrue(Abilities.of(type).keys.contains(Ability.TOUCH) && !type.equals("burst"));
        for (String touch : List.of("fire", "poison")) {
            Duel other = new Duel();
            AbilitySpec spec = Duel.spec(type, "touch", touch);
            other.cast(other.opponent(spec, Duel.BEAST), spec);
            other.arena.settle(400);
            other.arena.tick(100);
            assertTrue(other.arena.hero.hits.size() >= 4, "burns in " + other.arena.hero.hits.size() + " hits");
            assertTrue(other.arena.hero.taken() <= spec.damage() + 1e-6 && other.arena.hero.taken() >= spec.damage() * .6, touch + " did " + other.arena.hero.taken() + " of " + spec.damage());
        }
    }
    @ParameterizedTest @MethodSource("others") void whatDoesNoDamageIsSeenAndEnds(String type) {
        AbilitySpec spec = Duel.spec(type);
        Actor actor = opponent(spec);
        duel.cast(actor, spec);
        arena.tick(4);
        assertTrue(arena.vfx.stats().models() >= 8, "nothing to see");
        arena.settle(600);
        actor.calm();
        arena.settle(100);
        assertEquals(0, arena.hero.taken(), 1e-9);
        clean(actor);
    }

    // ---- what only some of them do

    @Test void guardCoversTheFrontAndTurnsSlowly() {
        Actor actor = duel.monster(0, 3, Duel.SOLDIER);
        Cast cast = duel.cast(actor, Duel.spec("guard"));
        assertEquals(1, actor.guarded(arena.player.getLocation()), "before it is raised");
        arena.tick(cast.windup() + 2);
        assertFalse(cast.busy(), "it hits as usual behind its shield");
        assertEquals(.3, actor.guarded(arena.player.getLocation()), 1e-9);
        Location behind = arena.player.getLocation().add(0, 0, 6);
        assertEquals(1, actor.guarded(behind), 1e-9);
        arena.hero.at = behind;
        arena.tick(20);
        assertEquals(1, actor.guarded(behind), 1e-9, "it cannot turn that fast");
        arena.tick(40);
        assertEquals(.3, actor.guarded(behind), 1e-9);
        arena.settle(200);
        assertEquals(1, actor.guarded(behind), 1e-9);
        clean(actor);
    }
    @Test void aBannerHelpsItsNeighboursUntilSomebodyBreaksIt() {
        Actor friend = duel.monster(4, 4, Duel.SOLDIER), far = duel.monster(0, 14, Duel.SOLDIER), actor = duel.monster(0, 3, Duel.SOLDIER);
        AbilitySpec spec = Duel.spec("banner");
        assertTrue(Abilities.of("banner").ready(actor, arena.player, spec));
        duel.cast(actor, spec);
        arena.tick(spec.windup() + 12);
        assertFalse(Abilities.of("banner").ready(actor, arena.player, spec), "one at a time");
        assertEquals(1.2, friend.strength(), 1e-9);
        assertEquals(1.2, actor.strength(), 1e-9);
        assertEquals(1, far.strength(), 1e-9);
        // The pole stands in front of the bearer, 2.3 blocks from the hero, who looks that way.
        for (int i = 0; i < 2; i++) { duel.pack.swing(arena.player); duel.pack.swing(arena.player); arena.tick(8); }
        assertTrue(actor.keeps("banner"), "a flurry of swings counts once");
        duel.pack.swing(arena.player);
        assertFalse(actor.keeps("banner"));
        arena.tick(20);
        for (Actor each : List.of(friend, actor)) { each.refresh(); assertEquals(1, each.strength(), 1e-9); }
        arena.settle(100);
        clean(actor);
        clean(friend);
    }
    @Test void aBannerFallsWithItsBearer() {
        Actor friend = duel.monster(4, 4, Duel.SOLDIER), actor = duel.monster(0, 3, Duel.SOLDIER);
        duel.cast(actor, Duel.spec("banner"));
        arena.tick(40);
        arena.kill(duel.last);
        actor.calm();
        arena.tick(20);
        friend.refresh();
        assertEquals(1, friend.strength(), 1e-9);
        arena.settle(60);
        assertEquals(0, arena.vfx.stats().active());
    }
    @Test void mendHealsUntilTheThreadTears() {
        AbilitySpec spec = Duel.spec("mend");
        for (String how : List.of("undisturbed", "wounded", "apart", "stunned")) {
            Duel other = new Duel();
            Actor healer = other.opponent(spec, Duel.SOLDIER);
            Arena.Fighter friend = other.arena.fighters.stream().filter(fighter -> fighter.maxHealth == 1000).findFirst().orElseThrow(), self = other.last;
            assertTrue(Abilities.of("mend").ready(healer, other.arena.player, spec));
            other.cast(healer, spec);
            other.arena.tick(spec.windup() + 31);
            assertEquals(525, friend.health, 1, how);
            switch (how) {
                case "wounded" -> self.health *= .9;
                case "apart" -> friend.at = friend.at.clone().add(14, 0, 0);
                case "stunned" -> other.arena.hub.controls().stun(other.arena.player, self.body, 20);
                default -> {}
            }
            other.arena.settle(200);
            assertEquals(how.equals("undisturbed") ? 650 : 525, friend.health, 1, how);
            assertEquals(0, other.arena.vfx.stats().active());
        }
    }
    @Test void calledHelpersLiveAsLongAsTheFight() {
        Actor actor = duel.monster(0, 6, Duel.SOLDIER);
        Arena.Fighter master = duel.last;
        AbilitySpec spec = Duel.spec("call");
        Ability call = Abilities.of("call");
        duel.cast(actor, spec);
        arena.tick(spec.windup() - 1);
        assertEquals(0, duel.helpers.size(), "announced first");
        arena.tick(20);
        assertEquals(2, duel.helpers.size());
        for (Arena.Fighter helper : duel.helpers) {
            assertSame(arena.player, ((Mob) helper.body).getTarget());
            assertEquals(false, helper.memory.get("Persistent"));
            assertTrue(helper.body.getPersistentDataContainer().has(new NamespacedKey("customrpg", "mob_summoned")));
        }
        assertTrue(call.ready(actor, arena.player, spec), "two of three");
        duel.cast(actor, spec);
        arena.tick(spec.windup() + 20);
        assertEquals(3, duel.helpers.size(), "never more than the most");
        assertFalse(call.ready(actor, arena.player, spec));
        arena.kill(duel.helpers.getFirst());
        assertTrue(call.ready(actor, arena.player, spec));
        arena.kill(master);
        actor.calm();
        arena.tick(30);
        assertTrue(duel.helpers.stream().allMatch(Arena.Fighter::dead), "they crumble with their master");
        arena.settle(60);
        assertEquals(0, arena.vfx.stats().active());
    }
    @Test void blinkFindsRoomOnTheRightSideOfTheWall() {
        for (boolean walled : new boolean[]{false, true}) {
            Duel other = new Duel();
            if (walled) other.arena.wall(-4, -2, 4, -1.2, 3);
            Actor actor = other.monster(0, 6, Duel.SOLDIER);
            other.cast(actor, Duel.spec("blink"));
            other.arena.tick(14);
            Location at = actor.body.getLocation();
            assertEquals(2.4, Math.hypot(at.getX(), at.getZ()), .01);
            assertTrue(walled ? at.getZ() > -1.2 : at.getZ() < -2, "stands at " + at.getX() + ", " + at.getZ());
        }
        Duel far = new Duel();
        assertThrows(IllegalArgumentException.class, () -> Abilities.validate(Duel.spec("blink", "to", "away")));
        Actor actor = far.monster(0, 2, Duel.SOLDIER);
        far.cast(actor, Duel.spec("blink", "to", "away", "distance", 9, "damage", 0));
        far.arena.tick(14);
        assertEquals(9, actor.body.getLocation().getZ(), .01);
        far.arena.settle(60);
        assertEquals(0, far.arena.hero.taken());
    }
    @Test void burstSplitsOnceAndOnlyWhenBeaten() {
        AbilitySpec spec = Duel.spec("burst", "kind", "honey_slime", "count", 3, "damage", 0, "windup", 10);
        Actor actor = duel.monster(0, 5, Duel.SOLDIER);
        Abilities.of("burst").gone(actor, spec, false);
        arena.settle(60);
        assertEquals(0, duel.helpers.size());
        duel.cast(actor, spec);
        arena.settle(60);
        assertEquals(3, duel.helpers.size());
        assertEquals(0, arena.hero.taken());
        Arena.Fighter small = duel.helpers.getFirst();
        Actor child = new Actor(arena.plugin, duel.pack, (Mob) small.body, Duel.kind("small", Duel.SOLDIER, spec));
        arena.kill(small);
        Abilities.of("burst").gone(child, spec, true);
        arena.settle(60);
        assertEquals(3, duel.helpers.size(), "the small ones do not split again");
    }
    @Test void rageLastsUntilTheFightIsOver() {
        assertThrows(IllegalArgumentException.class, () -> Abilities.validate(new AbilitySpec("rage", 120, 0, 32, 20, 0, 1, Map.of())));
        AbilitySpec spec = Duel.spec("rage");
        Actor actor = duel.monster(0, 5, Duel.SOLDIER);
        double speed = actor.body.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
        duel.cast(actor, spec);
        arena.tick(60);
        assertEquals(1.25, actor.strength(), 1e-9);
        assertEquals(speed * 1.3, actor.body.getAttribute(Attribute.MOVEMENT_SPEED).getValue(), 1e-9);
        assertFalse(Abilities.of("rage").ready(actor, arena.player, spec), "once");
        assertTrue(arena.vfx.stats().models() >= 6, "one can see it");
        actor.calm();
        assertEquals(1, actor.strength(), 1e-9);
        arena.settle(60);
        clean(actor);
    }
    @Test void aThiefGivesBackTwiceWhenBeatenAndOnceWhenItLeaves() {
        for (boolean beaten : new boolean[]{true, false}) {
            Duel other = new Duel();
            AbilitySpec spec = Duel.spec("steal", "most", 4);
            List<Integer> dropped = new ArrayList<>(), returned = new ArrayList<>();
            ItemRefs refs = mock(ItemRefs.class);
            doAnswer(call -> returned.add(call.<ItemStack>getArgument(1).getAmount())).when(refs).give(any(Player.class), any(ItemStack.class));
            when(other.arena.plugin.getItemRefs()).thenReturn(refs);
            when(other.arena.world.dropItemNaturally(any(Location.class), any(ItemStack.class))).thenAnswer(call -> { dropped.add(call.<ItemStack>getArgument(1).getAmount()); return mock(Item.class); });
            try (var made = mockConstruction(ItemStack.class, (item, context) -> when(item.getAmount()).thenReturn((Integer) context.arguments().get(1)))) {
                Actor actor = other.opponent(spec, Duel.SOLDIER);
                assertTrue(Abilities.of("steal").ready(actor, other.arena.player, spec));
                other.cast(actor, spec);
                other.arena.tick(40);
                assertEquals(6, Purse.of(other.arena.player));
                assertFalse(Abilities.of("steal").ready(actor, other.arena.player, spec), "its pouch is full");
                Abilities.of("steal").gone(actor, spec, beaten);
                Abilities.of("steal").gone(actor, spec, beaten);
                actor.calm();
                assertEquals(beaten ? List.of(8) : List.of(), dropped);
                assertEquals(beaten ? List.of() : List.of(4), returned);
                assertEquals(2, other.arena.messages.size());
            }
            other.arena.settle(60);
            assertEquals(0, other.arena.vfx.stats().active());
        }
    }
    @Test void fadeEndsWhenSomebodyStrikesIt() {
        AbilitySpec spec = Duel.spec("fade");
        Actor actor = duel.opponent(spec, Duel.SOLDIER);
        Cast cast = duel.cast(actor, spec);
        arena.tick(spec.windup() + 3);
        assertEquals(true, duel.last.memory.get("Invisible"));
        cast.struck(arena.player.getLocation());
        assertEquals(false, duel.last.memory.get("Invisible"));
        arena.settle(200);
        assertEquals(0, arena.hero.taken());
        clean(actor);
    }
    @Test void unknownAbilitiesAreNamed() {
        var error = assertThrows(IllegalArgumentException.class, () -> Abilities.validate(new AbilitySpec("dance", 8, 0, 4, 16, 1, 1, Map.of())));
        assertTrue(error.getMessage().contains("dance") && error.getMessage().contains("slam"));
    }
}
