package com.customrpg.equipment;

/** Where something is worn. The names are written into player data, so they never change. */
public enum EquipmentSlot {
    HELMET("頭盔"), CHESTPLATE("胸甲"), LEGGINGS("護腿"), BOOTS("靴子"),
    MAIN_HAND("主手"), OFF_HAND("副手"),
    SHOULDER("肩甲"), CLOAK("披風"),
    RING_1("戒指"), RING_2("第二枚戒指"), NECKLACE("項鍊"), BRACELET("手環"), CHARM("護符"), BELT("腰帶");

    private final String displayName;
    EquipmentSlot(String displayName) { this.displayName = displayName; }

    public String getDisplayName() { return displayName; }
    public boolean isArmor() { return ordinal() <= BOOTS.ordinal(); }
    public boolean isWeapon() { return this == MAIN_HAND || this == OFF_HAND; }
    /** The eight places vanilla does not have. */
    public boolean isAccessory() { return ordinal() >= SHOULDER.ordinal(); }
    public boolean isRing() { return this == RING_1 || this == RING_2; }
    /** Whether something made for that slot fits here. Rings go on either hand, everything else in one place only. */
    public boolean accepts(EquipmentSlot made) { return made == this || isRing() && made != null && made.isRing(); }
}
