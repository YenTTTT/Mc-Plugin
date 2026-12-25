package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The cellar of the old mill. Ten barrels, and some of them knock back: three knocks are a scout, two are a rat, and only
 * the silent ones hold what is hidden there, costumes of other peoples. Whoever listens meets them one by one. Then one of
 * them runs to warn his captain.
 */
public final class Knocking extends Play {
    public static final List<String> STAGES = List.of("barrels", "runner");
    /** What stands in the cellar: the lower barrel, or the upper one of a pile, and the direction in which its lid opens. */
    private static final int[][] BARRELS = {{468, 55, 248, 0, 1}, {469, 56, 248, 0, 1}, {480, 55, 248, -1, 1}, {480, 56, 255, -1, 0}, {452, 55, 262, 1, 0},
            {453, 56, 262, 0, -1}, {462, 55, 262, -1, 0}, {463, 56, 262, 0, 1}, {452, 56, 263, 1, 0}, {462, 56, 269, -1, 0}};
    /** From the stairs through both rooms to the door of the captain. */
    private static final double[][] WAY = {{458.5, 55, 271.5}, {458.5, 55, 265.5}, {466.5, 55, 265.5}, {474.5, 55, 265.5}, {474.5, 55, 257.5}, {474, 55, 251.5}, {466.5, 55, 251.5}, {459.5, 55, 251.5}};
    /** Corners at which he kicks a barrel at whoever follows. */
    private static final Set<Integer> KICKS = Set.of(2, 4, 6);
    private static final int GOODS = 3, SCOUTS = 4, KICK = 14, CLIMB = 24, AT_ONCE = 2;
    /** HASTY is what the one who runs has of his health: whoever catches up with him has only a moment. STIFF is what those have who sat in a barrel to the end. */
    private static final double EARS = 11, PACE = 1.3, HASTY = .4, STIFF = .6, ROLL = .8;
    private static final Theme WOOD = new Theme(0xC8873A, 0xFFE2B8, "barrel");

