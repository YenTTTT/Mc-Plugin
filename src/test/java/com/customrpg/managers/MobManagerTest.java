package com.customrpg.managers;

import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.mobs.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** From a line in a file to a creature in the world, and where such a creature may stand. */
class MobManagerTest {
    private final Field field = new Field();
    private final MobManager mobs = field.mobs;

    private Location spot(int x, int y, int z) { return mobs.findSafeSpawnLocationExact(field.at(x, y, z)); }

    @Test void aMonsterGetsTheBodyOfItsKind() {
        var scout = field.spawn("faceless_scout", 4, 0, 5);
        assertEquals(Husk.class, scout.type);
        assertEquals("faceless_scout", mobs.getCustomMobKey(scout.body));
        assertEquals(5, mobs.getMobLevel(scout.body));
        assertEquals("NORMAL", mobs.getMobTier(scout.body));
        assertEquals("[Lv.5] 無面斥候", scout.name());
        assertEquals(true, scout.memory.get("Invisible"));
        assertEquals(false, scout.memory.get("ShouldBurnInDay"));
        assertEquals(false, scout.memory.get("CanPickupItems"));
        assertEquals(false, scout.memory.get("RemoveWhenFarAway"));
        assertEquals(0, scout.base(Attribute.SPAWN_REINFORCEMENTS));
        assertEquals(mobs.getMobData("faceless_scout").health(5, 1), scout.health, 1e-6);
        assertEquals(Material.STONE_SWORD, scout.worn.get(EquipmentSlot.HAND).getType());
        assertEquals(Color.fromRGB(0x55504A), ((LeatherArmorMeta) scout.worn.get(EquipmentSlot.CHEST).getItemMeta()).getColor());
        for (EquipmentSlot slot : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
            assertEquals(0f, scout.memory.get("drop " + slot), slot.name());
    }
    @Test void elitesAndBossesShowWhatTheyAre() {
        field.kinds = TestKinds.kinds(Map.of("great", "tier: elite\nname: 隊長", "king", "tier: boss\nname: 王\nbody: {entity: husk, scale: 2.4}", "small", "name: 兵", "slow", "stats: {speed: -.5, knockback: .4, follow: 30}"));
        mobs.reload();
        var elite = field.spawn("great", 0, 0, 9);
        assertEquals("◆ [Lv.9] 隊長", elite.name());
        assertEquals("ELITE", mobs.getMobTier(elite.body));
        assertEquals(1.2, elite.base(Attribute.SCALE), 1e-9);
        var king = field.spawn("king", 8, 0, 60);
        assertEquals("☠ [Lv.60] 王", king.name());
        assertEquals(1.1, king.base(Attribute.STEP_HEIGHT), 1e-9);
        assertEquals(1, field.spawn("small", 4, 4, 1).base(Attribute.SCALE));
        var slow = field.spawn("slow", 4, 8, 1);
        assertEquals(.1, slow.base(Attribute.MOVEMENT_SPEED), 1e-9);
        assertEquals(.4, slow.base(Attribute.KNOCKBACK_RESISTANCE), 1e-9);
        assertEquals(30, slow.base(Attribute.FOLLOW_RANGE), 1e-9);
    }
    @Test void healthBeyondTheLimitOfAnAttributeIsKept() {
        var king = field.spawn("boss_nameless", 0, 0, 60);
        LivingEntity body = (LivingEntity) king.body;
        double full = InitialBalanceModel.mobHealth(60, InitialBalanceModel.Role.GROUP_BOSS, 1) * 1.25;
        assertTrue(full > 1024);
        assertEquals(1024, king.health, 1e-9);
        assertEquals(full, MobManager.getVirtualMaxHP(body), 1e-6);
        MobManager.setVirtualCurrentHP(body, full / 4);
        assertEquals(256, king.health, 1e-6);
        MobManager.healVirtualHP(body, full / 4);
        assertEquals(full / 2, MobManager.getVirtualCurrentHP(body), 1e-6);
        assertTrue(MobManager.damageVirtualHP(body, full));
        assertTrue(king.health > 0, "Only damage kills");
    }
    /** Healing an ordinary monster once left a number behind that was never updated again. */
    @Test void ordinaryHealthIsNotMixedUpWithTheVirtualOne() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        LivingEntity body = (LivingEntity) rat.body;
        double full = body.getMaxHealth();
        MobManager.setVirtualCurrentHP(body, full / 2);
        MobManager.healVirtualHP(body, 1);
        rat.health = 3;
        assertFalse(MobManager.hasVirtualHP(body));
        assertEquals(3, MobManager.getVirtualCurrentHP(body), 1e-9);
        assertEquals(full, MobManager.getVirtualMaxHP(body), 1e-9);
    }
    @Test void theCallerMarksACreatureBeforeAnybodySeesIt() {
        LivingEntity made = mobs.spawnReservedMob("mill_rat", field.at(0, 0), 3, mob -> {
            assertEquals("mill_rat", mobs.getCustomMobKey(mob));
            assertTrue(field.monsters().isEmpty());
            mobs.setSummoned(mob);
            mobs.setMobTier(mob, "ELITE");
        });
        assertTrue(mobs.isSummoned(made));
        assertEquals("ELITE", mobs.getMobTier(made));
        assertThrows(IllegalArgumentException.class, () -> mobs.spawnReservedMob("nobody", field.at(0, 0), 3, mob -> {}));
        assertNull(mobs.spawnCustomMobWithLevelExact("nobody", field.at(0, 0), 3));
        assertEquals(60, mobs.getMobLevel(field.spawn("mill_rat", 3, 3, 99).body));
    }

