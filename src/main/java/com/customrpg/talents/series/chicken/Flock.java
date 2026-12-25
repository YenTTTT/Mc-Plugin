package com.customrpg.talents.series.chicken;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.VfxShapes;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/**
 * The birds of one player: who belongs to the flock, where everybody should be, and whom they peck. A skill borrows
 * all of them for a while with a drill; otherwise they follow their owner in a row and swarm his enemies.
 */
final class Flock {
    /** A hen counts as two. Skills that look at the size of the flock stop counting here. */
    static final int FULL = 12;
    static final Summons.Nature NATURE = new Summons.Nature("chicken", .1, 0, 10, 2.3, 1.5, 2400);
    /** Distance between two points of a road, in blocks. */
    static final double ROAD = .5;
    /** How far from their owner they look for trouble. */
    static final double SIGHT = 14;
    private static final double STEP = .6;
    private static final int TRAIL = 26, PATIENCE = 50;

    static final class Bird {
        final Summons.Summon summon;
        /** Keeps forty birds from moving as one. */
        final int rhythm;
        boolean hen;
        long nextPeck;
        private long nextPath, nextSpot, nextHop;
        private Location spot;
        /** Where a game needs it instead. The game draws it itself, larger, so the real one is hidden meanwhile. */
        private Supplier<com.customrpg.vfx.VfxMath.V> place;
        Bird(Summons.Summon summon, int rhythm) { this.summon = summon; this.rhythm = rhythm; }
        Mob body() { return summon.body; }
        boolean lent() { return place != null; }
        void release() { place = null; body().setInvisible(false); body().setVelocity(new Vector(0, .25, 0)); }
    }
    /** Moves one bird for one tick. False sets this bird free. */
    private interface Drill { boolean move(Bird bird, int index); }

    final Player owner;
    final List<Bird> birds = new ArrayList<>();
    /** The swarm hits as one, twice a second, instead of forty times. */
    final Map<LivingEntity, Double> pecks = new LinkedHashMap<>();
    int hits, eggs;
    /** Until when everybody pecks twice as fast. */
    long frenzy;
    LivingEntity struck;
    /** While this is set the flock has gone mad, and the ultimate pays for its pecks. */
    Cast rampage;
    /** Whom the owner looks at during a rampage. Everybody wants a piece of that one. */
    private LivingEntity chosen;
    private List<LivingEntity> prey = List.of();
    private final List<Location> trail = new ArrayList<>();
    private Drill drill;
    private long now, moved, drillEnds;

    /** A chicken only for the moment. Two of the flock keep him company. */
    private LivingEntity guest;

    private final Targeting targeting;
    private final Marks yolks;
    /** Nobody pecks one of these. */
    private final Predicate<LivingEntity> family;

    Flock(Player owner, Targeting targeting, Marks yolks, Predicate<LivingEntity> family) { this.owner = owner; this.targeting = targeting; this.yolks = yolks; this.family = family; }
    int hens() { int hens = 0; for (Bird bird : birds) if (bird.hen) hens++; return hens; }
    int weight() { return birds.size() + hens(); }
    /** How much of a full audience there is, from 0 to 1. */
    double crowd() { return Math.min(1, weight() / (double) FULL); }
    Bird chick() { return birds.stream().filter(bird -> !bird.hen).findFirst().orElse(null); }
    boolean busy() { return drill != null; }
    void rampage(Cast cast) { rampage = cast; chosen = null; dismissDrill(); }
    void choose(LivingEntity target) {
        if (target.equals(chosen)) return;
        chosen = target; seek();
    }
    boolean first(LivingEntity target) { return !prey.isEmpty() && prey.getFirst().equals(target); }
    /** The one most of them are after, as soon as three of them have arrived there. Null otherwise. */
    LivingEntity mobbed() {
        LivingEntity first = prey.isEmpty() || busy() ? null : prey.getFirst();
        if (first == null || first.isDead() || !first.isValid()) return null;
        double reach = first.getWidth() / 2 + 2.2;
        return birds.stream().filter(bird -> flatGap(bird, first.getLocation()) < reach).limit(3).count() == 3 ? first : null;
    }
    void forget(LivingEntity target) {
        pecks.remove(target);
        if (target.equals(chosen)) chosen = null;
        if (target.equals(struck)) struck = null;
        if (prey.contains(target)) prey = prey.stream().filter(other -> !other.equals(target)).toList();
    }

