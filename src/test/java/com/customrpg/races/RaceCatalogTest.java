package com.customrpg.races;

import com.customrpg.players.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What the file may say about the skills and the trait of a race, and what happens when it says nothing or nonsense. */
class RaceCatalogTest {
    private static final String TRAIT = "{name: 記性很好, icon: BOOK, text: ['記得 {seconds} 秒'], values: {seconds: 20}}";
    private static final String FIRST = "{level: 1, kind: 強化, name: 風, icon: FEATHER, cooldown: 40, mana: 20, power: 0, text: ['跑 {speed%}'], values: {speed: 0.3}}", SECOND = "{level: 10, kind: 位移, name: 葉, icon: OAK_LEAVES, cooldown: 16, mana: 10, power: 0.5, text: ['跳']}";
    private static final String JAR = "elf: {trait: " + TRAIT + ", skills: {elf_wind: " + FIRST + ", elf_leaves: " + SECOND + "}}";
    final List<String> problems = new ArrayList<>(); final Set<String> unknown = new HashSet<>();

    private static ConfigurationSection yaml(String races) { return YamlConfiguration.loadConfiguration(new StringReader("races: {" + races + "}")).getConfigurationSection("races"); }
    private RaceData read(String races, String id) {
        return new RaceCatalog(yaml(JAR)::getConfigurationSection, gift -> { if (unknown.contains(gift.id())) throw new IllegalArgumentException("插件裡沒有 " + gift.id()); }, problems::add).read(yaml(races)).get(id);
    }
    private static List<String> ids(RaceData race) { return race.getSkills().stream().map(skill -> skill.talent().id() + " " + skill.level()).toList(); }

    @Test void readsWhatIsThere() {
        RaceData elf = read(JAR, "elf"); assertEquals(List.of("elf_wind 1", "elf_leaves 10"), ids(elf)); assertEquals("elf_trait", elf.getTrait().id()); assertEquals(20, elf.getTrait().value("seconds", 1)); assertEquals("位移", elf.getSkills().get(1).talent().kind());
        assertEquals(List.of(), problems);
    }
    /** A server whose owner has changed the file keeps his numbers and still gets what is new. */
    @Test void aFileFromTheTimeOfOneSkillTakesTheRestFromTheJar() {
        RaceData elf = read("elf: {skill: {name: 強風, icon: FEATHER, cooldown: 60, mana: 5, power: 0, text: ['跑 {speed%}'], values: {speed: 0.5}}}", "elf");
        assertEquals(List.of("elf_wind 1", "elf_leaves 10"), ids(elf)); var first = elf.getSkills().getFirst().talent(); assertEquals("強風", first.name()); assertEquals(60, first.cooldown()); assertEquals(.5, first.value("speed", 1)); assertEquals("強化", first.kind());
        assertEquals("葉", elf.getSkills().get(1).talent().name()); assertEquals("記性很好", elf.getTrait().name()); assertEquals(List.of(), problems);
    }
    /** All skills of a people grow with the same two attributes, unless one says otherwise. */
    @Test void aPeopleMayAddTwoAttributes() {
        String jar = JAR.replace("elf: {", "elf: {skill-stats: [agility, magic], "); Scaling both = Scaling.of(Stat.AGILITY, Stat.MAGIC);
        assertEquals(List.of(Scaling.BEST, Scaling.BEST), scalings(read(JAR, "elf"))); assertEquals(List.of(both, both), scalings(read(jar, "elf")));
        assertEquals(List.of(both, Scaling.of(Stat.MAGIC, Stat.SPIRIT)), scalings(read(jar.replace("power: 0.5", "power: 0.5, stats: [magic, spirit]"), "elf"))); assertEquals(List.of(), problems);
        var old = new RaceCatalog(yaml(jar)::getConfigurationSection, gift -> {}, problems::add); assertEquals(List.of(both, both), scalings(old.read(yaml("elf: {name: 舊檔}")).get("elf")), "a file from before");
        assertEquals(List.of(Scaling.BEST, Scaling.BEST), scalings(old.read(yaml("elf: {skill-stats: false}")).get("elf"))); assertEquals(List.of(), problems);
        assertEquals(List.of(Scaling.BEST, Scaling.BEST), scalings(read(JAR.replace("elf: {", "elf: {skill-stats: [luck, magic], "), "elf"))); assertTrue(problems.getFirst().contains("skill-stats") && problems.getFirst().contains("luck"), problems.toString());
    }
    private static List<Scaling> scalings(RaceData race) { return race.getSkills().stream().map(skill -> skill.talent().scaling()).toList(); }
    @Test void whoeverWantsNoneWritesSo() {
        RaceData elf = read("elf: {trait: false, skills: {}}", "elf"); assertNull(elf.getTrait()); assertEquals(List.of(), elf.getSkills());
        RaceData own = read("pirate: {name: 海盜}", "pirate"); assertNull(own.getTrait()); assertEquals(List.of(), own.getSkills()); assertEquals(List.of(), problems);
    }
    @Test void aRaceOfTheOwnerMayBorrow() {
        RaceData pirate = read("pirate: {trait: {type: elf, " + TRAIT.substring(1) + ", skills: {elf_leaves: " + SECOND + "}}", "pirate");
        assertEquals("elf_trait", pirate.getTrait().id()); assertEquals(List.of("elf_leaves 10"), ids(pirate)); assertEquals(List.of(), problems);
    }
    @Test void whatIsBrokenIsLeftOutAndNamed() {
        unknown.add("elf_wind");
        RaceData elf = read("elf: {trait: {name: 記性}, skills: {elf_wind: " + FIRST + ", elf_leaves: " + SECOND + ", three: " + SECOND.replace("level: 10", "level: 99") + ", four: 4}}", "elf");
        assertNull(elf.getTrait()); assertEquals(List.of("elf_leaves 10"), ids(elf));
        assertEquals(4, problems.size(), problems.toString()); for (String part : List.of("天性", "elf_wind", "level 要在 1 到 60", "four")) assertTrue(problems.stream().anyMatch(problem -> problem.contains(part)), part + " in " + problems);
        read("elf: {trait: false, skills: {a_1: " + SECOND + ", a_2: " + SECOND + ", a_3: " + SECOND + ", a_4: " + SECOND + "}}", "elf"); assertTrue(problems.getLast().contains("最多 3 個"), problems.getLast());
    }
    @Test void aWrongNumberRefusesTheFile() {
        assertThrows(IllegalArgumentException.class, () -> read("elf: {weapon: {default: 99}}", "elf")); assertThrows(IllegalArgumentException.class, () -> read("elf: {enabled: false}", "elf")); assertThrows(IllegalArgumentException.class, () -> read("elf: {name: a}, ELF: {name: b}", "elf"));
    }
}
