package com.customrpg.equipment;

import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.players.Stat;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.configuration.serialization.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EquipmentManagerTest {
    @TempDir Path home;
    Dresser d;
    @BeforeEach void start() throws Exception { d = new Dresser(home, 60); }
    @AfterEach void end() { EquipmentItems.blank = ItemStack::new; }

    private String accessory(EquipmentSlot slot, int skip) {
        return d.equipment.getEquipmentTemplates().values().stream().filter(data -> data.getPassive() != null && slot.accepts(data.getSlot())).skip(skip).findFirst().orElseThrow().getId();
    }
    private List<String> set(String id) { return d.equipment.sets().get(id).members(); }

    @Test void everythingGoesOnlyWhereItBelongs() {
        for (EquipmentData data : List.copyOf(d.equipment.getEquipmentTemplates().values())) {
            ItemStack item = d.equipment.item(data.getId(), 60);
            for (EquipmentSlot slot : EquipmentSlot.values()) assertEquals(slot == data.getSlot() || slot.isRing() && data.getSlot().isRing(), d.equipment.toEquipmentData(item, slot) != null, data.getId() + " " + slot);
        }
        d.bag[3] = TestItems.of(Material.EMERALD, 5);
        assertFalse(d.equipment.equip(d.player, 3).done());
        assertEquals(5, d.bag[3].getAmount());
    }
    @Test void swappingNeverLosesAnythingEvenWithAFullBag() {
        String first = accessory(EquipmentSlot.BELT, 0), second = accessory(EquipmentSlot.BELT, 1);
        d.dress(first);
        for (int i = 0; i < 36; i++) d.bag[i] = TestItems.of(Material.STONE, 64);
        d.lay(7, second);
        var before = d.everything();
        assertTrue(d.equipment.equip(d.player, 7).done());
        assertEquals(second, d.worn(EquipmentSlot.BELT));
        assertEquals(first, EquipmentItems.id(d.bag[7]));
        assertEquals(before, d.everything());
        d.bag[7] = TestItems.of(Material.STONE, 64);
        assertFalse(d.equipment.unequip(d.player, EquipmentSlot.BELT).done());
        assertEquals(second, d.worn(EquipmentSlot.BELT));
    }
    @Test void onlyOneOfAStackIsPutOn() {
        String id = accessory(EquipmentSlot.CHARM, 0);
        d.lay(4, id).setAmount(3);
        var before = d.everything();
        assertTrue(d.equipment.equip(d.player, 4).done());
        assertEquals(2, d.bag[4].getAmount());
        assertEquals(1, d.equipment.worn(d.player, EquipmentSlot.CHARM).getAmount());
        assertEquals(before, d.everything());
    }
    @Test void twoRingsButNeverTheSameOne() {
        String a = accessory(EquipmentSlot.RING_1, 0), b = accessory(EquipmentSlot.RING_1, 1), c = accessory(EquipmentSlot.RING_1, 2);
        d.dress(a, b);
        assertEquals(a, d.worn(EquipmentSlot.RING_1)); assertEquals(b, d.worn(EquipmentSlot.RING_2));
        d.dress(b);
        assertEquals(b, d.worn(EquipmentSlot.RING_2));
        d.dress(c);
        assertEquals(c, d.worn(EquipmentSlot.RING_1));
        assertEquals(4, d.everything().size());
    }
    @Test void theSecondRingCountsHalf() {
        String a = accessory(EquipmentSlot.RING_1, 0), b = accessory(EquipmentSlot.RING_1, 1);
        double whole = d.equipment.createEquipment(b).getAllAttributes().values().stream().mapToDouble(Double::doubleValue).sum();
        d.dress(a);
        double before = d.equipment.totals(d.player).sum();
        d.dress(b);
        assertEquals(before + whole / 2, d.equipment.totals(d.player).sum(), 1e-9);
    }
    @Test void thePointsGoToWhatThePlayerIsGoodAtAndStopAtTheLimit() {
        d.stats.setMagic(100);
        d.dress(set("nameless").toArray(String[]::new));
        assertTrue(d.stats.getEquipmentMagic() > 0);
        assertEquals(0, d.stats.getEquipmentStrength());
        int all = d.stats.getEquipmentMagic() + d.stats.getEquipmentVitality() + d.stats.getEquipmentDefense();
        assertTrue(all <= d.equipment.totals(d.player).cap());
    }
    @Test void aPieceAboveOnesLevelIsWornButCountsForNothing() throws Exception {
        String helmet = set("nameless").getFirst();
        d.stats.setLevel(10);
        d.lay(5, helmet);
        assertFalse(d.equipment.equip(d.player, 5).done());
        d.bag[39] = d.bag[5]; d.bag[5] = null;
        d.equipment.changed(d.player);
        assertEquals(0, d.equipment.totals(d.player).sum());
        assertEquals(Map.of(), d.equipment.setCounts(d.player));
        assertTrue(Dresser.lore(d.bag[39]).contains("穿著才有用"));
    }
    @Test void aSetWorksFromTwoAndFourPiecesAndTheTextSaysSo() {
        var pieces = set("mill");
        d.dress(pieces.get(0));
        assertTrue(d.equipment.activeEffects(d.player).isEmpty());
        d.dress(pieces.get(1));
        assertEquals(Set.of("mill.2"), d.equipment.activeEffects(d.player).keySet());
        assertTrue(Dresser.lore(d.bag[39]).contains("2/4 件"), Dresser.lore(d.bag[39]));
        d.dress(pieces.get(2), pieces.get(3));
        assertEquals(Set.of("mill.2", "mill.4"), d.equipment.activeEffects(d.player).keySet());
        assertTrue(Dresser.lore(d.bag[36]).contains("4/4 件"));
        d.equipment.unequip(d.player, EquipmentSlot.BOOTS);
        assertTrue(Dresser.lore(d.bag[39]).contains("3/4 件"));
    }
    @Test void plainArmourStillCounts() {
        d.bag[38] = TestItems.of(Material.IRON_CHESTPLATE, 1);
        assertTrue(d.equipment.totals(d.player).sum() > 0);
        assertFalse(d.equipment.enhance(d.player, EquipmentSlot.CHESTPLATE).done());
    }
    @Test void whatIsWornSurvivesLeavingAndComingBack() {
        String id = accessory(EquipmentSlot.CLOAK, 0);
        d.dress(id);
        d.equipment.unloadPlayerEquipment(d.player);
        d.equipment.loadPlayerEquipment(d.player);
        assertEquals(id, d.worn(EquipmentSlot.CLOAK));
    }
    @Test void unreadableDataStaysUntouchedAndThePlaceIsClosed() {
        var key = new org.bukkit.NamespacedKey("customrpg", "worn_charm");
        d.player.getPersistentDataContainer().set(key, PersistentDataType.BYTE_ARRAY, "broken".getBytes());
        d.equipment.loadPlayerEquipment(d.player);
        assertEquals(1, d.warnings.size());
        d.lay(2, accessory(EquipmentSlot.CHARM, 0));
        assertFalse(d.equipment.equip(d.player, 2).done());
        assertNotNull(d.bag[2]);
        assertEquals("broken", new String(d.player.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY)));
    }
    @Test void enhancingTakesExactlyThePriceAndAlwaysWorks() {
        d.dress(set("mill").getFirst());
        d.bag[0] = TestItems.of(Material.EMERALD, 64);
        var data = d.equipment.toEquipmentData(d.bag[39], EquipmentSlot.HELMET);
        var price = d.equipment.price(data);
        double before = d.equipment.totals(d.player).sum();
        assertTrue(d.equipment.enhance(d.player, EquipmentSlot.HELMET).done());
        assertEquals(64 - price.emeralds(), d.bag[0].getAmount());
        assertEquals(1, EquipmentItems.enhancement(d.bag[39]));
        assertTrue(d.equipment.totals(d.player).sum() > before);
        while (d.equipment.enhance(d.player, EquipmentSlot.HELMET).done()) d.bag[0] = TestItems.of(Material.EMERALD, 64);
        assertEquals(data.getRarity().getMaxEnhanceLevel(), EquipmentItems.enhancement(d.bag[39]));
        d.dress(accessory(EquipmentSlot.BELT, 0));
        assertTrue(d.equipment.enhance(d.player, EquipmentSlot.BELT).done(), "a belt adds something too");
        int purse = d.bag[0].getAmount();
        assertFalse(d.equipment.enhance(d.player, EquipmentSlot.CLOAK).done(), "nothing is worn there");
        assertEquals(purse, d.bag[0].getAmount());
    }
    private WeaponData held;
    /** What the player has in hand from now on, and whether anybody looks at it. */
    private void hold(WeaponData weapon) {
        if (d.plugin.getWeaponManager() == null) {
            var weapons = mock(WeaponManager.class); when(d.plugin.getWeaponManager()).thenReturn(weapons);
            when(weapons.held(d.player)).thenAnswer(call -> held != null && held.getMinLevel() <= d.stats.getLevel() ? held : null); when(weapons.category(any())).thenAnswer(call -> held == null ? WeaponCategory.UNKNOWN : held.getCategory());
        }
        held = weapon; d.equipment.lookAtHand(d.player);
    }
    private static WeaponData weapon(String id, WeaponCategory category, int level, Stat... gives) {
        return new WeaponData(id, id, Material.BLAZE_ROD, 0, "none", List.of(), 0, false, new HashMap<>(), level, WeaponRarity.COMMON, category).giving(List.of(gives));
    }
    @Test void theWeaponInHandGivesItsAttributesAsLongAsItIsHeld() {
        WeaponData staff = weapon("lamp", WeaponCategory.STAFF, 1, Stat.MAGIC, Stat.SPIRIT), door = weapon("door", WeaponCategory.TWO_HAND_SWORD, 20, Stat.STRENGTH, Stat.DEFENSE);
        d.stats.setLevel(10); hold(staff);
        assertEquals(3, d.stats.getEquipmentMagic()); assertEquals(2, d.stats.getEquipmentSpirit()); assertEquals(Map.of(Stat.MAGIC, 3, Stat.SPIRIT, 2), d.equipment.totals(d.player).weapon());
        hold(door); assertEquals(0, d.stats.getEquipmentMagic() + d.stats.getEquipmentSpirit() + d.stats.getEquipmentStrength() + d.stats.getEquipmentDefense(), "too heavy for level 10");
        d.stats.setLevel(20); d.equipment.changed(d.player); assertEquals(8, d.stats.getEquipmentStrength()); assertEquals(4, d.stats.getEquipmentDefense());
        hold(null); assertEquals(0, d.stats.getEquipmentStrength() + d.stats.getEquipmentDefense());
    }
    @Test void nothingIsCountedAgainWhileTheSameWeaponIsHeld() {
        WeaponData staff = weapon("lamp", WeaponCategory.STAFF, 1, Stat.MAGIC, Stat.SPIRIT); hold(staff); var manager = d.plugin.getPlayerStatsManager(); clearInvocations(manager);
        for (int i = 0; i < 20; i++) d.equipment.lookAtHand(d.player);
        verify(manager, never()).updateMaxHealth(any()); hold(null); verify(manager).updateMaxHealth(d.player);
    }
    @Test void whoHasSpentNothingGetsWhatTheWeaponFeedsOn() {
        d.dress(set("star").toArray(String[]::new)); hold(weapon("lamp", WeaponCategory.STAFF, 1, Stat.MAGIC));
        assertEquals(EquipmentAttribute.INTELLIGENCE, d.equipment.primary(d.player)); assertTrue(d.stats.getEquipmentMagic() > 3); assertEquals(0, d.stats.getEquipmentStrength());
        d.stats.setAgility(1); assertEquals(EquipmentAttribute.AGILITY, d.equipment.primary(d.player), "points spent say more than the weapon"); d.stats.setMagic(1); assertEquals(EquipmentAttribute.INTELLIGENCE, d.equipment.primary(d.player));
        d.stats.setAgility(0); d.stats.setMagic(0); hold(null); assertEquals(EquipmentAttribute.STRENGTH, d.equipment.primary(d.player));
    }
    @Test void thePromisedGainIsWhatHappens() {
        d.stats.setLevel(30);
        d.dress(set("mill").toArray(String[]::new));
        for (int i = 0; i < 12; i++) {
            d.bag[0] = TestItems.of(Material.EMERALD, 64);
            int gain = d.equipment.gain(d.player, EquipmentSlot.CHESTPLATE), before = points();
            if (!d.equipment.enhance(d.player, EquipmentSlot.CHESTPLATE).done()) break;
            assertEquals(before + gain, points());
        }
    }
    private int points() { return d.stats.getEquipmentStrength() + d.stats.getEquipmentVitality() + d.stats.getEquipmentDefense(); }

    // ---- the world before

    /** Stands in for what the server reads from a saved item. */
    public static final class Saved implements ConfigurationSerializable {
        static final Map<String, ItemStack> ITEMS = new HashMap<>();
        public static ItemStack deserialize(Map<String, Object> values) { return ITEMS.get((String) values.get("item")); }
        @Override public Map<String, Object> serialize() { return Map.of(); }
    }
    private static ItemStack old(String id, Material material, String kind, int level) {
        ItemStack item = TestItems.of(material, 1);
        var meta = item.getItemMeta();
        if (id != null) meta.getPersistentDataContainer().set(EquipmentData.PDC_EQUIPMENT_ID, PersistentDataType.STRING, id);
        meta.lore(List.of(net.kyori.adventure.text.Component.text(kind + " | 稀有"), net.kyori.adventure.text.Component.text("需求等級: " + level)));
        item.setItemMeta(meta);
        return item;
    }
    private Path file(Map<String, ItemStack> worn) throws Exception {
        ConfigurationSerialization.registerClass(Saved.class, "org.bukkit.inventory.ItemStack");
        StringBuilder text = new StringBuilder("stored:\n");
        worn.forEach((slot, item) -> { Saved.ITEMS.put(slot, item); text.append("  ").append(slot).append(":\n    ==: org.bukkit.inventory.ItemStack\n    item: ").append(slot).append('\n'); });
        Path file = Files.createDirectories(home.resolve("data/equipment")).resolve(d.player.getUniqueId() + ".yml");
        Files.writeString(file, text);
        return file;
    }
    @Test void anOldFileIsTakenOverOnceAndNothingIsLost() throws Exception {
        ItemStack enhanced = old("ancient_ring", Material.GOLD_NUGGET, "戒指1", 40);
        enhanced.getItemMeta().getPersistentDataContainer().set(EquipmentData.PDC_ENHANCE_LEVEL, PersistentDataType.INTEGER, 3);
        Map<String, ItemStack> worn = new LinkedHashMap<>();
        worn.put("RING_1", enhanced);
        worn.put("RING_2", old("ancient_ring", Material.GOLD_NUGGET, "戒指2", 40));
        worn.put("BELT", TestItems.of(Material.DIAMOND, 12));
        worn.put("CHARM", old("early_charm", Material.BONE, "護符", 1));
        Path file = file(worn);
        d.equipment.loadPlayerEquipment(d.player);
        assertNotNull(d.worn(EquipmentSlot.RING_1)); assertNotNull(d.worn(EquipmentSlot.RING_2));
        assertNotEquals(d.worn(EquipmentSlot.RING_1), d.worn(EquipmentSlot.RING_2));
        assertEquals(3, EquipmentItems.enhancement(d.equipment.worn(d.player, EquipmentSlot.RING_1)));
        assertTrue(Arrays.stream(d.bag).anyMatch(item -> item != null && item.getType() == Material.DIAMOND && item.getAmount() == 12));
        assertTrue(d.worn(EquipmentSlot.CHARM) != null || Arrays.stream(d.bag).anyMatch(item -> item != null && item.getType() == Material.EMERALD));
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(file.resolveSibling("moved").resolve(file.getFileName())));
        verify(d.player).saveData();
        assertTrue(d.told.stream().anyMatch(text -> text.contains("醒來說自己叫")));
        assertEquals(List.of(), d.warnings);
        // An old file that comes back, from a backup for instance, gives nothing a second time.
        var all = d.everything();
        file(worn);
        d.equipment.loadPlayerEquipment(d.player);
        assertEquals(all, d.everything());
    }
    @Test void aBrokenOldFileIsLeftForTheNextTime() throws Exception {
        Path file = file(Map.of());
        Files.writeString(file, "stored: [this is: {not");
        d.equipment.loadPlayerEquipment(d.player);
        assertTrue(Files.exists(file));
        assertEquals(1, d.warnings.size());
        file(Map.of("BELT", TestItems.of(Material.DIAMOND, 2)));
        d.equipment.loadPlayerEquipment(d.player);
        assertFalse(Files.exists(file));
    }
    @Test void oldPiecesInTheBagBecomeSomethingOfThisWorldAndNeverSomethingBetter() {
        d.bag[1] = old("warrior_chest", Material.IRON_CHESTPLATE, "胸甲", 30);
        d.bag[2] = old("odd_thing", Material.STICK, "不知道", 8);
        d.bag[3] = TestItems.of(Material.IRON_CHESTPLATE, 1);
        d.equipment.changed(d.player);
        var now = d.equipment.createEquipment(EquipmentItems.id(d.bag[1]));
        assertEquals(EquipmentSlot.CHESTPLATE, now.getSlot());
        assertTrue(now.getRequiredLevel() <= 30 && now.getRarity().compareTo(EquipmentRarity.RARE) <= 0);
        assertEquals(Material.EMERALD, d.bag[2].getType());
        assertNull(EquipmentItems.id(d.bag[3]));
    }
    @Test void aBrokenFileCostsNobodyAnything() throws Exception {
        Files.writeString(home.resolve(EquipmentCatalog.ACCESSORIES), "nothing: [");
        d.equipment.reload();
        d.bag[2] = old("ancient_ring", Material.GOLD_NUGGET, "戒指1", 40);
        d.equipment.changed(d.player);
        assertEquals("ancient_ring", EquipmentItems.id(d.bag[2]));
    }
}
