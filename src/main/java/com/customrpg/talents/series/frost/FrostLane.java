package com.customrpg.talents.series.frost;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.talents.series.frost.Ice.*;
import static com.customrpg.vfx.VfxShapes.*;

/** A lane of ice over the ground. Friends run on it, enemies slide to its end and sit down hard, and light that runs along it finds everybody on it. */
final class FrostLane {
    static final double HALF = 1.5;
    /** Blocks laid per tick, the most a step may be high, and how much of a ray must run above the ice. */
    private static final double LAY = 1.5, STEP = 1.1, ALONG = 5;
    /** Blocks between two layers of frost, and ticks until somebody too heavy to slide falls over. */
    private static final int EVERY = 2, WOBBLE = 12;
    /** One block of the lane: how high its ground is above the start, and how far the ice reaches to either side. */
    record Piece(double high, double left, double right) {}
    private static final class Rider {
        final boolean heavy; double frosted, last, high; int age, stuck; boolean fell;
        Rider(boolean heavy, double at, double high) { this.heavy = heavy; frosted = last = at; this.high = high; }
    }

    private final FrostSeries series; private final Targeting targeting; private final Controls controls;
    private final Location start; private final Vector way, side; private final List<Piece> pieces; private View view;
    private final Map<UUID, Rider> riders = new HashMap<>(); private final Set<UUID> paid = new HashSet<>();

    private FrostLane(FrostSeries series, TalentRuntimes hub, Location start, Vector way, List<Piece> pieces) {
        this.series = series; targeting = hub.targeting(); controls = hub.controls();
        this.start = start; this.way = way; side = new Vector(way.getZ(), 0, -way.getX()); this.pieces = pieces;
    }
    /** Finds the ground for a lane from these feet. Null when there is no room for one. */
    static FrostLane lay(FrostSeries series, TalentRuntimes hub, Location start, Vector way, int length) {
        Targeting targeting = hub.targeting(); Vector side = new Vector(way.getZ(), 0, -way.getX());
        List<Piece> pieces = new ArrayList<>(); Location last = start;
        for (int i = 0; i < length; i++) {
            Location at = start.clone().add(way.clone().multiply(i + .5)); at.setY(last.getY());
            at = targeting.ground(at, 1, 3);
            if (at == null || Math.abs(at.getY() - last.getY()) > STEP || targeting.protectedAt(at) || at.getBlock().isLiquid() || !targeting.clear(last.clone().add(0, 1.15, 0), at.clone().add(0, 1.15, 0))) break;
            pieces.add(new Piece(at.getY() - start.getY(), room(targeting, at, side), room(targeting, at, side.clone().multiply(-1))));
            last = at;
        }
        return pieces.size() < 3 ? null : new FrostLane(series, hub, start, way, pieces);
    }
    private static double room(Targeting targeting, Location middle, Vector side) {
        Location beside = targeting.ground(middle.clone().add(side.clone().multiply(1.1)), 1, 2);
        return beside != null && Math.abs(beside.getY() - middle.getY()) < .6 ? HALF : .6;
    }
    private static V v(Vector vector) { return new V(vector.getX(), vector.getY(), vector.getZ()); }
    View show(Anchor anchor, int ticks) { return view = new View(anchor, v(way), pieces, ticks); }
    private Location middle() { return point(pieces.size() / 2.0); }
    private Location point(double far) { return start.clone().add(way.clone().multiply(far)).add(0, piece(far).high, 0); }
    private Piece piece(double far) { return pieces.get(Math.clamp((int) far, 0, pieces.size() - 1)); }
    private double far(Location at) { return at.clone().subtract(start).toVector().dot(way); }
    private double aside(Location at) { return at.clone().subtract(start).toVector().dot(side); }
    private V local(Location at) { return new V(aside(at), at.getY() - start.getY(), far(at)); }
    /** Whether a place is above ice that has been laid already, no higher than this. */
    private boolean above(Location at, double low, double high) {
        double far = far(at), aside = aside(at);
        if (far < -.3 || far > Math.min(pieces.size(), view.laid) + .3) return false;
        Piece piece = piece(far); double up = at.getY() - start.getY() - piece.high;
        return aside <= piece.left + .2 && -aside <= piece.right + .2 && up >= low && up <= high;
    }
    private boolean on(Location at) { return above(at, -1.2, 1.3); }
    private List<LivingEntity> near(Player source) { return targeting.around(source, middle(), pieces.size() / 2.0 + 2, 6); }
    /** Everybody on the lane, when enough of this ray runs along above it. */
    List<LivingEntity> lit(Player source, Location from, Vector way, double length) {
        int above = 0;
        for (double d = 0; d <= length; d += .5) if (above(from.clone().add(way.clone().multiply(d)), -.3, 2.6)) above++;
        if (above * .5 < ALONG) return null;
        view.shine();
        return near(source).stream().filter(target -> on(target.getLocation())).toList();
    }

