package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Twelve dead kings who boast in the dark. One finds out who is speaking, walks to his tomb and bows; whoever bows to the
 * wrong one has insulted him. The last voice asks for the tomb without a name, and then all candles go out.
 */
public final class Riddles extends Play {
    public static final List<String> STAGES = List.of("riddles", "thirteenth");
    /** In the order of the tombs: one left, one right, from the door to the end of the hall. */
    private static final List<String> PEOPLES = List.of("human", "elf", "orc", "dwarf", "undead", "demon", "angel", "dragonkin", "beastkin", "dark_elf", "halfling", "golem");
    static final double FLOOR = 46, LEFT = -461, RIGHT = -444;
    static final V MIDDLE = new V(-452.5, FLOOR, -12), LAST = new V(-452.5, FLOOR, 5.5);
    static final int ROWS = 13, ROW = 7, HUSH = 26, FLIGHT = 34;
    private static final double REACH = 2.7;
    private static final int ASKED = 4, GUARDS = 3, PLAIN = 560, SHOWN = 1150, SEARCH = 420, DARK = 90, OPEN = 40, HERALD = 150;

    static final class Tomb {
        final int people;
        /** Middle of the tomb on the floor, and the direction in which its sign stands. */
        final V at, front;
        int lit = -1000;
        Tomb(int people) {
            this.people = people;
            boolean left = people % 2 == 0;
            at = new V(left ? LEFT : RIGHT, FLOOR, people / 2 * 5 - 24.5);
            front = new V(left ? 1 : -1, 0, 0);
        }
        /** Where one stands to bow. */
        V before() { return at.add(front.mul(3.4)); }
    }
    static final class Hall {
        /** When a voice last spoke, when all candles went out, when they came back, when the last tomb was opened. */
        int spoke = -1000, out = -1, back = -1, opened = -1;
        boolean asking;
        /** The tomb that shows itself after a long time, or null, and those before which somebody stands. */
        Tomb shown;
        final Set<Tomb> visited = new HashSet<>();
    }
    private final List<Tomb> tombs = new ArrayList<>();
    private final Hall hall = new Hall();
    private List<String> names = List.of();

