package com.customrpg.equipment;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

/**
 * The eight places vanilla does not have. What is worn there is kept in the player's own data, next to the inventory:
 * the server writes both in one go, so a crash can neither double an accessory nor swallow it.
 */
final class Wardrobe {
    /** How items become bytes. Tests have no server that could do it. */
    interface Codec {
        byte[] write(ItemStack item);
        ItemStack read(byte[] bytes);
        Codec SERVER = new Codec() {
            public byte[] write(ItemStack item) { return item.serializeAsBytes(); }
            public ItemStack read(byte[] bytes) { return ItemStack.deserializeBytes(bytes); }
        };
    }
    /** Set once the file of the time before has been taken over. */
    private static final NamespacedKey MOVED = new NamespacedKey("customrpg", "worn_moved");
    private final Player player;
    private final Codec codec;
    private final Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
    private final Set<EquipmentSlot> unreadable = EnumSet.noneOf(EquipmentSlot.class);

    Wardrobe(Player player, Codec codec) {
        this.player = player; this.codec = codec;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            byte[] bytes = slot.isAccessory() ? player.getPersistentDataContainer().get(key(slot), PersistentDataType.BYTE_ARRAY) : null;
            if (bytes == null) continue;
            try { items.put(slot, codec.read(bytes)); }
            catch (RuntimeException damaged) { unreadable.add(slot); }
        }
    }
    private static NamespacedKey key(EquipmentSlot slot) { return new NamespacedKey("customrpg", "worn_" + slot.name().toLowerCase(Locale.ROOT)); }

    Map<EquipmentSlot, ItemStack> items() { return Collections.unmodifiableMap(items); }
    ItemStack get(EquipmentSlot slot) { return items.get(slot); }
    /** A place whose content cannot be read stays as it is until somebody repairs it. */
    Set<EquipmentSlot> unreadable() { return unreadable; }
    void put(EquipmentSlot slot, ItemStack item) {
        if (!slot.isAccessory() || unreadable.contains(slot)) throw new IllegalArgumentException("這件不能放在 " + slot + "，或那一格的資料讀不出來");
        var tags = player.getPersistentDataContainer();
        if (item == null) { items.remove(slot); tags.remove(key(slot)); return; }
        tags.set(key(slot), PersistentDataType.BYTE_ARRAY, codec.write(item));
        items.put(slot, item);
    }

    // ---- the file of the time before

    /** The old file of a player, or null when there is none or it has been taken over already. */
    static Path oldFile(Player player, Path home) {
        Path file = home.resolve("data/equipment").resolve(player.getUniqueId() + ".yml");
        return player.getPersistentDataContainer().has(MOVED, PersistentDataType.BYTE) || !Files.exists(file) ? null : file;
    }
    /** Everything in it. Fails as a whole, so that nothing is lost by taking over a half. */
    static Map<EquipmentSlot, ItemStack> readOld(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file.toFile());
        Map<EquipmentSlot, ItemStack> found = new EnumMap<>(EquipmentSlot.class);
        ConfigurationSection stored = yaml.getConfigurationSection("stored");
        if (stored == null) { if (yaml.contains("stored")) throw new InvalidConfigurationException("stored 不是一個區段"); return found; }
        for (String key : stored.getKeys(false)) {
            EquipmentSlot slot = Arrays.stream(EquipmentSlot.values()).filter(s -> s.name().equalsIgnoreCase(key)).findFirst().orElse(null);
            ItemStack item = stored.getItemStack(key);
            if (slot == null || !slot.isAccessory() || item == null || item.getType() == Material.AIR) throw new InvalidConfigurationException("stored." + key + " 讀不懂");
            found.put(slot, item);
        }
        return found;
    }
    /** Call this after everything has its new place. The player is written first, and only then does the file step aside. */
    void tookOver(Path file) throws IOException {
        player.getPersistentDataContainer().set(MOVED, PersistentDataType.BYTE, (byte) 1);
        player.saveData();
        Path archive = Files.createDirectories(file.resolveSibling("moved"));
        Files.move(file, archive.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
    }
}
