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
 * The forge where the crown was cast. Three furnace doors have to be shut before the room boils over, while smiths pull them
 * open again. Next door the gold in the moulds is still soft and cries; cold water lets it sleep, and what gets none gets up.
 * At last somebody comes to see why it has become so quiet.
 */
public final class Furnace extends Play {
    public static final List<String> STAGES = List.of("doors", "moulds", "crucible");
    private static final double FLOOR = 57;
    /** The middle of each doorway, and the way its heat blows. */
    static final double[][] DOORS = {{9.4, 332, 1, 0}, {15.5, 321.2, 0, 1}, {21.6, 332, -1, 0}};
    /** Where a mould stands on the tables, and whether its face looks south (1) or north (-1). */
    static final double[][] MOULDS = {{44.5, 321.5, 1}, {51.5, 321.5, 1}, {44.2, 329.5, 1}, {52.5, 329.5, 1}, {48.5, 337.5, -1}, {54.5, 337.5, -1}};
    static final double[] ROOM = {15.5, FLOOR, 332}, HALL = {49.5, FLOOR, 330}, TROUGH = {53, FLOOR, 318.4};
    /** The rivers of fire run along these walls; between them stand the anvils. */
    private static final double WEST = 7, EAST = 24, NORTH = 323, SOUTH = 341, SAFE = 5.2;
    private static final int SHUT = 60, PULL = 50, FLARE = 110, BOIL = 44, SURGE = 10;
    private static final Theme FIRE = new Theme(0xF07A1E, 0xFFE9A0, "magma_block");

