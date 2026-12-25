package com.customrpg.crown.boss.arena;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.arena.ArenaVfx.*;
import com.customrpg.mobs.combat.Act;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.arena.ArenaParts.*;

/**
 * The champion of the pit, and the crowd that came to see him. Whoever slips out of a blow, strikes his back or answers
 * his dare wins applause. With full applause the crowd throws a present into the sand, and he is too insulted to fight
 * for a while. Whoever only stands about is pelted with tomatoes.
 */
public final class ArenaFight extends Fight {
    private static final double CLEAVE = 5, WIDE = 170, WHIRL = 3.1, LEAP = 3, FRUIT = 1.4, RING = 4.5, BEHIND = Math.cos(Math.toRadians(112));
    private static final int SECOND = 28, FLIGHT = 14, CRACK = 26, SPIN = 44, RUSH = 26, LATE = 9;

    private final Kit kit = new Kit(new Motion(this::now, IDLE), new Motion(this::now, left(IDLE)));
    /** When somebody was last struck, last did something worth looking at, and last struck his back. */
    private final Map<UUID, Long> struck = new HashMap<>(), active = new HashMap<>(), behind = new HashMap<>();
    private double favour, nerve;
    private String last = "";
    private Act dare;
    private boolean spearNext = true;
    private long dazed;

