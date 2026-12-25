package com.customrpg.races.people;

import com.customrpg.races.*;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.ChatColor;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What every racial skill and every trait has to keep. -Drace=human,elf checks only those races. */
class PeoplesTest {
    /** Longer than any fight around one skill, and longer than anything a skill leaves lying about. */
    private static final int WATCH = 300, LONGEST = 1300;
    /** A line of the menu in half widths; a Chinese character has two. */
    private static final int WIDTH = 44;
    /** What a skill gives in good hands, as a share of what the file promises. */
    private static final double LEAST = .75, MOST = 1.3;
    static List<String> races() { return RaceStage.races(); }
    static List<String> skills() { return RaceStage.skills(); }

    /** What the player does besides pressing the key: some skills live from that. */
    private enum Way { STAND, STRIKE, RUN_AROUND, WAIT_FOR_IT, HAVE_BEEN_HIT }
    /** The main enemy, a second one beside it and a friend between them. */
    private static final class Scene {
        final RaceStage stage; final Arena arena; final String id;
        final Fighter foe, other, friend; int pressed;
        Scene(String id) {
            this.id = id; stage = new RaceStage(RaceStage.raceOf(id)); arena = stage.arena;
            foe = arena.foe(0, 2.8); other = arena.foe(1, 3.6); friend = arena.friend(.7, 1.6);
            for (Fighter each : List.of(foe, other)) each.health(1e6);
            arena.lookAt(foe);
        }
        /** Presses whenever the test asks for it and something is offered; the player looks at the main enemy all the time. */
        Scene play(Way way, IntPredicate press) {
            if (way == Way.WAIT_FOR_IT) { foe.at.setZ(7); other.at.setZ(8); arena.lookAt(foe); }
            if (way == Way.HAVE_BEEN_HIT) for (int i = 0; i < 6; i++) { arena.blow(foe, 1); arena.tick(12); }
            assertTrue(stage.cast(id), () -> "it does not start: " + arena.messages);
            for (int i = 1; i <= WATCH; i++) {
                if (way == Way.WAIT_FOR_IT) foe.walking(0, foe.at.getZ() > .5 ? -.12 : 0);
                if (way == Way.RUN_AROUND) { double turn = i * Math.PI / 30; arena.hero.at.setX(-2.8 * Math.sin(turn)); arena.hero.at.setZ(2.8 - 2.8 * Math.cos(turn)); }
                arena.tick(1); arena.lookAt(foe);
                if (way == Way.STRIKE && i % 12 == 6) arena.strike(foe);
                if (press.test(i) && stage.open(id)) { assertTrue(stage.again(id)); pressed++; }
            }
            foe.walking(0, 0); arena.settle(LONGEST);
            return this;
        }
        /** Friends are safe, nothing breaks, nothing stays. */
        Scene clean(String how) {
            assertEquals(0, friend.taken(), how + ": friends are safe");
            assertEquals(Set.of(), new TreeSet<>(arena.recorder.unknown), how + ": sounds, blocks and items that exist");
            assertEquals(0, arena.rejectedModels, how + ": models fit the limits"); assertEquals(0, arena.refused, () -> how + ": no effect is turned away " + arena.refusals);
            assertEquals(List.of(), arena.onStage(), how + ": nothing stays behind"); assertEquals(0, arena.recorder.models(), how); assertFalse(stage.open(id), how + ": the offer ends"); assertEquals(0, stage.lasts(id), how);
            assertEquals(List.of(), arena.hero.changed(), how + ": the player is as before"); assertFalse(arena.flying(), how); assertTrue(arena.hub.summons().of(arena.player).isEmpty(), how); assertFalse(arena.hub.stealth().hidden(arena.player), how);
            assertEquals(List.of(), foe.changed(), how + ": and so is the enemy");
            return this;
        }
        double most() { return Math.max(foe.taken(), other.taken()); }
        double least() { return Math.min(foe.taken(), other.taken()); }
    }

