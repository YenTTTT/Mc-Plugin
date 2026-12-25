package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.Play;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/**
 * The first lesson. Plain blows, then one skill of every sort, one for each scarecrow at the northern side of the ring; then
 * the trainer has bales rolled through it; and what is left of them gets up and thinks it is a captain.
 */
public final class Drill extends Play {
    public static final List<String> STAGES = List.of("plain", "skills", "dodge", "exam");
    private static final double[][] YARD = {{544.5, 435.5}, {544, 440.5}, {540.5, 435}, {541, 441.5}, {547.5, 438.5}};
    /** Straight ways through the ring with nothing solid in them: from x, z to x, z. The first two go west, the others north and south. */
    private static final double[][] LANES = {{551, 440.5, 535.5, 440.5}, {551, 434.6, 532, 434.6}, {543.9, 427, 543.9, 447}, {538.6, 445.5, 538.6, 427.5}};
    private static final double[][] SOLID = {{535.5, 432.5}, {541.5, 430.5}, {547.5, 432.5}, {546.5, 445.5}, {550.5, 437.5}, {536.5, 436.5}, {533.5, 439.5}, {534.5, 441.5}};
    private static final double FLOOR = 74, WIDE = 2.4, QUIET = 3, LOUD = 8.6, FALL = 5.8, LIGHT = .35;
    private static final Theme STRAW = new Theme(0xE0402A, 0xFFC890, "hay_block");
    private static final int VOLLEYS = 3, REPEATS = 2;

