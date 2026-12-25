package com.customrpg.crown.quest.play;

import com.destroystokyo.paper.entity.Pathfinder;
import org.bukkit.Location;
import org.bukkit.entity.Mob;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WayTest {
    private final Mob walker = mock(Mob.class);
    private Location at = new Location(null, 0, 64, 0);
    private int helped;

    @BeforeEach void somebodyWalks() {
        when(walker.isValid()).thenReturn(true);
        when(walker.getPathfinder()).thenReturn(mock(Pathfinder.class));
        when(walker.getLocation()).thenAnswer(call -> at.clone());
        when(walker.teleport(any(Location.class))).thenAnswer(call -> { at = call.<Location>getArgument(0).clone(); helped++; return true; });
    }
    /** @return ticks until they have arrived, at so many blocks a tick */
    private int walk(double speed, double hop) {
        var way = new Way(walker, 1, List.of(new Location(null, 12, 64, 0), new Location(null, 12, 64, 12)));
        for (int age = 0; age < 2000; age += 2) {
            if (way.tick()) return age;
            Location goal = way.next();
            double x = goal.getX() - at.getX(), z = goal.getZ() - at.getZ(), far = Math.max(.001, Math.hypot(x, z));
            at.add(x / far * speed * 2, 0, z / far * speed * 2);
            at.setY(64 + (age % 4 == 0 ? hop : 0));
        }
        throw new AssertionError("Never there");
    }

    /** A wall of shields does not get far in a second. It still walks the whole way, or nobody could take aim at it. */
    @Test void theSlowOnesAreNotStuck() {
        int ticks = walk(.03, 0);
        assertEquals(0, helped);
        assertTrue(ticks > 600, "They took " + ticks);
    }
    @Test void whoeverIsStuckIsHelpedAfterThreeSeconds() {
        assertEquals(124, walk(0, 0), 8);
        assertEquals(2, helped);
    }
    @Test void hoppingOnTheSpotDoesNotCount() {
        assertEquals(124, walk(0, 1.2), 8);
        assertEquals(2, helped);
    }
}
