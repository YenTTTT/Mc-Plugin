package com.customrpg.crown.boss.nameless;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.nameless.KingVfx.*;
import com.customrpg.crown.boss.nameless.Lessons.*;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.nameless.KingParts.*;
import static com.customrpg.crown.boss.nameless.KingVfx.LAMPS;

/**
 * The last fight. First a king with a sword. Then his crown remembers what the twelve peoples have taught the players on
 * their way, one lesson after the other. A piece that has done its work falls down; whoever breaks two of them brings him
 * to his knees. Then the light goes out, and thirteen lamps must be lit: a lamp is the only place the dark does not reach,
 * and every lamp gives a name back and weakens him. At the end he has forgotten who he is and only defends himself.
 */
public final class NamelessFight extends Fight {
    private static final Vector NORTH = new Vector(0, 0, 1);
    private static final double CLEAVE = 6.5, WIDE = 160, VERDICT = 12, CRACK = 2.6, RAIN = 1.7, WARD = 5;
    private static final int TURN_BACK = 25;

    private final Kit kit = new Kit(this::now);
    private final double room;
    private Spot loose;
    private Anchor fallen;
    private int fallenPiece, broken, named;
    private Hall hall;
    private Location before;

    /** What he has taught since he began, or began again. */
    private final Set<String> taught = new HashSet<>();
    private int lessons;

    public NamelessFight(Setting setting) {
        super(setting);
        room = arena.radius();
        attack("cleave", this::cleave);
        attack("verdict", this::verdict);
        attack("blades", this::blades);
        lesson("stone", this::stone);
        lesson("years", this::years);
        lesson("toll", this::toll);
        lesson("doors", this::doors);
        lesson("horns", this::horns);
        lesson("gold", this::gold);
        lesson("spears", this::spears);
        attack("dark", this::dark);
        attack("ward", this::ward);
        attack("rain", this::rain);
    }

    private static Vector bukkit(V way) { return new Vector(way.x(), way.y(), way.z()); }

