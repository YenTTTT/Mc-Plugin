package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** The skills of the relics, one for each people. */
final class RelicArts extends ArtRuntime {
    RelicArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("pan_flip", this::panFlip).value("range", 2, 7).value("heal", 0, .08);
        active("shield_wall", this::shieldWall).value("seconds", 1, 6).value("steps", 1, 8);
        active("leaf_arrow", this::leafArrow).value("radius", 2, 5).value("range", 10, 40);
        active("falling_spear", this::fallingSpear).value("radius", 2, 5).value("seconds", 2, 6).value("heal", 0, .04);
        active("ancestors_anvil", this::ancestorsAnvil).value("radius", 2, 5);
        active("stone_clap", this::stoneClap).value("radius", 1.5, 4).value("stun", 0, 1.5);
        active("five_cuts", this::fiveCuts).value("range", 3, 12);
        second("pan_flip"); second("shield_wall").value("reach", 4, 10); second("leaf_arrow"); second("falling_spear"); second("ancestors_anvil"); second("stone_clap"); second("five_cuts");
    }

    // ---- halfling

    /** How long somebody who was flipped is worth another swing. */
    private static final int AIRBORNE = 22;
    private boolean panFlip(Cast cast) {
        Player player = cast.source;
        Anchor pan = new Anchor(v(player.getLocation()));
        show(cast, RelicVfx.panFlip(theme(cast), pan, 7));
        later(cast, 7, () -> {
            var met = hitAll(cast, targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), cast.value("range"), 120), cast.power());
            for (LivingEntity target : met) shove(cast, target, player.getLocation(), .12, .75);
            if (met.isEmpty()) return;
            later(cast, 14, () -> heal(cast, player, cast.value("heal")));
            then(cast, AIRBORNE, rest -> { pan.end(); serve(rest, met); });
        });
        return true;
    }
    /** The one nearest to the crosshair is the ball. */
    private void serve(Cast cast, List<LivingEntity> flying) {
        Player player = cast.source; Location eye = player.getEyeLocation();
        LivingEntity ball = flying.stream().filter(LivingEntity::isValid).filter(target -> !target.isDead()).min(Comparator.comparingDouble(target -> eye.getDirection().angle(Targeting.chest(target).toVector().subtract(eye.toVector())))).orElse(null);
        show(cast, RelicAgainVfx.batter(theme(cast), RelicAgainVfx.SWING, Math.clamp(eye.getDirection().getY(), 0, .7)));
        if (ball == null) return;
        boolean heavy = controls.boss(ball); Anchor trail = follow(cast, ball, ball.getHeight() * .55);
        later(cast, RelicAgainVfx.SWING, () -> {
            if (ball.isDead() || !ball.isValid()) { trail.end(); return; }
            Vector look = player.getEyeLocation().getDirection(), way = Targeting.flat(player); hit(cast, ball, cast.power());
            show(cast, ball.getLocation().add(0, ball.getHeight() * .55, 0), way, RelicAgainVfx.ball(theme(cast), trail, heavy, ball.getHeight() * .55));
            if (heavy) return;
            controls.push(ball, way.clone().multiply(1.35).setY(Math.clamp(look.getY() * 1.35, -.6, .7)));
            Set<UUID> met = new HashSet<>(Set.of(ball.getUniqueId()));
            every(cast, 1, 1, RelicAgainVfx.ROLL, i -> {
                for (LivingEntity other : targeting.around(player, ball.getLocation(), 1.6, 3)) {
                    if (!met.add(other.getUniqueId())) continue;
                    hit(cast, other, cast.power() * SECONDARY); controls.push(other, way.clone().multiply(.6).setY(.35));
                }
            });
        });
    }

    // ---- human

    private boolean shieldWall(Cast cast) {
        int hold = cast.ticks("seconds"); double steps = cast.value("steps");
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source), left = new Vector(way.getZ(), 0, -way.getX());
        Anchor standing = new Anchor(v(start));
        show(cast, RelicVfx.shieldWall(theme(cast), standing, hold, steps));
        LivingEntity aimed = targeting.aim(cast.source, 8);
        later(cast, 4, () -> strikeWall(cast, start, way, left, 1.6, cast.power() * .4, aimed, new HashSet<>()));
        Location middle = beside(start, way, 1.6, 0).add(0, 1.2, 0);
        wards.screen(cast, middle, 4, hold, at -> Math.abs(at.toVector().subtract(middle.toVector()).dot(way)) < .9);
        Set<UUID> met = new HashSet<>();
        every(cast, hold + 1, 1, 8, i -> strikeWall(cast, start, way, left, RelicVfx.wall(hold + i + 1, hold, steps), cast.power() * .6, aimed, met));
        later(cast, 8, () -> then(cast, hold - 8, rest -> { cast.stop(); standing.end(); openGap(rest, start, way, left, cast.power() * .6); }));
        return true;
    }
    /** What the wall has not dealt yet goes into the swords. Each of them follows the crosshair anew, but none turns back at the holder. */
    private void openGap(Cast cast, Location start, Vector way, Vector left, double unspent) {
        Player player = cast.source; Vector look = Targeting.flat(player), offset = player.getLocation().toVector().subtract(start.toVector());
        double ahead = look.dot(way), missing = 1.6 - offset.dot(way), side = offset.dot(left) + (ahead > .35 && missing > 0 ? look.dot(left) * missing / ahead : 0), at = Math.clamp(side, -3, 3), reach = cast.value("reach");
        Location gap = beside(start, way, 1.6, at).add(0, .95, 0); V[] aims = new V[RelicAgainVfx.SWORDS];
        show(cast, start, way, RelicAgainVfx.gap(theme(cast), at, gap.getY() - start.getY(), aims, reach));
        every(cast, RelicAgainVfx.THRUST - 2, RelicAgainVfx.APART, RelicAgainVfx.SWORDS, i -> {
            LivingEntity aimed = targeting.aim(player, reach + 6); Vector toward = aimed == null ? Targeting.flat(player) : Targeting.chest(aimed).toVector().subtract(gap.toVector());
            if (toward.lengthSquared() < 1e-4 || toward.clone().normalize().dot(way) < .2) toward = way.clone();
            Vector thrust = toward.normalize(); aims[i] = v(thrust);
            later(cast, 2, () -> {
                int met = 0;
                for (LivingEntity target : targeting.along(player, gap, thrust, targeting.reach(gap, thrust, reach), .6)) hit(cast, target, (unspent + cast.power()) / RelicAgainVfx.SWORDS * (++met == 1 ? 1 : SECONDARY));
            });
        });
    }
    private void strikeWall(Cast cast, Location start, Vector way, Vector left, double far, double k, LivingEntity aimed, Set<UUID> met) {
        Location wall = beside(start, way, far, 0);
        for (LivingEntity target : targeting.around(cast.source, wall, 4, 3)) {
            Vector off = target.getLocation().toVector().subtract(wall.toVector());
            if (Math.abs(off.dot(way)) > 1.3 || Math.abs(off.dot(left)) > 3.7 || !met.add(target.getUniqueId())) continue;
            hit(cast, target, k * share(aimed, target, met.size()));
            controls.push(target, way.clone().multiply(.45).setY(.15));
        }
    }

    // ---- elf

    private boolean leafArrow(Cast cast) {
        Player player = cast.source; double radius = cast.value("radius"), speed = 1.7;
        Vector way = player.getEyeLocation().getDirection();
        Shot shot = shoot(cast, player.getEyeLocation().add(way.clone().multiply(.8)).add(0, -.2, 0), way.multiply(speed)).thickness(.5).life((int) Math.ceil(cast.value("range") / speed));
        Consumer<Location> open = at -> {
            Location floor = targeting.ground(at, 1, 5), middle = floor == null ? at : floor;
            Storm storm = new Storm(middle, radius);
            show(cast, middle, Targeting.flat(player), RelicVfx.leafStorm(theme(cast), storm.anchor, radius));
            every(cast, 6, 8, 4, i -> whirl(cast, storm, cast.power() * .125));
            later(cast, WHIRL, () -> { if (!storm.carried) storm.anchor.end(); });
            then(cast, WHIRL, wind -> carry(wind, storm));
        };
        return launch(shot.onHit((arrow, target) -> { hit(cast, target, cast.power() * .5); open.accept(target.getLocation()); return true; }).onWall(open).onEnd(open), RelicVfx.leafArrow(theme(cast), shot.anchor));
    }
    private static final int WHIRL = 32, CARRIED = 40;
    private static final class Storm {
        final double radius; final Anchor anchor; Location at, goal; boolean carried;
        Storm(Location at, double radius) { this.at = goal = at; this.radius = radius; anchor = new Anchor(v(at)); }
    }
    private void whirl(Cast cast, Storm storm, double k) { for (LivingEntity target : strikeAround(cast, storm.at, storm.radius, k)) shove(cast, target, storm.at, -.18, .05); }
    /** The first gust lets the leaves whirl on for a while; every later one only turns them. */
    private void carry(Cast wind, Storm storm) {
        storm.carried = true; long until = now() + CARRIED; steer(wind, storm);
        every(wind, 1, 1, CARRIED, i -> drift(wind, storm));
        every(wind, 8, 8, 4, i -> whirl(wind, storm, wind.power() / 4));
        later(wind, CARRIED, storm.anchor::end);
        offer(wind, storm, until);
    }
    private void offer(Cast wind, Storm storm, long until) {
        // A breath between two gusts, so that hammering the key does not fill the air with them.
        later(wind, 8, () -> { if (until - now() > 4) then(wind, (int) (until - now()), more -> { steer(more, storm); offer(wind, storm, until); }); });
    }
    private void steer(Cast wind, Storm storm) {
        Location goal = targeting.aimGround(wind.source, 24); if (goal != null) storm.goal = goal;
        show(wind, storm.at, flat(storm.at, storm.goal), RelicAgainVfx.gust(theme(wind), storm.radius));
    }
    private void drift(Cast wind, Storm storm) {
        Vector way = storm.goal.toVector().subtract(storm.at.toVector()).setY(0); double left = way.length();
        if (left < .1) return;
        Vector step = way.normalize().multiply(Math.min(left, .6)); Location next = targeting.ground(storm.at.clone().add(step), 1, 3);
        if (next == null || targeting.protectedAt(next) || !targeting.clear(storm.at.clone().add(0, 1.3, 0), next.clone().add(0, 1.3, 0))) return;
        for (LivingEntity target : targeting.around(wind.source, storm.at, storm.radius, 3)) if (!controls.boss(target)) controls.push(target, step.clone().setY(.04));
        storm.at = next; storm.anchor.move(v(next));
    }

    // ---- angel

    private boolean fallingSpear(Cast cast) {
        Location at = targeting.aimGround(cast.source, 16);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int seconds = cast.count("seconds");
        Anchor standing = new Anchor(v(at));
        show(cast, at, Targeting.flat(cast.source), RelicVfx.fallingSpear(theme(cast), standing, 16, seconds * 20, radius));
        later(cast, 17, () -> then(cast, seconds * 20 - 1, rest -> { cast.stop(); standing.end(); recall(rest, at); }));
        later(cast, 16, () -> strikeAround(cast, at, radius, cast.power() * .7));
        every(cast, 17, 20, seconds, i -> {
            for (Player friend : targeting.allies(cast.source, at, radius)) heal(cast, friend, cast.value("heal"));
            if (i > 0) strikeAround(cast, at, radius, cast.power() * .3 / (seconds - 1));
        });
        return true;
    }
    /** The way back ends at the holder, wherever he has gone meanwhile. */
    private void recall(Cast cast, Location from) {
        Player player = cast.source; Location start = from.clone().add(0, 1.1, 0); int pull = RelicAgainVfx.PULL;
        int flight = (int) Math.clamp(Math.ceil(start.distance(player.getLocation()) / 1.5), 5, 16); Anchor spear = new Anchor(v(start)); Set<UUID> met = new HashSet<>();
        show(cast, start, Targeting.flat(player), RelicAgainVfx.recall(theme(cast), spear, pull + flight));
        every(cast, pull, 1, flight + 1, i -> {
            Vector way = player.getLocation().add(0, .9, 0).toVector().subtract(start.toVector()); double whole = way.length(); if (whole > .1) way.multiply(1 / whole);
            // It stops with its end before the holder's hand; whoever stands at either half of it is hit.
            double gone = Math.max(0, whole - RelicAgainVfx.HALF - .9) * i / flight; Location at = start.clone().add(way.clone().multiply(gone));
            spear.move(v(at)).turn(v(way));
            for (double along : new double[]{0, Math.min(RelicAgainVfx.HALF, whole - gone)}) for (LivingEntity target : targeting.around(player, at.clone().add(way.clone().multiply(along)).add(0, -1, 0), 1.2, 2.5)) if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * (met.size() == 1 ? 1 : SECONDARY));
            if (i == flight) spear.end();
        });
    }

    // ---- dwarf

    private static final int LISTENS = 60;
    private boolean ancestorsAnvil(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 12);
        if (target == null) return noTarget(cast.source);
        Location at = beside(target.getLocation(), new Vector(0, 0, 1), 0, 0); double radius = cast.value("radius");
        Anchor anvil = new Anchor(v(at));
        show(cast, at, flat(cast.source.getLocation(), at), RelicVfx.ancestorsAnvil(theme(cast), anvil, 10, 18, 8, radius));
        later(cast, 10, () -> { for (LivingEntity under : strikeAround(cast, at, 2, cast.power() * .25)) controls.stun(cast.source, under, 8); });
        every(cast, 18, 8, 3, i -> strikeAround(cast, at, radius, cast.power() * .25));
        later(cast, 34, () -> listen(cast, at, anvil, radius, 0));
        return true;
    }
    /** The anvil stays as long as he may still be asked. */
    private void listen(Cast cast, Location at, Anchor anvil, double radius, int said) {
        if (said == RelicAgainVfx.REMARKS) { later(cast, 10, anvil::end); return; }
        later(cast, LISTENS, anvil::end);
        then(cast, LISTENS, rest -> {
            cast.stop(); show(cast, at, flat(cast.source.getLocation(), at), RelicAgainVfx.remark(theme(rest), said, .94 - anvil.phase * .05, radius));
            later(rest, RelicAgainVfx.REMARK, () -> {
                anvil.phase++;
                for (LivingEntity target : strikeAround(rest, at, radius, rest.power() / RelicAgainVfx.REMARKS)) controls.slow(rest.source, target, .3, 30);
                listen(rest, at, anvil, radius, said + 1);
            });
        });
    }

    // ---- golem

    private boolean stoneClap(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 9);
        if (target == null) return noTarget(cast.source);
        Location at = beside(target.getLocation(), new Vector(0, 0, 1), 0, 0); double radius = cast.value("radius");
        Anchor fists = new Anchor(v(at));
        show(cast, at, flat(cast.source.getLocation(), at), RelicVfx.stoneClap(theme(cast), fists, 14, radius));
        later(cast, 14, () -> {
            for (LivingEntity met : strikeAround(cast, at, radius, cast.power())) controls.stun(cast.source, met, cast.ticks("stun"));
            then(cast, 50, rest -> { fists.end(); thumb(rest, target, at); });
        });
        return true;
    }
    /** Under the one in the crosshair; without one under the one who was applauded, or on the bare ground. */
    private void thumb(Cast cast, LivingEntity applauded, Location clapped) {
        Player player = cast.source; LivingEntity aimed = targeting.aim(player, 9);
        LivingEntity target = aimed == null && targeting.enemy(player, applauded) && applauded.getLocation().distance(player.getLocation()) <= 12 ? applauded : aimed;
        Location ground = target == null ? targeting.aimGround(player, 9) : beside(target.getLocation(), new Vector(0, 0, 1), 0, 0), at = ground == null ? clapped : ground;
        show(cast, at, flat(player.getLocation(), at), RelicAgainVfx.thumb(theme(cast)));
        later(cast, RelicAgainVfx.UP, () -> {
            for (LivingEntity met : strikeAround(cast, at, RelicAgainVfx.THUMB, cast.power())) if (!controls.boss(met)) controls.push(met, new Vector(0, .9, 0));
        });
    }

    // ---- dark elf

    private static final int LINGERS = 60;
    private boolean fiveCuts(Cast cast) {
        Player player = cast.source; LivingEntity target = targeting.aim(player, cast.value("range"));
        if (target == null) return noTarget(player);
        Location home = player.getLocation(); Anchor shade = new Anchor(v(home));
        show(cast, home, Targeting.flat(player), RelicAgainVfx.shade(theme(cast), shade, 21 + LINGERS));
        show(cast, Targeting.chest(target), flat(player.getLocation(), target.getLocation()), RelicVfx.fiveCuts(theme(cast), 5, 4, 21));
        hub.stealth().hide(player, 21, () -> {});
        controls.slow(player, target, .4, 24);
        every(cast, 5, 4, 4, i -> hit(cast, target, cast.power() * .15));
        later(cast, 19, () -> {
            Location behind = targeting.landing(player, target.getLocation().add(flat(player.getLocation(), target.getLocation()).multiply(1.6)));
            if (behind == null || behind.distance(target.getLocation()) > 3) return;
            behind.setDirection(flat(behind, target.getLocation())); blink(cast, behind);
        });
        later(cast, 21, () -> {
            hub.stealth().reveal(player);
            hit(cast, target, cast.power() * .4);
            for (LivingEntity other : targeting.around(player, target.getLocation(), 2.5)) if (other != target) hit(cast, other, cast.power() * .4 * SECONDARY);
            later(cast, LINGERS, shade::end);
            then(cast, LINGERS, rest -> { cast.stop(); sixth(rest, target, home, shade, cast.value("range")); });
        });
        return true;
    }
    /** The sixth cut looks for the one who took the first five; if he is gone, for the one in the crosshair. */
    private void sixth(Cast cast, LivingEntity first, Location home, Anchor shade, double range) {
        Player player = cast.source; boolean there = targeting.enemy(player, first) && first.getLocation().distance(player.getLocation()) <= range + 4;
        LivingEntity target = there ? first : targeting.aim(player, range); int fall = RelicAgainVfx.DROP;
        hub.stealth().hide(player, fall + 2, () -> {});
        if (target != null) {
            Location at = target.getLocation(); controls.slow(player, target, .5, fall);
            show(cast, at, flat(player.getLocation(), at), RelicAgainVfx.sixth(theme(cast), target.getHeight()));
            later(cast, fall, () -> {
                if (!target.isDead() && target.getLocation().distance(at) < 2.5) hit(cast, target, cast.power());
                for (LivingEntity other : targeting.around(player, at, 2, 3)) if (other != target) hit(cast, other, cast.power() * SECONDARY);
            });
        }
        later(cast, fall + 2, () -> {
            shade.end(); hub.stealth().reveal(player); Location back = targeting.landing(player, home);
            if (back == null || back.distance(home) > 1.5) return;
            back.setDirection(target == null ? home.getDirection() : flat(back, target.getLocation())); blink(cast, back);
        });
    }
}
