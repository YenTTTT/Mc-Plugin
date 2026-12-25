package com.customrpg.managers;

import com.customrpg.gui.Desk;
import com.customrpg.managers.ProtectionAreaManager.Outcome;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProtectionAreaManagerTest {
    @TempDir Path home;
    final World world = mock(World.class), other = mock(World.class);
    Desk desk; ProtectionAreaManager areas;
    @BeforeEach void setup() { when(world.getName()).thenReturn("world"); when(other.getName()).thenReturn("other"); desk = new Desk(home); areas = new ProtectionAreaManager(desk.plugin); }
    private void corners(World first, World second) { areas.corner(desk.player, true, new Location(first, 10, 70, -5)); areas.corner(desk.player, false, new Location(second, -3, 64, 8)); }

    @Test void anAreaHoldsFromTheSkyToTheGroundAndSurvivesARestart() {
        assertEquals(Outcome.NO_CORNERS, areas.create(desk.player, "營地"));
        corners(world, world);
        assertEquals(Outcome.DONE, areas.create(desk.player, "營地"));
        for (var one : new ProtectionAreaManager[]{areas, new ProtectionAreaManager(desk.plugin)}) {
            assertTrue(one.isInProtectedArea2D(new Location(world, -3, 250, 8))); assertFalse(one.isInProtectedArea2D(new Location(world, -4, 64, 8))); assertFalse(one.isInProtectedArea2D(new Location(other, 0, 64, 0)));
        }
        corners(world, world);
        assertEquals(Outcome.TAKEN, areas.create(desk.player, "營地"));
        assertTrue(areas.remove("營地")); assertFalse(areas.remove("營地"));
    }
    @Test void namesThatWouldBreakTheFileAreRefused() {
        corners(world, world);
        for (String name : new String[]{"a.b", "list", "Remove", "", "x".repeat(25)}) assertEquals(Outcome.BAD_NAME, areas.create(desk.player, name), name);
        corners(world, other);
        assertEquals(Outcome.TWO_WORLDS, areas.create(desk.player, "two"));
    }
    @Test void anUnreadableFileIsLeftAlone() throws Exception {
        Path file = home.resolve("data/protected_areas.yml");
        Files.createDirectories(file.getParent()); Files.writeString(file, "areas: [broken");
        assertFalse(areas.reload()); corners(world, world);
        assertEquals(Outcome.LOCKED, areas.create(desk.player, "new"));
        assertEquals("areas: [broken", Files.readString(file));
    }
}
