package com.customrpg.talents.series.fire;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Fire lays embers and sets them off. Everything it does either adds embers, carries them to more targets, or
 * turns them into one explosion, so the question is always how long to wait.
 */
public final class FireSeries extends FireCraft {
    private static final int BASE_CAP = 5, EMBER_TICKS = 160, SMOULDER = 3;
    /** Of the burning heart: the wind-up, how long a target rests between two explosions, and how long an ember flies to a neighbour. */
    static final int WAKE = 10, REST = 28, LEAP = 5;
    /** Of the falling star: the way its mark glides in a tick, the ticks between two stars, and where they spread to (left, ahead). */
    static final double GLIDE = .55;
    private static final int STAGGER = 5, DASH = 5;
    private static final double[][] SPOTS = {{0, 0}, {2.2, -.9}, {-2.2, -.9}, {1.3, 2}, {-1.3, 2}};
    /** The heart is thrown at this speed, in blocks per tick, and bursts this wide. */
    private static final double THROW = 1.3, BREAK = 2.5;
    private final Marks embers = marks(FireVfx::embers);
    private static final class Armor { final Cast cast; final Anchor anchor; final long until; long nextCounter; Armor(Cast cast, Anchor anchor, long until) { this.cast = cast; this.anchor = anchor; this.until = until; } }
    private final Map<UUID, Armor> armors = new HashMap<>();
    private static final class Burnt { int times; long ready; }
    private static final class Heart {
        final Cast cast; final Mode mode; final Anchor body, field; final FireVfx.Blaze blaze = new FireVfx.Blaze();
        final Map<UUID, Burnt> burnt = new HashMap<>();
        Heart(Cast cast, Mode mode, Anchor body, Anchor field) { this.cast = cast; this.mode = mode; this.body = body; this.field = field; }
    }
    private final Map<UUID, Heart> hearts = new HashMap<>();
    private static final class Star {
        final Cast cast; final int spot; final Anchor mark; Location at; Vector glide = new Vector();
        Star(Cast cast, int spot, Location at) { this.cast = cast; this.spot = spot; this.at = at; mark = new Anchor(v(at)); }
    }
    private final Map<UUID, List<Star>> stars = new HashMap<>();
    /** When the rebirth of a player is ready again. It outlives death, or dying would reset it. */
    private final Map<UUID, Long> rebirth = new HashMap<>();

    public FireSeries(TalentRuntimes hub) {
        super(hub);
        active("fire_spark", this::spark).value("embers", 1, 5).value("range", 8, 32);
        active("fire_wave", this::wave).value("embers", 1, 5).value("range", 3, 10).value("angle", 30, 180);
        active("fire_detonate", this::detonate).value("range", 6, 24).value("splash", 1, 5);
        active("fire_starfall", this::starfall).value("range", 6, 24).value("radius", 1, 5).value("embers", 1, 5).value("stars", 1, 5);
        active("fire_rush", this::dash).value("distance", 3, 12).value("trail", 1, 8);
        active("fire_armor", this::armor).value("duration", 2, 12).value("guard", 0, .3);
        active("fire_serpent", this::serpent).value("range", 6, 24).value("hops", 1, 8).value("feast", 0, .3);
        ultimate("fire_heart", this::heart).value("seconds", 4, 12).value("times", 1, 12).value("spread", 1, 6).value("thrown", 0, 1);
        passive("fire_kindling").value("cap", 0, 4).value("linger", 0, 8);
        passive("fire_wildfire").value("radius", 1, 8);
        passive("fire_rebirth").value("health", .05, .5).value("cooldown", 30, 300);
        passive("fire_spark_skip").value("jumps", 1, 4).value("range", 2, 10).value("share", 0, 1);
        passive("fire_wave_back").value("share", 0, .5);
        passive("fire_rush_trail").value("share", 0, .5).value("radius", .5, 3);
    }

    // ---- embers

