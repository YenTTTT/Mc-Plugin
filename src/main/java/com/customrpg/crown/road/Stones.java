package com.customrpg.crown.road;

import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Seven stones that know a song. */
final class Stones {
    private static final int TRIES = 3, VIOLET = 0xC79BFF, TEAL = 0x7FD8C8;
    private static final int[] SCALE = {0, 2, 4, 7, 9, 12, 14};
    private Stones() {}

    private abstract static class Circle extends Encounter {
        protected final double[] glow = new double[7];
        protected int tries, odd = -1;
        protected boolean done;
        Circle(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        protected final void light() {
            live("stones", place.middle(), (age, canvas) -> { if (!done) for (int i = 0; i < 7; i++) PlaceVfx.singing(canvas, i * 10, i, glow[i], i == odd ? TEAL : VIOLET); });
        }
        protected final void sing(int stone, double off) {
            glow[stone] = 1;
            sound(place.at(Place.stone(stone).x(), 1.5, Place.stone(stone).z()), "block.note_block.chime", .9, Math.pow(2, (SCALE[stone] - 7 + off) / 12));
        }
        protected final void grumble() {
            for (int i = 0; i < 7; i++) glow[i] = .6;
            sound(place.middle(), "block.deepslate.break", .9, .5);
        }
        @Override void tick() { for (int i = 0; i < 7; i++) glow[i] *= .86; }
        protected final void chorus() {
            done = true;
            finale("chorus", place.middle(), PlaceVfx.chorus());
            say("stones.sung");
            road.bless(player, "song");
            win();
        }
        protected static int stone(String box) { return box.length() == 1 ? box.charAt(0) - '0' : -1; }
    }

    /** They sing it first, then they want to hear it back. */
    static final class Song extends Circle {
        private static final int BEAT = 14, FIRST = 3, LAST = 5;
        final List<Integer> tune = new ArrayList<>();
        private int heard;
        int next;
        boolean listening;
        Song(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("stones.song");
            light();
            while (tune.size() < FIRST) more();
            after(30, this::play);
        }
        /** Never the same stone twice in a row, so that nobody has to guess whether it was once or twice. */
        private void more() {
            int stone = ThreadLocalRandom.current().nextInt(7);
            tune.add(!tune.isEmpty() && tune.getLast() == stone ? (stone + 3) % 7 : stone);
        }
        private void play() {
            listening = false;
            next = 0;
            hint("stones.listen");
            for (int i = 0; i < tune.size(); i++) { int stone = tune.get(i); after(6 + i * BEAT, () -> sing(stone, 0)); }
            after(10 + tune.size() * BEAT, () -> { listening = true; hint("stones.yours"); });
        }
        @Override void touch(Player who, String box) {
            int stone = stone(box);
            if (!listening || age - heard < 6) return;
            heard = age;
            if (stone < 0) { play(); return; }
            if (stone != tune.get(next)) {
                grumble();
                listening = false;
                if (++tries >= TRIES) after(16, () -> lose("stones.silent"));
                else { say("stones.wrong"); after(30, this::play); }
                return;
            }
            sing(stone, 0);
            if (++next < tune.size()) return;
            listening = false;
            if (tune.size() >= LAST) { after(12, this::chorus); return; }
            more();
            hint("stones.longer");
            after(30, this::play);
        }
    }

    /** One of the seven sings wrong. Its sign is a little too green, and its tone a little too low. */
    static final class Wrong extends Circle {
        private static final int BEAT = 10, ROUNDS = 2;
        private int round, heard;
        private boolean waiting;
        Wrong(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("stones.odd");
            light();
            another();
        }
        private void another() { odd = (odd + 1 + ThreadLocalRandom.current().nextInt(6)) % 7; waiting = false; heard = age; }
        @Override void tick() {
            super.tick();
            if (done || waiting || age % BEAT != 0) return;
            int stone = age / BEAT % 9;
            if (stone < 7) sing(stone, stone == odd ? -1.4 : 0);
        }
        @Override void touch(Player who, String box) {
            int stone = stone(box);
            if (done || waiting || stone < 0 || age - heard < 12) return;
            heard = age;
            if (stone == odd) {
                waiting = true;
                glow[stone] = 1.2;
                sound(place.middle(), "block.amethyst_block.resonate", 1, 1.2);
                if (++round >= ROUNDS) after(14, this::chorus);
                else { hint("stones.moved"); after(40, this::another); }
            } else {
                grumble();
                if (++tries >= TRIES) { waiting = true; after(16, () -> lose("stones.silent")); } else hint("stones.notthis");
            }
        }
    }
}
