package com.customrpg.crown;

import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A load somebody carries on the back. It is no item, so nobody can sell, drop or forget it. */
public final class Pack {
    private final Player carrier;
    private final ItemStack look;
    private final String owner;
    private final float size;
    private ItemDisplay body;
    public Pack(Player carrier, ItemStack look, double size, String owner) {
        this.carrier = carrier; this.look = look; this.size = (float) size; this.owner = owner;
        show();
    }
    /** Puts it back on when the world has swallowed it. */
    public void show() {
        if (body != null && body.isValid()) return;
        body = carrier.getWorld().spawn(back(), ItemDisplay.class, made -> {
            made.setPersistent(false);
            CrownTags.own(made, owner);
            made.setItemStack(look);
            made.setTeleportDuration(3);
            made.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size), new Quaternionf()));
        });
    }
    /** Call it every other tick. */
    public void follow() { if (body.isValid()) body.teleport(back()); }
    public void remove() { body.remove(); }
    private Location back() {
        Location at = carrier.getLocation();
        double turn = Math.toRadians(at.getYaw());
        at.add(Math.sin(turn) * .42, carrier.isSneaking() ? .95 : 1.2, -Math.cos(turn) * .42);
        at.setPitch(0);
        return at;
    }
}
