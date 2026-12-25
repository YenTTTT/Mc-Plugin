package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Supplier;

/** The skills of firearms. */
final class GunArts extends ArtRuntime {
    /** How far the bullets of the second presses fly in one tick. */
    private static final double QUICK = 2, HEAVY = 2.6;
    /** Ticks: how long a slowed leg stays slow, how long the ball flies, how long at least after it was sent elsewhere, how long the hole stays open. */
    private static final int LIMP = 40, FALL = 34, TURN = 12, OPEN = 60;
    GunArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("powder_jump", this::powderJump).value("range", 4, 9).value("back", .4, 1.6);
        second("powder_jump").value("range", 12, 32).value("slow", 0, .5).value("ground", .2, 1);
        active("both_barrels", this::bothBarrels).value("range", 3, 8);
        second("both_barrels").value("range", 10, 30);
        active("bell_bullet", this::bellBullet).value("targets", 1, 6).value("range", 3, 10);
        second("bell_bullet");
        active("eight_embers", this::eightEmbers).value("range", 12, 36);
        second("eight_embers").value("radius", 2, 6);
        active("mortar", this::mortar).value("range", 12, 32).value("radius", 2, 6);
        second("mortar").value("core", 1, 3);
        active("hole_in_the_world", this::hole).value("range", 16, 48);
        second("hole_in_the_world").value("radius", 1.5, 4);
    }
    private static Location muzzle(Player player) {
        Vector way = player.getEyeLocation().getDirection();
        return player.getEyeLocation().add(way.clone().multiply(.9)).add(new Vector(-way.getZ(), 0, way.getX()).multiply(.25)).add(0, -.25, 0);
    }
    private void recoil(Player player, double strength, double lift) { player.setVelocity(Targeting.flat(player).multiply(-strength).setY(lift)); player.setFallDistance(0); }

    private boolean powderJump(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); Vector way = player.getEyeLocation().getDirection();
        Anchor smoke = new Anchor(v(muzzle(player))); show(cast, muzzle(player), way, GunVfx.muzzle(theme(cast), 1, range, Math.toRadians(25), smoke));
        hitAll(cast, targeting.cone(player, player.getEyeLocation(), way, range, 55), cast.power());
        recoil(player, cast.value("back"), .42); wards.ward(player, .3, 12);
        later(cast, 2, () -> then(cast, 48, shot -> { smoke.end(); partingShot(shot); }));
        return true;
    }
    /** From the air it kicks once more, away from where the holder looks. */
    private void partingShot(Cast cast) {
        Player player = cast.source; boolean flying = !player.isOnGround(); double range = cast.value("range"), k = cast.power() * (flying ? 1 : cast.value("ground"));
        Location from = muzzle(player); LivingEntity aimed = targeting.aim(player, range); Vector way = sight(player, aimed, range).toVector().subtract(from.toVector()).normalize();
        Shot shot = shoot(cast, from, way.multiply(QUICK)).life((int) Math.ceil(range / QUICK)).homing(aimed, .3).onHit((bullet, target) -> {
            if (!hit(cast, target, k)) return true;
            controls.slow(cast.source, target, cast.value("slow"), LIMP);
            show(cast, target.getLocation(), bullet.velocity().setY(0), GunAgainVfx.splints(theme(cast), follow(cast, target, 0), LIMP, target.getWidth()));
            return true;
        });
        launch(shot, GunAgainVfx.parting(theme(cast), shot.anchor));
        if (!flying) return;
        show(cast, GunAgainVfx.puff(theme(cast))); recoil(player, .5, .3);
    }
    /** What the holder looks at: the chest of the enemy, or the first wall, or the end of the range. */
    private Location sight(Player player, LivingEntity aimed, double range) {
        Location eye = player.getEyeLocation(); Vector way = eye.getDirection();
        return aimed == null ? eye.add(way.multiply(Math.max(1.5, targeting.reach(player.getEyeLocation(), way, range)))) : Targeting.chest(aimed);
    }
    private boolean bothBarrels(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); Vector way = player.getEyeLocation().getDirection();
        show(cast, muzzle(player), way, GunVfx.muzzle(theme(cast), 2, range, Math.toRadians(32), null));
        for (LivingEntity target : hitAll(cast, targeting.cone(player, player.getEyeLocation(), way, range, 68), cast.power())) shove(cast, target, player.getLocation(), .95, .3);
        recoil(player, .35, .12);
        later(cast, 4, () -> then(cast, 60, this::thirdBarrel));
        return true;
    }
    private void thirdBarrel(Cast cast) {
        Player player = cast.source; Anchor barrel = new Anchor(v(muzzle(player))).turn(v(player.getEyeLocation().getDirection()));
        show(cast, muzzle(player), player.getEyeLocation().getDirection(), GunAgainVfx.barrel(theme(cast), barrel));
        every(cast, 1, 1, GunAgainVfx.PUT_AWAY, i -> barrel.move(v(muzzle(player))).turn(v(player.getEyeLocation().getDirection())));
        later(cast, GunAgainVfx.FOLD, () -> {
            double range = cast.value("range"); Location from = muzzle(player); LivingEntity aimed = targeting.aim(player, range); int[] met = {0};
            Vector way = sight(player, aimed, range).toVector().subtract(from.toVector()).normalize();
            Shot slug = shoot(cast, from, way.clone().multiply(HEAVY)).thickness(.5).life((int) Math.ceil(range / HEAVY)).onHit((ball, target) -> {
                hit(cast, target, cast.power() * share(aimed, target, ++met[0]));
                show(cast, ball.at(), way, GunAgainVfx.dent(theme(cast)));
                return false;
            });
            launch(slug, GunAgainVfx.slug(theme(cast), slug.anchor)); recoil(player, .45, .15);
        });
    }
    private boolean bellBullet(Cast cast) {
        LivingEntity first = targeting.aim(cast.source, 26);
        if (first == null) return noTarget(cast.source);
        List<LivingEntity> chain = chain(cast, first, cast.count("targets"), cast.value("range"));
        int[] rung = {0};
        for (int i = 0; i < chain.size(); i++) {
            int step = i;
            Runnable jump = () -> {
                Location start = step == 0 ? muzzle(cast.source) : Targeting.chest(chain.get(step - 1)), end = Targeting.chest(chain.get(step));
                show(cast, start, flat(start, end), GunVfx.bellJump(theme(cast), v(end).sub(v(start)), 4, step));
                later(cast, 4, () -> { rung[0] = step; hit(cast, chain.get(step), cast.power() * (step == 0 ? 1 : SECONDARY)); });
            };
            if (i == 0) jump.run(); else later(cast, i * 5, jump);
        }
        later(cast, 4, () -> then(cast, chain.size() * 5 + 50, back -> { cast.stop(); echo(back, chain, rung[0]); }));
        return true;
    }
    /** From the last one that rang home to the first. Where nobody stands between them the sound goes to the holder and comes back. */
    private void echo(Cast cast, List<LivingEntity> chain, int last) {
        List<Supplier<Location>> way = new ArrayList<>();
        for (int i = last; i >= 0; i--) { LivingEntity target = chain.get(i); way.add(() -> Targeting.chest(target)); }
        if (last == 0) { way.add(() -> muzzle(cast.source)); way.add(way.getFirst()); }
        for (int i = 1; i < way.size(); i++) {
            int step = i; boolean home = i == way.size() - 1;
            Runnable jump = () -> {
                Location start = way.get(step - 1).get(), end = way.get(step).get();
                show(cast, start, flat(start, end), GunVfx.echo(theme(cast), v(end).sub(v(start)), 4, step, home));
                later(cast, 4, () -> { if (home) hit(cast, chain.getFirst(), cast.power()); else if (last > 0) hit(cast, chain.get(last - step), cast.power() * SECONDARY); });
            };
            if (i == 1) jump.run(); else later(cast, (i - 1) * 4, jump);
        }
    }
    private boolean eightEmbers(Cast cast) {
        every(cast, 1, 3, 8, i -> {
            Player player = cast.source; Location eye = player.getEyeLocation(), muzzle = muzzle(player); Vector way = eye.getDirection();
            double reach = targeting.reach(eye, way, cast.value("range")); LivingEntity target = targeting.aim(player, reach);
            Location end = target == null ? eye.clone().add(way.clone().multiply(reach)) : Targeting.chest(target);
            Vector line = end.toVector().subtract(muzzle.toVector());
            show(cast, muzzle, line, GunVfx.ember(theme(cast), Math.max(.5, line.length()), target != null, i));
            if (target != null) { hit(cast, target, cast.power() / 8); burn(cast, target, 40); }
        });
        later(cast, 23, () -> {
            Anchor glow = follow(cast, cast.source, 0); show(cast, GunAgainVfx.glow(theme(cast), glow, 70));
            then(cast, 70, vent -> { glow.end(); cast.stop(); vent(vent); });
        });
        return true;
    }
    private void vent(Cast cast) {
        Player player = cast.source; double radius = cast.value("radius");
        show(cast, GunAgainVfx.breech(theme(cast), follow(cast, player, 0)));
        later(cast, GunAgainVfx.BREECH, () -> {
            Location at = player.getLocation(); show(cast, GunAgainVfx.vent(theme(cast), radius));
            for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) { shove(cast, target, at, .9, .35); burn(cast, target, 60); }
        });
    }
    private boolean mortar(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range")), from = cast.source.getLocation();
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); Anchor spot = new Anchor(v(at)); spot.phase = FALL;
        show(cast, from, flat(from, at), GunVfx.mortar(theme(cast), v(at).sub(v(from)), spot, FALL + TURN, radius));
        later(cast, FALL, () -> land(cast, at, radius, cast.power()));
        long lands = now() + FALL;
        later(cast, 4, () -> offerPlace(cast, cast, v(from.clone().add(flat(from, at).multiply(GunVfx.MORTAR_OUT)).add(0, GunVfx.MORTAR_UP, 0)), spot, lands));
        return true;
    }
    private void land(Cast cast, Location at, double radius, double power) { for (LivingEntity target : strikeAround(cast, at, radius, power)) shove(cast, target, at, .6, .4); }
    /** While the ball is in the air. A look at a place where nobody can stand does not use the press up. */
    private void offerPlace(Cast ball, Cast last, V start, Anchor spot, long lands) {
        int left = (int) (lands - now()) - 2;
        if (left > 0) then(last, left, moved -> {
            Location to = targeting.aimGround(moved.source, ball.value("range"));
            if (to == null) { noGround(moved.source); offerPlace(ball, moved, start, spot, lands); return; }
            ball.stop();
            int ticks = (int) Math.max(TURN, lands - now()); double core = moved.value("core");
            V old = spot.at(), way = v(to).sub(old); spot.phase += (int) (now() + ticks - lands);
            Location before = new Location(to.getWorld(), old.x(), old.y(), old.z());
            show(moved, before, flat(before, to), GunAgainVfx.redirect(theme(moved), way, GunVfx.flight(start, old, 1 - ticks / (double) spot.phase).sub(old)));
            every(moved, 1, 1, TURN - 4, i -> spot.move(old.add(way.mul(VfxShapes.smooth((i + 1.0) / (TURN - 4))))));
            later(moved, ticks, () -> {
                List<LivingEntity> middle = targeting.around(moved.source, to, core, 3);
                land(moved, to, ball.value("radius"), ball.power());
                show(moved, to, new Vector(0, 0, 1), GunAgainVfx.drill(theme(moved), core)); hitAll(moved, middle, moved.power());
            });
        });
    }
    private boolean hole(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); int shot = 16;
        LivingEntity aimed = targeting.aim(player, range);
        Location from = muzzle(player), eye = player.getEyeLocation(); double reach = targeting.reach(eye, eye.getDirection(), range);
        Location end = aimed == null ? eye.clone().add(eye.getDirection().multiply(reach)) : Targeting.chest(aimed);
        Vector line = end.toVector().subtract(from.toVector());
        show(cast, from, line, GunVfx.hole(theme(cast), shot, Math.min(line.length(), 29)));
        if (aimed != null) controls.slow(player, aimed, .4, shot);
        later(cast, shot, () -> {
            if (aimed != null) hit(cast, aimed, cast.power());
            List<LivingEntity> others = new ArrayList<>(targeting.along(player, from, line.clone().normalize(), reach, .6));
            others.remove(aimed);
            for (int i = 0; i < others.size(); i++) hit(cast, others.get(i), cast.power() * (aimed == null && i == 0 ? 1 : SECONDARY));
            openHole(cast, from, line, aimed);
        });
        return true;
    }
    /** The hole stays open at both ends when there is a place to come out: behind the one that was hit, or where the bullet stopped. */
    private void openHole(Cast cast, Location from, Vector line, LivingEntity aimed) {
        Player player = cast.source; Vector unit = line.clone().normalize(); double struck = line.length(), wanted = aimed == null ? struck : struck + 1.2 + aimed.getWidth() / 2;
        double free = targeting.reach(from, unit, wanted), far = 0;
        for (double d = free < wanted - .01 || aimed == null ? free - .5 : free; d >= 2 && far == 0; d -= .5) if ((aimed == null || Math.abs(d - struck) > .9) && wayOut(player, from, unit, d) != null) far = d;
        Location back = far == 0 ? from.clone().add(line) : wayOut(player, from, unit, far).add(0, 1.15, 0); Vector upright = unit.clone().setY(0);
        Anchor exit = new Anchor(v(back));
        show(cast, back, upright.lengthSquared() < .01 ? Targeting.flat(player) : upright, GunAgainVfx.gap(theme(cast), exit, OPEN, 1.05, false));
        if (far == 0) return;
        double distance = far; Location floor = ahead(cast, 2.1); Anchor entrance = new Anchor(v(floor));
        show(cast, floor, Targeting.flat(player), GunAgainVfx.gap(theme(cast), entrance, OPEN, .65, true));
        offerHole(cast, cast, OPEN, () -> wayOut(player, from, unit, distance), aimed, () -> { entrance.end(); exit.end(); });
    }
    /** A place to stand below a point of the bullet's way, as long as nothing has been put in between. */
    private Location wayOut(Player player, Location from, Vector unit, double distance) {
        Location point = from.clone().add(unit.clone().multiply(distance));
        if (!targeting.clear(from, point)) return null;
        Location place = targeting.landing(player, point);
        return place == null || !targeting.clear(point, place.clone().add(0, 1, 0)) ? null : place;
    }
    private void offerHole(Cast bullet, Cast last, int ticks, Supplier<Location> out, LivingEntity aimed, Runnable shut) {
        long until = now() + ticks;
        if (ticks > 0) then(last, ticks, step -> {
            Player player = step.source; Location place = out.get();
            if (place == null) { refuse(player, "洞的另一頭站不下人。"); offerHole(bullet, step, (int) (until - now()), out, aimed, shut); return; }
            if (aimed != null && !aimed.isDead()) place.setDirection(Targeting.chest(aimed).toVector().subtract(place.toVector().add(new Vector(0, 1.62, 0))));
            shut.run(); bullet.stop();
            if (!blink(step, place)) return;
            double radius = step.value("radius");
            show(step, GunAgainVfx.shut(theme(step), radius));
            later(step, GunAgainVfx.SNAP, () -> { int met = 0; for (LivingEntity target : targeting.around(player, place, radius, 3)) hit(step, target, step.power() * share(near(aimed, place, radius) ? aimed : null, target, ++met)); });
        });
    }
    private static boolean near(LivingEntity target, Location at, double radius) { return target != null && !target.isDead() && target.getWorld().equals(at.getWorld()) && target.getLocation().distance(at) <= radius; }
}
