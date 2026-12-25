package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * The ring of stones that remembers. An old golem hums the names of the peoples, always in the same order, the stones
 * answer, and whoever listens strikes them in that order. After the twelfth he stops, and one more tone comes from the
 * place in the ring where no stone stands.
 */
public final class Melody extends Play {
    public static final List<String> STAGES = List.of("names", "gap");
    static final int PEOPLES = 12;
    static final double RADIUS = 10;
    static final V CENTER = new V(-324.5, 92, -479.5);
    /** In the east, where nothing stands between it and him. */
    private static final double EAST = Math.PI / 2;
    static final V GAP = VfxMath.polar(RADIUS, EAST, 0);
    private static final String GOLEM = "golemelder";
    /** How many names he hums at a time. Together they are all twelve. */
    private static final int[] ROWS = {3, 4, 5};
    private static final int BEAT = 16, SLOWER = 7, PAUSE = 44, IDLE = 260, PATIENCE = 3, CALL = 46, LEAD = 400, POINT = 800;

    /** An instrument for every people, all in one scale, so that any order of them is a tune. */
    private enum Tone {
        HUMAN("harp", 12), ELF("flute", 16), ORC("bass", 14), DWARF("iron_xylophone", 7), UNDEAD("chime", 0), DEMON("guitar", 9), ANGEL("bell", 2), DRAGONKIN("cow_bell", 4),
        BEASTKIN("banjo", 14), DARK_ELF("pling", 19), HALFLING("xylophone", 9), GOLEM("didgeridoo", 19);
        final String sound;
        final double pitch;
        /** @param key half tones above the lowest one a note block has */
        Tone(String instrument, int key) { sound = "block.note_block." + instrument; pitch = .5 * Math.pow(2, key / 12.0); }
    }
    static final class Stone {
        final V at;
        /** Ticks of the scene at which it last sang. */
        int sung = -1000;
        /** Its name has been said today, so it keeps a little light. */
        boolean known;
        Stone(V at) { this.at = at; }
    }
    static final class Circle {
        final List<Stone> stones = new ArrayList<>();
        List<String> names = List.of();
        /** When somebody struck a wrong one, when the empty place last sang, and when everything went out. */
        int wrong = -1000, called = -1000, over = -1;
        /** The stone that shows itself to somebody who does not get on, or -1; 12 is the empty place. */
        int help = -1;
    }
    private final Circle circle = new Circle();

