package com.customrpg.talents.series.nature;

import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Summons.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Three plants that do not stand still: one carries the gardener away, one bites, one gets up and walks. */
abstract class NatureWilds extends NatureGarden {
    private static final String DRIFT = "nature_drift", TREANT = "nature_treant";

    NatureWilds(TalentRuntimes hub) { super(hub); }

    // ---- the dandelion

    /** Ticks between two parachutes, and how near to its spot one still finds an enemy. */
    private static final int SEEDING = 16, AHEAD = 9;
    private static final double DROP = 1.8, TUFT = .16, TUFT_SEED = .25;
    static final double LANDS = 1.3, BITE = 1.8;
    private static final class Drift {
        final Cast cast; final Anchor anchor; final double height; final int ticks; int age; Vector pace = new Vector();
        Drift(Cast cast, double height, int ticks) { this.cast = cast; this.height = height; this.ticks = ticks; anchor = new Anchor(v(cast.origin)); }
    }
    private final Map<UUID, Drift> drifts = new HashMap<>();

    final boolean drift(Cast cast) {
        Player source = cast.source;
        if (source.isInsideVehicle()) return refuse(source, "先下來，蒲公英載不動兩個。");
        double room = targeting.reach(source.getEyeLocation(), new Vector(0, 1, 0), cast.value("height") + 1) - .6;
        if (room < 1.5) return refuse(source, "頭上沒有空間，飄不起來。");
        land(source);
        Drift drift = new Drift(cast, Math.min(cast.value("height"), room), cast.ticks("duration"));
        drifts.put(source.getUniqueId(), drift);
        hub.flight().lend(source, DRIFT);
        show(cast, new Dandelion(drift.anchor, Dandelion.UP + drift.ticks + 40));
        return true;
    }
    /** Lets go of the dandelion, whatever the reason: what was lent goes back, and the fall is a soft one. */
    private void land(Player source) {
        Drift drift = drifts.remove(source.getUniqueId());
        if (drift == null) return;
        drift.anchor.end();
        hub.flight().end(source, DRIFT);
    }
    /** Blocks to the ground, water included. */
    private static double height(Location feet, double most) {
        var ray = feet.getWorld().rayTraceBlocks(feet.clone().add(0, .1, 0), new Vector(0, -1, 0), most, FluidCollisionMode.ALWAYS, true);
        return ray == null ? most : Math.max(0, feet.getY() - ray.getHitPosition().getY());
    }
    private void carry(Drift drift) {
        Player source = drift.cast.source;
        int t = drift.age++ - Dandelion.PLUCK, rise = Dandelion.UP - Dandelion.PLUCK, air = drift.age - Dandelion.UP;
        Location here = source.getLocation();
        drift.anchor.move(v(here)).turn(v(Targeting.flat(source)));
        if (t < 0) return;
        if (air > drift.ticks || air > 4 && source.isOnGround() || source.isInsideVehicle() || air > 4 && source.isInWater() || controls.stunned(source)) { land(source); return; }
        if (source.isFlying()) source.setFlying(false);
        double lift;
        if (t < rise) {
            // Fast at first, then slower: together exactly the height.
            double u = t / (double) rise;
            lift = drift.height * 1.5 * (1 - u * u) / (rise + .75);
        } else {
            Location ahead = here.clone().add(drift.pace.clone().multiply(7));
            double ground = Math.min(height(here, 24), targeting.loaded(ahead) ? height(ahead, 24) : 24);
            lift = Math.clamp((drift.height - ground) * .12, -.14, .24) + .02 * Math.sin(drift.age * .2);
            if (lift > 0 && targeting.reach(source.getEyeLocation(), new Vector(0, 1, 0), 1) < .7) lift = 0;
        }
        // Who looks down slows, and hangs still above what is right below.
        double down = Math.min(0, source.getEyeLocation().getDirection().getY()), share = t < rise ? .25 * t / rise : Math.sqrt(1 - down * down);
        drift.pace.multiply(.8).add(Targeting.flat(source).multiply(drift.cast.value("speed") / 20 * share * .2));
        drift.anchor.value = Math.min(1, drift.pace.length() * 4);
        source.setVelocity(drift.pace.clone().setY(lift));
        source.setFallDistance(0);
        if (air >= 4 && (air - 4) % SEEDING == 0 && air < drift.ticks) release(drift, here);
    }
    /** One little parachute. It leans to an enemy below; otherwise it grows where it comes down. */
    private void release(Drift drift, Location here) {
        Cast cast = drift.cast; Player source = cast.source;
        // A little ahead, where its rider can watch it come down.
        Location before = here.clone().add(drift.pace.clone().multiply(AHEAD)), below = targeting.ground(targeting.clear(here, before) ? before : here, 0, 24);
        drift.anchor.phase++;
        if (below == null || targeting.protectedAt(below)) return;
        Location spot = targeting.around(source, below, DROP, 4).stream().findFirst().map(Entity::getLocation).map(at -> targeting.ground(at, 1, 6)).orElse(below);
        double side = drift.anchor.phase % 2 == 0 ? 1 : -1;
        V from = v(here).add(v(Targeting.flat(source).rotateAroundY(Math.PI / 2 * side)).mul(1.8)).add(new V(0, 3.2, 0));
        int ticks = Math.clamp(Math.round((from.y() - spot.getY()) * 2.4), 8, 26);
        show(cast, spot, Targeting.flat(source), new Dandelion.Parachute(VfxMath.Frame.facing(v(spot), v(Targeting.flat(source)), 0).local(from), ticks, LANDS));
        later(cast, ticks, () -> {
            LivingEntity struck = targeting.around(source, spot, LANDS, 2.5).stream().findFirst().orElse(null);
            if (struck != null) { hit(cast, struck, cast.power() * TUFT); sow(cast, struck, cast.power() * TUFT_SEED, 1); }
            else if (!spot.getBlock().isLiquid()) plant(cast, spot, cast.power() * TUFT_SEED);
        });
    }

