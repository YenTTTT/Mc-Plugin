package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.Supplier;

import static com.customrpg.talents.series.dark.DarkVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The ultimate. A black sun comes up and a hem of darkness runs over the ground. Whoever it passes gives its shadow
 * away: all of them flow into one giant that lies in their middle and flinches at every blow. A pale line ends the
 * night. It starts where the sun goes down and cuts every thread it reaches.
 */
final class Night implements Effect {
    /** Ticks the dark needs to its edge, the sun needs to go down, the line of dawn needs to the other side, and the rest takes to vanish. */
    static final int RUN = 14, LEAD = 6, SWEEP = 16, REST = 12;
    private static final double TALL = 9.5, FEET = .45, R = 2.3;
    private static final Look GLEAM = Look.sheet(0x48EBDDFF);

    /** What the series tells the picture. All places are places in the world. */
    static final class Sky {
        final Anchor caster; final V start, ahead; final double radius, high;
        /** The middle of the giant, and the way up from the ground it lies on. */
        V heart, normal = V.UP;
        int left; boolean dawn;
        Sky(Anchor caster, V heart, V ahead, double radius, double high) { this.caster = caster; start = caster.at(); this.heart = heart; this.ahead = ahead.unit(); this.radius = radius; this.high = Math.clamp(high, 3, 11); }
        /** How far the dark has come. */
        double edge(int age) { return radius * Math.min(1, age / (double) RUN); }
        private double wide() { return radius + 3; }
        /** Where the line of dawn is, measured from the heart toward the setting sun. */
        double line(double dawn) { return wide() * (1 - 2 * (dawn - LEAD) / SWEEP); }
        /** Ticks after the end of the night until the line reaches a place. */
        int reached(V place) { return LEAD + (int) Math.round((1 - Math.clamp(place.sub(heart).dot(ahead) / wide(), -1, 1)) / 2 * SWEEP); }
    }

    private final Sky sky; private final Supplier<Web> webs; private final int duration; private final V side;
    private final Map<Web.Knot, Integer> caught = new HashMap<>();
    private int dawn = -1; private V base = V.ZERO, heart = V.ZERO;

    Night(Sky sky, Supplier<Web> webs, int ticks) { this.sky = sky; this.webs = webs; duration = ticks + LEAD + SWEEP + REST + 2; side = V.UP.cross(sky.ahead).unit(); }
    @Override public int duration() { return duration; }
    @Override public double extent() { return 32; }
    @Override public int modelBudget() { return 64; }
    @Override public V offset() { return sky.caster.offset(); }
    @Override public V direction() { return V.FORWARD; }
    @Override public boolean done(int age) { return sky.caster.ended() || dawn >= 0 && age - dawn > LEAD + SWEEP + REST; }

    @Override public void frame(int age, Canvas c) {
        if (sky.dawn && dawn < 0) dawn = age;
        base = sky.caster.at(); heart = sky.heart.sub(base);
        Web web = webs.get();
        int t = dawn < 0 ? -1 : age - dawn;
        double pain = 0;
        if (web != null) for (Web.Pulse pulse : web.pulses) pain = Math.max(pain, 1 - (web.now - pulse.born()) / 6.0);
        sun(c, age & ~1, t);
        V feet = giant(c, age & ~1, t, pain);
        if (age <= RUN + 3) hem(c, age);
        if (web != null) for (Web.Knot knot : web.knots) shadow(c, web, knot, age, feet);
        // The thread in the hand of whoever sewed them all.
        double held = out(span(age, 4, 12)) * (t < 0 ? 1 : 1 - in(span(t, LEAD, LEAD + 10)));
        if (held > .05) { strip(c, 30, INK, new V(0, .03, 0), feet.mul(held).add(new V(0, .03, 0)), .5, .02); thread(c, 31, THREAD, new V(0, .08, 0), feet.mul(held).add(new V(0, .07, 0)), .08); }
        if (t >= LEAD) morning(c, t);
        sounds(c, age, t);
    }
    private boolean far(V place) { return place.length() > 30; }

