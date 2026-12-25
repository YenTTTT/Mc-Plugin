package com.customrpg.worldevent;

import com.customrpg.crown.CrownTags;
import com.customrpg.mobs.Field;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Every event, played from the call to the end by one player and by several. */
class EventStoriesTest {
    @TempDir Path folder;
    private EventField world;
    private Field.Creature hero;
    private WorldEvent event;

    /** The writer has to be done before the folder goes. */
    @AfterEach void theWriterIsDone() { if (world != null) world.events.shutdown(); }
    private void begin(String id, int players) {
        world = new EventField(folder);
        world.events.start();
        hero = world.join(0, 0, 20);
        for (int i = 1; i < players; i++) world.join(2 + i, -1, 20);
        event = world.begin(id, hero);
    }
    /** Runs until it is decided; every second somebody does something. */
    private void play(int most, Runnable each) {
        for (int i = 0; i < most && event.phase() != WorldEvent.Phase.AFTERMATH && event.phase() != WorldEvent.Phase.GONE; i++) { world.seconds(1); each.run(); }
    }
    private void over(boolean won, int linger) {
        assertEquals(won, event.won(), () -> event.phase() + " " + hero.messages);
        world.seconds(linger);
        world.tick(4);
        assertEquals(WorldEvent.Phase.GONE, event.phase());
        assertEquals(List.of(), world.leftovers());
        assertEquals(List.of(), world.trouble());
    }
    private void fight(int each) { for (int i = 0; i < each; i++) world.slay(event, hero); }
    private Field.Creature actor(Class<? extends Entity> type) { return world.field.all(type).stream().filter(c -> CrownTags.owner(c.body).equals("event")).findFirst().orElseThrow(); }
    private void click(Field.Creature who, Field.Creature what) {
        var click = mock(PlayerInteractEntityEvent.class);
        when(click.getRightClicked()).thenReturn(what.body);
        when(click.getPlayer()).thenReturn(who.player());
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        world.field.call(click);
        verify(click).setCancelled(true);
    }

