package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;
import java.util.function.Predicate;

/**
 * The avenue of the city without a name. Somebody carries a lamp through it, and only what stands in its light can be struck.
 * Every lamp post it touches keeps a light of its own and gives one of the people who stand there a name back. The one who
 * guards the gate stands in a darkness that only the lamps of the whole street can take from him.
 */
public final class Lamps extends Play {
    public static final List<String> STAGES = List.of("flame", "avenue", "gatekeeper");
    static final double FLOOR = -33, LIGHT = 6.5;
    /** Lamps stand in pairs beside the avenue; beside each stands somebody who gets a name. */
    private static final double[] ROWS = {24.5, 12.5, .5, -11.5}, NAMED = {20.5, 10.5, .5, -9.5};
    static final double ASIDE = 6, PERSON = 7;
    private static final double[] OLD = {2.5, 22.5}, GATE = {.5, -15};
    /** Who waits in the dark, and where: rows from the south to the north. */
    private static final double[][][] WAITING = {{{-1.8, 16.5}, {3, 15.5}}, {{-2.5, 9}, {2.5, 6.5}}, {{0, -1.5}, {-3.5, -4}, {4, -5.5}}, {{-3, -9}, {3.5, -10}, {0, -12}}};
    private static final int LISTENS = 40, IDLE = 300, SHY = 100, SNUFF = 34, BREATH = 20, MOST_SNUFFERS = 3;
    /** HASTY is what those who come for the light have of their health: there are only a few seconds to stop them. */
    private static final double TAKE = 1.9, WAKE = LIGHT + 1.4, PACE = 1.05, HASTY = .4, HEAVY = .3;
    static final int BEAM = 170, REST = 110, FINALE = 110;

    static final class Post {
        final int number;
        final Location at;
        final Hold hold;
        /** 1 for the side in the east, -1 for the one in the west. */
        final int side;
        final double named;
        String name = "";
        /** Ages of the scene at which it was lit, at which somebody got a name for it, and at which it was turned. */
        int lit = -1, called = -1, turned = -1;
        boolean near;
        Post(int number, Location at, Location before, int side, double named) { this.number = number; this.at = at; this.side = side; this.named = named; hold = new Hold(before, 2.1, LISTENS); }
        boolean shines(int age) { return turned >= 0 && age - turned < BEAM; }
        boolean rests(int age) { return turned >= 0 && !shines(age) && age - turned < BEAM + REST; }
    }
    /** Somebody who waits in the dark until light falls on them. */
    record Shade(Location at, double turn) {}

    final List<Post> posts = new ArrayList<>();
    final List<Shade> shades = new ArrayList<>();
    /** Foes out of the light. */
    final Set<LivingEntity> veiled = new LinkedHashSet<>();
    /** Where the lamp is, or null while nobody has lit it or after it has burnt down. */
    Location lamp;
    Player carrier;
    Mob keeper;
    /** The lamps can be turned. */
    boolean gate;
    /** Age at which the lamps of the whole street began to burn, or -1. */
    int whole = -1;
    private String old;
    private Player shy;
    private Location rest;
    private int still;

