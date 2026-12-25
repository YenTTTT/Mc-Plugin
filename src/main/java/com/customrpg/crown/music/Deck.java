package com.customrpg.crown.music;

import com.customrpg.crown.music.MusicBook.*;

import java.util.*;

/** The record player of one player. It is asked every second and decides what runs, what waits and what stops. All times are seconds. */
final class Deck {
    /** Where the sound comes out. */
    interface Speaker {
        void play(String sound, float volume);
        void stop(String sound);
    }
    private enum Part { PLACE, ONCE, CUE }
    /** A client that has just arrived is still loading and may swallow the first sound. */
    private static final int LOADING = 2;
    static final int FIRST = 6, HOLD = 3, SILENCE = 4, SETTLE = 4, PATIENCE = 5;

    private final MusicBook book;
    private final Speaker speaker;
    private final Random random;
    private final long born;
    private Part part;
    private Track track;
    /** When the piece is over. */
    private long until;
    private Cue cue, once;
    private long asked, onceAsked;
    private Spot spot, ahead;
    private long entered, next;

    Deck(MusicBook book, Speaker speaker, Random random, long now) {
        this.book = book;
        this.speaker = speaker;
        this.random = random;
        born = now;
        next = now + FIRST;
    }

    /** @param wanted what the features ask for, or null */
    void second(long now, Cue wanted, Spot here, boolean dark) {
        walk(now, here);
        if (now - born < LOADING) return;
        if (once != null && now - onceAsked > PATIENCE) once = null;
        if (wanted != null) {
            asked = now;
            if (part == Part.CUE && wanted.equals(cue)) repeat(now); else begin(now, wanted, Part.CUE);
        } else if (once != null) {
            begin(now, once, Part.ONCE);
            once = null;
        } else if (part == Part.CUE) {
            if (now - asked < HOLD) repeat(now); else quiet(now, SILENCE);
        } else if (part == Part.ONCE) {
            if (now >= until) quiet(now, SILENCE);
        } else place(now, dark);
    }
    /** A short piece. It waits a moment for a fight to end, but never talks over one. */
    void once(long now, Cue piece) { once = piece; onceAsked = now; }
    void stop() {
        if (track != null) speaker.stop(track.sound());
        track = null;
        part = null;
    }
    /** What can be heard now, or null. */
    Track playing(long now) { return track != null && now < until ? track : null; }
    Spot spot() { return spot; }

    private void walk(long now, Spot here) {
        if (spot == null) spot = here;
        if (here == spot) { ahead = null; return; }
        if (ahead == null) entered = now;
        ahead = here;
        boolean abrupt = spot.strong() || here.strong();
        if (abrupt && now - entered < SETTLE) return;
        spot = here;
        ahead = null;
        if (abrupt && (part == null || part == Part.PLACE)) quiet(now, 0);
    }
    private void place(long now, boolean dark) {
        if (part == Part.PLACE) {
            if (now < until) return;
            part = null;
            next = now + book.pause(random);
        }
        if (now < next) return;
        List<Track> choice = new ArrayList<>(spot.tracks(dark));
        if (choice.size() > 1) choice.remove(track);
        if (!choice.isEmpty()) play(now, choice.get(random.nextInt(choice.size())), spot.volume(), Part.PLACE);
    }
    private void begin(long now, Cue piece, Part as) {
        stop();
        cue = piece;
        if (piece.track() == null) part = as; else play(now, piece.track(), piece.volume(), as);
    }
    private void repeat(long now) { if (cue.loop() && cue.track() != null && now > until) play(now, cue.track(), cue.volume(), Part.CUE); }
    private void play(long now, Track piece, float volume, Part as) {
        track = piece;
        part = as;
        until = now + piece.seconds();
        speaker.play(piece.sound(), volume);
    }
    private void quiet(long now, int seconds) {
        stop();
        next = now + seconds;
    }
}
