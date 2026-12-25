package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.IntFunction;

/** The skills of the weapons that bosses drop. */
final class BossArts extends ArtRuntime {
    /** Who wears the empty armour and has not struck since. */
    private final Map<UUID, Worn> worn = new HashMap<>();
    private record Worn(Cast cast, Anchor suit) {}
    BossArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("empty_copy", this::emptyCopy).value("range", 2, 7);
        second("empty_copy").value("seconds", 1, 8).value("less", 0, .25);
        active("rolling_stone", this::rollingStone).value("range", 4, 12);
        second("rolling_stone").value("seconds", .8, 3);
        active("seed_rain", this::seedRain).value("radius", 2, 5).value("root", .5, 3);
        second("seed_rain");
        active("young_tree", this::youngTree).value("radius", 2, 6).value("seconds", 2, 10).value("less", 0, .4).value("heal", 0, .03);
        second("young_tree").value("heal", 0, .06);
        active("great_bell", this::greatBell).value("radius", 2, 6).value("stun", 0, 1.5);
        second("great_bell").value("range", 4, 16);
        active("clapper_leap", this::clapperLeap).value("targets", 1, 8).value("range", 3, 10);
        second("clapper_leap");
        active("sentence", this::sentence).value("more", 0, 1);
        second("sentence").value("radius", 2, 5);
        active("tomb_door", this::tombDoor).value("radius", 1.5, 4);
        second("tomb_door");
    }
    private static double missing(LivingEntity target) { return 1 - Math.clamp(target.getHealth() / target.getMaxHealth(), 0, 1); }
    private boolean emptyCopy(Cast cast) {
        double range = cast.value("range"); int first = 6, second = 14, wait = 60;
        Vector way = Targeting.flat(cast.source); Location stand = cast.source.getLocation(); Anchor copy = new Anchor(v(stand));
        show(cast, BossVfx.emptyCopy(theme(cast), copy, first, second, wait));
        later(cast, first, () -> cone(cast, range, 110, cast.power() * .4));
        later(cast, second, () -> {
            cone(cast, range, 150, cast.power() * .6);
            then(cast, wait, rest -> { copy.end(); wear(rest, stand.clone().add(way.clone().multiply(-.4)).add(new Vector(way.getZ(), 0, -way.getX()).multiply(1.25))); });
        });
        return true;
    }
    private void wear(Cast cast, Location from) {
        Player player = cast.source; int ticks = cast.ticks("seconds"); Anchor suit = follow(cast, player, 0);
        show(cast, BossAnswerVfx.worn(theme(cast), suit, v(from), 10, ticks));
        every(cast, 1, 1, ticks, i -> suit.turn(v(Targeting.flat(player))));
        wards.ward(player, cast.value("less"), ticks);
        Worn mine = new Worn(cast, suit); worn.put(player.getUniqueId(), mine);
        later(cast, ticks, () -> worn.remove(player.getUniqueId(), mine));
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Worn mine = worn.remove(source.getUniqueId());
        if (mine == null || !alive(mine.cast)) return;
        Cast cast = mine.cast; Location from = source.getLocation(); mine.suit.phase = 1;
        show(cast, from, flat(from, target.getLocation()), BossAnswerVfx.wornCut(theme(cast), Math.hypot(target.getLocation().getX() - from.getX(), target.getLocation().getZ() - from.getZ()), 5));
        later(cast, 5, () -> hit(cast, target, cast.power()));
    }
    @Override protected void onCancel(Player player) { worn.remove(player.getUniqueId()); }
    @Override protected void onClear() { worn.clear(); }
    private boolean rollingStone(Cast cast) {
        int ticks = 30, wait = 40; double range = cast.value("range"); long born = now();
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source); Anchor stone = new Anchor(v(start));
        show(cast, BossVfx.rollingStone(theme(cast), stone, ticks, wait, range));
        IntFunction<Location> path = i -> beside(start, way, BossVfx.roll(i + 1, ticks, range), BossVfx.aside(i + 1, ticks));
        sweep(cast, 1, ticks, path, 1.7, i -> i * 2 < ticks ? 0 : 1, round -> cast.power() * (round == 0 ? .55 : .45), target -> shove(cast, target, start, .3, .15));
        later(cast, 5, () -> then(cast, ticks + wait - 5, rest -> { cast.stop(); stone.phase = 1; stone.end(); mount(rest, path.apply((int) Math.min(ticks - 1, now() - born))); }));
        return true;
    }
    /** Up onto the stone wherever it is now, and away on it. */
    private void mount(Cast cast, Location at) {
        Player player = cast.source; LivingEntity aimed = targeting.aim(player, 16); int jump = (int) Math.clamp(Math.ceil(at.distance(player.getLocation()) / 1.3), 4, 8);
        Vector way = aimed == null ? Targeting.flat(player) : flat(at, aimed.getLocation()); Anchor stone = new Anchor(v(at));
        show(cast, at, way, BossAnswerVfx.ride(theme(cast), stone, jump, jump + 1 + cast.ticks("seconds")));
        leap(cast, at.clone().add(0, BossVfx.SEAT, 0), jump, .7, () -> ride(cast, stone, at, way, aimed));
    }
    /**
     * The holder steers with the eyes; the one he looked at when he jumped on is run over first. Walls, steep edges and the end of the
     * time throw him off. The stone is always where the holder really is, so that nobody floats beside it.
     */
    private void ride(Cast cast, Anchor stone, Location at, Vector first, LivingEntity aimed) {
        Player player = cast.source; int ticks = cast.ticks("seconds"); Vector[] way = {first.clone()}; double[] floor = {at.getY()}; Set<LivingEntity> met = new HashSet<>(); boolean[] off = {false};
        every(cast, 1, 1, ticks, i -> {
            if (off[0]) return;
            Location on = player.getLocation(), under = on.clone(); under.setY(floor[0]);
            boolean hunting = aimed != null && !met.contains(aimed) && targeting.enemy(player, aimed);
            way[0] = turn(way[0], hunting ? flat(on, aimed.getLocation()) : Targeting.flat(player), .16);
            for (LivingEntity target : targeting.around(player, under, 1.6, 2.5)) if (met.add(target)) { hit(cast, target, cast.power() * share(aimed, target, met.size())); shove(cast, target, under, .6, .3); }
            double speed = .3 + .25 * Math.min(1, i / 8.0);
            Location ground = targeting.ground(under.clone().add(way[0].clone().multiply(speed + .6)), 1, 2);
            if (i == ticks - 1 || ground == null || targeting.protectedAt(ground) || player.collidesAt(ground.clone().add(0, BossVfx.SEAT, 0))) {
                off[0] = true; stone.end(); player.setVelocity(way[0].clone().multiply(.3).setY(.2)); player.setFallDistance(0);
                every(cast, 5, 5, 3, down -> player.setFallDistance(0));
                return;
            }
            floor[0] = ground.getY(); under.setY(floor[0]); stone.move(v(under)).turn(v(way[0])); stone.value += speed;
            player.setVelocity(way[0].clone().multiply(speed).setY(Math.clamp(floor[0] + BossVfx.SEAT - on.getY(), -.6, .6))); player.setFallDistance(0);
        });
    }
    /** A level direction, turned toward another by so many radians at most. */
    private static Vector turn(Vector from, Vector to, double most) {
        double angle = Math.atan2(from.getZ() * to.getX() - from.getX() * to.getZ(), from.dot(to));
        return from.clone().rotateAroundY(Math.clamp(angle, -most, most));
    }
    private boolean seedRain(Cast cast) {
        Location at = targeting.aimGround(cast.source, 20);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int root = cast.ticks("root"), first = 12, apart = 7, pulses = 4, wait = 50; int[] sown = {0}; Anchor field = new Anchor(v(at));
        show(cast, at, Targeting.flat(cast.source), BossVfx.seedRain(theme(cast), field, radius, first, apart, pulses, wait));
        every(cast, first, apart, pulses, i -> {
            sown[0]++;
            for (LivingEntity target : strikeAround(cast, at, radius, cast.power() / pulses)) if (i == pulses - 1) controls.root(cast.source, target, root); else controls.slow(cast.source, target, .3, 20);
        });
        later(cast, first, () -> then(cast, apart * (pulses - 1) + wait, rest -> {
            field.phase = sown[0]; if (sown[0] == pulses) field.end();
            show(rest, at, Targeting.flat(cast.source), BossAnswerVfx.harvest(theme(rest), radius, field.phase, pulses, 6));
            later(rest, 6, () -> { for (LivingEntity target : strikeAround(rest, at, radius, rest.power() * field.phase / pulses)) controls.push(target, new Vector(0, .55, 0)); });
        }));
        return true;
    }
    private boolean youngTree(Cast cast) {
        Location at = cast.source.getLocation(); int ticks = cast.ticks("seconds"); double radius = cast.value("radius");
        Vector way = Targeting.flat(cast.source); Location foot = beside(at, way, 1.3, 1.3); Anchor tree = new Anchor(v(foot));
        show(cast, foot, way, BossVfx.youngTree(theme(cast), tree, radius, ticks + 10));
        shelter(cast, foot, radius, 10, ticks);
        later(cast, 14, () -> then(cast, ticks - 4, rest -> { cast.stop(); tree.phase = 1; tree.end(); shake(rest, foot, way, radius); }));
        return true;
    }
    private void shake(Cast cast, Location foot, Vector way, double radius) {
        Player player = cast.source; int land = 14; LivingEntity aimed = targeting.aim(player, 16);
        List<LivingEntity> below = targeting.around(player, foot, radius, 3); List<Player> friends = targeting.allies(player, foot, radius);
        show(cast, foot, way, BossAnswerVfx.shakenTree(theme(cast), radius, land, below.stream().limit(5).map(each -> v(each.getLocation())).toList(), friends.stream().limit(5).map(each -> v(each.getLocation())).toList()));
        later(cast, land, () -> {
            int met = 0; LivingEntity main = below.contains(aimed) ? aimed : null;
            for (LivingEntity target : below) { hit(cast, target, cast.power() * share(main, target, ++met)); controls.slow(cast.source, target, .3, 30); }
            for (Player friend : friends) if (targeting.ally(player, friend)) heal(cast, friend, cast.value("heal"));
        });
    }
    private boolean greatBell(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 12);
        if (target == null) return noTarget(cast.source);
        Location at = beside(target.getLocation(), new Vector(0, 0, 1), 0, 0); double radius = cast.value("radius");
        int drop = 12, strike = 24, echo = 34, wait = 50; long born = now(); Anchor bell = new Anchor(v(at)); boolean[] heard = {false};
        show(cast, at, flat(cast.source.getLocation(), at), BossVfx.greatBell(theme(cast), bell, drop, strike, echo, wait, radius));
        later(cast, drop, () -> { for (LivingEntity under : strikeAround(cast, at, 2, cast.power() * .35)) controls.stun(cast.source, under, cast.ticks("stun")); });
        later(cast, strike, () -> {
            strikeAround(cast, at, radius, cast.power() * .4);
            then(cast, echo - strike + wait, rest -> { cast.stop(); bell.phase = 1; bell.end(); ringOut(rest, at, BossVfx.hoisted(now() - born, strike), radius, heard[0] ? 0 : cast.power() * .25); });
        });
        later(cast, echo, () -> { heard[0] = true; strikeAround(cast, at, radius, cast.power() * .25); });
        return true;
    }
    /** The echo that was still to come is heard together with the second blow. */
    private void ringOut(Cast cast, Location at, double high, double radius, double echo) {
        Vector way = Targeting.flat(cast.source); int blow = 6, ticks = 10; double range = targeting.reach(at.clone().add(0, 1.2, 0), way, cast.value("range"));
        show(cast, at, way, BossAnswerVfx.ringOut(theme(cast), high, blow, ticks, range, echo > 0 ? radius : 0));
        if (echo > 0) later(cast, blow, () -> strikeAround(cast, at, radius, echo));
        sweep(cast, blow + 1, ticks, i -> beside(at, way, range * i / (ticks - 1), 0), 1.8, cast.power(), target -> controls.push(target, way.clone().multiply(.8).setY(.3)));
    }
    private static Location hand(Player player) { Vector way = Targeting.flat(player); return player.getLocation().add(way.clone().multiply(.8)).add(-way.getZ() * .8, .9, way.getX() * .8); }
    private boolean clapperLeap(Cast cast) {
        LivingEntity first = targeting.aim(cast.source, 14);
        if (first == null) return noTarget(cast.source);
        List<LivingEntity> chain = chain(cast, first, cast.count("targets"), cast.value("range"));
        Location from = hand(cast.source); int over = (chain.size() + 1) * 7 + 40;
        List<LivingEntity> touched = new ArrayList<>(); List<Anchor> knots = new ArrayList<>(); Anchor line = new Anchor(v(from));
        later(cast, 6, () -> {
            show(cast, from, Targeting.flat(cast.source), BossAnswerVfx.tether(theme(cast), line, follow(cast, cast.source, .9), knots, over - 6));
            then(cast, over - 12, rest -> { cast.stop(); line.phase = 1; line.end(); reel(rest, touched); });
        });
        for (int i = 0; i <= chain.size(); i++) {
            int step = i;
            Runnable jump = () -> {
                boolean home = step == chain.size(); LivingEntity target = home ? first : chain.get(step);
                Location start = step == 0 ? from : Targeting.chest(chain.get(step - 1)), end = Targeting.chest(target);
                if (home && chain.size() == 1) start = hand(cast.source);
                show(cast, start, flat(start, end), BossVfx.clapperJump(theme(cast), v(end).sub(v(start)), 6, step));
                later(cast, 6, () -> {
                    if (!touched.contains(target)) { touched.add(target); knots.add(follow(cast, target, target.getHeight() * .55)); }
                    hit(cast, target, cast.power() * (step == 0 ? .6 : home ? .4 : .6));
                });
            };
            if (i == 0) jump.run(); else later(cast, i * 7, jump);
        }
        return true;
    }
    /** To the one the holder looks at, else to the middle; a single one comes to the holder. */
    private void reel(Cast cast, List<LivingEntity> touched) {
        Player player = cast.source; int clash = 8; LivingEntity aimed = targeting.aim(player, 20);
        List<LivingEntity> caught = new ArrayList<>(touched.stream().filter(target -> targeting.enemy(player, target)).toList());
        if (caught.isEmpty()) return;
        if (aimed != null && !caught.contains(aimed)) caught.add(aimed);
        Vector middle = new Vector(); caught.forEach(target -> middle.add(target.getLocation().toVector().multiply(1.0 / caught.size())));
        Location goal = caught.size() == 1 ? ahead(cast, 1.8) : aimed != null ? aimed.getLocation() : middle.toLocation(player.getWorld());
        LivingEntity main = aimed != null ? aimed : caught.getFirst();
        show(cast, goal, Targeting.flat(player), BossAnswerVfx.reel(theme(cast), caught.stream().limit(5).map(target -> follow(cast, target, target.getHeight() * .55)).toList(), clash));
        every(cast, 1, 1, clash, i -> { for (LivingEntity target : caught) {
            if (controls.boss(target)) continue;
            Vector way = goal.toVector().subtract(target.getLocation().toVector()).setY(0); double far = way.length() - .8;
            controls.push(target, far < .1 || i == clash - 1 ? new Vector(0, -.1, 0) : way.normalize().multiply(far / (clash - 1 - i)).setY(.02));
        } });
        later(cast, clash, () -> { for (LivingEntity target : caught) hit(cast, target, cast.power() * (target == main ? 1 : SECONDARY)); });
    }
    private boolean sentence(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 9);
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation();
        controls.slow(cast.source, target, .5, 24);
        int blow = 22, wait = 50; double more = cast.value("more"); Vector way = flat(at, cast.source.getLocation()); Anchor blade = new Anchor(v(at));
        show(cast, at, way, BossVfx.sentence(theme(cast), blade, 15, blow, wait));
        later(cast, blow, () -> {
            for (LivingEntity other : targeting.around(cast.source, at, 2.4)) hit(cast, other, cast.power() * (other == target ? 1 : SECONDARY) * (1 + more * missing(other)));
            then(cast, wait, rest -> { cast.stop(); blade.phase = 1; blade.end(); appeal(rest, at, way, target, more); });
        });
        return true;
    }
    /** The blade goes round from the far side and strikes everybody when it reaches him. */
    private void appeal(Cast cast, Location at, Vector way, LivingEntity condemned, double more) {
        int down = 5, round = 9; double radius = cast.value("radius"); Vector left = new Vector(way.getZ(), 0, -way.getX()); Set<LivingEntity> met = new HashSet<>();
        show(cast, at, way, BossAnswerVfx.appeal(theme(cast), down, round, radius));
        LivingEntity main = targeting.around(cast.source, at, radius, 3).contains(condemned) ? condemned : null;
        every(cast, down + 1, 1, round, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, radius, 3)) {
                Vector to = target.getLocation().toVector().subtract(at.toVector()); double angle = Math.atan2(to.dot(left), to.dot(way)) + Math.PI;
                if (angle <= Math.PI * 2 * (i + 1) / round + 1e-6 && met.add(target)) hit(cast, target, cast.power() * share(main, target, met.size()) * (1 + more * missing(target)));
            }
        });
    }
    private boolean tombDoor(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 10);
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation(); Vector way = flat(cast.source.getLocation(), at); Location door = beside(at, way, 1.2, 0); double radius = cast.value("radius");
        int open = 10, slam = 30, wait = 45; double[] owed = {1}; Anchor gate = new Anchor(v(at));
        show(cast, at, way, BossVfx.tombDoor(theme(cast), gate, open, slam, wait));
        every(cast, 14, 5, 3, i -> {
            owed[0] -= .15;
            for (LivingEntity held : strikeAround(cast, at, radius, cast.power() * .15)) { shove(cast, held, door, -.35, .05); controls.slow(cast.source, held, .5, 12); }
        });
        later(cast, slam, () -> { owed[0] = 0; strikeAround(cast, door, radius + .4, cast.power() * .55); });
        later(cast, open, () -> then(cast, slam - open + wait, rest -> {
            cast.stop(); gate.phase = 1; gate.end();
            if (owed[0] > 0) later(rest, 3, () -> strikeAround(rest, door, radius + .4, cast.power() * owed[0]));
            passThrough(rest, target, door);
        }));
        return true;
    }
    /** In here, out behind the target. When it is gone, the holder comes out where the door stood. */
    private void passThrough(Cast cast, LivingEntity target, Location door) {
        Player player = cast.source; int in = 4, stab = 5;
        show(cast, BossAnswerVfx.wayIn(theme(cast), in));
        later(cast, in, () -> {
            boolean there = targeting.enemy(player, target); Location goal = there ? target.getLocation() : door; Vector way = flat(player.getLocation(), goal);
            Location exit = there ? targeting.landing(player, goal.clone().add(way.clone().multiply(1.4 + target.getWidth() / 2))) : null;
            if (exit == null) exit = targeting.landing(player, door);
            if (exit != null) { if (there) { Vector back = flat(exit, goal); exit.setDirection(back.setY(-.12)); } blink(cast, exit); }
            if (!there) return;
            Location from = player.getLocation();
            show(cast, from, flat(from, goal), BossAnswerVfx.wayOut(theme(cast), Math.hypot(goal.getX() - from.getX(), goal.getZ() - from.getZ()), stab));
            later(cast, stab, () -> hit(cast, target, cast.power()));
        });
    }
}
