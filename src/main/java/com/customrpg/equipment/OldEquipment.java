package com.customrpg.equipment;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Equipment from the time before the crown broke carries an id nobody knows any more. Its text still says where it was
 * worn and which level it needed, and that decides what it becomes: the nearest thing for the same place that is not
 * better than it was. What has to be won from a king is never given away like this.
 */
final class OldEquipment {
    record Trace(EquipmentSlot slot, int level) {
        /** What it is worth when nothing can take its place. */
        int emeralds() { return 5 + level; }
    }
    private static final Map<String, EquipmentSlot> WORDS = Map.ofEntries(Map.entry("頭盔", EquipmentSlot.HELMET), Map.entry("胸甲", EquipmentSlot.CHESTPLATE), Map.entry("腿甲", EquipmentSlot.LEGGINGS),
            Map.entry("靴子", EquipmentSlot.BOOTS), Map.entry("肩甲", EquipmentSlot.SHOULDER), Map.entry("披風", EquipmentSlot.CLOAK), Map.entry("戒指1", EquipmentSlot.RING_1), Map.entry("戒指2", EquipmentSlot.RING_1),
            Map.entry("項鍊", EquipmentSlot.NECKLACE), Map.entry("手環", EquipmentSlot.BRACELET), Map.entry("護符", EquipmentSlot.CHARM), Map.entry("腰帶", EquipmentSlot.BELT));
    private static final Pattern KIND = Pattern.compile("^(\\S+) \\| (普通|精良|稀有|史詩|傳說|神話|頂級手作)$"), NEEDED = Pattern.compile("需求等級: (\\d+)");
    private OldEquipment() {}

    /** Null for anything that was never equipment of this plugin. The place may be unknown. */
    static Trace read(ItemStack item) {
        if (item == null || !item.hasItemMeta() || EquipmentItems.current(item)) return null;
        var meta = item.getItemMeta();
        boolean claimed = EquipmentItems.id(item) != null;
        EquipmentSlot slot = null;
        int level = 1;
        if (meta.lore() != null) for (var line : meta.lore()) {
            String text = PlainTextComponentSerializer.plainText().serialize(line);
            Matcher match = KIND.matcher(text);
            if (match.matches()) slot = WORDS.get(match.group(1));
            match = NEEDED.matcher(text);
            if (match.find()) level = Integer.parseInt(match.group(1));
        }
        if (!claimed && slot == null) return null;
        Integer needed = meta.getPersistentDataContainer().get(EquipmentData.PDC_REQUIRED_LEVEL, PersistentDataType.INTEGER);
        if (needed != null) level = needed;
        if (slot == null) slot = armor(item.getType().name());
        return new Trace(slot, Math.clamp(level, 1, 60));
    }
    static EquipmentSlot armor(String material) {
        for (EquipmentSlot slot : EquipmentSlot.values()) if (slot.isArmor() && material.endsWith("_" + slot.name())) return slot;
        return null;
    }
    /** @param taken what its owner already wears; nobody wears the same accessory twice */
    static EquipmentData closest(Trace old, Collection<EquipmentData> all, Set<String> taken) {
        return all.stream().filter(data -> old.slot != null && data.getSlot().accepts(old.slot) && data.getRarity().compareTo(EquipmentRarity.RARE) <= 0
                        && data.getRequiredLevel() <= old.level && !taken.contains(data.getId()))
                .min(Comparator.comparingInt((EquipmentData data) -> old.level - data.getRequiredLevel()).thenComparing(EquipmentData::getId)).orElse(null);
    }
}
