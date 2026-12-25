package com.customrpg.vfx;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.banner.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

import java.util.*;

import static org.bukkit.Material.*;

/**
 * Vanilla bodies in vanilla clothes, by name: "zombie", "skeleton:bow". A demonstration shows them through {@link VfxRuntime.Look#actor},
 * a fight dresses its real creatures with the same names, so both look alike.
 */
public enum Costume {
    ZOMBIE("zombie", null, null, null, null),
    ZOMBIE_IRON("zombie:iron", IRON_HELMET, IRON_CHESTPLATE, null, null),
    ZOMBIE_SOLDIER("zombie:soldier", IRON_HELMET, IRON_CHESTPLATE, IRON_SWORD, SHIELD),
    /** Carries the colours on his head, as the captain of a raid does. */
    ZOMBIE_CAPTAIN("zombie:captain", CYAN_BANNER, NETHERITE_CHESTPLATE, NETHERITE_AXE, null),
    SKELETON("skeleton", null, null, STONE_SWORD, null),
    SKELETON_BOW("skeleton:bow", null, null, BOW, null),
    SKELETON_IRON("skeleton:iron", IRON_HELMET, null, IRON_SWORD, null),
    SKELETON_IRON_BOW("skeleton:iron_bow", IRON_HELMET, null, BOW, null),
    SKELETON_ARCHER("skeleton:archer", CHAINMAIL_HELMET, null, BOW, null),
    SKELETON_MACE("skeleton:mace", null, null, MACE, null),
    SKELETON_MACE_1("skeleton:mace1", IRON_HELMET, null, MACE, null),
    SKELETON_MACE_2("skeleton:mace2", IRON_HELMET, IRON_CHESTPLATE, MACE, null),
    SKELETON_MACE_3("skeleton:mace3", IRON_HELMET, IRON_CHESTPLATE, MACE, SHIELD),
    SKELETON_MACE_4("skeleton:mace4", NETHERITE_HELMET, NETHERITE_CHESTPLATE, MACE, SHIELD);

    public final String id;
    public final Material head, chest, hand, off;
    Costume(String id, Material head, Material chest, Material hand, Material off) { this.id = id; this.head = head; this.chest = chest; this.hand = hand; this.off = off; }

    private static final Map<String, Costume> NAMES = new HashMap<>();
    static { for (Costume costume : values()) NAMES.put(costume.id, costume); }
    /** Null when there is no such body. */
    public static Costume of(String id) { return NAMES.get(id); }
    public boolean zombie() { return id.startsWith("zombie"); }
    public Class<? extends Mob> body() { return zombie() ? Zombie.class : Skeleton.class; }

    /** Clothes and nothing of what these creatures do by themselves: they stay grown, dry, unburnt and call nobody. */
    public void dress(Mob body) {
        if (body instanceof Zombie zombie) {
            zombie.setAdult(); zombie.setShouldBurnInDay(false); zombie.setCanBreakDoors(false);
            var calls = zombie.getAttribute(Attribute.SPAWN_REINFORCEMENTS);
            if (calls != null) calls.setBaseValue(0);
            // As fast and as thin-skinned as a skeleton.
            var speed = zombie.getAttribute(Attribute.MOVEMENT_SPEED); if (speed != null) speed.setBaseValue(.25);
            var skin = zombie.getAttribute(Attribute.ARMOR); if (skin != null) skin.setBaseValue(0);
        }
        if (body instanceof AbstractSkeleton skeleton) skeleton.setShouldBurnInDay(false);
        body.setCanPickupItems(false);
        wear(body);
    }
    public void wear(Mob body) {
        var worn = body.getEquipment();
        if (worn == null) return;
        worn.clear();
        if (head != null) worn.setHelmet(head == CYAN_BANNER ? colours() : new ItemStack(head));
        if (chest != null) worn.setChestplate(new ItemStack(chest));
        if (chest == NETHERITE_CHESTPLATE) { worn.setLeggings(new ItemStack(NETHERITE_LEGGINGS)); worn.setBoots(new ItemStack(NETHERITE_BOOTS)); }
        if (hand != null) worn.setItemInMainHand(new ItemStack(hand));
        if (off != null) worn.setItemInOffHand(new ItemStack(off));
    }
    private static ItemStack colours() {
        ItemStack banner = new ItemStack(CYAN_BANNER);
        if (banner.getItemMeta() instanceof BannerMeta cloth) { cloth.addPattern(new Pattern(DyeColor.WHITE, PatternType.SKULL)); banner.setItemMeta(cloth); }
        return banner;
    }
}
