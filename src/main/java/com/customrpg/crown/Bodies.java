package com.customrpg.crown;

import com.customrpg.managers.MobManager;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;

/** Bodies nobody can see: something to strike where a picture stands, and the source of blows that come from a place. */
public final class Bodies {
    private static final double GEL = .52, TALL = 1.95, ENDLESS = 1e8;
    private Bodies() {}

    /** An invisible body that only waits to be struck. @param owner short name of the service that answers for it */
    public static LivingEntity target(Location at, double width, double height, String owner) {
        LivingEntity made = height > width * 1.4
                ? at.getWorld().spawn(at, Husk.class, husk -> { husk.setAdult(); husk.getEquipment().clear(); scale(husk, height / TALL); wait(husk, owner); })
                : at.getWorld().spawn(at, Slime.class, slime -> { slime.setSize(1); scale(slime, width / GEL); wait(slime, owner); });
        // Its own health means nothing, so it must never run out of it.
        MobManager.applyMobMaxHealth(made, ENDLESS);
        return made;
    }
    /** Somebody to whom the blows of a place belong. Nobody can find or strike it. */
    public static LivingEntity hand(Location at, String owner) {
        return at.getWorld().spawn(at, Silverfish.class, body -> { wait(body, owner); body.setInvulnerable(true); });
    }
    private static void scale(LivingEntity body, double scale) {
        var attribute = body.getAttribute(Attribute.SCALE);
        if (attribute != null) attribute.setBaseValue(Math.clamp(scale, .1, 8));
    }
    private static void wait(Mob body, String owner) {
        body.setPersistent(false);
        CrownTags.own(body, owner);
        body.setInvisible(true);
        body.setSilent(true);
        body.setAI(false);
        body.setGravity(false);
        body.setCollidable(false);
        body.setRemoveWhenFarAway(false);
    }
}
