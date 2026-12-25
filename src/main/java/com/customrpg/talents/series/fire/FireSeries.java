package com.customrpg.talents.series.fire;

import com.customrpg.talents.TalentBranch;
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
public final class FireSeries extends SeriesRuntime {
    private static final int BASE_CAP = 5, EMBER_TICKS = 160, SMOULDER = 3;
    private final Marks embers = marks(FireVfx::embers);
    private static final class Armor { final Cast cast; final Anchor anchor; final long until; long nextCounter; Armor(Cast cast, Anchor anchor, long until) { this.cast = cast; this.anchor = anchor; this.until = until; } }
    private final Map<UUID, Armor> armors = new HashMap<>();
    /** When the rebirth of a player is ready again. It outlives death, or dying would reset it. */
    private final Map<UUID, Long> rebirth = new HashMap<>();

    public FireSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.FIRE);
        active("fire_spark", this::spark).value("embers", 1, 5).value("range", 8, 32);
        active("fire_wave", this::wave).value("embers", 1, 5).value("range", 3, 10).value("angle", 30, 180);
        active("fire_detonate", this::detonate).value("range", 6, 24).value("splash", 1, 5);
        active("fire_geyser", this::geyser).value("range", 6, 24).value("radius", 1, 5).value("burn", 1, 8);
        active("fire_rush", this::dash).value("distance", 3, 12).value("trail", 1, 8);
        active("fire_armor", this::armor).value("duration", 2, 12).value("guard", 0, .3);
        active("fire_serpent", this::serpent).value("range", 6, 24).value("hops", 1, 8).value("feast", 0, .3);
        ultimate("fire_meteor", this::meteor).value("range", 8, 30).value("radius", 3, 8);
        passive("fire_kindling").value("cap", 0, 4).value("linger", 0, 8);
        passive("fire_wildfire").value("radius", 1, 8);
        passive("fire_rebirth").value("health", .05, .5).value("cooldown", 30, 300);
    }

    // ---- embers

    private int cap(Player source) { return BASE_CAP + (int) passive(source, "fire_kindling", "cap", 0); }
    private void kindle(Cast cast, LivingEntity target, int amount) {
        if (target.isDead()) return;
        int ticks = EMBER_TICKS + (int) (passive(cast.source, "fire_kindling", "linger", 0) * 20);
        if (embers.add(cast.source, target, amount, cap(cast.source), ticks) >= SMOULDER) burn(cast, target, 60);
    }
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
            if (hit(cast, met, cast.power())) kindle(cast, met, cast.count("embers"));
            return true;
        }).onWall(at -> show(cast, at, aim, new FireVfx.Burst(.8)));
        return launch(shot, new FireVfx.Spark(shot.anchor));
    }
    private boolean wave(Cast cast) {
        double range = cast.value("range"), angle = cast.value("angle");
        Vector facing = Targeting.flat(cast.source);
        Location eye = cast.source.getEyeLocation();
        show(cast, new FireVfx.Wave(range, angle));
        Set<LivingEntity> seen = new HashSet<>();
        // The damage travels with the crest, so distant enemies are hit later.
        every(cast, 2, 2, 5, i -> {
            List<LivingEntity> reached = targeting.cone(cast.source, eye, facing, range * Math.min(1, (i + 1.5) / 5), angle).stream().filter(seen::add).toList();
            for (LivingEntity target : reached) if (hit(cast, target, cast.power() * (seen.size() - reached.size() + reached.indexOf(target) == 0 ? 1 : SECONDARY))) {
                kindle(cast, target, cast.count("embers"));
                shove(cast, target, eye, .45, .22);
            }
        });
        return true;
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
    private boolean geyser(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        int pulses = Math.max(1, cast.count("burn"));
        show(cast, at, Targeting.flat(cast.source), new FireVfx.Geyser(radius, pulses * 20));
        later(cast, FireVfx.Geyser.WARN, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 5), cast.power() * .75)) {
                kindle(cast, target, 2);
                controls.push(target, new Vector(0, .62, 0));
            }
            every(cast, 20, 20, pulses, i -> {
                for (LivingEntity target : targeting.around(cast.source, at, radius, 2)) if (hit(cast, target, cast.power() * .25 / pulses, com.customrpg.balance.DamagePool.DOT)) kindle(cast, target, 1);
            });
        });
        return true;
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
        if (!steps.isEmpty()) show(cast, cast.origin, way, new FireVfx.Trail(steps.stream().map(at -> frame.local(v(at))).toList(), life), VisualStage.STATUS);
        boolean moved = rush(cast, way, cast.value("distance"), 5, at -> {
            for (LivingEntity target : targeting.around(cast.source, at, 1.4, 2)) if (seen.add(target) && hit(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY))) kindle(cast, target, 2);
        }, body::end);
        if (!moved) return false;
        // The burning path: one ember a second for whoever stands in it.
        every(cast, 10, 20, life / 20, i -> {
            Set<LivingEntity> standing = new LinkedHashSet<>();
            for (Location at : steps) standing.addAll(targeting.around(cast.source, at, .7, 1.5));
            standing.forEach(target -> kindle(cast, target, 1));
        });
        return true;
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
                        if (hit(cast, met, cast.power() / 4)) kindle(cast, met, 1);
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
                    if (hit(cast, met, cast.power() * (bitten.isEmpty() ? 1 : SECONDARY) * (1 + count * cast.value("feast")))) kindle(cast, met, 2);
                    bitten.add(met.getUniqueId());
                    LivingEntity next = bitten.size() >= hops ? null : targeting.around(cast.source, met.getLocation(), 9, 5).stream().filter(t -> !bitten.contains(t.getUniqueId()))
                            .min(Comparator.<LivingEntity>comparingInt(t -> embers.count(cast.source, t) > 0 ? 0 : 1).thenComparingDouble(t -> t.getLocation().distanceSquared(met.getLocation()))).orElse(null);
                    int left = (int) (until - now());
                    if (next == null || left <= 0) anchor.end(); else hunt(cast, anchor, shot.at(), shot.velocity(), next, bitten, hops, left);
                    return true;
                }));
    }
    private boolean meteor(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        show(cast, at, Targeting.flat(cast.source), new FireVfx.Meteor(radius));
        later(cast, FireVfx.Meteor.FALL, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 6), cast.power() * .7)) {
                kindle(cast, target, cap(cast.source));
                controls.stun(cast.source, target, 20);
                shove(cast, target, at, .7, .5);
            }
            // The embers of the impact go off by themselves.
            later(cast, 24, () -> {
                for (LivingEntity target : embers.targets(cast.source))
                    if (target.getWorld().equals(at.getWorld()) && target.getLocation().distance(at) <= radius + 6) explode(cast, target, cast.power() * .3 / cap(cast.source), 2);
            });
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { if (invested(source)) kindle(proc(source, null), target, 1); }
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
        return total == 0 ? null : "§6餘燼 " + total;
    }
    @Override protected void onTick(long now) { if (now % 200 == 0) rebirth.values().removeIf(at -> at <= now); }
    @Override protected void onCancel(Player player) { Armor armor = armors.remove(player.getUniqueId()); if (armor != null) armor.anchor.end(); }
    @Override protected void onClear() { armors.values().forEach(armor -> armor.anchor.end()); armors.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO);
        return switch (skill) {
            case "fire_spark" -> new Preview(Timeline.of(34).each(t -> { if (t <= 12) a.move(new V(0, 0, t * 1.0)); else a.end(); }).add(0, new FireVfx.Spark(a)).add(12, new FireVfx.Burst(1), new V(0, 0, 12)), Stand.EYES);
            case "fire_wave" -> new Preview(new FireVfx.Wave(7, 100), Stand.FEET);
            case "fire_detonate" -> new Preview(Timeline.of(60).add(0, MarkField.sample(FireVfx::embers, 5), V.ZERO).add(30, new FireVfx.Detonation(5, 1.8)), Stand.AHEAD);
            case "fire_geyser" -> new Preview(new FireVfx.Geyser(2.5, 60), Stand.AHEAD);
            case "fire_rush" -> {
                List<V> steps = new ArrayList<>();
                for (int i = 0; i < 8; i++) steps.add(new V(0, 0, .6 + i * .95));
                yield new Preview(Timeline.of(70).each(t -> { if (t <= 5) a.move(new V(0, 0, t * 1.5)); else a.end(); }).add(0, new FireVfx.Trail(steps, 60)).add(0, new FireVfx.Rush(a)), Stand.FEET);
            }
            case "fire_armor" -> new Preview(Timeline.of(100).each(t -> { a.value = 4; a.phase = t / 40; }).add(0, new FireVfx.Armor(a, 90)), Stand.FEET);
            case "fire_serpent" -> new Preview(Timeline.of(96).each(t -> {
                double w = t * .11;
                V at = new V(Math.sin(w) * 4, 1 + Math.sin(w * 1.7) * .7, 5 - Math.cos(w) * 4);
                a.turn(at.sub(a.at()).length() < .01 ? V.FORWARD : at.sub(a.at())).move(at);
            }).add(0, new FireVfx.Serpent(a, 92)), Stand.FEET);
            case "fire_meteor" -> new Preview(new FireVfx.Meteor(5), Stand.AHEAD);
            case "fire_kindling" -> new Preview(MarkField.sample(FireVfx::embers, 1, 3, 5, 8), Stand.AHEAD);
            case "fire_wildfire" -> new Preview(new FireVfx.Spread(List.of(new V(3, .6, 1), new V(-2, .4, 3), new V(1, .5, -3))), Stand.AHEAD);
            case "fire_rebirth" -> new Preview(new FireVfx.Rebirth(), Stand.FEET);
            default -> null;
        };
    }
}
