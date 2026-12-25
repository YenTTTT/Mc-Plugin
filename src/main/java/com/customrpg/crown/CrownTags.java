package com.customrpg.crown;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

/** Marks on the creatures and actors of the story world. */
public final class CrownTags {
    /** Monster area a monster was born in. Kill quests count by it. */
    public static final NamespacedKey AREA = new NamespacedKey("customrpg", "crown_area");
    /** Anything the story puts into the world. Found after a restart, it is removed and built anew. */
    public static final NamespacedKey OWNED = new NamespacedKey("customrpg", "crown_owned");
    private CrownTags() {}

    public static void area(Entity entity, String area) { entity.getPersistentDataContainer().set(AREA, PersistentDataType.STRING, area); }
    public static String area(Entity entity) { return entity.getPersistentDataContainer().getOrDefault(AREA, PersistentDataType.STRING, ""); }
    /** @param what short name of the service that answers for the entity, such as npc, area or boss */
    public static void own(Entity entity, String what) { entity.getPersistentDataContainer().set(OWNED, PersistentDataType.STRING, what); }
    public static String owner(Entity entity) { return entity.getPersistentDataContainer().getOrDefault(OWNED, PersistentDataType.STRING, ""); }
}
