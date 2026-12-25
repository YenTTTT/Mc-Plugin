package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * The hall with twelve thrones and a floor that was drawn for thirteen. Whoever stops before a throne hears the king of that
 * people say what an ancestor did. Every confession is one stroke of a bell and one point of a star of light on the floor.
 * Its thirteenth point lies where no throne stands, and closes when somebody kneels there.
 */
public final class Thrones extends Play {
    public static final List<String> STAGES = List.of("voices", "gap");
    /** In the order of the seats, clockwise from the empty one in the north. In the file each has: who speaks, the name of the ancestor, and two lines. */
    static final List<String> PEOPLES = List.of("human", "elf", "orc", "dwarf", "undead", "demon", "angel", "dragon", "beast", "darkelf", "halfling", "golem");
    static final int SEATS = 13;
    static final double FLOOR = 69, STEP = Math.PI * 2 / SEATS;
    private static final double BEFORE = 14.4, REACH = 2.1, GAP = 15.4, KNEEL = 3;
    private static final int LISTEN = 24, DEED = 42, SPEECH = 90, LONG_AGO = 10_000;
    private static final double LOWEST = .5, NOTE = .045;

    static final class Throne {
        /** 1 to 12. */
        final int number;
        final Hold hold;
        String ancestor = "";
        /** Age of the scene at which its king began to speak. */
        int spoken = -1;
        boolean near;
        Throne(int number, Hold hold) { this.number = number; this.hold = hold; }
    }
    private final List<Throne> thrones = new ArrayList<>();
    /** Age of the scene at which somebody knelt, or -1. */
    int knelt = -1;

    public Thrones(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Voices(), new Gap()); }
    /** A place in the hall. The seats are counted clockwise from the north, 0 is the empty one. */
    static V seat(double number, double radius, double height) { return VfxMath.polar(radius, Math.PI - number * STEP, height); }
    private Location spot(double number, double radius) { V at = seat(number, radius, 0); return at(at.x() + .5, FLOOR, at.z() + .5); }

    @Override protected void open() {
        for (int i = 1; i <= PEOPLES.size(); i++) {
            var throne = new Throne(i, new Hold(spot(i, BEFORE), REACH, LISTEN));
            throne.ancestor = lines(PEOPLES.get(i - 1)).get(1);
            thrones.add(throne);
        }
        Location middle = at(.5, FLOOR, .5);
        for (int i = 0; i < 4; i++) live("kings_" + i, middle, ThronesVfx.kings(thrones.subList(i * 3, i * 3 + 3), this));
        live("seal", middle, ThronesVfx.seal(thrones, this));
    }

    private final class Voices extends Stage {
        private int last;
        Voices() { super("voices"); }
        @Override protected void begin() { tally(0, thrones.size()); }
        @Override protected void tick() {
            for (Throne throne : thrones) {
                if (throne.spoken >= 0) continue;
                throne.near = people().stream().anyMatch(player -> player.getLocation().distance(throne.hold.at()) < 9);
                if (throne.hold.tick(people())) speak(throne);
            }
            if (done() == all() && age() > last + SPEECH) next();
        }
        private void speak(Throne throne) {
            throne.spoken = Thrones.this.age();
            last = age();
            Location seat = spot(throne.number, 17.4);
            var said = lines(PEOPLES.get(throne.number - 1));
            int strokes = done() + 1;
            tally(strokes, all());
            sound(seat, "block.bell.use", .7, LOWEST + NOTE * strokes);
            sound(seat, "block.amethyst_block.resonate", .8, .6);
            voice(said.getFirst(), "says", said.get(2));
            after(DEED, () -> { voice(said.getFirst(), "says", said.get(3)); sound(seat, "block.amethyst_block.chime", .6, .5); });
            if (strokes == thrones.size() / 2) after(SPEECH, () -> say("half"));
        }
        @Override protected Location goal(Player who) {
            Location here = who.getLocation();
            return thrones.stream().filter(throne -> throne.spoken < 0).map(throne -> throne.hold.at()).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null);
        }
    }

    private final class Gap extends Stage {
        Gap() { super("gap"); }
        private final Location place = spot(0, GAP);
        @Override protected void begin() {
            for (Throne throne : thrones) if (throne.spoken < 0) throne.spoken = -LONG_AGO;
            tally(0, 1);
        }
        @Override protected void tick() {
            if (knelt < 0 && age() % 30 == 0) for (Player player : people()) if (before(player)) hint(player, "kneel");
        }
        private boolean before(Player player) { return player.getLocation().distance(place) < KNEEL; }
        @Override protected void bow(Player who) {
            if (knelt >= 0 || !before(who)) return;
            knelt = Thrones.this.age();
            tally(1, 1);
            say("knelt");
            sound(place, "block.respawn_anchor.charge", .5, .5);
            after(ThronesVfx.CLOSED, () -> { bell(); say("thirteenth"); });
            for (Throne throne : thrones) after(ThronesVfx.rises(throne.number), () -> sound(throne.hold.at(), "block.amethyst_block.chime", .7, .6 + .05 * throne.number));
            after(ThronesVfx.BOW, () -> { say("bowed"); sound(place, "item.armor.equip_generic", 1, .5); });
            for (int t = ThronesVfx.TURN; t < ThronesVfx.SINK; t += 8) after(t, () -> sound(at(.5, FLOOR, .5), "block.grindstone.use", .5, .5));
            for (int ring = 0; ring < 3; ring++) after(ThronesVfx.SINK + ring * ThronesVfx.APART, () -> sound(at(.5, FLOOR, .5), "block.vault.open_shutter", 1, .5));
            after(ThronesVfx.OPEN, () -> sound(at(.5, FLOOR, .5), "block.beacon.activate", .6, .5));
            after(ThronesVfx.OPEN + 30, Thrones.this::next);
        }
        /** The one the dwarves never wanted to hear. */
        private void bell() {
            sound(place, "block.bell.use", 1, .5);
            sound(place, "block.bell.resonate", 1, .5);
            sound(place, "block.beacon.power_select", .5, .5);
        }
        @Override protected Location goal(Player who) { return place; }
    }
}