    /** 11 slots, 7 of them lasting. A black disc before a pale star. It swells with every heartbeat, and they come faster toward the end. */
    private void sun(Canvas c, int age, int t) {
        double up = pop(span(age, 0, RUN + 2)), down = t < 0 ? 0 : in(span(t, 0, LEAD)), beat = t < 0 ? Math.exp(-since() * .25) : 1, total = age <= RUN ? 0 : Math.exp(-(age - RUN) * .16);
        if (down >= 1) return;
        double size = Math.min(R, sky.high * .24);
        V at = heart.add(sky.ahead.mul(12 - 4 * up + 6 * down)).add(new V(0, -size + (sky.high + size) * up * (1 - down), 0));
        if (far(at)) at = at.unit().mul(30);
        Quat plane = Quat.look(sky.ahead.mul(-1).sub(new V(0, .35, 0)), V.UP);
        for (int i = 0; i < 4; i++) c.model(i, INK, at, new V(size * 2, size * 2 * Math.tan(Math.PI / 8), .3), plane.mul(Quat.axis(V.FORWARD, i * Math.PI / 4)));
        for (int i = 0; i < 3; i++) c.model(4 + i, i == 1 ? THREAD : HOT, at, new V(1, 1, i == 1 ? .1 : .14).scale(new V(size * (1.95 + .16 * beat + .6 * total), size * (1.95 + .16 * beat + .6 * total), 1)), plane.mul(Quat.axis(V.FORWARD, i * Math.PI / 6 + age * .008)));
        for (int i = 0; i < 4 && total > .12; i++) {
            V way = plane.rotate(new V(Math.cos(i * Math.PI / 2), Math.sin(i * Math.PI / 2), 0));
            c.beam(7 + i, i % 2 == 0 ? HOT : THREAD, at.add(way.mul(size * 1.3)), at.add(way.mul(size * (1.35 + (i % 2 == 0 ? 2.6 : 1.3) * total))), .12 * total + .02);
        }
    }
    /** Ticks since the last heartbeat. */
    private int since() { int pace = sky.left <= 60 ? 20 : 40; return (pace - sky.left % pace) % pace; }

    /** 12 slots. The one shadow of them all. The dawn chases it back into its feet. Returns where they are. */
    private V giant(Canvas c, int age, int t, double pain) {
        Quat plane = Quat.look(sky.normal, sky.ahead); V along = plane.rotate(V.UP);
        double grown = pop(span(age, 5, RUN + 4)), rest = t < 0 ? 1 : Math.clamp((sky.line(t) / TALL + FEET), 0, 1), flinch = pain * Math.sin(age * 1.7);
        V feet = heart.sub(along.mul(TALL * FEET)).add(sky.normal.mul(.045));
        if (grown * rest < .03) return feet;
        Puppet p = new Puppet(c, 16, feet, plane, TALL * .95 * Math.min(1, grown) * (.5 + .5 * rest), TALL * grown * rest);
        p.thick = .03; p.edge = pain > .3 ? .15 : .09; p.rim = pain > .3 ? HOT : SEAM;
        double sway = .09 * Math.sin(age * .09), nod = .15 * Math.sin(age * .07) + .35 * flinch;
        // A pointed hood, a trunk, a coat that falls open, and arms far too long.
        V tip = VfxMath.rotate(new V(-Math.sin(nod), Math.cos(nod), 0), V.FORWARD, Math.PI / 4).mul(.1), hood = new V(-.13 * Math.sin(nod), .75 + .13 * Math.cos(nod), 0);
        p.piece(hood.x() - tip.x(), hood.y() - tip.y(), hood.x() + tip.x(), hood.y() + tip.y(), .2, true);
        p.piece(0, .33, 0, .78, .25, true);
        for (int s = -1; s <= 1; s += 2) {
            p.piece(s * .06, .46, s * (.17 + .02 * Math.sin(age * .1 + s)), 0, .16, true);
            p.limb(new V(s * .1, .73, 0), s * (1.95 + s * sway + .5 * flinch * s), .5, .085, true);
        }
        return feet;
    }

