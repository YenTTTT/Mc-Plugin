package com.customrpg.talents.series.sukuna;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Sukuna cuts first and lets the wound open later. A cut leaves a line on its victim and hides most of its power
 * behind it. Every new line lets the others sleep on; when no new one comes for a moment, or an opener lands, they
 * open in the same tick. A full body takes no new lines and does not wait, so nobody can put it off for ever.
 */
public final class SukunaSeries extends SeriesRuntime {
    /** Lines one body can carry, and ticks without a new line until all of them open. */
    static final int FULL = 7, DORMANT = 24;
    /** What a weapon hit hides behind its line, what a line is worth that jumps from a corpse, and what a full body adds. */
    private static final double TOUCH = .04, INHERITED = .08, WHOLE = 1.2;

    /** What sleeps in one body: its lines, and the power their cuts were given, by allowance. */
    private static final class Wound { int lines; final Map<DamagePool, Double> power = new EnumMap<>(DamagePool.class); }
    /** A reversal still running: wounds that open meanwhile close one of the caster's own. */
    private static final class Mending { final Cast cast; final long until; int left = FULL; Mending(Cast cast, long until) { this.cast = cast; this.until = until; } }
    /** What an opener adds for a body, by its place in the list and the lines it carried. */
    private interface Extra { double power(int index, int lines); }

    private final Map<UUID, Map<UUID, Wound>> wounds = new HashMap<>();
    /** Bodies whose time is up in this tick. They are collected first, so that one effect can show all of them. */
    private final Map<Player, List<LivingEntity>> ripe = new LinkedHashMap<>();
    private final Marks cuts = marks(new SukunaVfx.Sleeping()).onExpire((source, body) -> ripe.computeIfAbsent(source, key -> new ArrayList<>()).add(body));
    private final Map<UUID, Mending> mending = new HashMap<>();
    private final Map<UUID, Integer> rhythm = new HashMap<>();

