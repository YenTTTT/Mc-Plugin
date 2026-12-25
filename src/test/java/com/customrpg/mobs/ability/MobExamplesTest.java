package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.MobKind;
import com.customrpg.mobs.MobKinds;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Every ability of every bundled monster does what its file says. -Dmobs.folder=... checks any other folder the same way. */
class MobExamplesTest {
    private static final MobKinds KINDS = read(Path.of(System.getProperty("mobs.folder", "src/main/resources/config/mobs")));
    private static MobKinds read(Path folder) {
        Map<String, YamlConfiguration> files = new TreeMap<>();
        try (var list = Files.list(folder)) {
            for (Path file : list.filter(path -> path.toString().endsWith(".yml")).toList()) {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.load(file.toFile());
                files.put(file.getFileName().toString(), yaml);
            }
        } catch (Exception error) { throw new IllegalStateException(error); }
        return MobKinds.read(files, Abilities::validate);
    }
    static Stream<Arguments> abilities() {
        return KINDS.all().stream().flatMap(kind -> kind.abilities().stream().map(spec -> Arguments.of(kind.id() + " " + spec.type(), kind, spec)));
    }

    @Test void everythingInThemIsUnderstood() {
        assertEquals(List.of(), KINDS.errors());
        assertFalse(KINDS.all().isEmpty());
    }
    @Test void theyCallOnlyMonstersThatExist() {
        for (MobKind kind : KINDS.all()) for (AbilitySpec spec : kind.abilities()) for (String other : Abilities.kinds(spec)) {
            MobKind helper = KINDS.get(other);
            assertNotNull(helper, kind.id() + " needs " + other);
            assertSame(MobKind.Tier.NORMAL, helper.tier(), kind.id() + " brings " + other);
            assertTrue(helper.abilities().stream().allMatch(its -> Abilities.kinds(its).isEmpty()), other + " brings others again");
        }
    }
    @ParameterizedTest(name = "{0}") @MethodSource("abilities") void theyDoWhatTheySay(String name, MobKind kind, AbilitySpec spec) {
        assertTrue(spec.far() <= Abilities.of(spec.type()).reach(spec) + 1e-9, name + " starts where it cannot reach");
        Duel duel = new Duel();
        Actor actor = duel.opponent(spec, kind);
        duel.cast(actor, spec);
        duel.arena.settle(600);
        actor.calm();
        duel.arena.settle(100);
        double taken = duel.arena.hero.taken();
        assertTrue(taken <= spec.damage() + 1e-6 && taken >= spec.damage() * .5, name + " did " + taken + " of " + spec.damage());
        assertEquals(Set.of(), duel.arena.recorder.unknown);
        assertEquals(0, duel.arena.refused + duel.arena.rejectedModels + duel.arena.rejectedSamples);
        assertEquals(0, duel.arena.vfx.stats().active());
    }
}