    public Melody(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Names(), new Gap()); }
    @Override protected void open() {
        List<Integer> places = new ArrayList<>();
        for (int i = 1; i <= PEOPLES; i++) places.add(i);
        Collections.shuffle(places, new Random(dice.nextLong()));
        for (int place : places) circle.stones.add(new Stone(VfxMath.polar(RADIUS, EAST + Math.PI * 2 * place / (PEOPLES + 1), 0)));
        circle.names = lines("names");
        live("stones", spot(V.ZERO), (age, canvas) -> MelodyVfx.stones(canvas, circle, age));
        live("grass", spot(GAP), (age, canvas) -> MelodyVfx.grass(canvas, circle, age));
    }
    private Location spot(V local) { V at = CENTER.add(local); return at(at.x(), at.y(), at.z()); }
    private Location golem() { return crown.data().npcs().get(GOLEM).at().in(world); }
    private void speak(String key) { voice(crown.data().npcs().get(GOLEM).name(), key); }
    private void sing(int people, double volume) {
        Stone stone = circle.stones.get(people);
        Tone tone = Tone.values()[people];
        stone.sung = age();
        sound(spot(stone.at), tone.sound, volume, tone.pitch);
        flash("song", spot(stone.at), new MelodyVfx.Song(people));
    }
    private void call(double volume) {
        circle.called = age();
        sound(spot(GAP), "block.note_block.flute", volume, .5);
        sound(spot(GAP), "block.amethyst_block.resonate", volume, .6);
    }
    private abstract class Listening extends Stage {
        Listening(String id) { super(id); }
        void lay() {
            for (int i = 0; i < PEOPLES; i++) box("stone", i, spot(circle.stones.get(i).at), 1.3, 2.2);
            box("grass", spot(GAP), 1.5, 2);
        }
    }

    private final class Names extends Listening {
        private int row, first, step, mistakes, repeats, waiting;
        private boolean humming = true;
        Names() { super("names"); }
        @Override protected void begin() {
            lay();
            circle.stones.forEach(stone -> stone.known = false);
            tally(0, PEOPLES + 1);
            after(60, this::hum);
        }
        /** He says a row of names, and every stone answers to its own. */
        private void hum() {
            humming = true;
            int beat = BEAT + SLOWER * Math.min(PATIENCE, mistakes + repeats);
            for (int i = 0; i < ROWS[row]; i++) {
                int people = first + i;
                after(1 + i * beat, () -> {
                    sing(people, 1);
                    sound(golem(), "block.note_block.basedrum", .5, .6);
                    hint("name", circle.names.get(people));
                });
            }
            after(ROWS[row] * beat + 8, () -> { humming = false; waiting = age(); hint("turn"); });
        }
        @Override protected void tick() {
            circle.help = humming || mistakes + repeats < PATIENCE ? -1 : first + step;
            if (humming || age() - waiting < IDLE) return;
            repeats++;
            speak("again");
            humming = true;
            after(PAUSE / 2, this::hum);
        }
        @Override protected void touch(Player who, Box box) {
            if (box.name().equals("grass")) { hint(who, "grass"); return; }
            if (humming) { hint(who, "listen"); return; }
            waiting = age();
            int people = box.number();
            sing(people, .9);
            // One that has answered already may be struck again, and two people may strike the same one.
            if (people < first + step) return;
            if (people == first + step) right(); else wrong();
        }
        private void right() {
            circle.stones.get(first + step).known = true;
            hint("name", circle.names.get(first + step));
            step++;
            tally(first + step, PEOPLES + 1);
            if (step < ROWS[row]) return;
            humming = true;
            first += step;
            step = mistakes = repeats = 0;
            row++;
            speak("row_" + row);
            after(row < ROWS.length ? PAUSE + 20 : PAUSE, row < ROWS.length ? this::hum : Melody.this::next);
        }
        private void wrong() {
            humming = true;
            mistakes++;
            for (int i = first; i < first + step; i++) circle.stones.get(i).known = false;
            step = 0;
            tally(first, PEOPLES + 1);
            circle.wrong = Melody.this.age();
            sound(spot(V.ZERO), "block.note_block.didgeridoo", 1, .5);
            sound(spot(V.ZERO), "block.grindstone.use", .5, .5);
            speak("wrong");
            after(PAUSE, this::hum);
        }
    }

    private final class Gap extends Listening {
        private boolean found;
        Gap() { super("gap"); }
        @Override protected void begin() {
            lay();
            circle.help = -1;
            circle.stones.forEach(stone -> stone.known = true);
            tally(PEOPLES, PEOPLES + 1);
        }
        @Override protected void tick() {
            if (found) return;
            if (age() % CALL == 0) call(1);
            if (age() >= POINT) circle.help = PEOPLES;
        }
        @Override protected void touch(Player who, Box box) {
            if (found) return;
            if (box.name().equals("stone")) { sing(box.number(), .6); hint(who, "known", circle.names.get(box.number())); return; }
            answer();
        }
        /** A bow is an answer as well. */
        @Override protected void bow(Player who) { if (!found && who.getLocation().distance(spot(GAP)) < 2.2) answer(); }
        /** For one breath they are thirteen. */
        private void answer() {
            found = true;
            circle.help = -1;
            circle.called = -1000;
            tally(PEOPLES + 1, PEOPLES + 1);
            unbox("stone");
            unbox("grass");
            flash("thirteenth", spot(GAP), new MelodyVfx.Thirteenth(GAP.mul(-1).unit(), circle.stones.stream().map(stone -> stone.at.sub(GAP)).toList()));
            flash("elders", spot(V.ZERO), new MelodyVfx.Elders());
            for (int i = 0; i < PEOPLES; i++) { int people = i; after(MelodyVfx.RISE + i * 2, () -> sing(people, .7)); }
            after(MelodyVfx.CHORD, () -> { for (int i = 0; i < PEOPLES; i++) { circle.stones.get(i).sung = Melody.this.age(); if (i % 2 == 0) sound(spot(circle.stones.get(i).at), Tone.values()[i].sound, .8, Tone.values()[i].pitch); } });
            after(MelodyVfx.BREAK, () -> circle.over = Melody.this.age());
            after(MelodyVfx.BREAK + 50, Melody.this::next);
        }
        @Override protected Location goal(Player who) { return age() >= LEAD ? spot(GAP) : null; }
    }
}
