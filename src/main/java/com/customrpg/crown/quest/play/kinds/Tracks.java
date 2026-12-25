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
 * A hunt by the rules of the beast people. Hot tracks lead from sign to sign and part twice; at their end lies a den. Meat
 * goes under a net, everybody into the bushes, and the beasts come out one by one as long as nobody is seen. Then their
 * leader jumps over the net.
 */
public final class Tracks extends Play {
    public static final List<String> STAGES = List.of("tracks", "bait", "alpha");
    /** Where the trail begins, and then every sign on it. */
    private static final double[][] SIGNS = {{-458, 77, 301}, {-448, 77, 305}, {-443.4, 76, 313.4}, {-438, 75, 320}, {-426, 77, 321.5}, {-417.5, 75, 313}, {-422, 76, 303.5}};
    /** Trails that part at a sign and lead nowhere good. */
    private static final Map<Integer, double[]> WRONG = Map.of(1, new double[]{-443.5, 77, 295.5}, 3, new double[]{-452, 75, 322});
    private static final int AMBUSH = 4, FORGET = 220, LOST = 500;
    private static final double[] MEAT = {-437.5, 77, 295.5}, NET = {-429.5, 77, 300.8}, DEN = {-429.5, 77, 295}, MOUTH = {-429.5, 77, 298.4}, ROOF = {-428, 80, 296}, LANDING = {-428.5, 77, 304.5};
    static final double[][] BUSHES = {{-436.5, 77, 299.2}, {-422.8, 76, 300.5}, {-423.8, 76, 306}};
    static final double SPREAD = 3;
    private static final int PACK = 8, NEXT = 70, SNIFF = 34, EAT = 170, WARY = 60, REST = 80, PINNED = 320, HANG = 40;
    private static final double BUSH = 2.4, SIGHT = 12, CREEP = .09, BOLT = .42;
    private static final Theme MANE = new Theme(0xD6501E, 0xFFD27A, "magma_block");

