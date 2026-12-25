package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * The oath in the cathedral of the angels. A golden pair of scales comes down from the dome with a feather on one pan. The
 * judge asks three questions, and the answers are things that were collected on the way: one carries them to the other pan.
 */
public final class Trial extends Play {
    public static final List<String> STAGES = List.of("oath", "peoples");
    /** What can be laid down, in the order of its places beside the aisle. */
    enum Proof {
        HELMET("iron_helmet", false, 288.5, -508.9), ORDERS("paper", false, 292.5, -508.9), COIN("raw_gold", true, 288.5, -505.5), RUBBING("map", true, 292.5, -505.5), PANCAKE("pumpkin_pie", true, 288.5, -502.1);
        final String item;
        /** Whether it bangs the pan down when it is the wrong answer, or shoots up. */
        final boolean heavy;
        final V home;
        Proof(String item, boolean heavy, double x, double z) { this.item = item; this.heavy = heavy; home = new V(x, FLOOR, z); }
        String key() { return name().toLowerCase(Locale.ROOT); }
    }
    enum Place { HOME, CARRIED, PAN, FLYING, SPENT }
    static final double FLOOR = 127;
    /** The middle of the beam. */
    static final V HUB = new V(290.5, 131.9, -514.3);
    private static final double ARM = 3.3, HANG = 3.5, FEATHER = .27, STOP = .46;
    private static final int LOWER = 40, SETTLE = 46, SHAKE = 34, LIGHT = 60, BURN = 80, PATIENCE = 800;
    static final int BACK = 18;

    /** A beam and two pans with weight. Positive is the side of the feather going down. */
    static final class Scales {
        private static final double PULL = .02, DRAG = .055, SWAY = .03, STILL = .035;
        double tilt, sway;
        private double speed, swing, target = FEATHER;
        /** @return how hard the beam struck its stop, or 0 */
        double pass() {
            double push = -PULL * (tilt - target) - DRAG * speed, struck = 0;
            speed += push;
            tilt += speed;
            swing += -SWAY * sway - STILL * swing - push * 1.4;
            sway += swing;
            if (Math.abs(tilt) > STOP) { struck = Math.abs(speed); tilt = Math.copySign(STOP, tilt); speed *= -.45; }
            return struck;
        }
        /** Where a pan hangs in relation to the hub. @param side -1 for the feather, 1 for the other one */
        V end(int side) { return new V(side * ARM * Math.cos(tilt), side * ARM * Math.sin(tilt), 0); }
        V pan(int side) { return end(side).add(new V(HANG * Math.sin(sway), -HANG * Math.cos(sway), 0)); }
    }
    final Scales scales = new Scales();
    final Map<Proof, Place> places = new EnumMap<>(Proof.class);
    private final Map<Player, Proof> hands = new HashMap<>();
    private final Map<Player, Integer> taken = new HashMap<>();
    /** Ages at which the light fell for each answer, and at which the feather began to burn. */
    final List<Integer> believed = new ArrayList<>();
    int burning = -1;
    /** What the judge wants to see now. Null while the scales move. */
    private Proof wanted;

