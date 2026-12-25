package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/**
 * One use of an ability, from the first twitch to the last step. It turns the body, draws the warnings and keeps count:
 * nobody takes more than the damage the data file promises, however often a single use hits.
 */
public final class Cast {
    /** Blocks per tick of somebody who walks. */
    private static final double WALK = .22;
    private record Rest(double k, long since) {}

    final Actor self;
    final AbilitySpec spec;
    final Player target;
    final MonsterCombat combat;
    final Palette palette;
    final Touch touch;
    /** Ends with the monster, and with a stun until the ability calls it steadfast. */
    final Act act;
    /** Ticks of warning. A slowed monster needs longer. */
    final int windup;
    /** At the monster's feet, turned the way it attacks. */
    final Anchor anchor;
    private final long began;
    private final UUID owner = UUID.randomUUID();
    private final Map<UUID, Double> taken = new HashMap<>();
    private final Map<UUID, Rest> lingering = new HashMap<>();
    private V facing;
    private boolean fixed, holding, free;
    private Consumer<Location> struck = from -> {};

    public Cast(Actor self, AbilitySpec spec, Player target) {
        this.self = self;
        this.spec = spec;
        this.target = target;
        combat = self.combat;
        palette = self.palette;
        touch = Touch.of(Ability.TOUCH.of(spec));
        windup = (int) Math.round(spec.windup() * (1 + self.slowed() / 2));
        began = combat.now();
        double yaw = Math.toRadians(self.body.getLocation().getYaw());
        facing = new V(-Math.sin(yaw), 0, Math.cos(yaw));
        turn();
        anchor = new Anchor(VisualStage.v(self.body.getLocation())).turn(facing);
        act = combat.act(self.body);
        Act body = combat.act(self.body).steadfast().every(1, 1, Integer.MAX_VALUE, i -> move());
        act.onEnd(finished -> { body.stop(); end(finished); });
    }
    /** Ticks somebody needs to notice a warning and walk that far. */
    static int notice(double blocks) { return (int) Math.ceil(blocks / WALK) + 2; }

    // ---- the body

    private void move() {
        if (!fixed) turn();
        anchor.move(VisualStage.v(self.body.getLocation())).turn(facing);
        if (holding) self.body.setRotation((float) Math.toDegrees(Math.atan2(-facing.x(), facing.z())), 0);
    }
    private void turn() {
        if (!combat.fair(target)) return;
        V way = VisualStage.v(target.getLocation()).sub(VisualStage.v(self.body.getLocation()));
        if (Math.hypot(way.x(), way.z()) > .3) facing = new V(way.x(), 0, way.z()).unit();
    }
    /** The way it attacks, along the ground. */
    V facing() { return facing; }
    /** The direction it would have after turning a few degrees closer to its target. */
    V toward(double degrees) {
        if (!combat.fair(target)) return facing;
        V way = VisualStage.v(target.getLocation()).sub(VisualStage.v(self.body.getLocation()));
        double wish = Math.atan2(way.x(), way.z()) - Math.atan2(facing.x(), facing.z()), most = Math.toRadians(degrees);
        return VfxMath.rotate(facing, V.UP, Math.clamp(Math.atan2(Math.sin(wish), Math.cos(wish)), -most, most));
    }
    /** Turns no further by itself. */
    void fix(V direction) { facing = direction; fixed = true; }
    /** The ground below the monster. */
    V at() { return VisualStage.v(combat.floor(self.body.getLocation())); }
    Location place(V at) { return new Location(self.body.getWorld(), at.x(), at.y(), at.z()); }
    /** The ground below its target, at most that far away. */
    V prey(double most) {
        V from = at(), way = VisualStage.v(target.getLocation()).sub(from);
        double far = Math.hypot(way.x(), way.z());
        return VisualStage.v(combat.floor(place(far <= most ? from.add(way) : from.add(way.mul(most / far)))));
    }
    /** Stands still, or walks with the share of its speed that is left, until the use is over. */
    void hold(double slower) {
        holding = true;
        self.change(Attribute.MOVEMENT_SPEED, "cast", -slower);
        self.change(Attribute.FLYING_SPEED, "cast", -slower);
    }
    void hold() { hold(1); }
    /** Keeps it standing for a moment after the blow, when it is open to attack. */
    void recover(int ticks) { act.later(ticks, () -> {}); }
    /** The wind-up is over and its hands are free: from now on it also hits as usual while the use goes on. */
    void free() { free = true; }
    public boolean busy() { return !free; }
    /** What happens when somebody hits it meanwhile, told with the place the hit came from. */
    void whenStruck(Consumer<Location> reaction) { struck = reaction; }
    public void struck(Location from) { struck.accept(from); }
    void swing() { self.body.swingMainHand(); }
    void push(double forward, double up) { self.body.setVelocity(new Vector(facing.x() * forward, up, facing.z() * forward)); }
    /** It cannot be done after all. */
    void fail() { act.stop(); }
    private void end(boolean finished) {
        self.change(Attribute.MOVEMENT_SPEED, "cast", 0);
        self.change(Attribute.FLYING_SPEED, "cast", 0);
        anchor.end();
        if (finished) return;
        combat.stage().cancel(owner);
        if (self.alive()) last("fizzle", VisualStage.v(self.body.getLocation()), facing, new Fizzle(palette, self.size()));
    }
    /** Whether it was broken off before it struck. */
    public boolean wasted() { return combat.now() < began + windup; }
    public void onEnd(Consumer<Boolean> ending) { act.onEnd(ending); }
    public int windup() { return windup; }
    /** Breaks it off. */
    public void stop() { act.stop(); }

