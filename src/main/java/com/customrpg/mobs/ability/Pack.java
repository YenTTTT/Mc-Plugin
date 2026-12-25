package com.customrpg.mobs.ability;

import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VisualStage;
import org.bukkit.*;
import org.bukkit.entity.*;

import java.util.*;

/** All monsters with a mind, so that they can find each other, and what they have set up. */
public final class Pack {
    private static final double ARM = 4, THICK = .65;
    /** Stands in the world without a body the server knows. A swing counts when somebody looks at it from close by. */
    record Prop(World world, V foot, double tall, Runnable struck) {
        private boolean before(V eyes, V look) {
            for (double far = 0; far <= ARM; far += .2) {
                V at = eyes.add(look.mul(far)).sub(foot);
                if (Math.hypot(at.x(), at.z()) <= THICK && at.y() > -.3 && at.y() < tall) return true;
            }
            return false;
        }
    }
    private final Map<UUID, Actor> members = new LinkedHashMap<>();
    private final List<Prop> props = new ArrayList<>();

    public void join(Actor monster) { members.put(monster.body.getUniqueId(), monster); }
    public void leave(UUID id) { members.remove(id); }
    public Actor of(Entity body) { return body == null ? null : members.get(body.getUniqueId()); }
    void put(Prop prop) { props.add(prop); }
    void take(Prop prop) { props.remove(prop); }
    /** Somebody swings an arm. */
    public void swing(Player player) {
        if (props.isEmpty()) return;
        Location eyes = player.getEyeLocation();
        for (Prop prop : props) if (prop.world.equals(eyes.getWorld()) && prop.before(VisualStage.v(eyes), VisualStage.v(eyes.getDirection()))) { prop.struck.run(); return; }
    }
    /** Living ones around a point, the nearest first. */
    List<Actor> near(Location at, double radius) {
        List<Actor> found = new ArrayList<>();
        for (Actor monster : members.values())
            if (monster.alive() && monster.body.getWorld().equals(at.getWorld()) && monster.body.getLocation().distanceSquared(at) <= radius * radius) found.add(monster);
        found.sort(Comparator.comparingDouble(monster -> monster.body.getLocation().distanceSquared(at)));
        return found;
    }
}
