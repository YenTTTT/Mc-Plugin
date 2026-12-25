package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Inside the rotten tree. Three knots of roots beat like hearts and can only be cut while they are open. Below them the
 * rings of the tree lie on the floor: whoever walks from year to year, through hedges of thorns that grow out of the
 * middle, finds that the last ring is black. Then somebody climbs out of it.
 */
public final class Roots extends Play {
    public static final List<String> STAGES = List.of("knots", "rings", "warden");
    /** Radius of every year, from today inwards, and where on it the next year is found. */
    static final double[] YEARS = {9.8, 8.4, 7, 5.6, 4.4};
    private static final double[] TURNS = {Math.PI + .6, .2, Math.PI - .9, -1.5, .6};
    private static final V HEART = new V(291.5, 55, -169.5);
    private static final double[][] WEBS = {{282, 55, -173}, {300, 55, -174}, {289, 55, -160.5}, {297.5, 55, -178.5}};
    private static final int BLACK = YEARS.length - 1, WARN = 26, GRIP = 30, REST = 110, HEDGE = 62, TEAR = 34;
    private static final double GRAB = 10, LANE = 9, FOUND = 1.7, THICK = .55, PACE = .1;
    private static final Theme ROOT = new Theme(0x8A9B3C, 0xE3D98A, "mangrove_roots");