    static final class Door {
        final V at, out;
        final Hold lean;
        /** 0 wide open, 1 shut. */
        double shut;
        boolean closed;
        /** Age at which it fell shut. */
        int since = -1000;
        Way puller;
        int pulling;
        Door(double[] door, Location before) { at = new V(door[0], FLOOR, door[1]); out = new V(door[2], 0, door[3]); lean = new Hold(before, 2.3, SHUT); }
    }
    enum Gold { SOFT, ASLEEP, GONE }
    static final class Mould {
        final V at;
        final double face;
        Gold gold = Gold.SOFT;
        /** Ticks until it gets up, how long it had, and the age at which something changed. */
        int left, whole = 1, since = -1000;
        Mould(double[] mould) { at = new V(mould[0], FLOOR + .5, mould[1]); face = mould[2]; }
        /** How far it has come out, 0 to 1. */
        double out() { return gold == Gold.SOFT ? Math.clamp(1 - left / (double) whole, 0, 1) : 0; }
    }
    private final List<Mould> moulds = Arrays.stream(MOULDS).map(Mould::new).toList();
    public Furnace(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Doors(), new Moulds(), new Crucible()); }
    private Location spot(double[] at) { return at(at[0], at[1], at[2]); }
    private Location spot(V at) { return at(at.x(), at.y(), at.z()); }
    private static V v(Location at) { return new V(at.getX(), at.getY(), at.getZ()); }

    private final class Doors extends Stage {
        private final List<Door> doors = new ArrayList<>();
        private double heat = .4;
        private int pullers, boiling = -1, next = 200;
        private boolean guards, done;
        Doors() { super("doors"); }
        @Override protected void begin() {
            for (int i = 0; i < DOORS.length; i++) {
                double[] at = DOORS[i];
                Door door = new Door(at, at(at[0] + at[2] * 1.7, FLOOR, at[1] + at[3] * 1.7));
                doors.add(door);
                live("door_" + i, spot(door.at), (age, canvas) -> FurnaceVfx.door(canvas, door, heat, age(), done));
            }
            live("rivers", spot(ROOM), (age, canvas) -> FurnaceVfx.rivers(canvas, heat, boiling < 0 ? -1 : age() - boiling, BOIL, age));
            pullers = more(3);
            wave("smiths", at(12.5, FLOOR, 336), at(18.5, FLOOR, 336), at(15.5, FLOOR, 327));
            tally(0, doors.size());
            sound(spot(ROOM), "block.blastfurnace.fire_crackle", 1, .5);
        }
        private int shut() { return (int) doors.stream().filter(door -> door.closed).count(); }
        @Override protected void tick() {
            if (done) return;
            for (Door door : doors) if (door.closed) guard(door); else lean(door);
            if (done) return;
            int closed = shut();
            heat = Math.clamp(heat + 2 * (.0004 * (doors.size() - closed) - .0006 * closed), 0, 1);
            meter("heat", heat, heat > .75 ? BossBar.Color.RED : heat > .4 ? BossBar.Color.YELLOW : BossBar.Color.BLUE);
            if (age() % 40 == 0 && closed < doors.size()) sound(spot(ROOM), "block.blastfurnace.fire_crackle", 1, .5 + heat * .5);
            if (heat >= 1 && boiling < 0) boil();
            if (boiling < 0 && age() % FLARE == 0 && closed < doors.size()) flare();
            if (closed > 0 && pullers > 0 && age() >= next && doors.stream().noneMatch(door -> door.puller != null)) send();
            if (closed == doors.size() && heat <= 0) quiet();
        }

        // ---- the doors

        private void lean(Door door) {
            boolean shut = door.lean.tick(people());
            if (!door.lean.busy().isEmpty() && age() % 14 == 0) sound(door.lean.at(), "block.iron_trapdoor.close", .9, .5);
            door.shut = door.lean.part();
            if (!shut) return;
            door.closed = true;
            door.since = age();
            sound(door.lean.at(), "block.iron_door.close", 1, .5);
            sound(door.lean.at(), "block.anvil.land", .5, .6);
            say("shut_" + shut());
            tally(shut(), doors.size());
            next = Math.max(next, age() + 100);
            if (!guards) { guards = true; wave("sparks", at(12.5, FLOOR, 326.5), at(18.5, FLOOR, 326.5)); }
        }
        /** One of them always has a hook, and walks to a door that has just been shut. */
        private void send() {
            Door door = doors.stream().filter(each -> each.closed).max(Comparator.comparingInt(each -> each.since)).orElseThrow();
            pullers--;
            Mob smith = foe("faceless_smith", at(15.5, FLOOR, 340.5));
            if (smith == null) return;
            lead(smith);
            smith.setGlowing(true);
            Location goal = door.lean.at();
            // Round the anvils, never across them.
            double side = goal.getX() < ROOM[0] - 1 ? 13 : goal.getX() > ROOM[0] + 1 ? 18 : 13.5;
            door.puller = new Way(smith, .95, goal.getZ() > 326 ? List.of(at(side, FLOOR, 336), goal) : List.of(at(side, FLOOR, 334), at(10.8, FLOOR, 328), at(11, FLOOR, 322.6), goal));
            door.pulling = 0;
            hint("hook");
            sound(at(15.5, FLOOR, 340.5), "block.chain.place", 1, .6);
        }
        private void guard(Door door) {
            if (door.puller == null) return;
            if (!door.puller.walker().isValid()) { release(door); return; }
            if (!door.puller.arrived()) { door.puller.tick(); return; }
            boolean held = people().stream().anyMatch(player -> player.getLocation().distance(door.lean.at()) < 2.3);
            // Whoever stands there holds it shut, as long as they stand there.
            if (!held) door.pulling += 2;
            door.shut = 1 - .3 * door.pulling / PULL;
            if (age() % 12 == 0) sound(door.lean.at(), "block.chain.hit", 1, held ? 1.4 : .6);
            if (door.pulling < PULL) return;
            vanish(door.puller.walker());
            door.closed = false;
            door.lean.reset();
            door.shut = 0;
            release(door);
            sound(door.lean.at(), "block.iron_door.open", 1, .5);
            say("opened");
            tally(shut(), doors.size());
        }
        private void release(Door door) { door.puller = null; door.pulling = 0; if (door.closed) door.shut = 1; next = age() + 180; }

        // ---- the heat

        /** A tongue of fire runs across the room, straight at somebody. */
        private void flare() {
            var inside = people().stream().filter(player -> player.getLocation().getX() > WEST && player.getLocation().getX() < EAST && player.getLocation().getZ() > NORTH && player.getLocation().getZ() < SOUTH).toList();
            if (inside.isEmpty()) return;
            for (int i = 0; i < 1 + inside.size() / 4; i++) {
                double z = Math.clamp(inside.get(dice.nextInt(inside.size())).getLocation().getZ(), NORTH + 1.5, SOUTH - 1.5);
                boolean west = dice.nextBoolean();
                Location from = at(west ? WEST : EAST, FLOOR, z);
                Vector way = new Vector(west ? 1 : -1, 0, 0);
                flash("flare", from, way, new FurnaceVfx.Flare(28, .8, EAST - WEST));
                sound(from, "block.lava.pop", 1, .5);
                roll(new Shape.Lane(v(from), new V(way.getX(), 0, 0), EAST - WEST, 2.4), 28, .8, .9, FIRE, player -> {});
            }
        }
        /** Both rivers come over their banks. The strip with the anvils stays dry. */
        private void boil() {
            boiling = age();
            say("boil");
            title("anvils", 0xFFB35C);
            sound(spot(ROOM), "entity.elder_guardian.curse", .6, .6);
            double width = (EAST - WEST - SAFE) / 2;
            blow(new Shape.Lane(new V(WEST, FLOOR, ROOM[2]), new V(1, 0, 0), width, SOUTH - NORTH), BOIL, 1.6, FIRE, player -> {});
            blow(new Shape.Lane(new V(EAST, FLOOR, ROOM[2]), new V(-1, 0, 0), width, SOUTH - NORTH), BOIL, 1.6, FIRE, player -> {});
            after(BOIL, () -> { sound(spot(ROOM), "item.bucket.empty_lava", 1, .5); sound(spot(ROOM), "entity.blaze.shoot", 1, .5); });
            after(BOIL + SURGE * 3, () -> { heat = .5; boiling = -1; });
        }
        private void quiet() {
            done = true;
            unmeter();
            scatter();
            sound(spot(ROOM), "block.fire.extinguish", 1, .5);
            sound(spot(ROOM), "block.beacon.deactivate", 1, .6);
            say("quiet");
            after(70, Furnace.this::next);
        }
        @Override protected Location goal(Player who) {
            Location here = who.getLocation();
            return doors.stream().filter(door -> !door.closed || door.puller != null).map(door -> door.lean.at()).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null);
        }
    }
    /** The room with the moulds. Water stands in a trough; whoever carries some can put a face to sleep. */
    private abstract class Hall extends Stage {
        private final Map<Integer, Box> faces = new HashMap<>();
        Hall(String id) { super(id); }
        protected void prepare() {
            live("moulds", spot(HALL), FurnaceVfx.moulds(moulds, new V(HALL[0], HALL[1], HALL[2]), Furnace.this::age));
            live("trough", spot(TROUGH), (age, canvas) -> FurnaceVfx.trough(canvas, thirsty() && people().stream().noneMatch(Furnace.this::carries), age));
            box("water", spot(TROUGH), 2.4, 1.6);
        }
        /** Whether there is anything to pour water on. */
        protected boolean thirsty() { return moulds.stream().anyMatch(mould -> mould.gold == Gold.SOFT); }
        protected void soften(int number, int ticks) {
            Mould mould = moulds.get(number);
            mould.gold = Gold.SOFT;
            mould.left = mould.whole = ticks;
            faces.put(number, box("mould", number, front(mould), 1.5, 1.9));
        }
        private Location front(Mould mould) { return at(mould.at.x(), FLOOR, mould.at.z()); }
        @Override protected void tick() {
            for (int i = 0; i < moulds.size(); i++) {
                Mould mould = moulds.get(i);
                if (mould.gold != Gold.SOFT) continue;
                mould.left -= 2;
                if (age() % 70 == i * 10) sound(front(mould), "entity.ghast.ambient", .35 + .4 * mould.out(), 1.7 - .4 * mould.out());
                if (mould.left <= 0) rise(i, mould);
            }
        }
        @Override protected void touch(Player who, Box box) {
            if (box.name().equals("water")) {
                if (!load(who, "water_bucket", .8)) return;
                sound(box.at(), "item.bucket.fill", 1, 1);
                hint(who, "full");
                progress();
                return;
            }
            if (!carries(who)) { hint(who, "dry"); return; }
            unload(who);
            Mould mould = change(box.number(), Gold.ASLEEP);
            sound(box.at(), "item.bucket.empty", 1, .9);
            sound(box.at(), "block.fire.extinguish", 1, .7);
            after(16, () -> { sound(box.at(), "block.amethyst_block.chime", 1, .6); asleep(mould); });
            settled();
        }
        private Mould change(int number, Gold gold) {
            Mould mould = moulds.get(number);
            mould.gold = gold;
            mould.since = Furnace.this.age();
            unbox(faces.remove(number));
            return mould;
        }
        /** Nobody came in time. It climbs out, and does not know where to go. */
        private void rise(int number, Mould mould) {
            change(number, Gold.GONE);
            Location at = front(mould).add(0, 0, 1.6 * mould.face);
            sound(at, "entity.ghast.scream", .6, 1.3);
            say("rise");
            wave("weeper", at);
            settled();
        }
        protected void asleep(Mould mould) {}
        protected void settled() {}
        /** The way to the water, and from there to whoever cries loudest. */
        @Override protected Location goal(Player who) {
            if (!thirsty()) return null;
            if (!carries(who)) return spot(TROUGH);
            return moulds.stream().filter(mould -> mould.gold == Gold.SOFT).min(Comparator.comparingInt(mould -> mould.left)).map(this::front).orElse(null);
        }
    }

    private final class Moulds extends Hall {
        private static final int FIRST = 460, EACH = 250;
        private boolean helpers;
        private int spoken;
        Moulds() { super("moulds"); }
        @Override protected void begin() {
            prepare();
            List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
            Collections.shuffle(order, new Random(dice.nextLong()));
            // Many hands are quicker, so there is less time.
            for (int i = 0; i < order.size(); i++) soften(order.get(i), (int) ((FIRST + EACH * i) / Math.sqrt(more())));
            tally(0, moulds.size());
        }
        @Override protected void asleep(Mould mould) { say("asleep_" + ++spoken); }
        @Override protected void settled() {
            int settled = (int) moulds.stream().filter(mould -> mould.gold != Gold.SOFT).count();
            tally(settled, moulds.size());
            if (settled >= 2 && !helpers) { helpers = true; say("helpers"); wave("helpers", at(41, FLOOR, 331), at(41, FLOOR, 333)); }
            if (!thirsty()) after(70, this::leave);
        }
        @Override protected void cleared() { if (!thirsty()) after(70, this::leave); }
        private void leave() { if (foes().isEmpty()) next(); }
    }

    private final class Crucible extends Hall {
        private static final int REHEAT = 300, SOFT = 420, STUNNED = 70, AGAIN = 140;
        private LivingEntity crucible;
        private int fires = 2, cooled = -1000;
        private boolean over;
        Crucible() { super("crucible"); }
        @Override protected void begin() {
            for (Mould mould : moulds) if (mould.gold == Gold.SOFT) mould.gold = Gold.ASLEEP;
            prepare();
            tally(0, 1);
            Location door = at(49.5, FLOOR, 345);
            sound(door, "block.anvil.land", 1, .5);
            crucible = wave("crucible", door, door.clone().add(-1.8, 0, -1)).stream().findFirst().orElse(null);
            after(30, () -> voice(text("name"), "comes"));
            if (crucible == null) after(60, this::end); else after(REHEAT, this::reheat);
        }
        @Override protected boolean thirsty() { return !over; }
        /** He cannot stand it when it is quiet. */
        private void reheat() {
            if (over || fires-- <= 0) return;
            List<Integer> cold = new ArrayList<>();
            for (int i = 0; i < moulds.size(); i++) if (moulds.get(i).gold == Gold.ASLEEP) cold.add(i);
            if (!cold.isEmpty()) {
                int number = cold.get(dice.nextInt(cold.size()));
                soften(number, SOFT);
                flash("fire", spot(moulds.get(number).at), new FurnaceVfx.Relit());
                sound(spot(moulds.get(number).at), "item.firecharge.use", 1, .7);
                voice(text("name"), "reheat");
            }
            after(REHEAT, this::reheat);
        }
        @Override protected void tick() {
            super.tick();
            if (over || crucible == null || age() - cooled < AGAIN || !crucible.isValid()) return;
            Location at = crucible.getLocation();
            for (Player player : people()) if (carries(player) && player.getLocation().distance(at) < 3) {
                // He is glowing, and that does not agree with cold water.
                cooled = age();
                unload(player);
                progress();
                plugin.getTalentRuntimes().controls().stun(player, crucible, STUNNED);
                flash("steam", at, new FurnaceVfx.Steam());
                sound(at, "block.fire.extinguish", 1, .5);
                sound(at, "entity.generic.splash", 1, .8);
                say("cooled");
                return;
            }
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (foe.equals(crucible)) end(); }
        @Override protected void cleared() { if (!over && crucible != null && !crucible.isValid()) end(); }
        /** Everybody in the gold goes to sleep, and for a moment one sees what it was all for. */
        private void end() {
            if (over) return;
            over = true;
            scatter();
            tally(1, 1);
            for (Mould mould : moulds) if (mould.gold == Gold.SOFT) { mould.gold = Gold.ASLEEP; mould.since = Furnace.this.age(); }
            unbox("mould");
            unbox("water");
            flash("crown", spot(HALL), new FurnaceVfx.Crown());
            for (int i = 0; i < moulds.size(); i++) { int number = i; after(10 + i * 6, () -> sound(spot(moulds.get(number).at), "block.amethyst_block.chime", 1, .6 + number * .12)); }
            after(FurnaceVfx.Crown.CLOSED, () -> { sound(spot(HALL), "block.bell.resonate", 1, .8); say("crown"); });
            after(FurnaceVfx.Crown.LAST - 6, Furnace.this::next);
        }
        @Override protected Location goal(Player who) { return crucible != null && crucible.isValid() && !carries(who) ? crucible.getLocation() : super.goal(who); }
        @Override protected boolean moving() { return true; }
    }
}
