package com.customrpg.crown.boss.crypt;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.crypt.CryptVfx.*;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.crypt.CryptParts.*;

/**
 * The king of the tomb once locked a gate from outside, and doors are all he has left. Rows of them sweep the chamber,
 * and one door in every row is open. Chains to the sarcophagi hold him upright and take most of every blow: break them, or
 * the guards they belong to, and the last one pulls him to his knees. A verdict carried to an open sarcophagus does the same.
 */
public final class CryptFight extends Fight {
    /** The eight sarcophagi of the map stand in a circle around the middle. Number 0 is south, they go on toward east. */
    static final int COFFINS = 8;
    static final double COFFIN = 11, BESIDE = 9;
    private static final Vector NORTH = new Vector(0, 0, 1);
    private static final double CLEAVE = 5.4, WIDE = 125, LUNGE = 9.5, REST = 2.4, NEAR = 4;
    private static final int AGAIN = 24, HOP = 12, SNAP = 26;

    private final Kit kit = new Kit(new Motion(this::now, IDLE));
    private final List<Chain> chains = kit.chains;
    /** The floor he has left for himself. */
    private BossArena chamber = arena;

    public CryptFight(Setting setting) {
        super(setting);
        attack("cleave", this::cleave);
        attack("lunge", this::lunge);
        attack("doors", this::doors);
        attack("guards", this::guards);
        attack("verdict", this::verdict);
        attack("lock", this::lock);
    }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        guard(number("armour"));
        kit.back = Arrival.WAY;
        kit.arm.rest(PLANTED);
        show("arrival", new Arrival());
        scene().later(Arrival.OPEN, () -> { carried("gear", anchor -> new Gear(anchor, kit, arena.floor())); fixture("chains", center(), NORTH, anchor -> new Chains(anchor, kit)); })
                .every(Arrival.WALK, 1, Arrival.STEPS, i -> kit.back = Arrival.WAY * (1 - (i + 1.0) / Arrival.STEPS))
                .later(Arrival.TICKS - 8, () -> { kit.arm.play(to(3, RAISED), to(8, IDLE)); kit.arm.rest(IDLE); });
        return Arrival.TICKS;
    }
    @Override protected int phase(int number) {
        release();
        stand();
        if (number == 2) {
            kit.arm.play(to(8, RAISED), snap(14, PLANTED), to(40, PLANTED));
            show("sentence", center(), NORTH, new Sentence(COFFIN));
            force("verdict");
            return Sentence.TICKS;
        }
        // The doors come closer from all sides, and nobody stands behind him any more.
        guard(1);
        kit.figure.bow = .16;
        kit.arm.rest(TIRED);
        kit.room = number("chamber");
        kit.closing = now();
        chamber = new BossArena(center(), kit.room - 1);
        jump(scene(), combat.floor(center()), HOP);
        fixture("walls", center(), NORTH, anchor -> new Walls(anchor, kit));
        return Walls.COME + 4;
    }
    @Override protected int fall() { show("confession", new Confession()); return Confession.TICKS; }
    @Override protected void opened() {
        kit.figure.kneel = 1;
        kit.figure.bow = .34;
        kit.arm.rest(LEANING);
    }
    @Override protected void closed() { stand(); }
    private void stand() {
        kit.figure.kneel = 0;
        kit.figure.bow = phase() > 2 ? .16 : 0;
        kit.arm.rest(phase() > 2 ? TIRED : IDLE);
    }
    @Override protected double signHeight() { return 4; }
    @Override protected void stalk(Player prey) { walk(chamber.inside(prey.getLocation(), 0), 3, .95); }
    @Override protected void tick() {
        if (kit.room == 0 || !kit.graves.isEmpty() || now() % 4 != 0) return;
        // The doors push whoever is behind them into the chamber. They are in no hurry and hurt nobody.
        for (Player player : fighters()) if (arena.distance(player.getLocation()) > kit.radius(now()) - .7) shove(player, center(), -.45);
    }
    @Override protected void hurt(Player by, double share) {
        kit.figure.jolt();
        if (chains.isEmpty() || isOpen()) return;
        tell("chained");
        sound(at(), "block.chain.hit", .7, .6);
    }

    // ---- sword

    /** Once from his right, and once more from the left toward whoever is in front of him then. */
    private Act cleave(Attack attack, Player prey) {
        kit.arm.play(to(attack.windup - 5, swung(-130)), snap(attack.windup - 1, swung(-40)), to(attack.windup + 2, swung(80)), to(attack.windup + AGAIN - 5, swung(125)),
                snap(attack.windup + AGAIN - 1, swung(40)), to(attack.windup + AGAIN + 2, swung(-85)), to(attack.windup + AGAIN + 12, swung(-100)));
        Act act = strike(attack, cone(CLEAVE, WIDE), player -> shove(player, at(), .5));
        show(act, "cleave", at(), forward(), new Cleave(attack.windup, CLEAVE, WIDE, 1));
        return act.later(attack.windup + 2, () -> {
            Player next = nearest(at());
            if (next != null) face(next.getLocation());
            var again = cone(CLEAVE, WIDE);
            warn(act, again, AGAIN - 2);
            show(act, "backhand", at(), forward(), new Cleave(AGAIN - 2, CLEAVE, WIDE, -1));
            act.later(AGAIN - 2, () -> hit(again, attack.k, player -> shove(player, at(), .5)));
        }).later(attack.windup + AGAIN + 8, () -> {});
    }
    private Act lunge(Attack attack, Player prey) {
        kit.arm.play(to(attack.windup - 2, DRAWN), snap(attack.windup + 2, THRUST), to(attack.windup + 18, THRUST));
        Act act = charge(attack, forward(), Math.clamp(Math.min(at().distance(prey.getLocation()) + 3, chamber.toRim(at(), forward())), 2, LUNGE), 8, 1.2, player -> shove(player, at(), .8), () -> sound(at(), "block.anvil.place", .6, .6));
        show(act, "lunge", at(), forward(), new Lunge(attack.windup));
        return act;
    }

    // ---- doors

    /** He looks at somebody, and the doors come from behind him. */
    private Act doors(Attack attack, Player prey) {
        // In the small chamber they start in front of its walls, or nobody would see them.
        double room = kit.room > 0 ? kit.room - 1.2 : arena.radius() + 1, speed = number("speed") / 20 * (kit.room > 0 ? .8 : 1);
        int gap = (int) (number("row") * 20) + (phase() > 2 ? 8 : 0), rows = phase() > 2 ? 3 : 2;
        kit.arm.play(to(10, RAISED), snap(16, PLANTED), to(attack.windup + gap * (rows - 1), PLANTED));
        tell("doors");
        Act act = act();
        double first = Math.round(Math.atan2(prey.getLocation().getX() - at().getX(), prey.getLocation().getZ() - at().getZ()) / (Math.PI / 4)) * Math.PI / 4;
        int[] open = {-1};
        for (int i = 0; i < rows; i++) {
            // First one after the other, later from the side, in the end from anywhere.
            double angle = switch (phase()) { case 1 -> first; case 2 -> first + i * Math.PI / 2; default -> first + i * Math.PI / 2 * (random.nextBoolean() ? 1 : 3); };
            boolean same = phase() == 1 && i > 0;
            act.later(Math.max(1, i * gap), () -> {
                var row = new Row(angle, room, speed, open[0] = door(angle, room, same ? open[0] : -1, prey));
                Location middle = center();
                show(act, "row", middle, NORTH, new Doors(row, attack.windup));
                moving(act, attack.windup, row.ticks(), tick -> (x, z) -> row.covers(x - middle.getX(), z - middle.getZ(), tick), attack.k,
                        player -> shove(player, player.getLocation().subtract(row.along().x(), 0, row.along().z()), .9));
            });
        }
        return act;
    }
    /** Which door stands open: one next to where the prey is, or next to the one before. Never one in a corner. */
    private int door(double angle, double room, int before, Player prey) {
        var row = new Row(angle, room, .1, 0);
        int last = row.count() - 2;
        int near = before >= 0 ? before : row.door(prey.getLocation().getX() - center().getX(), prey.getLocation().getZ() - center().getZ());
        near = Math.clamp(near, 1, last);
        int next = near + (random.nextBoolean() ? 1 : -1);
        return next < 1 || next > last ? near * 2 - next : next;
    }
    /** Close to him is the only place where no door shuts. He says so himself. */
    private Act lock(Attack attack, Player prey) {
        Act act = act();
        Location middle = combat.floor(center());
        if (at().distance(middle) > .8) act.later(2, () -> jump(act, middle, HOP));
        tell("lock");
        kit.arm.play(to(attack.windup - 8, RAISED), snap(attack.windup, PLANTED), to(attack.windup + 16, PLANTED));
        kit.slam = now() + attack.windup;
        show(act, "locking", middle, NORTH, new Locking(attack.windup, NEAR, kit.room > 0 ? kit.room : arena.radius()));
        return flood(act, List.of(circle(middle, NEAR)), attack.windup, attack.k, player -> shove(player, middle, -.5), false)
                .later(attack.windup + 14, () -> {}).onEnd(done -> { if (!done) kit.slam = Long.MIN_VALUE / 2; });
    }

    // ---- what holds him

    /** Guards get up, and he takes the chains they bring. */
    @Override protected boolean wants(Attack attack) { return !attack.id.equals("guards") || chains.isEmpty(); }
    private Act guards(Attack attack, Player prey) {
        Act act = act();
        tell("guards");
        kit.arm.play(to(10, RAISED), to(attack.windup, RAISED), snap(attack.windup + 4, IDLE));
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < COFFINS; i++) { int number = i; if (chains.stream().noneMatch(chain -> chain.coffin == number)) free.add(i); }
        Collections.shuffle(free, random);
        for (int coffin : free.subList(0, Math.max(0, many(2, 3) - chains.size()))) {
            show(act, "coffin", arena.at(angle(coffin), COFFIN), center().subtract(arena.at(angle(coffin), COFFIN)).toVector(), new Rising(attack.windup));
            act.later(attack.windup, () -> bind(coffin));
        }
        return act.later(attack.windup + 4, () -> {});
    }
    private static double angle(int coffin) { return coffin * Math.PI * 2 / COFFINS; }
    private void bind(int coffin) {
        var chain = new Chain(coffin, now());
        chain.guard = add("tomb_guard", arena.at(angle(coffin), BESIDE - 1));
        chain.ring = spot(arena.at(angle(coffin), Chains.RING).add(0, .5, 0), 1, 1.2).tough(number("chain"))
                .onHit((by, share) -> { chain.shaken = now(); sound(chain.ring.at(), "block.chain.hit", 1, 1.1); }).onBreak((by, share) -> loosen(chain));
        chains.add(chain);
        guard(number("chained"));
    }
    @Override protected void lost(LivingEntity add) { chains.stream().filter(chain -> add.equals(chain.guard)).findFirst().ifPresent(this::loosen); }
    /** A chain is gone, and with it the guard at its end. The last one takes him off his feet. */
    private void loosen(Chain chain) {
        if (!chains.remove(chain)) return;
        chain.ring.remove();
        if (chain.guard != null && !chain.guard.isDead()) chain.guard.remove();
        Location from = arena.at(angle(chain.coffin), Chains.RING).add(0, 1.1, 0);
        show("snap" + chain.coffin, from, NORTH, new Snap(VisualStage.v(at()).add(new V(0, 1.7, 0)).sub(VisualStage.v(from))));
        kit.figure.jolt();
        if (!chains.isEmpty()) return;
        guard(number("armour"));
        open((int) (number("open") * 20));
    }
    private void release() {
        for (Chain chain : List.copyOf(chains)) { chain.ring.remove(); if (chain.guard != null) chain.guard.remove(); }
        chains.clear();
        guard(number("armour"));
    }

    // ---- the verdict

    /** One is accused. The sentence belongs into a sarcophagus, and two of them stand open. */
    private Act verdict(Attack attack, Player prey) {
        Act act = act();
        tell("verdict");
        kit.arm.play(to(10, POINT), to(attack.windup - 8, POINT), to(attack.windup - 2, RAISED), snap(attack.windup + 2, PLANTED), to(attack.windup + 10, PLANTED));
        List<Integer> graves = graves(prey);
        List<Shape.Circle> safe = graves.stream().map(grave -> circle(arena.at(angle(grave), BESIDE), REST)).toList();
        var paper = new Anchor(VisualStage.v(prey.getLocation()));
        kit.graves.addAll(graves);
        show(act, "accused", prey.getLocation(), NORTH, new Accused(paper, attack.windup));
        for (int grave : graves) show(act, "grave", arena.at(angle(grave), COFFIN), center().subtract(arena.at(angle(grave), COFFIN)).toVector(), new Grave(attack.windup, COFFIN - BESIDE, REST));
        act.every(1, 1, attack.windup - 1, i -> { if (fighters().contains(prey)) paper.move(VisualStage.v(prey.getLocation())); turn(prey.getLocation(), 6); });
        doom(act, List.of(prey), safe, attack.windup, attack.k, player -> show("judged", player.getLocation(), NORTH, new Judged()));
        return act.later(attack.windup, () -> {
            Location at = prey.getLocation();
            if (!fighters().contains(prey)) return;
            graves.stream().filter(grave -> safe.get(graves.indexOf(grave)).covers(at.getX(), at.getZ())).findFirst().ifPresent(grave -> deliver(grave, at));
        }).later(attack.windup + 10, () -> {}).onEnd(done -> kit.graves.clear());
    }
    /** Two sarcophagi the accused can walk to, neither next to him nor next to each other. */
    private List<Integer> graves(Player prey) {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < COFFINS; i++) { int number = i; if (chains.stream().noneMatch(chain -> chain.coffin == number)) all.add(i); }
        all.sort(Comparator.comparingDouble(grave -> Math.abs(arena.at(angle(grave), BESIDE).distance(prey.getLocation()) - 7.5)));
        int first = all.getFirst(), second = all.stream().filter(grave -> Math.abs(Math.IEEEremainder(grave - first, COFFINS)) > 1).findFirst().orElse(all.getLast());
        return List.of(first, second);
    }
    /** The sentence lies where it belongs. One chain lets go of him, or, when there is none left, his legs do. */
    private void deliver(int grave, Location from) {
        Location to = arena.at(angle(grave), COFFIN);
        show("deliver", to, center().subtract(to).toVector(), new Delivered(VfxMath.Frame.facing(VisualStage.v(to), VisualStage.v(center().subtract(to).toVector()), 0).local(VisualStage.v(from).add(new V(0, 2.9, 0)))));
        scene().later(SNAP - 12, () -> {
            if (!chains.isEmpty()) loosen(chains.getFirst());
            else open((int) (number("shame") * 20));
        });
    }
}
