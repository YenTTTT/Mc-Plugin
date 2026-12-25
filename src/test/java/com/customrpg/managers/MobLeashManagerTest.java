package com.customrpg.managers;

import com.customrpg.mobs.Field;
import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** How far a monster goes. */
class MobLeashManagerTest {
    private final Field field = new Field();
    private final MobLeashManager leash = field.plugin.getMobLeashManager();

    private Field.Creature at(String id, double x, double range) {
        var monster = field.spawn(id, x, 0, 27);
        leash.recordHome(monster.mob(), monster.at, range);
        return monster;
    }
    @Test void aHuntEndsWhereTheRangeEnds() {
        var monster = at("bog_bones", 0, 20);
        var hero = field.join(15, 0);
        assertFalse(leash.shouldCancelTarget(monster.mob(), hero.player()));
        hero.at = field.at(30, 0);
        assertTrue(leash.shouldCancelTarget(monster.mob(), hero.player()));
        monster.memory.put("Target", hero.body);
        monster.at = field.at(19, 0);
        leash.update(monster.mob());
        assertNull(monster.memory.get("Target"));
        assertEquals(.5, monster.walkingTo.getX(), 1e-9);
    }
    @Test void whoIsHopelesslyLostIsPutBack() {
        var monster = at("bog_bones", 0, 20);
        monster.at = field.at(33, 0);
        leash.update(monster.mob());
        assertEquals(.5, monster.at.getX(), 1e-9);
        monster.at = field.at(33, 0);
        field.set(0, 64, 0, Material.STONE);
        leash.update(monster.mob());
        assertTrue(monster.removed, "There is no home any more");
    }
    @Test void homeMayBeUnderWater() {
        for (int y = 64; y < 67; y++) field.set(0, y, 0, Material.WATER);
        var drowned = at("bog_drowned", 0, 20);
        drowned.at = field.at(33, 0);
        leash.update(drowned.mob());
        assertFalse(drowned.removed);
        assertEquals(.5, drowned.at.getX(), 1e-9);
    }
    @Test void townsAreNoPlaceForThem() {
        when(field.zones.isSafeZone(any())).thenAnswer(call -> call.<Location>getArgument(0).getX() > 10);
        var monster = at("bog_bones", 0, 40);
        var hero = field.join(12, 0);
        assertTrue(leash.shouldCancelTarget(monster.mob(), hero.player()));
        monster.at = field.at(11, 0);
        leash.update(monster.mob());
        assertEquals(.5, monster.at.getX(), 1e-9);
    }
    @Test void withoutAHomeOnlyTownsAreForbidden() {
        when(field.zones.isSafeZone(any())).thenAnswer(call -> call.<Location>getArgument(0).getX() > 10);
        var monster = field.spawn("bog_bones", 0, 0, 27);
        var hero = field.join(-200, 0);
        assertFalse(leash.shouldCancelTarget(monster.mob(), hero.player()));
        hero.at = field.at(12, 0);
        assertTrue(leash.shouldCancelTarget(monster.mob(), hero.player()));
        monster.at = field.at(-300, 0);
        leash.update(monster.mob());
        assertFalse(monster.removed);
    }
}