    // ---- warnings

    /**
     * An attack that aims. A thin outline moves with the area while it can still change; then the area is fixed and the
     * warning runs; then the blow lands exactly there, whoever has moved.
     *
     * @param ticks  from now to the blow
     * @param notice how long before the blow the area is fixed
     */
    void aim(int ticks, int notice, Supplier<Shape> area, Consumer<Shape> locked, Consumer<Shape> blow) {
        int early = ticks - notice;
        Runnable lock = () -> {
            Shape shape = area.get();
            fixed = true;
            warn(shape, notice);
            locked.accept(shape);
            act.later(notice, () -> blow.accept(shape));
        };
        if (early < 3) { act.later(Math.max(1, early), lock); return; }
        fixed = false;
        combat.stage().show(owner, "outline", place(at()), new Vector(0, 0, 1), new Outline(area, at(), early, palette.theme(), this::height), 0, VisualStage.SKILL);
        act.later(early, lock);
    }
    void aim(int ticks, int notice, Supplier<Shape> area, Consumer<Shape> blow) { aim(ticks, notice, area, shape -> {}, blow); }
    void warn(Shape shape, int ticks) { combat.warn(owner, self.body.getWorld(), shape, ticks, palette.theme(), Danger.Tone.HARM); }
    void safe(Shape shape, int ticks) { combat.warn(owner, self.body.getWorld(), shape, ticks, palette.theme(), Danger.Tone.SAFE); }
    /** Height of the floor there, as far as the monster could see it. */
    double height(double x, double z) {
        double y = self.body.getLocation().getY();
        Location ground = self.plugin.getTalentRuntimes().targeting().ground(new Location(self.body.getWorld(), x, y, z), 2, 3);
        return ground == null ? y : ground.getY();
    }

    // ---- the blow

    /** Hits with a share of the ability's damage. */
    void hit(Player victim, double share) {
        double before = taken.getOrDefault(victim.getUniqueId(), 0.0), part = Math.min(share, 1 - before);
        if (part < 1e-9 || !combat.fair(victim)) return;
        taken.put(victim.getUniqueId(), before + part);
        double k = spec.damage() * part * self.strength();
        if (k > 0) {
            combat.strike(self.body, victim, k * (1 - touch.later));
            if (touch.later > 0) linger(victim, k * touch.later);
        }
        touch.impair(combat, self.body, victim, before == 0);
    }
    /** A new blow adds to what is still burning. Burning hurts on every full second of the clock, after the blows of that tick. */
    private void linger(Player victim, double k) {
        long now = combat.now();
        Rest rest = lingering.get(victim.getUniqueId());
        double left = rest == null ? 0 : rest.k * Math.max(0, 1 - ((now - 1) / 20 - (rest.since - 1) / 20) * 20.0 / touch.ticks);
        lingering.put(victim.getUniqueId(), new Rest(left + k, now));
        touch.linger(combat, self.body, victim, left + k);
    }
    /** Hits everybody in the area. Returns how many there were. */
    int strike(Shape area, double share, Consumer<Player> also) {
        List<Player> victims = combat.standing(self.body.getWorld(), area);
        for (Player victim : victims) { hit(victim, share); also.accept(victim); }
        return victims.size();
    }
    int strike(Shape area, double share) { return strike(area, share, victim -> {}); }
    void shove(Player victim, double strength) { if (strength > 0) combat.shove(victim, self.body.getLocation(), strength, .18 + strength * .22); }
    /** The point itself, or the monster's eyes when a wall is in between: nothing starts behind a wall. */
    V open(V from) {
        Location eyes = self.body.getEyeLocation();
        V way = from.sub(VisualStage.v(eyes));
        return way.length() < .01 || combat.reach(eyes, new Vector(way.x(), way.y(), way.z()), way.length()) >= way.length() - .01 ? from : VisualStage.v(eyes);
    }
    Missile launch(V from, V velocity) { return combat.launch(place(from), new Vector(velocity.x(), velocity.y(), velocity.z())); }

    // ---- the picture

    /** Belongs to this use: it disappears when the use is broken off. */
    void show(String id, V at, V direction, VfxRuntime.Effect effect) { show(owner, id, at, direction, effect); }
    /** On the monster itself. */
    void pose(String id, VfxRuntime.Effect effect) { show(id, anchor.start(), facing, effect); }
    /** Outlives the use. */
    void last(String id, V at, V direction, VfxRuntime.Effect effect) { show(UUID.randomUUID(), id, at, direction, effect); }
    private void show(UUID owner, String id, V at, V direction, VfxRuntime.Effect effect) {
        combat.stage().show(owner, id, place(at), new Vector(direction.x(), direction.y(), direction.z()), effect, 0, VisualStage.SKILL);
    }
}
