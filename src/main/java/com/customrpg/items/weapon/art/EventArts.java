package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

import static com.customrpg.vfx.VfxShapes.in;

/** The skills of the weapons from world events. */
final class EventArts extends ArtRuntime {
    EventArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("red_crescent", this::redCrescent).value("range", 5, 14);
        second("red_crescent").value("reach", 1.5, 4);
        active("growing_moon", this::growingMoon).value("radius", 2.5, 5).value("range", 2, 10);
        second("growing_moon").value("part", 0, 1);
        active("thrown_star", this::thrownStar).value("range", 8, 24).value("radius", 2, 5);
        second("thrown_star");
        active("six_stars", this::sixStars).value("range", 5, 14).value("seconds", 3, 10);
        second("six_stars").value("reach", 12, 28).value("radius", 1, 4);
        active("false_flag", this::falseFlag).value("seconds", 1, 4).value("radius", 2.5, 6).value("reach", 4, 10);
        second("false_flag").value("range", 6, 16);
        active("three_masks", this::threeMasks).value("range", 10, 30);
        second("three_masks").value("weak", .05, .3).value("seconds", 2, 8);
        active("gold_glide", this::goldGlide).value("range", 4, 14);
        second("gold_glide").value("reach", 6, 16);
        active("big_egg", this::bigEgg).value("radius", 2, 5);
        second("big_egg").value("seconds", 3, 8);
    }

    /** The anchor stays where the holder threw from: its value is how much of the way is done, its phase how long the crescent still stands. */
    private boolean redCrescent(Cast cast) {
        Player player = cast.source; int ticks = 30; double range = cast.value("range"); VfxPlace place = new VfxPlace(player.getLocation(), Targeting.flat(player));
        Anchor moon = new Anchor(v(player.getLocation())); Set<UUID> out = new HashSet<>(), home = new HashSet<>();
        show(cast, EventVfx.redCrescent(theme(cast), moon, ticks, range));
        every(cast, 1, 1, ticks + EventVfx.HOVER, i -> {
            if (moon.ended()) return;
            if (moon.phase > 0) { moon.phase--; return; }
            moon.value = Math.min(1, moon.value + 1.0 / ticks);
            Set<UUID> met = moon.value > .5 ? home : out;
            for (LivingEntity target : targeting.around(player, crescentAt(place, moon, range), 2, 2.5))
                if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * (met == out ? .55 : .45) * (met.size() == 1 ? 1 : SECONDARY));
            if (moon.value >= 1) moon.end();
        });
        later(cast, 3, () -> then(cast, ticks - 4, rest -> hover(rest, moon, crescentAt(place, moon, range))));
        return true;
    }
    private static Location crescentAt(VfxPlace place, Anchor moon, double range) { return place.at(EventVfx.orbit(moon.value, range)).add(0, -1.1, 0); }
    private void hover(Cast cast, Anchor moon, Location at) {
        int turns = 6; double reach = cast.value("reach"); LivingEntity[] main = {null};
        moon.phase = EventVfx.HOVER; show(cast, at, Targeting.flat(cast.source), EventAgainVfx.hover(theme(cast), reach));
        every(cast, 2, 4, turns, i -> {
            List<LivingEntity> near = targeting.around(cast.source, at, reach, 2.5);
            if (main[0] == null && !near.isEmpty()) main[0] = near.getFirst();
            for (LivingEntity target : near) {
                hit(cast, target, cast.power() / turns * share(main[0], target, 0));
                if (target.getLocation().distance(at) > .8) shove(cast, target, at, -.16, .04);
            }
        });
    }

    private boolean growingMoon(Cast cast) {
        Player player = cast.source; long start = now(); Anchor moon = follow(cast, player, 0);
        every(cast, 1, 1, EventVfx.FALLS, i -> moon.turn(v(Targeting.flat(player))));
        show(cast, EventVfx.growingMoon(theme(cast), moon));
        later(cast, EventVfx.FALLS, () -> { moon.end(); moonFalls(cast, cast, cast.power(), false); });
        later(cast, 3, () -> then(cast, EventVfx.FALLS - 3, rest -> {
            long age = now() - start; boolean full = age >= EventVfx.FULL - 1 && age <= EventVfx.FULL + EventVfx.WINDOW;
            moon.end(); cast.stop();
            moonFalls(cast, rest, cast.power() + rest.power() * (full ? 1 : rest.value("part")), full);
        }));
        return true;
    }
    /** The numbers come from the skill, the cast that acts may be the one of the second press. */
    private void moonFalls(Cast cast, Cast acting, double power, boolean full) {
        Player player = cast.source; double radius = cast.value("radius"); Vector way = Targeting.flat(player);
        Location aimed = targeting.aimGround(player, cast.value("range")), at = aimed == null ? ahead(cast, 2.8) : aimed;
        Location sky = new VfxPlace(player.getLocation(), way).at(EventVfx.SKY);
        show(acting, at, way, EventVfx.moonFall(theme(cast), v(sky).sub(v(at)), radius, full));
        later(acting, EventVfx.DROP, () -> { for (LivingEntity target : strikeAround(acting, at, radius, power)) controls.slow(player, target, .5, 40); });
    }

    private boolean thrownStar(Cast cast) {
        Player player = cast.source; double range = cast.value("range"), speed = 1.5; LivingEntity aimed = targeting.aim(player, range);
        Vector look = player.getEyeLocation().getDirection(); Location hand = player.getEyeLocation().add(look.clone().multiply(.8)).add(new Vector(-look.getZ(), 0, look.getX()).multiply(.35)).add(0, -.2, 0);
        Vector way = (aimed == null ? player.getEyeLocation().add(look.multiply(range)) : Targeting.chest(aimed)).toVector().subtract(hand.toVector()).normalize();
        Shot axe = shoot(cast, hand, way.clone().multiply(speed)).homing(aimed, .5).thickness(.5).life((int) Math.ceil(range / speed));
        axe.onHit((shot, met) -> { hit(cast, met, cast.power() * .3); mark(cast, met, met.getLocation(), way); return true; });
        axe.onWall(at -> mark(cast, null, at, way)).onEnd(at -> mark(cast, null, at, way));
        return launch(axe, EventVfx.thrownAxe(theme(cast), axe.anchor));
    }
    /** The axe sticks in somebody, or in the ground, and the star comes down on it. */
    private void mark(Cast cast, LivingEntity on, Location where, Vector way) {
        Location floor = on == null ? targeting.ground(where, 1, 14) : where; Location[] at = {floor == null ? where : floor};
        Anchor axe = new Anchor(v(at[0])); int land = EventVfx.LAND; double radius = cast.value("radius");
        show(cast, at[0], way.clone().setY(0), EventVfx.marked(theme(cast), axe, on != null, radius));
        every(cast, 1, 1, land, i -> { if (on != null && !on.isDead()) { at[0] = on.getLocation(); axe.move(v(at[0])); } });
        later(cast, land, () -> { for (LivingEntity target : strikeAround(cast, at[0], radius, cast.power() * (on == null ? 1 : .7))) if (!target.equals(on)) shove(cast, target, at[0], .4, .35); });
        then(cast, land + EventVfx.STUCK, rest -> { axe.phase = 1; pull(rest, on, on == null || on.isDead() ? at[0] : on.getLocation()); });
    }
    /** The axe flies home. Whoever it stuck in comes along, and so does whoever stands in its way. */
    private void pull(Cast cast, LivingEntity on, Location from) {
        Player player = cast.source; int ticks = EventAgainVfx.HOME; Set<UUID> met = new HashSet<>(); Anchor hand = follow(cast, player, 1.1);
        show(cast, from, flat(player.getLocation(), from), EventAgainVfx.axeBack(theme(cast), hand));
        if (on != null) { met.add(on.getUniqueId()); drag(cast, on, cast.power()); }
        every(cast, 1, 1, ticks, i -> {
            double t = in((i + 1.0) / ticks); Location at = from.clone().add(player.getLocation().toVector().subtract(from.toVector()).multiply(t));
            for (LivingEntity target : targeting.around(player, at, 1.2, 2.5)) if (met.add(target.getUniqueId())) drag(cast, target, cast.power() * (met.size() == 1 ? 1 : SECONDARY));
        });
    }
    private void drag(Cast cast, LivingEntity target, double power) {
        Location home = cast.source.getLocation(); double far = target.getLocation().distance(home) - 2.8;
        hit(cast, target, power);
        if (far > .3) controls.hurl(target, home.toVector().subtract(target.getLocation().toVector()), far, .3);
    }

    private boolean sixStars(Cast cast) {
        Player player = cast.source; int[] left = {6}; int ticks = cast.ticks("seconds"), apart = 7; Anchor ring = follow(cast, player, 0);
        Vector way = Targeting.flat(player); long start = now();
        show(cast, player.getLocation(), way, EventVfx.sixStars(theme(cast), ring, ticks, left));
        every(cast, 14, apart, (ticks - 14) / apart, i -> {
            if (left[0] <= 0) return;
            List<LivingEntity> near = targeting.around(player, player.getLocation(), cast.value("range"), 4);
            if (near.isEmpty()) return;
            LivingEntity target = near.getFirst();
            Location from = new VfxPlace(player.getLocation(), way).at(EventVfx.starAt(--left[0], 14 + i * apart));
            Vector aim = Targeting.chest(target).toVector().subtract(from.toVector()).normalize().multiply(.9);
            Shot star = shoot(cast, from, aim).homing(target, .35).thickness(.45).life(40);
            launch(star.onHit((shot, met) -> { hit(cast, met, cast.power() / 6); return true; }), EventVfx.starShot(theme(cast), star.anchor));
            if (left[0] == 0) { ring.end(); close(cast); }
        });
        later(cast, 6, () -> then(cast, ticks - 14, rest -> { int stars = left[0]; left[0] = 0; ring.end(); together(rest, stars, stars * (cast.power() + rest.power()) / 6); }));
        return true;
    }
    /** All that are left gather before the holder, fly as one wheel to where he looks then, and burst where they arrive. */
    private void together(Cast cast, int stars, double power) {
        Player player = cast.source; double reach = cast.value("reach"), radius = cast.value("radius"), speed = 1.4; int[] age = {0};
        Location high = player.getLocation().add(0, 2.9, 0).add(Targeting.flat(player).multiply(2.6)), from = targeting.clear(player.getEyeLocation(), high) ? high : player.getEyeLocation();
        Shot wheel = shoot(cast, from, player.getEyeLocation().getDirection().multiply(.04)).thickness(.6).life(EventAgainVfx.GATHER + (int) Math.ceil(reach / speed) + 6);
        Consumer<Location> burst = at -> { wheel.finish(); hitAll(cast, targeting.around(player, at, radius, 2.5), power); };
        Location[] goal = {null};
        wheel.onStep(shot -> {
            if (++age[0] == EventAgainVfx.GATHER) {
                Location eye = player.getEyeLocation(); LivingEntity aimed = targeting.aim(player, reach);
                goal[0] = aimed == null ? eye.clone().add(eye.getDirection().multiply(targeting.reach(eye, eye.getDirection(), reach))) : null;
                shot.velocity((aimed == null ? goal[0] : Targeting.chest(aimed)).toVector().subtract(shot.at().toVector()).normalize().multiply(speed)); shot.homing(aimed, .4);
            } else if (goal[0] != null && shot.at().distanceSquared(goal[0]) < speed * speed / 2) burst.accept(shot.at());
        }).onHit((shot, met) -> {
            hit(cast, met, power);
            for (LivingEntity other : targeting.around(player, met.getLocation(), radius, 2.5)) if (!other.equals(met)) hit(cast, other, power * SECONDARY);
            return true;
        }).onWall(burst).onEnd(burst);
        launch(wheel, EventAgainVfx.wheel(theme(cast), wheel.anchor, stars, radius));
    }

    private boolean falseFlag(Cast cast) {
        Player player = cast.source; Location at = player.getLocation(); int ticks = cast.ticks("seconds"); Vector way = Targeting.flat(player); Anchor decoy = new Anchor(v(at)).turn(v(way));
        show(cast, EventVfx.falseFlag(theme(cast), decoy, ticks, cast.value("radius")));
        hub.stealth().hide(player, ticks, () -> {});
        player.setVelocity(way.clone().multiply(-.9).setY(.35)); player.setFallDistance(0);
        every(cast, 2, 6, ticks / 6, i -> lure(cast, at, cast.value("reach"), i == 0));
        later(cast, ticks, () -> { decoy.end(); blades(cast, at, cast.value("radius"), cast.power()); });
        later(cast, 3, () -> offerRun(cast, at, decoy, ticks - 4));
        return true;
    }
    private void lure(Cast cast, Location at, double reach, boolean first) {
        for (LivingEntity target : targeting.around(cast.source, at, reach)) {
            if (first && target instanceof Mob mob && !controls.boss(target)) mob.setTarget(null);
            if (target.getLocation().distance(at) > 1.4) shove(cast, target, at, -.24, .04);
        }
    }
    private void blades(Cast cast, Location at, double radius, double power) {
        show(cast, at, Targeting.flat(cast.source), EventVfx.blades(theme(cast), radius));
        strikeAround(cast, at, radius, power);
    }
    private void offerRun(Cast cast, Location from, Anchor decoy, int ticks) {
        long until = now() + ticks;
        then(cast, ticks, rest -> {
            Player player = cast.source; Location goal = targeting.aimGround(player, rest.value("range"));
            if (goal == null) { noGround(player); if (until > now() + 1) offerRun(cast, from, decoy, (int) (until - now())); return; }
            cast.stop(); hub.stealth().reveal(player);
            int run = (int) Math.clamp(goal.distance(from) / .55, 6, 20);
            decoy.phase = 1; decoy.turn(v(flat(from, goal)));
            every(rest, 1, 1, run, i -> {
                Location at = from.clone().add(goal.toVector().subtract(from.toVector()).multiply((i + 1.0) / run)); decoy.move(v(at));
                if (i % 3 == 0) lure(rest, at, cast.value("reach"), false);
            });
            later(rest, run + 1, () -> { decoy.end(); blades(rest, goal, cast.value("radius"), cast.power() + rest.power()); });
        });
    }

    private boolean threeMasks(Cast cast) {
        Player player = cast.source; int shots = 8, ticks = 10 + shots * 10; Anchor masks = follow(cast, player, 0); Vector way = Targeting.flat(player); LivingEntity[] wears = {null};
        show(cast, player.getLocation(), way, EventVfx.threeMasks(theme(cast), masks, ticks));
        every(cast, 12, 10, shots, i -> {
            if (wears[0] != null) { hit(cast, wears[0], cast.power() / shots); return; }
            LivingEntity met = looked(player, cast.value("range"));
            if (met == null) return;
            Location from = new VfxPlace(player.getLocation(), way).at(EventVfx.MASKS[i % 3]), chest = Targeting.chest(met);
            show(cast, from, flat(from, chest), EventVfx.maskArrow(theme(cast), v(chest).sub(v(from)), 4));
            later(cast, 4, () -> hit(cast, met, cast.power() / shots));
        });
        later(cast, 9, () -> offerMasks(cast, masks, way, wears, ticks - 10));
        return true;
    }
    /** Whom the holder looks at, else the nearest one. */
    private LivingEntity looked(Player player, double range) {
        LivingEntity aimed = targeting.aim(player, range);
        return aimed != null ? aimed : targeting.around(player, player.getLocation(), Math.min(10, range), 4).stream().findFirst().orElse(null);
    }
    private void offerMasks(Cast cast, Anchor masks, Vector way, LivingEntity[] wears, int ticks) {
        long until = now() + ticks;
        then(cast, ticks, rest -> {
            Player player = cast.source; LivingEntity target = looked(player, cast.value("range"));
            if (target == null) { noTarget(player); if (until > now() + 1) offerMasks(cast, masks, way, wears, (int) (until - now())); return; }
            wears[0] = target; masks.end();
            int worn = rest.ticks("seconds"); Anchor face = follow(rest, target, 0); VfxPlace place = new VfxPlace(player.getLocation(), way); var from = Arrays.stream(EventVfx.MASKS).map(place::at).map(ArtRuntime::v).toList();
            show(rest, target.getLocation(), flat(target.getLocation(), player.getLocation()), EventAgainVfx.worn(theme(cast), face, from, target.getHeight(), target.getWidth(), worn));
            controls.weaken(player, target, rest.value("weak"), worn);
            for (int i = 0; i < 3; i++) later(rest, EventAgainVfx.SNAP + i * 3, () -> hit(rest, target, rest.power() / 3));
            if (target instanceof Mob mob && !controls.boss(target)) every(rest, 1, 5, 8, i -> mob.setTarget(null));
            every(rest, 1, 1, worn, i -> face.turn(v(target.getLocation().getDirection().setY(0))));
        });
    }

    private boolean goldGlide(Cast cast) {
        Player player = cast.source; Location start = player.getLocation(); Vector way = Targeting.flat(player); int ticks = 12, land = 24; double range = cast.value("range"); Anchor wings = follow(cast, player, 0); Set<UUID> met = new HashSet<>();
        boolean moves = rush(cast, way, range, ticks, at -> {
            for (LivingEntity target : targeting.around(player, at, 1.8, 2.5)) if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * .5 * (met.size() == 1 ? 1 : SECONDARY));
        }, null);
        if (!moves) { wings.end(); return refuse(player, "前面飛不過去。雞也是這樣說的。"); }
        Anchor feathers = new Anchor(v(start));
        show(cast, EventVfx.goldWings(theme(cast), wings, ticks));
        show(cast, EventVfx.featherRain(theme(cast), feathers, cast.seed, 14, 10, EventVfx.WAIT, range));
        later(cast, 22, () -> hitAll(cast, targeting.along(player, start.clone().add(0, .8, 0), way, range, 1.8), cast.power() * .5));
        later(cast, land, () -> offerPose(cast, start, way, feathers, EventVfx.WAIT));
        return true;
    }
    private void offerPose(Cast cast, Location start, Vector way, Anchor feathers, int ticks) {
        long until = now() + ticks;
        then(cast, ticks, rest -> {
            Player player = cast.source; LivingEntity target = looked(player, rest.value("reach"));
            if (target == null) { noTarget(player); if (until > now() + 1) offerPose(cast, start, way, feathers, (int) (until - now())); return; }
            feathers.end();
            show(rest, start, way, EventAgainVfx.volley(theme(cast), follow(rest, target, target.getHeight() * .55), cast.seed, cast.value("range")));
            show(rest, EventAgainVfx.pose(theme(cast)));
            for (int i = 0; i < 3; i++) later(rest, EventAgainVfx.ARRIVE + i * 4, () -> hit(rest, target, rest.power() / 3));
        });
    }

    /** The anchor stands still: its value says that the small eggs shall hatch and not go off, its phase that they do. */
    private boolean bigEgg(Cast cast) {
        Player player = cast.source; Location at = targeting.aimGround(player, 16), from = player.getLocation(); int land = 14, pop = 36; long start = now();
        if (at == null) return noGround(player);
        double radius = cast.value("radius"); Anchor eggs = new Anchor(v(from));
        show(cast, from, flat(from, at), EventVfx.bigEgg(theme(cast), eggs, v(at).sub(v(from)), land, pop, radius));
        later(cast, land, () -> strikeAround(cast, at, radius, cast.power() * .5));
        later(cast, pop, () -> { if (eggs.value == 0) strikeAround(cast, at, radius + .5, cast.power() * .5); });
        later(cast, 5, () -> then(cast, pop - 6, rest -> {
            eggs.value = 1;
            later(rest, (int) (start + land + 9 - now()), () -> { eggs.phase = 1; hatch(rest, at, radius, cast.power() * .5 + rest.power()); });
        }));
        return true;
    }
    private void hatch(Cast cast, Location at, double radius, double power) {
        int seconds = (int) Math.round(cast.value("seconds")), pecks = Math.max(1, seconds - 2); LivingEntity aimed = targeting.aim(cast.source, 20); List<Summons.Summon> brood = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Location nest = targeting.ground(at.clone().add(Math.sin(i * Math.PI / 3 + .52) * radius * .6, 0, Math.cos(i * Math.PI / 3 + .52) * radius * .6)); if (nest == null) nest = at;
            var chick = hub.summons().call(cast, Chicken.class, nest, new Summons.Nature("egg_chick", .2, power / 6 / pecks, 20, 1.6, 1.6, seconds * 20), Chicken::setBaby);
            if (chick != null) brood.add(chick.brave());
        }
        for (var chick : brood) {
            int[] left = {pecks}; chick.target = aimed;
            chick.onAttack((self, target) -> { if (left[0] > 0 && hub.summons().strike(self, target, self.nature.power())) left[0]--; });
        }
    }
}