    void tick(Cast cast, int age) {
        view.laid = age * LAY; view.wakes.clear();
        if (age % 4 == 0) for (Player friend : targeting.allies(cast.source, middle(), pieces.size() / 2.0 + 3)) if (on(friend.getLocation())) series.quicken(cast, friend, cast.value("speed"), 10);
        List<LivingEntity> near = near(cast.source);
        for (LivingEntity target : near) {
            Location at = target.getLocation(); double far = far(at);
            // Whoever has just sat down at the end, or comes from there, stands behind the ice.
            if (!riders.containsKey(target.getUniqueId()) && far < pieces.size() - 1.5 && on(at)) { riders.put(target.getUniqueId(), new Rider(controls.boss(target), far, at.getY())); view.slip(local(at)); }
        }
        riders.keySet().removeIf(id -> near.stream().noneMatch(target -> target.getUniqueId().equals(id)));
        for (LivingEntity target : near) { Rider rider = riders.get(target.getUniqueId()); if (rider != null && !ride(cast, target, rider)) riders.remove(target.getUniqueId()); }
    }
    /** One tick on the ice. False when this ride is over. */
    private boolean ride(Cast cast, LivingEntity target, Rider rider) {
        Location at = target.getLocation(); double far = far(at);
        if (!on(at)) return false;
        rider.age++;
        if (rider.heavy) {
            if (rider.age % 40 == WOBBLE) { if (rider.fell) series.chill(cast, target, 1); else { rider.fell = true; sit(cast, target); } }
            return true;
        }
        if (far - rider.frosted >= EVERY) { rider.frosted += EVERY; series.chill(cast, target, 1); }
        // On his way up a step he does not get ahead either.
        rider.stuck = far - rider.last < .04 && at.getY() - rider.high < .04 ? rider.stuck + 1 : 0; rider.last = far; rider.high = at.getY();
        if (far >= pieces.size() - .7 || rider.age > 4 && rider.stuck >= 4) { sit(cast, target); return false; }
        double pace = Math.min(.62, .18 + .05 * rider.age), climb = piece(far + 1).high - (at.getY() - start.getY());
        Vector slide = way.clone().multiply(pace).add(side.clone().multiply(-.08 * aside(at)));
        controls.push(target, slide.setY(climb > .05 ? .42 : Math.min(.1, target.getVelocity().getY())));
        view.wakes.add(local(at));
        return true;
    }
    private void sit(Cast cast, LivingEntity target) {
        // Everybody stops here every time, or he would shoot out over an edge; it hurts only once.
        if (!controls.boss(target)) target.setVelocity(new Vector(0, -.1, 0));
        if (!paid.add(target.getUniqueId())) return;
        view.thud(local(target.getLocation()));
        controls.stun(cast.source, target, cast.ticks("hold"));
        series.wound(cast, target, cast.power() * (paid.size() == 1 ? 1 : SeriesRuntime.SECONDARY), 0);
    }

    // ---- how it looks

