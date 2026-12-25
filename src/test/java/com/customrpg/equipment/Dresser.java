package com.customrpg.equipment;

import com.customrpg.CustomRPG;
import com.customrpg.items.ItemRefs;
import com.customrpg.managers.PlayerStatsManager;
import com.customrpg.players.PlayerStats;
import com.customrpg.testing.TestItems;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataContainer;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.logging.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The real files, the real service, and a player with a bag of 41 places who could put something on. */
public final class Dresser {
    public final CustomRPG plugin = mock(CustomRPG.class);
    public final Path home;
    public final PlayerStats stats = new PlayerStats();
    public final Player player = mock(Player.class);
    public final ItemStack[] bag = new ItemStack[41];
    public final List<String> told = new ArrayList<>(), warnings = new ArrayList<>(), dropped = new ArrayList<>();
    public final EquipmentManager equipment;
    private final List<ItemStack> written = new ArrayList<>();
    /** Bytes that are only a number: which of the written items it was. */
    final Wardrobe.Codec codec = new Wardrobe.Codec() {
        public byte[] write(ItemStack item) { written.add(item); return Integer.toString(written.size() - 1).getBytes(); }
        public ItemStack read(byte[] bytes) { return written.get(Integer.parseInt(new String(bytes))); }
    };

    public Dresser(Path home, int level) throws IOException {
        this.home = home;
        EquipmentItems.blank = material -> TestItems.of(material, 1);
        for (String file : List.of(EquipmentCatalog.SETS, EquipmentCatalog.ACCESSORIES)) {
            Files.createDirectories(home.resolve(file).getParent());
            Files.copy(Path.of("src/main/resources", file), home.resolve(file), StandardCopyOption.REPLACE_EXISTING);
        }
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            public void publish(LogRecord record) { if (record.getLevel().intValue() >= Level.WARNING.intValue()) warnings.add(record.getMessage()); }
            public void flush() {}
            public void close() {}
        });
        when(plugin.getLogger()).thenReturn(log);
        when(plugin.getDataFolder()).thenReturn(home.toFile());
        PlayerStatsManager manager = mock(PlayerStatsManager.class);
        when(plugin.getPlayerStatsManager()).thenReturn(manager);
        when(manager.getStats(any(Player.class))).thenReturn(stats);
        stats.setLevel(level);
        ItemRefs refs = spy(new ItemRefs(plugin));
        when(plugin.getItemRefs()).thenReturn(refs);
        PersistentDataContainer tags = TestItems.container();
        when(player.getPersistentDataContainer()).thenReturn(tags);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getName()).thenReturn("Yen");
        when(player.isOnline()).thenReturn(true);
        doAnswer(call -> told.add(plain(call.getArgument(0)))).when(player).sendMessage(any(Component.class));
        doAnswer(call -> told.add(plain(call.getArgument(0)))).when(player).sendActionBar(any(Component.class));
        PlayerInventory inventory = inventory();
        when(player.getInventory()).thenReturn(inventory);
        equipment = new EquipmentManager(plugin, codec);
        doAnswer(call -> {
            ItemStack item = call.getArgument(1);
            int free = inventory.firstEmpty();
            if (free < 0) dropped.add(String.valueOf(EquipmentItems.id(item))); else bag[free] = item;
            return null;
        }).when(refs).give(any(Player.class), any(ItemStack.class));
    }
    private PlayerInventory inventory() {
        PlayerInventory made = mock(PlayerInventory.class, withSettings().stubOnly());
        when(made.getItem(anyInt())).thenAnswer(call -> bag[call.<Integer>getArgument(0)]);
        doAnswer(call -> { bag[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(made).setItem(anyInt(), any());
        when(made.getContents()).thenAnswer(call -> bag.clone());
        when(made.getStorageContents()).thenAnswer(call -> Arrays.copyOf(bag, 36));
        doAnswer(call -> { ItemStack[] all = call.getArgument(0); System.arraycopy(all, 0, bag, 0, 36); return null; }).when(made).setStorageContents(any());
        when(made.firstEmpty()).thenAnswer(call -> { for (int i = 0; i < 36; i++) if (bag[i] == null) return i; return -1; });
        when(made.getBoots()).thenAnswer(call -> bag[36]); when(made.getLeggings()).thenAnswer(call -> bag[37]);
        when(made.getChestplate()).thenAnswer(call -> bag[38]); when(made.getHelmet()).thenAnswer(call -> bag[39]);
        doAnswer(call -> bag[36] = call.getArgument(0)).when(made).setBoots(any()); doAnswer(call -> bag[37] = call.getArgument(0)).when(made).setLeggings(any());
        doAnswer(call -> bag[38] = call.getArgument(0)).when(made).setChestplate(any()); doAnswer(call -> bag[39] = call.getArgument(0)).when(made).setHelmet(any());
        ItemStack air = TestItems.of(Material.AIR, 1);
        when(made.getItemInMainHand()).thenAnswer(call -> bag[0] == null ? air : bag[0]); when(made.getItemInOffHand()).thenAnswer(call -> bag[40] == null ? air : bag[40]);
        return made;
    }

    public static String plain(Component text) { return PlainTextComponentSerializer.plainText().serialize(text); }
    public static String lore(ItemStack item) { return String.join("\n", item.getItemMeta().lore().stream().map(Dresser::plain).toList()); }
    /** Puts a fresh piece into this place of the bag. */
    public ItemStack lay(int slot, String id) { return bag[slot] = equipment.item(id, stats.getLevel()); }
    /** Wears it, whatever else happens. */
    public void dress(String... ids) {
        for (String id : ids) {
            int free = player.getInventory().firstEmpty();
            lay(free, id);
            var result = equipment.equip(player, free);
            if (!result.done()) throw new AssertionError(id + ": " + plain(result.message()));
        }
    }
    public String worn(EquipmentSlot slot) { ItemStack item = equipment.worn(player, slot); return item == null ? null : EquipmentItems.id(item); }
    /** Every piece of equipment the player has anywhere, so that a test can see that none appeared or vanished. */
    public List<String> everything() {
        List<String> all = new ArrayList<>(dropped);
        for (ItemStack item : bag) if (EquipmentItems.id(item) != null) for (int i = 0; i < item.getAmount(); i++) all.add(EquipmentItems.id(item));
        for (EquipmentSlot slot : EquipmentSlot.values()) if (slot.isAccessory() && worn(slot) != null) all.add(worn(slot));
        Collections.sort(all);
        return all;
    }
}
