package com.customrpg.talents.series;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What every branch must keep, whatever its skills do. The measured numbers go to target/talent-report. */
class SeriesContractTest {
    /** Ends a skill may need time for: traps, summons and zones. */
    private static final int WATCH = 420;
    /** How an active skill is played. A word that is not here is either a new idea or a typing mistake. */
    private static final Set<String> KINDS = Set.of("投射", "貫穿", "掃蕩", "定點", "環身", "近身", "突進", "位移", "召喚", "佈置", "防護", "格檔", "治療", "引導", "標記", "引爆", "牽引", "束縛", "變身", "強化",
            "操控", "追獵", "嘲諷", "隱身");

    /** -Dseries=fire,bow checks only those branches while the others are still being written. */
    private static void wanted(TalentBranch branch) {
        String only = System.getProperty("series", "");
        Assumptions.assumeTrue(only.isBlank() || List.of(only.toUpperCase(Locale.ROOT).split(",")).contains(branch.name()));
    }
    static Arena scene(TalentBranch branch) {
        Arena arena = Arena.of(branch);
        arena.foe(0, 5); arena.foe(1.6, 6); arena.foe(-1.6, 6.5);
        arena.look(0, 12);
        return arena;
    }
    /** Signature mechanics need a few weapon hits before some skills have anything to work with. */
    static boolean prepared(Arena arena, String id) {
        Fighter foe = arena.fighters.stream().filter(f -> !(f.body instanceof org.bukkit.entity.Player)).findFirst().orElseThrow();
        arena.basics(foe, 5); arena.tick(5);
        if (arena.cast(id)) return true;
        for (Talent other : arena.tree.talents().values()) {
            if (!other.type().castable() || other.ultimate() || other.id().equals(id)) continue;
            // Long enough for the late damage of the preparing skill to be over before anything is measured.
            arena.cast(other.id()); arena.tick(60);
            arena.lookAt(foe);
            arena.fighters.forEach(f -> f.hits.clear());
            if (arena.cast(id)) return true;
        }
        return false;
    }

    @ParameterizedTest @EnumSource(TalentBranch.class)
    void theTreeIsCompleteReachableAndReadable(TalentBranch branch) {
        wanted(branch);
        TalentTree tree = Arena.bundled(branch);
        assertFalse(tree.talents().isEmpty(), branch + " has no talents");
        long ultimates = tree.talents().values().stream().filter(Talent::ultimate).count(), actives = tree.talents().values().stream().filter(t -> t.type() == TalentType.ACTIVE).count();
        assertEquals(1, ultimates, "one ultimate"); assertTrue(actives >= 6 && actives <= 8, "six to eight active skills, not " + actives);
        assertTrue(tree.talents().values().stream().filter(t -> t.type() == TalentType.PASSIVE).count() >= 2, "at least two passives");
        // Spend points greedily: everything must be reachable, and the whole tree must fit a full career.
        Map<String, Integer> ranks = new HashMap<>(); int spent = 0; boolean grown = true;
        while (grown) {
            grown = false;
            for (Talent talent : tree.talents().values()) while (talent.locked(ranks, tree.points(ranks), tree.talents()) == null) { ranks.merge(talent.id(), 1, Integer::sum); spent++; grown = true; }
        }
        for (Talent talent : tree.talents().values()) assertEquals(talent.maxRank(), ranks.getOrDefault(talent.id(), 0), talent.id() + " can never be finished");
        assertTrue(spent >= 25 && spent <= 36, "a tree costs 25 to 36 points, not " + spent);
        Set<String> names = new HashSet<>();
        for (Talent talent : tree.talents().values()) {
            assertTrue(names.add(talent.name()), talent.name() + " is used twice");
            assertTrue(talent.name().length() <= 6, talent.name() + " is too long for the skill bar");
            for (String line : talent.text()) assertTrue(line.replaceAll("\\{[^}]*}", "00").length() <= 30, talent.id() + ": a line is too long: " + line);
            for (String line : talent.text()) for (var m = java.util.regex.Pattern.compile("\\{([a-z_]+)%?}").matcher(line); m.find(); )
                assertTrue(m.group(1).equals("power") || talent.values().containsKey(m.group(1)), talent.id() + " mentions the unknown value " + m.group(1));
            assertNotNull(org.bukkit.Material.matchMaterial(talent.icon()), talent.id() + " icon " + talent.icon());
            assertFalse(talent.name().contains("黑洞"), "This plugin must not contain a black hole skill");
        }
        Map<String, Integer> kinds = new HashMap<>();
        for (Talent talent : tree.talents().values()) if (talent.type() == TalentType.ACTIVE) { assertTrue(KINDS.contains(talent.kind()), talent.id() + " kind " + talent.kind()); kinds.merge(talent.kind(), 1, Integer::sum); }
        kinds.forEach((kind, times) -> assertTrue(times <= 2 || kind.equals("變身"), times + " skills of the kind " + kind));
        assertNotNull(org.bukkit.Material.matchMaterial(tree.focus()), "focus " + tree.focus());
        assertNotNull(org.bukkit.Material.matchMaterial(tree.signature().icon()), "signature icon");
    }

