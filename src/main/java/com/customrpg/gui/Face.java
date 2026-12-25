package com.customrpg.gui;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** The face of a player on the head in a window. */
public final class Face {
    private Face() {}

    /**
     * Only a face the server already knows. Without one (a server that does not check accounts) it would ask Mojang again for every single icon,
     * until Mojang refuses to answer, and fill the console with that.
     */
    public static void paint(ItemStack head, Player owner) {
        var profile = owner == null ? null : owner.getPlayerProfile();
        if (profile != null && profile.hasTextures()) head.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(profile));
    }
}