    void visit(LivingEntity one) { guest = one; }
    void leave(LivingEntity one) { if (one.equals(guest)) guest = null; }
    /** Chicks for a game, as many as there are up to this number. Each keeps to its place until it is released. */
    List<Bird> lend(int count, IntFunction<com.customrpg.vfx.VfxMath.V> places) {
        List<Bird> lent = birds.stream().filter(bird -> !bird.hen && !bird.lent()).limit(count).toList();
        for (int i = 0; i < lent.size(); i++) { int index = i; lent.get(i).place = () -> places.apply(index); lent.get(i).body().setInvisible(true); }
        return lent;
    }

    void tick(long tick) {
        now = tick;
        track();
        if (drill != null && now >= drillEnds) drill = null;
        if (now % 10 == 0) seek();
        int[] attackers = new int[3];
        for (int i = 0; i < birds.size(); i++) {
            Bird bird = birds.get(i);
            if (bird.lent()) { bird.summon.target = null; keepUp(bird); continue; }
            if (drill != null && drill.move(bird, i)) { bird.summon.target = null; continue; }
            if (guest != null && i < 2) { bird.summon.target = null; if (flatGap(bird, guest.getLocation()) > 1.7) walk(bird, guest.getLocation(), 1.4); else nibble(bird); continue; }
            // Three of five go for the first choice, the others keep its neighbours busy.
            int choice = prey.isEmpty() ? -1 : i % 5 < 3 ? 0 : Math.min(i % 5 - 2, prey.size() - 1);
            LivingEntity target = choice < 0 ? null : prey.get(choice);
            if (target != null && (target.isDead() || !target.isValid())) target = null;
            bird.summon.target = target;
            if (target == null) rest(bird, i); else surround(bird, target, attackers[choice]++);
        }
    }

    private void seek() {
        prey = birds.isEmpty() ? List.of() : targeting.around(owner, owner.getLocation(), SIGHT, 6).stream()
                .filter(t -> !family.test(t)).sorted(Comparator.comparingInt(t -> rampage != null && t.equals(chosen) ? 0 : yolks.count(owner, t) > 0 ? 1 : t.equals(struck) ? 2 : 3)).limit(3).toList();
    }

    // ---- by themselves

