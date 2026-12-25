package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.Play;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;

import java.util.*;

/**
 * Breakfast with the halflings. The cook does not walk to the table, she throws, and people run into the golden rings with
 * a plate in their hands. A hen takes care of what misses. Then there is soup, in the helmet the guest has brought, and
 * when it is empty everybody sees how empty it has always been.
 */
public final class Breakfast extends Play {
    public static final List<String> STAGES = List.of("pancakes", "soup");
    private static final double FLOOR = 73, GREEN = 7;
    private static final V MIDDLE = new V(541.5, FLOOR, 181), STOVE = new V(531.8, FLOOR, 176), TABLE = new V(539, FLOOR, 181.5), MAYOR = new V(536.5, FLOOR, 181.5), NEST = new V(533.5, FLOOR, 178.5);
    /** Ticks the pan swings back before something leaves it. */
    static final int SWING = 8;

    /** One pancake on its way. */
    static final class Cake {
        final int number; final V spot; final int flight; final double high; final Player eater;
        int age;
        /** What the hen has left of it, once it lies on the ground. */
        double left = 1;
        Cake(int number, V spot, int flight, double high, Player eater) { this.number = number; this.spot = spot; this.flight = flight; this.high = high; this.eater = eater; }
        boolean flying() { return age < flight; }
    }
    /** What somebody carries before them. */
    static final class Plate {
        final Player owner;
        int cakes, last = -100;
        /** Blocks per tick, smoothed. */
        V pace = new V(0, 0, 0);
        private Location before;
        Plate(Player owner) { this.owner = owner; before = owner.getLocation(); }
        private void tick() {
            Location now = owner.getLocation();
            V moved = new V(now.getX() - before.getX(), 0, now.getZ() - before.getZ()).mul(.5);
            before = now;
            // Whoever is teleported does not take off.
            pace = pace.lerp(moved.length() > 1 ? new V(0, 0, 0) : moved, .5);
        }
    }
    /** The helmet with the soup in it. */
    static final class Pot {
        int opened = -1;
        /** Towards whoever took the lid off. */
        double turn;
    }

    private Hen hen;
    private String cook;
    /** Age of the scene when the pan swings. */
    private int swing = -100;