    // ---- the flytrap

    private static final double WIDE = 3, CHEW = .8, WEAK = .3;
    private static final double[] JAW = {0, .72, .86, 1};
    private static final int MOUTHS = 5, PATIENT_BITE = 10;
    /** One mouth with somebody in it, or one that snaps at somebody who does not fit. */
    private static final class Mouth {
        final LivingEntity prey; final int index, chew, hold; final double k; final boolean swallowed; int age, chewed;
        Mouth(LivingEntity prey, int index, int chew, int hold, double k, boolean swallowed) { this.prey = prey; this.index = index; this.chew = chew; this.hold = hold; this.k = k; this.swallowed = swallowed; }
    }
    private final class Trap implements Habit {
        final Cast cast; final Location at; final Anchor anchor; final Flytrap picture; final VfxMath.Frame frame; final long born = now();
        final List<Mouth> mouths = new ArrayList<>(); Plant plant; boolean shut;
        Trap(Cast cast, Location at) {
            this.cast = cast; this.at = at; anchor = new Anchor(v(at));
            Vector way = Targeting.flat(cast.source);
            frame = VfxMath.Frame.facing(v(at), v(way), 0);
            picture = new Flytrap(anchor, cast.ticks("wait") + 90, BITE);
            show(cast, at, way, picture);
        }
        private List<LivingEntity> prey(double radius) { return targeting.around(cast.source, at, radius, 2.2).stream().filter(target -> traps.stream().noneMatch(trap -> trap.holds(target))).toList(); }
        private boolean holds(LivingEntity target) { return mouths.stream().anyMatch(mouth -> mouth.prey.equals(target)); }
        @Override public boolean worthy() { return now() - born >= Flytrap.SPROUT && !prey(WIDE).isEmpty(); }
        @Override public void tend() {
            picture.grow(plant.stage());
            long age = now() - born;
            if (age < Flytrap.SPROUT || age % 2 != 0) return;
            if (plant.ripe && worthy()) { ripen(plant); return; }
            List<LivingEntity> near = prey(BITE);
            if (!near.isEmpty()) { uproot(plant); snap(near.subList(0, 1)); }
            else if (age >= cast.ticks("wait")) { uproot(plant); shut = true; anchor.end(); }
        }
        @Override public void open() { List<LivingEntity> near = prey(WIDE); if (near.isEmpty()) { shut = true; anchor.end(); } else snap(near.subList(0, Math.min(MOUTHS, near.size()))); }

