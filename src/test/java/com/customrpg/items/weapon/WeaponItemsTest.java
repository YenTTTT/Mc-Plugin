package com.customrpg.items.weapon;

import com.customrpg.CustomRPG;
import com.customrpg.managers.*;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.players.PlayerStats;
import com.customrpg.testing.TestItems;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.*;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WeaponItemsTest {
    private static final NamespacedKey ID = new NamespacedKey("customrpg", "custom_weapon_key"), MADE = new NamespacedKey("customrpg", "weapon_make");
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final Player player = mock(Player.class);
    private final PlayerStats stats = new PlayerStats();
    private final PlayerInventory bag = mock(PlayerInventory.class);
    private WeaponManager weapons;

    @BeforeEach void setUp() {
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        weapons = Armoury.open(plugin);
        var manager = mock(PlayerStatsManager.class); when(plugin.getPlayerStatsManager()).thenReturn(manager); when(manager.getStats(player)).thenReturn(stats);
        when(player.getInventory()).thenReturn(bag);
    }
    private static ItemStack item(String id, boolean made) {
        ItemStack item = TestItems.of(Material.IRON_SWORD, 1);
        var meta = item.getItemMeta(); var data = meta.getPersistentDataContainer();
        if (id != null) data.set(ID, PersistentDataType.STRING, id);
        if (made) data.set(MADE, PersistentDataType.INTEGER, 3);
        item.setItemMeta(meta);
        return item;
    }
    private static String lore(ItemStack item) { return String.join("\n", item.getItemMeta().lore().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList()); }

    @Test void onlyTheIdMakesAWeapon() {
        assertEquals("bell_hammer", weapons.getWeaponKey(item("bell_hammer", true)));
        ItemStack named = item(null, false); named.getItemMeta().displayName(WeaponText.name(weapons.getWeaponData("bell_hammer")));
        assertNull(weapons.getWeaponKey(named)); assertNull(weapons.getWeaponKey(item("nobody_knows_it", true))); assertNull(weapons.getWeaponKey(null));
    }
    @Test void theTextFollowsItsHolderAndNothingIsWrittenTwice() {
        ItemStack hammer = item("bell_hammer", true);
        assertTrue(weapons.refreshRequiredLevelLore(hammer, 25)); assertTrue(lore(hammer).contains("要到 26 級")); assertFalse(weapons.refreshRequiredLevelLore(hammer, 25));
        assertTrue(weapons.refreshRequiredLevelLore(hammer, 26)); assertFalse(lore(hammer).contains("要到 26 級"));
        assertFalse(weapons.refreshRequiredLevelLore(hammer, -1), "a template belongs to nobody");
    }
    @Test void whatIsNotSwungSaysHowToShootAndGrowsWithAnAttributeOfTheSheet() {
        for (var shot : java.util.Map.of("star_staff", "右鍵射出光彈", "star_bow", "身上要有箭", "star_musket", "左鍵開槍").entrySet()) {
            assertTrue(told(shot.getKey()).contains(shot.getValue()), told(shot.getKey()));
            assertFalse(told("star_sword").contains(shot.getValue()), told("star_sword"));
        }
        assertTrue(told("star_staff").contains("隨" + com.customrpg.players.Stat.MAGIC.label + "成長"), told("star_staff"));
        assertEquals(com.customrpg.players.Stat.MAGIC.label, com.customrpg.equipment.EquipmentAttribute.INTELLIGENCE.getDisplayName());
    }
    private String told(String id) { return String.join("\n", WeaponText.lore(weapons.getWeaponData(id), 1).stream().map(PlainTextComponentSerializer.plainText()::serialize).toList()); }
    @Test void aWeaponOfTheOldDaysIsExchangedWithANoteButABrokenFileNeverTakesANewOne() {
        ItemStack old = item("flame_sword_of_2019", false), broken = item("weapon_of_a_broken_file", true), vanilla = item(null, false), fresh = item("hollow_sword", true);
        when(bag.getContents()).thenReturn(new ItemStack[]{old, broken, null, vanilla});
        doReturn(fresh).when(weapons).createWeapon(anyString(), anyInt());
        weapons.refreshRequiredLevelLore(player, 10);
        verify(bag).setItem(0, fresh); verify(bag, never()).setItem(eq(1), any()); verify(bag, never()).setItem(eq(3), any());
        verify(player).sendMessage(any(net.kyori.adventure.text.Component.class));
    }
    /** Only the forge is left when all files are broken, and what it makes is not what somebody had. */
    @Test void aWeaponOfTheOldDaysWaitsUntilThereAreWeaponsAgain(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        for (String file : WeaponCatalog.BUNDLED) {
            java.nio.file.Files.createDirectories(folder.resolve("config/weapons"));
            java.nio.file.Files.writeString(folder.resolve("config/weapons/" + file + ".yml"), "oops: [");
        }
        when(plugin.getDataFolder()).thenReturn(folder.toFile()); when(plugin.getLogger()).thenReturn(mock(Logger.class));
        var empty = spy(new WeaponManager(plugin));
        empty.registerSupplemental(new WeaponData("dawn_t1_sword", "試", Material.IRON_SWORD, 1, "none", java.util.List.of(), 0, false, java.util.Map.of(), 1, null, WeaponManager.WeaponCategory.SWORD));
        ItemStack old = item("flame_sword_of_2019", false); when(bag.getContents()).thenReturn(new ItemStack[]{old});
        empty.refreshRequiredLevelLore(player, 10);
        verify(empty, never()).createWeapon(anyString(), anyInt()); verify(bag, never()).setItem(anyInt(), any());
    }
    /** Staffs were sticks and blaze rods, which stack. Only one of them used to wake up again. */
    @Test void aStackOfOldStaffsComesBackInFull() {
        ItemStack old = item("ember_stick_of_2019", false), fresh = item("hollow_sword", true);
        old.setAmount(3);
        var refs = mock(com.customrpg.items.ItemRefs.class);
        when(plugin.getItemRefs()).thenReturn(refs);
        when(bag.getContents()).thenReturn(new ItemStack[]{old});
        doReturn(fresh).when(weapons).createWeapon(anyString(), anyInt());
        weapons.refreshRequiredLevelLore(player, 10);
        verify(bag).setItem(0, fresh);
        verify(refs, times(2)).give(eq(player), any(ItemStack.class));
    }
    @Test void aWeaponTooHeavyForItsHolderDoesNothingForThem() {
        ItemStack sword = item("truce_sword", true); when(bag.getItemInMainHand()).thenReturn(sword); stats.setLevel(51); assertNull(weapons.held(player)); stats.setLevel(52); assertEquals("truce_sword", weapons.held(player).getKey());
    }
    @Test void gearOfTheForgeMayCarryAnEffect() {
        WeaponData plain = new WeaponData("ember_t4_sword", "試", Material.IRON_SWORD, 1, "none", java.util.List.of("&7工藝"), 0, false, java.util.Map.of(), 28, null, WeaponManager.WeaponCategory.SWORD);
        weapons.registerSupplemental(plain.with(new WeaponTheme(1, 2, "magma_block"), WeaponEffect.of(EffectKind.BURN, java.util.Map.of("power", .2, "seconds", 2.0))));
        ItemStack sword = item("ember_t4_sword", true); weapons.refreshRequiredLevelLore(sword, 30);
        assertTrue(lore(sword).contains("2 秒內再燒掉 20% 傷害")); assertTrue(lore(sword).contains("工藝")); assertFalse(lore(sword).contains("&7"));
    }
}