    enum Inside { GOODS, SCOUT, RAT }
    static final class Barrel {
        final V at, open;
        final Inside inside;
        /** Age at which it began to knock, and at which it was opened. */
        int knock = -1000, opened = -1;
        /** Which of the things in the silent ones it holds, 1 to 3. */
        int find;
        Barrel(V at, V open, Inside inside) { this.at = at; this.open = open; this.inside = inside; }
    }
    public Knocking(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Barrels(), new Runner()); }

    private final class Barrels extends Stage {
        private final List<Barrel> barrels = new ArrayList<>();
        /** Those who are still inside when everything has been found. */
        private final Deque<Barrel> hiding = new ArrayDeque<>();
        private int found;
        private boolean burst;
        Barrels() { super("barrels"); }
        @Override protected void begin() {
            List<Inside> insides = new ArrayList<>();
            for (int i = 0; i < BARRELS.length; i++) insides.add(i < GOODS ? Inside.GOODS : i < GOODS + SCOUTS ? Inside.SCOUT : Inside.RAT);
            Collections.shuffle(insides, new Random(dice.nextLong()));
            for (int i = 0; i < BARRELS.length; i++) {
                int[] at = BARRELS[i];
                barrels.add(new Barrel(new V(at[0] + .5, at[1], at[2] + .5), new V(at[3], 0, at[4]).unit(), insides.get(i)));
                box("barrel", i, place(barrels.get(i)), 1.12, 1.1);
            }
            Location middle = at(466, 55, 258);
            live("barrels", middle, KnockingVfx.barrels(barrels, new V(466, 55, 258)));
            tally(0, GOODS);
        }
        private Location place(Barrel barrel) { return at(barrel.at.x(), barrel.at.y(), barrel.at.z()); }
        /** Whatever sits in there hears people coming. */
        @Override protected void tick() {
            if (burst && age() % CLIMB == 0) {
                if (hiding.isEmpty() && foes().isEmpty()) { next(); return; }
                if (!hiding.isEmpty() && foes().size() < more(AT_ONCE)) open(hiding.poll());
            }
            for (int i = 0; i < barrels.size(); i++) {
                Barrel barrel = barrels.get(i);
                if (barrel.opened >= 0 || barrel.inside == Inside.GOODS || age() - barrel.knock < 64 + 14 * (i % 4)) continue;
                Location at = place(barrel);
                Player near = nearest(at);
                if (near == null || near.getLocation().distance(at) > EARS) continue;
                barrel.knock = age();
                boolean scout = barrel.inside == Inside.SCOUT;
                for (int k = 0; k < (scout ? 3 : 2); k++) after(1 + k * KnockingVfx.beat(barrel), () -> { if (barrel.opened < 0) sound(at, scout ? "block.wooden_door.close" : "block.barrel.close", .8, scout ? .7 : 1.6); });
            }
        }
        @Override protected void touch(Player who, Box box) {
            Barrel barrel = barrels.get(box.number());
            unbox(box);
            open(barrel);
        }
        private void open(Barrel barrel) {
            barrel.opened = age();
            Location before = at(barrel.at.x() + barrel.open.x() * 1.3, barrel.at.y(), barrel.at.z() + barrel.open.z() * 1.3);
            sound(before, "block.barrel.open", 1, 1);
            switch (barrel.inside) {
                case GOODS -> {
                    barrel.find = ++found;
                    say("goods_" + found);
                    tally(found, GOODS);
                    if (found == GOODS) after(30, this::burst);
                }
                case RAT -> { hint("rat"); climb("mill_rat", before); }
                case SCOUT -> { hint("scout"); climb("faceless_scout", before); }
            }
        }
        private void climb(String kind, Location before) {
            Mob foe = foe(kind, before);
            if (burst && foe != null) weaken(foe, STIFF);
        }
        /** Everybody who still sits in a barrel has heard enough. They climb out one after the other. */
        private void burst() {
            barrels.stream().filter(barrel -> barrel.opened < 0).forEach(hiding::add);
            unbox("barrel");
            burst = true;
            if (!hiding.isEmpty()) say("burst");
        }
        @Override protected Location goal(Player who) {
            if (!foes().isEmpty()) return null;
            Location here = who.getLocation();
            return barrels.stream().filter(barrel -> barrel.opened < 0).map(this::place).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null);
        }
    }

    private final class Runner extends Stage {
        private Way way;
        private boolean decided, called;
        Runner() { super("runner"); }
        @Override protected void begin() {
            tally(0, 1);
            var points = Arrays.stream(WAY).map(point -> at(point[0], point[1], point[2])).toList();
            Mob runner = foe("faceless_scout", points.getFirst());
            if (runner == null) { decide("alarm"); return; }
            lead(runner);
            weaken(runner, HASTY);
            runner.setGlowing(true);
            voice("無面斥候", "shout");
            sound(points.getFirst(), "entity.villager.no", 1, .6);
            way = new Way(runner, PACE, points).onPoint(this::corner);
        }
        @Override protected void tick() {
            if (way == null || decided || !way.tick()) return;
            sound(way.next(), "block.iron_door.close", 1, .7);
            vanish(way.walker());
            decide("alarm");
        }
        /** A barrel rolls back along the way he came. */
        private void corner(int corner) {
            if (!KICKS.contains(corner)) return;
            V from = new V(WAY[corner][0], WAY[corner][1], WAY[corner][2]), way = new V(WAY[corner - 1][0] - from.x(), 0, WAY[corner - 1][2] - from.z());
            Location at = at(from.x(), from.y(), from.z());
            sound(at, "entity.zombie.attack_wooden_door", .8, 1.2);
            flash("roll", at, new Vector(way.x(), 0, way.z()), new KnockingVfx.Roll(KICK, ROLL, way.length()));
            roll(new Shape.Lane(from, way, way.length(), 2.2), KICK, ROLL, .9, WOOD, player -> plugin.getMonsterCombat().shove(player, at, .7, .25));
        }
        /** Either way somebody comes to look, only more of them when they were warned. */
        private void decide(String how) {
            if (decided) return;
            decided = true;
            say(how);
            tally(1, 1);
            after(24, () -> { called = true; if (wave(how, at(462, 55, 251.5), at(465, 55, 251.5)).isEmpty()) next(); });
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (way != null && foe.equals(way.walker())) decide("caught"); }
        @Override protected void cleared() { if (called) next(); }
        @Override protected Location goal(Player who) { return !decided && way != null ? way.walker().getLocation() : null; }
        @Override protected boolean moving() { return !decided; }
    }
}