    /** One stretch of the trail. */
    static final class Trail {
        final List<V> prints;
        final V sign, wrong;
        final List<V> astray;
        final int number;
        /** Ages of the stage: when it lit up, and when its sign was read. */
        final int since;
        int read = -1;
        boolean near;
        Trail(int number, List<V> prints, V sign, List<V> astray, V wrong, int since) { this.number = number; this.prints = prints; this.sign = sign; this.astray = astray; this.wrong = wrong; this.since = since; }
    }
    /** The net: hanging, falling since an age, or lying on somebody. */
    static final class Net {
        int fell = -1, hung;
        boolean ready(int age) { return fell < 0 && age >= hung; }
    }
    private static final class Beast {
        final Mob body;
        final int since, place;
        boolean pinned, bolting;
        Beast(Mob body, int since, int place) { this.body = body; this.since = since; this.place = place; }
    }
    public Tracks(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Reading(), new Bait(), new Alpha()); }
    private Location spot(double[] at) { return at(at[0], at[1], at[2]); }
    private static V v(Location at) { return new V(at.getX(), at.getY(), at.getZ()); }
    /** The floor under a point. Looks up one block only, for the den has a roof. */
    private Location ground(Location at) {
        Location ground = plugin.getTalentRuntimes().targeting().ground(at, 1, 4);
        return ground == null ? at : ground;
    }
    private static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }
    /** One step on. Hoglins follow a brain instead of goals, so they are moved by hand. @return whether it is there */
    private boolean creep(Mob body, Location goal, double speed) {
        Location at = body.getLocation();
        double far = flat(at, goal);
        if (far < .3) return true;
        Vector way = new Vector(goal.getX() - at.getX(), 0, goal.getZ() - at.getZ()).normalize();
        Location next = ground(at.clone().add(way.clone().multiply(Math.min(far, speed * 2))));
        next.setDirection(way);
        body.teleport(next);
        return false;
    }

    private final class Reading extends Stage {
        private Trail trail;
        Reading() { super("tracks"); }
        @Override protected void begin() {
            tally(0, SIGNS.length - 1);
            follow(1);
        }
        /** The next stretch lights up, print after print. */
        private void follow(int number) {
            double[] wrong = WRONG.get(number - 1);
            Location sign = ground(spot(SIGNS[number])), from = spot(SIGNS[number - 1]), side = wrong == null ? null : ground(spot(wrong));
            trail = new Trail(number, prints(from, sign, 9), v(sign), side == null ? List.of() : prints(from, side, 7), side == null ? null : v(side), age());
            Trail mine = trail;
            V middle = v(from).lerp(mine.sign, .5);
            live("trail_" + number, at(middle.x(), middle.y(), middle.z()), (age, canvas) -> TracksVfx.trail(canvas, mine, middle, age() - mine.since, mine.read < 0 ? -1 : age() - mine.read));
            box("sign", number, sign, 1.6, 1.7);
            if (side != null) box("wrong", number, side, 1.6, 1.4);
        }
        /** Left and right in turn, each on the ground. */
        private List<V> prints(Location from, Location to, int most) {
            V a = v(from), way = v(to).sub(a);
            V side = new V(way.z(), 0, -way.x()).unit();
            int count = Math.min(most, (int) (way.length() / 1.05));
            List<V> prints = new ArrayList<>();
            for (int i = 1; i <= count; i++) {
                V at = a.add(way.mul(i / (count + 1.0))).add(side.mul((i % 2 == 0 ? .34 : -.34) + .5 * Math.sin(i * .7)));
                prints.add(v(ground(at(at.x(), at.y(), at.z()))));
            }
            return prints;
        }
        @Override protected void tick() {
            Location sign = at(trail.sign.x(), trail.sign.y(), trail.sign.z());
            Player near = nearest(sign);
            trail.near = near != null && near.getLocation().distance(sign) < 9;
            if (age() % 34 == 0) sound(sign, "block.lava.pop", .8, .7);
        }
        @Override protected void touch(Player who, Box box) {
            unbox(box);
            if (box.name().equals("wrong")) { astray(box); return; }
            int number = box.number();
            trail.read = age();
            say("sign_" + number);
            tally(number, all());
            sound(box.at(), "block.rooted_dirt.break", 1, .8);
            sound(box.at(), "block.amethyst_block.chime", .7, 1);
            unbox("wrong");
            if (number == all()) { after(50, Tracks.this::next); return; }
            follow(number + 1);
            after(FORGET, () -> unlive("trail_" + number));
            if (number == AMBUSH) after(16, () -> { say("ambush"); wave("ambush", box.at().add(4, 0, -4), box.at().add(-4, 0, 3)); });
        }
        private void astray(Box box) {
            if (box.number() == 2) { say("boots"); sound(box.at(), "entity.chicken.ambient", 1, .8); return; }
            say("wolves");
            sound(box.at(), "entity.wolf.growl", 1, .6);
            wave("wolves", box.at().add(-3, 0, 2), box.at().add(2, 0, 3));
        }
        /** The compass only helps those who have been looking for a while. */
        @Override protected Location goal(Player who) {
            if (trail == null || !foes().isEmpty()) return null;
            boolean lost = age() - trail.since > LOST || trail.near;
            return lost ? at(trail.sign.x(), trail.sign.y(), trail.sign.z()) : spot(SIGNS[trail.number - 1]);
        }
    }

    private final class Bait extends Stage {
        private final List<Beast> pack = new ArrayList<>();
        private final Net net = new Net();
        private int total, calm, last = -1000, all = -1;
        private double wary;
        private boolean laid, told;
        private Player carrier;
        Bait() { super("bait"); }
        @Override protected void begin() {
            scatter();
            total = Math.min(PACK, more(plan.foes().getOrDefault("pack", List.of()).size()));
            tally(0, total);
            box("meat", spot(MEAT), 1.6, 2.4);
            Location middle = spot(NET);
            live("net", middle, (age, canvas) -> TracksVfx.net(canvas, net, age(), under() > 0, laid));
            live("place", middle, (age, canvas) -> TracksVfx.meat(canvas, spot(MEAT).subtract(middle).toVector(), carrier == null && !laid, carrier != null, laid, age));
            live("bushes", middle, (age, canvas) -> TracksVfx.bushes(canvas, v(middle), laid && net.fell < 0, false, age));
        }
        @Override protected void touch(Player who, Box box) {
            if (box.name().equals("rope")) { pull(who); return; }
            if (carrier != null || laid || !load(who, "beef", 1.1)) return;
            carrier = who;
            progress();
            hint(who, "carry");
        }
        @Override protected void lost(Player who) { if (who.equals(carrier)) { carrier = null; say("dropped"); } }
        @Override protected void tick() {
            if (carrier != null && flat(carrier.getLocation(), spot(NET)) < 2.2) lay();
            if (!laid) return;
            for (Beast beast : List.copyOf(pack)) move(beast);
            pack.removeIf(beast -> !beast.body.isValid() && !beast.pinned);
            if (net.fell >= 0) { if (age() - net.fell > 14) held(); return; }
            watch();
        }
        private void lay() {
            unload(carrier);
            carrier = null;
            laid = true;
            unbox("meat");
            sound(spot(NET), "block.slime_block.place", 1, .7);
            say("laid");
            progress();
            for (int i = 0; i < BUSHES.length; i++) box("rope", i, rope(i), 1.1, 1.5);
        }
        /** The end of the rope hangs on that side of the bush which looks at the net. */
        private Location rope(int bush) {
            V at = new V(BUSHES[bush][0], BUSHES[bush][1], BUSHES[bush][2]), way = new V(NET[0] - at.x(), 0, NET[2] - at.z()).unit().mul(1.3);
            return at(at.x() + way.x(), at.y(), at.z() + way.z());
        }
        private boolean hidden(Player player) { return player.isSneaking() && Arrays.stream(BUSHES).anyMatch(bush -> flat(player.getLocation(), spot(bush)) <= BUSH); }
        private boolean seen(Player player) { return !hidden(player) && flat(player.getLocation(), spot(NET)) < SIGHT; }
        /** Whether they dare to come out, and what they think of whoever stands about. */
        private void watch() {
            var people = people();
            long seen = people.stream().filter(this::seen).count();
            boolean out = pack.stream().anyMatch(beast -> !beast.bolting);
            wary = Math.clamp(wary + (seen > 0 && out ? 2 * Math.max(.6, seen / (double) people.size()) : -1), 0, WARY);
            meter("wary", wary / WARY, wary > WARY * .6 ? BossBar.Color.RED : BossBar.Color.YELLOW);
            if (wary >= WARY) { say("startled"); bolt(); return; }
            if (!net.ready(age()) || age() < calm || people.stream().noneMatch(this::hidden)) { if (!told && age() % 60 == 0 && seen > 0) hint("hide"); return; }
            told = true;
            int left = total - done();
            if (pack.size() < left && age() - last >= NEXT) { last = age(); come(); }
            if (pack.size() < left || under() < left) { all = -1; return; }
            if (all < 0) { all = age(); hint("all"); sound(spot(NET), "block.note_block.bell", .6, 1.4); }
            else if (age() - all > EAT) { say("full"); bolt(); }
        }
        private void come() {
            Mob body = foe(plan.foes().getOrDefault("pack", List.of("molten_mane")).getFirst(), spot(DEN));
            if (body == null) { gone(); return; }
            lead(body);
            body.setAware(false);
            pack.add(new Beast(body, age(), pack.size()));
            sound(spot(MOUTH), "entity.hoglin.ambient", 1, .7);
        }
        private Location place(Beast beast) {
            double turn = beast.place * 2.4 + .4, far = 1.1 + .9 * (beast.place % 3) / 2;
            return at(NET[0] + Math.sin(turn) * far, NET[1], NET[2] + Math.cos(turn) * far);
        }
        private void move(Beast beast) {
            if (beast.pinned || !beast.body.isValid()) return;
            int age = age() - beast.since;
            if (beast.bolting) { if (creep(beast.body, spot(DEN), BOLT)) { pack.remove(beast); vanish(beast.body); } return; }
            boolean inside = beast.body.getLocation().getZ() < MOUTH[2] - .4;
            if (inside && !creep(beast.body, spot(MOUTH), CREEP)) return;
            // It stops at the entrance and smells the wind. So does everybody else.
            int sniff = (int) ((MOUTH[2] - DEN[2]) / CREEP) + SNIFF;
            if (age < sniff) { if (age % 12 == 0) sound(beast.body.getLocation(), "entity.fox.sniff", 1.2, .6); return; }
            if (creep(beast.body, place(beast), CREEP) && age % 26 == 0) sound(beast.body.getLocation(), "entity.generic.eat", .8, .6);
        }
        private int under() { return (int) pack.stream().filter(beast -> !beast.pinned && !beast.bolting && flat(beast.body.getLocation(), spot(NET)) <= SPREAD).count(); }
        /** Back into the den with all of them that can still run. */
        private void bolt() {
            wary = 0;
            all = -1;
            calm = age() + REST;
            for (Beast beast : pack) if (!beast.pinned) beast.bolting = true;
            sound(spot(MOUTH), "entity.hoglin.retreat", 1, .8);
        }
        private void pull(Player who) {
            if (!net.ready(age())) return;
            int caught = under();
            if (caught == 0) { hint(who, "early"); return; }
            net.fell = age();
            progress();
            unmeter();
            sound(spot(NET), "entity.fishing_bobber.throw", 1, .5);
            after(TracksVfx.FALL, () -> {
                sound(spot(NET), "block.chain.fall", 1, .6);
                sound(spot(NET), "entity.hoglin.angry", 1, .8);
                for (Beast beast : pack) if (!beast.bolting && flat(beast.body.getLocation(), spot(NET)) <= SPREAD) { beast.pinned = true; weaken(beast.body, .3); }
                bolt();
                title(caught >= total ? "every" : "some", 0xFFD27A, caught);
                say(caught >= total ? "caught_all" : "caught_some");
            });
        }
        /** They lie under it until they are finished, or until they have bitten it through. */
        private void held() {
            var pinned = pack.stream().filter(beast -> beast.pinned && beast.body.isValid()).toList();
            if (!pinned.isEmpty() && age() - net.fell < PINNED) {
                if (age() % 30 == 0) sound(spot(NET), "entity.hoglin.hurt", .8, .7);
                return;
            }
            if (!pinned.isEmpty()) say("torn");
            for (Beast beast : pinned) {
                pack.remove(beast);
                Location at = beast.body.getLocation();
                vanish(beast.body);
                // Counted when it falls, like the others.
                Mob free = foe("molten_mane", at);
                if (free == null) gone(); else { weaken(free, .5); loose.add(free); }
            }
            pack.removeIf(beast -> beast.pinned);
            net.fell = -1;
            net.hung = age() + HANG;
            calm = Math.max(calm, age() + REST);
        }
        private final Set<LivingEntity> loose = new HashSet<>();
        @Override protected void hurt(Player who, LivingEntity foe, boolean skill) {
            if (net.fell < 0 && pack.stream().anyMatch(beast -> beast.body.equals(foe) && !beast.bolting)) { say("startled"); bolt(); }
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (loose.remove(foe) || pack.stream().anyMatch(beast -> beast.body.equals(foe))) gone(); }
        private void gone() {
            tally(done() + 1, total);
            if (done() >= total) after(40, Tracks.this::next);
        }
        @Override protected Location goal(Player who) {
            if (!laid) return carrier == null ? spot(MEAT) : spot(NET);
            if (net.fell >= 0 || hidden(who)) return spot(NET);
            return Arrays.stream(BUSHES).map(Tracks.this::spot).min(Comparator.comparingDouble(bush -> bush.distanceSquared(who.getLocation()))).orElseThrow();
        }
    }

    private final class Alpha extends Stage {
        private static final int ROAR = 50, JUMP = 26, AGAIN = 500, STUNNED = 110;
        private final Net net = new Net();
        private Mob alpha;
        private int landed = -1;
        private boolean over;
        Alpha() { super("alpha"); }
        @Override protected void begin() {
            tally(0, 1);
            Location middle = spot(NET);
            live("net", middle, (age, canvas) -> TracksVfx.net(canvas, net, age(), beneath(), false));
            live("bushes", middle, (age, canvas) -> TracksVfx.bushes(canvas, v(middle), false, landed >= 0, age));
            alpha = foe("molten_alpha", spot(ROOF));
            if (alpha == null) { after(40, Tracks.this::next); return; }
            alpha.setAware(false);
            sound(spot(ROOF), "entity.ravager.roar", 1, .6);
            flash("roar", spot(ROOF), new TracksVfx.Roar());
            after(ROAR, this::jump);
        }
        private void jump() {
            if (over) return;
            Location to = ground(spot(LANDING));
            blow(new Shape.Circle(v(to), 3.4), JUMP, 1.6, MANE, player -> plugin.getMonsterCombat().shove(player, to, .8, .4));
            say("over");
            plugin.getMonsterCombat().leap(alpha, to, JUMP, () -> {});
            after(JUMP, () -> {
                landed = age();
                alpha.setAware(true);
                sound(to, "entity.generic.explode", .8, .7);
                flash("landing", to, new TracksVfx.Landing());
                box("rope", at(NET[0] - 3.6, NET[1], NET[2] + 1.6), 1.1, 1.7);
            });
            after(JUMP + 60, () -> wave("guard", spot(MOUTH), spot(MOUTH).add(1, 0, 1)));
        }
        private boolean beneath() { return landed >= 0 && !over && alpha.isValid() && flat(alpha.getLocation(), spot(NET)) <= SPREAD + .5; }
        @Override protected void tick() { if (net.fell >= 0 && age() - net.fell > STUNNED) { net.fell = -1; net.hung = age() + AGAIN; } }
        @Override protected void touch(Player who, Box box) {
            if (!net.ready(age())) { hint(who, "mending"); return; }
            if (!beneath()) { hint(who, "lure"); return; }
            net.fell = age();
            sound(spot(NET), "entity.fishing_bobber.throw", 1, .5);
            after(TracksVfx.FALL, () -> {
                sound(spot(NET), "block.chain.fall", 1, .6);
                if (alpha.isValid()) plugin.getTalentRuntimes().controls().stun(who, alpha, STUNNED - TracksVfx.FALL);
                title("king", 0xFFD27A);
            });
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (foe.equals(alpha)) end(foe.getLocation()); }
        /** The fire goes out, and there is nothing behind the eyes. */
        private void end(Location at) {
            over = true;
            tally(1, 1);
            unbox("rope");
            scatter();
            flash("empty", ground(at), new TracksVfx.Empty());
            sound(at, "block.fire.extinguish", 1, .6);
            after(TracksVfx.Empty.PLATE, () -> sound(at, "block.anvil.land", .5, 1.6));
            after(TracksVfx.Empty.PLATE + 60, Tracks.this::next);
        }
        @Override protected void cleared() { if (!over && landed >= 0 && !alpha.isValid()) end(spot(NET)); }
    }
}