    public ArenaFight(Setting setting) {
        super(setting);
        attack("cleave", this::cleave);
        attack("rush", (attack, prey) -> rush(attack, prey, bare() ? 2 : 1));
        attack("hurl", this::hurl);
        attack("whirl", this::whirl);
        attack("leap", this::stomp);
        attack("dare", this::dare);
        guard(number("calm"));
    }
    private boolean twoAxes() { return phase() > 1; }
    private boolean bare() { return phase() > 2; }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        crowd();
        carried("gear", anchor -> new Gear(anchor, kit));
        show("arrival", new Arrival());
        kit.roar = 1;
        kit.right.play(to(0, STUCK), to(Arrival.GRAB + 2, STUCK), to(Arrival.GRAB + 12, RAISED), to(Arrival.TICKS, RAISED));
        scene().later(Arrival.AXE, () -> kit.rightAxe = true).later(Arrival.GRAB + 10, () -> kit.roar = 1.6).later(Arrival.LAND, () -> {
            body().setInvisible(false);
            for (var slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) wear(slot, true);
        });
        return Arrival.TICKS;
    }
    private void crowd() { fixture("crowd", center(), new Vector(0, 0, 1), anchor -> new Crowd(anchor, kit)); }
    @Override protected int phase(int number) {
        tidy();
        kit.roar = 1.6;
        if (number == 2) {
            kit.right.play(to(10, LEANING), to(SecondAxe.CATCH, LEANING), to(SecondAxe.TICKS, RAISED));
            kit.left.play(to(8, left(SCOLD)), to(SecondAxe.CATCH, left(SCOLD)), to(SecondAxe.TICKS, left(RAISED)));
            show("second", new SecondAxe());
            scene().later(SecondAxe.CATCH, () -> kit.leftAxe = true);
            return SecondAxe.TICKS + 6;
        }
        kit.right.play(to(10, ASIDE), to(Undress.TICKS - 8, ASIDE), to(Undress.TICKS, RAISED));
        kit.left.play(to(10, left(ASIDE)), to(Undress.TICKS - 8, left(ASIDE)), to(Undress.TICKS, left(RAISED)));
        show("undress", new Undress());
        scene().later(Undress.RIP, () -> wear(EquipmentSlot.CHEST, false));
        return Undress.TICKS + 4;
    }
    /** He sits down, laughs, holds up his arm for whoever beat him and goes to look for something to eat. */
    @Override protected int fall() {
        kit.favour = 1;
        kit.roar = 2;
        crowd();
        Player winner = nearest(at());
        if (winner != null) face(winner.getLocation());
        show("bow", new Bow());
        if (winner != null) scene().later(Bow.PROUD + 4, () -> show("winner", winner.getLocation(), new Vector(0, 0, 1), new Winner()));
        return Bow.TICKS;
    }
    @Override protected void opened() {
        tidy();
        // He has a word with the stands.
        face(arena.at(Math.atan2(at().getX() - center().getX(), at().getZ() - center().getZ()) + .6, arena.radius()));
        kit.right.rest(LEANING);
        kit.left.rest(left(LEANING));
        kit.right.play(to(8, SCOLD), to(14, POINT), to(20, SCOLD), to(27, POINT), to(34, SCOLD), to(48, LEANING));
        sound(at(), "entity.piglin_brute.angry", 1, .7);
    }
    @Override protected void closed() {
        kit.right.rest(IDLE);
        kit.left.rest(left(IDLE));
    }
    /** Whatever he was doing with his axes: they are back in his hands. */
    private void tidy() {
        kit.rightAxe = true;
        kit.leftAxe = twoAxes() && kit.leftAxe;
        dare = null;
        dazed = 0;
        guard(number(bare() ? "bare" : "calm"));
    }
    /** He needs a moment. Until then nothing protects him. */
    private void daze(int ticks, double force) {
        Act act = act();
        dazed = now() + ticks;
        guard(Math.max(1, number("bare")));
        kit.right.play(to(6, LEANING), to(ticks, LEANING));
        kit.left.play(to(6, left(LEANING)), to(ticks, left(LEANING)));
        show(act, "stars", at(), forward(), new Stars(ticks, force));
        act.later(ticks, this::tidy);
    }

    // ---- the crowd

    /** Something worth a cheer. In the second phase the same trick twice bores them, in the third they cheer for everything. */
    private void applause(Player player, String trick, double amount) {
        if (isOpen()) return;
        active.put(player.getUniqueId(), now());
        double worth = amount / Math.sqrt(Math.max(1, fighters().size()));
        if (phase() == 2 && trick.equals(last)) worth *= .6;
        if (bare()) worth *= 1.3;
        last = trick;
        favour = Math.min(1, favour + worth);
        kit.roar = Math.max(kit.roar, .5 + amount * 2);
    }
    /** Watches who leaves an area before it is struck. Leaving at the last moment is worth twice as much. */
    private void dodge(Act act, Zone zone, int strike, int over) {
        long begin = now() + strike;
        Map<UUID, Long> inside = new HashMap<>();
        act.every(1, 1, strike, i -> {
            for (Player player : fighters()) if (zone.covers(player.getLocation().getX(), player.getLocation().getZ())) inside.put(player.getUniqueId(), now());
        });
        act.later(over + 1, () -> {
            for (Player player : fighters()) {
                Long seen = inside.get(player.getUniqueId());
                if (seen == null || struck.getOrDefault(player.getUniqueId(), -100L) >= begin) continue;
                boolean late = begin - seen <= LATE;
                applause(player, "dodge", number("dodge") * (late ? 2 : 1));
                if (late) show("late" + player.getEntityId(), player.getLocation(), new Vector(0, 0, 1), new Late());
            }
        });
    }
    private Consumer<Player> mark(Consumer<Player> also) { return player -> { struck.put(player.getUniqueId(), now()); also.accept(player); }; }

    @Override protected void hurt(Player by, double share) {
        active.put(by.getUniqueId(), now());
        if (dare != null) {
            nerve += share;
            kit.nerve = Math.min(1, nerve / number("nerve"));
            if (nerve < number("nerve")) return;
            dare.stop();
            applause(by, "dare", number("dare"));
            show("answer", new Answer());
            daze(34, .5);
            return;
        }
        double x = by.getLocation().getX() - at().getX(), z = by.getLocation().getZ() - at().getZ(), far = Math.hypot(x, z);
        if (now() < dazed || far < .3 || (x * facing().x() + z * facing().z()) / far > BEHIND || now() - behind.getOrDefault(by.getUniqueId(), -100L) < 16) return;
        behind.put(by.getUniqueId(), now());
        applause(by, "back", number("back"));
        sound(at(), "entity.piglin.jealous", .7, 1.3);
    }
    @Override protected void tick() {
        if (favour >= 1 && !isOpen()) present();
        kit.favour = favour;
        if (now() % 10 != 0 || isOpen()) return;
        long bored = (long) (number("bored") * 20);
        for (Player player : fighters()) {
            if (now() - active.computeIfAbsent(player.getUniqueId(), id -> now()) < bored) continue;
            // They bought a ticket. After the first tomato the next one comes sooner.
            active.put(player.getUniqueId(), now() - bored / 2);
            favour = Math.max(0, favour - .05);
            say("bored");
            fruit(List.of(player.getLocation()));
        }
    }
    /** Full applause: something falls into the sand near somebody, and the champion takes it badly. */
    private void present() {
        open((int) (number("open") * 20));
        if (!isOpen()) return;
        favour = 0;
        kit.roar = 2;
        Player near = nearest(at());
        if (near == null) return;
        boolean hungry = fighters().stream().anyMatch(player -> player.getHealth() < player.getMaxHealth() * .5), spear = !hungry && spearNext;
        spearNext = !spear;
        // Two or three steps behind whoever is closest, never under the champion.
        Vector away = near.getLocation().subtract(at()).toVector().setY(0);
        if (away.lengthSquared() < .01) away = forward();
        Location goal = combat.floor(arena.inside(near.getLocation().add(away.normalize().multiply(2.5)).add(random.nextDouble(-1, 1), 0, random.nextDouble(-1, 1)), 2));
        int stay = (int) (number("open") * 20) + 60;
        Anchor gift = fixture("gift", goal, new Vector(0, 0, 1), anchor -> new Present(anchor, spear, stay));
        scene().later(Present.FALL, () -> pickup(goal, 1.5, stay, player -> { if (spear) cast(player); else feast(player); }).onEnd(done -> gift.end()));
    }
    /** The spear nearly flies by itself. It was made for bigger hands. */
    private void cast(Player by) {
        Location from = by.getLocation();
        Vector way = at().subtract(from).toVector().setY(0);
        if (way.lengthSquared() < .01) way = forward();
        show("cast", from, way, new Thrown(way.length()));
        kit.roar = 2;
        scene().later(Thrown.FLIGHT, () -> {
            int more = (int) (number("spear") * 20);
            if (isOpen()) longer(more); else open(more);
            if (!isOpen()) return;
            show("pierced", new Pierced(more));
            sound(at(), "entity.piglin_brute.hurt", 1, .6);
        });
    }
    private void feast(Player by) {
        for (Player player : fighters()) plugin.getCombatBalance().heal(player, player.getMaxHealth() * number("ham") * (player.equals(by) ? 1 : .5));
        show("feast", by.getLocation(), new Vector(0, 0, 1), new Feast());
    }
    /** What the cheap seats think of it. */
    private void fruit(List<Location> places) {
        Act act = scene();
        kit.booing = 40;
        for (Location place : places) {
            Location goal = combat.floor(arena.inside(place, .6));
            var circle = circle(goal, FRUIT);
            double seat = Math.atan2(goal.getX() - center().getX(), goal.getZ() - center().getZ()) + random.nextDouble(-.7, .7);
            V from = VisualStage.v(arena.at(seat, Crowd.ROW).add(0, Crowd.HIGH + 1, 0)).sub(VisualStage.v(goal));
            warn(act, circle, Fruit.FLIGHT);
            show(act, "fruit", goal, new Vector(0, 0, 1), new Fruit(from, FRUIT));
            act.later(Fruit.FLIGHT, () -> hit(circle, number("fruit"), player -> combat.slow(player, .25, 30)));
        }
    }

    // ---- what he does

    @Override protected void stalk(Player target) { walk(target.getLocation(), 3.4, bare() ? 1.35 : 1); }

    /** One broad cut in front of him, and with the second axe another one behind him. */
    private Act cleave(Attack attack, Player prey) {
        int w = attack.windup, again = w + SECOND;
        var front = cone(CLEAVE, WIDE);
        Consumer<Player> also = mark(player -> shove(player, at(), .6));
        kit.right.play(to(w - 5, swung(-150)), snap(w - 2, swung(-60)), to(w, swung(20)), to(w + 3, swung(95)), to(w + 14, swung(105)));
        Act act = strike(attack, front, also);
        show(act, "cleave", at(), forward(), new Cleave(w, CLEAVE, WIDE, false));
        dodge(act, front::covers, w, w);
        if (!twoAxes()) return act.later(w + 10, () -> {});
        var back = new Shape.Cone(front.at(), facing().mul(-1), CLEAVE, WIDE);
        kit.left.play(to(w + 4, left(swung(-20))), to(again - 5, left(swung(10))), snap(again - 2, left(swung(-100))), to(again + 1, left(swung(-200))), to(again + 4, left(swung(-260))), to(again + 12, left(swung(-260))));
        act.later(w, () -> {
            warn(act, back, SECOND);
            show(act, "second-cut", at(), forward().multiply(-1), new Cleave(SECOND, CLEAVE, WIDE, true));
            dodge(act, back::covers, SECOND, SECOND);
        });
        return act.later(again, () -> hit(back, attack.k, also)).later(again + 10, () -> {});
    }
    /** Right across the sand. When nobody is in the way, the wall is. */
    private Act rush(Attack attack, Player prey, int left) {
        face(prey.getLocation());
        double far = arena.radius() * 2, way = Math.max(1, arena.toRim(at(), forward()) - 1);
        int run = (int) Math.round(RUSH * way / far);
        boolean[] met = {false};
        kit.right.play(to(attack.windup - 4, DRAG), to(attack.windup + run, DRAG));
        kit.left.play(to(attack.windup - 4, left(DRAG)), to(attack.windup + run, left(DRAG)));
        var lane = lane(at(), forward(), way + 1.5, 3.6);
        Act act = charge(attack, forward(), far, RUSH, 1.1, mark(player -> { met[0] = true; shove(player, at(), 1.1); }), () -> {
            show("wall", new Wall(met[0]));
            Player next = nearest(at());
            if (left > 1 && next != null) { rush(attack, next, left - 1); return; }
            if (met[0]) return;
            kit.roar = 1.2;
            say("dizzy");
            daze((int) (number("daze") * 20), 1);
        });
        show(act, "rush", at(), forward(), new Rush(attack.windup, run, far / RUSH));
        // The run is over when it arrives, so the crowd judges one step earlier.
        dodge(act, lane::covers, attack.windup, attack.windup + Math.max(1, run - 2));
        return act;
    }
    /** The axe flies a loop and comes back to his hand. With two of them the loops cross. */
    private Act hurl(Attack attack, Player prey) {
        int w = attack.windup, home = w + Loop.TICKS, axes = twoAxes() ? 2 : 1;
        Location from = at();
        double far = Math.clamp(from.distance(prey.getLocation()), 3, arena.radius());
        kit.right.play(to(w - 6, RAISED), snap(w, THROWN), to(w + 12, THROWN), to(home - 8, SCOLD), to(home, SCOLD));
        kit.left.play(to(w - 6, left(RAISED)), snap(w, left(THROWN)), to(w + 12, left(THROWN)), to(home - 8, left(SCOLD)), to(home, left(SCOLD)));
        Act act = act();
        List<Loop> loops = new ArrayList<>();
        for (int i = 0; i < axes; i++) {
            Loop loop = Loop.through(far, i == 0 ? -1 : 1, Math.atan2(facing().x(), facing().z()));
            loops.add(loop);
            moving(act, w, Loop.TICKS, tick -> { V p = loop.at(tick); return circle(from.clone().add(p.x(), 0, p.z()), Loop.RADIUS)::covers; }, attack.k, mark(player -> shove(player, at(), .5)));
        }
        dodge(act, (x, z) -> loops.stream().anyMatch(loop -> loop.covers(x - from.getX(), z - from.getZ())), w, home);
        show(act, "hurl", from, new Vector(0, 0, 1), new Hurl(loops, w));
        act.later(w, () -> kit.rightAxe = kit.leftAxe = false);
        act.later(home, () -> { kit.roar = .9; sound(at(), "item.trident.return", .9, .6); });
        return act.onEnd(done -> { kit.rightAxe = true; kit.leftAxe = twoAxes(); });
    }
    /** Round and round toward somebody, until he is dizzy himself. */
    private Act whirl(Attack attack, Player prey) {
        int w = attack.windup;
        Location from = at();
        Vector way = forward();
        V first = facing();
        double far = Math.clamp(arena.toRim(from, way) - 2, .5, 6.5);
        var lane = lane(from.clone().subtract(way.clone().multiply(WHIRL)), way, far + WHIRL * 2, WHIRL * 2);
        kit.right.play(to(w - 2, swung(-90)), to(w + SPIN + 2, swung(-90)));
        kit.left.play(to(w - 2, left(swung(-90))), to(w + SPIN + 2, left(swung(-90))));
        Act act = act();
        warn(act, lane, w);
        for (int half = 0; half < 2; half++) {
            int start = half * SPIN / 2;
            moving(act, w + start, SPIN / 2, i -> circle(from.clone().add(way.clone().multiply(far * (start + i) / SPIN)), WHIRL)::covers, attack.k, mark(player -> shove(player, at(), .7)));
        }
        dodge(act, lane::covers, w, w + SPIN);
        show(act, "whirl", from, way, new Whirl(w, SPIN, far, WHIRL, twoAxes()));
        act.every(w, 1, SPIN, i -> {
            body().setVelocity(way.clone().multiply(far / SPIN));
            face(VfxMath.rotate(first, V.UP, (i + 1) * Math.PI * 2 / Whirl.TURN));
        });
        return act.later(w + SPIN + 2, () -> { body().setVelocity(new Vector()); daze(24, .6); });
    }
    /** Down from above, and then the sand splits along six lines. */
    private Act stomp(Attack attack, Player prey) {
        Location goal = combat.floor(arena.inside(prey.getLocation(), 2));
        int land = attack.windup + FLIGHT, rest = land + CRACK + 4;
        kit.right.play(to(attack.windup - 2, RAISED), to(land - 4, RAISED), snap(land - 1, OVER), to(land, DOWN), to(rest, DOWN));
        kit.left.play(to(attack.windup - 2, left(RAISED)), to(land - 4, left(RAISED)), snap(land - 1, left(OVER)), to(land, left(DOWN)), to(rest, left(DOWN)));
        Act act = leap(attack, goal, FLIGHT, LEAP, mark(player -> shove(player, goal, .8)));
        dodge(act, circle(goal, LEAP)::covers, land, land);
        show(act, "stomp", goal, new Vector(0, 0, 1), new Stomp(land, LEAP));
        var cracks = new Cracks(random.nextDouble(Math.PI / 3));
        act.later(land, () -> {
            show(act, "cracks", goal, new Vector(0, 0, 1), new Split(cracks, CRACK));
            moving(act, CRACK, Cracks.RUN, i -> (x, z) -> cracks.covers(x - goal.getX(), z - goal.getZ(), Cracks.reach(i)), attack.k * .7, mark(player -> combat.slow(player, .3, 20)));
            dodge(act, (x, z) -> cracks.covers(x - goal.getX(), z - goal.getZ(), Cracks.FAR), CRACK, CRACK + Cracks.RUN);
        });
        return act.later(land + CRACK + Cracks.RUN + 2, () -> {});
    }
    /** "Come here." To strike him now is what the crowd wants to see. If nobody dares, they say so. */
    private Act dare(Attack attack, Player prey) {
        nerve = kit.nerve = 0;
        kit.right.play(to(10, POINT), to(24, POINT), to(32, ASIDE), to(attack.windup, ASIDE));
        kit.left.play(to(14, left(ASIDE)), to(attack.windup, left(ASIDE)));
        say("dare");
        Act act = dare = act();
        show(act, "dare", at(), forward(), new Dare(kit, attack.windup, RING));
        return act.later(attack.windup, () -> {
            dare = null;
            Player brave = nearest(at());
            if (brave != null && brave.getLocation().distance(at()) <= RING) { applause(brave, "dare", number("dare") / 2); return; }
            favour = Math.max(0, favour - .2);
            fruit(some(many(1, 4)).stream().map(Player::getLocation).toList());
        }).later(attack.windup + 12, () -> {}).onEnd(done -> { if (dare == act) dare = null; });
    }
}
