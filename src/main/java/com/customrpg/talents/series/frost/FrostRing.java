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

/** A closed rim of ice. Nothing happens inside and nothing outside; whoever crosses the line freezes, once. Rays that cross it are bent there. */
final class FrostRing {
    /** Ticks until the ring closes, how near to the line counts as standing on it at that moment, and how high it catches light. */
    static final int CLOSE = 20;
    private static final double LINE = .9, GLASS_HIGH = 2.2, WATCH = 7, HIGH = 4;
    private static final int BOSS = 60, PARTS = 10;

    private final FrostSeries series; private final Targeting targeting; private final Controls controls;
    private final Location middle; private final double radius; private final double[] ground = new double[PARTS]; private View view;
    /** Where everybody near was at the last tick, and who has paid already. */
    private final Map<UUID, Vector> seen = new HashMap<>(); private final Set<UUID> caught = new HashSet<>();
    private boolean closed;

    FrostRing(FrostSeries series, TalentRuntimes hub, Location middle, double radius) {
        this.series = series; targeting = hub.targeting(); controls = hub.controls(); this.middle = middle; this.radius = radius;
        for (int i = 0; i < PARTS; i++) {
            V out = VfxMath.polar(radius, angle(i), 0); Location floor = targeting.ground(middle.clone().add(out.x(), 0, out.z()), 2, 3);
            ground[i] = floor == null ? 0 : floor.getY() - middle.getY();
        }
    }
    View show(Anchor anchor, int ticks) { return view = new View(anchor, radius, ground, ticks); }
    private static double angle(int i) { return i * Math.PI * 2 / PARTS; }
    private static int part(double x, double z) { return Math.floorMod((int) Math.round(Math.atan2(x, z) / (Math.PI * 2 / PARTS)), PARTS); }
    private double off(Location at) { return Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()); }

    void tick(Cast cast, int age) {
        if (age < CLOSE) return;
        List<LivingEntity> near = targeting.around(cast.source, middle, radius + WATCH, HIGH);
        Set<UUID> here = new HashSet<>();
        for (LivingEntity target : near) {
            UUID id = target.getUniqueId(); Location at = target.getLocation(); Vector now = at.toVector(), before = seen.put(id, now);
            here.add(id);
            if (caught.contains(id)) continue;
            if (!closed ? Math.abs(off(at) - radius) <= LINE : before != null && crossed(before, now)) snap(cast, target);
        }
        seen.keySet().retainAll(here); closed = true;
    }
    /** From one side of the line to the other since the last tick, or across the whole ring at once. */
    private boolean crossed(Vector before, Vector now) {
        double x = before.getX() - middle.getX(), z = before.getZ() - middle.getZ(), dx = now.getX() - before.getX(), dz = now.getZ() - before.getZ(), length = dx * dx + dz * dz;
        if (length < 1e-9) return false;
        boolean inside = Math.hypot(x, z) < radius;
        if (inside != Math.hypot(x + dx, z + dz) < radius) return true;
        double t = Math.clamp(-(x * dx + z * dz) / length, 0, 1);
        return !inside && Math.hypot(x + dx * t, z + dz * t) < radius;
    }
    private void snap(Cast cast, LivingEntity target) {
        caught.add(target.getUniqueId());
        Location at = target.getLocation();
        view.snap(new V(at.getX() - middle.getX(), at.getY() - middle.getY(), at.getZ() - middle.getZ()), target.getWidth(), cast.ticks("hold"));
        // Before the frost, which would hold him as well and use up his patience.
        if (controls.boss(target)) controls.slow(cast.source, target, cast.value("slow"), BOSS); else controls.stun(cast.source, target, cast.ticks("hold"));
        series.wound(cast, target, cast.power() * (caught.size() == 1 ? 1 : SeriesRuntime.SECONDARY), 2);
    }
    /** Where a ray first crosses the rim, or null. */
    Location meets(Location from, Vector way, double length) {
        if (!closed || !from.getWorld().equals(middle.getWorld())) return null;
        double x = from.getX() - middle.getX(), z = from.getZ() - middle.getZ(), a = way.getX() * way.getX() + way.getZ() * way.getZ();
        if (a < 1e-6) return null;
        double b = x * way.getX() + z * way.getZ(), root = b * b - a * (x * x + z * z - radius * radius);
        if (root < 0) return null;
        for (double t : new double[]{(-b - Math.sqrt(root)) / a, (-b + Math.sqrt(root)) / a}) {
            if (t < .2 || t > length) continue;
            Location at = from.clone().add(way.clone().multiply(t)); double high = at.getY() - middle.getY() - ground[part(at.getX() - middle.getX(), at.getZ() - middle.getZ())];
            if (high >= -.2 && high <= GLASS_HIGH) return at;
        }
        return null;
    }
    void flash(Location at) { view.flash(part(at.getX() - middle.getX(), at.getZ() - middle.getZ())); }

    // ---- how it looks

    /** Two arms of frost run around the circle until they meet; then the rim snaps up. Where somebody crosses, it bites. Places are local, with the axes of the stage. */
    static final class View extends TrackedEffect {
        private static final int END = 12, HOLD = 5;
        private record Bite(V at, double width, int hold, int[] born) {}
        private final double radius; private final double[] ground; private final int[] lit = new int[PARTS]; private final boolean[] asked = new boolean[PARTS];
        private final Deque<Bite> bites = new ArrayDeque<>(); private int bitten;
        View(Anchor anchor, double radius, double[] ground, int ticks) { super(anchor, ticks + END, END); this.radius = radius; this.ground = ground; Arrays.fill(lit, -99); }
        void flash(int part) { asked[part] = true; }
        void snap(V at, double width, int hold) { if (bites.size() >= HOLD) bites.removeFirst(); bites.add(new Bite(at, width, hold, new int[]{-1})); flash(part(at.x(), at.z())); }
        @Override public V direction() { return null; }
        @Override public int modelBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double side = 2 * radius * Math.tan(Math.PI / PARTS), sink = in(closing);
            for (int i = 0; i < PARTS; i++) {
                if (asked[i]) { asked[i] = false; lit[i] = age; c.soundAt(Layer.BODY, place(i, .5), "block.amethyst_block.chime", .9f, 1.5f); }
                double a = angle(i), born = Math.min(i, PARTS - i) * 2, creep = out(span(age, born, born + 5)), up = pop(span(age, CLOSE - 1, CLOSE + 4)), flare = 1 - span(age - lit[i], 0, 9);
                if (creep < .05 || sink > .95) continue;
                boolean white = age >= CLOSE - 1 && age < CLOSE + 2 || flare > .4;
                c.model(i, white ? SNOW : i % 3 == 1 ? PACKED : ICE, place(i, .05 + .05 * up * (1 - sink)), new V(side * creep, .1 + .12 * up * (1 - sink), .34 + .3 * up * (.6 + noise(c.seed(), i + 60))), Quat.axis(V.UP, a));
                // A crown of cut shards, large and small, that points outward.
                double tall = ((i % 2 == 0 ? 1.8 : 1.1) + .5 * noise(c.seed(), i)) * (1 + .4 * flare) * up * (1 - sink);
                if (up > .05) blade(c, 12 + i * 2, white ? SNOW : i % 2 == 0 ? BLUE : PACKED, white ? SNOW : i % 2 == 0 ? BLUE : PACKED, VfxMath.polar(radius + .05, a + .16 * jitter(c.seed(), i + 20), ground[i] - .15),
                        VfxMath.polar(.36 + .2 * noise(c.seed(), i + 40), a + 1.1 * jitter(c.seed(), i + 50), 1), tall, i % 2 == 0 ? .58 : .42, .2, a + .5 * jitter(c.seed(), i + 30));
            }
            // Snow drifts along the line and shows it to whoever looks only at the ground.
            if (age > CLOSE && age % 3 == 0 && closing == 0) { double a = age * .11 + (c.seed() & 7); for (int k = 0; k < 2; k++) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SNOWFLAKE, VfxMath.polar(1, a + k * Math.PI + Math.PI / 2, .1), .09), VfxMath.polar(radius, a + k * Math.PI, .35 + ground[part(Math.sin(a + k * Math.PI), Math.cos(a + k * Math.PI))])); }
            for (int i = 0; i < 3 && age < CLOSE + 6; i++) { double open = pop(span(age, 2, 10)) * (1 - in(span(age, CLOSE, CLOSE + 6))); if (open > .05) c.model(36 + i, SNOW, new V(0, .03 + i * .004, 0), new V(.09, .03, 1.7 * open), Quat.axis(V.UP, i * Math.PI / 3 + age * .06)); }
            int slot = 40;
            for (Bite bite : bites) {
                if (bite.born[0] < 0) { bite.born[0] = age; if (bitten++ < 8) { c.soundAt(Layer.IMPACT, bite.at, "block.glass.place", .9f, .7f); c.soundAt(Layer.IMPACT, bite.at, "entity.player.hurt_freeze", .5f, .9f); } burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, bite.at.add(new V(0, .6, 0)), 10, .16); }
                int t = age - bite.born[0]; double grown = pop(span(t, 0, 3)) * (1 - in(span(t, bite.hold - 4, bite.hold + 4))) * (1 - sink);
                // Four teeth out of the ground close around him.
                for (int i = 0; i < 4 && grown > .05; i++) { double a = Math.PI / 4 + i * Math.PI / 2; column(c, slot + i, t < 2 ? SNOW : i % 2 == 0 ? BLUE : PACKED, bite.at.add(VfxMath.polar(bite.width * .5 + .55, a, -.15)), VfxMath.polar(-.42, a, 1), 1.35 * grown, .22, a + .4); }
                slot += 4;
            }
            bites.removeIf(bite -> age - bite.born[0] > bite.hold + 4);
            if (age < CLOSE) for (int k = -1; k <= 1; k += 2) { double a = k * Math.PI * Math.min(1, age / (double) (CLOSE - 4)); c.point(Layer.WARNING, Paint.of(ParticleKind.SNOWFLAKE), VfxMath.polar(radius, a, .3 + ground[part(Math.sin(a), Math.cos(a))])); c.point(Layer.WARNING, Paint.moving(ParticleKind.SNOWFLAKE, V.UP, .1), VfxMath.polar(radius, a, .1 + ground[part(Math.sin(a), Math.cos(a))])); }
            if (age == 0) { c.sound(Layer.WARNING, "block.amethyst_cluster.place", .9f, .6f); c.sound(Layer.WARNING, "entity.player.hurt_freeze", .4f, .6f); }
            if (age < CLOSE && age % 4 == 0) c.sound(Layer.WARNING, "block.glass.hit", .6f, .8f + age * .04f);
            if (age == CLOSE - 1) { for (int i = 0; i < 24; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SNOWFLAKE, new V(0, 1, 0), .16), VfxMath.polar(radius, i * Math.PI / 12, .2)); c.sound(Layer.IMPACT, "block.glass.place", 1f, .5f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .9f, .6f); c.sound(Layer.IMPACT, "block.beacon.activate", .4f, 1.8f); }
            if (closing > 0 && closing <= 1.0 / END + 1e-6) c.sound(Layer.BODY, "block.glass.break", .7f, .9f);
        }
        private V place(int i, double up) { return VfxMath.polar(radius, angle(i), ground[i] + up); }
    }
}
