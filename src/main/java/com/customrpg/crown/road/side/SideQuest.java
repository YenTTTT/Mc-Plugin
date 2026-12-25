package com.customrpg.crown.road.side;

import com.customrpg.crown.CrownData.Point;
import com.customrpg.rewards.Reward;

import java.util.*;

/**
 * A small story beside the main road, as crown/sidequests.yml tells it.
 * @param from the character who tells it; @param step the main quest step from which on it is offered; @param level what a player should have
 * @param after quests that must be finished first; @param topic how a player asks about it; @param yes and @param no the two answers to the offer
 */
public record SideQuest(String id, String title, String town, String from, int step, int level, List<String> after, String topic,
                        List<String> offer, String yes, String no, List<Goal> goals, Reward reward) {
    /** Notices of a board come back every day, stories are told once. */
    public boolean daily() { return id.startsWith(Boards.PREFIX); }
    String key() { return "side." + id; }

    /** @param text what to do, in one sentence; @param say spoken when it is done: by the character it ends with, otherwise by the narrator; @param where name of the place */
    public record Goal(String text, List<String> say, String where, Task task) {}

    public sealed interface Task {}
    /** Somebody who takes part only by being spoken to. */
    public record Talk(String npc) implements Task {}
    /** @param mobs kinds that count; empty means everything that was born in the area */
    public record Kill(Set<String> mobs, String area, int count) implements Task {
        boolean counts(String id, String born) { return mobs.isEmpty() ? area.equals(born) : mobs.contains(id); }
    }
    /** The strong one of an area, which comes when enough of the others are gone. */
    public record Elite(String mob, String area) implements Task {}
    public record Bring(String npc, List<Reward.Entry> items) implements Task {}
    public record Visit(Point at, double radius) implements Task {}
    /** @param need how many of the spots are enough; @param look item that lies there; @param tell one line for every find, in the order they are found */
    public record Find(List<Point> at, int need, String look, List<String> tell) implements Task {}
    /**
     * @param from where the load is picked up, again as often as it gets lost; @param giver character who hands it over, or empty; @param there where it goes; @param to who waits for it, empty when it is put down there
     * @param seconds time limit or 0; @param care how many knocks or seconds of running it survives, 0 when it does not mind; @param dry water ruins it
     */
    public record Carry(Point from, String giver, Point there, String to, String load, String look, int seconds, int care, boolean dry, String lost) implements Task {}
    /** Holding a place. Every wave is a list of monsters. */
    public record Guard(Point at, List<List<Reward.Entry>> waves) implements Task {}
    /** @param right whether the story goes on with this answer */
    public record Reply(String text, List<String> say, boolean right) {}
    public record Answer(String npc, List<String> ask, List<Reply> replies) implements Task {}
    public enum Act { SNEAK, WAIT, JUMP, DROP }
    /** @param times seconds, jumps or items; @param item what is dropped */
    public record Emote(Point at, double radius, Act act, int times, String item) implements Task {}
}
