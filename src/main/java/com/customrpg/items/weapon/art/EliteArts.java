package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the weapons that elites drop. */
final class EliteArts extends ArtRuntime {
    /** Two guards beside a holder: how many strokes they still owe, and when they made the last one. */
    private static final class Watch {
        final Cast cast; final Anchor post; final long since; int left; long last;
        Watch(Cast cast, Anchor post, int left, long now) { this.cast = cast; this.post = post; this.left = left; since = last = now; }
    }
    private static final int STROKE = 3;
    private final Map<UUID, Watch> watches = new HashMap<>();

    EliteArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("torn_shadow", this::tornShadow).value("range", 3, 12);
        second("torn_shadow");
        active("honey_throw", this::honeyThrow).value("radius", 1.5, 4).value("slow", 0, .8).value("seconds", 1, 5);
        second("honey_throw");
        active("black_banner", this::blackBanner).value("radius", 3, 8).value("seconds", 3, 12).value("weaken", 0, .3).value("rally", 0, .1);
        second("black_banner");
        active("silk_pull", this::silkPull).value("range", 3, 12);
        second("silk_pull").value("range", 3, 12).value("hold", .5, 2);
        active("year_rings", this::yearRings).value("radius", 3, 6).value("heal", 0, .06);
        second("year_rings");
        active("two_faces", this::twoFaces).value("range", 3, 7).value("shield", 0, .15);
        second("two_faces").value("range", 3, 9).value("shield", 0, .15);
        active("three_runs", this::threeRuns).value("range", 5, 16).value("radius", 1.5, 4);
        second("three_runs").value("hold", .5, 2);
        active("lure_lantern", this::lureLantern).value("reach", 4, 10).value("seconds", 1, 4).value("radius", 2, 5);
        second("lure_lantern");
        active("sworn_guards", this::swornGuards).value("radius", 2.5, 5).value("strokes", 3, 10).value("seconds", 4, 12);
        second("sworn_guards").value("range", 6, 20);
    }
    /** Steps to the far side of a target and looks back at it. False when there is no room to stand. */
    private boolean stepBehind(Cast cast, LivingEntity target) {
        Vector way = flat(cast.source.getLocation(), target.getLocation());
        Location behind = targeting.landing(cast.source, target.getLocation().add(way.clone().multiply(1.6)));
        if (behind == null || behind.distance(target.getLocation()) > 3) return false;
        behind.setDirection(way.multiply(-1)); return blink(cast, behind);
    }
    private boolean tornShadow(Cast cast) {
        Player player = cast.source; LivingEntity target = targeting.aim(player, cast.value("range"));
        if (target == null) return noTarget(player);
        Location from = player.getLocation(); Vector way = flat(from, target.getLocation()); int watch = 80;
        show(cast, from, way, EliteVfx.tornShadow(theme(cast), v(target.getLocation()).sub(v(from)), 3, 10));
        controls.slow(player, target, .4, 12);
        later(cast, 3, () -> {
            if (!stepBehind(cast, target)) return;
            Anchor post = new Anchor(v(from));
            show(cast, from, way, EliteVfx.sentry(theme(cast), post, 7 + watch));
            later(cast, 7, () -> then(cast, watch, back -> { post.end(); relieve(back, from); }));
        });
        later(cast, 10, () -> hit(cast, target, cast.power()));
        return true;
    }
    /** The shadow at the old post runs over to the holder, then the holder stands at the old post again. */
    private void relieve(Cast cast, Location post) {
        Location here = cast.source.getLocation(); Vector way = flat(post, here); double length = here.toVector().setY(0).distance(post.toVector().setY(0));
        int dash = (int) Math.clamp(Math.ceil(length / 1.5), 4, 10);
        show(cast, post, way, EliteAgainVfx.relief(theme(cast), v(here).sub(v(post)), dash));
        sweep(cast, 1, dash, i -> post.clone().add(here.toVector().subtract(post.toVector()).multiply((i + 1.0) / dash)), 1.4, cast.power(), null);
        later(cast, dash + 1, () -> {
            Location home = targeting.landing(cast.source, post);
            if (home != null) { home.setDirection(way); blink(cast, home); }
        });
    }
    private boolean honeyThrow(Cast cast) {
        Location at = targeting.aimGround(cast.source, 14);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int hold = cast.ticks("seconds"); Location from = cast.source.getLocation(); Anchor pot = new Anchor(v(from));
        show(cast, from, flat(from, at), EliteVfx.honeyThrow(theme(cast), pot, v(at).sub(v(from)), 12, radius, hold));
        later(cast, 12, () -> { strikeAround(cast, at, radius, cast.power()); then(cast, hold, paw -> { cast.stop(); bearPaw(paw, pot, at, radius, cast.value("slow")); }); });
        every(cast, 12, 10, hold / 10, i -> { for (LivingEntity target : targeting.around(cast.source, at, radius)) controls.slow(cast.source, target, cast.value("slow"), 15); });
        return true;
    }
    /** The honey still sticks while the paw comes down, then it is gone. */
    private void bearPaw(Cast cast, Anchor pot, Location at, double radius, double slow) {
        Vector way = Targeting.flat(cast.source); int down = 9;
        show(cast, at, way, EliteAgainVfx.bearPaw(theme(cast), radius, down, cast.source.getLocation().distance(at) - 1.6));
        for (LivingEntity target : targeting.around(cast.source, at, radius)) controls.slow(cast.source, target, slow, down);
        later(cast, down, () -> { pot.end(); for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) controls.push(target, way.clone().multiply(.9).setY(.35)); });
    }
    private boolean blackBanner(Cast cast) {
        Location at = beside(cast.source.getLocation(), Targeting.flat(cast.source), 1.6, -.8); double radius = cast.value("radius"); int ticks = cast.ticks("seconds"); Anchor pole = new Anchor(v(at));
        show(cast, at, Targeting.flat(cast.source), EliteVfx.blackBanner(theme(cast), pole, radius, ticks));
        later(cast, 5, () -> { for (LivingEntity target : strikeAround(cast, at, 3, cast.power())) shove(cast, target, at, 0, .3); });
        every(cast, 6, 10, ticks / 10, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, radius)) controls.weaken(cast.source, target, cast.value("weaken"), 15);
            for (Player friend : targeting.allies(cast.source, at, radius)) wards.rally(friend, cast.value("rally"), 15);
        });
        later(cast, 8, () -> then(cast, ticks - 8, pull -> { cast.stop(); pole.end(); pullFlag(pull, at); }));
        return true;
    }
    /** Out of the ground and home, wherever the holder is by then. */
    private void pullFlag(Cast cast, Location from) {
        Player player = cast.source; Anchor flag = new Anchor(v(from)).turn(v(flat(from, player.getLocation())));
        int free = 4, fly = (int) Math.clamp(Math.ceil(from.distance(player.getLocation()) / 1.3), 4, 16); Location[] at = {from};
        show(cast, from, flat(from, player.getLocation()), EliteAgainVfx.pulledFlag(theme(cast), flag, free, fly));
        every(cast, free, 1, fly, i -> {
            Vector way = Targeting.flat(player), left = player.getLocation().toVector().add(new Vector(-way.getZ(), 0, way.getX()).multiply(.6)).subtract(at[0].toVector());
            at[0] = at[0].clone().add(left.clone().multiply(1.0 / (fly - i))); flag.move(v(at[0]));
            if (left.clone().setY(0).lengthSquared() > .04) flag.turn(v(left.setY(0)));
        });
        sweep(cast, free - 1, fly + 1, i -> at[0], 1.5, cast.power(), null);
    }
    /** The thread sticks to the enemy under the crosshair, else to the block there, and goes only where somebody can stand. Where nobody can, the enemy comes over instead. */
    private boolean silkPull(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); LivingEntity target = targeting.aim(player, range); Location here = player.getLocation(), eye = player.getEyeLocation(), end, goal;
        if (target != null) { end = Targeting.chest(target); goal = targeting.landing(player, target.getLocation().subtract(flat(here, target.getLocation()).multiply(1.5 + target.getWidth() / 2))); if (goal != null && !targeting.clear(eye, goal.clone().add(0, 1, 0))) goal = null; }
        else {
            double reach = targeting.reach(eye, eye.getDirection(), range);
            if (reach >= range) return refuse(player, "絲線什麼都沒黏到。");
            end = eye.clone().add(eye.getDirection().multiply(reach)); goal = targeting.landing(player, eye.clone().add(eye.getDirection().multiply(Math.max(0, reach - .7))));
            if (goal == null || goal.distance(here) < 1.5 || !targeting.clear(eye, goal.clone().add(0, 1, 0))) return refuse(player, "黏得到，但是那裡沒地方站。");
        }
        Location landing = goal; int stick = 4, fly = goal == null ? 6 : (int) Math.clamp(Math.ceil(goal.distance(here) / 1.4), 3, 8);
        Anchor hand = follow(cast, player, 1.1); Vector way = flat(here, end);
        show(cast, here, way, EliteVfx.silkPull(theme(cast), hand, v(end), stick, fly, target != null));
        if (target != null) controls.slow(player, target, .4, stick + fly);
        later(cast, stick, () -> {
            if (landing == null) shove(cast, target, here, -.8, .3); else if (landing.distance(here) > .8) leap(cast, landing, fly, landing.getY() > here.getY() + 1 ? 1.1 : .5, () -> {});
        });
        later(cast, stick + fly + 1, () -> { if (target != null) hit(cast, target, cast.power()); offerCocoon(cast, target, 60); });
        return true;
    }
    /** Whom the holder looks at is wrapped, else the one the thread led to. With nobody there the offer stays. */
    private void offerCocoon(Cast cast, LivingEntity bitten, int ticks) {
        long until = now() + ticks;
        then(cast, ticks, wrap -> {
            double range = wrap.value("range"); LivingEntity seen = targeting.aim(wrap.source, range), target = seen != null ? seen : bitten;
            if (target == null || target.isDead() || target.getLocation().distance(wrap.source.getLocation()) > range + 1) { noTarget(wrap.source); offerCocoon(cast, bitten, (int) (until - now())); return; }
            int tight = 7, hold = wrap.ticks("hold");
            show(wrap, target.getLocation(), flat(wrap.source.getLocation(), target.getLocation()), EliteAgainVfx.cocoon(theme(wrap), follow(wrap, target, 0), target.getWidth(), target.getHeight(), tight, tight + hold));
            controls.slow(wrap.source, target, .5, tight);
            later(wrap, tight, () -> { hit(wrap, target, wrap.power()); controls.root(wrap.source, target, hold); });
        });
    }
    private boolean yearRings(Cast cast) {
        Location at = cast.source.getLocation(); double radius = cast.value("radius"); int bloom = 22, rest = 50; Set<UUID> met = new HashSet<>(); Anchor rings = new Anchor(v(at));
        show(cast, EliteVfx.yearRings(theme(cast), rings, bloom, radius, rest));
        every(cast, 1, 1, bloom - 3, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, EliteVfx.growth(i + 1, bloom, radius))) if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * .6 * (met.size() == 1 ? 1 : SECONDARY));
        });
        later(cast, bloom, () -> {
            show(cast, at, new Vector(0, 0, 1), EliteVfx.ringBloom(radius)); strikeAround(cast, at, radius, cast.power() * .4); heal(cast, cast.source, cast.value("heal"));
            then(cast, rest, back -> { rings.end(); countDown(back, at, radius); });
        });
        return true;
    }
    /** The outermost ring takes everybody it reaches along to the middle, wherever the holder is now. */
    private void countDown(Cast cast, Location at, double radius) {
        LivingEntity aimed = targeting.aim(cast.source, radius * 2); Set<UUID> met = new HashSet<>(); int ticks = 15;
        show(cast, at, Targeting.flat(cast.source), EliteAgainVfx.countDown(theme(cast), ticks, radius));
        every(cast, 1, 1, ticks, i -> {
            double now = EliteAgainVfx.shrink(i + 1, ticks, radius);
            for (LivingEntity target : targeting.around(cast.source, at, radius)) {
                double away = target.getLocation().toVector().subtract(at.toVector()).setY(0).length();
                if (away + .3 < now) continue;
                if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * share(aimed, target, met.size()));
                if (away > 1.3) shove(cast, target, at, -Math.min(.42, .5 * (away - 1.2)), 0);
            }
        });
    }
    private boolean twoFaces(Cast cast) {
        Player player = cast.source; int spun = 20, wait = 60; Location at = player.getLocation(); Anchor pole = new Anchor(v(at));
        show(cast, EliteVfx.twoFaces(theme(cast), pole, 6, 7, spun + wait));
        later(cast, 4, () -> { for (Player friend : targeting.allies(player, player.getLocation(), 5)) shield(cast, friend, cast.value("shield"), 100); });
        every(cast, 6, 7, 3, i -> hitAll(cast, targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), cast.value("range"), 120), cast.power() / 3));
        later(cast, spun + 1, () -> then(cast, wait, side -> { pole.end(); pickSide(side); }));
        return true;
    }
    private void pickSide(Cast cast) {
        Player player = cast.source; LivingEntity foe = targeting.aim(player, cast.value("range"));
        if (foe == null) {
            show(cast, EliteAgainVfx.blueSide(theme(cast), 4));
            for (Player friend : targeting.allies(player, player.getLocation(), 5)) shield(cast, friend, cast.value("shield"), 100);
            return;
        }
        int down = 7; Location at = foe.getLocation(); controls.slow(player, foe, .5, down);
        show(cast, at, flat(player.getLocation(), at), EliteAgainVfx.purpleSide(theme(cast), down));
        later(cast, down, () -> {
            hit(cast, foe, cast.power());
            for (LivingEntity other : targeting.around(player, at, 1.6)) if (!other.equals(foe)) hit(cast, other, cast.power() * SECONDARY);
        });
    }
    private boolean threeRuns(Cast cast) {
        Location goal = targeting.aimGround(cast.source, cast.value("range")), from = cast.source.getLocation();
        if (goal == null) return noGround(cast.source);
        Vector way = flat(from, goal); int meet = 14; V end = new V(0, 0, goal.toVector().subtract(from.toVector()).setY(0).length()); VfxPlace place = new VfxPlace(from, way); Set<UUID> met = new HashSet<>(); Anchor props = new Anchor(v(goal));
        show(cast, from, way, EliteVfx.threeRuns(theme(cast), props, v(goal).sub(v(from)), meet));
        every(cast, 1, 1, meet, i -> {
            for (int lane = -1; lane <= 1; lane++) for (LivingEntity target : targeting.around(cast.source, place.at(EliteVfx.run(lane, (i + 1.0) / meet, end)), 1.1))
                if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * .4 * (met.size() == 1 ? 1 : SECONDARY));
        });
        later(cast, meet + 1, () -> { for (LivingEntity target : strikeAround(cast, goal, cast.value("radius"), cast.power() * .6)) shove(cast, target, goal, 0, .5);
            int wait = 60; double radius = cast.value("radius");
            show(cast, goal, way, EliteAgainVfx.props(theme(cast), props, wait, radius));
            then(cast, wait, dig -> {
                int drop = 5, hold = dig.ticks("hold"); props.end();
                show(dig, goal, way, EliteAgainVfx.caveIn(theme(dig), drop, drop + hold, radius));
                later(dig, drop, () -> { for (LivingEntity target : strikeAround(dig, goal, radius, dig.power())) controls.root(dig.source, target, hold); });
            });
        });
        return true;
    }
    private boolean lureLantern(Cast cast) {
        Location at = targeting.aimGround(cast.source, 12);
        if (at == null) return noGround(cast.source);
        int ticks = cast.ticks("seconds"); double reach = cast.value("reach"), radius = cast.value("radius"); Anchor light = new Anchor(v(at));
        show(cast, at, Targeting.flat(cast.source), EliteVfx.lureLantern(theme(cast), light, ticks, reach, radius));
        every(cast, 6, 5, ticks / 5 - 1, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, reach)) {
                if (i == 0 && target instanceof Mob mob && !controls.boss(target)) mob.setTarget(null);
                if (target.getLocation().distance(at) > 1.1) shove(cast, target, at, -.26, .04);
            }
        });
        later(cast, 6, () -> then(cast, ticks - 7, tour -> { cast.stop(); light.end(); leadAway(tour, at, reach, radius, cast.power()); }));
        later(cast, ticks, () -> strikeAround(cast, at, radius, cast.power()));
        return true;
    }
    /** The light walks to the crosshair and draws the others along. There it bursts for both presses together. */
    private void leadAway(Cast cast, Location from, double reach, double radius, double burst) {
        Location aim = targeting.aimGround(cast.source, 14), goal = aim == null ? from : aim; Vector way = goal.toVector().subtract(from.toVector()); double far = way.length();
        int walk = (int) Math.clamp(Math.ceil(far / .45), 8, 30), end = walk + 6; Vector ahead = far < .5 ? Targeting.flat(cast.source) : flat(from, goal); Anchor guide = new Anchor(v(from));
        show(cast, from, ahead, EliteAgainVfx.guide(theme(cast), guide, v(from), walk, end, radius));
        every(cast, 1, 1, end - 1, i -> {
            Location now = from.clone().add(way.clone().multiply(Math.min(1, (i + 1.0) / walk))); guide.move(v(now));
            for (LivingEntity target : targeting.around(cast.source, now, reach)) {
                double away = target.getLocation().distance(now);
                if (away > 1.1) shove(cast, target, now, -Math.min(.5, .5 * (away - 1)), 0);
            }
        });
        later(cast, end, () -> strikeAround(cast, goal, radius, burst + cast.power()));
    }
    private boolean swornGuards(Cast cast) {
        Player player = cast.source; int ticks = cast.ticks("seconds"); Anchor post = follow(cast, player, 0).turn(v(Targeting.flat(player)));
        Watch watch = new Watch(cast, post, cast.count("strokes"), now()), old = watches.put(player.getUniqueId(), watch);
        if (old != null) { old.post.end(); old.cast.stop(); }
        show(cast, EliteVfx.guards(theme(cast), post, ticks, STROKE));
        later(cast, 5, () -> offerOrder(watch, ticks - 5)); later(cast, ticks, () -> dismiss(watch));
        return true;
    }
    private void dismiss(Watch watch) { watch.post.end(); watch.cast.stop(); watches.remove(watch.cast.source.getUniqueId(), watch); }
    /** Both guards strike whom the holder looks at, or whoever is near. Without anybody the stroke is only for show and costs nothing. */
    private void stroke(Watch watch, boolean show) {
        Cast cast = watch.cast; Player player = cast.source; double radius = cast.value("radius"); boolean any = !targeting.around(player, player.getLocation(), radius).isEmpty();
        if (watch.left <= 0 || !any && !show) return;
        watch.last = now(); watch.post.phase++; watch.post.value = now() - watch.since;
        if (!any) return;
        later(cast, STROKE, () -> {
            LivingEntity aimed = targeting.aim(player, radius); int met = 0;
            for (LivingEntity target : targeting.around(player, player.getLocation(), radius)) hit(cast, target, cast.power() / cast.count("strokes") * share(aimed, target, ++met));
            if (--watch.left == 0) { close(cast); later(cast, 6, () -> dismiss(watch)); }
        });
    }
    /** Sent away, the guards spend all strokes they still owe at once. */
    private void offerOrder(Watch watch, int ticks) {
        long until = now() + ticks;
        then(watch.cast, ticks, go -> {
            Player player = go.source; LivingEntity target = targeting.aim(player, go.value("range"));
            if (target == null) { noTarget(player); offerOrder(watch, (int) (until - now())); return; }
            double each = (watch.cast.power() * watch.left / watch.cast.count("strokes") + go.power()) / 2; int fly = (int) Math.clamp(Math.ceil(target.getLocation().distance(player.getLocation()) / 1.4), 5, 10), apart = 4;
            watch.post.phase = -1; dismiss(watch); controls.slow(player, target, .5, fly + apart);
            show(go, EliteAgainVfx.sentGuards(theme(go), follow(go, target, 0), fly, apart));
            for (int i = 0; i < 2; i++) later(go, fly + i * apart, () -> {
                hit(go, target, each);
                for (LivingEntity other : targeting.around(player, target.getLocation(), 1.8)) if (!other.equals(target)) hit(go, other, each * SECONDARY);
            });
        });
    }
    @Override public void swung(Player source) {
        Watch watch = watches.get(source.getUniqueId());
        if (watch != null && now() - watch.last >= 8) stroke(watch, true);
    }
    @Override protected void onTick(long now) {
        watches.values().removeIf(watch -> !alive(watch.cast));
        for (Watch watch : watches.values()) { watch.post.turn(v(Targeting.flat(watch.cast.source))); if (now - watch.last >= 20 && now % 2 == 0) stroke(watch, false); }
    }
    @Override protected void onCancel(Player player) { watches.remove(player.getUniqueId()); }
    @Override protected void onClear() { watches.clear(); }
}
