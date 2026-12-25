package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;

/**
 * The floating bridge between two armies. A catapult throws three burning stones at a time while one runs across from roof
 * to roof. Its crew wears the red of the south and turns it against the south; whoever takes it from them pushes it round,
 * winds it, and lets go when the golden ring on the bridge lies around the next wall of shields.
 */
public final class Catapult extends Play {
    public static final List<String> STAGES = List.of("run", "crew", "fire");
    /** The middle of the machine, and the middle of the bridge with its planks. */
    private static final double[] SPOT = {-321.3, 69, 82.8}, BRIDGE = {-324.5, 64, 60};
    static final double DECK = 64, SHORE = 79;
    /** The lamp posts, and on which side of the bridge the boards lean there. */
    static final double[][] ROOFS = {{54.5, -1}, {62.5, 1}, {70.5, -1}};
    private static final double STONE = 2.4, SHOT = 3.8, UNDER = 1.7;
    private static final int CYCLE = 170, FLIGHT = 40, APART = 12, NOTCHES = 6, SHOT_FLIGHT = 28, PUSH = 60, GROUPS = 3;
    private static final double LEAD = 1.4;
    private static final double[] COLUMNS = {-326, -324.5, -323};
    /** From the north bank to the south bank, z and height of the floor. */
    private static final double[][] MARCH = {{48, 64}, {56, 64}, {64, 64}, {72, 64}, {79.5, 69}};
    private static final Theme FIRE = new Theme(0xE8622C, 0xFFD27A, "magma_block"), SHIELD = new Theme(0x8C8378, 0xFFE2B8, "iron_block");