    /** One of the three signs, and the age at which its lesson was over, or -1. */
    static final class Sign {
        final Use use; final V at; final String name, key;
        int done = -1;
        Sign(Use use, V at, String name, String key) { this.use = use; this.at = at; this.name = name; this.key = key; }
    }
    public Drill(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Plain(), new Skills(), new Dodge(), new Exam()); }
    private void trainer(String key) { voice(text("trainer"), key); }
    private Location floor(double x, double z) { return at(x, FLOOR, z); }
    private Location yard(int number) { double[] spot = YARD[number % YARD.length]; return floor(spot[0], spot[1]); }

    private abstract class Lesson extends Stage {
        Lesson(String id) { super(id); }
        /** Loose straw jumps together, and then somebody stands there. */
        final void weave(Location at) {
            flash("weave", at, new DrillVfx.Weave());
            after(DrillVfx.Weave.READY, () -> foe("straw_dummy", at));
        }
    }

    private final class Plain extends Lesson {
        private boolean told, first;
        Plain() { super("plain"); }
        @Override protected void begin() {
            int count = more(plan.foes().getOrDefault("plain", List.of()).size());
            Location[] places = new Location[count];
            for (int i = 0; i < count; i++) { places[i] = yard(i); flash("weave", places[i], new DrillVfx.Weave()); }
            tally(0, count);
            after(DrillVfx.Weave.READY, () -> wave("plain", places));
        }
        @Override protected void hurt(Player who, LivingEntity foe, boolean skill) {
            if (!skill || told) return;
            told = true;
            trainer("hands");
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) {
            tally(Math.min(all(), done() + 1), all());
            if (!first) { first = true; trainer("first"); }
        }
        @Override protected void cleared() { tally(all(), all()); after(30, Drill.this::next); }
    }

    private final class Skills extends Lesson {
        /** Ticks without a skill after which he names a key, and after which he lets it pass. */
        private static final int NUDGE = 280, WAIVE = 700, AGAIN = 50;
        private static final double SIGNS = 77.75;
        private final List<Sign> signs = new ArrayList<>();
        private int quiet, risen;
        Skills() { super("skills"); }
        @Override protected void begin() {
            sign(Use.TALENT, 535.5, 432.9);
            sign(Use.RACE, 541.5, 430.9);
            sign(Use.ART, 547.5, 432.9);
            Location middle = at(541.5, FLOOR, 432);
            live("signs", middle, DrillVfx.signs(signs, new V(middle.getX(), middle.getY(), middle.getZ())));
            for (int i = 0; i < more(2); i++) weave(yard(i));
            tally(0, signs.size());
        }
        private void sign(Use use, double x, double z) {
            String name = use.name().toLowerCase(Locale.ROOT);
            signs.add(new Sign(use, new V(x, SIGNS, z), text("sign_" + name), text("key_" + name)));
        }
        private Sign missing() { return signs.stream().filter(sign -> sign.done < 0).findFirst().orElse(null); }
        @Override protected void tick() {
            Sign sign = missing();
            if (sign == null) return;
            quiet += 2;
            if (quiet == NUDGE) { trainer("nudge_" + sign.use.name().toLowerCase(Locale.ROOT)); return; }
            if (quiet >= WAIVE) learnt(sign, "waived_");
        }
        @Override protected void used(Player who, Use use) { signs.stream().filter(sign -> sign.use == use && sign.done < 0).findFirst().ifPresent(sign -> learnt(sign, "did_")); }
        private void learnt(Sign sign, String how) {
            sign.done = age();
            quiet = 0;
            int done = (int) signs.stream().filter(other -> other.done >= 0).count();
            tally(done, signs.size());
            Location at = at(sign.at.x(), sign.at.y(), sign.at.z());
            sound(at, "block.note_block.bell", 1, .8 + .2 * done);
            sound(at, "entity.item_frame.rotate_item", 1, 1);
            trainer(how + sign.use.name().toLowerCase(Locale.ROOT));
            if (done == signs.size()) after(56, () -> { scatter(); next(); });
        }
        /** They get up again, though not for ever. */
        @Override protected void slain(LivingEntity foe, List<Player> by) {
            if (missing() == null || risen >= more(2)) return;
            Location at = yard(++risen + 1);
            after(AGAIN, () -> { if (missing() != null) weave(at); });
        }
    }

    private final class Dodge extends Lesson {
        private final Set<Player> hit = new HashSet<>();
        private int volley = 1, repeats;
        Dodge() { super("dodge"); }
        @Override protected void begin() { tally(0, VOLLEYS); after(60, this::send); }
        private void send() {
            hit.clear();
            sound(floor(536.5, 436.5), "block.bell.use", 1, 1.2);
            if (repeats == 0) trainer("volley_" + volley);
            int crowd = people().size() - 1;
            int over = switch (volley) {
                case 1 -> lanes(near(LANES, 1 + crowd / 3), 40, .55);
                case 2 -> {
                    int across = lanes(near(Arrays.copyOfRange(LANES, 0, 2), 1 + crowd / 4), 40, .6), along = 18;
                    after(along, () -> lanes(near(Arrays.copyOfRange(LANES, 2, 4), 1 + crowd / 4), 40, .6));
                    yield across + along;
                }
                default -> rain(48);
            };
            after(over + 24, this::judge);
        }
        /** The lanes on which people stand right now. */
        private List<double[]> near(double[][] lanes, int count) {
            Set<double[]> chosen = new LinkedHashSet<>();
            for (Player player : people()) {
                if (chosen.size() >= count) break;
                Location at = player.getLocation();
                Arrays.stream(lanes).filter(lane -> !chosen.contains(lane)).min(Comparator.comparingDouble(lane -> lane[0] == lane[2] ? Math.abs(at.getX() - lane[0]) : Math.abs(at.getZ() - lane[1]))).ifPresent(chosen::add);
            }
            return List.copyOf(chosen);
        }
        /** @return ticks until the last bale has come to its end */
        private int lanes(List<double[]> lanes, int ticks, double speed) {
            int last = 0;
            for (double[] lane : lanes) {
                V from = new V(lane[0], FLOOR, lane[1]), way = new V(lane[2] - lane[0], 0, lane[3] - lane[1]);
                Location start = at(from.x(), from.y(), from.z());
                flash("bale", start, new Vector(way.x(), 0, way.z()), new DrillVfx.Bale(ticks, speed, way.length()));
                roll(new Shape.Lane(from, way, way.length(), WIDE), ticks, speed, LIGHT, STRAW, struck(start));
                last = Math.max(last, ticks + (int) (way.length() / speed));
            }
            return last;
        }
        /** Bales from everywhere. Only the middle stays quiet. */
        private int rain(int ticks) {
            Location middle = floor(541.5, 438.2);
            List<V> spots = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                V spot = VfxMath.polar(FALL + (i % 2 == 0 ? .7 : -.5), Math.PI * 2 * i / 12, 0);
                if (Arrays.stream(SOLID).allMatch(solid -> Math.hypot(middle.getX() + spot.x() - solid[0], middle.getZ() + spot.z() - solid[1]) > 1.7)) spots.add(spot);
            }
            flash("rain", middle, new DrillVfx.Rain(spots, ticks));
            blow(new Shape.Ring(new V(middle.getX(), FLOOR, middle.getZ()), QUIET, LOUD), ticks, LIGHT, STRAW, struck(middle));
            return ticks;
        }
        private Consumer<Player> struck(Location from) {
            return player -> {
                plugin.getMonsterCombat().shove(player, from, .5, .25);
                flash("struck", player.getLocation(), new DrillVfx.Struck());
                if (hit.add(player)) say(player, text("joke"));
            };
        }
        /** Once more for those who have not seen it coming, but nobody has to be good at it. */
        private void judge() {
            boolean most = hit.size() * 2 >= Math.max(1, people().size());
            if (most && repeats < REPEATS) { repeats++; trainer("again"); after(36, this::send); return; }
            trainer(hit.isEmpty() ? "clean" : most ? "enough" : "nearly");
            repeats = 0;
            tally(volley, VOLLEYS);
            if (volley++ == VOLLEYS) after(50, Drill.this::next); else after(50, this::send);
        }
        @Override protected Location goal(Player who) { return floor(541.5, 438.2); }
    }

    private final class Exam extends Lesson {
        private final Location at = floor(544.8, 437.8);
        private Mob captain;
        Exam() { super("exam"); }
        @Override protected void begin() {
            flash("rise", at, new Vector(-1, 0, .1), new DrillVfx.Rise());
            tally(0, 1);
            after(DrillVfx.Rise.READY, this::stand);
        }
        private void stand() {
            captain = foe("straw_captain", at);
            if (captain != null) live("hat", at, DrillVfx.worn(captain, at));
            trainer("captain");
            wave("exam", yard(3), yard(2), yard(4));
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) {
            if (!foe.equals(captain)) return;
            unlive("hat");
            tally(1, 1);
            Location here = foe.getLocation();
            sound(here, "block.grass.break", 1, .5);
            sound(here, "entity.player.levelup", .6, .8);
            Location head = at(536.5, FLOOR + DrillVfx.TRAINER, 436.5);
            flash("hat_flies", here, new DrillVfx.HatFlies(new V(head.getX() - here.getX(), head.getY() - here.getY(), head.getZ() - here.getZ())));
            Drill.this.after(DrillVfx.HatFlies.LANDS + 12, () -> trainer("hat"));
        }
        @Override protected void cleared() { after(DrillVfx.HatFlies.LANDS + 40, Drill.this::next); }
        @Override protected Location goal(Player who) { return captain == null ? at : null; }
    }
}