    public Riddles(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Boasts(), new Nameless()); }
    @Override protected void open() {
        for (int i = 0; i < PEOPLES.size(); i++) tombs.add(new Tomb(i));
        names = lines("names");
        live("speaker", spot(MIDDLE), (age, canvas) -> RiddlesVfx.speaker(canvas, hall, age));
        live("marks", spot(MIDDLE), (age, canvas) -> RiddlesVfx.marks(canvas, hall, tombs, age));
        live("last", spot(LAST), (age, canvas) -> RiddlesVfx.last(canvas, hall, age));
    }
    private Location spot(V at) { return at(at.x(), at.y(), at.z()); }
    private static Vector way(V v) { return new Vector(v.x(), v.y(), v.z()); }
    private Tomb before(Player who) { return tombs.stream().filter(tomb -> spot(tomb.before()).distance(who.getLocation()) < REACH).min(Comparator.comparingDouble(tomb -> spot(tomb.before()).distanceSquared(who.getLocation()))).orElse(null); }
    private void whisper(double pitch) { for (Player player : people()) { sound(player.getLocation(), "block.bell.resonate", .5, pitch); sound(player.getLocation(), "entity.allay.ambient_without_item", .5, .5); } }
    /** The candles around a tomb. They stay until the scene is over. */
    private void light(Tomb tomb, int since) {
        tomb.lit = since;
        live("tomb_" + tomb.people, spot(tomb.at), (age, canvas) -> RiddlesVfx.tomb(canvas, hall, tomb, age() - tomb.lit, age()));
    }
    private void rise(Tomb tomb, String kind) {
        flash("rise", spot(tomb.at), way(tomb.front), new RiddlesVfx.Rise());
        sound(spot(tomb.at), "block.gravel.break", 1, .5);
        after(16, () -> foe(kind, spot(tomb.before())));
    }

    // ---- who is speaking?

    private final class Boasts extends Stage {
        private final List<Tomb> riddles = new ArrayList<>();
        private final Set<Tomb> insulted = new HashSet<>();
        private Tomb king;
        private int answered, asked, guards;
        private boolean waiting;
        Boasts() { super("riddles"); }
        @Override protected void begin() {
            List<Tomb> all = new ArrayList<>(tombs);
            Collections.shuffle(all, new Random(dice.nextLong()));
            riddles.addAll(all.subList(0, ASKED));
            tally(0, ASKED);
            after(110, this::ask);
        }
        private void ask() {
            king = riddles.get(answered);
            asked = age();
            insulted.clear();
            hall.spoke = Riddles.this.age();
            hall.asking = true;
            whisper(.7);
            voice(text("voice"), "riddle_" + PEOPLES.get(king.people));
        }
        @Override protected void tick() {
            hall.visited.clear();
            if (king == null) return;
            for (Player player : people()) {
                Tomb tomb = before(player);
                if (tomb == null) continue;
                hall.visited.add(tomb);
                if (age() % 20 == 0) hint(player, "here", names.get(tomb.people));
            }
            int since = age() - asked;
            if (since == PLAIN) { hall.spoke = Riddles.this.age(); whisper(.9); voice(text("voice"), "plain_" + PEOPLES.get(king.people)); }
            hall.shown = since >= SHOWN ? king : null;
        }
        @Override protected void bow(Player who) {
            Tomb tomb = before(who);
            if (tomb == null || king == null) return;
            if (tomb == king) right(); else if (tomb.lit >= 0) hint(who, "done"); else if (insulted.add(tomb)) wrong(tomb);
        }
        private void right() {
            Tomb said = king;
            king = null;
            hall.asking = false;
            hall.shown = null;
            hall.visited.clear();
            tally(++answered, ASKED);
            light(said, Riddles.this.age());
            sound(spot(MIDDLE), "block.beacon.power_select", .7, .7);
            after(FLIGHT, () -> {
                sound(spot(said.at), "block.anvil.place", .3, 1.6);
                sound(spot(said.at), "block.amethyst_block.chime", 1, .6);
                voice(text("king", names.get(said.people)), "truth_" + PEOPLES.get(said.people));
            });
            int round = answered;
            after(FLIGHT + 60, () -> { if (round < ASKED) guests(round); else Riddles.this.next(); });
        }
        /** While the kings think of something new, those who guard them come to look. */
        private void guests(int round) {
            say("guests_" + round);
            var doors = new ArrayList<>(tombs);
            Collections.shuffle(doors, new Random(dice.nextLong()));
            for (int i = 0; i < 2; i++) flash("rise", spot(doors.get(i).at), way(doors.get(i).front), new RiddlesVfx.Rise());
            sound(spot(MIDDLE), "block.gravel.break", 1, .5);
            after(16, () -> { waiting = true; wave("guests_" + round, spot(doors.get(0).before()), spot(doors.get(1).before())); });
        }
        @Override protected void cleared() { if (waiting) { waiting = false; after(24, this::ask); } }
        private void wrong(Tomb tomb) {
            voice(text("king", names.get(tomb.people)), "insult_" + PEOPLES.get(tomb.people));
            sound(spot(tomb.at), "entity.wither_skeleton.ambient", 1, .6);
            if (guards++ < GUARDS) rise(tomb, "tomb_guard");
        }
        @Override protected Location goal(Player who) { return hall.shown == null ? null : spot(hall.shown.before()); }
    }

    // ---- the one nobody mentions

    private final class Nameless extends Stage {
        private boolean open, came;
        private Mob herald;
        Nameless() { super("thirteenth"); }
        @Override protected void begin() {
            tally(0, 2);
            hall.asking = false;
            hall.shown = null;
            hall.visited.clear();
            // Whoever comes back finds as many candles as they had left.
            for (Tomb tomb : tombs.subList(0, ASKED)) if (tombs.stream().filter(other -> other.lit >= 0).count() < ASKED && tomb.lit < 0) light(tomb, 0);
            after(50, () -> { hall.spoke = Riddles.this.age(); hall.asking = true; whisper(1.1); voice(text("voice"), "last"); });
            after(110, () -> { if (!open) voice(text("all"), "deal"); });
        }
        @Override protected void bow(Player who) {
            if (open || who.getLocation().distance(spot(LAST).add(0, 0, -3)) > 3.4) return;
            open = true;
            tally(1, 2);
            int now = Riddles.this.age();
            hall.out = now;
            hall.asking = false;
            for (Player player : people()) {
                sound(player.getLocation(), "block.candle.extinguish", 1, .5);
                player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, DARK, 0, false, false, false));
            }
            after(HUSH, () -> {
                List<String> words = lines("whispers");
                flash("whispers", spot(MIDDLE), new RiddlesVfx.Whispers(tombs, words));
                for (int i = 0; i < tombs.size(); i++) { Tomb tomb = tombs.get(i); after(1 + i * 5, () -> sound(spot(tomb.at), "entity.vex.ambient", .5, .5 + .05 * tomb.people)); }
            });
            after(OPEN, () -> { hall.opened = Riddles.this.age(); sound(spot(LAST), "block.grindstone.use", .8, .5); });
            after(OPEN + 22, () -> { sound(spot(LAST), "item.mace.smash_ground_heavy", .6, .7); say("empty"); });
            after(HERALD, this::company);
        }
        private void company() {
            came = true;
            voice(text("herald_name"), "herald");
            sound(spot(MIDDLE), "block.bell.use", 1, .5);
            herald = foe("tomb_herald", at(-452.5, FLOOR, -7));
            flash("rise", spot(tombs.get(8).at), way(tombs.get(8).front), new RiddlesVfx.Rise());
            flash("rise", spot(tombs.get(9).at), way(tombs.get(9).front), new RiddlesVfx.Rise());
            wave("company", spot(tombs.get(8).before()), spot(tombs.get(9).before()));
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (foe.equals(herald)) relight(); }
        /** One row for every king who has lain here, and then one more. */
        private void relight() {
            if (hall.back >= 0) return;
            hall.back = Riddles.this.age();
            say("rows");
            for (int part = 0; part < RiddlesVfx.PARTS; part++) { int mine = part; Riddles.this.live("rows_" + part, spot(RiddlesVfx.row(mine * 4 + 1)), (age, canvas) -> RiddlesVfx.rows(canvas, hall, mine, Riddles.this.age())); }
            for (int i = 0; i < ROWS; i++) { int row = i; after(1 + RiddlesVfx.lit(row), () -> { sound(spot(RiddlesVfx.row(row)), "item.flintandsteel.use", .5, .8 + .04 * row); sound(spot(RiddlesVfx.row(row)), "block.note_block.chime", .6, .5 * Math.pow(2, SCALE[row] / 12.0)); }); }
        }
        private static final int[] SCALE = {0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 21, 24};
        @Override protected void cleared() {
            if (!came) return;
            relight();
            tally(2, 2);
            after(RiddlesVfx.lit(ROWS) + 30, Riddles.this::next);
        }
        @Override protected Location goal(Player who) { return !open && age() >= SEARCH ? spot(LAST).add(0, 0, -3) : null; }
    }
}
