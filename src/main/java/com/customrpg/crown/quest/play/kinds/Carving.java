package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * The empty stone before the last throne. A ring of light closes around a chisel, and whoever strikes when it gets there cuts
 * the next strokes of three characters. Nothing can go wrong, it only takes as long as it takes. Then somebody reads it out.
 */
public final class Carving extends Play {
    public static final List<String> STAGES = List.of("stone", "name");
    /** Where the stone stands: the middle of its foot, on the side one looks at. */
    private static final double[] STONE = {.5, -31, -67.6};
    /** Good strikes somebody alone needs, and how many more for everybody who helps. */
    private static final int STRIKES = 10, HELP = 3;
    /** One round: the ring closes, waits a moment, and begins anew. */
    static final int CLOSE = 28, ROUND = 44, FIRST = 50;
    private static final int COUNT = 7, WINDOW = 6, EASIER = 3, READ = 40, AGAIN = 100, ANSWER = 150, LEAVE = 215;

    /** Strokes that are cut, out of all there are; grows by whole strikes. */
    double cut;
    /** Whole strokes that had been cut before the last strike. */
    int last;
    /** Age of the scene at which the present round began, of the last good strike, of the last bad one, and at which the name was read. */
    int round, struck = -100, missed = -100, read = -1;

    public Carving(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Stone(), new Name()); }
    /** Ticks since the present round began. */
    int beat() { return age() - round; }
    private Location stone() { return at(STONE[0], STONE[1], STONE[2]); }
    @Override protected void open() { live("stone", stone(), CarvingVfx.stone(this)); }

    private final class Stone extends Stage {
        /** Everybody has one try in a round. */
        private final Set<Player> tried = new HashSet<>();
        private int misses, letters;
        Stone() { super("stone"); }
        @Override protected void begin() {
            box("stone", stone().add(0, 0, -.2), 2.3, 3.9);
            round = Carving.this.age() + FIRST;
            tally(0, CarvingVfx.LETTERS);
        }
        /** Three beats and the stroke, for those who listen better than they see. */
        @Override protected void tick() {
            int t = beat();
            if (t > 0 && t <= CLOSE && t % COUNT == 0) sound(stone(), t < CLOSE ? "block.note_block.hat" : "block.amethyst_block.chime", t < CLOSE ? .35 : .8, t < CLOSE ? .8 + .1 * t / COUNT : 1.4);
            if (t < ROUND) return;
            round = Carving.this.age();
            tried.clear();
        }
        @Override protected void touch(Player who, Box box) {
            int t = beat();
            if (t < 0 || letters == CarvingVfx.LETTERS || !tried.add(who)) return;
            // Whoever finds the beat hard gets a longer one.
            if (Math.abs(t - CLOSE) > WINDOW + EASIER * misses) { miss(who); return; }
            misses = 0;
            int all = CarvingVfx.strokes(), needed = Math.min(all, STRIKES + HELP * (people().size() - 1));
            // Of several strikes in one round, all are drawn from where the first one began.
            if (Carving.this.age() - struck > ROUND / 2) last = (int) cut;
            struck = Carving.this.age();
            cut = Math.min(all, cut + all / (double) needed + 1e-9);
            sound(stone(), "block.stone.break", 1, .8);
            sound(stone(), "block.anvil.use", .25, 1.8);
            flash("chip", CarvingVfx.tip(stone(), cut), new CarvingVfx.Chip());
            int now = CarvingVfx.finished(cut);
            for (; letters < now; letters++) letter(letters + 1);
            tally(letters, CarvingVfx.LETTERS);
            progress();
        }
        private void miss(Player who) {
            missed = Carving.this.age();
            sound(stone(), "block.chain.hit", .8, 1.6);
            flash("spark", CarvingVfx.tip(stone(), cut), new CarvingVfx.Spark());
            if (misses++ % 2 == 0) voice(text("elder"), "kind"); else hint(who, "ring");
        }
        private void letter(int number) {
            sound(stone(), "block.bell.use", .7, .8 + .1 * number);
            if (number < CarvingVfx.LETTERS) after(14, () -> voice(text("elder"), "letter_" + number)); else after(50, Carving.this::next);
        }
        @Override protected Location goal(Player who) { return stone().add(0, 0, 1.6); }
    }

    /** Nobody has to do anything any more. */
    private final class Name extends Stage {
        Name() { super("name"); }
        @Override protected void begin() {
            cut = last = CarvingVfx.strokes();
            tally(0, 1);
            after(READ, () -> {
                read = Carving.this.age();
                voice(text("elder"), "reads");
                title("lost", CarvingVfx.COLD);
                sound(stone(), "block.bell.use", 1, .6);
                sound(stone(), "block.bell.resonate", 1, .6);
                live("hall", at(.5, -30, -46), CarvingVfx.hall(Carving.this));
                live("city", at(.5, -30, 0), CarvingVfx.city(Carving.this));
                for (int row = 0; row < CarvingVfx.ROWS; row++) {
                    double z = CarvingVfx.row(row);
                    float pitch = .55f + .08f * row;
                    after(CarvingVfx.reaches(z), () -> { sound(at(.5, -30, z), "block.lantern.place", 1, .7); sound(at(.5, -30, z), "block.amethyst_block.chime", 1, pitch); });
                }
            });
            after(AGAIN, () -> voice(text("elder"), "again"));
            after(ANSWER, () -> { say("answer"); sound(stone(), "ambient.soul_sand_valley.additions", .5, .8); });
            after(LEAVE, () -> { tally(1, 1); Carving.this.next(); });
        }
        @Override protected Location goal(Player who) { return stone().add(0, 0, 3); }
    }
}