    public Lamps(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Flame(), new Avenue(), new Gatekeeper()); }
    private Location spot(double x, double z) { return at(x, FLOOR, z); }
    static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    @Override protected void open() {
        for (int i = 0; i < ROWS.length * 2; i++) {
            int side = i % 2 == 0 ? -1 : 1;
            var post = new Post(i, spot(.5 + side * ASIDE, ROWS[i / 2]), spot(.5 + side * (ASIDE - 1.6), ROWS[i / 2]), side, NAMED[i / 2]);
            post.name = lines("name_" + (i + 1)).getFirst();
            posts.add(post);
        }
        Location middle = spot(.5, 6.5);
        live("night", middle, LampsVfx.night(this));
        live("street_1", middle, LampsVfx.street(this, posts.subList(0, 4)));
        live("street_2", middle, LampsVfx.street(this, posts.subList(4, 8)));
        live("light", middle, LampsVfx.light(this));
        live("shades", middle, LampsVfx.shades(this));
        live("beams", middle, LampsVfx.beams(this));
        live("people", middle, LampsVfx.people(this));
    }
    /** The old man beside the stairs, with his lamp or without it. */
    private void old(boolean lamp) {
        if (old != null) dismiss(old);
        Location at = spot(OLD[0], OLD[1]);
        at.setYaw(0);
        old = guest(lamp ? "old" : "old_free", text("old_name"), at);
    }
    boolean bright(Location at) {
        return lamp != null && flat(lamp, at) < LIGHT || posts.stream().anyMatch(post -> post.lit >= 0 && flat(post.at, at) < LIGHT);
    }

    /** What the first two stages have in common: the lamp that is carried, and those who wait in the dark. */
    private abstract class Street extends Stage {
        private final Deque<Integer> rows = new ArrayDeque<>();
        Street(String id) { super(id); }

        final void await(int row) {
            rows.add(row);
            for (double[] at : WAITING[row]) shades.add(new Shade(spot(at[0] + .5, at[1]), Math.atan2(.5 - at[0], 9)));
        }
        final boolean awaited() { return !rows.isEmpty(); }
        /** Light falls on one of them, and all who stand with him wake up. */
        final void wake() {
            for (int row : List.copyOf(rows)) {
                var places = Arrays.stream(WAITING[row]).map(at -> spot(at[0] + .5, at[1])).toList();
                if (lamp == null || places.stream().noneMatch(at -> flat(at, lamp) < WAKE)) continue;
                rows.remove(row);
                shades.removeIf(shade -> places.contains(shade.at));
                for (Location at : places) flash("wake", at, new LampsVfx.Tear());
                sound(places.getFirst(), "item.armor.equip_netherite", 1, .5);
                wave("row_" + (row + 1), places.toArray(Location[]::new));
            }
        }
        final void carry() {
            if (carrier == null) {
                if (lamp == null) return;
                people().stream().filter(player -> !player.equals(shy) && flat(player.getLocation(), lamp) < TAKE && Math.abs(player.getLocation().getY() - lamp.getY()) < 3).findFirst().ifPresent(this::take);
                return;
            }
            // Whoever has just gone away leaves it where they were; a moment later it lies there.
            if (!people().contains(carrier)) return;
            lamp = ground(carrier.getLocation());
            still = rest != null && flat(rest, lamp) < .6 ? still + 2 : 0;
            if (still == 0) rest = lamp;
            // Nobody can keep the light from the others by falling asleep.
            if (still < IDLE || people().size() < 2) return;
            shy = carrier;
            after(SHY, () -> shy = null);
            unload(carrier);
            lay();
        }
        final void take(Player who) {
            if (!load(who, "lantern", .8)) return;
            carrier = who;
            lamp = ground(who.getLocation());
            still = 0;
            sound(lamp, "block.lantern.place", 1, .8);
            hint(who, "carry");
        }
        private void lay() {
            carrier = null;
            sound(lamp, "block.lantern.fall", 1, .7);
            hint("lies");
        }
        private Location ground(Location at) { return at(at.getX(), at.getZ() < 26 ? FLOOR : at.getY(), at.getZ()); }
        @Override protected void lost(Player who) { if (who.equals(carrier)) lay(); }
        /** Whoever steps out of the light cannot be struck any more. */
        @Override protected void tick() { carry(); wake(); veil(foe -> bright(foe.getLocation())); }
    }
    private void veil(Predicate<LivingEntity> bright) {
        veiled.removeIf(foe -> !foes().contains(foe));
        for (LivingEntity foe : foes()) {
            boolean dark = !bright.test(foe);
            if (dark == veiled.contains(foe)) continue;
            foe.setInvulnerable(dark);
            if (dark) { veiled.add(foe); continue; }
            veiled.remove(foe);
            flash("tear", foe.getLocation(), new LampsVfx.Tear());
        }
    }

    private final class Flame extends Street {
        private boolean lit;
        Flame() { super("flame"); }
        @Override protected void begin() { old(true); await(0); tally(0, 1); }
        @Override protected boolean meet(Player who, String npc) {
            if (!npc.equals("old") || lit) return false;
            crown.npcs().say(who, old, lines("oil"), () -> {
                if (closed() || lit) return;
                lit = true;
                old(false);
                lamp = spot(OLD[0], OLD[1]);
                sound(lamp, "item.flintandsteel.use", 1, .8);
                sound(lamp, "block.beacon.power_select", .4, 1.4);
                take(who);
                say("taken");
                after(30, () -> voice(text("old_name"), "thanks"));
                tally(1, 1);
            });
            return true;
        }
        @Override protected void cleared() { if (lit && !awaited()) next(); }
        @Override protected Location goal(Player who) { return !lit ? spot(OLD[0], OLD[1]) : !foes().isEmpty() ? null : awaited() ? shades.getFirst().at : lamp; }
    }

    private final class Avenue extends Street {
        private static final Set<Integer> COMES = Set.of(3, 6);
        /** Those who take the light back, and what they are after. */
        private final Map<Way, Post> snuffers = new LinkedHashMap<>();
        private final Set<Integer> came = new HashSet<>();
        private boolean done;
        Avenue() { super("avenue"); }
        @Override protected void begin() {
            if (old == null) old(false);
            for (int row = 1; row < WAITING.length; row++) await(row);
            if (lamp == null) lamp = spot(.5, 20.5);
            tally(0, posts.size());
        }
        @Override protected void tick() {
            super.tick();
            for (Post post : posts) {
                post.near = lamp != null && flat(lamp, post.at) < 9;
                if (post.lit < 0 && post.hold.tick(carrier == null ? List.of() : List.of(carrier))) light(post);
            }
            for (Way way : List.copyOf(snuffers.keySet())) if (way.tick()) snuff(way);
            if (age() % BREATH == 0) for (Player player : people()) if (player.getLocation().getZ() < 22 && !bright(player.getLocation())) {
                plugin.getMonsterCombat().slow(player, HEAVY, BREATH + 10);
                if (age() % (BREATH * 4) == 0) hint(player, "dark");
            }
        }
        private void light(Post post) {
            post.lit = Lamps.this.age();
            sound(post.at, "item.firecharge.use", .7, 1.3);
            sound(post.at, "block.bell.use", .6, 1 + .1 * post.number);
            int burning = (int) posts.stream().filter(other -> other.lit >= 0).count();
            tally(burning, posts.size());
            if (post.called < 0) {
                post.called = Lamps.this.age();
                var said = lines("name_" + (post.number + 1));
                after(16, () -> { say("called", said.getFirst(), said.getLast()); sound(post.at, "block.amethyst_block.chime", 1, .8); });
            }
            if (COMES.contains(burning) && came.add(burning)) for (int i = 0; i < Math.min(MOST_SNUFFERS, more(1)); i++) come(i);
            if (burning < posts.size()) return;
            done = true;
            snuffers.keySet().forEach(way -> vanish(way.walker()));
            if (foes().isEmpty() && !awaited()) after(50, Lamps.this::next);
        }
        /** He walks the whole street as he did every day, and puts out what burns. */
        private void come(int number) {
            var burning = posts.stream().filter(post -> post.lit >= 0 && !snuffers.containsValue(post)).toList();
            if (burning.isEmpty()) return;
            Post post = burning.get(dice.nextInt(burning.size()));
            double from = post.at.getZ() > 6 ? -6 : 18, lane = .5 + post.side * 3;
            Mob walker = foe("nameless_lamplighter", spot(lane - number, from));
            if (walker == null) return;
            lead(walker);
            weaken(walker, HASTY);
            walker.setGlowing(true);
            List<Location> points = new ArrayList<>();
            double step = Math.signum(post.at.getZ() - from) * 7;
            for (double z = from + step; Math.abs(z - post.at.getZ()) > 3; z += step) { points.add(spot(lane, z)); if (points.size() > 8) break; }
            points.add(post.hold.at());
            snuffers.put(new Way(walker, PACE, points), post);
            say("snuffer");
            sound(walker.getLocation(), "block.lantern.hit", 1, .5);
        }
        private void snuff(Way way) {
            Post post = snuffers.get(way);
            after(SNUFF, () -> {
                if (snuffers.remove(way) == null || done || !way.walker().isValid()) return;
                vanish(way.walker());
                if (post.lit < 0) return;
                post.lit = -1;
                post.hold.reset();
                sound(post.at, "block.candle.extinguish", 1, .5);
                flash("snuffed", post.at, new LampsVfx.Tear());
                say("snuffed");
                tally((int) posts.stream().filter(other -> other.lit >= 0).count(), posts.size());
            });
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (snuffers.keySet().removeIf(way -> way.walker().equals(foe))) say("stopped"); }
        @Override protected void cleared() { if (done && !awaited()) next(); }
        @Override protected Location goal(Player who) {
            if (done) return foes().isEmpty() && awaited() ? shades.getFirst().at : null;
            if (carrier == null) return lamp;
            for (Way way : snuffers.keySet()) if (!who.equals(carrier)) return way.walker().getLocation();
            return posts.stream().filter(post -> post.lit < 0).map(post -> post.hold.at()).min(Comparator.comparingDouble(at -> -at.getZ() + .1 * flat(at, who.getLocation()))).orElse(null);
        }
        @Override protected boolean moving() { return !snuffers.isEmpty() || carrier == null; }
    }

    private final class Gatekeeper extends Stage {
        private boolean struck;
        Gatekeeper() { super("gatekeeper"); }
        @Override protected void begin() {
            if (old == null) old(false);
            if (carrier != null) { unload(carrier); sound(carrier.getLocation(), "block.candle.extinguish", 1, .7); }
            carrier = null;
            lamp = null;
            for (Post post : posts) {
                if (post.lit < 0) post.lit = Lamps.this.age();
                if (post.called < 0) post.called = Lamps.this.age();
                box("lamp", post.number, post.at, 1.5, 4.2);
            }
            gate = true;
            tally(0, 1);
            keeper = foe("nameless_gatekeeper", spot(GATE[0], GATE[1]));
            if (keeper == null) { after(40, this::fallen); return; }
            sound(keeper.getLocation(), "block.vault.activate", 1, .5);
        }
        @Override protected void touch(Player who, Box box) {
            if (whole >= 0) return;
            Post post = posts.get(box.number());
            int now = Lamps.this.age();
            if (post.shines(now)) return;
            if (post.rests(now)) { hint(who, "hot"); return; }
            post.turned = now;
            progress();
            sound(post.at, "block.lantern.place", 1, .6);
            sound(post.at, "block.beacon.activate", .6, 1.6);
        }
        private boolean caught() { int now = Lamps.this.age(); return posts.stream().anyMatch(post -> post.shines(now)); }
        @Override protected void tick() {
            if (whole >= 0) return;
            veil(foe -> !foe.equals(keeper) || caught());
            if (struck || keeper == null || veiled.contains(keeper)) return;
            struck = true;
            say("caught");
        }
        @Override protected void slain(LivingEntity foe, List<Player> by) { if (foe.equals(keeper)) fallen(); }
        @Override protected void cleared() { fallen(); }
        /** Now the whole street burns, and one sees how many have been standing there. */
        private void fallen() {
            if (whole >= 0) return;
            whole = Lamps.this.age();
            tally(1, 1);
            unbox("lamp");
            scatter();
            say("fallen");
            for (int i = 0; i < 10; i++) { double z = -20 + i * 5; float pitch = .6f + .09f * i; after(LampsVfx.spreads(z), () -> sound(spot(.5, z), "block.amethyst_block.chime", 1, pitch)); }
            after(24, () -> sound(spot(.5, -10), "item.firecharge.use", .8, .6));
            after(FINALE - 40, () -> say("everybody"));
            after(FINALE, Lamps.this::next);
        }
        @Override protected Location goal(Player who) {
            if (whole >= 0) return spot(.5, -12);
            if (caught()) return null;
            int now = Lamps.this.age();
            Location here = who.getLocation();
            return posts.stream().filter(post -> !post.rests(now)).map(post -> post.at).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null);
        }
    }
}