    /** The way the owner came, newest place first. */
    private void track() {
        Location at = owner.getLocation();
        if (!trail.isEmpty()) {
            double gap = trail.getFirst().getWorld().equals(at.getWorld()) ? trail.getFirst().distanceSquared(at) : 999;
            if (gap < STEP * STEP) return;
            if (gap > 36) trail.clear();
        }
        trail.addFirst(at); moved = now;
        if (trail.size() > TRAIL) trail.removeLast();
    }
    private void rest(Bird bird, int index) {
        if (now - moved > PATIENCE) { stroll(bird); return; }
        int columns = Math.min(4, 2 + birds.size() / 13), row = 2 + index / columns;
        int known = Math.min(row, trail.size() - 1);
        Location at = trail.get(known).clone();
        Vector back = known == 0 ? Targeting.flat(owner).multiply(-1) : trail.get(known).toVector().subtract(trail.get(known - 1).toVector()).setY(0);
        back = back.lengthSquared() < 1e-4 ? Targeting.flat(owner).multiply(-1) : back.normalize();
        at.add(back.clone().multiply((row - known) * STEP)).add(new Vector(back.getZ(), 0, -back.getX()).multiply((index % columns - (columns - 1) / 2.0) * .7));
        double gap = bird.body().getLocation().distance(at);
        if (gap > .55) walk(bird, at, Math.clamp(.9 + gap * .18, 1, 1.75));
    }
    /** Nothing to do: everybody scratches around behind the owner. */
    private void stroll(Bird bird) {
        if (bird.spot == null || now >= bird.nextSpot) {
            long seed = now * 31 + bird.rhythm;
            double angle = Math.PI + VfxShapes.jitter(seed, 0) * 2.1, far = 1.7 + 2.4 * VfxShapes.noise(seed, 1);
            Vector ahead = Targeting.flat(owner);
            bird.spot = owner.getLocation().add(ahead.rotateAroundY(angle).multiply(far));
            bird.nextSpot = now + 60 + (long) (90 * VfxShapes.noise(seed, 2));
        }
        if (flatGap(bird, bird.spot) > .6) walk(bird, bird.spot, 1); else nibble(bird);
    }
    /** Places on the far side and the flanks of a target, so that nobody stands in the owner's line of fire. */
    private void surround(Bird bird, LivingEntity target, int place) {
        Vector away = target.getLocation().toVector().subtract(owner.getLocation().toVector()).setY(0);
        away = away.lengthSquared() < 1e-4 ? Targeting.flat(owner) : away.normalize();
        double side = (place % 2 == 0 ? 1 : -1) * ((place + 1) / 2 * .42 + .2);
        double far = target.getWidth() / 2 + .5 + (place % 3) * .3;
        Location at = target.getLocation().add(away.rotateAroundY(Math.clamp(side, -2.2, 2.2)).multiply(far));
        // In a rampage nobody has the patience to walk.
        if (rampage != null && flatGap(bird, at) > 1.6) leap(bird, at, .3, 9);
        else if (flatGap(bird, at) > .7) walk(bird, at, rampage != null ? 2.1 : 1.6);
    }

    // ---- when a skill needs them

    private void drill(int ticks, Drill move) { drill = move; drillEnds = now + ticks; for (Bird bird : birds) { bird.nextPath = bird.nextSpot = 0; bird.spot = null; } }
    void dismissDrill() { drill = null; }
    /** Everybody runs to a circle of food and pecks at whatever is on it. */
    void dine(Location middle, double radius, int ticks) {
        drill(ticks, (bird, index) -> {
            if (bird.spot == null || now >= bird.nextSpot) {
                long seed = now * 17 + bird.rhythm;
                bird.spot = middle.clone().add(new Vector(0, 0, radius * Math.sqrt(VfxShapes.noise(seed, 0)) * .95).rotateAroundY(VfxShapes.noise(seed, 1) * Math.PI * 2));
                bird.nextSpot = now + 14 + bird.rhythm % 11;
            }
            if (flatGap(bird, bird.spot) > 3) walk(bird, bird.spot, 1.8);
            else if (flatGap(bird, bird.spot) > .5) leap(bird, bird.spot, .26, 8);
            else nibble(bird);
            return true;
        });
    }
    /** A ring of onlookers around something that may move. */
    void watch(Supplier<Location> middle, double radius, int ticks) {
        drill(ticks, (bird, index) -> {
            Location center = middle.get();
            double far = radius + index % 2 * .8;
            Location at = center.clone().add(new Vector(0, 0, far).rotateAroundY(Math.PI * 2 * (index + .5) / Math.max(1, birds.size())));
            if (flatGap(bird, at) > .8) { walk(bird, at, 1.8); return true; }
            bird.body().lookAt(center);
            if (now >= bird.nextHop) { bird.nextHop = now + 11 + bird.rhythm % 9; bird.body().setVelocity(new Vector(0, .3, 0)); }
            return true;
        });
    }
    /** The flock runs along a road behind the vanguard and is thrown into the air where it ends. */
    void charge(List<Location> road, Vector way, int gather, double speed) {
        int start = (int) now, last = road.size() - 1, arrive = gather + (int) Math.ceil(last * ROAD / speed);
        Vector side = new Vector(way.getZ(), 0, -way.getX());
        drill(arrive + 26, (bird, index) -> {
            int t = (int) now - start, row = index / 4;
            double lane = (index % 4 - 1.5) * .8;
            if (t < gather) {
                Location at = road.getFirst().clone().subtract(way.clone().multiply(.8 + row * .7)).add(side.clone().multiply(lane));
                if (flatGap(bird, at) > .6) walk(bird, at, 2); else nibble(bird);
                return true;
            }
            if (t < arrive + row) {
                double done = Math.max(0, (t - gather) * speed - row * .6);
                Location at = road.get((int) Math.clamp(Math.round(done / ROAD), 0, last)).clone().add(side.clone().multiply(lane));
                Vector gap = at.toVector().subtract(bird.body().getLocation().toVector()).setY(0).multiply(.35).add(way.clone().multiply(speed));
                if (gap.length() > 1.3) gap.normalize().multiply(1.3);
                bird.body().setVelocity(gap.setY(now % 6 == bird.rhythm % 6 ? .18 : -.1));
                return true;
            }
            if (t == arrive + row) bird.body().setVelocity(way.clone().multiply(.22 + .1 * (bird.rhythm % 3)).add(side.clone().multiply(lane * .3)).setY(.5 + .06 * (bird.rhythm % 5)));
            return true;
        });
    }
    /** Everybody pushes from below while the owner is carried. */
    void carry(int ticks) {
        drill(ticks, (bird, index) -> {
            double angle = Math.PI * 2 * index / Math.max(1, birds.size());
            Vector gap = owner.getLocation().add(new Vector(0, .15, .55 + index % 3 * .3).rotateAroundY(angle)).toVector().subtract(bird.body().getLocation().toVector()).multiply(.6);
            if (gap.length() > 1.5) gap.normalize().multiply(1.5);
            bird.body().setVelocity(gap);
            return true;
        });
    }