    /** A run for sledges: polished ice between two banks of snow, gleams that show where it carries, and a wall of snow at its end. All places are local, +z along the lane. */
    static final class View extends TrackedEffect {
        private static final int CLOSE = 12, SHINE = 7;
        private record Run(int from, int length, Piece piece) {}
        private static final class Thud { final V at; final boolean small; int born = -1; Thud(V at, boolean small) { this.at = at; this.small = small; } }
        private final V way; private final List<Piece> pieces; private final List<Run> runs = new ArrayList<>(); private final Deque<Thud> thuds = new ArrayDeque<>();
        /** How much is there already, and where somebody is sliding right now. The combat clock keeps both. */
        double laid; final List<V> wakes = new ArrayList<>();
        private boolean lit; private int shone = -SHINE;
        View(Anchor anchor, V way, List<Piece> pieces, int ticks) {
            super(anchor, ticks + CLOSE, CLOSE); this.way = way; this.pieces = pieces;
            for (int i = 0, from = 0; i <= pieces.size(); i++)
                if (i == pieces.size() || i - from >= 4 || !pieces.get(i).equals(pieces.get(from))) { runs.add(new Run(from, i - from, pieces.get(from))); from = i; }
        }
        void shine() { lit = true; }
        void slip(V at) { add(new Thud(at, true)); }
        void thud(V at) { add(new Thud(at, false)); }
        private void add(Thud thud) { if (thuds.size() >= 4) thuds.removeFirst(); thuds.add(thud); }
        @Override public V direction() { return way; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        private double high(double far) { return pieces.get(Math.clamp((int) far, 0, pieces.size() - 1)).high; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (lit) { lit = false; shone = age; }
            double bright = 1 - span(age - shone, 0, SHINE); int size = pieces.size();
            for (int i = 0; i < runs.size(); i++) {
                Run run = runs.get(i); double born = run.from / LAY, end = run.from / (double) size * .5;
                double up = pop(span(age, born, born + 5)) * (1 - in(span(closing, end, end + .5)));
                if (up < .04) continue;
                double wide = run.piece.left + run.piece.right, middle = (run.piece.left - run.piece.right) / 2, z = run.from + run.length / 2.0, y = run.piece.high;
                c.model(i * 4, bright > .3 ? CLEAR : i % 2 == 0 ? ICE : PACKED, new V(middle, y + .02, z), new V(wide * up, .06, run.length), Quat.IDENTITY);
                if (runs.size() <= 7) c.model(i * 4 + 1, bright > 0 ? SNOW : BLUE, new V(middle + .22 * jitter(c.seed(), i + 70), y + .035, z), new V((wide * (.24 + .14 * noise(c.seed(), i + 80)) + 1.2 * bright) * up, .06, run.length), Quat.axis(V.UP, .05 * jitter(c.seed(), i + 90)));
                for (int k = 0; k < 2; k++) {
                    double hand = k == 0 ? 1 : -1, reach = k == 0 ? run.piece.left : run.piece.right;
                    c.model(i * 4 + 2 + k, SNOW, new V(hand * (reach + .08 * jitter(c.seed(), i * 2 + k)), y + .13 * up, z), new V((.42 + .2 * noise(c.seed(), i * 2 + k + 9)) * up, (.26 + .16 * noise(c.seed(), i * 2 + k + 30)) * up, run.length + .2), Quat.axis(V.UP, .035 * jitter(c.seed(), i * 2 + k + 50)).mul(Quat.axis(V.FORWARD, hand * -.6)));
                }
            }
            double last = high(size), wall = pop(span(age, size / LAY, size / LAY + 7)) * (1 - in(span(closing, .5, 1)));
            // The bank at the end curls up toward whoever comes sliding.
            if (wall > .04) for (int k = 0; k < 3; k++) c.model(80 + k, k == 1 ? PACKED : SNOW, new V(0, last + new double[]{.14, .5, .98}[k] * wall, size + new double[]{.12, .42, .52}[k]), new V((3.5 - .35 * k) * wall, .3, .72 * wall), Quat.axis(new V(1, 0, 0), new double[]{-.45, -1.05, -1.6}[k]));
            double there = Math.min(size, laid);
            for (int k = 0; k < 2 && closing == 0 && there > 4; k++) {
                double z = (age * .42 + k * size / 2.0) % size, open = swell(z / size);
                if (z > there - .6 || open < .1) continue;
                for (int j = 0; j < 2; j++) { double hand = j == 0 ? 1 : -1; c.model(84 + k * 2 + j, SNOW, new V(hand * .32, high(z) + .075, z), new V(.09, .03, .95 * open), Quat.axis(V.UP, hand * -.75)); }
            }
            for (V wake : wakes) for (int k = 0; k < 2; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, new V(k == 0 ? 1 : -1, .55, -.5), .12), wake.add(new V(0, .1, 0)));
            int slot = 90;
            for (Thud thud : thuds) { if (thud.born < 0) { thud.born = age; sound(c, thud); } if (thud.small) continue; star(c, slot, thud.at, age - thud.born); slot += 7; }
            thuds.removeIf(thud -> age - thud.born > 16);
            if (age == 0) { c.sound(Layer.IMPACT, "block.glass.place", .8f, .6f); c.sound(Layer.IMPACT, "item.trident.riptide_1", .4f, 1.3f); c.sound(Layer.BODY, "block.powder_snow.place", 1f, .8f); }
            if (age < size / LAY) { V tip = new V(0, high(age * LAY) + .1, age * LAY); for (int k = 0; k < 6; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, new V(k - 2.5, 1.6, 1), .14), tip); if (age % 3 == 0) c.soundAt(Layer.BODY, tip, "block.amethyst_cluster.place", .6f, (float) (.8 + age * .05)); }
            if (age - shone == 0) c.soundAt(Layer.IMPACT, new V(0, .5, size / 2.0), "block.amethyst_block.resonate", .9f, 1.7f);
            if (closing > 0 && closing < .1) c.sound(Layer.DECORATION, "block.glass.break", .5f, .8f);
        }
        private static void sound(Canvas c, Thud thud) {
            if (thud.small) { c.soundAt(Layer.BODY, thud.at, "block.powder_snow.step", .9f, 1.6f); return; }
            c.soundAt(Layer.IMPACT, thud.at, "block.powder_snow.fall", 1f, .6f); c.soundAt(Layer.IMPACT, thud.at, "block.glass.break", .6f, .8f);
            for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SNOWFLAKE, VfxMath.polar(1, i * Math.PI / 6, .6), .18), thud.at.add(new V(0, .1, 0)));
        }
        /** 7 slots. Slabs of the ice he sat down on stand up around him. */
        private static void star(Canvas c, int slot, V at, int t) {
            double up = pop(span(t, 0, 4)) * (1 - in(span(t, 9, 16)));
            for (int i = 0; i < 7 && up > .05; i++) { double a = i * Math.PI * 2 / 7 + .2; c.model(slot + i, t < 2 ? SNOW : i % 2 == 0 ? BLUE : PACKED, at.add(VfxMath.polar(.55 + .3 * up, a, .16 * up)), new V(.5, .12, (.62 + .3 * noise(c.seed(), i)) * up), Quat.axis(V.UP, a).mul(Quat.axis(new V(1, 0, 0), -.65 * up))); }
        }
    }
}
