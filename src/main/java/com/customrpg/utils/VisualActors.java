package com.customrpg.utils;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

/** Noncombat, nonpersistent actors used solely for vanilla guardian beam rendering. */
public final class VisualActors {
    public static final NamespacedKey FIREARM_BEAM=new NamespacedKey("customrpg","firearm_beam_visual");
    private VisualActors() {}
    public static boolean is(Entity entity) {
        return entity!=null&&entity.getPersistentDataContainer()!=null
                &&entity.getPersistentDataContainer().has(FIREARM_BEAM,PersistentDataType.BYTE);
    }
    public static void mark(Entity entity) {
        entity.getPersistentDataContainer().set(FIREARM_BEAM,PersistentDataType.BYTE,(byte)1);
    }
}