    private int cap(Player source) { return BASE_CAP + (int) passive(source, "fire_kindling", "cap", 0); }
    @Override void kindle(Cast cast, LivingEntity target, int amount) {
        if (!targeting.enemy(cast.source, target)) return;
        int ticks = EMBER_TICKS + (int) (passive(cast.source, "fire_kindling", "linger", 0) * 20);
        if (embers.add(cast.source, target, amount, cap(cast.source), ticks) >= SMOULDER) burn(cast, target, 60);
        feed(cast.source, target, amount);
    }
    /** The embers of a hit: one more while the heart of the caster burns. */
    @Override void brand(Cast cast, LivingEntity target, int amount) { kindle(cast, target, amount + (hearts.containsKey(cast.source.getUniqueId()) ? 1 : 0)); }
    /** Blows up everything stuck to a target and sets its neighbours alight. */
    private void explode(Cast cast, LivingEntity target, double perEmber, double splash) {
        int count = embers.take(cast.source, target);
        if (count == 0) return;
        show(cast, target.getLocation(), Targeting.flat(cast.source), new FireVfx.Detonation(count, target.getHeight()));
        later(cast, FireVfx.Detonation.FUSE, () -> {
            Location at = target.getLocation();
            hit(cast, target, perEmber * count);
            for (LivingEntity near : targeting.around(cast.source, at, splash, 3)) {
                if (near.equals(target) || !hit(cast, near, perEmber * count * SECONDARY)) continue;
                if (embers.count(cast.source, near) == 0) kindle(cast, near, 1);
            }
        });
    }

    // ---- skills