    public Trial(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() {
        // The number of peoples comes last, because it is what she really wants to know.
        List<Proof> others = new ArrayList<>(List.of(Proof.values()));
        others.remove(Proof.RUBBING);
        Collections.shuffle(others, new Random(dice.nextLong()));
        return List.of(new Oath("oath", others.subList(0, 2)), new Oath("peoples", List.of(Proof.RUBBING)));
    }
    @Override protected void open() {
        for (Proof proof : Proof.values()) {
            places.put(proof, Place.HOME);
            box("proof", proof.ordinal(), spot(proof.home), 1.1, 1.9);
        }
        box("pan", spot(new V(HUB.x() + ARM, FLOOR + .2, HUB.z())), 2.2, 3);
        Location hub = spot(HUB);
        live("scales", hub, (age, canvas) -> TrialVfx.scales(canvas, scales, TrialVfx.lowered(age, LOWER), age));
        live("weights", hub, (age, canvas) -> TrialVfx.weights(canvas, this, TrialVfx.lowered(age, LOWER), age));
        live("proofs", at(290.5, FLOOR, -505.5), (age, canvas) -> TrialVfx.proofs(canvas, this, new V(290.5, FLOOR, -505.5), age));
        sound(hub, "block.iron_chain.place", 1, .5);
        sound(hub, "block.beacon.activate", .6, 1.4);
        after(LOWER - 6, () -> sound(hub, "block.bell.use", .8, .6));
    }
    Proof wanted() { return wanted; }
    boolean asking() { return wanted != null; }
    private Location spot(V at) { return at(at.x(), at.y(), at.z()); }
    private int now() { return age(); }

    private final class Oath extends Stage {
        private final List<Proof> questions;
        Oath(String id, List<Proof> questions) { super(id); this.questions = questions; }
        @Override protected void begin() {
            tally(0, questions.size());
            after(Math.max(60, LOWER + 30 - now()), this::ask);
        }
        private void ask() { wanted = questions.get(done()); voice(text("judge"), "ask_" + wanted.key()); }
        @Override protected void tick() {
            double struck = Math.max(scales.pass(), scales.pass());
            if (struck > .02) { sound(spot(HUB), "block.anvil.land", Math.min(1, .3 + struck * 6), .7); sound(spot(HUB), "block.iron_chain.hit", 1, .6); }
            for (Player player : List.copyOf(taken.keySet())) if (now() - taken.get(player) > PATIENCE) { putBack(player); hint(player, "tired"); }
        }
        @Override protected void touch(Player who, Box box) {
            if (box.name().equals("pan")) { lay(who); return; }
            Proof proof = Proof.values()[box.number()];
            if (places.get(proof) != Place.HOME) { if (hands.get(who) == proof) putBack(who); return; }
            putBack(who);
            if (!load(who, proof.item, .8)) return;
            hands.put(who, proof);
            taken.put(who, now());
            places.put(proof, Place.CARRIED);
            hint(who, "take_" + proof.key());
            progress();
        }
        private void putBack(Player who) { if (hands.containsKey(who)) { places.put(hands.get(who), Place.HOME); sound(who.getLocation(), "item.armor.equip_leather", .8, 1.2); } release(who); }
        private void release(Player who) { hands.remove(who); taken.remove(who); unload(who); }
        private void lay(Player who) {
            Proof proof = hands.get(who);
            if (proof == null || wanted == null) { hint(who, proof == null ? "empty" : "wait"); return; }
            release(who);
            places.put(proof, Place.PAN);
            boolean right = proof == wanted;
            wanted = null;
            sound(spot(HUB), "block.iron_chain.place", 1, .7);
            scales.target = right ? 0 : proof.heavy ? -.8 : .8;
            scales.speed += right ? -.012 : proof.heavy ? -.05 : .05;
            if (right) after(SETTLE, () -> believe(proof)); else after(SHAKE, () -> refuse(proof));
        }
        private void refuse(Proof proof) {
            voice(text("judge"), "wrong_" + proof.key());
            places.put(proof, Place.FLYING);
            V from = HUB.add(scales.pan(1));
            flash("back", spot(proof.home), new TrialVfx.Back(proof, from.sub(proof.home)));
            sound(spot(from), "entity.breeze.wind_burst", .7, 1.3);
            for (Player player : people()) if (player.getLocation().distance(spot(from)) < 7) hint(player, "duck");
            scales.target = FEATHER;
            after(BACK, () -> { places.put(proof, Place.HOME); sound(spot(proof.home), "block.quartz_block.place", 1, .8); wanted = questions.get(done()); });
        }
        private void believe(Proof proof) {
            believed.add(now());
            tally(done() + 1, questions.size());
            sound(spot(HUB), "block.bell.use", 1, .9 + .12 * believed.size());
            sound(spot(HUB), "block.beacon.power_select", .8, 1.2);
            voice(text("judge"), "right_" + proof.key());
            after(LIGHT, () -> {
                places.put(proof, Place.SPENT);
                if (proof == Proof.RUBBING) { burn(); return; }
                scales.target = FEATHER;
                if (done() == all()) next(); else after(24, this::ask);
            });
        }
        /** Nothing is left on either side, and the scales stay level. */
        private void burn() {
            burning = now();
            say("burn");
            sound(spot(HUB), "item.firecharge.use", .7, 1.6);
            after(BURN, () -> {
                for (String picture : List.of("scales", "weights", "proofs")) Trial.this.unlive(picture);
                flash("rise", spot(HUB), new TrialVfx.Rise());
                sound(spot(HUB), "block.beacon.deactivate", .7, 1.3);
                next();
            });
        }
        @Override protected void lost(Player who) { Proof proof = hands.get(who); if (proof != null) places.put(proof, Place.HOME); release(who); }
        @Override protected boolean meet(Player who, String npc) {
            // Whoever comes later still has to hear why they are here.
            if (!npc.equals("judge") || !heroes().contains(who)) return false;
            crown.npcs().say(who, "judge", List.of(text(wanted == null ? "wait" : "ask_" + wanted.key())), () -> {});
            return true;
        }
        @Override protected Location goal(Player who) { return hands.containsKey(who) ? at(HUB.x() + ARM, FLOOR, HUB.z() + 1) : at(290.5, FLOOR, -506); }
    }
}