    /** The owner's one complaint about the first version: too many ultimates were the same circle on the ground. */
    @Test void noTwoUltimatesArePlayedTheSameWay() {
        Map<String, String> kinds = new HashMap<>();
        for (TalentBranch branch : TalentBranch.values()) for (Talent talent : Arena.bundled(branch).talents().values()) if (talent.ultimate()) {
            String other = kinds.put(talent.kind(), talent.name());
            assertNull(other, talent.name() + " and " + other + " are both " + talent.kind());
            double back = talent.cooldown() * com.customrpg.balance.DamagePool.ULTIMATE.refill;
            assertTrue(talent.power(1) <= back, talent.name() + ": the second cast on a boss would find only " + back + " of " + talent.power(1));
        }
    }

    /** One strong enemy alone. Watching, striking, pressing the key again and both: nobody gets more than the power says, and one of these ways gets most of it. */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void anUltimateIsWorthItsPowerAgainstOneEnemy(TalentBranch branch) {
        wanted(branch);
        Talent talent = Arena.bundled(branch).talents().values().stream().filter(Talent::ultimate).findFirst().orElseThrow();
        double power = talent.power(1), best = 0;
        for (int way = 0; way < 4; way++) {
            Arena arena = Arena.of(branch);
            Fighter foe = arena.foe(0, 4);
            arena.lookAt(foe);
            assertTrue(prepared(arena, talent.id()), talent.id() + " never casts: " + arena.messages);
            foe.hits.clear();
            for (int i = 0; i < WATCH; i++) {
                arena.lookAt(foe);
                if ((way & 1) != 0 && i % 10 == 5) arena.strike(foe);
                if ((way & 2) != 0 && i % 12 == 6 && arena.open(talent.id())) arena.again(talent.id());
                arena.tick(1);
            }
            double dealt = foe.taken(DamagePool.ULTIMATE);
            assertTrue(dealt <= power * 1.6 + .05, String.format(Locale.ROOT, "%s deals %.2f, its power says %.2f (way %d)", talent.id(), dealt, power, way));
            best = Math.max(best, dealt);
        }
        assertTrue(best >= power * .6, String.format(Locale.ROOT, "%s deals at most %.2f to a single enemy, its power says %.2f", talent.id(), best, power));
    }