    public SukunaSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.SUKUNA);
        active("sukuna_dismantle", this::dismantle).value("cuts", 1, 3).value("range", 8, 28);
        active("sukuna_cleave", this::cleave).value("range", 2.5, 6).value("lines", 1, FULL).value("most", 1, FULL);
        active("sukuna_flame", this::flame).value("range", 8, 26).value("radius", 2, 6);
        active("sukuna_pierce", this::pierce).value("range", 6, 18).value("lines", 1, FULL).value("seam", 1, 8);
        active("sukuna_rush", this::dash).value("distance", 3, 10).value("lines", 1, FULL);
        active("sukuna_reverse", this::reverse).value("heal", 0, .12).value("low", 0, .1).value("thread", 0, .02).value("window", 1, 10);
        active("sukuna_web", this::web).value("radius", 2, 7).value("lines", 1, FULL).value("hold", 1, 6);
        ultimate("sukuna_shrine", this::shrine).value("range", 8, 24).value("radius", 4, 9).value("duration", 3, 8);
        passive("sukuna_edge").value("every", 2, 10).value("bonus", 0, .3);
        passive("sukuna_spread").value("radius", 1, 8).value("lines", 1, FULL);
        passive("sukuna_ease").value("health", .1, .6).value("extra", 0, 3).value("refund", 0, 1);
    }

    // ---- cuts and wounds

    int lines(Player source, LivingEntity body) { return cuts.count(source, body); }
    /** Leaves lines on a body and hides k behind them. On a full body the same lines only go deeper. */
    private void lay(Cast cast, LivingEntity body, int lines, double k) {
        Player source = cast.source;
        if (!alive(cast) || !targeting.enemy(source, body)) return;
        if (lines(source, body) < FULL) {
            if (cuts.add(source, body, lines, FULL, DORMANT) == 0) { hit(cast, body, k); return; }
            for (LivingEntity other : cuts.targets(source)) if (lines(source, other) < FULL) sleep(source, other);
        }
        Wound wound = wounds.computeIfAbsent(source.getUniqueId(), id -> new HashMap<>()).computeIfAbsent(body.getUniqueId(), id -> new Wound());
        wound.lines = lines(source, body);
        if (k > 0) wound.power.merge(cast.pool, k, Double::sum);
    }
    /** Starts the wait of one body again without adding a line. */
    private void sleep(Player source, LivingEntity body) { cuts.add(source, body, 1, lines(source, body), DORMANT); }
    /** Nothing opens by itself for now, not even a full body. */
    private void hold(Player source) { cuts.targets(source).forEach(body -> sleep(source, body)); }
    private Wound take(Player source, LivingEntity body) {
        cuts.take(source, body);
        Map<UUID, Wound> own = wounds.get(source.getUniqueId());
        return own == null ? null : own.remove(body.getUniqueId());
    }
    /** Lines open deeper the more of them there are. */
    private double depth(Player source, int lines) { return Math.min(1, .65 + .05 * lines) * (lines < FULL ? 1 : WHOLE + passive(source, "sukuna_edge", "bonus", 0)); }

    /** Opens every line in these bodies in one instant, and hits each of them with what the opener adds. */
    private void open(Cast cast, List<LivingEntity> bodies, boolean burning, Extra extra) {
        Player source = cast.source;
        V origin = v(source.getLocation());
        Map<LivingEntity, Wound> opening = new LinkedHashMap<>();
        for (LivingEntity body : bodies) {
            Wound wound = take(source, body);
            if (targeting.enemy(source, body)) opening.put(body, wound == null ? new Wound() : wound);
        }
        // In a town the lines are simply gone.
        if (!alive(cast)) return;
        List<SukunaVfx.Site> sites = new ArrayList<>();
        int lines = 0;
        for (var entry : opening.entrySet()) if (entry.getValue().lines > 0) { sites.add(site(source, entry.getKey(), entry.getValue().lines, origin)); lines += entry.getValue().lines; }
        if (!sites.isEmpty()) show(cast, source.getLocation(), new Vector(0, 0, 1), new SukunaVfx.Opening(sites, burning, cast.ultimate() ? SukunaVfx.Opening.ROOM / 2 : SukunaVfx.Opening.ROOM),
                cast.ultimate() ? VisualStage.ULTIMATE : VisualStage.SKILL);
        int index = 0;
        for (var entry : opening.entrySet()) {
            LivingEntity body = entry.getKey(); Wound wound = entry.getValue();
            // One hit for each allowance, so that everything that opens counts as one blow.
            wound.power.replaceAll((pool, k) -> k * depth(source, wound.lines));
            wound.power.merge(cast.pool, extra.power(index++, wound.lines), Double::sum);
            wound.power.forEach((pool, k) -> hit(cast, body, k, pool));
            if (wound.lines >= FULL) controls.slow(source, body, .5, 20);
        }
        sew(source, lines, sites);
        opening.forEach((body, wound) -> { if (wound.lines > 0 && body.isDead()) spread(source, body); });
    }
    private SukunaVfx.Site site(Player source, LivingEntity body, int lines, V origin) {
        V feet = v(body.getLocation()), to = v(source.getLocation()).sub(feet), flat = new V(to.x(), 0, to.z());
        return new SukunaVfx.Site(feet.sub(origin), flat.length() < .3 ? SukunaVfx.BACK : flat.unit(), body.getWidth(), body.getHeight(), lines, body.getUniqueId().getLeastSignificantBits());
    }
    /** A death by opening cuts passes lines on to whoever stands near. */
    private void spread(Player source, LivingEntity corpse) {
        if (!knows(source, "sukuna_spread")) return;
        Cast cast = proc(source, "sukuna_spread");
        Location at = corpse.getLocation();
        List<LivingEntity> near = targeting.around(source, at, cast.value("radius"), 4);
        if (near.isEmpty()) return;
        V heart = v(at).add(new V(0, corpse.getHeight() * .55, 0));
        show(cast, at, new Vector(0, 0, 1), new SukunaVfx.Spread(heart.sub(v(at)), near.stream().map(body -> v(Targeting.chest(body)).sub(v(at))).toList()));
        later(cast, SukunaVfx.Spread.REACH, () -> { for (LivingEntity body : near) lay(cast, body, cast.count("lines"), INHERITED * cast.count("lines")); });
    }
    /** While a reversal runs, wounds that open on others close on the caster. */
    private void sew(Player source, int lines, List<SukunaVfx.Site> sites) {
        Mending own = mending.get(source.getUniqueId());
        if (own == null || own.until <= now() || own.left == 0 || lines == 0) return;
        int closed = Math.min(own.left, lines);
        own.left -= closed;
        heal(own.cast, source, own.cast.value("thread") * closed);
        show(own.cast, source.getLocation(), new Vector(0, 0, 1), new SukunaVfx.Threads(sites, closed));
    }

    /** With little health left the knife runs easily. */
    private boolean easy(Player source) { return source.getHealth() <= source.getMaxHealth() * passive(source, "sukuna_ease", "health", 0); }
    private int extra(Player source) { return easy(source) ? (int) passive(source, "sukuna_ease", "extra", 0) : 0; }
    /** The end of every cutting skill. The mana is charged after the cast, so it can only come back a tick later. */
    private boolean cutting(Cast cast) {
        if (easy(cast.source)) later(cast, 1, () -> mana(cast.source, cast.talent.mana() * passive(cast.source, "sukuna_ease", "refund", 0)));
        return true;
    }
    private static double share(int index) { return index == 0 ? 1 : SECONDARY; }

    // ---- skills

    private boolean dismantle(Cast cast) {
        LivingEntity body = targeting.aim(cast.source, cast.value("range"));
        if (body == null) return noTarget(cast.source);
        Location eye = cast.source.getEyeLocation();
        Vector way = Targeting.chest(body).toVector().subtract(eye.toVector());
        int times = cast.count("cuts"), flight = SukunaVfx.Dismantle.flight(way.length()), more = extra(cast.source);
        show(cast, eye, way, new SukunaVfx.Dismantle(way.length(), times));
        double k = cast.power() / times;
        for (int i = 0; i < times; i++) {
            int lines = i == 0 ? 1 + more : 1;
            later(cast, 1 + flight + i * SukunaVfx.Dismantle.GAP, () -> { hit(cast, body, k * .15); lay(cast, body, lines, k * .85); });
        }
        return cutting(cast);
    }
    private boolean cleave(Cast cast) {
        LivingEntity body = targeting.aim(cast.source, cast.value("range"));
        if (body == null) return noTarget(cast.source);
        int most = cast.count("most"), lines = Math.min(most, cast.count("lines") + asks(body)), more = extra(cast.source);
        Vector way = body.getLocation().toVector().subtract(cast.origin.toVector()).setY(0);
        Anchor board = follow(cast, body, 0);
        show(cast, body.getLocation(), way.lengthSquared() < .01 ? Targeting.flat(cast.source) : way, new SukunaVfx.Cleave(board, lines, body.getWidth(), body.getHeight()));
        later(cast, 1 + SukunaVfx.Cleave.CUT, () -> {
            board.end();
            hit(cast, body, cast.power() * .3);
            lay(cast, body, lines + more, cast.power() * .7 * lines / most);
        });
        return cutting(cast);
    }
    /** How much more of the knife a body asks for: one line for each quarter of its health that is gone, two for its size. */
    private int asks(LivingEntity body) {
        double lost = 1 - body.getHealth() / Math.max(1, body.getMaxHealth());
        return (int) (lost * 4) + (controls.boss(body) || body.getHeight() >= 2.6 || body.getWidth() >= 1.3 ? 2 : 0);
    }
    private boolean pierce(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        Location from = cast.origin.clone().add(0, SukunaVfx.Pierce.HEIGHT, 0);
        double length = targeting.reach(from, way, cast.value("range"));
        if (length < 2) return refuse(source, "前面被擋住了。");
        List<V> floor = new ArrayList<>();
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        for (double d = SukunaVfx.Pierce.START; d + 1 <= length; d += SukunaVfx.Pierce.SLAB) {
            Location step = targeting.ground(along(cast.origin, way, d + 1), 1, 3);
            if (step != null) floor.add(frame.local(v(step)));
        }
        int seam = cast.ticks("seam"), steps = (int) Math.ceil(length / SukunaVfx.Pierce.SPEED);
        show(cast, cast.origin, way, new SukunaVfx.Pierce(length, floor, seam));
        Set<LivingEntity> cut = new LinkedHashSet<>();
        int more = extra(source);
        // The edge takes a few ticks to fly its way and cuts whoever stands there when it passes.
        every(cast, 1 + SukunaVfx.Pierce.DRAW, 1, steps, i -> {
            double begin = i * SukunaVfx.Pierce.SPEED;
            for (LivingEntity body : targeting.along(source, along(from, way, begin), way, Math.min(SukunaVfx.Pierce.SPEED, length - begin), SukunaVfx.Pierce.HALF)) {
                if (cut.contains(body) || !targeting.clear(nearest(from, way, length, body), Targeting.chest(body))) continue;
                double k = cast.power() * share(cut.size());
                cut.add(body);
                hit(cast, body, k * .25); lay(cast, body, cast.count("lines") + more, k * .65);
            }
        });
        Set<LivingEntity> stepped = new HashSet<>();
        Location low = cast.origin.clone().add(0, .4, 0);
        every(cast, 1 + SukunaVfx.Pierce.DRAW + steps + 10, 4, Math.max(1, (seam - 10) / 4), i -> {
            for (LivingEntity body : targeting.along(source, low, way, length, .4)) if (stepped.add(body)) lay(cast, body, 1, cast.power() * .1 * share(stepped.size() - 1));
        });
        return cutting(cast);
    }
    private static Location along(Location from, Vector way, double distance) { return from.clone().add(way.clone().multiply(distance)); }
    /** The point of a line that is closest to a body. */
    private static Location nearest(Location from, Vector way, double length, LivingEntity body) {
        return along(from, way, Math.clamp(body.getLocation().toVector().subtract(from.toVector()).dot(way), 0, length));
    }
    private boolean dash(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        Set<LivingEntity> passed = new LinkedHashSet<>();
        Anchor runner = follow(cast, source, 0);
        int more = extra(source);
        boolean moved = rush(cast, way, cast.value("distance"), 4, at -> passed.addAll(targeting.around(source, at, 1.5, 2)), () -> {
            runner.end();
            Location stop = source.getLocation();
            passed.addAll(targeting.around(source, stop, 1.5, 2));
            // Nothing is to be seen until the runner has stood still for a moment.
            later(cast, SukunaVfx.Reveal.PAUSE, () -> reveal(cast, way, stop, List.copyOf(passed), more));
        });
        if (!moved) { runner.end(); return refuse(source, "前面被擋住了。"); }
        show(cast, cast.origin, way, new SukunaVfx.Streak(runner));
        return cutting(cast);
    }
    private void reveal(Cast cast, Vector way, Location stop, List<LivingEntity> passed, int more) {
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        List<V> met = passed.stream().filter(body -> targeting.enemy(cast.source, body)).map(body -> frame.local(v(Targeting.chest(body)))).toList();
        show(cast, cast.origin, way, new SukunaVfx.Reveal(Math.max(1, frame.local(v(stop)).z()), met));
        for (int i = 0; i < passed.size(); i++) {
            hit(cast, passed.get(i), cast.power() * .2 * share(i));
            lay(cast, passed.get(i), cast.count("lines") + more, cast.power() * .8 * share(i));
        }
    }
    private boolean web(Cast cast) {
        Player source = cast.source;
        Location floor = targeting.ground(cast.origin, 1, 2);
        if (floor == null) return refuse(source, "腳下沒有地面，手掌按不到。");
        double radius = cast.value("radius");
        int holds = cast.count("hold"), more = extra(source);
        show(cast, floor, Targeting.flat(source), new SukunaVfx.Web(radius, holds * 20));
        Set<LivingEntity> caught = new LinkedHashSet<>();
        // The cracks run outward, so whoever stands farther away falls later.
        every(cast, 1 + SukunaVfx.Web.PALM, 1, SukunaVfx.Web.RUN, i -> {
            for (LivingEntity body : targeting.around(source, floor, radius * (i + 1) / SukunaVfx.Web.RUN, 3)) if (caught.add(body)) {
                double k = cast.power() * share(caught.size() - 1);
                hit(cast, body, k * .25); lay(cast, body, cast.count("lines") + more, k * .4);
                controls.root(source, body, 14);
            }
        });
        every(cast, SukunaVfx.Web.PALM + 20, 20, holds, i -> {
            List<LivingEntity> standing = targeting.around(source, floor, radius, 2);
            for (int n = 0; n < standing.size(); n++) {
                lay(cast, standing.get(n), 1, cast.power() * .35 / holds * share(n));
                controls.slow(source, standing.get(n), .4, 24);
            }
        });
        return cutting(cast);
    }
    private boolean flame(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        double height = eye.getY() - cast.origin.getY();
        Anchor hand = follow(cast, source, height);
        hand.move(v(eye)).turn(v(eye.getDirection()));
        show(cast, cast.origin, eye.getDirection(), new SukunaVfx.Nock(hand));
        // It follows the crosshair until it is fully drawn; only then does it fly. No line opens by itself before it lands.
        every(cast, 1, 1, SukunaVfx.Nock.DRAW, i -> { hand.turn(v(source.getEyeLocation().getDirection())); hold(source); });
        later(cast, 1 + SukunaVfx.Nock.DRAW, () -> { hand.end(); loose(cast); });
        return true;
    }
    private void loose(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        double range = cast.value("range");
        LivingEntity goal = targeting.aim(source, range);
        Location end = goal == null ? along(eye, look, targeting.reach(eye, look, range)) : Targeting.chest(goal);
        Vector way = end.toVector().subtract(eye.toVector());
        if (way.lengthSquared() < .25) way = look;
        Vector speed = way.clone().normalize().multiply(SukunaVfx.Arrow.SPEED);
        Shot shot = shoot(cast, eye.clone().add(0, -.25, 0), speed).thickness(.45).life((int) Math.ceil(range / SukunaVfx.Arrow.SPEED))
                .onHit((arrow, met) -> { strike(cast, Targeting.chest(met), arrow.velocity()); return true; })
                .onWall(at -> strike(cast, at, speed)).onEnd(at -> strike(cast, at, speed));
        if (goal != null) shot.homing(goal, .1);
        launch(shot, new SukunaVfx.Arrow(shot.anchor));
    }
    /** The arrow has landed: fire breaks out of every line near it. */
    private void strike(Cast cast, Location at, Vector way) {
        double radius = cast.value("radius"), k = cast.power();
        // A step back, or a wall would stand between the fire and everybody.
        Location heart = at.clone().subtract(way.clone().normalize().multiply(.3)), floor = targeting.ground(heart, 1, 3);
        if (floor == null) floor = heart;
        Vector flat = way.clone().setY(0);
        show(cast, floor, flat.lengthSquared() < .01 ? Targeting.flat(cast.source) : flat, new SukunaVfx.Blaze(radius, 12));
        open(cast, targeting.around(cast.source, floor, radius, radius), true, (index, lines) -> k * share(index) * (.6 + .4 * Math.min(lines, FULL) / FULL));
    }
    private boolean reverse(Cast cast) {
        Player source = cast.source;
        double lost = 1 - source.getHealth() / Math.max(1, source.getMaxHealth());
        controls.cleanse(source);
        for (var effect : source.getActivePotionEffects()) if (effect.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) source.removePotionEffect(effect.getType());
        source.setFireTicks(0);
        Anchor body = follow(cast, source, 0);
        show(cast, cast.origin, Targeting.flat(source), new SukunaVfx.Reverse(body));
        later(cast, SukunaVfx.Reverse.CLOSED, () -> heal(cast, source, cast.value("heal") + cast.value("low") * lost));
        mending.put(source.getUniqueId(), new Mending(cast, now() + cast.ticks("window")));
        return true;
    }
    private boolean shrine(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        double radius = cast.value("radius");
        Vector facing = Targeting.flat(source);
        int beats = cast.ticks("duration") / SukunaVfx.Domain.BEAT, stop = SukunaVfx.Shrine.RISE + beats * SukunaVfx.Domain.BEAT, last = stop + SukunaVfx.Shrine.STILL;
        Location rear = targeting.ground(along(at, facing, radius + SukunaVfx.Shrine.REAR), 4, 6);
        double lift = rear == null ? 0 : rear.getY() - at.getY();
        var frame = VfxMath.Frame.facing(v(at), v(facing), 0);
        SukunaVfx.Beat beat = new SukunaVfx.Beat();
        show(cast, at, facing, new SukunaVfx.Shrine(radius, lift, last));
        show(cast, at, facing, new SukunaVfx.Domain(radius, stop, beat, follow(cast, source, 1.62), true));
        every(cast, 1 + SukunaVfx.Shrine.RISE, SukunaVfx.Domain.BEAT, beats, i -> {
            List<LivingEntity> inside = targeting.around(source, at, radius, 6);
            for (int n = 0; n < inside.size(); n++) {
                hit(cast, inside.get(n), cast.power() * .5 / beats * share(n));
                lay(cast, inside.get(n), 1, 0);
                controls.slow(source, inside.get(n), .35, SukunaVfx.Domain.BEAT * 3);
            }
            // Nothing opens by itself before the last cut.
            hold(source);
            beat.strike(inside.stream().map(body -> frame.local(v(Targeting.chest(body)))).toList());
        });
        later(cast, 1 + last, () -> show(cast, at, facing, new SukunaVfx.Verdict(radius, lift)));
        // One moment of silence after the last cut, then the bodies and the shrine come apart together.
        later(cast, 1 + last + SukunaVfx.Shrine.PART, () -> open(cast, targeting.around(source, at, radius, 6), false, (index, lines) -> cast.power() * .5 * share(index)));
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        int every = (int) passive(source, "sukuna_edge", "every", 0);
        boolean twice = every > 0 && rhythm.merge(source.getUniqueId(), 1, (a, b) -> (a + b) % every) == 0;
        lay(proc(source, null), target, (twice ? 2 : 1) + extra(source), TOUCH);
    }
    /** The deepest wound decides when everything opens, so that is the one to watch. */
    @Override public String gauge(Player player) {
        int most = 0, bodies = 0;
        for (Wound wound : wounds.getOrDefault(player.getUniqueId(), Map.of()).values()) { most = Math.max(most, wound.lines); bodies++; }
        return most == 0 ? null : (most >= FULL ? "§f切口 " : "§c切口 ") + most + "/" + FULL + (bodies > 1 ? " ×" + bodies : "");
    }
    @Override protected void onTick(long now) {
        if (!ripe.isEmpty()) {
            Map<Player, List<LivingEntity>> due = new LinkedHashMap<>(ripe);
            ripe.clear();
            due.forEach((source, bodies) -> {
                // The first body whose time is up takes all others of this caster with it.
                for (LivingEntity other : cuts.targets(source)) if (!bodies.contains(other)) bodies.add(other);
                open(proc(source, null), bodies, false, (index, lines) -> 0);
            });
        }
        if (now % 100 == 0) { mending.values().removeIf(own -> own.until <= now); wounds.values().removeIf(Map::isEmpty); }
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        wounds.remove(id); mending.remove(id); rhythm.remove(id); ripe.remove(player);
    }
    @Override protected void onForget(LivingEntity target) { wounds.values().forEach(own -> own.remove(target.getUniqueId())); }
    @Override protected void onClear() { wounds.clear(); mending.clear(); rhythm.clear(); ripe.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO);
        return switch (skill) {
            case "sukuna_dismantle" -> {
                V feet = new V(0, -1.62, 9), chest = new V(0, -.6, 9);
                yield new Preview(Timeline.of(66).add(0, new SukunaVfx.Dismantle(chest.length(), 3), V.ZERO, chest)
                        .add(0, new SukunaVfx.Dummy(66, 33, 3, 6, 9), feet).add(33, opening(feet, 3, false)), Stand.EYES);
            }
            case "sukuna_cleave" -> {
                V feet = new V(0, 0, 2.8);
                yield new Preview(Timeline.of(66).add(0, new SukunaVfx.Cleave(a, 5, .6, 1.8), feet)
                        .add(0, new SukunaVfx.Dummy(66, 30, 6, 6, 6, 6, 6), feet).add(30, opening(feet, 5, false)), Stand.FEET);
            }
            case "sukuna_pierce" -> {
                List<V> floor = new ArrayList<>();
                for (double d = SukunaVfx.Pierce.START; d + 1 <= 14; d += SukunaVfx.Pierce.SLAB) floor.add(new V(0, 0, d + 1));
                V near = new V(.5, 0, 5), far = new V(-.6, 0, 10);
                yield new Preview(Timeline.of(90).add(0, new SukunaVfx.Pierce(14, floor, 40))
                        .add(0, new SukunaVfx.Dummy(90, 34, 8, 8), near).add(0, new SukunaVfx.Dummy(90, 34, 10, 10), far).add(34, opening(near, 2, false)).add(34, opening(far, 2, false)), Stand.FEET);
            }
            case "sukuna_rush" -> {
                V near = new V(.8, 0, 2.6), far = new V(-.7, 0, 5.2);
                int shown = 5 + SukunaVfx.Reveal.PAUSE;
                yield new Preview(Timeline.of(74).each(t -> { if (t <= 4) a.move(new V(0, 0, t * 2)); else a.end(); })
                        .add(0, new SukunaVfx.Streak(a)).add(shown, new SukunaVfx.Reveal(8, List.of(near.add(new V(0, 1, 0)), far.add(new V(0, 1, 0)))))
                        .add(0, new SukunaVfx.Dummy(74, 36, shown, shown, shown), near).add(0, new SukunaVfx.Dummy(74, 36, shown, shown, shown), far)
                        .add(36, opening(near, 3, false)).add(36, opening(far, 3, false)), Stand.FEET);
            }
            case "sukuna_web" -> {
                V left = new V(2.4, 0, 1.8), right = new V(-1.6, 0, 3);
                yield new Preview(Timeline.of(96).add(0, new SukunaVfx.Web(5, 40)).add(0, new SukunaVfx.Dummy(96, 72, 9, 9, 24, 44), left).add(0, new SukunaVfx.Dummy(96, 72, 9, 9, 24, 44), right)
                        .add(72, opening(left, 4, false)).add(72, opening(right, 4, false)), Stand.FEET);
            }
            case "sukuna_flame" -> {
                int landed = SukunaVfx.Nock.DRAW + 5;
                V hand = new V(0, 1.4, 0), goal = new V(0, 0, 11);
                Anchor arrow = new Anchor(hand);
                a.move(new V(0, 1.62, 0));
                yield new Preview(Timeline.of(landed + 40).each(t -> {
                    if (t >= SukunaVfx.Nock.DRAW) a.end();
                    arrow.move(hand.lerp(goal.add(new V(0, 1, 0)), Math.clamp((t - SukunaVfx.Nock.DRAW) / 5.0, 0, 1)));
                    if (t >= landed) arrow.end();
                }).add(0, new SukunaVfx.Nock(a)).add(SukunaVfx.Nock.DRAW, new SukunaVfx.Arrow(arrow), hand).add(landed, new SukunaVfx.Blaze(4, 8), goal)
                        .add(0, new SukunaVfx.Dummy(landed + 40, landed, 0, 0, 0, 0), goal).add(landed, new SukunaVfx.Opening(List.of(site(goal, 4)), true, 28), V.ZERO), Stand.FEET);
            }
            case "sukuna_reverse" -> {
                V feet = new V(1.5, 0, 5);
                yield new Preview(Timeline.of(64).add(0, new SukunaVfx.Reverse(a)).add(0, new SukunaVfx.Dummy(64, 24, 0, 0, 0, 0, 0), feet).add(24, opening(feet, 5, false))
                        .add(24, new SukunaVfx.Threads(List.of(site(feet, 5)), 5)), Stand.FEET);
            }
            case "sukuna_shrine" -> {
                int stop = SukunaVfx.Shrine.RISE + 60, last = stop + SukunaVfx.Shrine.STILL, apart = last + SukunaVfx.Shrine.PART;
                SukunaVfx.Beat beat = new SukunaVfx.Beat();
                beat.strike(List.of(new V(0, 1, 0)));
                a.move(new V(0, 1.62, -6));
                yield new Preview(Timeline.of(SukunaVfx.Shrine.duration(last)).add(0, new SukunaVfx.Shrine(7, 0, last)).add(0, new SukunaVfx.Domain(7, stop, beat, a, false)).add(0, new SukunaVfx.Dummy(apart + 30, apart))
                        .add(last, new SukunaVfx.Verdict(7, 0)).add(apart, new SukunaVfx.Opening(List.of(site(V.ZERO, 7)), false, 10)), Stand.AHEAD);
            }
            case "sukuna_edge" -> new Preview(Timeline.of(100).add(0, new SukunaVfx.Dummy(100, 72, 0, 8, 16, 16, 24, 32, 32)).add(72, opening(V.ZERO, 7, false)), Stand.AHEAD);
            case "sukuna_spread" -> {
                List<V> near = List.of(new V(2.6, 0, .6), new V(-2.2, 0, 1.4), new V(.6, 0, 3));
                int passed = 10 + SukunaVfx.Spread.REACH;
                Timeline line = Timeline.of(76).add(0, new SukunaVfx.Dummy(76, 10, 0, 0, 0, 0, 0)).add(10, opening(V.ZERO, 5, false))
                        .add(10, new SukunaVfx.Spread(new V(0, 1, 0), near.stream().map(feet -> feet.add(new V(0, 1, 0))).toList()));
                for (V feet : near) line.add(0, new SukunaVfx.Dummy(76, passed + DORMANT, passed, passed, passed, passed), feet);
                yield new Preview(line.add(passed + DORMANT, new SukunaVfx.Opening(near.stream().map(feet -> site(feet, 4)).toList(), false, 45)), Stand.AHEAD);
            }
            default -> null;
        };
    }
    private static SukunaVfx.Site site(V feet, int lines) { return new SukunaVfx.Site(feet, SukunaVfx.BACK, .6, 1.8, lines, SukunaVfx.Dummy.SEED); }
    /** One dummy's lines opening, inside a timeline whose part already stands at its feet. */
    private static VfxRuntime.Effect opening(V feet, int lines, boolean burning) { return new SukunaVfx.Opening(List.of(site(feet, lines)), burning, 30); }
}
