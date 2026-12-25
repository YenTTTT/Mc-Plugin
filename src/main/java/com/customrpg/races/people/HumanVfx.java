package com.customrpg.races.people;

import com.customrpg.managers.WeaponManager.WeaponCategory;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Banners, speech bubbles and soldiers who do as they are told. */
final class HumanVfx {
    private HumanVfx() {}
    private static final Look CLOTH = Look.block("blue_wool"), PATTERN = Look.block("blue_glazed_terracotta"), STAFF = Look.block("stripped_dark_oak_log"), STEEL = Look.block("polished_andesite");

    /** 14 slots. The cloth hangs from a crossbar in three strips and waves from the top down. */
    private static void banner(Canvas c, int slot, V foot, Quat lean, double size, double open, double age) {
        if (size < .03) return;
        column(c, slot, STAFF, foot, lean.rotate(V.UP), 3.05 * size, .1 * size, 0);
        c.model(slot + 1, GOLD, foot.add(lean.rotate(new V(0, 3.14 * size, 0))), .19 * size, lean.mul(Quat.axis(new V(1, 0, 1), .9)));
        c.model(slot + 2, STEEL, foot.add(lean.rotate(new V(0, 2.84 * size, -.04 * size))), new V(1.3, .09, .09).mul(size), lean);
        c.model(slot + 3, Look.block("lantern[hanging=true]"), foot.add(lean.rotate(new V(.74 * size, 2.56 * size, -.04 * size))), .42 * size, lean);
        double tall = .5 * open;
        for (int i = 0; i < 3; i++) {
            V top = new V((i - 1) * .37, 2.81, -.07);
            for (int j = 0; j < 3; j++) {
                double blown = .1 + (.1 + .13 * j) * (1 + Math.sin(age * .24 - j * 1.1 + i * .4)) * open, long_ = j == 2 && i == 1 ? tall * .5 : tall;
                V down = new V(0, -Math.cos(blown), -Math.sin(blown)), middle = top.add(down.mul(long_ / 2));
                if (long_ > .02) c.model(slot + 4 + i * 3 + j, i == 1 ? PATTERN : CLOTH, foot.add(lean.rotate(middle.mul(size))), new V(.37, long_ * 1.02, .05).mul(size), lean.mul(Quat.axis(LEFT, blown)));
                top = top.add(down.mul(long_));
            }
        }
        if (open > .5) c.model(slot + 13, GOLD, foot.add(lean.rotate(new V(0, 2.2, -.2).mul(size))), new V(.24, .24, .12).mul(size), lean.mul(Quat.axis(LEFT, .2)).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** The banner comes down out of the sky and stands in the ground behind its bearer. */
    static final class Planted implements Effect {
        static final int HIT = 6, TAKEN = 20;
        @Override public int duration() { return TAKEN + 5; }
        @Override public void frame(int age, Canvas c) {
            double drop = 6 * (1 - in(span(age, 0, HIT))), shiver = age < HIT ? 0 : Math.sin((age - HIT) * 1.9) * .09 * Math.max(0, 1 - (age - HIT) / 9.0), up = in(span(age, TAKEN, TAKEN + 5));
            V foot = new V(0, drop + up * .8, -1.35);
            banner(c, 0, foot, Quat.axis(V.FORWARD, shiver), 1.12 * (1 - up), pop(span(age, HIT, HIT + 7)), age);
            debris(c, 20, STEEL, 6, new V(0, .05, -1.35), .11, .26, age - HIT, age < HIT ? .001 : .2 * (1 - span(age, 14, 22)) + .01);
            if (age == 0) c.sound(Layer.WARNING, "item.trident.throw", .6f, .6f);
            if (age == HIT) {
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, -1.35), 18, .16);
                circle(c, Layer.OUTLINE, Paint.dust(0x3F66C9, 1.6f), new V(0, .08, -1.35), V.UP, 1.1, 26, 0);
                c.sound(Layer.IMPACT, "item.trident.hit_ground", 1f, .7f); c.sound(Layer.IMPACT, "block.anvil.land", .25f, .8f); c.sound(Layer.BODY, "block.wool.place", 1f, .7f);
            }
            if (age == HIT + 2) c.sound(Layer.BODY, "block.bell.use", .5f, .8f);
        }
    }
    static final class Banner extends TrackedEffect {
        private static final int LATE = Planted.TAKEN + 3;
        Banner(Anchor anchor, int ticks) { super(anchor, ticks, 9); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age < LATE) return;
            double size = .82 * pop(span(age, LATE, LATE + 7)) * (1 - in(closing));
            banner(c, 0, new V(0, .62 + closing * .7, -.36), Quat.axis(LEFT, -.13 + .025 * Math.sin(age * .13)), size, 1, age * 1.25);
            if (age == LATE) c.sound(Layer.BODY, "item.armor.equip_leather", .8f, .8f);
            if (age % 9 == 0) c.point(Layer.DECORATION, Paint.dust(0xE8B84B, .7f), new V(.5 * jitter(c.seed(), age), 2.4, -.7));
        }
    }
    /** Six plates with a golden crest snap shut around somebody in trouble. */
    static final class Crest extends TrackedEffect {
        private static final int SHUT = 4;
        Crest(Anchor anchor) { super(anchor, 24, 7); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double reach = 2.4 - 1.3 * in(span(age, 0, SHUT)) + .9 * closing, ring = Math.max(0, 1 - Math.abs(age - SHUT) / 5.0), size = (1 - in(closing)) * out(span(age, 0, 3));
            if (size < .03) return;
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + Math.PI / 6;
                Quat face = Quat.look(VfxMath.polar(1, a, 0));
                c.model(i * 2, STEEL, VfxMath.polar(reach, a, .82), new V(1.08, 1.2, .1).mul(size), face);
                c.model(i * 2 + 1, ring > .4 ? GLOW : GOLD, VfxMath.polar(reach + .03, a, .86), new V(.36, .36, .14).mul(size), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            if (age == SHUT) {
                circle(c, Layer.IMPACT, Paint.dust(0xE8B84B, 1.5f), new V(0, .1, 0), V.UP, 1.5, 30, 0);
                c.sound(Layer.IMPACT, "item.shield.block", 1f, .7f); c.sound(Layer.IMPACT, "block.bell.use", .7f, 1.1f);
            }
        }
    }

    // ---- the trait

    private static String sprite(WeaponCategory weapon) {
        return switch (weapon) {
            case SWORD, UNKNOWN -> "iron_sword"; case TWO_HAND_SWORD -> "diamond_sword"; case STAFF, TWO_HAND_STAFF -> "blaze_rod"; case SCYTHE, TWO_HAND_SCYTHE -> "iron_hoe";
            case AXE -> "iron_axe"; case TWO_HAND_AXE -> "diamond_axe"; case BOW -> "bow"; case FIREARM -> "spyglass"; case SPEAR -> "iron_spear";
        };
    }
    /** The old weapon and the new one cross at the right hand; the old one drops, the new one shines. */
    static final class Changed extends TrackedEffect {
        private static final int CLASH = 3;
        private final String before, after;
        Changed(Anchor anchor, WeaponCategory before, WeaponCategory after) { super(anchor, 15, 4); this.before = sprite(before); this.after = sprite(after); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = 1 - in(span(age, 0, CLASH)), size = .4 * (1 - in(closing)), drop = in(span(age, CLASH + 3, 15));
            V at = new V(-.62, 1.12, 1.15); if (size < .02) return;
            tool(c, 0, before, at.add(new V(.1 + .3 * open, -.7 * drop, 0)), rolled(.75 + .9 * open + drop), new V(0, 0, -1), size * (1 - .5 * drop));
            tool(c, 1, after, at.add(new V(-.1 - .3 * open, .12 * out(span(age, CLASH, 10)), -.04)), rolled(-.75 - .9 * open), new V(0, 0, -1), size * (1 + .25 * swell(span(age, CLASH, CLASH + 5))));
            if (age != CLASH) return;
            burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 7, .2); c.sound(Layer.IMPACT, "item.armor.equip_chain", .8f, 1.5f);
        }
        private static V rolled(double angle) { return new V(Math.sin(angle), Math.cos(angle), 0); }
    }

    // ---- the quarrel

    private static final Look PAPER = Look.block("white_concrete"), INK = Look.block("black_concrete"), ANGRY = Look.block("red_concrete"), CALM = Look.block("blue_concrete"), HAND = Look.block("terracotta");
    /** Up and down on a bubble, and toward its reader. */
    private static V on(V at, Quat turn, double x, double y, double z) { return at.add(turn.rotate(new V(x, y, z))); }
    /** 6 slots. A bubble with cut corners and a tail that points down to one side. Whoever stands at local +z of the turn reads it. */
    private static void bubble(Canvas c, int slot, Look rim, V at, double wide, double tall, Quat turn, double tail) {
        if (wide < .04 || tall < .04) return;
        double edge = .07 * Math.min(1, wide), cut = Math.min(wide, tall) * .22;
        c.model(slot, rim, on(at, turn, 0, 0, -.03), new V(wide + edge * 2, tall - cut + edge * 2, .03), turn); c.model(slot + 1, rim, on(at, turn, 0, 0, -.03), new V(wide - cut + edge * 2, tall + edge * 2, .029), turn);
        c.model(slot + 2, PAPER, at, new V(wide, tall - cut, .04), turn); c.model(slot + 3, PAPER, at, new V(wide - cut, tall, .039), turn);
        Quat point = turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)); double corner = Math.min(wide, tall) * .3;
        c.model(slot + 4, rim, on(at, turn, tail * wide * .3, -tall / 2 - .02, -.03), new V(corner + edge * 1.6, corner + edge * 1.6, .028), point); c.model(slot + 5, PAPER, on(at, turn, tail * wide * .3, -tall / 2 + .02, 0), new V(corner, corner, .038), point);
    }
    /** 14 slots. Two lines nobody can read, written from left to right. */
    private static void scribble(Canvas c, int slot, V at, double wide, double tall, Quat turn, double written) {
        for (int line = 0; line < 2; line++) for (int i = 0; i < 7; i++) {
            if (written * 14 < line * 7 + i) continue;
            double x = -.4 + .8 * i / 7, y = .18 - .36 * line, high = .1 * (.5 + noise(c.seed(), line * 9 + i));
            c.beam(slot + line * 7 + i, INK, on(at, turn, x * wide, (y + (i % 2 == 0 ? -high : high)) * tall, .03), on(at, turn, (x + .8 / 7) * wide, (y + (i % 2 == 0 ? high : -.09)) * tall, .03), .055 * tall);
        }
    }
    /** 2 slots. */
    private static void exclamation(Canvas c, int slot, Look look, V at, double tall, Quat turn) {
        c.model(slot, look, on(at, turn, 0, .13 * tall, .035), new V(.17, .5, .03).mul(tall), turn); c.model(slot + 1, look, on(at, turn, 0, -.31 * tall, .035), new V(.17, .17, .03).mul(tall), turn);
    }
    private static final double[][] HOOK = {{-.2, .2}, {-.14, .37}, {.1, .38}, {.19, .2}, {.01, 0}, {0, -.17}};
    /** 6 slots. */
    private static void question(Canvas c, int slot, Look look, V at, double tall, Quat turn) {
        for (int i = 1; i < HOOK.length; i++) c.beam(slot + i - 1, look, on(at, turn, HOOK[i - 1][0] * tall, HOOK[i - 1][1] * tall, .035), on(at, turn, HOOK[i][0] * tall, HOOK[i][1] * tall, .035), .12 * tall);
        c.model(slot + 5, look, on(at, turn, 0, -.36 * tall, .035), new V(.14, .14, .03).mul(tall), turn);
    }
    /** 4 slots. A hand whose finger points to the reader's left. */
    private static void hand(Canvas c, int slot, V at, double size, Quat turn) {
        c.model(slot, CLOTH, on(at, turn, .34 * size, 0, .03), new V(.2, .36, .05).mul(size), turn); c.model(slot + 1, HAND, on(at, turn, .1 * size, 0, .04), new V(.3, .3, .05).mul(size), turn);
        c.model(slot + 2, HAND, on(at, turn, -.22 * size, .09 * size, .04), new V(.38, .11, .05).mul(size), turn); c.model(slot + 3, HAND, on(at, turn, .06 * size, .2 * size, .045), new V(.11, .2, .05).mul(size), turn.mul(Quat.axis(V.FORWARD, .5)));
    }
    /** Bubbles above a head grow with the distance, so that they fit into the view from nearby and can be read from afar. */
    static double size(double distance) { return Math.clamp(.55 + .08 * distance, .7, 1.4); }
    private static V overhead(double height, double size) { return new V(0, height + .12 + .6 * size, 0); }

    /** He talks: the bubble fills with scribbles and shakes the more the longer he goes on. */
    static final class Rant extends TrackedEffect {
        private final int ticks; private final double height, large;
        Rant(Anchor him, int ticks, double height, double large) { super(him, ticks, 2); this.ticks = ticks; this.height = height; this.large = large; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = large * pop(span(age, 0, 4)) * (1 - .4 * closing), rage = .02 + .05 * age / ticks;
            V at = overhead(height, large).add(new V(jitter(c.seed(), age / 2) * rage, jitter(c.seed(), age / 2 + 50) * rage, 0)); Quat turn = Quat.axis(V.FORWARD, .05 * Math.sin(age * 1.3));
            bubble(c, 0, ANGRY, at, 1.35 * size, .78 * size, turn, .8); scribble(c, 6, at, 1.35 * size, .78 * size, turn, span(age, 2, ticks - 1));
            if (age == 0) c.sound(Layer.BODY, "entity.pillager.ambient", .8f, (float) (.85 + .3 * noise(c.seed(), 3)));
            if (age % 3 == 2) c.sound(Layer.DECORATION, "ui.cartography_table.take_result", .25f, (float) (1.2 + .6 * noise(c.seed(), age)));
        }
    }
    /** He has finished and waits: a question mark over his head. */
    static final class Asks extends TrackedEffect {
        private final double height, large;
        Asks(Anchor him, int ticks, double height, double large) { super(him, ticks + 3, 3); this.height = height; this.large = large; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = large * (.75 + .25 * pop(span(age, 0, 4))) * (1 - in(closing)); if (size < .05) return;
            Quat turn = Quat.axis(V.FORWARD, .12 * Math.sin(age * .45));
            bubble(c, 0, GOLD, overhead(height, large), .95 * size, 1.02 * size, turn, .5); question(c, 6, INK, overhead(height, large), .95 * size, turn);
        }
    }
    /** Now it is the player's turn: a golden bubble of his own at the right edge of his view, the hand in it points at the other one. The bar below runs out. */
    static final class Turn extends TrackedEffect {
        static final V AT = new V(-1.02, 1.42, 1.75);
        private final int ticks;
        Turn(Anchor me, int ticks) { super(me, ticks + 3, 3); this.ticks = ticks; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 3)) * (1 - in(closing)), beat = 1 + .1 * swell(age % 4 / 4.0); if (size < .05) return;
            Quat turn = Quat.look(new V(0, 1.55, 0).sub(AT));
            bubble(c, 0, GOLD, AT, .74 * size * beat, .5 * size * beat, turn, .9); hand(c, 6, on(AT, turn, -.07 * swell(age % 4 / 4.0), .03, 0), .62 * size, turn);
            double left = 1 - span(age, 0, ticks); if (left > .02) c.model(10, ANGRY, on(AT, turn, (left - 1) * .3 * size, -.18 * size, .035), new V(.6 * left * size, .05, .03), turn);
            if (age == 0) { c.sound(Layer.WARNING, "block.note_block.bell", 1f, 1.5f); c.sound(Layer.WARNING, "entity.villager.trade", .35f, .7f); }
        }
    }
    /** What the player answers flies out of his bubble and into the other one's face. */
    static final class Retort implements Effect {
        static final int FLY = 4;
        private final Anchor his; private final Frame here; private final int round; private final double height;
        Retort(Anchor his, V from, V look, int round, double height) { this.his = his; here = Frame.facing(from, look, 0); this.round = round; this.height = height; }
        @Override public int duration() { return FLY + 12; }
        @Override public void frame(int age, Canvas c) {
            V goal = here.local(his.at()).add(new V(0, height * .72, 0)), way = goal.sub(Turn.AT); double far = in(span(age, 0, FLY)), flat = out(span(age, FLY, FLY + 5)), gone = in(span(age, FLY + 3, FLY + 9)), big = (.6 + .25 * round) * (.7 + .3 * far) * (1 - gone);
            V at = Turn.AT.add(way.mul(Math.max(0, far * (1 - .45 / Math.max(.5, way.length()))))).add(new V(0, .35 * swell(far), 0)); Quat turn = Quat.look(new V(0, 1.55, 0).sub(at)).mul(Quat.axis(V.FORWARD, .25 * flat * (round % 2 == 0 ? 1 : -1)));
            if (big > .05) { bubble(c, 0, CALM, at, big * (1 + .3 * swell(flat)), big * .72 * (1 - .3 * swell(flat)), turn, .8); for (int i = 0; i < round; i++) exclamation(c, 6 + i * 2, CALM, on(at, turn, (i - (round - 1) / 2.0) * .24 * big, 0, 0), big * .55, turn); }
            debris(c, 12, PAPER, 5, goal, .12, .24, age - FLY, age < FLY ? .001 : .12 * (1 - gone));
            if (age == 0) c.sound(Layer.WARNING, "entity.villager.yes", .9f, .8f + .15f * round);
            if (age != FLY) return;
            burst(c, Layer.IMPACT, ParticleKind.CRIT, goal, 8 + 5 * round, .4); circle(c, Layer.OUTLINE, Paint.dust(0x3F66C9, 1.4f), goal, way, .5 + .15 * round, 16, 0);
            c.soundAt(Layer.IMPACT, goal, "entity.player.attack.strong", 1f, .75f + .15f * round); c.soundAt(Layer.IMPACT, goal, "block.note_block.bell", .8f, .8f + .25f * round);
        }
    }
    /** Interrupted. He gets loud, and that was it. */
    static final class LastWord implements Effect {
        private final double height, large;
        LastWord(double height, double large) { this.large = large; this.height = height; }
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            double size = large * pop(span(age, 0, 5)) * (1 - in(span(age, 14, 22))), shake = .07 * Math.max(0, 1 - age / 12.0); if (size < .05) return;
            V at = overhead(height, large).add(new V(jitter(c.seed(), age) * shake, .15 + jitter(c.seed(), age + 40) * shake, .3 * size)); Quat turn = Quat.axis(V.FORWARD, -.1);
            bubble(c, 0, INK, at, 1.75 * size, 1.05 * size, turn, .8); for (int i = 0; i < 3; i++) exclamation(c, 6 + i * 2, ANGRY, on(at, turn, (i - 1) * .45 * size, 0, 0), size * (i == 1 ? .95 : .8), turn);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.villager.no", 1f, .6f); c.sound(Layer.IMPACT, "entity.pillager.celebrate", .7f, .8f); }
        }
    }
    /** Three dots fall into an empty bubble, one after the other. */
    static final class Speechless implements Effect {
        private final int ticks; private final double height, large;
        Speechless(int ticks, double height, double large) { this.large = large; this.ticks = ticks; this.height = height; }
        @Override public int duration() { return ticks + 6; }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, ticks, ticks + 6)), size = large * pop(span(age, 3, 8)) * (1 - gone); if (size < .05) return;
            V at = overhead(height, large).add(new V(0, -.25 * gone, 0)); bubble(c, 0, STEEL, at, 1.1 * size, .62 * size, Quat.IDENTITY, .8);
            for (int i = 0; i < 3; i++) { double fall = span(age, 6 + i * 4, 9 + i * 4); if (fall > 0) c.model(6 + i, INK, at.add(new V((i - 1) * .27 * size, .3 * (1 - in(fall)), .035)), new V(.13, .13, .03).mul(size), Quat.IDENTITY); }
            if (age == 9 || age == 13 || age == 17) c.sound(Layer.BODY, "block.note_block.basedrum", .6f, 1.3f);
        }
    }

    // ---- the ranks

    private static final Look LIGHT = Look.block("light_blue_stained_glass"), HELMET = Look.block("iron_block"), SHAFT = Look.block("stripped_birch_log");
    /** Five small soldiers of light. With an even phase of the anchor they are a wall of shields around their captain, with an odd one a hedge of spears before him. */
    static final class Ranks extends TrackedEffect {
        /** From the order to the blow. */
        static final int STRIKE = 6;
        private static final int MEN = 5;
        private static final double[] WALL = {.87, -.87, 2.05, -2.05, Math.PI};
        private static final V[] HEDGE = {new V(1.25, 0, .8), new V(-1.25, 0, .8), new V(1.95, 0, .2), new V(-1.95, 0, .2), new V(0, 0, -1.6)};
        private int phase, since = -99; private V stood = V.ZERO; private double steps;
        Ranks(Anchor anchor, int ticks) { super(anchor, ticks, 10); }
        @Override public int modelBudget() { return 60; }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != phase) { phase = anchor.phase; since = age; }
            int t = age - since; boolean spears = phase % 2 == 1, ordered = phase > 0;
            double change = ordered ? smooth(span(t, 0, 4)) : 1, form = spears ? change : 1 - change;
            double lunge = !ordered ? 0 : t < STRIKE ? -.3 * swell(span(t, 1, STRIKE)) : 1 - smooth(span(t, STRIKE + 3, STRIKE + 12));
            V offset = anchor.offset(); steps += Math.min(.4, offset.sub(stood).length()); stood = offset;
            for (int i = 0; i < MEN; i++) {
                double size = pop(span(age, i, i + 8)) * (1 - in(span(closing, i * .08, .6 + i * .08))); if (size < .04) continue;
                V out = VfxMath.polar(1, WALL[i], 0), foot = out.mul(1.7 + (spears ? 0 : .95 * lunge)).lerp(HEDGE[i].add(new V(0, 0, spears && i < 4 ? .85 * lunge : 0)), form);
                double yaw = WALL[i] * (1 - form); foot = foot.add(new V(0, .06 * Math.abs(Math.sin(steps * 3 + i * 1.3)) + 1.3 * in(closing), 0));
                soldier(c, i * 7, foot, Quat.axis(V.UP, yaw), size, form, i % 2 == 0 ? 1 : -1, i == 4, ordered ? lunge : 0, spears);
                if (age == i + 1) c.point(Layer.BODY, Paint.of(ParticleKind.CLOUD), foot);
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.beacon.activate", .4f, 1.7f); c.sound(Layer.BODY, "item.armor.equip_iron", 1f, .8f); }
            if (age == 8) c.sound(Layer.IMPACT, "item.shield.block", .7f, .7f);
            if (!ordered) return;
            if (t == 0) { c.sound(Layer.WARNING, "entity.pillager.celebrate", .5f, 1.3f); c.sound(Layer.BODY, "item.armor.equip_chain", 1f, .7f); }
            if (t == 3) c.sound(Layer.BODY, "entity.iron_golem.step", .8f, 1.2f);
            if (t == STRIKE && spears) {
                for (int i = 0; i < 4; i++) c.line(Layer.IMPACT, Paint.dust(0xCDEBFF, 1f), HEDGE[i].add(new V(0, .85, 2.2)), HEDGE[i].add(new V(-HEDGE[i].x() * .35, .9, 4)), 8);
                c.sound(Layer.IMPACT, "item.spear.attack", 1f, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, .7f);
            } else if (t == STRIKE) {
                circle(c, Layer.IMPACT, Paint.dust(0xCDEBFF, 1.5f), new V(0, .4, 0), V.UP, 3.1, 40, 0); wave(c, Layer.OUTLINE, ParticleKind.CLOUD, new V(0, .15, 0), 20, .2);
                c.sound(Layer.IMPACT, "item.shield.block", 1f, .55f); c.sound(Layer.IMPACT, "entity.zombie.attack_iron_door", .5f, .8f);
            }
        }
        /** 7 slots. The spear stands upright at the rear side in the wall and comes down at the inner side in the hedge; only the last man keeps his up. */
        private static void soldier(Canvas c, int slot, V foot, Quat turn, double size, double form, int side, boolean last, double lunge, boolean spears) {
            double kneel = .16 * (1 - form); Quat lean = turn.mul(Quat.axis(LEFT, .18 * Math.max(0, lunge)));
            c.model(slot, LIGHT, on(foot, turn, 0, .24 * size, 0), new V(.34, .48 - kneel, .26).mul(size), turn); c.model(slot + 1, LIGHT, on(foot, lean, 0, (.75 - kneel) * size, 0), new V(.46, .54, .3).mul(size), lean);
            c.model(slot + 2, HELMET, on(foot, lean, 0, (1.17 - kneel) * size, 0), new V(.32, .3, .32).mul(size), lean); c.model(slot + 3, CLOTH, on(foot, lean, 0, (1.38 - kneel) * size, -.04 * size), new V(.07, .2, .36).mul(size), lean);
            double aside = form * (last ? 0 : 1); Quat held = lean.mul(Quat.axis(V.UP, side * .5 * aside));
            c.model(slot + 4, PATTERN, on(foot, lean, side * .28 * aside * size, (.66 - kneel * .8) * size, (.32 - .04 * aside + (spears ? 0 : .12 * lunge)) * size), new V(.62 - .2 * aside, .82, .08).mul(size), held);
            double low = last ? 0 : smooth(form) * 1.47; V way = lean.rotate(new V(0, Math.cos(low), Math.sin(low))), grip = on(foot, lean, side * .3 * (1 - 2 * form) * size, (.78 - .12 * form) * size, .1 * size), butt = grip.sub(way.mul((.75 - .35 * (last ? 0 : form)) * size));
            column(c, slot + 5, SHAFT, butt, way, 1.9 * size, .06 * size, 0); c.model(slot + 6, HELMET, butt.add(way.mul(1.98 * size)), new V(.13, .34, .05).mul(size), orient(way, turn.rotate(LEFT)));
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "human_resolve" -> Timeline.of(120).add(0, new Statue(hero, 120)).add(0, new Planted()).add(0, new Banner(hero, 116)).add(70, new Crest(hero));
            case "human_quarrel" -> {
                V place = new V(0, 0, 3.2), back = new V(0, 0, -1); Timeline scene = Timeline.of(120).add(0, new Statue(hero.turn(V.FORWARD), 120)).add(0, new Dummy(120), place); int at = 4;
                for (int round = 1; round <= HumanSkills.ROUNDS; round++) {
                    Anchor his = new Anchor(place), waits = new Anchor(place), mine = new Anchor(V.ZERO); int asks = at + 17, answer = asks + 8;
                    scene.each(age -> { if (age == answer) { waits.end(); mine.end(); } });
                    scene.add(at, new Rant(his, 17, 1.8, 1), place, back).add(asks, new Asks(waits, 13, 1.8, 1), place, back).add(asks, new Turn(mine, 13)).add(answer, new Retort(his, V.ZERO, V.FORWARD, round, 1.8));
                    at = answer + Retort.FLY + 2;
                }
                yield scene.add(at - 2, new Speechless(20, 1.8, 1), place, back);
            }
            case "human_ranks" -> Timeline.of(150).each(age -> { if (age == 30 || age == 80) hero.phase++; }).add(0, new Statue(hero, 150)).add(0, new Ranks(hero, 145)).add(0, new Dummy(150), new V(0, 0, 3.6));
            default -> null;
        };
    }
}
