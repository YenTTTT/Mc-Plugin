package com.customrpg.mobs;

import com.customrpg.crown.CrownWorld;
import com.customrpg.mobs.MobKind.Wild;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Ours among the monsters of ordinary worlds. */
class WildSpawnsTest {
    private final Field field = new Field();
    private final CrownWorld crown = mock(CrownWorld.class);
    private String biome = "plains";
    private final WildSpawns spawns = new WildSpawns(field.plugin, at -> biome);

    @BeforeEach void start() {
        when(field.plugin.getCrownWorld()).thenReturn(crown);
        when(field.zones.rollLevel(any())).thenReturn(4);
        field.listen(spawns);
    }
    /** @return how many of 300 were replaced */
    private int replaced(Class<? extends LivingEntity> type, SpawnReason reason) {
        int count = 0;
        var creature = (LivingEntity) field.wild(type, 3, 3).body;
        for (int i = 0; i < 300; i++) {
            int before = field.monsters().size();
            var event = new CreatureSpawnEvent(creature, reason);
            field.call(event);
            assertEquals(event.isCancelled() ? 1 : 0, field.monsters().size() - before, "One goes, one comes");
            if (event.isCancelled()) count++;
            field.creatures.removeIf(other -> other.body != creature);
        }
        return count;
    }

    @Test void aThirdOfTheMonstersIsOurs() {
        int count = replaced(Zombie.class, SpawnReason.NATURAL);
        assertTrue(count > 75 && count < 140, count + " of 300");
    }
    @Test void onlyWhatVanillaBringsByItself() {
        assertEquals(0, replaced(Zombie.class, SpawnReason.SPAWNER));
        assertEquals(0, replaced(Zombie.class, SpawnReason.CUSTOM));
        assertEquals(0, replaced(Cow.class, SpawnReason.NATURAL));
        when(crown.is(field.world)).thenReturn(true);
        assertEquals(0, replaced(Zombie.class, SpawnReason.NATURAL));
    }
    /** Phantoms and ghasts start in the air, where none of ours can stand. */
    @Test void whereOursHaveNoPlaceVanillaKeepsIts() {
        field.set(3, 63, 3, Material.AIR);
        assertEquals(0, replaced(Phantom.class, SpawnReason.NATURAL));
    }
    /** A guard of the tombs in a desert next to the spawn must not be level 28. */
    @Test void theirLevelIsThatOfThePlace() {
        field.kinds = TestKinds.kinds(Map.of("guard", "levels: [28, 32]\nwild: {weight: 1, when: any, where: [plains]}"));
        field.mobs.reload();
        LivingEntity zombie = (LivingEntity) field.wild(Zombie.class, 3, 3).body;
        while (field.monsters().isEmpty()) field.call(new CreatureSpawnEvent(zombie, SpawnReason.NATURAL));
        var guard = field.monsters().getFirst();
        assertEquals(4, field.mobs.getMobLevel(guard.body));
        assertEquals(false, guard.memory.get("Persistent"));
        assertEquals(true, guard.memory.get("RemoveWhenFarAway"));
    }

    @Test void timeMattersOnlyUnderTheSky() {
        var night = new Wild(1, "night", Set.of("forest", "cave"));
        assertTrue(WildSpawns.fits(night, "forest", false));
        assertFalse(WildSpawns.fits(night, "forest", true));
        assertTrue(WildSpawns.fits(night, "cave", true));
        assertFalse(WildSpawns.fits(night, "plains", false));
        assertTrue(WildSpawns.fits(new Wild(1, "any", Set.of("plains")), "plains", true));
    }
    @ParameterizedTest @CsvSource({"plains,plains", "savanna,plains", "mushroom_fields,plains", "meadow,plains", "dark_forest,forest", "old_growth_pine_taiga,forest", "pale_garden,forest", "snowy_taiga,snow",
            "grove,snow", "frozen_peaks,snow", "ice_spikes,snow", "cherry_grove,mountain", "windswept_hills,mountain", "stony_peaks,mountain", "deep_cold_ocean,ocean", "river,ocean", "stony_shore,ocean",
            "desert,desert", "wooded_badlands,desert", "mangrove_swamp,swamp", "bamboo_jungle,jungle"})
    void everyCountryIsKnown(String biome, String country) { assertEquals(country, WildSpawns.country(biome)); }
    @Test void belowTheSurfaceItIsACaveWhateverGrowsAbove() {
        biome = "desert";
        assertEquals("desert", spawns.place(field.at(3, 3)));
        assertEquals("cave", spawns.place(field.at(3, 20, 3)));
        assertEquals("desert", spawns.place(field.at(3, 60, 3)), "A hollow under a dune is no cave");
        field.environment = World.Environment.NETHER;
        assertEquals("nether", spawns.place(field.at(3, 3)));
        field.environment = World.Environment.THE_END;
        assertEquals("end", spawns.place(field.at(3, 3)));
    }
    @Test void everyPlaceHasSomethingOfItsOwn() {
        for (String place : Wild.PLACES) assertTrue(TestKinds.bundled().wild().stream().anyMatch(kind -> WildSpawns.fits(kind.wild(), place, false)), place + " is empty at night");
    }
}