    /** Whoever plays well gets what the text promises, and nobody gets much more, however and whenever he presses the key. */
    @ParameterizedTest @MethodSource("skills") void isWorthWhatItSaysAndEndsCleanly(String id) {
        Map<String, Double> dealt = new LinkedHashMap<>(); double power = RaceStage.skill(id).power(1);
        for (Way way : Way.values()) {
            Map<String, IntPredicate> presses = new LinkedHashMap<>(); presses.put("never", i -> false);
            for (int moment : way == Way.STAND ? new int[]{6, 14, 26, 40, 60, 90} : new int[]{26}) presses.put("at " + moment, i -> i == moment);
            for (int apart : way == Way.STAND ? new int[]{1, 10, 25} : new int[]{1, 10}) presses.put("every " + apart, i -> i % apart == 0);
            for (var press : presses.entrySet()) {
                String how = way.name().toLowerCase(Locale.ROOT) + ", pressed " + press.getKey(); Scene scene = new Scene(id).play(way, press.getValue());
                if (scene.pressed == 0 && !press.getKey().equals("never")) continue;
                scene.clean(how); dealt.put(how, scene.most());
                assertTrue(power == 0 || scene.most() == 0 || scene.least() < scene.most(), how + ": the second one takes less");
            }
        }
        if (power == 0) return;
        double best = Collections.max(dealt.values());
        assertTrue(best <= power * MOST + 1e-9, () -> "more than the " + power + " it promises: " + dealt);
        assertTrue(best >= power * LEAST - 1e-9, () -> "nobody reaches the " + power + " it promises: " + dealt);
    }
    @ParameterizedTest @MethodSource("skills") void stopsAtOnce(String id) {
        for (int press : new int[]{0, 5, 15, 30, 60}) for (boolean town : new boolean[]{false, true}) {
            if (town && press > 5) continue;
            Scene scene = new Scene(id); Arena arena = scene.arena; if (town) { scene.stage.town(); if (!scene.stage.cast(id)) { assertTrue(arena.messages.getLast().contains("城鎮"), "" + arena.messages); verify(scene.stage.mana, never()).consumeMana(any(), anyDouble()); continue; } }
            else scene.stage.use(id);
            arena.tick(press); if (press > 0 && !scene.stage.again(id)) continue;
            arena.tick(5); arena.hub.cancel(arena.player); double before = scene.foe.taken(); arena.tick(3);
            assertEquals(List.of(), arena.onStage(), "pressed at " + press); arena.tick(120); assertEquals(before, scene.foe.taken(), "pressed at " + press); assertFalse(scene.stage.open(id)); assertEquals(0, scene.stage.lasts(id));
            assertEquals(List.of(), arena.hero.changed()); assertEquals(List.of(), scene.foe.changed()); assertFalse(arena.flying()); assertFalse(arena.hub.stealth().hidden(arena.player)); assertTrue(!town || scene.foe.taken() == 0, "nobody is hurt in a town");
        }
    }
    @ParameterizedTest @MethodSource("skills") void worksWithNobodyAround(String id) {
        for (int press : new int[]{0, 6, 25}) for (int pitch : new int[]{0, 35}) {
            RaceStage stage = new RaceStage(RaceStage.raceOf(id)); stage.arena.look(0, pitch);
            if (!stage.cast(id)) { verify(stage.mana, never()).consumeMana(any(), anyDouble()); assertEquals(0, stage.waits(id), "nothing is charged"); continue; }
            for (int i = 1; i <= WATCH; i++) { stage.arena.tick(1); if (press > 0 && i % press == 0) stage.again(id); }
            stage.arena.settle(LONGEST); assertEquals(List.of(), stage.arena.onStage()); assertEquals(List.of(), stage.arena.hero.changed());
        }
    }
    /** What dies, or cannot be moved or held, does not break anything. */
    @ParameterizedTest @MethodSource("skills") void worksOnBossesAndOnTheDying(String id) {
        for (int press : new int[]{6, 20, 40}) for (boolean first : new boolean[]{false, true}) {
            RaceStage stage = new RaceStage(RaceStage.raceOf(id)); Arena arena = stage.arena;
            Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3).health(1e6), doomed = arena.foe(1.2, 3.2); boss.boss = true; Location before = new Location(boss); arena.lookAt(first ? doomed : boss);
            stage.use(id);
            for (int i = 1; i <= WATCH; i++) { arena.tick(1); if (i == press - 2 && !doomed.dead()) arena.kill(doomed); arena.lookAt(boss); if (i % press == 0) stage.again(id); }
            arena.settle(LONGEST); assertEquals(List.of(), arena.onStage()); assertEquals(List.of(), boss.changed());
            assertTrue(before.distance(boss) < 1, "a boss is not carried away");
        }
    }
    private record Location(double x, double z) {
        Location(Fighter who) { this(who.at.getX(), who.at.getZ()); }
        double distance(Fighter who) { return Math.hypot(who.at.getX() - x, who.at.getZ() - z); }
    }

    // ---- what players read and see in the menu

    @ParameterizedTest @MethodSource("races") void everyPeopleHasATraitAndThreeSkillsThatPlayDifferently(String id) {
        RaceData race = RaceStage.RACES.get(id); assertNotNull(race.getTrait(), "a trait"); assertTrue(race.getTrait().name().length() <= 6, race.getTrait().name());
        assertEquals(List.of(1, 10, 25), race.getSkills().stream().map(RaceData.Skill::level).toList());
        assertEquals(3, race.getSkills().stream().map(skill -> skill.talent().kind()).distinct().count(), "three ways to play");
        written(race.getTrait());
    }
    @ParameterizedTest @MethodSource("skills") void isWrittenSoThatEverybodyUnderstandsIt(String id) {
        Talent skill = RaceStage.skill(id); assertTrue(Kinds.ALL.contains(skill.kind()), "kind " + skill.kind()); assertTrue(skill.name().length() <= 5, skill.name() + " is too long for the skill bar");
        assertEquals(skill.power(1) > 0, String.join(" ", skill.text()).contains("{power}"), "the text says the damage, and only then"); written(skill);
    }
    private static void written(Talent gift) {
        assertTrue(gift.text().size() <= 5, gift.id() + " needs too many lines"); String all = String.join(" ", gift.text());
        for (String key : gift.values().keySet()) assertTrue(all.contains("{" + key), gift.id() + " never says what " + key + " is");
        for (String line : com.customrpg.gui.TalentLore.text(gift)) { String plain = ChatColor.stripColor(line); assertTrue(!plain.contains("{") && !plain.contains("NaN"), plain); assertTrue(plain.chars().map(c -> c > 0x2E80 ? 2 : 1).sum() <= WIDTH, "too long: " + plain); }
    }
    @Test void noTwoSkillsShareAName() {
        List<String> names = new ArrayList<>(); for (RaceData race : RaceStage.RACES.values()) { if (race.getTrait() != null) names.add(race.getTrait().name()); race.getSkills().forEach(skill -> names.add(skill.talent().name())); }
        assertEquals(names.size(), new HashSet<>(names).size(), names.toString());
    }
    @ParameterizedTest @MethodSource("skills") void theDemonstrationShowsIt(String id) {
        var preview = new RaceStage(RaceStage.raceOf(id)).skills.preview(RaceStage.skill(id)); assertNotNull(preview);
        var recorder = new VfxSheet.Recorder(); var runtime = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0); int rejected = 0, worst = 0;
        runtime.play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, preview.effect(), 42, false, 0, 2);
        for (int i = 0; i < preview.effect().duration() + 5; i++) { runtime.tick(); rejected += runtime.stats().rejectedModels(); worst = Math.max(worst, runtime.stats().models()); }
        assertEquals(0, rejected); assertTrue(worst >= 4 && worst <= 90, worst + " models"); assertEquals(0, runtime.stats().active()); assertTrue(recorder.failures.isEmpty(), recorder.failures.toString());
        assertTrue(preview.effect().duration() <= 160, "nobody watches a demonstration for longer");
    }

    // ---- traits

    /** A day in the life: running, falling, sneaking, striking, being struck. Nothing breaks, and whoever leaves takes everything along. */
    @ParameterizedTest @MethodSource("races") void theTraitLivesInEverydayLife(String id) {
        for (String race : new String[]{id, null}) {
            RaceStage stage = new RaceStage(id); Arena arena = stage.arena; Fighter foe = arena.monster(Husk.class, EntityType.HUSK, 0, 2.5).health(400), friend = arena.friend(1, 1); friend.memory.put("sneaking", false);
            arena.hero.maxHealth = arena.hero.health = 100; if (race == null) stage.become(null);
            for (int i = 0; i < 300; i++) {
                if (i % 40 == 0) arena.crouch(i % 80 == 0);
                if (i % 100 == 50) { arena.hero.at.setY(Arena.FLOOR + 12); arena.hero.velocity.setY(0); }
                arena.hero.walk = new org.bukkit.util.Vector(i % 60 < 20 ? .1 : 0, 0, 0);
                if (i % 13 == 5 && !foe.dead()) { arena.lookAt(foe); stage.swing(foe); }
                if (i % 23 == 11) { stage.suffer(foe); arena.blow(foe, 8); }
                if (i % 50 == 30) { stage.suffer(DamageCause.FALL); stage.suffer(DamageCause.LAVA); }
                arena.tick(1);
            }
            if (race == null) assertEquals(List.of(), arena.playing, "only for its own people");
            arena.kill(foe); arena.tick(5); assertEquals(0, friend.taken()); assertEquals(0, arena.refused, () -> "" + arena.refusals); assertEquals(0, arena.rejectedModels); assertEquals(Set.of(), new TreeSet<>(arena.recorder.unknown));
            stage.become(null); arena.hub.cancel(arena.player); arena.tick(3); assertEquals(List.of(), arena.onStage()); assertEquals(List.of(), arena.hero.changed());
        }
    }
}
