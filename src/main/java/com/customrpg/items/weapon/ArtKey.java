package com.customrpg.items.weapon;

import com.customrpg.managers.WeaponManager.WeaponData;

/** How the skill of a weapon is released. Each category uses the click its ordinary attack leaves free. */
public enum ArtKey {
    /** Blades, poles and guns. Whoever carries a shield, food or a potion in the other hand has to sneak, or that would be used instead. */
    RIGHT("右鍵"),
    /** Staffs shoot with the plain click. */
    SNEAK_RIGHT("蹲下＋右鍵"),
    /** Bows are drawn with the right one. */
    LEFT("左鍵");

    public final String text;
    ArtKey(String text) { this.text = text; }

    public static ArtKey of(WeaponData weapon) {
        return switch (weapon.getCategory()) { case STAFF -> SNEAK_RIGHT; case BOW -> LEFT; default -> RIGHT; };
    }
}