    @Test void theMapIsFullOfThingsOneCanStandIn() {
        assertEquals(field.at(.5, 64, .5), spot(0, 64, 0));
        field.set(0, 64, 0, Material.LIGHT);
        field.set(0, 65, 0, Material.LIGHT);
        assertNotNull(spot(0, 64, 0));
        field.set(1, 64, 0, Material.SHORT_GRASS);
        assertNotNull(spot(1, 64, 0));
        field.set(2, 64, 0, Material.WHITE_CARPET);
        assertEquals(64 + 1 / 16.0, spot(2, 64, 0).getY(), 1e-9);
        field.set(3, 64, 0, Material.STONE_SLAB);
        assertEquals(64.5, spot(3, 64, 0).getY(), 1e-9);
        assertNotNull(mobs.spawnCustomMobWithLevelExact("faceless_scout", field.at(2, 0), 3));
    }
    @Test void nobodyAppearsInWallsWaterOrThinAir() {
        assertNull(spot(0, 63, 0), "Inside the ground");
        assertNull(spot(0, 66, 0), "Nothing to stand on");
        field.set(1, 65, 0, Material.STONE);
        assertNull(spot(1, 64, 0), "No room for the head");
        field.set(2, 64, 0, Material.OAK_FENCE);
        assertNull(spot(2, 64, 0), "On a fence");
        for (Material wet : List.of(Material.WATER, Material.SEAGRASS, Material.BUBBLE_COLUMN, Material.LAVA)) {
            field.set(3, 64, 0, wet);
            assertNull(spot(3, 64, 0), wet.name());
        }
        field.set(4, 63, 0, Material.WATER);
        assertNull(spot(4, 64, 0), "On the water");
        assertNull(spot(0, -64, 0));
        assertNull(spot(0, 400, 0));
        field.unloaded.add("0 0");
        assertNull(spot(5, 64, 0));
        assertNull(mobs.findSafeSpawnLocationExact(null));
    }
    @Test void drownedMayStartInTheWaterAndOthersMayNot() {
        for (int y = 64; y < 67; y++) field.set(0, y, 0, Material.WATER);
        assertNotNull(mobs.spawnCustomMobWithLevelExact("bog_drowned", field.at(0, 0), 27));
        assertNull(mobs.spawnCustomMobWithLevelExact("bog_bones", field.at(0, 0), 27));
        field.set(1, 64, 0, Material.LAVA);
        assertNull(mobs.spawnCustomMobWithLevelExact("bog_drowned", field.at(1, 0), 27));
    }
    /** The creature grows only with its first tick, so the room is worked out from the scale in the file. */
    @Test void aGiantNeedsRoomForItsWholeBody() {
        field.set(0, 67, 0, Material.STONE);
        assertNotNull(mobs.spawnCustomMobWithLevelExact("boss_mill", field.at(0, 0), 7));
        assertNull(mobs.spawnCustomMobWithLevelExact("boss_nameless", field.at(0, 0), 60));
        field.blocks.clear();
        assertNotNull(mobs.spawnCustomMobWithLevelExact("boss_nameless", field.at(0, 0), 60));
        field.unloaded.add("1 0");
        assertNull(mobs.spawnCustomMobWithLevelExact("boss_nameless", field.at(15, 5), 60), "One foot in a chunk that is not loaded");
        assertNotNull(mobs.spawnCustomMobWithLevelExact("boss_mill", field.at(15, 5), 7));
    }
    @Test void townsAndProtectedRegionsStayFree() {
        when(field.zones.isSafeZone(any())).thenReturn(true);
        assertNull(spot(0, 64, 0));
        assertNull(mobs.spawnEventMob("meteor_parasite", field.at(0, 0), 10, mob -> {}));
        assertNotNull(mobs.findSafeSpawnLocationExactForTesting(field.at(0, 0)));
        assertNotNull(mobs.spawnTestEventMob("meteor_parasite", field.at(0, 0), 10, mob -> {}));
        when(field.protection.isInProtectedArea2D(any())).thenReturn(true);
        assertNull(mobs.findSafeSpawnLocationExactForTesting(field.at(0, 0)));
    }
    @Test void mistakesInTheFilesAreReportedAndTheRestWorks() {
        field.kinds = TestKinds.kinds(Map.of("good", "", "bad", "tier: huge"));
        mobs.reload();
        assertEquals(1, field.log.size());
        assertTrue(field.log.getFirst().contains("test.yml 的 bad：tier：沒有「huge」這種，可以寫的是 normal、elite、boss"), field.log.getFirst());
        assertEquals(List.of("good"), mobs.getMobKeys());
        assertEquals(1, mobs.getMobTypeCount());
    }
}