    /** He teaches all seven before he repeats one. */
    private void lesson(String name, Attack.Move way) {
        lessons++;
        attack(name, (attack, prey) -> {
            if (taught.size() == lessons) taught.clear();
            taught.add(name);
            return way.run(attack, prey);
        });
    }
    @Override protected boolean wants(Attack attack) { return taught.size() == lessons || !taught.contains(attack.id); }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        guard(number("calm"));
        kit.both = true;
        kit.nod = 1;
        carried("king", anchor -> new KingParts.Figure(anchor, kit));
        show("awakening", new Awakening());
        scene().later(Awakening.EYES, () -> kit.nod = .55).every(Awakening.PIECES_FROM, 1, 34, i -> kit.risen = (i + 1) * .3)
                .later(Awakening.STAND, () -> { kit.spine.rest(STANDING); kit.nod = 0; kit.risen = 20; })
                .later(Awakening.PULL, () -> { kit.both = false; kit.sword.rest(DRAGGED); });
        return Awakening.TICKS;
    }
    @Override protected int phase(int number) {
        drop();
        kit.lit = -1;
        kit.spread = 1;
        stand();
        return switch (number) { case 2 -> remembers(); case 3 -> nightfall(); default -> forgets(); };
    }
    /** He reaches into the crown, and every piece shows its colour once. */
    private int remembers() {
        int ticks = 50;
        kit.spread = 1.7;
        kit.left.play(to(12, CALLING), to(ticks - 8, CALLING));
        kit.spine.play(to(12, BACKWARD), to(ticks - 8, BACKWARD));
        scene().every(8, 3, PIECES, i -> { kit.lit = i; sound(at(), "block.amethyst_block.chime", .9, .6 + i * .06); }).later(ticks - 4, () -> { kit.lit = -1; kit.spread = 1; });
        return ticks;
    }
    private int nightfall() {
        kit.spine.play(to(14, BOWED), to(40, BOWED));
        kit.left.play(to(8, TO_FACE), to(16, COMMANDING), to(40, COMMANDING));
        show("nightfall", center(), NORTH, new Nightfall(room));
        darken(50);
        named = 0;
        guard(number("veil"));
        scene().later(22, () -> {
            hall = new Hall(Math.min(number("lamps"), room - 3), now());
            fixture("lamps", center(), NORTH, anchor -> new Lamps(anchor, hall, number("glow"), this::now));
        }).later(70, () -> say("lamps"));
        return Nightfall.TICKS;
    }
    /** All lamps burn now. He lifts the sword before his face and does not know against whom. */
    private int forgets() {
        int ticks = 44;
        guard(number("calm"));
        if (hall != null) for (int i = 0; i < LAMPS; i++) { hall.flames[i] = Flame.LIT; hall.since[i] = now() - 100; hall.dark = false; }
        kit.speed = 2.5;
        kit.left.play(to(14, TO_FACE), to(ticks - 12, TO_FACE));
        sound(at(), "block.respawn_anchor.deplete", .9, .5);
        return ticks;
    }
    @Override protected int fall() {
        Player near = nearest(at());
        Vector way = near == null ? forward() : near.getLocation().subtract(at()).toVector().setY(0);
        Hall lamps = hall != null ? hall : new Hall(number("lamps"), now());
        List<V> places = new ArrayList<>();
        for (int i = 0; i < LAMPS; i++) places.add(lamps.at(i));
        V king = VisualStage.v(at()).sub(VisualStage.v(center())), look = way.lengthSquared() < .01 ? facing() : VisualStage.v(way).unit();
        show("homecoming", center(), NORTH, new Homecoming(king, look, kit.turn()));
        show("lights", center(), NORTH, new Lights(king, look, places, words("names")));
        return Homecoming.TICKS;
    }
    /** First the crown has to stand still. */
    @Override protected int lastWords() { return Homecoming.ASKS; }
    @Override protected void opened() {
        kit.spine.rest(KNEELING);
        kit.sword.rest(PROPPED);
        kit.both = true;
        kit.nod = .9;
        kit.speed = 0;
    }
    @Override protected void closed() {
        stand();
        if (phase() != 3) return;
        // The dark takes the names back.
        named = 0;
        guard(number("veil"));
        for (int i = 0; i < LAMPS; i++) { hall.flames[i] = Flame.OUT; hall.since[i] = now(); }
    }
    private void stand() {
        kit.spine.rest(phase() == 4 ? BOWED : STANDING);
        kit.sword.rest(phase() == 4 ? GUARDED : DRAGGED);
        kit.both = false;
        kit.nod = 0;
        kit.speed = 6;
        kit.rushing = false;
    }
    @Override protected String weakness() { return named >= LAMPS ? "lamps_lit" : "opening"; }
    @Override protected double signHeight() { return 4.7; }
    @Override protected double signRadius() { return 2.2; }
    @Override protected void stalk(Player prey) {
        if (phase() == 4) turn(prey.getLocation(), 2);
        else walk(prey.getLocation(), 3.6, .8);
    }
    @Override protected void tick() {
        Location at = at();
        if (before != null) kit.walked += Math.min(.6, Math.hypot(at.getX() - before.getX(), at.getZ() - before.getZ()));
        before = at;
        if (phase() == 3 && hall != null && !isOpen()) touch();
        // They go out one by one, also when he is struck hard.
        if (phase() == 4 && now() % 3 == 0 && kit.whole > Math.ceil(health() / .1 * PIECES)) {
            V piece = crown(BOWED).add(VfxMath.polar(.92, kit.angle(--kit.whole), 0));
            show("snap" + kit.whole, at.clone().add(0, piece.y(), 0), forward(), new Snap());
            kit.spine.play(to(3, BACKWARD), to(6, BACKWARD));
        }
    }

    // ---- the pieces of the crown

    /** A piece falls down and can be broken for a while. */
    private void loosen(int piece, Location to, double height, boolean lit) {
        if (loose != null || isOpen()) return;
        Location at = combat.floor(arena.inside(to, 2.5));
        int ticks = (int) (number("fallen") * 20);
        kit.away[piece] = true;
        fallenPiece = piece;
        fallen = fixture("fallen", at, forward(), anchor -> new Fallen(anchor, piece, new V(0, height, 0), lit, ticks + 20));
        Spot mine = loose = spot(at, 1.3, 1.5).tough(number("tough")).onHit((by, share) -> sound(at, "block.netherite_block.hit", 1, 1.4)).onBreak((by, share) -> crack(at));
        scene().later(ticks, () -> { if (loose == mine) drop(); });
    }
    /** It flies home when nobody has broken it. */
    private void drop() {
        if (loose == null) return;
        loose.remove();
        loose = null;
        fallen.end();
        kit.away[fallenPiece] = false;
    }
    private void crack(Location at) {
        int piece = fallenPiece;
        drop();
        kit.broken[piece] = true;
        show("broken", at, NORTH, new Broken(piece));
        if (++broken % (int) number("pieces") == 0) { open((int) (number("open") * 20)); return; }
        kit.spine.play(to(4, BOWED), to(16, BOWED));
        say("piece");
    }

    // ---- a king with a sword

    private Act cleave(Attack attack, Player prey) {
        int w = attack.windup;
        kit.sword.play(to(w - 6, swung(-135)), snap(w - 2, swung(-60)), to(w, swung(20)), to(w + 4, swung(95)), to(w + 14, swung(105)));
        kit.spine.play(to(w - 6, BACKWARD), snap(w, BOWED), to(w + 12, BOWED));
        Act act = strike(attack, cone(CLEAVE, WIDE), player -> shove(player, at(), .6)).later(w + 14, () -> {});
        show(act, "cleave", at(), forward(), new Cleave(w, CLEAVE, WIDE));
        return act;
    }
    private Act verdict(Attack attack, Player prey) {
        int w = attack.windup;
        kit.both = true;
        kit.sword.play(to(w - 5, RAISED), snap(w - 2, OVER), to(w, STRUCK), to(w + 16, STRUCK));
        kit.spine.play(to(w - 5, BACKWARD), snap(w, LEANING), to(w + 14, LEANING));
        Act act = strike(attack, lane(at(), forward(), VERDICT, CRACK), player -> shove(player, at(), .4)).later(w + 18, () -> {});
        show(act, "verdict", at(), forward(), new Verdict(w, VERDICT, CRACK));
        return act.onEnd(done -> kit.both = isOpen());
    }
    /** Five pieces fly out and home. The one in the middle falls on its way back. */
    private Act blades(Attack attack, Player prey) {
        Location from = at();
        double[] ways = new double[5];
        int[] pieces = new int[5];
        int first = random.nextInt(PIECES);
        double length = 13;
        for (int i = 0; i < ways.length; i++) {
            ways[i] = Math.toRadians((i - 2) * 33);
            pieces[i] = (first + i * 2) % PIECES;
            length = Math.min(length, arena.toRim(from, bukkit(VfxMath.rotate(facing(), V.UP, ways[i]))));
        }
        // Somebody has to be able to walk to the one that falls.
        var fan = new Fan(attack.windup, ways, Math.max(length, Fan.FALL + 1.5), pieces);
        var frame = VfxMath.Frame.facing(VisualStage.v(from), facing(), 0);
        for (int piece : pieces) kit.away[piece] = true;
        int strike = attack.windup;
        kit.left.play(to(strike - 6, CALLING), snap(strike, COMMANDING), to(strike + Fan.OUT, COMMANDING), to(strike + Fan.OUT + Fan.HOLD, CALLING), to(strike + Fan.FLIGHT, CALLING));
        Act act = act();
        show(act, "blades", from, forward(), fan);
        Location lies = from.clone().add(forward().multiply(Fan.FALL));
        return moving(act, strike, Fan.FLIGHT, i -> (x, z) -> { V at = frame.local(new V(x, from.getY(), z)); return fan.covers(i, at.x(), at.z()); }, attack.k, ONLY).onEnd(done -> {
            for (int piece : pieces) kit.away[piece] = false;
            if (done) loosen(pieces[2], lies, .9, false);
        });
    }

    // ---- what the crown remembers

    /** He lifts his hand, and one piece burns. When the lesson is over it falls down beside him. */
    private Act remember(Act act, int people, int windup, Player prey) {
        kit.lit = people;
        kit.spread = 1.35;
        kit.left.play(to(10, CALLING), to(windup - 4, CALLING), snap(windup, COMMANDING), to(windup + 12, COMMANDING));
        sound(at(), "block.amethyst_block.resonate", 1, .7);
        return act.onEnd(done -> {
            kit.lit = -1;
            kit.spread = 1;
            if (done) tire(people, prey);
        });
    }
    private void tire(int people, Player prey) {
        if (phase() != 2) return;
        Vector way = prey.getLocation().subtract(at()).toVector().setY(0);
        if (way.lengthSquared() < .01) way = forward();
        loosen(people, at().add(way.normalize().multiply(4)), 4.5, true);
    }
    private Act stone(Attack attack, Player prey) {
        Act act = act();
        Vector way = bukkit(VfxMath.polar(1, random.nextDouble(Math.PI * 2), 0));
        Location start = prey.getLocation().add(way.clone().multiply(.2 - arena.toRim(prey.getLocation(), way.clone().multiply(-1))));
        start.setY(arena.floor());
        double length = roll(act, start, way, attack, attack.windup, true);
        Location end = start.clone().add(way.clone().multiply(length));
        act.later(attack.windup + Stone.ticks(length), () -> {
            Player next = nearest(center());
            Vector back = (next == null ? center() : next.getLocation()).subtract(end).toVector().setY(0);
            if (back.lengthSquared() < 1) back = way.clone().multiply(-1);
            roll(act, end, back.normalize(), attack, TURN_BACK, false);
        });
        return remember(act, HALFLING, attack.windup, prey);
    }
    private double roll(Act act, Location from, Vector way, Attack attack, int windup, boolean first) {
        double length = Math.max(6, arena.toRim(from, way) - .5);
        show(act, first ? "stone" : "stone-back", from.clone().add(way.clone().multiply(length / 2)), way, new Stone(windup, length, first));
        moving(act, windup, Stone.ticks(length), i -> circle(from.clone().add(way.clone().multiply(Stone.along(i, length))), Stone.RADIUS)::covers, attack.k, player -> shove(player, from, .7));
        return length;
    }
    private interface Local { boolean covers(int tick, double x, double z); }
    /** A lesson of the whole hall, given in places local to its middle. */
    private void lesson(Act act, int windup, int ticks, Local where, double k, Consumer<Player> also) {
        Location middle = center();
        moving(act, windup, ticks, i -> (x, z) -> where.covers(i, x - middle.getX(), z - middle.getZ()), k, also);
    }
    private Act years(Attack attack, Player prey) {
        var years = new Years(room, attack.windup, (int) (number("beat") * 20));
        Act act = act();
        show(act, "years", center(), NORTH, years);
        lesson(act, attack.windup, 1, (i, x, z) -> years.covers(0, x, z), attack.k, player -> combat.slow(player, .3, 20));
        lesson(act, attack.windup + years.gap(), 1, (i, x, z) -> years.covers(1, x, z), attack.k, player -> combat.slow(player, .3, 20));
        return remember(act, ELF, attack.windup, prey);
    }
    private Act toll(Attack attack, Player prey) {
        Location at = prey.getLocation();
        double side = random.nextBoolean() ? 1 : -1, gap = Math.atan2(at.getX() - center().getX(), at.getZ() - center().getZ()) + side * .95;
        var toll = new Toll(room, attack.windup, 42, new double[]{gap, gap + side * .9});
        Act act = act();
        show(act, "toll", center(), NORTH, toll);
        for (int wave = 0; wave < 2; wave++) {
            int mine = wave;
            lesson(act, attack.windup + wave * toll.apart(), toll.ticks(), (i, x, z) -> toll.covers(mine, i, x, z), attack.k, player -> combat.slow(player, .3, 25));
        }
        return remember(act, DWARF, attack.windup, prey);
    }
    private Act doors(Attack attack, Player prey) {
        Vector way = bukkit(VfxMath.polar(1, random.nextDouble(Math.PI * 2), 0));
        var frame = VfxMath.Frame.facing(VisualStage.v(center()), VisualStage.v(way), 0);
        var doors = new Doors(room, attack.windup, new boolean[Doors.count(room)]);
        // Somebody alone finds one open door, a little to the side. Nobody has to run through half the hall.
        for (Player player : some(8)) {
            double x = frame.local(VisualStage.v(player.getLocation())).x();
            if (doors.nearest(x) < 5.5) continue;
            double goal = Math.clamp(x + (random.nextBoolean() ? 1 : -1) * Doors.WIDTH, -room * .55, room * .55);
            doors.open()[doors.door(goal)] = true;
        }
        Act act = act();
        show(act, "doors", center(), way, doors);
        moving(act, attack.windup, doors.ticks(), i -> (x, z) -> { V at = frame.local(new V(x, arena.floor(), z)); return doors.covers(i, at.x(), at.z()); }, attack.k, player -> combat.slow(player, .4, 25));
        return remember(act, UNDEAD, attack.windup, prey);
    }
    /** Across the hall, and back to where somebody is now. */
    private Act horns(Attack attack, Player prey) {
        kit.lit = ORC;
        kit.sword.play(to(attack.windup - 4, LEVELLED), to(attack.windup + 40, LEVELLED));
        return run(attack, prey, () -> {
            Player next = nearest(at());
            run(attack, next == null ? prey : next, () -> { kit.lit = -1; sound(at(), "block.anvil.land", .7, .6); tire(ORC, prey); });
        });
    }
    private Act run(Attack attack, Player prey, Runnable then) {
        face(prey.getLocation());
        sound(at(), "entity.ravager.roar", .8, .5);
        kit.spine.play(to(attack.windup - 3, BACKWARD));
        Act act = charge(attack, forward(), 28, 36, 1.5, player -> shove(player, at(), 1), () -> { kit.rushing = false; then.run(); });
        return act.later(attack.windup, () -> { kit.rushing = true; sound(at(), "entity.ravager.attack", 1, .5); });
    }
    private Act gold(Attack attack, Player prey) {
        var melt = new Melt(room, attack.windup, 64, random.nextDouble(Math.PI * 2), random.nextBoolean() ? 1 : -1);
        Act act = act();
        show(act, "gold", center(), NORTH, melt);
        lesson(act, attack.windup, melt.ticks(), melt::covers, attack.k, player -> burn(player, .4, 40));
        return remember(act, DRAGON, attack.windup, prey);
    }
    /** Three times, one beat apart, through wherever somebody stands at that moment. */
    private Act spears(Attack attack, Player prey) {
        Act act = act();
        double length = 16, width = 1.9;
        for (int i = 0; i < 3; i++) act.later(1 + i * 16, () -> {
            for (Player player : some(many(1, 2))) {
                Vector way = bukkit(VfxMath.polar(1, random.nextDouble(Math.PI * 2), 0));
                Location from = player.getLocation().add(way.clone().multiply(-length / 2));
                from.setY(arena.floor());
                var lane = lane(from, way, length, width);
                show(act, "spears", from, way, new Spears(attack.windup, length, width));
                moving(act, attack.windup, 1, tick -> lane::covers, attack.k, ONLY);
            }
        });
        act.later(40 + attack.windup, () -> {});
        return remember(act, HUMAN, attack.windup, prey);
    }

    // ---- thirteen lamps

    private void touch() {
        for (int i = 0; i < LAMPS && !isOpen(); i++) {
            var circle = around(i);
            if (hall.flames[i] == Flame.OUT && fighters().stream().anyMatch(player -> circle.covers(player.getLocation().getX(), player.getLocation().getZ()))) light(i);
        }
    }
    private void light(int lamp) {
        List<String> names = words("names");
        hall.flames[lamp] = Flame.LIT;
        hall.since[lamp] = now();
        hall.order[lamp] = named;
        hall.names[lamp] = named < names.size() ? names.get(named) : null;
        double share = ++named / (double) LAMPS;
        kit.speed = 6 * (1 - share * .85);
        guard(number("veil") + (1 - number("veil")) * share);
        if (named == LAMPS) open((int) (number("still") * 20));
    }
    /** Nothing but a lamp keeps it away, and the same lamp does not do so twice in a row. */
    private Act dark(Attack attack, Player prey) {
        List<Shape.Circle> safe = new ArrayList<>();
        for (int i = 0; i < LAMPS; i++) if (hall.flames[i] != Flame.EMBER) safe.add(around(i));
        int strike = attack.windup;
        hall.dark = true;
        kit.both = true;
        kit.sword.play(to(14, GUARDED), to(strike - 6, GUARDED), snap(strike, PLANTED), to(strike + 18, PLANTED));
        kit.spine.play(to(strike - 6, BACKWARD), snap(strike, BOWED), to(strike + 18, BOWED));
        Act act = act();
        show(act, "dark", center(), NORTH, new Dark(strike, room));
        flood(act, safe, strike, attack.k, ONLY, false);
        act.later(strike, () -> {
            for (int i = 0; i < LAMPS; i++) {
                var circle = around(i);
                boolean used = fighters().stream().anyMatch(player -> circle.covers(player.getLocation().getX(), player.getLocation().getZ()));
                if (hall.flames[i] == Flame.EMBER) { hall.flames[i] = Flame.LIT; hall.since[i] = now() - 100; }
                else if (used) { hall.flames[i] = Flame.EMBER; hall.since[i] = now(); }
            }
        });
        return act.later(strike + 20, () -> {}).onEnd(done -> { hall.dark = false; kit.both = isOpen(); });
    }
    private Shape.Circle around(int lamp) { V at = hall.at(lamp); return circle(center().add(at.x(), 0, at.z()), number("glow")); }

    // ---- who he was

    private Act ward(Attack attack, Player prey) {
        kit.both = true;
        kit.spine.play(to(attack.windup - 4, STANDING), to(attack.windup + 10, STANDING));
        Act act = strike(attack, circle(at(), WARD), player -> shove(player, at(), 1.1)).later(attack.windup + 12, () -> {});
        show(act, "ward", at(), forward(), new Ward(attack.windup, WARD));
        return act.onEnd(done -> kit.both = isOpen());
    }
    private Act rain(Attack attack, Player prey) {
        kit.left.play(to(10, TO_FACE), to(attack.windup + 6, TO_FACE));
        Act act = act();
        List<V> places = new ArrayList<>();
        int count = many(2, 4);
        List<Player> people = some(count);
        for (int i = 0; i < count; i++) {
            Location at = combat.floor(arena.inside(i < people.size() ? people.get(i).getLocation() : prey.getLocation().add(random.nextDouble(-4, 4), 0, random.nextDouble(-4, 4)), 1));
            places.add(VisualStage.v(at).sub(VisualStage.v(center())));
            var circle = circle(at, RAIN);
            moving(act, attack.windup, 1, tick -> circle::covers, attack.k, ONLY);
        }
        show(act, "rain", center(), NORTH, new Rain(places, RAIN, attack.windup));
        return act.later(attack.windup + 8, () -> {});
    }
}