    /** How the machine stands right now. Angles as in the picture: 0 throws south, half a turn throws north. */
    static final class Machine {
        double turn = Math.PI;
        /** 0 the arm stands up, 1 it is winched down. */
        double down;
        /** Ages of the scene: the last throw, and the end. */
        int loosed = -1000, broken = -1;
        boolean lit;
    }
    /** Somebody in the wall of shields. */
    static final class Marcher {
        final Mob foe;
        final String kind;
        final Way way;
        Marcher(Mob foe, String kind, Way way) { this.foe = foe; this.kind = kind; this.way = way; }
        V at() { Location at = foe.getLocation(); return new V(at.getX(), at.getY(), at.getZ()); }
    }
    private final Machine machine = new Machine();
    public Catapult(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Run(), new Crew(), new Fire()); }
    @Override protected void open() { live("machine", spot(), CatapultVfx.machine(machine)); }
    private Location spot() { return at(SPOT[0], SPOT[1], SPOT[2]); }
    private Location deck(double x, double z) { return at(x, DECK, z); }
    private static V v(Location at) { return new V(at.getX(), at.getY(), at.getZ()); }

    /** The arm snaps up and a burning stone is on its way. */
    private void loose() {
        machine.down = 0;
        machine.lit = false;
        machine.loosed = age();
        sound(spot(), "entity.breeze.shoot", 1, .5);
        sound(spot(), "block.wood.break", 1, .5);
    }
    private void stone(Location to, int ticks, double height, CatapultVfx.Ground ground) {
        V from = v(spot()).add(new V(0, 4.2, Math.cos(machine.turn) * .6)), goal = v(to), middle = from.lerp(goal, .5);
        flash("stone", at(middle.x(), middle.y(), middle.z()), new CatapultVfx.Stone(from.sub(middle), goal.sub(middle), height, ticks, ground));
    }

    private final class Run extends Stage {
        private boolean archers, wet;
        Run() { super("run"); }
        @Override protected void begin() {
            machine.turn = Math.PI;
            Location bridge = at(BRIDGE[0], BRIDGE[1], BRIDGE[2]);
            live("roofs", bridge, CatapultVfx.roofs(v(bridge)));
            wave("bridge", deck(-325.5, 59), deck(-323.5, 67));
            tally(0, ROOFS.length + 1);
        }
        @Override protected void tick() {
            // Winched down while one can hear it, and then all three at once.
            int beat = age() % CYCLE;
            if (beat >= 24 && beat <= 120) machine.down = Math.min(1, (beat - 24) / 80.0);
            if (beat > 24 && beat < 104 && beat % 12 == 0) sound(spot(), "block.wooden_trapdoor.close", 1.6, .5 + beat * .004);
            if (beat == 104) machine.lit = true;
            if (beat == 140) volley();
            double far = people().stream().mapToDouble(player -> player.getLocation().getZ()).max().orElse(0);
            if (!archers && far > 51) { archers = true; wave("archers", at(-329.5, 69, 85), at(-317.5, 69, 86)); }
            int passed = (int) Arrays.stream(ROOFS).filter(roof -> far > roof[0]).count();
            if (passed > done()) { tally(passed, all()); sound(deck(BRIDGE[0], ROOFS[passed - 1][0]), "block.note_block.chime", .8, .8 + passed * .2); }
            if (!wet && people().stream().anyMatch(Entity::isInWater)) { wet = true; voice(text("ferryman"), "wet"); }
            if (people().stream().anyMatch(this::across)) { tally(all(), all()); next(); }
        }
        private boolean across(Player player) { return player.getLocation().getZ() > SHORE && player.getLocation().getY() > 67; }
        private void volley() {
            loose();
            var exposed = new ArrayList<>(people().stream().filter(player -> player.getLocation().getZ() < 76).toList());
            if (exposed.isEmpty()) return;
            Collections.shuffle(exposed, new Random(dice.nextLong()));
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < 3 + exposed.size() / 4; i++) order.add(i);
            Collections.shuffle(order, new Random(dice.nextLong()));
            for (int i = 0; i < order.size(); i++) {
                // One where somebody stands, the others along the way they still have to go. In a crowd everybody gets their own.
                boolean few = exposed.size() < 4;
                throwAt(exposed.get(few ? 0 : i % exposed.size()).getLocation().add(0, 0, few ? i * (STONE * 2 + .4) : 0), FLIGHT + APART * order.get(i));
            }
        }
        private void throwAt(Location aim, int ticks) {
            double z = Math.min(aim.getZ(), 75);
            boolean bridge = z > 47.5;
            double x = bridge ? Math.clamp(aim.getX(), -326, -323) : aim.getX();
            for (double[] roof : ROOFS) if (bridge && Math.abs(z - roof[0]) < STONE + UNDER) {
                // The boards hold. Whoever stands beside them has to look out for themselves.
                if (sheltered(aim, roof)) { stone(at(BRIDGE[0] + roof[1] * 1.6, DECK + 2.5, roof[0]), ticks, 17, CatapultVfx.Ground.ROOF); hint("roof"); return; }
                z = roof[0] + Math.copySign(STONE + UNDER, z - roof[0]);
            }
            Location to = bridge ? deck(x, z) : plugin.getMonsterCombat().floor(at(x, aim.getY(), z));
            stone(to, ticks, 20, bridge ? CatapultVfx.Ground.PLANKS : CatapultVfx.Ground.EARTH);
            blow(new Shape.Circle(v(to), STONE), ticks, 1.4, FIRE, player -> plugin.getMonsterCombat().shove(player, to, .5, .35));
        }
        private boolean sheltered(Location at, double[] roof) { return Math.abs(at.getZ() - roof[0]) <= UNDER && (at.getX() - BRIDGE[0]) * roof[1] > -.3; }
        @Override protected Location goal(Player who) {
            double z = who.getLocation().getZ();
            for (double[] roof : ROOFS) if (z < roof[0] - .8) return deck(BRIDGE[0] + roof[1] * 1.5, roof[0]);
            return at(-324.5, 69, 81);
        }
    }

    /** They turn it round, against the colour they wear themselves. */
    private final class Crew extends Stage {
        private static final int THROW = 200;
        Crew() { super("crew"); }
        @Override protected void begin() {
            machine.down = 0;
            tally(0, 1);
            sound(spot(), "block.grindstone.use", 1, .5);
            wave("crew", at(-325, 69, 83.5), at(-317.5, 69, 83.5), at(-321.5, 69, 87));
        }
        @Override protected void tick() {
            machine.turn = Math.max(0, Math.PI * (1 - age() / 70.0));
            int beat = age() % THROW;
            if (beat > 90) machine.down = Math.min(1, (beat - 90) / 90.0);
            if (beat == 184) machine.lit = true;
            if (beat != 0 || foes().isEmpty()) return;
            loose();
            stone(at(-331 + dice.nextDouble(-2, 6), 69, 104), FLIGHT, 14, CatapultVfx.Ground.EARTH);
            after(FLIGHT + 14, () -> voice(text("general"), "tents"));
        }
        @Override protected void cleared() { tally(1, 1); after(20, Catapult.this::next); }
    }

    private final class Fire extends Stage {
        private final Hold push = new Hold(at(SPOT[0], SPOT[1], SPOT[2]), 4.2, PUSH);
        private final List<Marcher> wall = new ArrayList<>();
        private int notches, notched, group, flying = -1000;
        /** Where the ring stays while a stone is in the air. */
        private double locked;
        private boolean caught, done;
        Fire() { super("fire"); }
        @Override protected void begin() {
            machine.turn = 0;
            machine.down = 0;
            machine.lit = false;
            tally(0, GROUPS);
            Location bridge = at(BRIDGE[0], BRIDGE[1], BRIDGE[2]);
            live("push", spot(), (age, canvas) -> { if (!push.over()) push.draw(canvas, 0, V.ZERO, age); });
            live("controls", spot(), (age, canvas) -> { if (push.over() && !done) CatapultVfx.controls(canvas, notches / (double) NOTCHES, age); });
            live("ring", bridge, (age, canvas) -> { if (push.over() && !done) CatapultVfx.ring(canvas, new V(0, 0, aim() - BRIDGE[2]), SHOT, notches == NOTCHES || flying(), caught, age); });
            live("shields", bridge, (age, canvas) -> CatapultVfx.shields(canvas, wall, v(bridge), age));
        }
        private boolean flying() { return age() - flying < SHOT_FLIGHT; }
        /** The ring wanders up and down the bridge. */
        private double aim() { return flying() ? locked : 60.5 + 10.5 * Math.sin(age() * Math.PI * 2 / 150); }
        @Override protected void tick() {
            if (!push.over()) {
                boolean round = push.tick(people());
                machine.turn = Math.PI * push.part();
                if (!push.busy().isEmpty() && age() % 10 == 0) sound(spot(), "block.grindstone.use", .8, .5);
                if (round) ready();
                return;
            }
            // Winched slowly, one notch after the other.
            machine.down += Math.clamp(notches / (double) NOTCHES - machine.down, -.1, .1);
            march();
            // They walk on while the stone flies, so the ring lights up a little early.
            boolean now = !flying() && wall.stream().anyMatch(marcher -> Math.abs(marcher.at().z() + LEAD - aim()) < SHOT - 1 && marcher.at().y() < DECK + 2);
            if (now && !caught && notches == NOTCHES) sound(place(CatapultVfx.LEVER), "block.note_block.pling", .8, 1.6);
            caught = now;
        }
        private void ready() {
            sound(spot(), "block.anvil.land", .7, .6);
            say("round");
            box("winch", place(CatapultVfx.WINCH), 1.5, 1.6);
            box("lever", place(CatapultVfx.LEVER), 1.2, 1.7);
            after(20, this::muster);
        }
        /** A place on the machine once it looks north. */
        private Location place(V local) { return at(SPOT[0] - local.x(), SPOT[1], SPOT[2] - local.z()); }

        // ---- those who come over the bridge

        private void muster() {
            group++;
            List<Location> places = new ArrayList<>();
            for (int i = 0; i < 12; i++) places.add(at(COLUMNS[i % 3], 68, 42 - 1.7 * (i / 3)));
            var kinds = plan.foes().getOrDefault("group_" + group, List.of());
            var made = wave("group_" + group, places.toArray(Location[]::new));
            say("coming_" + group);
            sound(deck(BRIDGE[0], 46), "item.goat_horn.sound.2", 1, .7);
            for (int i = 0; i < made.size(); i++) {
                Mob foe = made.get(i);
                lead(foe);
                foe.setInvulnerable(true);
                double x = COLUMNS[i % 3], behind = 1.7 * (i / 3);
                wall.add(new Marcher(foe, kinds.get(i % kinds.size()), new Way(foe, .62, Arrays.stream(MARCH).map(point -> at(x, point[1], point[1] > DECK ? point[0] : point[0] - behind)).toList())));
            }
        }
        private void march() {
            if (wall.isEmpty()) return;
            V first = wall.stream().map(Marcher::at).max(Comparator.comparingDouble(V::z)).orElseThrow();
            if (age() % 14 == 0) sound(at(first.x(), first.y(), first.z()), "block.note_block.basedrum", 2, age() % 28 == 0 ? .5 : .7);
            if (age() % 14 == 6) sound(at(first.x(), first.y(), first.z()), "item.armor.equip_iron", 1.4, .6);
            if (age() % 50 == 0 && people().stream().anyMatch(player -> v(player.getLocation()).sub(first).length() < 4)) {
                hint("wall");
                Location front = at(first.x(), first.y(), first.z());
                blow(new Shape.Circle(new V(BRIDGE[0], first.y(), first.z() + 1.6), 2.4), 18, .8, SHIELD, player -> plugin.getMonsterCombat().shove(player, front, .9, .25));
            }
            wall.removeIf(marcher -> !marcher.foe.isValid());
            boolean through = false;
            for (Marcher marcher : wall) through |= marcher.way.tick();
            if (!through) return;
            say("through");
            for (Marcher marcher : List.copyOf(wall)) loosen(marcher, 1);
            if (foes().isEmpty()) cleared();
        }
        /** Out of line: from now on this one fights, and can be fought. */
        private void loosen(Marcher marcher, double health) {
            wall.remove(marcher);
            Location at = marcher.foe.getLocation();
            vanish(marcher.foe);
            // Its own will does not come back, so somebody else of the same kind gets up.
            Mob up = foe(marcher.kind, at);
            if (up != null) weaken(up, health);
        }

        // ---- the machine

        @Override protected void touch(Player who, Box box) {
            if (done) return;
            if (box.name().equals("lever")) { if (notches < NOTCHES) hint(who, "unwound"); else fire(); return; }
            if (notches == NOTCHES) { hint(who, "wound"); return; }
            if (age() - notched < 4 || flying() && age() - flying < 12) return;
            notched = age();
            notches++;
            progress();
            sound(box.at(), "block.wooden_trapdoor.close", 1, .5 + notches * .1);
            sound(box.at(), "block.chain.place", 1, .5 + notches * .1);
            if (notches < NOTCHES) return;
            machine.lit = true;
            sound(box.at(), "item.firecharge.use", 1, .7);
        }
        private void fire() {
            locked = aim();
            flying = age();
            notches = 0;
            loose();
            Location to = deck(BRIDGE[0], locked);
            stone(to, SHOT_FLIGHT, 14, CatapultVfx.Ground.PLANKS);
            after(SHOT_FLIGHT, () -> land(to));
        }
        private void land(Location to) {
            var struck = wall.stream().filter(marcher -> Math.abs(marcher.at().z() - to.getZ()) <= SHOT && marcher.at().y() < DECK + 2)
                    .sorted(Comparator.comparingDouble(marcher -> Math.abs(marcher.at().z() - to.getZ()))).toList();
            if (struck.isEmpty()) { if (!done) voice(text("ferryman"), "miss"); return; }
            say("hit");
            title("strike", 0xFFD27A);
            int overboard = 0;
            for (Marcher marcher : struck) {
                boolean big = marcher.kind.equals("faceless_siege");
                flash("shield", marcher.foe.getLocation(), new CatapultVfx.Flung(marcher.at().x() < BRIDGE[0] ? -1 : 1, marcher.kind.endsWith("red"), !big && overboard == 0));
                if (big) loosen(marcher, .55);
                else if (overboard++ % 3 == 0) { wall.remove(marcher); vanish(marcher.foe); }
                else loosen(marcher, .35);
            }
            if (foes().isEmpty()) cleared();
        }
        @Override protected void cleared() {
            if (group <= done()) return;
            tally(group, GROUPS);
            if (group < GROUPS) { after(50, this::muster); return; }
            done = true;
            unbox("winch"); unbox("lever");
            machine.broken = Catapult.this.age();
            sound(spot(), "block.wood.break", 1, .5);
            sound(spot(), "entity.zombie.break_wooden_door", .8, .6);
            after(CatapultVfx.SPLASH, () -> { sound(at(-329, 63, 60), "entity.player.splash.high_speed", 1, .7); voice(text("ferryman"), "wheel"); });
            after(CatapultVfx.SPLASH + 40, Catapult.this::next);
        }
        @Override protected Location goal(Player who) {
            if (!push.over()) return spot();
            return wall.isEmpty() && !foes().isEmpty() ? null : place(notches < NOTCHES ? CatapultVfx.WINCH : CatapultVfx.LEVER);
        }
    }
}
