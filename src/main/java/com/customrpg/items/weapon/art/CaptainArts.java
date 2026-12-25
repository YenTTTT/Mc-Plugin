package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.managers.MobManager;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** The skills of the weapons that the later elites drop, from the siege crossbow to the gate. */
final class CaptainArts extends ArtRuntime {
    /** For how long the rope holds, the hole stays open, the gold sticks, the suits of armour wait, and the chair stands. */
    private static final int ROPE = 70, HOLE = 80, GILDED = 100, HALT = 60, SEATED = 60;
    CaptainArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("siege_bolt", this::siegeBolt).value("range", 10, 40).value("root", 0, 3);
        second("siege_bolt");
        active("three_leaps", this::threeLeaps).value("step", 1.5, 5);
        second("three_leaps").value("back", 2, 6).value("range", 3, 8).value("less", 0, .25);
        active("crust_lift", this::crustLift).value("range", 4, 8).value("root", 0, 2);
        second("crust_lift").value("radius", 2, 5).value("seconds", 1, 5);
        active("gold_fan", this::goldFan).value("range", 3, 8).value("burn", 0, .7).value("root", 0, 2);
        second("gold_fan").value("splash", 1, 5);
        active("tax_bill", this::taxBill).value("seconds", 1, 5).value("rate", 0, .3).value("most", 0, .6);
        second("tax_bill").value("reach", 3, 14);
        active("pointed_charge", this::pointedCharge).value("range", 6, 18);
        second("pointed_charge");
        active("reserved_seat", this::reservedSeat).value("range", 4, 14);
        second("reserved_seat").value("range", 3, 12);
        active("falling_gate", this::fallingGate).value("seconds", 1, 6);
        second("falling_gate").value("range", 2, 6).value("root", 0, 2);
    }
    private static boolean within(LivingEntity target, Location at, double radius) { return target.getWorld().equals(at.getWorld()) && target.getLocation().distanceSquared(at) <= radius * radius; }
    private boolean siegeBolt(Cast cast) {
        Player player = cast.source; double speed = 1.9; Vector way = player.getEyeLocation().getDirection(); List<LivingEntity> met = new ArrayList<>();
        Location from = player.getEyeLocation().add(way.clone().multiply(1.2)).add(0, -.3, 0); Anchor log = new Anchor(v(from));
        Consumer<Location> stops = at -> {
            if (!met.isEmpty()) controls.root(player, met.getLast(), cast.ticks("root"));
            Location floor = targeting.ground(at, 1, 12), lies = floor == null ? at : floor.add(0, .35, 0);
            log.phase = CaptainVfx.LIES; log.move(v(lies)).turn(v(way.clone().setY(way.getY() * .05)));
            then(cast, ROPE, back -> haul(back, lies, log));
            later(cast, ROPE, () -> { if (log.phase == CaptainVfx.LIES) log.end(); });
        };
        Shot bolt = shoot(cast, from, way.clone().multiply(speed)).thickness(.6).life((int) (cast.value("range") / speed)).onStep(shot -> log.move(shot.anchor.at())).onHit((shot, target) -> {
            met.add(target); hit(cast, target, cast.power() * (met.size() == 1 ? 1 : SECONDARY)); controls.push(target, way.clone().setY(0).multiply(.4).setY(.1));
            return false;
        }).onWall(stops).onEnd(stops);
        if (!launch(bolt)) return false;
        show(cast, from, way, CaptainVfx.siegeBolt(theme(cast), log, follow(cast, player, .8), ROPE + 40));
        return true;
    }
    /** The log comes home to where the holder stands now and takes along whom it meets. */
    private void haul(Cast cast, Location lies, Anchor log) {
        Player player = cast.source; Vector home = flat(player.getLocation(), lies); Location end = beside(player.getLocation(), home, Math.min(4, lies.distance(player.getLocation())), 0).add(0, .35, 0);
        Vector line = end.toVector().subtract(lies.toVector()); int ticks = (int) Math.clamp(line.length() / 1.5, 6, 18); List<LivingEntity> taken = new ArrayList<>();
        log.phase = CaptainVfx.HAULED;
        show(cast, player.getLocation(), home, CaptainAnswerVfx.winch(theme(cast), ticks));
        every(cast, 1, 1, ticks + 4, i -> {
            Location at = lies.clone().add(line.clone().multiply(VfxShapes.smooth(Math.min(1, (i + 1.0) / ticks)))); log.move(v(at)).turn(v(home));
            for (LivingEntity target : targeting.around(player, at, 1.7, 2.5)) if (!taken.contains(target)) { taken.add(target); hit(cast, target, cast.power() * (taken.size() == 1 ? 1 : SECONDARY)); }
            for (LivingEntity target : taken) { Vector pull = at.toVector().subtract(target.getLocation().toVector()).setY(0); controls.push(target, pull.multiply(Math.min(1, 1.9 / Math.max(.1, pull.length()))).setY(.12)); }
            if (i == ticks + 3) { log.end(); for (LivingEntity target : taken) controls.push(target, new Vector(0, .1, 0)); }
        });
    }
    private boolean threeLeaps(Cast cast) {
        double[] shares = {.3, .3, .4}; LivingEntity aimed = targeting.aim(cast.source, 10);
        for (int n = 0; n < 3; n++) {
            int nth = n;
            Runnable jump = () -> {
                Player player = cast.source; boolean chase = aimed != null && !aimed.isDead() && aimed.getLocation().distance(player.getLocation()) < 12;
                Vector way = chase ? flat(player.getLocation(), aimed.getLocation()) : Targeting.flat(player);
                double far = chase ? Math.min(cast.value("step"), aimed.getLocation().distance(player.getLocation()) - 1.5) : cast.value("step");
                if (far > .6) rush(cast, way, far, 5, null, null);
                later(cast, 5, () -> {
                    show(cast, player.getLocation(), way, CaptainVfx.claws(theme(cast), nth));
                    hitAll(cast, targeting.cone(player, player.getEyeLocation(), way, 3.8, 120), cast.power() * shares[nth]);
                    if (nth == 0) then(cast, 60, flip -> { cast.stop(); backflip(flip); });
                });
            };
            if (n == 0) jump.run(); else later(cast, n * 8, jump);
        }
        return true;
    }
    private void backflip(Cast cast) {
        Player player = cast.source; Location start = player.getLocation(); Vector way = Targeting.flat(player); double range = cast.value("range");
        Location goal = targeting.slide(player, way.clone().multiply(-1), cast.value("back"));
        show(cast, start, way, CaptainAnswerVfx.fireKick(theme(cast), range)); wards.ward(player, cast.value("less"), 15);
        leap(cast, goal == null ? start : goal, 9, 1.4, () -> {});
        sweep(cast, 2, CaptainAnswerVfx.KICK, i -> beside(start, way, CaptainAnswerVfx.kick(i + 2, range), 0), 1.5, cast.power(), null);
    }
    /** Enemies on a strip of ground that begins at a place and runs along a direction. */
    private List<LivingEntity> strip(Cast cast, Location from, Vector way, double near, double far, double half) {
        Vector left = new Vector(way.getZ(), 0, -way.getX());
        return targeting.around(cast.source, from.clone().add(way.clone().multiply((near + far) / 2)), Math.hypot((far - near) / 2, half) + .3, 3.5).stream().filter(target -> {
            Vector off = target.getLocation().toVector().subtract(from.toVector()); double along = off.dot(way);
            return along >= near - .3 && along <= far + .3 && Math.abs(off.dot(left)) <= half + .3;
        }).toList();
    }
    private boolean crustLift(Cast cast) {
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source); double range = cast.value("range"), hinge = CaptainVfx.hinge(range);
        Set<LivingEntity> under = new LinkedHashSet<>(); Anchor hole = new Anchor(v(start));
        show(cast, start, way, CaptainVfx.crustLift(theme(cast), hole, range, CaptainVfx.TURNED + HOLE + 10));
        later(cast, CaptainVfx.PRIED, () -> { for (LivingEntity target : strip(cast, start, way, 0, hinge, CaptainVfx.SLAB)) { under.add(target); controls.hurl(target, way, (range - hinge) * .7, .34); } });
        later(cast, CaptainVfx.TURNED, () -> {
            under.addAll(strip(cast, start, way, hinge, range, CaptainVfx.SLAB));
            for (LivingEntity target : hitAll(cast, List.copyOf(under), cast.power())) controls.root(cast.source, target, cast.ticks("root"));
            then(cast, HOLE, fire -> { hole.phase = 1; hole.end(); cast.stop(); erupt(fire, start, way, hinge); });
        });
        later(cast, CaptainVfx.TURNED + HOLE, hole::end);
        return true;
    }
    private void erupt(Cast cast, Location start, Vector way, double hinge) {
        Location middle = beside(start, way, (1 + hinge) / 2, 0); double radius = cast.value("radius"); int times = Math.max(1, cast.ticks("seconds") / 10);
        show(cast, middle, way, CaptainAnswerVfx.eruption(theme(cast), 4, 4 + times * 10, radius, hinge - 1));
        later(cast, 4, () -> { for (LivingEntity target : strip(cast, start, way, 1, hinge, CaptainVfx.SLAB)) controls.push(target, new Vector(0, .6, 0)); });
        every(cast, 4, 10, times, i -> strikeAround(cast, middle, radius, cast.power() / times));
    }
    private void scorch(Cast cast, List<LivingEntity> targets, double burn) {
        for (int i = 0; i < targets.size(); i++) {
            double share = i == 0 ? 1 : SECONDARY; LivingEntity target = targets.get(i);
            hit(cast, target, (cast.power() - burn) * share); dot(cast, target, burn * share, 60); target.setFireTicks(Math.max(target.getFireTicks(), 50));
        }
    }
    private boolean goldFan(Cast cast) {
        Player player = cast.source; Vector way = Targeting.flat(player); double range = cast.value("range");
        show(cast, CaptainVfx.goldFan(theme(cast), 5, range, Math.toRadians(45)));
        later(cast, 7, () -> {
            List<LivingEntity> met = targeting.cone(player, player.getEyeLocation(), way, range, 95);
            scorch(cast, met, cast.value("burn"));
            for (LivingEntity target : met) controls.root(player, target, cast.ticks("root"));
            if (met.isEmpty()) return;
            Anchor gold = new Anchor(v(player.getLocation()));
            show(cast, player.getLocation(), way, CaptainVfx.gilded(theme(cast), gold, met.stream().limit(CaptainVfx.COATS).map(target -> new CaptainVfx.Coat(follow(cast, target, 0), target.getWidth(), target.getHeight())).toList(), GILDED));
            later(cast, 13, () -> then(cast, GILDED - 21, knock -> { cast.stop(); gold.end(); knockOff(knock, met); }));
        });
        return true;
    }
    private void knockOff(Cast cast, List<LivingEntity> coated) {
        Player player = cast.source; LivingEntity aimed = targeting.aim(player, 24); List<LivingEntity> rest = new ArrayList<>(coated);
        if (rest.remove(aimed)) rest.addFirst(aimed);
        rest.removeIf(target -> target.isDead() || !target.isValid() || !within(target, player.getLocation(), 24));
        Location from = player.getLocation(); Vector way = Targeting.flat(player);
        double splash = cast.value("splash");
        show(cast, from, way, CaptainAnswerVfx.knockOff(theme(cast), rest.stream().limit(CaptainVfx.COATS).map(target -> new CaptainVfx.Coat(follow(cast, target, 0), target.getWidth(), target.getHeight())).toList(), 5, splash));
        later(cast, 5, () -> {
            Set<LivingEntity> bystanders = new LinkedHashSet<>(); for (LivingEntity target : rest) bystanders.addAll(targeting.around(player, target.getLocation(), splash));
            rest.forEach(bystanders::remove); hitAll(cast, rest, cast.power()); for (LivingEntity target : bystanders) hit(cast, target, cast.power() * SECONDARY);
        });
    }
    private static double life(LivingEntity target) { return MobManager.getVirtualCurrentHP(target) + target.getAbsorptionAmount(); }
    private boolean taxBill(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 10);
        if (target == null) return noTarget(cast.source);
        int stamp = 7, bill = stamp + cast.ticks("seconds"); Location at = target.getLocation(); double[] before = {0};
        show(cast, at, flat(at, cast.source.getLocation()), CaptainVfx.taxBill(theme(cast), follow(cast, target, 0), stamp, bill));
        controls.slow(cast.source, target, .3, bill);
        later(cast, stamp, () -> {
            hit(cast, target, cast.power() * .35); before[0] = life(target);
            then(cast, bill - stamp, claim -> { cast.stop(); guarantee(claim, target, cast.power() * .65, extra(cast, target, before[0])); });
        });
        later(cast, bill, () -> hit(cast, target, cast.power() * .65 + extra(cast, target, before[0])));
        return true;
    }
    /** What the bill grew by since the stamp. */
    private double extra(Cast cast, LivingEntity target, double before) { return Math.min(cast.value("most"), Math.max(0, before - life(target)) / Math.max(1e-6, dps(cast.source)) * cast.value("rate")); }
    /** The bill is due now. Whom the holder looks at pays as well, else the one nearest to the debtor; without anybody else the debtor answers for himself. */
    private void guarantee(Cast cast, LivingEntity debtor, double bill, double extra) {
        Player player = cast.source; double reach = cast.value("reach"); LivingEntity aimed = targeting.aim(player, reach + 10); Location from = debtor.getLocation();
        LivingEntity other = aimed != null && !aimed.equals(debtor) && within(aimed, from, reach) ? aimed
                : targeting.around(player, from, reach).stream().filter(target -> !target.equals(debtor)).findFirst().orElse(debtor);
        Location to = other.getLocation();
        show(cast, from, other == debtor ? flat(from, player.getLocation()) : flat(from, to), CaptainAnswerVfx.guarantee(theme(cast), v(to).sub(v(from)), 6));
        controls.slow(player, other, .5, 10);
        later(cast, 6, () -> { if (other == debtor) hit(cast, debtor, bill + extra + cast.power()); else { hit(cast, debtor, bill + extra); hit(cast, other, cast.power() + extra); } });
    }
    private boolean pointedCharge(Cast cast) {
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source); int ticks = 16; double range = cast.value("range"); long born = now(); Anchor squad = new Anchor(v(start));
        show(cast, start, way, CaptainVfx.pointedCharge(theme(cast), squad, ticks, range, ticks + HALT));
        sweep(cast, 3, ticks - 1, i -> beside(start, way, Math.max(.5, CaptainVfx.charge(i + 3, ticks, range) + 1), 0), 2.8, cast.power(), target -> controls.push(target, way.clone().multiply(.5).setY(.2)));
        later(cast, 6, () -> then(cast, ticks + HALT - 16, back -> { cast.stop(); squad.end(); aboutTurn(back, start, way, CaptainVfx.charge(now() - born, ticks, range)); }));
        return true;
    }
    private void aboutTurn(Cast cast, Location start, Vector way, double far) {
        int ticks = CaptainAnswerVfx.ABOUT + (int) Math.clamp(far / 1.1, 5, 14);
        show(cast, start, way, CaptainAnswerVfx.aboutTurn(theme(cast), ticks, far));
        sweep(cast, CaptainAnswerVfx.ABOUT, ticks - CaptainAnswerVfx.ABOUT + 1, i -> beside(start, way, Math.max(.5, CaptainAnswerVfx.retreat(i + CaptainAnswerVfx.ABOUT, ticks, far) - 1), 0), 2.8, cast.power(), target -> controls.push(target, way.clone().multiply(-.6).setY(.2)));
    }
    private boolean reservedSeat(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range")); int sit = 8, curtain = 26; long born = now();
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation(); Anchor chair = new Anchor(v(at)); chair.value = curtain; controls.slow(cast.source, target, .5, 10);
        show(cast, at, flat(at, cast.source.getLocation()), CaptainVfx.reservedSeat(theme(cast), chair, sit, sit + SEATED + 40));
        later(cast, sit, () -> {
            hit(cast, target, cast.power() * .2); controls.root(cast.source, target, 18);
            then(cast, SEATED, push -> { cast.stop(); reseat(push, chair, at, target, (int) (now() - born), curtain, cast.power() * .8); });
        });
        later(cast, curtain, () -> strikeAround(cast, at, 2.2, cast.power() * .8));
        later(cast, sit + SEATED, chair::end);
        return true;
    }
    /** The chair goes where the holder looks. When the curtain has not come down yet, it does so where the chair stops. Bosses are too heavy: their chair stays. */
    private void reseat(Cast cast, Anchor chair, Location at, LivingEntity guest, int age, int curtain, double fall) {
        Player player = cast.source; Vector way = Targeting.flat(player); int go = 2, ticks = 10; boolean sits = !guest.isDead() && within(guest, at, 2.2), waits = age < curtain;
        double far = sits && controls.boss(guest) ? 0 : Math.max(0, targeting.reach(at.clone().add(0, .8, 0), way, cast.value("range") + .8) - .8); Set<LivingEntity> met = new HashSet<>(sits ? List.of(guest) : List.of());
        if (waits) chair.value = age + go + ticks + 5;
        show(cast, at, way, CaptainAnswerVfx.reseat(theme(cast), go, ticks, far));
        if (sits) later(cast, go, () -> hit(cast, guest, cast.power()));
        every(cast, go, 1, ticks, i -> {
            Location now = beside(at, way, far * VfxShapes.out((i + 1.0) / ticks), 0); chair.move(v(now));
            for (LivingEntity target : targeting.around(player, now, 1.5, 2.5)) if (met.add(target)) { hit(cast, target, cast.power() * (met.size() == 1 ? 1 : SECONDARY)); if (far > 0) shove(cast, target, now, .5, .25); }
            if (sits && far > 0) controls.push(guest, now.toVector().subtract(guest.getLocation().toVector()).multiply(.8).setY(.05));
            if (i < ticks - 1) return;
            if (waits) later(cast, 5, () -> strikeAround(cast, now, 2.2, fall));
            later(cast, waits ? 18 : 6, chair::end);
        });
    }
    private boolean fallingGate(Cast cast) {
        Location gate = ahead(cast, 2.6); Vector way = Targeting.flat(cast.source); int land = 10, ticks = cast.ticks("seconds"); Anchor stands = new Anchor(v(gate));
        show(cast, gate, way, CaptainVfx.fallingGate(theme(cast), stands, land, ticks));
        later(cast, land, () -> {
            List<LivingEntity> under = strip(cast, gate, way, -1.2, 1.2, 2.4); hitAll(cast, under, cast.power()); for (LivingEntity target : under) controls.push(target, way.clone().multiply(.5).setY(.2));
            then(cast, ticks, push -> { cast.stop(); stands.phase = CaptainVfx.PUSHED; stands.end(); topple(push, gate, way); });
        });
        every(cast, land + 2, 2, ticks / 2, i -> {
            for (LivingEntity target : strip(cast, gate, way, -.6, .6, 2.4)) {
                double side = target.getLocation().toVector().subtract(gate.toVector()).dot(way);
                controls.push(target, way.clone().multiply(side < 0 ? -.35 : .35).setY(.05));
            }
        });
        Location middle = gate.clone().add(0, 1.7, 0);
        later(cast, land, () -> wards.screen(cast, middle, 3.2, ticks, at -> Math.abs(at.toVector().subtract(middle.toVector()).dot(way)) < .9));
        return true;
    }
    /** The gate falls away from the holder, whichever side he stands on. */
    private void topple(Cast cast, Location gate, Vector way) {
        Vector away = cast.source.getLocation().toVector().subtract(gate.toVector()).dot(way) > 0 ? way.clone().multiply(-1) : way; double range = cast.value("range");
        show(cast, gate, away, CaptainAnswerVfx.topple(theme(cast), 8, range));
        later(cast, 8, () -> { for (LivingEntity target : hitAll(cast, strip(cast, gate, away, 0, range, 2.4), cast.power())) controls.root(cast.source, target, cast.ticks("root")); });
    }
}