    /** 18 slots. The dark comes as torn black cloth that is pulled outward over the ground, its edge thrown up. */
    private void hem(Canvas c, int age) {
        double r = Math.max(.8, sky.edge(age)), fade = in(span(age, RUN - 3, RUN + 3));
        V middle = sky.start.sub(base);
        for (int i = 0; i < 12 && fade < .95; i++) {
            double a = i * Math.PI / 6 + .13 * jitter(c.seed(), i), lead = i % 2 == 0 ? 0 : -.09 * r - .6 * noise(c.seed(), i), deep = Math.min(r * .8, i % 2 == 0 ? 5.5 : 4) * (1 - fade), lift = (.16 + .1 * Math.sin(age * .9 + i * 2)) * (1 - fade);
            V out = VfxMath.polar(1, a, 0), way = out.add(new V(0, lift, 0)).unit(), tip = middle.add(out.mul(r + lead)).add(new V(0, .06 + .004 * i + deep * lift, 0));
            c.model(32 + i, INK, tip.sub(way.mul(deep / 2)), new V(r * (i % 2 == 0 ? .57 : .5), .06, deep), Quat.look(way));
            if (i % 2 == 0 && age <= RUN) dash(c, 44 + i / 2, HOT, tip, V.UP.cross(out), r * .5, .1);
        }
        if (age <= RUN) for (int i = 0; i < 20; i++) c.point(Layer.BODY, i % 3 == 0 ? Paint.dust(0x7A3FD0, 1.4f) : Paint.of(ParticleKind.LARGE_SMOKE), middle.add(VfxMath.polar(r, i * Math.PI / 10 + age, .3)));
    }

