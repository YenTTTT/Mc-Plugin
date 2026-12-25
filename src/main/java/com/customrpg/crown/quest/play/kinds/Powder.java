package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The mine of the sunken bell. Three kegs of powder go into a cart, the cart goes down the rails, and then the barricade
 * before the chasm goes away. All the while a bell tolls below, and it throws over everybody who does not duck.
 */
public final class Powder extends Play {
    public static final List<String> STAGES = List.of("kegs", "cart", "blast");
    /** The rails from the side cave to the barricade. */
    static final double[][] RAILS = {{-184.5, -360.5}, {-164.5, -360.5}, {-164.5, -352.5}, {-150, -352.5}};
    static final double END = 42.5, FLOOR = 67;
    static final V MIDDLE = new V(-168, FLOOR, -357), HEAP = new V(-147.2, FLOOR, -352.5);
    private static final double CAVE = 66, STEP = -186;
    private static final double[][] KEGS = {{-202.5, -359.5}, {-198.5, -352.5}, {-194.5, -367.5}};
    /** Where the wall gives way when the keg beside it is lifted. */
    private static final double[][][] WALLS = {{{-204.5, -357.5}, {-204.5, -361.5}}, {{-201.5, -353.5}, {-195.5, -351.5}}, {{-198.5, -369.5}, {-191.5, -366.5}}};
    /** How far the cart has come when somebody jumps out, and where. */
    private static final double[] AMBUSH = {5, 17, 30};
    private static final double[][][] CORNERS = {{{-171.5, -362.5}, {-171.5, -358.5}}, {{-166.5, -366.5}, {-163.5, -366.5}}, {{-155.5, -354.5}, {-155.5, -350.6}}};
    private static final double REACH = 2.6, PUSH = .078, HAND = .35, BESIDE = 3.2, GRIP = 2.5, SLIP = 3, DOWNHILL = END - 7, FAST = .5, TUMBLE = 5;
    static final int TOLL = 340, WARN = 60, ROLL = 20, LIGHT = 60, FUSE = 66;
    private static final double[] MATCH = {-153.6, -352.5};
    private static final double SAFE = -160;
    private static final Theme FIRE = new Theme(0xF08A2C, 0xFFE2A0, "magma_block");

    static final class Keg {
        final V home;
        /** Where it lies, and where it began to roll. */
        V at, from;
        int rolled = -1000;
        boolean lifted, loaded;
        Player by;
        Keg(V home) { this.home = at = from = home; }
    }
    static final class Cart {
        int kegs;
        /** Blocks along the rails, blocks per tick, and whether somebody holds on to it. */
        double way, speed;
        boolean held, manned, gone;
        int crashed = -1000;
    }
    /** What the bell did last, in the age of the scene. */
    static final class Bell { int warned = -1000, struck = -1000; }

    private final Cart cart = new Cart();
    private final Bell bell = new Bell();
    private int clock = 110, tolls;
    private boolean hushed;
    private Shift shift;