    private boolean spark(Cast cast) {
        Location eye = cast.source.getEyeLocation();
        Vector aim = eye.getDirection();
        Shot shot = shoot(cast, eye.clone().add(aim.clone().multiply(.6)), aim.clone().multiply(1.15)).thickness(.45).life((int) (cast.value("range") / 1.15));
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target != null) shot.homing(target, .12);
        shot.onHit((flying, met) -> {
            show(cast, flying.at(), aim, new FireVfx.Burst(1));
            if (hit(cast, met, cast.power())) brand(cast, met, cast.count("embers"));
            if (knows(cast.source, "fire_spark_skip")) skip(cast, met, new HashSet<>(Set.of(met)), (int) passive(cast.source, "fire_spark_skip", "jumps", 0));
            return true;
        }).onWall(at -> show(cast, at, aim, new FireVfx.Burst(.8)));
        return launch(shot, new FireVfx.Spark(shot.anchor));
    }
    /** The spark bounces off its target to the nearest one it has not burnt yet. */
    private void skip(Cast cast, LivingEntity from, Set<LivingEntity> burnt, int jumps) {
        LivingEntity next = jumps < 1 ? null : targeting.around(cast.source, from.getLocation(), passive(cast.source, "fire_spark_skip", "range", 0), 4).stream().filter(target -> !burnt.contains(target)).findFirst().orElse(null);
        if (next == null) return;
        Location at = Targeting.chest(from);
        Vector way = Targeting.chest(next).toVector().subtract(at.toVector());
        if (way.lengthSquared() < 1e-4) way = Targeting.flat(cast.source);
        Shot shot = shoot(cast, at, way.normalize().multiply(.62).setY(.42)).thickness(.45).life(24).homing(next, .24).onHit((flying, met) -> {
            if (!burnt.add(met)) return false;
            show(cast, flying.at(), flying.velocity(), new FireVfx.Burst(.65));
            if (hit(cast, met, cast.power() * passive(cast.source, "fire_spark_skip", "share", 0))) brand(cast, met, 1);
            skip(cast, met, burnt, jumps - 1);
            return true;
        });
        launch(shot, new FireVfx.Spark(shot.anchor, .9));
    }
    private boolean wave(Cast cast) {
        double range = cast.value("range"), angle = cast.value("angle");
        Vector facing = Targeting.flat(cast.source);
        Location eye = cast.source.getEyeLocation();
        boolean back = knows(cast.source, "fire_wave_back");
        Anchor home = back ? new Anchor(v(cast.origin)) : null;
        show(cast, new FireVfx.Wave(range, angle, home));
        if (back) comeBack(cast, home, facing, range, angle);
        Set<LivingEntity> seen = new HashSet<>();
        // The damage travels with the crest, so distant enemies are hit later.
        every(cast, 2, 2, 5, i -> {
            List<LivingEntity> reached = targeting.cone(cast.source, eye, facing, range * Math.min(1, (i + 1.5) / 5), angle).stream().filter(seen::add).toList();
            for (LivingEntity target : reached) if (hit(cast, target, cast.power() * (seen.size() - reached.size() + reached.indexOf(target) == 0 ? 1 : SECONDARY))) {
                brand(cast, target, cast.count("embers"));
                // A wall that comes back must not throw them out of its own reach.
                shove(cast, target, eye, back ? .2 : .45, .22);
            }
        });
        return true;
    }
    /** The wall turns at its end and runs to where the caster is by then, with everybody it meets before it. */
    private void comeBack(Cast cast, Anchor home, Vector facing, double range, double angle) {
        Set<LivingEntity> caught = new HashSet<>();
        Player source = cast.source;
        every(cast, FireVfx.Wave.TURN, 1, FireVfx.Wave.HOME - FireVfx.Wave.TURN + 1, i -> {
            double t = i / (double) (FireVfx.Wave.HOME - FireVfx.Wave.TURN);
            Location to = source.getLocation();
            if (to.distance(cast.origin) < range) home.move(v(cast.origin).lerp(v(to), t));
            Location eye = new Location(to.getWorld(), home.at().x(), home.at().y() + 1.6, home.at().z());
            double front = FireVfx.Wave.front(FireVfx.Wave.TURN + i, range);
            for (LivingEntity target : targeting.cone(source, eye, facing, range + 1.5, angle)) {
                double far = target.getLocation().distance(to);
                if (far < front - .4 || !caught.add(target) || !hit(cast, target, cast.power() * passive(source, "fire_wave_back", "share", 0) * (caught.size() == 1 ? 1 : SECONDARY))) continue;
                brand(cast, target, 1);
                if (far > 1.5) controls.hurl(target, to.toVector().subtract(target.getLocation().toVector()), far / 2, .24);
            }
        });
    }
    private boolean detonate(Cast cast) {
        List<LivingEntity> lit = embers.targets(cast.source).stream()
                .filter(t -> t.getWorld().equals(cast.source.getWorld()) && t.getLocation().distance(cast.origin) <= cast.value("range")).toList();
        if (lit.isEmpty()) return refuse(cast.source, "附近沒有帶著餘燼的敵人。");
        // Power is written for the normal cap; extra embers from the passive go beyond it.
        double perEmber = cast.power() / BASE_CAP;
        for (int i = 0; i < lit.size(); i++) {
            LivingEntity target = lit.get(i);
            if (i == 0) explode(cast, target, perEmber, cast.value("splash"));
            else later(cast, i * 2, () -> explode(cast, target, perEmber, cast.value("splash")));
        }
        return true;
    }
    private boolean starfall(Cast cast) {
        Location aim = targeting.aimGround(cast.source, cast.value("range"));
        if (aim == null) return noGround(cast.source);
        int volley = hearts.containsKey(cast.source.getUniqueId()) ? cast.count("stars") : 1;
        for (int i = 0; i < volley; i++) if (i == 0) call(cast, aim, volley); else later(cast, i * STAGGER, () -> {
            Location now = targeting.aimGround(cast.source, cast.value("range"));
            call(cast, now == null ? aim : now, volley);
        });
        return true;
    }
    /** One star. All stars of a player follow the same crosshair, each toward its own spot around it. */
    private void call(Cast cast, Location at, int volley) {
        List<Star> falling = stars.computeIfAbsent(cast.source.getUniqueId(), id -> new ArrayList<>());
        int spot = 0;
        while (spot < SPOTS.length - 1 && taken(falling, spot)) spot++;
        Star star = new Star(cast, spot, at);
        falling.add(star);
        double radius = cast.value("radius");
        show(cast, at, Targeting.flat(cast.source), new FireVfx.Star(star.mark, radius, volley == 1 ? 1 : .8));
        every(cast, 1, 1, FireVfx.Star.FALL - 1, i -> steer(star));
        later(cast, FireVfx.Star.FALL, () -> {
            drop(star);
            star.mark.phase = 1;
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, star.at, radius, 4), cast.power() / volley)) {
                brand(cast, target, Math.max(1, Math.round(cast.count("embers") / (float) volley)));
                shove(cast, target, star.at, .12, .55);
            }
        });
    }
    private static boolean taken(List<Star> falling, int spot) { return falling.stream().anyMatch(star -> star.spot == spot); }
    private void drop(Star star) { stars.computeIfPresent(star.cast.source.getUniqueId(), (id, falling) -> { falling.remove(star); return falling.isEmpty() ? null : falling; }); }
    /** The mark glides after the crosshair along the ground. Walls stop it, and it is slow to turn. */
    private void steer(Star star) {
        Player source = star.cast.source;
        Location aim = targeting.aimGround(source, star.cast.value("range"));
        Vector want = new Vector();
        if (aim != null) {
            Vector ahead = Targeting.flat(source), left = new Vector(ahead.getZ(), 0, -ahead.getX());
            want = aim.toVector().subtract(star.at.toVector()).add(left.multiply(SPOTS[star.spot][0])).add(ahead.clone().multiply(SPOTS[star.spot][1])).setY(0).multiply(.4);
            if (want.length() > GLIDE) want.normalize().multiply(GLIDE);
        }
        star.glide.multiply(.6).add(want.multiply(.4));
        double x = star.glide.getX(), z = star.glide.getZ();
        // Along a wall it slides on with what is left of its way.
        for (Vector step : List.of(new Vector(x, 0, z), new Vector(x, 0, 0), new Vector(0, 0, z))) {
            Location floor = step.lengthSquared() < 1e-6 ? null : targeting.ground(star.at.clone().add(step), 1, 4);
            if (floor == null || targeting.protectedAt(floor) || !targeting.clear(star.at.clone().add(0, 1.1, 0), floor.clone().add(0, 1.1, 0))) continue;
            star.at = floor; star.glide = step; star.mark.move(v(floor));
            return;
        }
        star.glide = new Vector();
    }
    private boolean dash(Cast cast) {
        Set<LivingEntity> seen = new HashSet<>();
        Vector way = Targeting.flat(cast.source);
        Location goal = targeting.slide(cast.source, way, cast.value("distance"));
        if (goal == null) return refuse(cast.source, "前面被擋住了。");
        Anchor body = follow(cast, cast.source, 0);
        show(cast, cast.source.getLocation(), way, new FireVfx.Rush(body));
        List<Location> steps = new ArrayList<>();
        double length = goal.distance(cast.origin);
        for (double d = .6; d <= length; d += .95) {
            Location floor = targeting.ground(cast.origin.clone().add(way.clone().multiply(d)));
            if (floor != null) steps.add(floor);
        }
        int life = cast.ticks("trail");
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        Anchor prints = new Anchor(v(cast.origin));
        if (!steps.isEmpty()) show(cast, cast.origin, way, new FireVfx.Trail(steps.stream().map(at -> frame.local(v(at))).toList(), life, prints), VisualStage.STATUS);
        boolean moved = rush(cast, way, cast.value("distance"), DASH, at -> {
            for (LivingEntity target : targeting.around(cast.source, at, 1.4, 2)) if (seen.add(target) && hit(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY))) brand(cast, target, 2);
        }, () -> {
            body.end();
            if (knows(cast.source, "fire_rush_trail") && !steps.isEmpty()) again(cast, life - DASH - 6, () -> light(cast, steps, prints));
        });
        if (!moved) return false;
        // The burning path: one ember a second for whoever stands in it.
        every(cast, 10, 20, life / 20, i -> {
            if (prints.phase == 1) return;
            Set<LivingEntity> standing = new LinkedHashSet<>();
            for (Location at : steps) standing.addAll(targeting.around(cast.source, at, .7, 1.5));
            standing.forEach(target -> kindle(cast, target, 1));
        });
        return true;
    }
    /** The footprints go off one after the other, the oldest first. Nobody is thrown twice. */
    private void light(Cast cast, List<Location> steps, Anchor prints) {
        prints.phase = 1;
        Set<LivingEntity> thrown = new HashSet<>();
        double share = passive(cast.source, "fire_rush_trail", "share", 0), radius = passive(cast.source, "fire_rush_trail", "radius", 0);
        every(cast, FireVfx.Trail.GAP, FireVfx.Trail.GAP, steps.size(), i -> {
            for (LivingEntity target : targeting.around(cast.source, steps.get(i), radius, 2.5)) {
                if (!thrown.add(target) || !hit(cast, target, cast.power() * share * (thrown.size() == 1 ? 1 : SECONDARY))) continue;
                kindle(cast, target, 1);
                shove(cast, target, steps.get(i), .08, .5);
            }
        });
    }
    private boolean armor(Cast cast) {
        Armor running = armors.remove(cast.source.getUniqueId());
        if (running != null) running.anchor.end();
        Anchor anchor = follow(cast, cast.source, 0);
        anchor.value = 4;
        int ticks = cast.ticks("duration");
        armors.put(cast.source.getUniqueId(), new Armor(cast, anchor, now() + ticks));
        show(cast, new FireVfx.Armor(anchor, ticks));
        // When the time is up the remaining plates fly at whoever is near.
        later(cast, ticks, () -> { if (armors.remove(cast.source.getUniqueId()) != null) throwPlates(cast, anchor); });
        return true;
    }
    private void throwPlates(Cast cast, Anchor anchor) {
        anchor.end();
        Location chest = cast.source.getLocation().add(0, 1, 0);
        List<LivingEntity> near = targeting.around(cast.source, cast.source.getLocation(), 10, 5);
        if (near.isEmpty()) return;
        for (int i = 0; i < (int) anchor.value; i++) {
            LivingEntity target = near.get(i % near.size());
            V side = VfxMath.polar(1, i * Math.PI / 2, .25);
            Shot shot = shoot(cast, chest, new Vector(side.x(), side.y(), side.z()).multiply(.8)).homing(target, .22).life(40)
                    .onHit((plate, met) -> {
                        show(cast, plate.at(), plate.velocity(), new FireVfx.Burst(.7));
                        if (hit(cast, met, cast.power() / 4)) brand(cast, met, 1);
                        return true;
                    });
            launch(shot, new FireVfx.Plate(shot.anchor));
        }
    }
    private boolean serpent(Cast cast) {
        LivingEntity first = targeting.aim(cast.source, cast.value("range"));
        if (first == null) return noTarget(cast.source);
        Location mouth = cast.source.getLocation().add(Targeting.flat(cast.source).multiply(.8)).add(0, .4, 0);
        int hops = cast.count("hops"), life = 30 + hops * 14;
        Set<UUID> bitten = new HashSet<>();
        Anchor anchor = new Anchor(v(mouth)).turn(v(Targeting.flat(cast.source)));
        show(cast, mouth, Targeting.flat(cast.source), new FireVfx.Serpent(anchor, life + 12));
        hunt(cast, anchor, mouth, Targeting.flat(cast.source).multiply(.6).setY(.35), first, bitten, hops, life);
        return true;
    }
    /** One leg of the serpent's way; after each bite it looks for the next target, marked ones first. */
    private void hunt(Cast cast, Anchor anchor, Location from, Vector speed, LivingEntity prey, Set<UUID> bitten, int hops, int life) {
        long until = now() + life;
        launch(shoot(cast, from, speed.lengthSquared() < .01 ? new Vector(0, .6, 0) : speed.clone().normalize().multiply(.95)).homing(prey, .24).thickness(.5).life(life)
                .onStep(shot -> anchor.move(v(shot.at())).turn(v(shot.velocity())))
                .onWall(at -> anchor.end()).onEnd(at -> anchor.end())
                .onHit((shot, met) -> {
                    if (bitten.contains(met.getUniqueId())) return false;
                    anchor.move(v(shot.at()));
                    int count = embers.count(cast.source, met);
                    show(cast, shot.at(), shot.velocity(), new FireVfx.Burst(1.1));
                    if (hit(cast, met, cast.power() * (bitten.isEmpty() ? 1 : SECONDARY) * (1 + count * cast.value("feast")))) brand(cast, met, 2);
                    bitten.add(met.getUniqueId());
                    LivingEntity next = bitten.size() >= hops ? null : targeting.around(cast.source, met.getLocation(), 9, 5).stream().filter(t -> !bitten.contains(t.getUniqueId()))
                            .min(Comparator.<LivingEntity>comparingInt(t -> embers.count(cast.source, t) > 0 ? 0 : 1).thenComparingDouble(t -> t.getLocation().distanceSquared(met.getLocation()))).orElse(null);
                    int left = (int) (until - now());
                    if (next == null || left <= 0) anchor.end(); else hunt(cast, anchor, shot.at(), shot.velocity(), next, bitten, hops, left);
                    return true;
                }));
    }

    // ---- the burning heart

    private boolean heart(Cast cast) {
        Player source = cast.source;
        for (String id : skills()) {
            Talent talent = plugin.getTalentManager().findTalent(id);
            if (talent != null && talent.type() == TalentType.ACTIVE) hasten(source, id, talent.cooldown());
        }
        int ticks = cast.ticks("seconds");
        V way = v(Targeting.flat(source));
        Heart heart = new Heart(cast, enter(cast, ticks), follow(cast, source, 0).turn(way), follow(cast, source, 0).turn(way));
        hearts.put(source.getUniqueId(), heart);
        show(cast, new FireVfx.Awake(heart.body));
        show(cast, new FireVfx.Heart(heart.body, heart.blaze, ticks));
        show(cast, new FireVfx.Flares(heart.field, heart.blaze, ticks));
        offer(heart);
        heart.mode.each(age -> beat(heart, age)).onEnd(how -> {
            hearts.remove(source.getUniqueId(), heart);
            close(cast);
            if (how == Mode.End.CHOICE) heart.body.phase = 1;
            heart.body.end();
            // Whoever is about to go off still does.
            if (how == Mode.End.BROKEN) heart.field.end(); else later(cast, FireVfx.Flares.FUSE + FireVfx.Flares.BLOOM, heart.field::end);
        });
        return true;
    }
    /** The key stays taken while the heart burns. Pressed twice by accident, it does not throw the heart away at once. */
    private void offer(Heart heart) {
        again(heart.cast, heart.mode.left(), () -> { if (heart.mode.age() < WAKE * 2) offer(heart); else hurl(heart); });
    }
    private void beat(Heart heart, int age) {
        Player source = heart.cast.source;
        heart.body.turn(v(Targeting.flat(source)));
        heart.body.value = Math.clamp((source.getLocation().getPitch() - 25) / 15, 0, 1);
        if (source.isOnGround()) heart.blaze.walk(v(source.getLocation()));
        if (age < WAKE) return;
        int started = 0;
        for (LivingEntity target : embers.targets(source)) {
            if (started == 3) break;
            if (embers.count(source, target) < BASE_CAP || !targeting.enemy(source, target)) continue;
            Burnt burnt = heart.burnt.computeIfAbsent(target.getUniqueId(), id -> new Burnt());
            if (burnt.times >= heart.cast.count("times") || burnt.ready > now()) continue;
            burnt.times++; burnt.ready = now() + REST; started++;
            flare(heart, target, burnt.times);
        }
    }
    /** An enemy with five embers goes off by itself. What was above five stays on it; what flies off may fill the next one. */
    private void flare(Heart heart, LivingEntity target, int time) {
        Cast cast = heart.cast;
        int spare = embers.take(cast.source, target) - BASE_CAP;
        if (spare > 0) kindle(cast, target, spare);
        FireVfx.Blaze.Flare flare = heart.blaze.flare(v(target.getLocation()), target.getHeight(), time);
        every(cast, 1, 1, FireVfx.Flares.FUSE, i -> { if (!target.isDead()) flare.at = v(target.getLocation()); });
        later(cast, FireVfx.Flares.FUSE, () -> {
            Location at = target.getLocation();
            hit(cast, target, cast.power() / cast.count("times"));
            for (LivingEntity near : targeting.around(cast.source, at, cast.value("spread"), 3)) {
                if (near.equals(target)) continue;
                flare.leaps.add(v(Targeting.chest(near)));
                later(cast, LEAP, () -> kindle(cast, near, 2));
            }
        });
    }
    /** The heart itself is thrown: what is left of the time, in one blow. */
    private void hurl(Heart heart) {
        Cast cast = heart.cast;
        double blow = cast.power() * cast.value("thrown") * heart.mode.left() / cast.ticks("seconds");
        heart.mode.stop();
        Location eye = cast.source.getEyeLocation();
        Vector look = eye.getDirection();
        LivingEntity prey = targeting.aim(cast.source, 26);
        Shot shot = shoot(cast, eye.clone().add(look.clone().multiply(.7)).subtract(0, .3, 0), look.clone().multiply(THROW)).thickness(.5).life(20);
        if (prey != null) shot.homing(prey, .25);
        shot.onHit((flying, met) -> { shatter(cast, met.getLocation(), blow); return true; })
                .onWall(at -> shatter(cast, at.subtract(look.clone().multiply(.4)), blow)).onEnd(at -> shatter(cast, at, blow));
        launch(shot, new FireVfx.Thrown(shot.anchor));
    }
    private void shatter(Cast cast, Location at, double blow) {
        show(cast, at, Targeting.flat(cast.source), new FireVfx.Shatter(BREAK));
        for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, BREAK, 3), blow)) { kindle(cast, target, 2); shove(cast, target, at, .6, .4); }
    }
    @Override public double price(Player player, Talent talent) { return stoked(player, talent) ? 0 : 1; }
    @Override public double cooling(Player player, Talent talent) { return stoked(player, talent) ? .5 : 1; }
    private boolean stoked(Player player, Talent talent) { return hearts.containsKey(player.getUniqueId()) && !talent.ultimate() && skills().contains(talent.id()); }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (invested(source)) brand(proc(source, null), target, 1);
        super.basicHit(source, target, damage);
    }
    @Override public void killed(Player source, LivingEntity victim) {
        int count = embers.count(source, victim);
        if (count == 0 || !knows(source, "fire_wildfire")) return;
        Cast cast = proc(source, "fire_wildfire");
        List<LivingEntity> near = targeting.around(source, victim.getLocation(), cast.value("radius"), 4);
        if (near.isEmpty()) return;
        var frame = VfxMath.Frame.facing(v(victim.getLocation().add(0, .6, 0)), V.FORWARD, 0);
        show(cast, victim.getLocation().add(0, .6, 0), new Vector(0, 0, 1), new FireVfx.Spread(near.stream().map(t -> frame.local(v(Targeting.chest(t)))).toList()));
        later(cast, 10, () -> near.forEach(target -> kindle(cast, target, count)));
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        Armor armor = armors.get(victim.getUniqueId());
        if (armor == null || armor.until <= now() || armor.nextCounter > now()) return;
        armor.nextCounter = now() + 10;
        armor.anchor.phase++;
        if (attacker.getLocation().distance(victim.getLocation()) <= 5) kindle(armor.cast, attacker, 2);
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Armor armor = armors.get(victim.getUniqueId());
        if (armor != null && armor.until > now() && attacker != null) TalentMitigation.reduce(event, armor.cast.value("guard"));
    }
    @Override public boolean lastStand(EntityDamageEvent event, Player victim) {
        if (!knows(victim, "fire_rebirth") || rebirth.getOrDefault(victim.getUniqueId(), 0L) > now()) return false;
        Cast cast = proc(victim, "fire_rebirth");
        rebirth.put(victim.getUniqueId(), now() + cast.ticks("cooldown"));
        victim.setHealth(Math.max(1, victim.getMaxHealth() * cast.value("health")));
        show(cast, new FireVfx.Rebirth());
        victim.sendMessage("§6浴火重生！");
        later(cast, 8, () -> { for (LivingEntity target : targeting.around(victim, victim.getLocation(), 4, 3)) { kindle(cast, target, 3); shove(cast, target, victim.getLocation(), .8, .35); } });
        return true;
    }
    @Override public String gauge(Player player) {
        int total = 0;
        for (LivingEntity target : embers.targets(player)) total += embers.count(player, target);
        String all = total == 0 ? null : "§6餘燼 " + total, craft = super.gauge(player);
        if (craft != null) all = all == null ? craft : craft + " " + all;
        Heart heart = hearts.get(player.getUniqueId());
        return heart == null ? all : heart.mode.bar("§c焚心") + (all == null ? "" : " " + all);
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        if (now % 200 == 0) rebirth.values().removeIf(at -> at <= now);
    }
    @Override protected void onCancel(Player player) {
        super.onCancel(player);
        Armor armor = armors.remove(player.getUniqueId());
        if (armor != null) armor.anchor.end();
        List<Star> falling = stars.remove(player.getUniqueId());
        if (falling != null) falling.forEach(star -> star.mark.end());
    }
    @Override protected void onForget(LivingEntity target) { for (Heart heart : hearts.values()) heart.burnt.remove(target.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); armors.values().forEach(armor -> armor.anchor.end()); armors.clear(); stars.values().forEach(falling -> falling.forEach(star -> star.mark.end())); stars.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO);
        return switch (skill) {
            case "fire_spark" -> new Preview(Timeline.of(34).each(t -> { if (t <= 12) a.move(new V(0, 0, t * 1.0)); else a.end(); }).add(0, new FireVfx.Spark(a)).add(12, new FireVfx.Burst(1), new V(0, 0, 12)), Stand.EYES);
            case "fire_wave" -> new Preview(new FireVfx.Wave(7, 100, null), Stand.FEET);
            case "fire_detonate" -> new Preview(Timeline.of(60).add(0, MarkField.sample(FireVfx::embers, 5), V.ZERO).add(30, new FireVfx.Detonation(5, 1.8)), Stand.AHEAD);
            case "fire_starfall" -> new Preview(Timeline.of(FireVfx.Star.FALL + FireVfx.Star.AFTER).each(t -> { a.move(new V(3 - 3.6 * VfxShapes.smooth(Math.min(1, t / 22.0)), 0, 0)); if (t >= FireVfx.Star.FALL) a.phase = 1; })
                    .add(0, new FireVfx.Star(a, 3, 1)), Stand.AHEAD);
            case "fire_rush" -> {
                List<V> steps = new ArrayList<>();
                for (int i = 0; i < 8; i++) steps.add(new V(0, 0, .6 + i * .95));
                yield new Preview(Timeline.of(70).each(t -> { if (t <= 5) a.move(new V(0, 0, t * 1.5)); else a.end(); }).add(0, new FireVfx.Trail(steps, 60, new Anchor(V.ZERO))).add(0, new FireVfx.Rush(a)), Stand.FEET);
            }
            case "fire_armor" -> new Preview(Timeline.of(100).each(t -> { a.value = 4; a.phase = t / 40; }).add(0, new FireVfx.Armor(a, 90)), Stand.FEET);
            case "fire_serpent" -> new Preview(Timeline.of(96).each(t -> {
                double w = t * .11;
                V at = new V(Math.sin(w) * 4, 1 + Math.sin(w * 1.7) * .7, 5 - Math.cos(w) * 4);
                a.turn(at.sub(a.at()).length() < .01 ? V.FORWARD : at.sub(a.at())).move(at);
            }).add(0, new FireVfx.Serpent(a, 92)), Stand.FEET);
            case "fire_heart" -> ablaze();
            case "fire_kindling" -> new Preview(MarkField.sample(FireVfx::embers, 1, 3, 5, 8), Stand.AHEAD);
            case "fire_wildfire" -> new Preview(new FireVfx.Spread(List.of(new V(3, .6, 1), new V(-2, .4, 3), new V(1, .5, -3))), Stand.AHEAD);
            case "fire_rebirth" -> new Preview(new FireVfx.Rebirth(), Stand.FEET);
            default -> FireDemo.of(skill);
        };
    }
    /** The heart wakes, three enemies set each other off, then the heart is thrown. */
    private static Preview ablaze() {
        Anchor body = new Anchor(V.ZERO).turn(V.FORWARD), field = new Anchor(V.ZERO).turn(V.FORWARD), thrown = new Anchor(new V(0, 1.3, 2.4));
        FireVfx.Blaze blaze = new FireVfx.Blaze();
        V[] foes = {new V(0, 0, 6), new V(2, 0, 7), new V(-1.6, 0, 7.4)};
        return new Preview(Timeline.of(142).each(t -> {
            V at = new V(0, 0, 1.7 * VfxShapes.smooth(Math.clamp((t - 24) / 36.0, 0, 1)));
            body.move(at); field.move(at); blaze.walk(at);
            for (int i = 0; i < 3; i++) for (int round = 0; round < 2; round++) if (t == 28 + round * 34 + i * 11) blaze.flare(foes[i], 1.8, round * 3 + i + 1).leaps.add(foes[(i + 1) % 3].add(new V(0, 1, 0)));
            if (t == 104) { body.phase = 1; body.end(); }
            if (t >= 104) thrown.move(new V(0, 1.3, 2.4 + (t - 104) * 1.2));
            if (t == 108) thrown.end();
        }).add(0, new FireVfx.Awake(body)).add(0, new FireVfx.Heart(body, blaze, 140)).add(0, new FireVfx.Flares(field, blaze, 140))
                .add(104, new FireVfx.Thrown(thrown), new V(0, 1.3, 2.4)).add(107, new FireVfx.Shatter(BREAK), foes[0]), Stand.FEET);
    }
}
