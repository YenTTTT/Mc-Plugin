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
            "操控", "追獵", "嘲諷", "隱身", "節奏", "回溯", "傳送", "變形", "騎乘", "走位");
    /** Skills a player carries at a time, besides the ultimate. */
    private static final int CARRIED = 5;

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
        assertEquals(1, ultimates, "one ultimate"); assertTrue(actives >= 9 && actives <= 11, "nine to eleven active skills, not " + actives);
        assertTrue(tree.talents().values().stream().filter(t -> t.type() == TalentType.PASSIVE && !t.variant()).count() >= 2, "at least two passives");
        List<String> changed = tree.talents().values().stream().filter(Talent::variant).map(Talent::changes).toList();
        assertTrue(changed.size() >= 3, "at least three variants, not " + changed.size()); assertEquals(changed.size(), Set.copyOf(changed).size(), "one variant for a skill: " + changed);
        // Spend points greedily: everything must be reachable, and the whole tree must fit a full career.
        Map<String, Integer> ranks = new HashMap<>(); int spent = 0; boolean grown = true;
        while (grown) {
            grown = false;
            for (Talent talent : tree.talents().values()) while (talent.locked(ranks, tree.points(ranks), tree.talents()) == null) { ranks.merge(talent.id(), 1, Integer::sum); spent++; grown = true; }
        }
        for (Talent talent : tree.talents().values()) assertEquals(talent.maxRank(), ranks.getOrDefault(talent.id(), 0), talent.id() + " can never be finished");
        assertTrue(spent >= 38 && spent <= 48, "a tree costs 38 to 48 points, not " + spent);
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
            if (preview == null) { if (talent.type().castable() || talent.variant()) wrong.add(talent.id() + " has no demonstration"); continue; }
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

    /** How a player may use a skill: just so, with the key again, crouching, on a friend, over and over, while being struck and shot at, close to a wall, in the back of an enemy within reach, on the move, while enemies fall. */
    private static final int WAYS = 10;
    /** Everything that can be told apart about ten seconds with one skill. */
    private static List<String> story(Arena arena, String id, int way) {
        Fighter foe = arena.foe(0, way == 7 ? 2.6 : 5), friend = arena.friend(3, 3);
        Fighter doomed = arena.foe(1.6, 6); arena.foe(-1.6, 6.5);
        if (way == 7) foe.at.setYaw(0);
        friend.health = 50; arena.hero.health = 60;
        if (way == 6) arena.wall(-6, 8, 6, 9, 5);
        arena.lookAt(foe); arena.basics(foe, 5); arena.tick(5);
        arena.crouch(way == 2);
        List<String> told = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            if (way == 8 && i > 10 && i < 90) { arena.look(i * 2, 0); arena.hero.walking(i < 50 ? -.15 : .1, .12); } else { arena.lookAt(way == 3 ? friend : foe); arena.hero.walking(0, 0); }
            if (i == 0 || (way == 4 || way == 9) && i % 45 == 0) told.add("cast " + arena.cast(id));
            if (way == 9 && i == 30) arena.kill(doomed);
            if (way == 1 && i % 14 == 13) told.add("again " + arena.again(id));
            if (way == 4 && i % 10 == 5) arena.basic(foe);
            if (way == 5 && i % 20 == 10) {
                told.add(String.format(Locale.ROOT, "struck %.2f", arena.blow(foe, 6)));
                if (i % 40 == 10) arena.combat.launch(arena.hero.at.clone().add(0, 1.2, 9), new org.bukkit.util.Vector(0, 0, -.8)).onHit((missile, struck) -> { told.add("shot"); return true; });
                else arena.arrow(foe, 1.6);
            }
            arena.tick(1);
            StringBuilder line = new StringBuilder(arena.open(id) ? "open " : "").append(arena.vfx.stats().models());
            for (Fighter one : arena.fighters) line.append(String.format(Locale.ROOT, " | %d %.2f %.1f %.1f %.1f,%.1f,%.1f %.2f", one.hits.size(), one.taken(), one.healed, one.absorption, one.at.getX(), one.at.getY(), one.at.getZ(), arena.hub.controls().slowed(one.body)));
            told.add(line.toString());
        }
        return told;
    }
    /** A variant that changes nothing is a point thrown away. */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void aVariantChangesHowItsSkillIsPlayed(TalentBranch branch) {
        wanted(branch);
        for (Talent variant : Arena.bundled(branch).talents().values()) {
            if (!variant.variant()) continue;
            boolean differs = false;
            for (int way = 0; way < WAYS && !differs; way++) {
                Arena learned = Arena.of(branch), plain = learned.twin().without(variant.id());
                differs = !story(learned, variant.changes(), way).equals(story(plain, variant.changes(), way));
            }
            assertTrue(differs, variant.id() + " changes nothing about " + variant.changes());
        }
    }

    /** Skills are used one after another, and all that a player carries share one stage. Half a minute with every passive learned against three enemies, with three choices of skills. */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void aWholeFightFitsOnTheStage(TalentBranch branch) throws Exception {
        wanted(branch);
        List<Talent> castable = Arena.bundled(branch).talents().values().stream().filter(t -> t.type().castable() && !t.ultimate()).toList();
        Talent ultimate = Arena.bundled(branch).talents().values().stream().filter(Talent::ultimate).findFirst().orElseThrow();
        List<List<Talent>> choices = List.of(castable.subList(0, CARRIED), castable.subList(castable.size() - CARRIED, castable.size()), java.util.stream.IntStream.range(0, CARRIED).mapToObj(i -> castable.get((i * 2 + 1) % castable.size())).toList());
        StringBuilder report = new StringBuilder();
        List<String> wrong = new ArrayList<>();
        for (List<Talent> chosen : choices) {
            List<Talent> carried = new ArrayList<>(chosen); carried.add(ultimate);
            String fault = fight(branch, carried, report);
            if (fault != null) wrong.add(chosen.stream().map(Talent::name).toList() + ": " + fault);
        }
        Files.createDirectories(Path.of("target/talent-report"));
        Files.writeString(Path.of("target/talent-report/" + branch.name().toLowerCase(Locale.ROOT) + "-fight.txt"), report);
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }
    private static String fight(TalentBranch branch, List<Talent> carried, StringBuilder report) {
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
            if (t >= next) for (Talent talent : carried) {
                if (ready.getOrDefault(talent.id(), talent.ultimate() ? 200 : 0) > t || !arena.cast(talent.id())) continue;
                ready.put(talent.id(), t + (int) (talent.cooldown() * 20)); next = t + 25;
                break;
            }
            arena.tick(1);
            drawn += arena.vfx.stats().models(); peak = Math.max(peak, arena.vfx.stats().models());
        }
        double missing = arena.rejectedModels / (double) Math.max(1, drawn + arena.rejectedModels);
        report.append(String.format(Locale.ROOT, "%s: models on average %.0f, at most %d; parts refused %d (%.1f%%); effects refused %d%n", carried.stream().map(Talent::name).toList(), drawn / 600.0, peak, arena.rejectedModels, missing * 100, arena.refused));
        if (arena.refused > 0) return arena.refused + " effects found no place: " + arena.refusals;
        if (missing >= .03) return String.format(Locale.ROOT, "%.1f%% of all parts were missing: the lasting effects are too large together", missing * 100);
        return arena.recorder.failures.isEmpty() ? null : String.valueOf(arena.recorder.failures);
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

    /**
     * Administrators clear cooldowns, and some talents give one back: a skill may be called again while its last call is still at work or just ending.
     * -Drecast.calls=200 -Dtest=SeriesContractTest#everySkillMayBeCalledAgainWhileItStillRuns meets every moment of it.
     */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void everySkillMayBeCalledAgainWhileItStillRuns(TalentBranch branch) {
        wanted(branch);
        int calls = Integer.getInteger("recast.calls", 5);
        for (Talent talent : Arena.bundled(branch).talents().values()) {
            if (!talent.type().castable()) continue;
            Arena arena = scene(branch);
            Fighter foe = arena.fighters.get(1);
            if (!prepared(arena, talent.id())) continue;
            Random luck = new Random(talent.id().hashCode() * 31L + calls);
            List<String> played = new ArrayList<>();
            try {
                for (int call = 0; call < calls; call++) {
                    // Within two seconds, at any time, or just after the second press is gone: then something is mostly still on its way out.
                    int way = luck.nextInt(3), most = way == 0 ? 1 + luck.nextInt(40) : way == 1 ? 40 + luck.nextInt(140) : 260, press = luck.nextInt(3) == 0 ? luck.nextInt(Math.min(most, 120)) : -1;
                    int wait = 0, late = luck.nextInt(16);
                    for (boolean offered = false; wait < most; wait++) {
                        if (wait % 9 == 4) { arena.lookAt(foe); arena.strike(foe); }
                        boolean open = arena.open(talent.id()); offered |= open;
                        if (way == 2 && offered && !open && late-- == 0) break;
                        if (open && wait == press) { arena.again(talent.id()); played.add("again after " + wait); }
                        arena.tick(1);
                    }
                    arena.hero.health = arena.hero.maxHealth; arena.lookAt(foe);
                    played.add("after " + wait + (arena.cast(talent.id()) ? " cast" : " refused"));
                }
                arena.tick(luck.nextInt(30));
                arena.hub.cancel(arena.player); arena.tick(60);
            } catch (AssertionError | RuntimeException error) { throw new AssertionError(talent.id() + " called again and again, " + played + ": " + error.getMessage(), error); }
            assertEquals(List.of(), arena.onStage(), talent.id() + " leaves something behind, " + played);
            assertTrue(arena.hub.summons().of(arena.player).isEmpty(), talent.id() + " leaves summons behind, " + played);
            assertFalse(arena.flying(), talent.id() + " leaves the player flying, " + played); assertEquals(1, arena.scale(), 1e-9, talent.id() + " leaves the player in another size, " + played);
            assertNull(arena.hub.keys(arena.player), talent.id() + " keeps the keys, " + played); assertFalse(arena.hub.nights().holds(arena.player), talent.id() + " leaves the player in the dark, " + played);
            assertEquals(List.of(), arena.hero.changed(), talent.id() + " leaves the player changed, " + played);
        }
    }

    /** What catches, parries or answers one blow waits for a real one: burning and poison use nothing of it up. */
    @ParameterizedTest @EnumSource(TalentBranch.class)
    void burningUsesUpNoProtection(TalentBranch branch) {
        wanted(branch);
        // Some protection is there at once and soon gone, some has to be made first.
        for (int times : new int[]{6, 20}) for (Talent talent : Arena.bundled(branch).talents().values()) {
            if (!talent.type().castable()) continue;
            Arena calm = scene(branch), burning = calm.twin();
            for (Fighter foe : calm.fighters.subList(1, calm.fighters.size())) burning.foe(foe.at.getX(), foe.at.getZ());
            burning.look(0, 12);
            double[] left = {0, 0};
            for (Arena arena : List.of(calm, burning)) {
                if (!prepared(arena, talent.id())) continue;
                Fighter foe = arena.fighters.get(1);
                for (int i = 0; i < times; i++) { arena.tick(2); if (arena == burning) arena.blow(foe, .01, org.bukkit.event.entity.EntityDamageEvent.DamageCause.FIRE_TICK); }
                arena.tick(1); left[arena == burning ? 1 : 0] = arena.blow(foe, 20);
            }
            assertEquals(left[0], left[1], .25, talent.id() + ": the blow after some burning hurts more than without");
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
