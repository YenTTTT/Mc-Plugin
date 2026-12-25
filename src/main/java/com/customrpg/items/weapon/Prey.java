package com.customrpg.items.weapon;

import org.bukkit.entity.EntityType;

import java.util.List;
import java.util.Set;

/** The families of monsters a weapon can be made against. */
public enum Prey {
    PLANTS("植物", List.of("rot", "bark", "spore", "ring_", "tree", "straw"), Set.of("CREAKING")),
    UNDEAD("死過一次的東西", List.of("bog_", "tomb_", "ghost", "crypt", "blood_moon"),
            Set.of("ZOMBIE", "HUSK", "DROWNED", "SKELETON", "STRAY", "BOGGED", "WITHER_SKELETON", "ZOMBIE_VILLAGER", "PHANTOM", "ZOMBIFIED_PIGLIN", "ZOGLIN")),
    SPIDERS("蜘蛛", List.of("spider", "matriarch"), Set.of("SPIDER", "CAVE_SPIDER")),
    SLIMES("史萊姆", List.of("slime"), Set.of("SLIME", "MAGMA_CUBE")),
    FACELESS("無面者", List.of("faceless", "nameless", "crown_", "mill", "marshal"), Set.of()),
    BEASTS("野獸", List.of("molten_", "wolf", "rat"), Set.of("RAVAGER", "HOGLIN"));

    public final String label;
    private final List<String> words;
    private final Set<String> types;
    Prey(String label, List<String> words, Set<String> types) { this.label = label; this.words = words; this.types = types; }

    /** A monster with an id of its own is judged by that alone: what it looks like says nothing about what it is. */
    public boolean matches(String mobId, EntityType type) {
        return mobId != null ? words.stream().anyMatch(mobId::contains) : type != null && types.contains(type.name());
    }
}
