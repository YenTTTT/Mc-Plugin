package com.customrpg.crown.quest;

import com.customrpg.crown.quest.WayFinder.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class WayFinderTest {
    /** Flat ground at height 64; everything in the sets is full, or has no floor. */
    private final Set<Cell> full = new HashSet<>(), holes = new HashSet<>();
    private final Ground ground = new Ground() {
        @Override public boolean free(int x, int y, int z) { return !firm(x, y, z); }
        @Override public boolean firm(int x, int y, int z) { return full.contains(new Cell(x, y, z)) || y < 64 && !holes.contains(new Cell(x, 0, z)); }
    };
    private List<Cell> way(Cell from, Cell to) {
        var way = new WayFinder(ground, 26, 1200).path(from, to);
        for (int i = 1; i < way.size(); i++) {
            Cell a = way.get(i - 1), b = way.get(i);
            assertTrue(Math.abs(a.x() - b.x()) <= 1 && Math.abs(a.z() - b.z()) <= 1 && b.y() - a.y() <= 1 && a.y() - b.y() <= 3, "One step at a time: " + a + b);
            assertTrue(ground.firm(b.x(), b.y() - 1, b.z()) && ground.free(b.x(), b.y(), b.z()), "Feet on the ground: " + b);
        }
        return way;
    }
    @Test void openGroundIsCrossedStraight() {
        var way = way(new Cell(0, 64, 0), new Cell(0, 64, 12));
        assertTrue(way.getLast().to(new Cell(0, 64, 12)) < 1.5);
        assertTrue(way.stream().allMatch(cell -> cell.x() == 0));
    }
    @Test void aGoalFarAwayEndsWhereOneStopsSeeing() {
        var way = way(new Cell(0, 64, 0), new Cell(400, 90, 0));
        assertEquals(26, way.getLast().x(), 1);
    }
    @Test void itGoesAroundAHouse() {
        for (int x = -6; x <= 6; x++) for (int y = 64; y < 68; y++) full.add(new Cell(x, y, 5));
        var way = way(new Cell(0, 64, 0), new Cell(0, 64, 12));
        assertTrue(way.getLast().to(new Cell(0, 64, 12)) < 1.5, way.toString());
        assertTrue(way.stream().anyMatch(cell -> Math.abs(cell.x()) > 6));
    }
    @Test void stairsAreClimbedAndCliffsAreNot() {
        for (int z = 1; z <= 8; z++) for (int y = 64; y < 64 + z; y++) for (int x = -1; x <= 1; x++) full.add(new Cell(x, y, z));
        assertTrue(way(new Cell(0, 64, 0), new Cell(0, 72, 8)).getLast().y() >= 71);
        for (int x = -40; x <= 40; x++) for (int z = -40; z <= -5; z++) holes.add(new Cell(x, 0, z));
        assertEquals(-4, way(new Cell(0, 64, 0), new Cell(0, 64, -20)).getLast().z(), "Stops at the edge");
    }
    @Test void whoIsWalledInStaysWhereTheyAre() {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) for (int y = 64; y < 67; y++) full.add(new Cell(x, y, z));
        assertEquals(1, way(new Cell(0, 64, 0), new Cell(9, 64, 9)).size());
    }
}