        private void snap(List<LivingEntity> prey) {
            int stage = plant.stage();
            double least = cast.value("hold"), hold = least + (cast.value("most") - least) * (stage - 1) / 2;
            for (int i = 0; i < prey.size(); i++) picture.snap(i, local(prey.get(i)), prey.get(i).getHeight(), controls.boss(prey.get(i)));
            later(cast, Flytrap.SHUT, () -> {
                for (int i = 0; i < prey.size(); i++) {
                    LivingEntity target = prey.get(i);
                    if (!targeting.enemy(cast.source, target)) { picture.spit(i); continue; }
                    int ticks = (int) Math.round(hold * 20);
                    boolean swallowed = !controls.boss(target) && controls.root(cast.source, target, ticks);
                    if (swallowed) controls.weaken(cast.source, target, WEAK, ticks); else controls.root(cast.source, target, ticks);
                    mouths.add(new Mouth(target, i, swallowed ? ticks / 4 : PATIENT_BITE, swallowed ? ticks : PATIENT_BITE * 4, cast.power() * JAW[stage] * (i == 0 ? 1 : SECONDARY), swallowed));
                }
                if (mouths.isEmpty()) { shut = true; anchor.end(); }
            });
        }
        private V local(LivingEntity target) { return frame.local(v(target.getLocation())); }
        void chew() {
            for (Mouth mouth : List.copyOf(mouths)) {
                if (!targeting.enemy(cast.source, mouth.prey)) { release(mouth); continue; }
                mouth.age++;
                picture.move(mouth.index, local(mouth.prey));
                // Somebody else freed it, or it is used to being held: the rest of the meal comes at once.
                boolean slips = mouth.swallowed && mouth.age < mouth.hold && !controls.held(mouth.prey);
                while (mouth.chewed < 3 && (slips || mouth.age >= mouth.chew * (mouth.chewed + (mouth.swallowed ? 1 : 0)) + 1)) {
                    mouth.chewed++; picture.chew(mouth.index);
                    hit(cast, mouth.prey, mouth.k * CHEW / 3);
                }
                if (slips || mouth.age >= mouth.hold || !mouth.swallowed && mouth.chewed == 3) spit(mouth);
            }
        }
        private void spit(Mouth mouth) {
            release(mouth);
            sow(cast, mouth.prey, mouth.k * (1 - CHEW), 1);
            if (mouth.swallowed) shove(cast, mouth.prey, at, .3, .42);
        }
        private void release(Mouth mouth) { mouths.remove(mouth); picture.spit(mouth.index); if (mouths.isEmpty()) { shut = true; anchor.end(); } }
    }
    private final List<Trap> traps = new ArrayList<>();

    final boolean trap(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        Plant plant = plant(cast, at, 0);
        Trap trap = new Trap(cast, at);
        trap.plant = plant; plant.habit = trap;
        traps.add(trap);
        return true;
    }

    // ---- the treant

    private static final double NEARBY = Math.toRadians(35), SLAM = .17, PRINT = .1, ROOTS = .15, OLD = .4;
    private static final double[] STRONG = {0, .75, .87, 1}, TOUGH = {0, .5, .75, 1}, ARM = {0, 1.5, 1.9, 2.3};
    private static final class Walker {
        final Cast cast; final Treant.Body body; final double k; final boolean offspring; Location at; Vector heading; Summon summon; LivingEntity wish; int age, slams, slam = -1;
        Walker(Cast cast, Location at, int stage, double k, boolean offspring, Vector heading) {
            this.cast = cast; this.at = at; this.k = k; this.offspring = offspring; this.heading = heading;
            body = new Treant.Body(new Anchor(v(at)).turn(v(heading)), stage);
        }
    }
    private final Map<UUID, Walker> walkers = new HashMap<>();
    @Override final int away(Player source) { return walkers.containsKey(source.getUniqueId()) ? 1 : 0; }

