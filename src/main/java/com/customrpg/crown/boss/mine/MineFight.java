package com.customrpg.crown.boss.mine;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.mine.MineVfx.*;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.mine.MineParts.*;

/**
 * The bell ringer counts to twelve on his own head, and every stroke is a wave with two silent lanes. Then comes the
 * thirteenth stroke on the great bell, and silence is only under an old bell that is cracked. He cracks them himself:
 * lead his hammer blow under one. The echo of the crack is also what brings him to his knees.
 */
public final class MineFight extends Fight {
    static final int BELLS = 3, TWELVE = 12;
    static final double HANGING = 6.6;
    private static final Vector NORTH = new Vector(0, 0, 1);
    private static final double SWING = 5.2, WIDE = 130, BLOW = 2.7, ROCK = 1.8, REFUGE = 2.4, NARROW = 1.6, TOUCH = 1.1;
    private static final int LOCK = 14, FLIGHT = 12, LEAD = 24, SMASH = 12, SLIP = 22;
    private static final String[] WORDS = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二", "十三"};

    private final Kit kit = new Kit(new Motion(this::now, IDLE));
    private int count;
    private double gap;
    private boolean counting, slipping;

    public MineFight(Setting setting) {
        super(setting);
        for (int i = 0; i < BELLS; i++) kit.bells.add(new Old(Math.PI / 3 + i * Math.PI * 2 / BELLS));
        attack("swing", this::swing);
        attack("hammer", this::hammer);
        attack("toll", this::toll);
        attack("rocks", this::rocks);
        attack("miners", this::miners);
        attack("thirteenth", this::thirteenth);
    }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        guard(number("suit"));
        kit.figure.start(2, 1.25);
        kit.arm.rest(SAGGING);
        carried("gear", anchor -> new Gear(anchor, kit, arena.floor()));
        fixture("bells", center(), NORTH, anchor -> new Bells(anchor, kit));
        show("arrival", new Arrival());
        scene().later(Arrival.HEAD, () -> { kit.head = true; kit.swing = 1; }).later(Arrival.STAND, () -> { kit.figure.kneel = 0; kit.figure.bow = 0; })
                .later(Arrival.PICK, () -> { kit.pick = true; kit.arm.rest(IDLE); kit.arm.play(to(3, RAISED), to(9, RAISED), snap(12, DOWN), to(20, DOWN)); });
        return Arrival.TICKS;
    }
    @Override protected int phase(int number) {
        stand();
        if (number == 2) {
            // Three knocks on the floor. Somebody below answers.
            kit.arm.play(to(6, RAISED), snap(10, DOWN), to(16, OVER), snap(20, DOWN), to(26, OVER), snap(30, DOWN), to(38, DOWN));
            show("knocks", ahead(1.6), forward(), new Knocks(arena.radius()));
            force("miners");
            return Knocks.TICKS;
        }
        kit.arm.play(to(10, LOW), to(16, LOW), snap(20, UP), to(30, UP));
        scene().later(20, () -> { kit.loose = true; for (Old bell : kit.bells) bell.hit = now(); });
        show("loose", center(), NORTH, new Loose());
        return Loose.TICKS;
    }
    @Override protected int fall() {
        var frame = VfxMath.Frame.facing(VisualStage.v(at()), facing(), 0);
        List<V> hanging = kit.bells.stream().map(bell -> frame.local(VisualStage.v(arena.at(bell.angle, HANGING)))).toList();
        show("silence", new Silence(hanging));
        show("answer", ahead(1.5), forward(), new Answer());
        return Silence.TICKS;
    }
    @Override protected void opened() {
        kit.figure.kneel = 1;
        kit.figure.bow = .3;
        kit.dizzy = true;
        kit.arm.rest(SAGGING);
    }
    @Override protected void closed() { stand(); }
    private void stand() {
        kit.figure.kneel = 0;
        kit.figure.bow = 0;
        kit.dizzy = false;
        kit.arm.rest(IDLE);
    }
    @Override protected double signHeight() { return 4; }
    @Override protected void tick() {
        // His shoulders push a bell aside when he walks under it.
        for (Old bell : kit.bells) bell.aside += ((place(bell).distance(at()) < 2 ? .62 : 0) - bell.aside) * .2;
        if (kit.loose && !counting) for (Old bell : kit.bells) bell.angle += number("drift") / 20 / HANGING;
    }
    @Override protected void hurt(Player by, double share) {
        kit.figure.jolt();
        kit.swing = Math.max(kit.swing, .35);
        if (slipping) slip();
    }

    // ---- ordinary work

    private Act swing(Attack attack, Player prey) {
        kit.arm.play(to(attack.windup - 5, swung(-125)), snap(attack.windup - 1, swung(-40)), to(attack.windup + 2, swung(75)), to(attack.windup + 12, swung(95)));
        Act act = strike(attack, cone(SWING, WIDE), player -> shove(player, at(), .6)).later(attack.windup + 8, () -> {});
        show(act, "swing", at(), forward(), new Swing(attack.windup, SWING, WIDE));
        return act;
    }
    /** A mark walks with somebody, stops, and the pickaxe comes down on it. Under a whole old bell it finds the bell first. */
    private Act hammer(Attack attack, Player prey) {
        int land = attack.windup + LOCK + FLIGHT;
        tell("hammer");
        kit.arm.play(to(attack.windup, RAISED), to(land - 4, RAISED), snap(land - 1, DOWN), to(land + 14, DOWN));
        Act act = act();
        var mark = new Anchor(VisualStage.v(prey.getLocation()));
        show(act, "mark", prey.getLocation(), NORTH, new Mark(mark, attack.windup, LOCK + FLIGHT, BLOW));
        kit.inviting = true;
        Location[] goal = {prey.getLocation()};
        act.every(1, 1, attack.windup - 1, i -> {
            if (fighters().contains(prey)) goal[0] = prey.getLocation();
            mark.move(VisualStage.v(combat.floor(arena.inside(goal[0], 1))));
            turn(goal[0], 12);
        });
        return act.later(attack.windup, () -> {
            Location spot = combat.floor(arena.inside(goal[0], 1));
            goal[0] = spot;
            mark.move(VisualStage.v(spot));
            face(spot);
            var circle = circle(spot, BLOW);
            warn(act, circle, LOCK + FLIGHT);
            show(act, "blow", spot, forward(), new Blow(LOCK + FLIGHT, BLOW));
            act.later(LOCK, () -> jump(act, spot, FLIGHT)).later(LOCK + FLIGHT, () -> {
                hit(circle, attack.k, player -> shove(player, spot, .7));
                whole().stream().filter(bell -> place(bell).distance(spot) < BLOW + TOUCH).min(Comparator.comparingDouble(bell -> place(bell).distance(spot))).ifPresent(this::crack);
            });
        }).later(land + 10, () -> {}).onEnd(done -> kit.inviting = false);
    }
    /** Rocks come down where somebody has just been. Keep walking. */
    private Act rocks(Attack attack, Player prey) {
        Act act = act();
        kit.arm.play(to(8, RAISED), snap(12, DOWN), to(30, DOWN));
        show(act, "stomp", ahead(1.8), forward(), new Stomp(SMASH));
        List<Player> people = some(many(1, 3));
        act.every(SMASH, 11, 5, i -> {
            for (Player player : people) {
                if (!fighters().contains(player)) continue;
                Location at = combat.floor(arena.inside(player.getLocation(), 1));
                Shape.Circle circle = circle(at, ROCK);
                show(act, "rock", at, NORTH, new Rock(attack.windup, ROCK));
                moving(act, attack.windup, 1, tick -> circle::covers, attack.k, player2 -> combat.slow(player2, .25, 20));
            }
        });
        return act;
    }
    private Act miners(Attack attack, Player prey) {
        Act act = act();
        kit.arm.play(to(attack.windup / 2, OVER), snap(attack.windup / 2 + 4, DOWN), to(attack.windup + 4, DOWN));
        int crew = many(1, 4);
        double turn = random.nextDouble(Math.PI * 2);
        for (int i = 0; i < crew; i++) {
            Location shaft = combat.floor(arena.at(turn + i * Math.PI * 2 / crew, arena.radius() - 3));
            show(act, "shaft", shaft, center().subtract(shaft).toVector(), new Shaft(attack.windup));
            act.later(attack.windup, () -> add("faceless_miner", shaft));
        }
        return act;
    }

    // ---- counting

    /** Four strokes on his own head. In the second phase every other one stops before it rings, and the last of those can be turned against him. */
    private Act toll(Attack attack, Player prey) {
        Act act = act();
        middle(act);
        tell("toll");
        int beat = (int) (number("beat") * 20), strokes = phase() == 2 ? 7 : 4, pause = phase() == 2 ? beat - 12 : beat;
        gap = Math.atan2(prey.getLocation().getX() - center().getX(), prey.getLocation().getZ() - center().getZ());
        for (int i = 0; i < strokes; i++) {
            int strike = attack.windup + i * pause;
            boolean rings = phase() != 2 || i % 2 == 0;
            act.later(Math.max(1, strike - 13), () -> kit.arm.play(to(8, COCKED), snap(rings ? 13 : 12, rings ? RING : ALMOST), to(rings ? 17 : 24, rings ? RING : ALMOST)));
            if (!rings) {
                act.later(strike, () -> { call("……", 16); sound(at(), "item.armor.equip_leather", .8, .6); });
                if (i == strokes - 2) act.later(strike, () -> slipping(true)).later(strike + SLIP, () -> slipping(false));
                continue;
            }
            act.later(Math.max(1, strike - LEAD), () -> {
                gap += (random.nextBoolean() ? 1 : -1) * random.nextDouble(.5, .95);
                Wave wave = new Wave(gap, arena.radius() + 1);
                Location middle = center();
                show(act, "wave", middle, NORTH, new Ringing(wave, LEAD));
                moving(act, LEAD, wave.ticks(), tick -> (x, z) -> wave.covers(x - middle.getX(), z - middle.getZ(), tick), attack.k, player -> shove(player, middle, .4));
            });
            act.later(Math.max(1, strike - LEAD) + LEAD, () -> {
                kit.swing = 1;
                call(WORDS[Math.min(count, TWELVE - 1)], 20);
                if (++count >= TWELVE) force("thirteenth");
            });
        }
        return act.onEnd(done -> slipping(false));
    }
    /** The last stroke he holds back: the pickaxe hangs beside his head, and a push is enough. */
    private void slipping(boolean now) { slipping = kit.slipping = now; }
    private void slip() {
        slipping(false);
        kit.swing = 1;
        show("slip", new Slip());
        open((int) (number("slip") * 20));
    }
    /** Under the great bell. It is where every wave begins. */
    private void middle(Act act) {
        Location middle = combat.floor(center());
        if (at().distance(middle) > .8) act.later(2, () -> jump(act, middle, SMASH));
        act.later(16, () -> face(fighters().isEmpty() ? middle : nearest(middle).getLocation()));
    }
    private Act thirteenth(Attack attack, Player prey) {
        Act act = act();
        middle(act);
        counting = true;
        count = 0;
        tell("thirteenth");
        List<Old> cracked = kit.bells.stream().filter(bell -> bell.cracked).toList();
        double room = cracked.isEmpty() ? NARROW : REFUGE;
        if (cracked.isEmpty()) {
            // Nobody has led him to a bell. One of them gives way by itself, but only a little.
            Old near = kit.bells.stream().min(Comparator.comparingDouble(bell -> place(bell).distance(prey.getLocation()))).orElseThrow();
            near.crack(now());
            cracked = List.of(near);
        }
        List<Old> shelters = cracked;
        List<Shape.Circle> safe = shelters.stream().map(bell -> circle(place(bell), room)).toList();
        List<V> local = safe.stream().map(place -> place.at().sub(VisualStage.v(center()))).map(at -> new V(at.x(), 0, at.z())).toList();
        kit.arm.play(to(24, LOW), to(attack.windup - 6, LOW), snap(attack.windup, UP), to(attack.windup + 14, UP));
        show(act, "thirteen", center(), NORTH, new Thirteen(attack.windup, arena.radius(), local, room));
        return flood(act, safe, attack.windup, attack.k, player -> shove(player, center(), .5), false).later(attack.windup, () -> {
            call(WORDS[TWELVE], 30);
            kit.swing = 1;
            for (Old bell : kit.bells) { bell.hit = now(); bell.cracked = false; }
        }).later(attack.windup + 12, () -> {}).onEnd(done -> counting = false);
    }

    // ---- the old bells

    private Location place(Old bell) { return combat.floor(arena.at(bell.angle, HANGING)); }
    private List<Old> whole() { return kit.bells.stream().filter(bell -> !bell.cracked).toList(); }
    private void crack(Old bell) {
        bell.crack(now());
        Location at = place(bell);
        V from = VisualStage.v(at).add(new V(0, Bells.HEIGHT, 0)), to = VisualStage.v(at()).add(new V(0, 3.4, 0));
        show("echo", at, NORTH, new Echo(from.sub(VisualStage.v(at)), to.sub(VisualStage.v(at))));
        open((int) (number("open") * 20));
    }
    @Override protected void lost(LivingEntity add) { tell("miner"); }
}
