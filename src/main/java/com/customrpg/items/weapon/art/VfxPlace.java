package com.customrpg.items.weapon.art;

import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.util.Vector;

/** Turns places inside an effect into places in the world, for skills whose damage follows a drawn thing. */
record VfxPlace(Location origin, Vector way) {
    Location at(V local) {
        Vector left = new Vector(way.getZ(), 0, -way.getX());
        return origin.clone().add(left.multiply(local.x())).add(way.clone().multiply(local.z())).add(0, local.y(), 0);
    }
}