    @ParameterizedTest @ValueSource(ints = {1, 6}) void theCaravanArrivesAndOpensItsStall(int players) {
        begin("caravan", players);
        Set<Location> seen = new HashSet<>();
        play(400, () -> {
            for (var mule : world.field.all(Mule.class)) { hero.at = mule.at.clone().add(2, 0, 2); seen.add(mule.at.clone()); }
            fight(2);
        });
        assertTrue(seen.size() > 20, "the mule walks: " + seen.size());
        assertEquals(1, world.field.all(WanderingTrader.class).size());
        world.seconds(5);
        click(hero, actor(WanderingTrader.class));
        verify(world.field.plugin.getShops()).open(hero.player(), "caravan");
        over(true, 190);
    }
    @Test void aCaravanWithoutCompanyDoesNotMoveAndWithoutHelpDoesNotArrive() {
        begin("caravan", 1);
        world.seconds(3);
        hero.at = world.field.at(0, -60);
        world.seconds(2);
        Location before = actor(Mule.class).at.clone();
        world.seconds(6);
        assertEquals(before, actor(Mule.class).at);
        play(400, () -> {
            for (var mule : world.field.all(Mule.class)) { hero.at = mule.at.clone().add(6, 0, 0); for (var foe : world.field.monsters()) foe.at = mule.at.clone(); }
        });
        over(false, 14);
    }
    @ParameterizedTest @ValueSource(ints = {1, 5}) void theStarFallsAndItsGuardianNeedsTheCrystals(int players) {
        begin("meteor", players);
        world.seconds(5);
        assertTrue(world.field.all(BlockDisplay.class).size() >= 5, "everybody sees it");
        world.seconds(20);
        assertTrue(world.field.all(BlockDisplay.class).isEmpty());
        for (int i = 0; i < 120 && guardian().isEmpty(); i++) { fight(3); world.seconds(1); }
        world.seconds(2);
        var guardian = guardian().orElseThrow();
        assertTrue(world.field.hit(hero.body, guardian, 5).isCancelled(), "fed by the crystals");
        // Walk around the crater until every crystal is pushed down.
        for (int i = 0; i < 24 * 9 && world.field.hit(hero.body, guardian, .01).isCancelled(); i++) {
            double angle = i / 4 * Math.PI / 12;
            hero.at = event.site().at().add(Math.sin(angle) * 11, 0, Math.cos(angle) * 11);
            world.seconds(1);
        }
        assertFalse(world.field.hit(hero.body, guardian, 5).isCancelled());
        world.slay(event, hero);
        if (event.phase() == WorldEvent.Phase.RUNNING) play(30, () -> fight(5));
        over(true, 18);
        assertTrue(world.events.balance(hero.player(), "meteor_fragment") > 0);
    }
    private Optional<Field.Creature> guardian() { return world.field.monsters().stream().filter(m -> "meteor_core_guardian".equals(world.field.mobs.getCustomMobKey(m.body))).findFirst(); }
    @ParameterizedTest @ValueSource(ints = {1, 4}) void theRedNightEndsWithTheSun(int players) {
        begin("blood_moon", players);
        int[] slain = {0};
        play(700, () -> { if (world.slay(event, hero)) slain[0]++; });
        assertTrue(slain[0] > 20, "" + slain[0]);
        assertTrue(world.time() >= 23000 && world.time() < 23100, "" + world.time());
        assertTrue(world.events.balance(hero.player(), "blood_moon_essence") > 0);
        over(true, 6);
    }
    @Test void aPartySharesTheExperienceOfAnEvent() {
        begin("blood_moon", 1);
        var friend = world.join(2, -1, 20);
        world.field.parties.join(hero.player(), friend.player());
        play(700, () -> world.slay(event, hero));
        over(true, 6);
        assertTrue(world.field.experience.get(hero.id) > 0); assertEquals(world.field.experience.get(hero.id), world.field.experience.get(friend.id));
    }
    @Test void townsAreSparedByTheRedMoon() {
        begin("blood_moon", 1);
        when(world.field.zones.isSafeZone(any())).thenReturn(true);
        world.seconds(120);
        assertEquals(List.of(), world.field.monsters());
    }
    @Test void theRedMoonWaitsForTheEvening() {
        world = new EventField(folder);
        world.dawn = 12000;
        world.events.start();
        hero = world.join(0, 0, 20);
        event = world.begin("blood_moon", hero);
        world.seconds(30);
        assertEquals(List.of(), world.field.monsters());
        assertNull(world.events.around(hero.player()), "no music before the moon");
        world.seconds(60);
        assertFalse(world.field.monsters().isEmpty());
        assertSame(event, world.events.around(hero.player()));
        world.events.stopAll();
    }
    @Test void starsAreCaughtAndAWishComesTrue() {
        begin("star_night", 1);
        world.answer = Blessings.Blessing.WISDOM.ordinal();
        for (int i = 0; i < 310 * 4 && event.running() || i < 10; i++) {
            // The hero runs to whatever lies there: the newest star is the one with the last effect.
            var star = world.stars(event).stream().findFirst();
            star.ifPresent(at -> hero.at = at);
            world.tick(5);
        }
        over(true, 10);
        assertEquals(Blessings.Blessing.WISDOM, world.events.blessings().of(hero.player()));
        assertEquals(1.3, world.events.blessings().lesson(hero.player()), 1e-9);
        world.seconds(16 * 60);
        assertNull(world.events.blessings().of(hero.player())); assertEquals(1, world.events.blessings().lesson(hero.player()), 1e-9);
    }
    @ParameterizedTest @ValueSource(ints = {1, 4}) void thirteenIsTheRightAnswer(int players) {
        begin("fog_bell", players);
        world.seconds(10);
        var people = world.field.all(ArmorStand.class);
        assertEquals(7, people.size());
        click(hero, people.getFirst());
        assertTrue(hero.messages.getLast().startsWith("霧裡的人："));
        Field.Creature counter = people.getLast();
        hero.at = counter.at.clone().add(1, 0, 0);
        world.answer = 0;
        click(hero, counter);
        world.seconds(4);
        assertFalse(world.field.monsters().isEmpty(), "twelve makes them angry");
        for (int i = 0; i < 20; i++) { world.seconds(1); fight(2); }
        assertTrue(event.running());
        world.seconds(10);
        world.answer = 1;
        click(hero, counter);
        over(true, 12);
    }
    @Test void theHenIsTouchedLaysEggsAndLeaves() {
        begin("hen_parade", 1);
        Location[] first = {null};
        play(130, () -> {
            var hens = world.field.all(Chicken.class);
            if (hens.isEmpty()) return;
            if (first[0] == null) first[0] = hens.getFirst().at.clone();
            hero.at = hens.getFirst().at.clone();
        });
        assertTrue(world.field.given.stream().anyMatch(item -> item.startsWith("vanilla:emerald")));
        over(true, 7);
        assertTrue(hero.messages.stream().anyMatch(line -> line.contains("東南邊")));
    }
    @Test void theHenKeepsAwayFromTowns() {
        begin("hen_parade", 1);
        when(world.field.zones.isSafeZone(any())).thenAnswer(call -> call.<Location>getArgument(0).getX() > 12);
        for (int i = 0; i < 60; i++) { world.seconds(1); for (var hen : world.field.all(Chicken.class)) assertTrue(hen.at.getX() <= 13, hen.at.toString()); }
        world.events.stopAll();
    }
    @Test void oneRunnerCarriesTheLightThroughTheWind() {
        begin("lamp_run", 1);
        hero.memory.put("Sneaking", true);
        world.seconds(2);
        walkTheLight();
        over(true, 16);
    }
    @Test void aFriendTakesTheLightOver() {
        begin("lamp_run", 2);
        world.field.players();
        var friend = world.field.creatures.stream().filter(c -> c.body instanceof Player && c != hero).findFirst().orElseThrow();
        world.seconds(2);
        friend.at = hero.at.clone().add(0, 0, 30);
        world.seconds(6);
        friend.at = hero.at.clone().add(.5, 0, 0);
        world.seconds(1);
        assertTrue(event.contribution().of(friend.id) >= 1 || event.contribution().of(hero.id) >= 1);
        world.events.stopAll();
        assertEquals(List.of(), world.leftovers());
    }
    private void walkTheLight() {
        List<Location> posts = new ArrayList<>(world.posts());
        for (int round = 0; round < 60 && !event.won() && event.running(); round++) {
            if (posts.isEmpty()) { world.seconds(1); posts.addAll(world.posts()); continue; }
            for (Location post : posts) {
                if (!event.running()) return;
                for (int i = 0; i < 40 && flat(hero.at, post) > 1; i++) { hero.at.add(post.toVector().subtract(hero.at.toVector()).setY(0).normalize().multiply(Math.min(1, flat(hero.at, post)))); world.tick(4); }
                world.seconds(6);
            }
        }
    }
    private static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }
    @Test void wallsDoNotStopACaravanForever() {
        world = new EventField(folder);
        for (int x = -20; x <= 20; x++) for (int y = 64; y < 68; y++) world.field.set(x, y, 30, Material.STONE);
        world.events.start();
        hero = world.join(0, 0, 20);
        // Towards the wall there is no road; the walk bends around it or the event says no.
        String refusal = world.events.start("caravan", hero.player());
        if (refusal == null) { event = world.events.running().getFirst(); for (Location point : event.site().road()) assertEquals(64, point.getY()); world.events.stopAll(); }
    }
}