    /** Up to 7 slots, 3 in a crowd. A frame of thread around an enemy, so that it stands out of the dark, and its shadow on the way to the giant. */
    private void shadow(Canvas c, Web web, Web.Knot k, int age, V feet) {
        V at = k.at.sub(base);
        if (age < RUN + 2 && k.at.sub(sky.start).length() > sky.edge(age) + 1 || far(at)) return;
        int t = age - caught.computeIfAbsent(k, key -> age), own = 60 + k.place * 8;
        boolean crowd = web.knots.size() > 6, hurt = k.wounded < 4;
        double sewn = pop(span(t, 0, 7)), torn = k.holds() ? 0 : out(span(k.loose, 0, Web.FADE)), wide = (k.width + (crowd ? .45 : .75)) * sewn * (1 - torn), glow = 0;
        for (Web.Pulse pulse : web.pulses) if (pulse.from() == k || pulse.to() == k) glow = Math.max(glow, 1 - (web.now - pulse.born()) / 5.0);
        V up = new V(0, .075 + .006 * (k.place % 5), 0), from = at.lerp(heart, torn).add(up).add(new V(0, 1.6 * swell(torn), 0)), to = at.lerp(heart.add(sky.normal.mul(.1)), out(span(t, 1, 9))).add(up);
        if (to.sub(from).length() > .3) {
            strip(c, own, INK, from, to, Math.clamp(k.width, .5, 1.6) * (1 - torn), .02);
            thread(c, own + 1, glow > .1 || t < 6 || torn > 0 ? HOT : THREAD, from.add(new V(0, .04 + .12 * glow, 0)), to.add(new V(0, .04, 0)), .05 + .09 * Math.max(0, glow));
        }
        // Many enemies leave the models to the sun when it comes up and goes down.
        if (wide > .1 && (!crowd || age > RUN + 3 && dawn < 0)) {
            Quat turn = Quat.axis(V.UP, k.seed % 7 * .2);
            c.model(own + 2, hurt && !crowd ? HOT : THREAD, at.add(up), new V(wide, .03, wide), turn);
            if (!crowd) c.model(own + 3, INK, at.add(up).add(new V(0, .012, 0)), new V(wide * .84, .03, wide * .84), turn);
        }
        if (!crowd && !k.alone && torn < .9) {
            V body = k.feet.sub(base), across = V.UP.cross(body.length() < .5 ? sky.ahead : body.scale(new V(1, 0, 1))).unit().mul(k.width / 2 + .22), top = body.add(new V(0, k.height + .45, 0));
            double drawn = out(span(t, 2, 9));
            for (int s = -1; s <= 1; s += 2) {
                V foot = body.add(across.mul(s)).add(new V(0, .05, 0)), knee = body.add(across.mul(s * .9)).add(new V(0, k.height * .8, 0));
                c.beam(own + (s < 0 ? 4 : 5), hurt ? HOT : THREAD, foot.lerp(knee, torn), foot.lerp(knee, drawn), hurt ? .07 : .05);
            }
            c.model(own + 6, hurt ? HOT : THREAD, top.add(new V(0, 1.2 * torn, 0)), .16 * drawn * (1 - torn), Quat.axis(new V(1, 1, .4), .8 + age * .03));
        }
        if (t == 3 && k.holds()) c.sound(Layer.IMPACT, "block.tripwire.attach", .5f, 1.2f);
        if (k.loose == 1 && dawn >= 0) {
            c.sound(Layer.IMPACT, "entity.sheep.shear", .8f, .9f + .1f * (k.place % 6)); c.sound(Layer.BODY, "block.wool.break", .7f, .6f);
            for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + k.place, i).add(new V(0, .5, 0))), at.add(new V(0, k.height * .5, 0)));
        }
    }

    /** 19 slots. The first light: a bowed line over the whole field, with a gleam that stands on it. */
    private void morning(Canvas c, int t) {
        double open = pop(span(t, LEAD - 1, LEAD + 3)), gone = in(span(t, LEAD + SWEEP - 2, LEAD + SWEEP + 5)), at = sky.line(t), wide = sky.radius * open;
        if (gone >= 1) return;
        for (int i = 0; i < 9; i++) {
            double x = (i - 4) / 4.0; V spot = bow(x, at, wide);
            if (far(spot)) continue;
            V along = bow(x + .12, at, wide).sub(bow(x - .12, at, wide));
            dash(c, 32 + i, HOT, spot.add(new V(0, .1, 0)), along, wide * .27, .42 * (1 - gone));
            double tall = (.6 + 1.3 * noise(c.seed(), i)) * open * (1 - gone);
            c.beam(41 + i, i % 2 == 0 ? HOT : THREAD, spot, spot.add(new V(0, tall, 0)).add(sky.ahead.mul(-.6 * tall)), .07);
        }
        V middle = bow(0, at + 2.2, wide);
        if (!far(middle)) c.model(50, GLEAM, middle.add(sky.normal.mul(.06)), new V(Math.min(24, wide * 1.9), 4.4 * (1 - gone), 1), Quat.look(sky.normal, sky.ahead));
        for (int i = 0; i < 14; i++) { V spot = bow(jitter(c.seed() + t, i), at, wide); if (!far(spot)) c.point(Layer.BODY, i % 2 == 0 ? Paint.of(ParticleKind.END_ROD) : Paint.dust(PALE & 0xFFFFFF, 1.2f), spot.add(new V(0, .3, 0))); }
        if (t == LEAD + SWEEP / 2) c.shake(16);
    }
    private V bow(double x, double at, double wide) {
        V along = sky.ahead.sub(sky.normal.mul(sky.ahead.dot(sky.normal))), across = side.sub(sky.normal.mul(side.dot(sky.normal)));
        return heart.add(along.mul(at - 2.4 * x * x)).add(across.mul(x * wide));
    }

    private void sounds(Canvas c, int age, int t) {
        if (age == 0) { c.sound(Layer.WARNING, "block.bell.resonate", .8f, .5f); c.sound(Layer.BODY, "item.armor.equip_elytra", 1f, .5f); }
        if (age == RUN) { c.sound(Layer.IMPACT, "block.respawn_anchor.deplete", .6f, .5f); c.sound(Layer.IMPACT, "item.crossbow.loading_end", 1f, .5f); }
        if (t < 0 && age > RUN && since() == 0) c.sound(Layer.BODY, "entity.warden.heartbeat", .8f, sky.left <= 60 ? 1f : .7f);
        if (t == 0) c.sound(Layer.WARNING, "entity.phantom.swoop", .8f, .5f);
        if (t == LEAD) { c.sound(Layer.IMPACT, "block.bell.use", 1f, 1.3f); c.sound(Layer.IMPACT, "block.beacon.activate", .7f, 1.6f); }
    }
}