    final boolean treant(Cast cast) {
        Player source = cast.source;
        Plant chosen = pointed(source, cast.value("range"));
        LivingEntity aimed = targeting.aim(source, cast.value("range"));
        Location at = chosen != null ? chosen.at : bed(source, aimed, cast.value("range"));
        if (at == null) return noGround(source);
        Walker old = walkers.get(source.getUniqueId());
        if (old != null) root(old, 3);
        Vector heading = (aimed == null ? source.getLocation() : aimed.getLocation()).toVector().subtract(at.toVector()).setY(0);
        if (heading.lengthSquared() < .01) heading = Targeting.flat(source).multiply(-1);
        if (chosen != null) uproot(chosen);
        Walker walker = new Walker(cast, at, chosen == null ? 1 : chosen.stage(), chosen == null ? 0 : chosen.k, chosen != null && chosen.offspring, heading.normalize());
        walkers.put(source.getUniqueId(), walker);
        garden(source);
        show(cast, at, walker.heading, new Treant(walker.body, Treant.RISE + cast.ticks("duration") + 60));
        later(cast, Treant.RISE, () -> rise(walker, aimed));
        return true;
    }
    /** The flower closest to where the player looks. */
    private Plant pointed(Player source, double range) {
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        Plant best = null; double least = NEARBY;
        for (var item : plots.of(source)) {
            if (item.data.habit != null || !item.at.getWorld().equals(eye.getWorld()) || item.at.distance(source.getLocation()) > range) continue;
            Location middle = item.at.clone().add(0, .7, 0);
            double angle = middle.toVector().subtract(eye.toVector()).angle(look);
            if (angle < least && targeting.clear(eye, middle)) { best = item.data; least = angle; }
        }
        return best;
    }
    /** Where a sapling comes up: a few steps before the enemy, so it does not grow through his feet. */
    private Location bed(Player source, LivingEntity aimed, double range) {
        if (aimed == null) return targeting.aimGround(source, range);
        Vector way = source.getLocation().toVector().subtract(aimed.getLocation().toVector()).setY(0);
        double far = way.length();
        Location spot = targeting.ground(aimed.getLocation().add(way.lengthSquared() < .01 ? new Vector() : way.normalize().rotateAroundY(.5).multiply(Math.min(2.4, far * .6))));
        return spot != null && !targeting.protectedAt(spot) && targeting.clear(source.getEyeLocation(), spot.clone().add(0, .8, 0)) ? spot : targeting.landing(source, source.getLocation());
    }
    private void rise(Walker walker, LivingEntity aimed) {
        Cast cast = walker.cast; int stage = walker.body.stage;
        walker.summon = hub.summons().call(cast, IronGolem.class, walker.at, new Nature(TREANT, cast.value("health") * TOUGH[stage], 0, Treant.EVERY, ARM[stage], 1.15, cast.ticks("duration") + 100), NatureWilds::dress);
        // Too many creatures in the world: it sits down again.
        if (walker.summon == null) { root(walker, 3); return; }
        walker.summon.target = aimed != null && targeting.enemy(cast.source, aimed) ? aimed : targeting.around(cast.source, walker.at, 12, 5).stream().findFirst().orElse(null);
        walker.summon.brave().onAttack((summon, target) -> { walker.slam = 0; walker.body.slam(); })
                .onEnd(summon -> { if (walkers.get(cast.source.getUniqueId()) == walker && alive(cast)) root(walker, summon.body.isDead() ? 1 : 3); });
    }
    /** Low and slim, so neither blows nor views end at a body nobody sees; it climbs steps like a tall one. */
    private static void dress(IronGolem golem) {
        golem.setInvisible(true); golem.setCollidable(false);
        var size = golem.getAttribute(Attribute.SCALE);
        if (size != null) size.setBaseValue(.4);
        var step = golem.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) step.setBaseValue(1.1);
    }
    private void walk(Walker walker) {
        walker.age++;
        if (walker.summon == null) return;
        Mob golem = walker.summon.body; Player source = walker.cast.source;
        // A blow that has begun still falls where it was meant to.
        if (walker.wish != null && walker.slam < 0) { walker.summon.target = walker.wish; walker.wish = null; }
        Location at = golem.getLocation();
        Vector moved = at.toVector().subtract(walker.at.toVector()).setY(0);
        double step = moved.length();
        LivingEntity target = walker.summon.target != null && targeting.enemy(source, walker.summon.target) ? walker.summon.target : null;
        Vector wanted = target != null && (walker.slam >= 0 || step < .04) ? target.getLocation().toVector().subtract(at.toVector()).setY(0) : step >= .04 ? moved : walker.heading;
        if (wanted.lengthSquared() > .01) walker.heading.multiply(.8).add(wanted.clone().normalize().multiply(.2));
        if (walker.heading.lengthSquared() < .01) walker.heading = wanted.clone();
        walker.heading.normalize();
        V shown = walker.body.anchor.at(), there = v(at);
        // It climbs a step, it does not jump; and a leap to its gardener is no walk.
        walker.body.anchor.move(there.sub(shown).length() > 3 ? there : new V(there.x(), shown.y() + (there.y() - shown.y()) * .4, there.z())).turn(v(walker.heading));
        if (step < 1) walker.body.walked += step;
        walker.at = at;
        if (walker.slam >= 0) {
            golem.getPathfinder().stopPathfinding();
            if (++walker.slam == Treant.BLOW) blow(walker);
            if (walker.slam > Treant.SWING) walker.slam = -1;
        } else if (walker.age >= Treant.RISE + walker.cast.ticks("duration")) root(walker, 3);
        else if (target != null) aside(walker, target);
    }
    /** Between the gardener and the prey it would only be in the way, so it shuffles to the flank. */
    private void aside(Walker walker, LivingEntity target) {
        Vector line = target.getLocation().toVector().subtract(walker.cast.source.getLocation().toVector()).setY(0), own = walker.at.toVector().subtract(walker.cast.source.getLocation().toVector()).setY(0);
        double length = line.length(), along = length < .5 ? 0 : own.dot(line) / length;
        if (length < .5 || length > 18 || along < .3 || along > length + .3 || walker.at.distance(target.getLocation()) > 4.5) return;
        Vector unit = line.multiply(1 / length), off = own.subtract(unit.clone().multiply(along));
        if (off.length() > 1.7) return;
        Vector side = off.length() < .05 ? new Vector(-unit.getZ(), 0, unit.getX()) : off.normalize();
        Location next = walker.at.clone().add(side.clone().multiply(.8));
        if (targeting.ground(next, 1, 1) == null || !targeting.clear(walker.at.clone().add(0, .8, 0), next.add(0, .8, 0))) return;
        walker.summon.body.setVelocity(side.multiply(.12).setY(walker.summon.body.getVelocity().getY()));
    }
    private void blow(Walker walker) {
        Cast cast = walker.cast; int stage = walker.body.stage;
        Location ahead = targeting.ground(walker.at.clone().add(walker.heading.clone().multiply(Treant.FIST * Treant.SIZE[stage])), 1, 2), at = ahead == null ? walker.at : ahead;
        double radius = cast.value("radius");
        show(cast, at, walker.heading, new Treant.Quake(radius, stage));
        boolean first = true;
        for (LivingEntity target : targeting.around(cast.source, at, radius, 3)) {
            if (hub.summons().strike(walker.summon, target, cast.power() * SLAM * STRONG[stage] * (first ? 1 : SECONDARY))) first = false;
        }
        walker.slams++;
        Location print = targeting.ground(walker.at.clone().subtract(walker.heading.clone().multiply(1.1)), 1, 1);
        if (walker.slams > 3 || walker.slams % 2 == 0 || print == null || plots.of(cast.source).size() >= room(cast.source)) return;
        plant(cast, print, cast.power() * PRINT);
    }
    /** It digs its feet in and is a plant again, at this stage. */
    private void root(Walker walker, int stage) {
        Cast cast = walker.cast;
        walkers.remove(cast.source.getUniqueId(), walker);
        walker.body.felled = stage == 1;
        walker.body.anchor.end();
        if (walker.summon != null) hub.summons().dismiss(walker.summon);
        Location ground = targeting.ground(walker.at, 1, 3);
        if (ground == null || targeting.protectedAt(ground)) return;
        // Every walk adds something, but a tree that is called again and again does not grow without end.
        Plant plant = plant(cast, ground, Math.max(walker.k, Math.min(walker.k + cast.power() * ROOTS, cast.power() * OLD)));
        plant.growth = STAGE * (stage - 1); plant.offspring = walker.offspring;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Walker walker = walkers.get(source.getUniqueId());
        if (walker != null) walker.wish = target;
    }
    @Override public void crouched(Player source, boolean down) {
        Drift drift = drifts.get(source.getUniqueId());
        if (down && drift != null && drift.age > Dandelion.PLUCK) land(source);
    }
    final boolean drifting(Player player) { return drifts.containsKey(player.getUniqueId()); }
    final String walking(Player player) {
        Walker walker = walkers.get(player.getUniqueId());
        return walker == null ? null : "§2樹人 " + Math.max(0, (Treant.RISE + walker.cast.ticks("duration") - walker.age + 19) / 20);
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Drift drift : List.copyOf(drifts.values())) if (alive(drift.cast)) carry(drift); else land(drift.cast.source);
        for (Trap trap : List.copyOf(traps)) if (alive(trap.cast)) trap.chew(); else { trap.shut = true; trap.anchor.end(); }
        traps.removeIf(trap -> trap.shut);
        for (Walker walker : List.copyOf(walkers.values())) if (alive(walker.cast)) walk(walker); else forsake(walker);
    }
    private void forsake(Walker walker) {
        walkers.remove(walker.cast.source.getUniqueId(), walker);
        walker.body.anchor.end();
        if (walker.summon != null) hub.summons().dismiss(walker.summon);
    }
    @Override protected void onCancel(Player player) {
        super.onCancel(player);
        land(player);
        for (Trap trap : traps) if (trap.cast.source.equals(player)) { trap.shut = true; trap.anchor.end(); }
        Walker walker = walkers.get(player.getUniqueId());
        if (walker != null) forsake(walker);
    }
    @Override protected void onClear() {
        super.onClear();
        for (Drift drift : List.copyOf(drifts.values())) land(drift.cast.source);
        for (Trap trap : traps) trap.anchor.end();
        traps.clear();
        for (Walker walker : List.copyOf(walkers.values())) forsake(walker);
    }
}