    static final class Knot {
        final V at, out;
        /** How far behind it the wood begins from which it grows. */
        final double reach;
        private double phase;
        private int grabbed = -REST;
        boolean open;
        /** Age at which it opened or closed, and at which it burst. */
        int since = -100, burst = -1;
        Target body;
        Knot(V at, V out, double reach, double phase) { this.at = at; this.out = out; this.reach = reach; this.phase = phase; }
    }
    /** Thorns that grow out of the middle, with two gaps. */
    record Hedge(int born, double pace, double wide, double first, double second) {
        double radius(double age) { return YEARS[BLACK] + Math.max(0, age - RootsVfx.SPROUT) * pace; }
        boolean gap(double angle, double radius) { return off(angle, first) * radius < wide || off(angle, second) * radius < wide; }
        private static double off(double a, double b) { return Math.abs(Math.IEEEremainder(a - b, Math.PI * 2)); }
    }
    public Roots(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Knots(), new Rings(), new Warden()); }
    private Location spot(V at) { return at(at.x(), at.y(), at.z()); }
    private static V year(int number) { return HEART.add(VfxMath.polar(YEARS[number], TURNS[number], 0)); }

    private final class Knots extends Stage {
        private static final int[] BEATS = {120, 100, 84};
        private final List<Knot> knots = List.of(new Knot(new V(320.5, 59.3, -200.5), V.UP, 1.3, 0), new Knot(new V(334.3, 60, -194.5), new V(-1, 0, 0), 1.1, .67), new Knot(new V(306.5, 60.9, -196.5), new V(0, -1, 0), 4.2, .34));
        Knots() { super("knots"); }
        @Override protected void begin() {
            for (int i = 0; i < knots.size(); i++) {
                Knot knot = knots.get(i);
                knot.body = target(spot(knot.at.sub(new V(0, 1.2, 0))), 2.4, 2.4, 1.3).onHit(by -> bleed(knot)).onBreak(by -> burst(knot));
                knot.body.open(false);
                live("knot" + i, spot(knot.at), RootsVfx.knot(knot));
            }
            tally(0, knots.size());
            wave("watch", at(316.5, 58, -198.5), at(325.5, 58, -199.5));
        }
        private int gone() { return (int) knots.stream().filter(knot -> knot.burst >= 0).count(); }
        @Override protected void tick() {
            int beat = BEATS[Math.min(gone(), BEATS.length - 1)];
            for (Knot knot : knots) {
                if (knot.burst >= 0) continue;
                knot.phase = (knot.phase + 2.0 / beat) % 1;
                boolean open = knot.phase < .5;
                if (open != knot.open) turn(knot, open);
                else if ((age() - knot.since) % (open ? 14 : 24) == 0) sound(spot(knot.at), "entity.warden.heartbeat", open ? 1 : .5, open ? 1.2 : .8);
            }
        }
        private void turn(Knot knot, boolean open) {
            knot.open = open;
            knot.since = age();
            knot.body.open(open);
            sound(spot(knot.at), open ? "block.creaking_heart.break" : "block.wooden_trapdoor.close", open ? 1 : .8, .6);
            if (!open) grab(knot);
        }
        /** While they are shut, the roots reach for whoever is near. */
        private void grab(Knot knot) {
            if (age() - knot.grabbed < REST) return;
            V foot = new V(knot.at.x(), 58, knot.at.z());
            var near = people().stream().filter(player -> player.getLocation().distance(spot(foot)) < GRAB).limit(3).toList();
            if (!near.isEmpty()) knot.grabbed = age();
            for (Player player : near) {
                V way = new V(player.getLocation().getX() - foot.x(), 0, player.getLocation().getZ() - foot.z());
                if (way.length() < .5) way = new V(0, 0, 1);
                Location at = spot(foot);
                blow(new Shape.Lane(foot, way, LANE, 2), WARN, .5, ROOT, struck -> plugin.getMonsterCombat().root(struck, GRIP));
                flash("roots", at, new Vector(way.x(), 0, way.z()), new RootsVfx.Grab(WARN, LANE));
                sound(at, "block.roots.break", 1, .5);
            }
        }
        private void bleed(Knot knot) {
            sound(spot(knot.at), "block.honey_block.break", .8, 1.2);
            flash("sap", spot(knot.at.add(knot.out.mul(.7))), new RootsVfx.Sap(false));
        }
        private void burst(Knot knot) {
            knot.burst = age();
            Location at = spot(knot.at);
            sound(at, "entity.creaking.death", 1, .7);
            sound(at, "block.honey_block.break", 1, .5);
            flash("sap", at, new RootsVfx.Sap(true));
            int number = gone();
            say("burst_" + number);
            tally(number, knots.size());
            after(14, () -> wave("crawl_" + number, at(knot.at.x(), 58, knot.at.z())));
        }
        @Override protected void cleared() { if (gone() == knots.size()) next(); }
        @Override protected Location goal(Player who) {
            Location here = who.getLocation();
            return knots.stream().filter(knot -> knot.burst < 0).min(Comparator.comparing((Knot knot) -> !knot.open).thenComparing(knot -> here.distanceSquared(spot(knot.at)))).map(knot -> at(knot.at.x(), 58, knot.at.z())).orElse(null);
        }
    }

    private final class Rings extends Stage {
        private final List<Hedge> hedges = new ArrayList<>();
        private final Map<Hedge, Set<Player>> caught = new HashMap<>();
        private final int[] read = new int[YEARS.length];
        private int years;
        Rings() { super("rings"); Arrays.fill(read, -1); }
        @Override protected void begin() {
            live("years", spot(HEART), RootsVfx.years(read, 0, 3));
            live("core", spot(HEART), RootsVfx.years(read, 3, YEARS.length));
            live("sign", spot(HEART), (age, canvas) -> { if (years < YEARS.length) PlayVfx.arrow(canvas, 0, year(years).sub(HEART).add(new V(0, 1.1, 0)), 1.5, age); });
            tally(0, YEARS.length);
            after(50, this::grow);
        }
        /** One gap is always near somebody, the other one on the far side. */
        private void grow() {
            if (years == YEARS.length) return;
            var people = people();
            double toward = dice.nextDouble(Math.PI * 2);
            if (!people.isEmpty()) {
                Location here = people.get(dice.nextInt(people.size())).getLocation();
                toward = Math.atan2(here.getX() - HEART.x(), here.getZ() - HEART.z());
            }
            double first = toward + dice.nextDouble(-.8, .8);
            var hedge = new Hedge(age(), PACE + .006 * years, years < 2 ? 2.1 : 1.7, first, first + Math.PI + dice.nextDouble(-.6, .6));
            hedges.add(hedge);
            caught.put(hedge, new HashSet<>());
            flash("hedge", spot(HEART), new RootsVfx.Thorns(hedge));
            sound(spot(HEART), "block.sweet_berry_bush.break", 1, .5);
            after(HEDGE, this::grow);
        }
        @Override protected void tick() {
            hedges.removeIf(hedge -> hedge.radius(age() - hedge.born) > RootsVfx.RIM);
            for (Hedge hedge : hedges) if (age() - hedge.born > RootsVfx.SPROUT) for (Player player : people()) prick(hedge, player);
            if (years < BLACK && people().stream().anyMatch(player -> flat(player, year(years)) < FOUND)) count();
        }
        private static double flat(Player player, V at) { return Math.hypot(player.getLocation().getX() - at.x(), player.getLocation().getZ() - at.z()); }
        private void prick(Hedge hedge, Player player) {
            Location here = player.getLocation();
            double radius = hedge.radius(age() - hedge.born);
            if (Math.abs(flat(player, HEART) - radius) > THICK || here.getY() > HEART.y() + 1.6 || hedge.gap(Math.atan2(here.getX() - HEART.x(), here.getZ() - HEART.z()), radius) || !caught.get(hedge).add(player)) return;
            strike(player, HEART.x(), HEART.z(), .5);
            plugin.getMonsterCombat().shove(player, spot(HEART), .9, .3);
            hint(player, "caught");
            sound(here, "block.sweet_berry_bush.break", 1, .8);
        }
        private void count() {
            read[years++] = age();
            title("year_" + years, years == YEARS.length ? 0xB0A8A0 : 0xFFD97A);
            sound(spot(year(years - 1)), "block.amethyst_block.chime", 1, .6 + .15 * years);
            tally(years, YEARS.length);
            if (years == BLACK) box("black", spot(year(BLACK)), 1.6, 1.4);
            else if (years < BLACK) wave("webs_" + years, Arrays.stream(WEBS).map(at -> at(at[0], at[1], at[2])).toArray(Location[]::new));
        }
        @Override protected void touch(Player who, Box box) {
            unbox(box);
            count();
            sound(spot(HEART), "entity.warden.heartbeat", 1, .5);
            after(44, Roots.this::next);
        }
        @Override protected Location goal(Player who) { return years < YEARS.length ? spot(year(years)) : null; }
    }

    private final class Warden extends Stage {
        private boolean out;
        Warden() { super("warden"); }
        @Override protected void begin() {
            tally(0, 1);
            live("pool", spot(HEART), RootsVfx::pool);
            flash("tear", spot(HEART), new RootsVfx.Tear(TEAR));
            sound(spot(HEART), "block.wood.break", 1, .5);
            sound(spot(HEART), "entity.creaking.activate", 1, .5);
            after(TEAR, () -> {
                out = true;
                sound(spot(HEART), "entity.warden.emerge", .8, 1.3);
                wave("warden", at(292.5, 55, -164.2), at(286.5, 55, -168.5), at(297, 55, -173.5));
            });
        }
        @Override protected void cleared() {
            if (!out) return;
            tally(1, 1);
            flash("whole", spot(HEART), new RootsVfx.Whole());
            sound(spot(HEART), "block.beacon.deactivate", 1, .6);
            next();
        }
    }
}