    public Powder(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Kegs(), new Push(), new Blast()); }
    @Override protected void open() {
        live("lamps", spot(PowderVfx.LAMPS), PowderVfx.lamps(bell));
        live("heap", spot(HEAP), (age, canvas) -> { if (!cart.gone) PowderVfx.heap(canvas, age, age - cart.crashed); });
        live("cart", spot(MIDDLE), (age, canvas) -> { if (!cart.gone) PowderVfx.cart(canvas, cart, age); });
        every(2, this::ring);
    }
    private Location spot(V at) { return at(at.x(), at.y(), at.z()); }
    private Location floor(double[] at) { return at(at[0], at[0] < STEP ? CAVE : FLOOR, at[1]); }
    private Location[] floors(double[][] places) { return Arrays.stream(places).map(this::floor).toArray(Location[]::new); }
    /** The wall behind these places flies into the room. */
    private void breach(double[][] places, V into) {
        for (double[] at : places) {
            Location here = floor(at);
            sound(here, "block.deepslate.break", 1, .5);
            sound(here, "entity.zombie.attack_wooden_door", .7, .6);
            flash("breach", here, new Vector(into.x() - at[0], 0, into.z() - at[1]), new PowderVfx.Breach());
        }
    }
    /** A place on the rails, so many blocks from their beginning. */
    static V rail(double way) {
        for (int i = 1; i < RAILS.length; i++) {
            double long_ = Math.abs(RAILS[i][0] - RAILS[i - 1][0]) + Math.abs(RAILS[i][1] - RAILS[i - 1][1]);
            if (way <= long_ || i == RAILS.length - 1) return new V(RAILS[i - 1][0], FLOOR, RAILS[i - 1][1]).lerp(new V(RAILS[i][0], FLOOR, RAILS[i][1]), way / long_);
            way -= long_;
        }
        throw new IllegalStateException();
    }
    static V heading(double way) { return rail(way + .8).sub(rail(way - .8)).unit(); }

    // ---- the bell

    private void ring() {
        if (hushed) return;
        clock += 2;
        int left = TOLL - clock;
        if (left == WARN) warn();
        if (left <= WARN && left > 0) meter("toll", left / (double) WARN, BossBar.Color.YELLOW);
        if (left > 0) return;
        clock = -dice.nextInt(40);
        unmeter();
        strike();
    }
    private void warn() {
        bell.warned = age();
        if (tolls == 0) say("stir");
        hint("duck");
        for (Location at : crowds()) { sound(at, "block.deepslate_tiles.break", .8, .5); sound(at, "block.lantern.hit", .7, .6); flash("dust", at, new PowderVfx.Dust()); }
    }
    /** The first one is only a warning. */
    private void strike() {
        bell.struck = age();
        for (Location at : crowds()) { sound(at, "block.bell.use", 1, .5); sound(at, "block.bell.resonate", 1, .5); flash("toll", at, new PowderVfx.Toll()); }
        List<Player> fallen = people().stream().filter(player -> !player.isSneaking()).toList();
        for (Player player : fallen) {
            Location at = player.getLocation();
            // Always away from the chasm.
            if (tolls > 0) strike(player, at.getX() + 2, at.getZ(), .6);
            plugin.getMonsterCombat().shove(player, at.clone().add(2, 0, 0), .35, .42);
            plugin.getMonsterCombat().slow(player, .4, 30);
        }
        for (LivingEntity foe : foes()) foe.setVelocity(new Vector(0, .45, 0));
        if (tolls++ == 0) say("first"); else if (!fallen.isEmpty()) hint("fallen"); else hint("ducked");
        shift.rung(fallen);
    }
    /** Where people are; those who stand together count as one. */
    private List<Location> crowds() {
        List<Location> crowds = new ArrayList<>();
        for (Player player : people()) if (crowds.size() < 4 && crowds.stream().noneMatch(at -> at.distance(player.getLocation()) < 8)) crowds.add(player.getLocation());
        return crowds;
    }
    private abstract class Shift extends Stage {
        Shift(String id) { super(id); }
        @Override protected void begin() { shift = this; hushed = false; }
        /** The bell has struck. */
        abstract void rung(List<Player> fallen);
    }

    // ---- three kegs

    private final class Kegs extends Shift {
        private final List<Keg> kegs = new ArrayList<>();
        private int lifted;
        Kegs() { super("kegs"); }
        @Override protected void begin() {
            super.begin();
            for (double[] at : KEGS) { kegs.add(new Keg(new V(at[0], CAVE, at[1]))); lay(kegs.getLast()); }
            V middle = new V(-196, CAVE, -360);
            live("kegs", spot(middle), (age, canvas) -> PowderVfx.kegs(canvas, kegs, middle, age, kegs.stream().anyMatch(keg -> keg.by != null) ? rail(0).sub(middle) : null));
            tally(0, kegs.size());
        }
        private void lay(Keg keg) { box("keg", kegs.indexOf(keg), spot(keg.at), 1.1, 1.2); }
        @Override protected void touch(Player who, Box box) {
            Keg keg = kegs.get(box.number());
            if (!load(who, "barrel", .8)) { hint(who, "hands"); return; }
            unbox(box);
            keg.by = who;
            sound(box.at(), "block.barrel.close", 1, .7);
            if (keg.lifted) return;
            keg.lifted = true;
            int number = box.number();
            say("lift_" + ++lifted);
            String wave = "keg_" + lifted;
            breach(WALLS[number], new V(-198, CAVE, -360.5));
            after(8, () -> wave(wave, floors(WALLS[number])));
        }
        @Override protected void tick() {
            for (Keg keg : kegs) {
                if (keg.by == null) continue;
                if (age() % 20 == 0) plugin.getMonsterCombat().slow(keg.by, .25, 24);
                Location at = keg.by.getLocation();
                V to = rail(0);
                if (Math.hypot(at.getX() - to.x(), at.getZ() - to.z()) > REACH) continue;
                unload(keg.by);
                keg.by = null;
                keg.loaded = true;
                sound(at, "block.barrel.open", 1, .6);
                sound(at, "block.chain.place", 1, .7);
                say("load_" + ++cart.kegs);
                tally(cart.kegs, kegs.size());
                if (cart.kegs == kegs.size()) after(30, Powder.this::next);
            }
        }
        @Override void rung(List<Player> fallen) { for (Player player : fallen) if (unload(player)) drop(player); }
        @Override protected void lost(Player who) { drop(who); }
        /** It rolls back towards where it came from, but not all of the way. */
        private void drop(Player who) {
            for (Keg keg : kegs) if (who.equals(keg.by)) {
                keg.by = null;
                Location at = who.getLocation();
                V from = new V(at.getX(), at.getX() < STEP ? CAVE : FLOOR, at.getZ()), home = keg.home.sub(from);
                double far = Math.hypot(home.x(), home.z());
                V to = Math.abs(at.getY() - from.y()) > 3 || far > 30 ? keg.home : from.lerp(keg.home, far < .1 ? 1 : Math.min(1, TUMBLE / far));
                keg.from = from;
                keg.at = new V(to.x(), to.x() < STEP ? CAVE : FLOOR, to.z());
                keg.rolled = age();
                sound(at, "block.barrel.close", 1, .5);
                sound(at, "entity.goat.step", 1, .5);
                say("dropped");
                after(ROLL, () -> { if (keg.by == null && !keg.loaded) lay(keg); });
            }
        }
        @Override protected Location goal(Player who) {
            if (carries(who)) return spot(rail(0));
            Location here = who.getLocation();
            return kegs.stream().filter(keg -> keg.by == null && !keg.loaded).map(keg -> spot(keg.at)).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null);
        }
    }

    // ---- one cart

    private final class Push extends Shift {
        private static final int PARTS = 8;
        private int met;
        private double slip;
        private boolean runs, clung;
        Push() { super("cart"); }
        @Override protected void begin() {
            super.begin();
            cart.kegs = KEGS.length;
            cart.way = 0;
            people().forEach(Powder.this::unload);
            tally(0, PARTS);
        }
        @Override protected void tick() {
            if (cart.way >= END) return;
            V at = rail(cart.way), ahead = heading(cart.way);
            Location here = spot(at);
            var hands = people().stream().filter(player -> beside(player.getLocation(), at, ahead)).toList();
            cart.manned = !hands.isEmpty();
            cart.held = !runs && foes().stream().anyMatch(foe -> foe.getLocation().distance(here) < GRIP);
            if (cart.held && !clung) hint("held");
            clung = cart.held;
            if (runs) cart.speed = Math.min(FAST, cart.speed + .03);
            else if (slip > 0) { cart.speed = -.26; slip -= .52; }
            else cart.speed += ((cart.held || hands.isEmpty() ? 0 : PUSH * (1 + HAND * (Math.min(4, hands.size()) - 1))) - cart.speed) * .25;
            double before = cart.way;
            cart.way = Math.clamp(cart.way + cart.speed * 2, 0, END);
            rattle(here, before);
            while (met < AMBUSH.length && cart.way >= AMBUSH[met]) ambush(met++);
            if (!runs && cart.way >= DOWNHILL) { runs = true; say("runs"); sound(here, "entity.minecart.riding", .8, 1.2); }
            tally((int) (cart.way / END * PARTS), PARTS);
            if (cart.way >= END) crash(here);
        }
        private boolean beside(Location who, V at, V ahead) {
            V to = new V(who.getX() - at.x(), 0, who.getZ() - at.z());
            return to.length() < BESIDE && Math.abs(who.getY() - at.y()) < 2 && to.dot(ahead) < 1.3;
        }
        private void rattle(Location here, double before) {
            // The gaps between the rails.
            if ((int) (before / 1.5) != (int) (cart.way / 1.5)) sound(here, "block.chain.step", .8, .7 + Math.min(.6, Math.abs(cart.speed)));
            if (cart.held && age() % 16 == 0) sound(here, "block.grindstone.use", .5, .6);
        }
        private void ambush(int number) {
            String wave = "road_" + (number + 1);
            say(wave);
            // Out of the ceiling, out of the hall, out of the wall.
            if (number == 0) for (double[] at : CORNERS[number]) flash("dust", floor(at), new PowderVfx.Dust());
            if (number == 2) breach(CORNERS[number], rail(cart.way + 5));
            after(8, () -> wave(wave, floors(CORNERS[number])));
        }
        /** Whoever ducks behind it holds it. */
        @Override void rung(List<Player> fallen) {
            if (runs) return;
            V at = rail(cart.way), ahead = heading(cart.way);
            boolean braced = people().stream().anyMatch(player -> !fallen.contains(player) && beside(player.getLocation(), at, ahead));
            if (braced || cart.way < 1) return;
            slip = SLIP;
            say("slips");
            sound(spot(at), "block.grindstone.use", 1, .5);
        }
        private void crash(Location at) {
            cart.crashed = Powder.this.age();
            cart.speed = 0;
            cart.held = false;
            sound(at, "block.anvil.land", .7, .6);
            sound(at, "entity.zombie.attack_wooden_door", 1, .5);
            flash("crash", spot(HEAP), new PowderVfx.Crash());
            hushed = true;
            unmeter();
            after(34, () -> say("nothing"));
            after(84, () -> { hushed = false; Powder.this.next(); });
        }
        @Override protected Location goal(Player who) { return spot(rail(cart.way)); }
        @Override protected boolean moving() { return true; }
    }

    // ---- and away

    private final class Blast extends Shift {
        private final Hold match = new Hold(at(MATCH[0], FLOOR, MATCH[1]), 1.7, LIGHT);
        private int lit = -1000;
        private boolean out;
        private Mob foreman;
        Blast() { super("blast"); }
        @Override protected void begin() {
            super.begin();
            cart.kegs = KEGS.length;
            cart.way = END;
            cart.speed = 0;
            tally(0, 2);
            V from = new V(MATCH[0], FLOOR, MATCH[1]);
            live("fuse", match.at(), (age, canvas) -> {
                if (cart.gone) { if (foreman != null && foreman.isValid()) PowderVfx.singed(canvas, new V(foreman.getX(), foreman.getY(), foreman.getZ()).sub(from), age - lit - FUSE); return; }
                match.draw(canvas, 0, V.ZERO, age);
                PowderVfx.fuse(canvas, 16, rail(END).sub(from), age - lit);
            });
        }
        @Override protected void tick() {
            if (lit >= 0 || !match.tick(people())) { if (lit < 0 && !match.busy().isEmpty() && age() % 14 == 0) sound(match.at(), "item.flintandsteel.use", .7, 1); return; }
            lit = age();
            hushed = true;
            unmeter();
            say("lit");
            hint("run");
            sound(match.at(), "entity.tnt.primed", 1, .8);
            // It goes along the tunnel, so that is where nobody should be.
            blow(new Shape.Lane(new V(-137, FLOOR, MATCH[1]), new V(-1, 0, 0), -137 - SAFE, 5.4), FUSE, 2, FIRE, player -> plugin.getMonsterCombat().shove(player, player.getLocation().add(3, 0, 0), 1.1, .5));
            after(FUSE, this::boom);
        }
        private void boom() {
            cart.gone = true;
            flash("blast", spot(rail(END)), new PowderVfx.Boom());
            flash("rubble", spot(HEAP), new PowderVfx.Rubble());
            tally(1, 2);
            after(56, () -> {
                foreman = foe("faceless_foreman", at(-148.5, FLOOR, -352.5));
                if (foreman != null) voice("無面工頭", "foreman");
                wave("crew", at(-146.5, FLOOR, -354.2), at(-146.5, FLOOR, -350.8));
                out = true;
                hushed = false;
                clock = 0;
            });
        }
        @Override void rung(List<Player> fallen) {}
        @Override protected void cleared() { if (out && !closed()) { tally(2, 2); next(); } }
        @Override protected Location goal(Player who) { return cart.gone ? null : lit < 0 ? match.at() : at(SAFE - 2, FLOOR, MATCH[1]); }
    }
}
