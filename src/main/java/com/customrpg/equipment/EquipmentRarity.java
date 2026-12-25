package com.customrpg.equipment;

import net.kyori.adventure.text.format.TextColor;

/** Decides the colour and how often something can be enhanced. It makes nothing stronger by itself. */
public enum EquipmentRarity {
    COMMON("普通", 0xFFFFFF, 5), UNCOMMON("精良", 0x55FF55, 8), RARE("稀有", 0x5B8CFF, 12), EPIC("史詩", 0xC060E8, 15),
    LEGENDARY("傳說", 0xFFAA00, 18), MYTHIC("神話", 0xFF5555, 20), MASTERWORK("頂級手作", 0xFF77E9, 25);

    private final String displayName;
    private final int maxEnhanceLevel;
    public final TextColor color;
    EquipmentRarity(String displayName, int color, int maxEnhanceLevel) { this.displayName = displayName; this.color = TextColor.color(color); this.maxEnhanceLevel = maxEnhanceLevel; }
    public String getDisplayName() { return displayName; }
    public int getMaxEnhanceLevel() { return maxEnhanceLevel; }
    /** From 1 for common things. Enhancing costs that many times more. */
    public int getLevel() { return ordinal() + 1; }
}