    public Breakfast(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Pancakes(), new Soup()); }
    private Location place(V at) { return at(at.x(), at.y(), at.z()); }
    private static double flat(V a, V b) { return Math.hypot(a.x() - b.x(), a.z() - b.z()); }
    private static V where(Player player) { Location at = player.getLocation(); return new V(at.getX(), FLOOR, at.getZ()); }

    @Override protected void open() {
        Location behind = at(STOVE.x() - 1.15, FLOOR, STOVE.z());
        behind.setYaw(-80);
        cook = guest("cook", text("cook"), behind);
        live("kitchen", place(STOVE), BreakfastVfx.stove(() -> swing));
        live("table", place(TABLE), BreakfastVfx.table());
        hen = new Hen();
    }
    /** The pan goes back. What is in it leaves SWING ticks later. */
    private void swing() {
        swing = age();
        sound(place(STOVE), "entity.player.attack.sweep", .6, .7);
    }

    /** She has waited for this the whole morning. */
    private final class Hen {
        private static final double STEP = .5;
        private static final int BITE = 6, BITES = 4;
        private final Chicken body = actor(Chicken.class, place(NEST), made -> { made.setAdult(); made.setEggLayTime(Integer.MAX_VALUE); });
        private int meals, pecks, steps, chewed;
        /** @return true once she is there */
        private boolean walk(V to, double near) {
            Location at = body.getLocation();
            double x = to.x() - at.getX(), z = to.z() - at.getZ(), far = Math.hypot(x, z);
            if (far <= near) return true;
            double step = Math.min(STEP, far - near + .01);
            Location next = at.clone().add(x / far * step, 0, z / far * step);
            next.setYaw((float) Math.toDegrees(Math.atan2(-x, z)));
            next.setPitch(0);
            body.teleport(next);
            return false;
        }
        /** @return true when nothing is left of it */
        private boolean eat(Cake cake) {
            if (!walk(cake.spot, .55 + .2 * meals)) { if (steps++ % 12 == 0) sound(body.getLocation(), "entity.chicken.ambient", .8, 1.4); return false; }
            chewed += 2;
            if (chewed % BITE != 0) return false;
            Location at = body.getLocation();
            at.setPitch(++pecks % 2 == 0 ? 0 : 60);
            body.teleport(at);
            sound(at, "entity.generic.eat", .5, 1.6);
            cake.left -= 1.0 / BITES;
            if (cake.left > .01) return false;
            at.setPitch(0);
            body.teleport(at);
            grow();
            return true;
        }
        private void grow() {
            meals++;
            var size = body.getAttribute(Attribute.SCALE);
            if (size != null) size.setBaseValue(Math.min(2.4, 1 + .28 * meals));
            sound(body.getLocation(), "entity.chicken.egg", 1, Math.max(.5, 1.2 - .12 * meals));
            say(meals < 3 ? "hen_" + meals : "hen_more");
        }
    }

    private final class Pancakes extends Stage {
        private static final double CATCH = 1.6, APART = 3.6;
        private static final int GAP = 26, SPARE = 26, LITTER = 4;
        private final List<Cake> flying = new ArrayList<>(), fallen = new ArrayList<>();
        private final Map<Player, Plate> plates = new HashMap<>();
        /** How many somebody has missed since the last one they caught. She takes pity. */
        private final Map<Player, Integer> missed = new HashMap<>();
        private int need, caught, thrown, wait = 90;
        private boolean full;
        Pancakes() { super("pancakes"); }
        @Override protected void begin() {
            need = more(5);
            tally(0, need);
        }
        @Override protected void tick() {
            for (Player player : people()) plates.computeIfAbsent(player, this::plate).tick();
            for (Cake cake : List.copyOf(flying)) { cake.age += 2; if (!cake.flying()) land(cake); }
            if (!fallen.isEmpty() && hen.eat(fallen.getFirst())) unlive("cake_" + fallen.removeFirst().number);
            if (full) return;
            wait -= 2;
            int most = Math.min(4, 1 + people().size() / 2 + (caught * 5 >= need * 2 ? 1 : 0));
            if (wait <= 0 && fallen.size() < LITTER && !people().isEmpty() && flying.size() < most && caught + flying.size() < need) toss();
        }
        private Plate plate(Player player) {
            Plate plate = new Plate(player);
            Location middle = place(MIDDLE);
            live("plate_" + player.getUniqueId(), middle, BreakfastVfx.plate(plate, MIDDLE, () -> people().contains(player), this::age));
            return plate;
        }
        private void toss() {
            var people = people();
            Player eater = people.get(thrown++ % people.size());
            double progress = caught / (double) need;
            boolean last = caught == need - 1;
            // Whoever still has to be somewhere else gets the time to be there first.
            Cake before = flying.stream().filter(cake -> cake.eater.equals(eater)).max(Comparator.comparingInt(cake -> cake.flight - cake.age)).orElse(null);
            V from = before == null ? where(eater) : before.spot;
            V spot = spot(from, (4 + 4.5 * progress) * Math.max(0, 1 - .4 * missed.getOrDefault(eater, 0)));
            int flight = (before == null ? 0 : before.flight - before.age) + SPARE + (int) (Math.min(12, flat(from, spot)) * (6.6 - 1.4 * progress));
            if (last) flight = Math.max(flight + 24, 86);
            Cake cake = new Cake(thrown, spot, flight - flight % 2, last ? 17 : 5.5 + 2.5 * progress, eater);
            flying.add(cake);
            wait = GAP + SWING;
            swing();
            if (last) voice(text("cook"), "high"); else if (thrown == 1) voice(text("cook"), "catch");
            cake.age = -SWING;
            after(SWING, () -> { sound(place(STOVE), "entity.slime.jump_small", 1, 1.3); live("cake_" + cake.number, place(spot), BreakfastVfx.cake(cake, STOVE)); });
        }
        /** A free place on the green, about so far from somewhere. */
        private V spot(V from, double far) {
            V best = MIDDLE;
            double least = Double.MAX_VALUE;
            for (int i = 0; i < 40; i++) {
                double turn = dice.nextDouble(Math.PI * 2), out = GREEN * Math.sqrt(dice.nextDouble());
                V spot = MIDDLE.add(new V(Math.sin(turn) * out, 0, Math.cos(turn) * out));
                double off = Math.abs(flat(spot, from) - far);
                if (flat(spot, MAYOR) < 2.4 || flat(spot, TABLE) < 2.3) off += 20;
                for (Cake cake : flying) if (flat(cake.spot, spot) < APART) off += 50;
                if (off < least) { least = off; best = spot; }
            }
            return best;
        }
        private void land(Cake cake) {
            flying.remove(cake);
            Location at = place(cake.spot);
            Player eater = people().stream().filter(player -> flat(where(player), cake.spot) <= CATCH && Math.abs(player.getLocation().getY() - FLOOR) < 2.5)
                    .min(Comparator.comparingDouble(player -> flat(where(player), cake.spot))).orElse(null);
            if (eater == null) { miss(cake, at); return; }
            unlive("cake_" + cake.number);
            missed.remove(eater);
            Plate plate = plates.get(eater);
            plate.cakes++;
            plate.last = age();
            caught++;
            sound(at, "entity.slime.squish_small", 1, 1.1);
            sound(at, "block.note_block.xylophone", 1, Math.pow(2, Math.min(12, caught * 2) / 12.0));
            flash("butter", eater.getLocation(), new BreakfastVfx.Butter());
            hint(eater, "caught", plate.cakes);
            tally(caught, need);
            if (caught == 1 || caught == (need + 1) / 2) voice(text("cook"), caught == 1 ? "first" : "half");
            if (caught < need) return;
            full = true;
            voice(text("cook"), "full");
            after(56, Breakfast.this::next);
        }
        private void miss(Cake cake, Location at) {
            missed.merge(cake.eater, 1, Integer::sum);
            fallen.add(cake);
            sound(at, "entity.slime.squish", 1, .7);
            sound(at, "entity.chicken.ambient", 1, 1.5);
            if (missed.get(cake.eater) == 2) voice(text("cook"), "missed");
        }
        @Override protected boolean meet(Player who, String npc) { return answer(who, npc); }
        @Override protected Location goal(Player who) {
            return flying.stream().min(Comparator.comparing((Cake cake) -> !cake.eater.equals(who)).thenComparingInt(cake -> cake.flight - cake.age)).map(cake -> place(cake.spot)).orElse(place(MIDDLE));
        }
        @Override protected boolean moving() { return true; }
    }
    /** They are busy. Whoever has not heard the mayor's first line yet still gets it from himself. */
    private boolean answer(Player who, String npc) {
        if (!npc.equals("cook") && !(npc.equals("mayor") && heroes().contains(who))) return false;
        crown.npcs().say(who, npc.equals("cook") ? cook : npc, List.of(text("busy_" + npc)), () -> {});
        return true;
    }

    private final class Soup extends Stage {
        private static final int LANDS = SWING + BreakfastVfx.SERVED;
        private final Pot pot = new Pot();
        private final V watch = TABLE.add(new V(1.6, 0, 1.6));
        Soup() { super("soup"); }
        @Override protected void begin() {
            tally(0, 1);
            voice(text("cook"), "soup");
            swing();
            // It outlives this stage, so it still hangs there when the mayor begins to understand.
            Breakfast.this.after(SWING, () -> Breakfast.this.live("helmet", place(TABLE), BreakfastVfx.helmet(pot, STOVE.sub(TABLE))));
            after(LANDS + 4, () -> box("lid", place(TABLE.add(new V(0, .5, 0))), 1.3, 1.6));
        }
        @Override protected void tick() { hen.walk(watch, .2); }
        @Override protected void touch(Player who, Box box) {
            unbox(box);
            pot.opened = age() - SWING;
            pot.turn = Math.atan2(where(who).x() - TABLE.x(), where(who).z() - TABLE.z());
            Location at = place(TABLE.add(new V(0, 1.4, 0)));
            sound(at, "block.iron_trapdoor.open", .8, 1.4);
            sound(at, "block.fire.extinguish", .3, 1.6);
            tally(1, 1);
            after(14, () -> say("smell"));
            for (int i = 0; i < 4; i++) after(BreakfastVfx.EAT + i * 14, () -> sound(at, "entity.generic.drink", .7, .9 + dice.nextDouble(.3)));
            after(BreakfastVfx.EAT + 30, () -> say("eaten"));
            after(BreakfastVfx.RISE, () -> sound(at, "block.amethyst_block.resonate", 1, .5));
            after(BreakfastVfx.RISE + 34, () -> say("hair"));
            after(BreakfastVfx.RISE + 86, () -> say("scratch"));
            after(BreakfastVfx.RISE + 140, () -> say("never"));
            after(BreakfastVfx.RISE + 196, Breakfast.this::next);
        }
        @Override protected boolean meet(Player who, String npc) { return answer(who, npc); }
        @Override protected Location goal(Player who) { return place(TABLE); }
    }
}