    @ParameterizedTest @EnumSource(TalentBranch.class)
    void everySkillActsShowsItselfAndDealsWhatItsPowerSays(TalentBranch branch) throws Exception {
        wanted(branch);
        List<String> report = new ArrayList<>(List.of("id,name,type,cooldown,mana,power,main_target_k,all_targets_k,dot_k,first_hit_tick,last_hit_tick,healed,max_models,samples_rejected,models_rejected,k_per_second"));
        List<String> wrong = new ArrayList<>();
        for (Talent talent : Arena.bundled(branch).talents().values()) {
            if (!talent.type().castable()) continue;
            Arena arena = scene(branch);
            List<Fighter> foes = arena.fighters.stream().filter(f -> !(f.body instanceof org.bukkit.entity.Player)).toList();
            if (!prepared(arena, talent.id())) { wrong.add(talent.id() + " never casts: " + arena.messages); continue; }
            long start = arena.now();
            foes.forEach(f -> f.hits.clear()); arena.hero.healed = 0; arena.worstModels = 0; arena.rejectedModels = 0; arena.rejectedSamples = 0;
            boolean seen = false;
            for (int i = 0; i < WATCH; i++) { arena.tick(1); if (i == 24 && arena.open(talent.id())) arena.again(talent.id()); seen |= i > 0 && i < 60 && arena.vfx.stats().active() > 0 && (arena.vfx.stats().models() > 0 || arena.vfx.stats().sampled() > 0); }
            Fighter main = foes.stream().max(Comparator.comparingDouble(Fighter::taken)).orElseThrow();
            double own = main.taken(), all = foes.stream().mapToDouble(Fighter::taken).sum(), dot = main.taken(DamagePool.DOT), power = talent.power(talent.maxRank());
            long first = foes.stream().flatMap(f -> f.hits.stream()).mapToLong(h -> h.tick() - start).min().orElse(-1), last = foes.stream().flatMap(f -> f.hits.stream()).mapToLong(h -> h.tick() - start).max().orElse(-1);
            report.add(String.format(Locale.ROOT, "%s,%s,%s,%.1f,%.0f,%.2f,%.2f,%.2f,%.2f,%d,%d,%.0f,%d,%d,%d,%.2f", talent.id(), talent.name(), talent.type(), talent.cooldown(), talent.mana(), power, own, all, dot, first, last,
                    arena.hero.healed, arena.worstModels, arena.rejectedSamples, arena.rejectedModels, own / talent.cooldown()));
            if (!arena.recorder.failures.isEmpty()) wrong.add(talent.id() + " breaks its effect: " + arena.recorder.failures.getFirst());
            if (!arena.recorder.unknown.isEmpty()) wrong.add(talent.id() + " uses names the game does not know: " + arena.recorder.unknown);
            if (!seen) wrong.add(talent.id() + " shows nothing");
            if (arena.rejectedModels > 0) wrong.add(talent.id() + " asks for more models than its budget or draws beyond extent(): " + arena.rejectedModels + " refused");
            if (arena.rejectedSamples > 40) wrong.add(talent.id() + " asks for more particles than its budget: " + arena.rejectedSamples + " refused");
            if (arena.refused > 0) wrong.add(talent.id() + " starts more effects than one player may have");
            if (power > 0 && own > power * 1.6 + .05) wrong.add(String.format(Locale.ROOT, "%s deals %.2f to one target but its power says %.2f", talent.id(), own, power));
            if (power == 0 && own > .6) wrong.add(String.format(Locale.ROOT, "%s deals %.2f but has no power", talent.id(), own));
        }
        Files.createDirectories(Path.of("target/talent-report"));
        Files.write(Path.of("target/talent-report/" + branch.name().toLowerCase(Locale.ROOT) + ".csv"), report);
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    @ParameterizedTest @EnumSource(TalentBranch.class)
    void everyTalentHasADemonstrationThatRunsCleanly(TalentBranch branch) {
        wanted(branch);
        Arena arena = Arena.of(branch);
        List<String> wrong = new ArrayList<>();
        for (Talent talent : arena.tree.talents().values()) {
            TalentRuntime.Preview preview = arena.hub.preview(branch, talent.id(), 42);
            if (preview == null) { if (talent.type().castable()) wrong.add(talent.id() + " has no demonstration"); continue; }
            var recorder = new VfxSheet.Recorder(); var runtime = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0);
            UUID world = UUID.randomUUID();
            assertNotNull(runtime.play(talent.id(), new VfxRuntime.Pose(UUID.randomUUID(), world, V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, preview.effect(), 42, false, 0, 2), talent.id() + " cannot start");
            int models = 0, refusedModels = 0, refusedSamples = 0, duration = preview.effect().duration(); long sent = 0;
            for (int i = 0; i < Math.min(duration, 600) + 2; i++) {
                runtime.tick(); recorder.capture(List.of());
                var stats = runtime.stats(); models = Math.max(models, stats.models()); refusedModels += stats.rejectedModels(); refusedSamples += stats.rejectedSamples(); sent = stats.totalSent();
            }
            if (!recorder.failures.isEmpty()) wrong.add(talent.id() + " breaks: " + recorder.failures.getFirst());
            if (!recorder.unknown.isEmpty()) wrong.add(talent.id() + " uses names the game does not know: " + recorder.unknown);
            if (models == 0 && sent < 40) wrong.add(talent.id() + " shows almost nothing");
            if (refusedModels > 0 || refusedSamples > 40) wrong.add(talent.id() + " exceeds its budget: " + refusedModels + " models, " + refusedSamples + " particles refused");
            if (runtime.stats().active() > 0 && duration < 600) wrong.add(talent.id() + " does not end");
            if (recorder.models() > 0 && duration < 600) wrong.add(talent.id() + " leaves models behind");
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    /** Anchors of a demonstration move on its own small stage. An effect that takes them for places in the world is invisible in the game. */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void demonstrationsLookTheSameEverywhere(TalentBranch branch) {
        wanted(branch);
        Arena arena = Arena.of(branch);
        V far = new V(1000, 70, -500);
        for (Talent talent : arena.tree.talents().values()) {
            TalentRuntime.Preview here = arena.hub.preview(branch, talent.id(), 42), there = arena.hub.preview(branch, talent.id(), 42);
            if (here == null) continue;
            var near = new VfxSheet.Recorder(); var away = new VfxSheet.Recorder();
            var first = new VfxRuntime(near, VfxRuntime.Limits.defaults(), () -> 0); var second = new VfxRuntime(away, VfxRuntime.Limits.defaults(), () -> 0);
            first.play(talent.id(), new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, here.effect(), 42, false, 0, 2);
            second.play(talent.id(), new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), far, new V(1, 0, 0), 0, null), VfxRuntime.Mode.PREVIEW, there.effect(), 42, false, 0, 2);
            for (int t = 0; t < Math.min(here.effect().duration(), 400); t++) {
                first.tick(); second.tick();
                assertArrayEquals(reach(near.capture(List.of()), V.ZERO), reach(away.capture(List.of()), far), .02, talent.id() + " at tick " + t);
            }
        }
    }
    private static double[] reach(VfxSheet.Frame frame, V from) { return frame.bodies().stream().mapToDouble(body -> body.at().sub(from).length()).sorted().toArray(); }

    /** Skills are used one after another, and all of them share one stage. Half a minute with everything learned against three enemies. */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void aWholeFightFitsOnTheStage(TalentBranch branch) throws Exception {
        wanted(branch);
        Arena arena = scene(branch);
        List<Fighter> foes = arena.fighters.stream().filter(f -> !(f.body instanceof org.bukkit.entity.Player)).toList();
        Map<String, Integer> ready = new HashMap<>();
        long drawn = 0, peak = 0; int hurt = 0;
        for (int t = 0, next = 0; t < 600; t++) {
            Fighter foe = foes.getFirst();
            arena.lookAt(foe);
            if (foe.at.distance(arena.hero.at) > 2.8) arena.hero.velocity.add(foe.at.toVector().subtract(arena.hero.at.toVector()).setY(0).normalize().multiply(.2));
            if (t % 12 == 0) arena.strike(foe);
            if (t % 60 == 59) { arena.hurt(foes.get(hurt++ % 3), 4); arena.hero.health = 100; }
            if (t >= next) for (Talent talent : arena.tree.talents().values()) {
                if (!talent.type().castable() || ready.getOrDefault(talent.id(), talent.ultimate() ? 200 : 0) > t || !arena.cast(talent.id())) continue;
                ready.put(talent.id(), t + (int) (talent.cooldown() * 20)); next = t + 25;
                break;
            }
            arena.tick(1);
            drawn += arena.vfx.stats().models(); peak = Math.max(peak, arena.vfx.stats().models());
        }
        double missing = arena.rejectedModels / (double) Math.max(1, drawn + arena.rejectedModels);
        Files.createDirectories(Path.of("target/talent-report"));
        Files.writeString(Path.of("target/talent-report/" + branch.name().toLowerCase(Locale.ROOT) + "-fight.txt"),
                String.format(Locale.ROOT, "models on average %.0f, at most %d; parts refused %d (%.1f%%); effects refused %d%n", drawn / 600.0, peak, arena.rejectedModels, missing * 100, arena.refused));
        assertEquals(0, arena.refused, "effects that found no place");
        assertTrue(missing < .03, String.format(Locale.ROOT, "%.1f%% of all parts were missing: the lasting effects are too large together", missing * 100));
        assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures));
    }

    @ParameterizedTest @EnumSource(TalentBranch.class)
    void nothingOutlivesItsCaster(TalentBranch branch) {
        wanted(branch);
        for (Talent talent : Arena.bundled(branch).talents().values()) {
            if (!talent.type().castable()) continue;
            Arena arena = scene(branch);
            if (!prepared(arena, talent.id())) continue;
            arena.tick(12);
            arena.hub.cancel(arena.player);
            arena.fighters.forEach(f -> f.hits.clear());
            arena.tick(60);
            assertEquals(0, arena.fighters.stream().mapToInt(f -> f.hits.size()).sum(), talent.id() + " still hits after it was cancelled");
            assertEquals(0, arena.recorder.models(), talent.id() + " leaves models behind");
            assertTrue(arena.hub.summons().of(arena.player).isEmpty(), talent.id() + " leaves summons behind");
            assertFalse(arena.flying(), talent.id() + " leaves the player flying"); assertEquals(1, arena.scale(), 1e-9, talent.id() + " leaves the player in another size");
            assertNull(arena.hub.keys(arena.player), talent.id() + " keeps the keys"); assertFalse(arena.hub.nights().holds(arena.player), talent.id() + " leaves the player in the dark");
            assertTrue(arena.recorder.failures.isEmpty(), () -> talent.id() + ": " + arena.recorder.failures);
        }
    }

    @ParameterizedTest @EnumSource(TalentBranch.class)
    void wallsFriendsAndTheDeadAreNeverHit(TalentBranch branch) {
        wanted(branch);
        for (Talent talent : Arena.bundled(branch).talents().values()) {
            if (!talent.type().castable()) continue;
            Arena arena = scene(branch);
            Fighter friend = arena.friend(.8, 4.2), hidden = arena.foe(0, 11);
            arena.wall(-30, 9, 30, 9.6, 12);
            if (!prepared(arena, talent.id())) continue;
            arena.tick(WATCH / 2);
            assertTrue(friend.hits.isEmpty(), talent.id() + " hits a friend");
            assertTrue(hidden.hits.isEmpty(), talent.id() + " hits through a wall");
        }
    }
}
