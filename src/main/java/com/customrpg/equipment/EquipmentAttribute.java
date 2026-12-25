package com.customrpg.equipment;

import com.customrpg.players.Stat;

/** What equipment adds to its wearer. */
public enum EquipmentAttribute {
    STRENGTH("力量"), AGILITY("敏捷"), INTELLIGENCE("魔法"), SPIRIT("精神"),
    /** Goes to whichever of the four above its wearer has put the most points into. */
    PRIMARY("專長"),
    VITALITY("體力"), DEFENSE("防禦"),
    /** From the vanilla enchantment; its small bonus does not count as an attribute. */
    PHYSICAL_RESISTANCE("附魔防護");

    private final String displayName;
    EquipmentAttribute(String displayName) { this.displayName = displayName; }
    public String getDisplayName() { return displayName; }
    public static EquipmentAttribute of(Stat stat) {
        return switch (stat) {
            case STRENGTH -> STRENGTH; case MAGIC -> INTELLIGENCE; case AGILITY -> AGILITY;
            case VITALITY -> VITALITY; case DEFENSE -> DEFENSE; case SPIRIT -> SPIRIT;
        };
    }
    public boolean isBasicAttribute() { return this != PHYSICAL_RESISTANCE; }
}