    // ---- moving one bird

    private void keepUp(Bird bird) {
        var place = bird.place.get();
        Vector gap = new Vector(place.x(), place.y(), place.z()).subtract(bird.body().getLocation().toVector()).multiply(.5);
        if (gap.length() > 1.3) gap.normalize().multiply(1.3);
        bird.body().setVelocity(gap);
    }

    private double flatGap(Bird bird, Location at) {
        Location here = bird.body().getLocation();
        return Math.hypot(here.getX() - at.getX(), here.getZ() - at.getZ());
    }
    private void walk(Bird bird, Location to, double speed) {
        // The shared clock stops idle summons near their owner, so a lost path is asked for again soon.
        if (now < bird.nextPath && (now < bird.nextPath - 4 || bird.body().getPathfinder().hasPath())) return;
        bird.nextPath = now + 7;
        bird.body().getPathfinder().moveTo(to, speed);
    }
    private void leap(Bird bird, Location to, double lift, int every) {
        if (now < bird.nextHop) return;
        bird.nextHop = now + every;
        Vector gap = to.toVector().subtract(bird.body().getLocation().toVector()).setY(0);
        double far = gap.length();
        if (far < .05) return;
        bird.body().setVelocity(gap.multiply(Math.clamp(far / 5.5, .1, .6) / far).setY(lift));
    }
    /** The little jump at a target that goes with a peck. */
    void pounce(Bird bird, LivingEntity target) {
        Vector gap = target.getLocation().toVector().subtract(bird.body().getLocation().toVector()).setY(0);
        if (gap.lengthSquared() > .01) bird.body().setVelocity(gap.normalize().multiply(.2).setY(.24));
    }
    /** Head down, head up. */
    private void nibble(Bird bird) {
        if ((now + bird.rhythm) % 9 >= 4) return;
        Location at = bird.body().getLocation();
        bird.body().lookAt(at.clone().add(at.getDirection().setY(0).multiply(.4)).subtract(0, .6, 0));
    }
}
